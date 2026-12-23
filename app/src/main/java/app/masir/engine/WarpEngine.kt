package app.masir.engine

import android.content.Context
import android.content.Intent
import app.masir.MasirApp
import app.masir.core.ConnectTrace
import app.masir.core.PrefsRepository
import com.wireguard.android.backend.GoBackend
import com.wireguard.android.backend.Tunnel
import com.wireguard.config.Config
import com.wireguard.config.InetEndpoint
import com.wireguard.config.InetNetwork
import com.wireguard.crypto.Key
import com.wireguard.crypto.KeyPair
import java.net.HttpURLConnection
import java.net.URL
import java.security.SecureRandom
import java.time.Instant
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * موتور واقعی نسخهٔ 0.1: تونل WireGuard به WARP کلادفلر.
 * ثبت‌نام دستگاه ناشناس است (نه پنل، نه لاگین) و کلیدها فقط روی همین دستگاه می‌مانند.
 *
 * ضدفیلتر: کلاینت رسمی روی چند پورت UDP سرویس می‌دهد (2408/500/1701/4500).
 * در شبکه‌هایی که یکی از پورت‌ها را می‌بوسند، مسیر به‌صورت خودکار روی
 * پورت بعدی می‌پرد (port-hop) و پورتِ جواب‌داده برای دفعهٔ بعد اول امتحان می‌شود.
 */
class WarpEngine(
    private val context: Context,
    private val prefs: PrefsRepository,
    private val trace: ConnectTrace,
) : MasirEngine {

    override val info = EngineInfo(
        id = "warp",
        titleFa = "WARP کلادفلر",
        titleEn = "Cloudflare WARP",
        supportsLocation = false,
        noteFa = "بدون ثبت‌نام کار می‌کند؛ با چرخش پورت UDP ضدفیلتر.",
        noteEn = "Works with no signup; UDP port-hopping for filtered networks.",
        available = true,
        priority = 20,
    )

    private var tunnel: Tunnel? = null
    private var attemptCounter = 0
    private var activePort = 0

    private val backend: GoBackend
        get() = MasirApp.backend ?: throw IllegalStateException("engine init failed")

    /** اگر کاربر هنوز اجازهٔ VPN نداده، اینتنت رضایت را برمی‌گرداند. */
    fun consentIntent(): Intent? = GoBackend.VpnService.prepare(context)

    /** WARP تعیین کشور نمی‌پذیرد؛ اگر کاربر کشور مشخص کرده، وعدهٔ صادقانه فقط تونل موزیلاست. */
    override fun canServe(location: VpnLocation?): Boolean = info.available && location == null

    override suspend fun locations(): List<VpnLocation> = emptyList()

    override suspend fun prepare() = withContext(Dispatchers.IO) {
        if (consentIntent() != null) throw IllegalStateException("vpn permission needed")
        if (prefs.warpAccount == null) {
            try {
                register()
                trace.event(info.id, "دستگاه ناشناس ثبت شد", "anonymous device registered")
            } catch (e: Exception) {
                // یک بار دیگر امتحان کن؛ اگر باز نشد خطا با نامِ مرحله صادقانه بگو
                try {
                    register()
                    trace.event(info.id, "دستگاه ناشناس ثبت شد (تلاش دوم)", "registered (attempt 2)")
                } catch (e2: Exception) {
                    throw IllegalStateException(
                        "ثبت‌نام WARP مسدود شد — API کلادفلر پاسخ نمی‌دهد (${e2.message ?: "timeout"})",
                    )
                }
            }
        }
        Unit
    }

    override suspend fun start(location: VpnLocation?) = withContext(Dispatchers.IO) {
        val account = prefs.warpAccount?.let(::parseAccount) ?: throw IllegalStateException("no registration")

        // چرخش پورت: پورتِ موفق قبلی اول؛ بعد بقیه به ترتیب
        val lastGood = prefs.warpLastGoodPort
        val candidates = (if (lastGood > 0 && account.ports.contains(lastGood)) intArrayOf(lastGood) else IntArray(0)) +
            account.ports.filter { it != lastGood }.toIntArray()
        val port = candidates[attemptCounter % candidates.size]
        attemptCounter++
        activePort = port
        trace.event(info.id, "پورت UDP: $port", "UDP port: $port")

        val ifaceBuilder = com.wireguard.config.Interface.Builder()
            .addAddress(InetNetwork.parse("${account.v4}/32"))
            .addAddress(InetNetwork.parse("${account.v6}/128"))
            .addDnsServer(java.net.InetAddress.getByName("1.1.1.1"))
            .addDnsServer(java.net.InetAddress.getByName("8.8.8.8"))
            .setMtu(1280)
            .setKeyPair(KeyPair(account.private))

        // اسپلیت تونلینگ واقعی روی همهٔ اپ‌های نصب‌شده
        val apps = prefs.splitApps
        if (apps.isNotEmpty()) {
            if (prefs.splitMode == "include") ifaceBuilder.includeApplications(apps)
            else ifaceBuilder.excludeApplications(apps)
        }

        val peer = com.wireguard.config.Peer.Builder()
            .setPublicKey(Key.fromBase64(account.peerKey))
            .addAllowedIp(InetNetwork.parse("0.0.0.0/0"))
            .addAllowedIp(InetNetwork.parse("::/0"))
            .setEndpoint(InetEndpoint.parse("${account.endpointIp}:$port"))
            .setPersistentKeepalive(25)
            .build()
        val config = Config.Builder().setInterface(ifaceBuilder.build()).addPeer(peer).build()

        val t = object : Tunnel {
            override fun getName() = "masir-warp"
            override fun onStateChange(newState: Tunnel.State) {}
        }
        tunnel = t
        val state = backend.setState(t, Tunnel.State.UP, config)
        if (state != Tunnel.State.UP) throw IllegalStateException("tunnel did not come up")
    }

    /**
     * پروب واقعی: تا زمانی که رله حتی یک بایت نفرستاده، تونل زنده نیست.
     * (قبلاً همیشه true بود و کنترلر هم پروب واقعی را صدا نمی‌زد؛ همین باعث
     * می‌شد روی شبکه‌های سیاه‌چالهٔ UDP اپ «متصل» را نشان دهد و کار نکند.)
     */
    override suspend fun probe(): Boolean {
        val t = tunnel ?: return false
        val st = runCatching { backend.getStatistics(t) }.getOrNull() ?: return false
        return st.totalRx() > 0
    }

    override suspend fun stop() = withContext(Dispatchers.IO) {
        tunnel?.let { runCatching { backend.setState(it, Tunnel.State.DOWN, null) } }
        tunnel = null
        Unit
    }

    override fun stats(): LongArray {
        val t = tunnel ?: return longArrayOf(0, 0)
        val st = runCatching { backend.getStatistics(t) }.getOrNull()
        val rx = st?.totalRx() ?: 0L
        val tx = st?.totalTx() ?: 0L
        // اگر داده واقعی در جریان است، این پورت «جواب می‌دهد»؛ برای اتصال بعدی اول امتحانش کن
        if (tx > 0 && activePort > 0 && prefs.warpLastGoodPort != activePort) {
            prefs.warpLastGoodPort = activePort
        }
        return longArrayOf(rx, tx)
    }

    // ---------- ثبت‌نام دستگاه ناشناس ----------

    data class Account(
        val private: Key,
        val v4: String,
        val v6: String,
        val peerKey: String,
        val endpointIp: String,
        val ports: IntArray,
    )

    private fun parseAccount(raw: String): Account {
        val o = JSONObject(raw)
        val portsJson = o.optJSONArray("ports")
        val ports = if (portsJson != null && portsJson.length() > 0)
            IntArray(portsJson.length()) { portsJson.optInt(it, 2408) }
        else DEFAULT_PORTS
        return Account(
            private = Key.fromBase64(o.getString("priv")),
            v4 = o.getString("v4"),
            v6 = o.getString("v6"),
            peerKey = o.getString("peer"),
            endpointIp = o.getString("ip"),
            ports = ports,
        )
    }

    private fun register() {
        val priv = Key.fromBytes(ByteArray(32).also { SecureRandom().nextBytes(it) })
        val pub = KeyPair(priv).publicKey

        val body = JSONObject().apply {
            put("key", pub.toBase64())
            put("install_id", "")
            put("fcm_token", "")
            put("tos", Instant.now().toString())
            put("type", "Android")
            put("model", "Masir")
            put("locale", "en_US")
        }
        val conn = URL(REG_URL).openConnection() as HttpsURLConnection
        conn.requestMethod = "POST"
        conn.connectTimeout = 8000
        conn.readTimeout = 8000
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/json")
        conn.setRequestProperty("Accept", "application/json")
        conn.setRequestProperty("User-Agent", "1.1.1.1/6.33")
        conn.outputStream.use { it.write(body.toString().toByteArray()) }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val resp = stream?.bufferedReader()?.readText().orEmpty()
        conn.disconnect()
        if (code !in 200..299) throw IllegalStateException("registration HTTP $code")

        val r = JSONObject(resp)
        val cfg = r.getJSONObject("config")
        val addresses = cfg.getJSONObject("interface").getJSONObject("addresses")
        val peer = cfg.getJSONArray("peers").getJSONObject(0)
        val endpoint = peer.getJSONObject("endpoint")
        // endpoint.v4 مثل "162.159.192.8:0" است؛ پورت‌های واقعی در ports[] (2408/500/1701/4500)
        val portsJson = endpoint.optJSONArray("ports")
        val ports = if (portsJson != null && portsJson.length() > 0)
            IntArray(portsJson.length()) { portsJson.optInt(it, 2408) }
        else DEFAULT_PORTS
        val v4ep = endpoint.optString("v4", "162.159.192.1:0")
        val ip = if (v4ep.contains(".")) v4ep.substringBefore(":") else "162.159.192.1"
        val acc = JSONObject().apply {
            put("priv", priv.toBase64())
            put("v4", addresses.getString("v4"))
            put("v6", addresses.getString("v6"))
            put("peer", peer.getString("public_key"))
            put("ip", ip)
            put("ports", JSONArray().also { a -> ports.forEach { a.put(it) } })
        }
        prefs.warpAccount = acc.toString()
    }

    companion object {
        // نسخهٔ عمومی کلاینت 1.1.1.1 — همان مسیری که کلاینت رسمی و ابزارهای متن‌باز استفاده می‌کنند
        const val REG_URL = "https://api.cloudflareclient.com/v0a2158/reg"

        /** پورت‌های استاندارد سرویس WARP — اگر پاسخ API فاقد فهرست بود. */
        val DEFAULT_PORTS = intArrayOf(2408, 500, 1701, 4500)
    }
}
