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
import org.json.JSONObject

/**
 * موتور واقعی نسخهٔ 0.1: تونل WireGuard به WARP کلادفلر.
 * ثبت‌نام دستگاه ناشناس است (نه پنل، نه لاگین) و کلیدها فقط روی همین دستگاه می‌مانند.
 * تعهد پروژه به «بدون کلادفلر» دربارهٔ پنل/وورکر بود؛ WARP موتور یار کمکی است و
 * هیچ حساب، توکن پنل یا وابستگی ورکری ندارد.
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
        noteFa = "بدون ثبت‌نام کار می‌کند؛ انتخاب کشور ندارد (خودکار).",
        noteEn = "Works with no signup; no country selection (auto).",
        available = true,
        priority = 20,
    )

    private var tunnel: Tunnel? = null

    private val backend: GoBackend
        get() = MasirApp.backend

    /** اگر کاربر هنوز اجازهٔ VPN نداده، اینتنت رضایت را برمی‌گرداند. */
    fun consentIntent(): Intent? = GoBackend.VpnService.prepare(context)

    override suspend fun locations(): List<VpnLocation> = emptyList()

    override suspend fun prepare() = withContext(Dispatchers.IO) {
        if (consentIntent() != null) throw IllegalStateException("vpn permission needed")
        if (prefs.warpAccount == null) {
            register()
            trace.event(info.id, "دستگاه ناشناس ثبت شد", "anonymous device registered")
        }
        Unit
    }

    override suspend fun start(location: VpnLocation?) = withContext(Dispatchers.IO) {
        val account = prefs.warpAccount?.let(::parseAccount) ?: throw IllegalStateException("no registration")
        val iface = com.wireguard.config.Interface.Builder()
            .addAddress(InetNetwork.parse("${account.v4}/32"))
            .addAddress(InetNetwork.parse("${account.v6}/128"))
            .addDnsServer(java.net.InetAddress.getByName("1.1.1.1"))
            .addDnsServer(java.net.InetAddress.getByName("8.8.8.8"))
            .setMtu(1280)
            .setKeyPair(KeyPair(account.private))
            .build()
        val peer = com.wireguard.config.Peer.Builder()
            .setPublicKey(Key.fromBase64(account.peerKey))
            .addAllowedIp(InetNetwork.parse("0.0.0.0/0"))
            .addAllowedIp(InetNetwork.parse("::/0"))
            .setEndpoint(InetEndpoint.parse("${account.endpointIp}:${account.endpointPort}"))
            .setPersistentKeepalive(25)
            .build()
        val config = Config.Builder().setInterface(iface).addPeer(peer).build()

        val t = object : Tunnel {
            override fun getName() = "masir-warp"
            override fun onStateChange(newState: Tunnel.State) {}
        }
        tunnel = t
        val state = backend.setState(t, Tunnel.State.UP, config)
        if (state != Tunnel.State.UP) throw IllegalStateException("tunnel did not come up")
    }

    override suspend fun probe(): Boolean = true // پروب سراسری controller معیار داوری است

    override suspend fun stop() = withContext(Dispatchers.IO) {
        tunnel?.let { runCatching { backend.setState(it, Tunnel.State.DOWN, null) } }
        tunnel = null
        Unit
    }

    override fun stats(): LongArray {
        val t = tunnel ?: return longArrayOf(0, 0)
        val st = runCatching { backend.getStatistics(t) }.getOrNull()
        return longArrayOf(st?.totalRx() ?: 0L, st?.totalTx() ?: 0L)
    }

    // ---------- ثبت‌نام دستگاه ناشناس ----------

    data class Account(
        val private: Key,
        val v4: String,
        val v6: String,
        val peerKey: String,
        val endpointIp: String,
        val endpointPort: Int,
    )

    private fun parseAccount(raw: String): Account {
        val o = JSONObject(raw)
        return Account(
            private = Key.fromBase64(o.getString("priv")),
            v4 = o.getString("v4"),
            v6 = o.getString("v6"),
            peerKey = o.getString("peer"),
            endpointIp = o.getString("ip"),
            endpointPort = o.getInt("port"),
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
        // endpoint.v4 مثل "162.159.192.8:0" است؛ پورت واقعی در ports[] (مثلاً 2408)
        val ports = endpoint.optJSONArray("ports")
        val port = if (ports != null && ports.length() > 0) ports.optInt(0, 2408) else 2408
        val v4ep = endpoint.optString("v4", "162.159.192.1:0")
        val ip = if (v4ep.contains(".")) v4ep.substringBefore(":") else "162.159.192.1"
        val acc = JSONObject().apply {
            put("priv", priv.toBase64())
            put("v4", addresses.getString("v4"))
            put("v6", addresses.getString("v6"))
            put("peer", peer.getString("public_key"))
            put("ip", ip)
            put("port", port)
        }
        prefs.warpAccount = acc.toString()
    }

    companion object {
        // نسخهٔ عمومی کلاینت 1.1.1.1 — همان مسیری که کلاینت رسمی و ابزارهای متن‌باز استفاده می‌کنند
        const val REG_URL = "https://api.cloudflareclient.com/v0a2158/reg"
    }
}
