package app.masir.engine

import android.content.Context
import android.provider.Settings
import app.masir.core.ConnectTrace
import app.masir.core.PrefsRepository
import com.wireguard.android.backend.GoBackend
import com.wireguard.android.backend.Tunnel
import com.wireguard.config.Config
import com.wireguard.config.InetEndpoint
import com.wireguard.config.InetNetwork
import com.wireguard.crypto.Key
import com.wireguard.crypto.KeyPair
import java.security.SecureRandom
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * تونل موزیلا — v0.2 فعال شد؛ بازسازی صادقانهٔ جریان کلاینت رسمی mozilla-vpn-client:
 *
 *  لاگین فایرفاکس (PKCE) → ثبت دستگاه با کلید WG همین گوشی → گرفتن نقشهٔ رله‌ها از guardian
 *  → تونل WireGuard واقعی (GoBackend) به رلهٔ انتخابی آن کشور.
 *
 * صادق‌گویی، شرط پروژه است: بدون لاگین، اپ «لاگین لازم است» می‌گوید؛ اگر اشتراک
 * Mozilla VPN فعال نباشد، «اشتراک لازم است» می‌گوید — هرگز وانمود نمی‌کند وصل است.
 */
class MozillaEngine(
    private val context: Context,
    private val prefs: PrefsRepository,
    private val trace: ConnectTrace,
) : MasirEngine {

    override val info = EngineInfo(
        id = "mozilla",
        titleFa = "تونل موزیلا",
        titleEn = "Mozilla tunnel",
        supportsLocation = true,
        noteFa = "لاگین فایرفاکس + اشتراک فعال Mozilla VPN؛ رله‌های واقعی guardian API.",
        noteEn = "Firefox login + active Mozilla VPN subscription; real guardian relays.",
        available = true,
        priority = 10,
    )

    private var tunnel: Tunnel? = null
    private val rnd = SecureRandom()

    private val backend: GoBackend
        get() = app.masir.MasirApp.backend ?: throw IllegalStateException("engine init failed")

    // ---------- نشست برای UI ----------

    sealed interface MzState {
        data object LoggedOut : MzState
        data class LoggedIn(
            val email: String,
            val displayName: String,
            val subscriptionActive: Boolean,
            val deviceCount: Int,
            val maxDevices: Int,
        ) : MzState
    }

    /** وضعیت نشست از کش محلی — بدون تماس شبکه؛ UI همین را نشان می‌دهد. */
    fun sessionState(): MzState {
        val token = prefs.mozillaToken ?: return MzState.LoggedOut
        val acc = prefs.mozillaAccount?.let { runCatching { JSONObject(it) }.getOrNull() }
            ?: return MzState.LoggedOut
        return MzState.LoggedIn(
            email = acc.optString("email", ""),
            displayName = acc.optString("display_name", ""),
            subscriptionActive = acc.optBoolean("subActive", false),
            deviceCount = acc.optInt("deviceCount", 0),
            maxDevices = acc.optInt("maxDevices", 5),
        )
    }

    fun logout() {
        // شهروند خوب: دستگاه این گوشی را از حساب حذف کن تا سقف ۵ دستگاه آزاد بماند
        val token = prefs.mozillaToken
        val dev = prefs.mozillaDevice?.let { runCatching { JSONObject(it) }.getOrNull() }
        if (token != null && dev != null) {
            val pub = dev.optString("pub", "")
            if (pub.isNotBlank()) MozillaApi.removeDevice(token, pub)
        }
        prefs.mozillaToken = null
        prefs.mozillaAccount = null
        prefs.mozillaDevice = null
        prefs.mozillaServers = null
    }

    /** ذخیرهٔ نتیجهٔ لاگین (از MozillaLoginActivity). */
    fun loginTokenHandled(token: String, user: MozillaApi.User) {
        prefs.mozillaToken = token
        prefs.mozillaAccount = JSONObject()
            .put("email", user.email)
            .put("display_name", user.displayName)
            .put("subActive", user.subscriptionActive)
            .put("deviceCount", 0)
            .put("maxDevices", user.maxDevices)
            .toString()
    }

    /** نوسازی وضعیت اکانت از شبکه — برای دکمهٔ «بررسی وضعیت» در تنظیمات. */
    suspend fun refreshSession(): MzState = withContext(Dispatchers.IO) {
        val token = prefs.mozillaToken ?: return@withContext MzState.LoggedOut
        val acc = try {
            MozillaApi.account(token)
        } catch (e: MozillaApiException) {
            if (e.httpCode == 401) {
                logout()
                return@withContext MzState.LoggedOut
            }
            throw e
        }
        val user = MozillaApi.User.fromJson(acc.optJSONObject("user") ?: JSONObject())
        val devices = acc.optJSONArray("devices") ?: JSONArray()
        prefs.mozillaAccount = JSONObject()
            .put("email", user.email)
            .put("display_name", user.displayName)
            .put("subActive", user.subscriptionActive)
            .put("deviceCount", devices.length())
            .put("maxDevices", user.maxDevices)
            .toString()
        sessionState()
    }

    // ---------- Engine SPI ----------

    /**
     * انتخاب صادقانهٔ مسیر: این موتور فقط وقتی در failover شرکت می‌کند که
     * نشست معتبر (لاگین + اشتراک فعال) در کش باشد؛ چک کامل شبکه در prepare() است.
     */
    override fun canServe(location: VpnLocation?): Boolean {
        if (prefs.mozillaToken == null) return false
        val acc = prefs.mozillaAccount?.let { runCatching { JSONObject(it) }.getOrNull() } ?: return false
        if (!acc.optBoolean("subActive", false)) return false
        if (location == null) return true
        val cached = cachedCountries()
        if (cached.isEmpty()) return true // هنوز کش نداریم؛ prepare() درست تشخیص می‌دهد
        return cached.containsKey(location.countryCode)
    }

    override suspend fun locations(): List<VpnLocation> {
        val cached = cachedCountries()
        if (cached.isEmpty()) return emptyList()
        return cached.map { (code, name) ->
            VpnLocation(code, app.masir.core.ServerlistRepository.faName(code) ?: name, name)
        }.sortedBy { it.titleEn }
    }

    override suspend fun prepare(): Unit = withContext(Dispatchers.IO) {
        val token = prefs.mozillaToken
            ?: throw IllegalStateException("لاگین فایرفاکس لازم است | Firefox login needed")

        // ۱) اکانت: اشتراک فعال؟ دستگاه این گوشی هنوز ثبت است؟
        val acc = try {
            MozillaApi.account(token)
        } catch (e: MozillaApiException) {
            if (e.httpCode == 401) {
                // توکن منقضی — نشست پاک می‌شود تا دکمهٔ لاگین برگردد
                logout()
                throw IllegalStateException("نشست منقضی شده — دوباره لاگین کن | session expired")
            }
            throw IllegalStateException("سرور موزیلا در دسترس نیست — ${e.message}")
        }
        val user = MozillaApi.User.fromJson(acc.optJSONObject("user") ?: JSONObject())
        if (!user.subscriptionActive) {
            throw IllegalStateException(
                "اشتراک Mozilla VPN فعال نیست — این سرویس پولی است | subscription not active"
            )
        }
        val devices = acc.optJSONArray("devices") ?: JSONArray()

        val dev = prefs.mozillaDevice?.let { runCatching { JSONObject(it) }.getOrNull() }
        val myPub = dev?.optString("pub", "").orEmpty()
        var registered = false
        if (myPub.isNotBlank()) {
            for (i in 0 until devices.length()) {
                if (devices.getJSONObject(i).optString("pubkey", "") == myPub) registered = true
            }
        }

        if (!registered) {
            if (devices.length() >= user.maxDevices) {
                throw IllegalStateException(
                    "سقف ${user.maxDevices} دستگاه پر است — از حساب موزیلا یکی را حذف کن | device limit"
                )
            }
            trace.event(info.id, "در حال ثبت دستگاه روی حساب موزیلا", "registering device")
            registerDevice(token, user)
        }

        // ۲) نقشهٔ رله‌ها: کش زیر ۶ ساعت؛ وگرنه تازه از guardian می‌آید
        val srv = prefs.mozillaServers?.let { runCatching { JSONObject(it) }.getOrNull() }
        val fresh = srv != null && (Instant.now().epochSecond - srv.optLong("ts", 0)) < 6 * 3600 &&
            (srv.optJSONArray("countries")?.length() ?: 0) > 0
        if (!fresh) {
            trace.event(info.id, "دریافت نقشهٔ رله‌ها از سرور موزیلا", "fetching relay map")
            val raw = MozillaApi.servers(token)
            prefs.mozillaServers = JSONObject()
                .put("ts", Instant.now().epochSecond)
                .put("countries", raw.optJSONArray("countries") ?: JSONArray())
                .toString()
        }
        Unit
    }

    override suspend fun start(location: VpnLocation?) = withContext(Dispatchers.IO) {
        val account = prefs.mozillaDevice?.let { runCatching { JSONObject(it) }.getOrNull() }
            ?: throw IllegalStateException("دستگاه ثبت نشده")

        // انتخاب کشور: مکانِ درخواستی؛ در AUTO نزدیک‌ترین بر اساس ipinfo
        val countries = cachedRelays()
        if (countries.isEmpty()) throw IllegalStateException("نقشهٔ رله‌ها خالی است — دوباره امتحان کن")
        val requestedCode = if (location != null) location.countryCode
        else autoPickCountryCode(prefs.mozillaToken ?: "", countries.keys.associateWith { it })

        val countryRelays = countries[requestedCode]
            ?: throw IllegalStateException(
                "کشور «${location?.titleEn ?: requestedCode}» در رله‌های حساب شما نیست | country not available"
            )
        val relay = MozillaApi.weightChoose(countryRelays)
            ?: throw IllegalStateException("رله‌ای برای این کشور نیست")
        val port = relay.choosePort()

        trace.event(
            info.id,
            "رلهٔ انتخابی: ${relay.hostname} — پورت $port",
            "relay ${relay.hostname} — port $port",
        )

        val ifaceBuilder = com.wireguard.config.Interface.Builder()
            .addAddress(InetNetwork.parse("${account.getString("v4")}/32"))
            .addAddress(InetNetwork.parse("${account.getString("v6")}/128"))
            .addDnsServer(java.net.InetAddress.getByName(relay.ipv4Gateway))
            .setMtu(1420)
            .setKeyPair(KeyPair(Key.fromBase64(account.getString("priv"))))

        // اسپلیت تونلینگ — همان سیاست مشترک با WARP
        val apps = prefs.splitApps
        if (apps.isNotEmpty()) {
            if (prefs.splitMode == "include") ifaceBuilder.includeApplications(apps)
            else ifaceBuilder.excludeApplications(apps)
        }

        val peer = com.wireguard.config.Peer.Builder()
            .setPublicKey(Key.fromBase64(relay.publicKey))
            .addAllowedIp(InetNetwork.parse("0.0.0.0/0"))
            .addAllowedIp(InetNetwork.parse("::/0"))
            .setEndpoint(InetEndpoint.parse("${relay.ipv4AddrIn}:$port"))
            .setPersistentKeepalive(25)
            .build()
        val config = Config.Builder().setInterface(ifaceBuilder.build()).addPeer(peer).build()

        val t = object : Tunnel {
            override fun getName() = "masir-mozilla"
            override fun onStateChange(newState: Tunnel.State) {}
        }
        tunnel = t
        val state = backend.setState(t, Tunnel.State.UP, config)
        if (state != Tunnel.State.UP) throw IllegalStateException("tunnel did not come up")
    }

    /** پروب سریع: اگر حتی یک بایت از رله نرسیده باشد، هندشیک/دیتا زنده نیست. */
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
        val st = runCatching { backend.getStatistics(t) }.getOrNull() ?: return longArrayOf(0, 0)
        return longArrayOf(st.totalRx(), st.totalTx())
    }

    // ---------- داخلی ----------

    /** ثبت دستگاه با کلید WG تازه‌ی همین گوشی — مطابق TaskAddDevice رسمی. */
    private fun registerDevice(token: String, user: MozillaApi.User) {
        val priv = Key.fromBytes(ByteArray(32).also { rnd.nextBytes(it) })
        val pub = KeyPair(priv).publicKey
        val uniqueId = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
            ?.takeIf { it.isNotBlank() } ?: java.util.UUID.randomUUID().toString()
        val deviceName = android.os.Build.MODEL?.takeIf { it.isNotBlank() } ?: "Masir"

        val created = MozillaApi.createDevice(token, deviceName, uniqueId, pub.toBase64())
        val v4 = created.optString("ipv4_address", "")
        val v6 = created.optString("ipv6_address", "")
        if (v4.isBlank()) throw IllegalStateException("سرور موزیلا آدرس تونل نداد — دوباره امتحان کن")
        prefs.mozillaDevice = JSONObject()
            .put("priv", priv.toBase64())
            .put("pub", pub.toBase64())
            .put("v4", v4)
            .put("v6", v6)
            .put("uniqueId", uniqueId)
            .toString()
        // کش اکانت را هم به‌روز کن تا UI تعداد دستگاه‌ها را ببیند
        val acc = prefs.mozillaAccount?.let { runCatching { JSONObject(it) }.getOrNull() }
        if (acc != null) {
            acc.put("deviceCount", acc.optInt("deviceCount", 0) + 1)
            acc.put("maxDevices", user.maxDevices)
            prefs.mozillaAccount = acc.toString()
        }
    }

    /** کش رله‌ها: {"ts":…, "countries":[…]} → کد کشور به فهرست رله‌های واقعی. */
    private fun cachedRelays(): Map<String, List<MozillaApi.Relay>> {
        val srv = prefs.mozillaServers?.let { runCatching { JSONObject(it) }.getOrNull() } ?: return emptyMap()
        val raw = JSONObject().put("countries", srv.optJSONArray("countries") ?: JSONArray())
        return MozillaApi.parseServers(raw.toString()).associate { it.code to it.relays }
    }

    /** کش کشورها: {"ts":…, "countries":[…]} → کد به نام. */
    private fun cachedCountries(): Map<String, String> {
        val srv = prefs.mozillaServers?.let { runCatching { JSONObject(it) }.getOrNull() } ?: return emptyMap()
        val arr = srv.optJSONArray("countries") ?: return emptyMap()
        val map = LinkedHashMap<String, String>()
        for (i in 0 until arr.length()) {
            val c = arr.getJSONObject(i)
            val code = c.optString("code", "").uppercase()
            if (code.length == 2 && !map.containsKey(code)) map[code] = c.optString("name", code)
        }
        return map
    }

    /** AUTO: با ipinfo کشور فعلی را بپرس؛ اگر در فهرست نبود، اولین کشور فهرست. */
    private fun autoPickCountryCode(token: String, countries: Map<String, String>): String = try {
        val info = MozillaApi.ipinfo(token)
        val hint = info.optString("country", "").uppercase()
        if (hint.length == 2 && countries.containsKey(hint)) hint else countries.keys.first()
    } catch (_: Exception) {
        countries.keys.first()
    }
}
