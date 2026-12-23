package app.masir.engine

import android.util.Base64
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.security.SecureRandom
import org.json.JSONArray
import org.json.JSONObject

/**
 * لایهٔ API موزیلا — دقیقاً همان پروتکل کلاینت رسمی متن‌باز mozilla-vpn-client
 * (MPL-2.0) که اینجا بازسازی شده؛ هیچ endpoint ابداعی وجود ندارد:
 *
 *  ۱) لاگین با PKCE: مرورگر → /api/v2/vpn/login/android → ریدایرکت به 127.0.0.1:port با ?code=
 *  ۲) تبادل کد:   POST /api/v2/vpn/login/verify  {code, code_verifier} → {user, token}
 *  ۳) اکانت:      GET  /api/v1/vpn/account        → user + devices
 *  ۴) دستگاه:     POST /api/v1/vpn/device         {name, unique_id, pubkey} → 201 + ipv4/ipv6
 *  ۵) سرورها:     GET  /api/v1/vpn/servers        → countries/cities/servers
 *
 * نکتهٔ صادقانه: سرویس Mozilla VPN اشتراک پولی می‌خواهد؛ اگر
 * subscriptions.vpn.active=false باشد این لایه خطای شفاف می‌دهد، نه وانمودکردنِ اتصال.
 */
object MozillaApi {

    const val BASE = "https://vpn.mozilla.org"

    /** UA هم‌شکل کلاینت رسمی (NetworkManager::userAgent) — سرور بر اساس آن فلو را می‌چیند. */
    const val UA = "MozillaVPN/2.26.1 (Masir; sys:android)"

    /** پورت محلی که فلو لاگین به آن redirect می‌کند — فقط به‌عنوان نشانه در URL؛
     *  در اپ به‌جای HTTP-server واقعی، WebView همین ریدایرکت را رهگیری می‌کند. */
    const val LOGIN_PORT = 7897

    // ---------- PKCE (همان الگوریتم AuthenticationListener::generatePkceCodes) ----------

    /** verifier: ۱۲۸ نویسه از همین الفبای رسمی؛ challenge: SHA-256 → base64url. */
    fun generatePkce(): Pair<String, String> {
        val range = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._~"
        val rnd = SecureRandom()
        val verifier = StringBuilder(128)
        repeat(128) { verifier.append(range[rnd.nextInt(range.length)]) }
        val hash = MessageDigest.getInstance("SHA-256").digest(verifier.toString().toByteArray(Charsets.US_ASCII))
        val challenge = Base64.encodeToString(hash, Base64.NO_WRAP or Base64.NO_PADDING or Base64.URL_SAFE)
        return verifier.toString() to challenge
    }

    fun loginUrl(challenge: String): String {
        return "$BASE/api/v2/vpn/login/android" +
            "?code_challenge=$challenge" +
            "&code_challenge_method=S256" +
            "&user_agent=" + java.net.URLEncoder.encode(UA, "UTF-8") +
            "&port=$LOGIN_PORT" +
            "&utm_medium=vpn-client" +
            "&utm_source=android-app"
    }

    /** ریدایرکت موفق فلو لاگین — WebView این را رهگیری می‌کند. */
    fun isLoginRedirect(url: String): Boolean =
        url.startsWith("http://127.0.0.1:$LOGIN_PORT") || url.startsWith("http://localhost:$LOGIN_PORT")

    // ---------- تبادل کد → توکن ----------

    class LoginResult(val token: String, val user: User)

    /** POST /api/v2/vpn/login/verify — بدون توکن؛ خودِ تبادل کد ورود است. */
    fun verify(code: String, verifier: String): LoginResult {
        val body = JSONObject().put("code", code).put("code_verifier", verifier)
        val resp = request("POST", "$BASE/api/v2/vpn/login/verify", body, token = null, expected = 200)
        val token = resp.optString("token", "")
        if (token.isBlank()) throw IOException("login verify: no token in response")
        return LoginResult(token, User.fromJson(resp.optJSONObject("user") ?: JSONObject()))
    }

    // ---------- اکانت / دستگاه / سرورها ----------

    /** GET /api/v1/vpn/account — وضعیت اشتراک + فهرست دستگاه‌ها. */
    fun account(token: String): JSONObject =
        request("GET", "$BASE/api/v1/vpn/account", null, token, 200)

    /** POST /api/v1/vpn/device — پاسخ 201 با ipv4_address/ipv6_address اختصاصی. */
    fun createDevice(token: String, name: String, uniqueId: String, pubkey: String): JSONObject {
        val body = JSONObject()
            .put("name", name)
            .put("unique_id", uniqueId)
            .put("pubkey", pubkey)
        return request("POST", "$BASE/api/v1/vpn/device", body, token, 201)
    }

    /** DELETE /api/v1/vpn/device/{pubkey} — برای آزادکردن سقف ۵ دستگاه، با دستور خود کاربر. */
    fun removeDevice(token: String, pubkey: String): Boolean =
        try {
            request("DELETE", "$BASE/api/v1/vpn/device/$pubkey", null, token, 200)
            true
        } catch (_: IOException) {
            false
        }

    /** GET /api/v1/vpn/servers — کل نقشهٔ کشورها/شهرها/رله‌ها. */
    fun servers(token: String): JSONObject =
        request("GET", "$BASE/api/v1/vpn/servers", null, token, 200)

    /** GET /api/v1/vpn/ipinfo — هینت کشور فعلی برای انتخاب خودکار (AUTO). */
    fun ipinfo(token: String): JSONObject =
        request("GET", "$BASE/api/v1/vpn/ipinfo", null, token, 200)

    // ---------- مدل‌ها ----------

    /** مدل User — دقیقاً فیلدهای models/user.cpp رسمی. */
    class User(
        val email: String,
        val displayName: String,
        val maxDevices: Int,
        val subscriptionActive: Boolean,
    ) {
        companion object {
            fun fromJson(o: JSONObject): User {
                // subscriptionNeeded=true یعنی اشتراک فعال نیست
                var active = false
                val subs = o.optJSONObject("subscriptions")
                val vpn = subs?.optJSONObject("vpn")
                if (vpn != null && vpn.optBoolean("active", false)) active = true
                return User(
                    email = o.optString("email", ""),
                    displayName = o.optString("display_name", ""),
                    maxDevices = o.optInt("max_devices", 5),
                    subscriptionActive = active,
                )
            }
        }
    }

    /** یک رلهٔ واقعی از پاسخ servers — فیلدهای utils/models/server.cpp رسمی. */
    class Relay(
        val hostname: String,
        val ipv4AddrIn: String,
        val ipv4Gateway: String,
        val publicKey: String,
        val weight: Int,
        val portRanges: List<IntArray>,
    ) {
        /** choosePort رسمی: انتخاب تصادفی وزنی‌نشده از بازه‌های پورت اعلام‌شده. */
        fun choosePort(rnd: SecureRandom = SecureRandom()): Int {
            if (portRanges.isEmpty()) return 51820
            val total = portRanges.sumOf { (it[1] - it[0] + 1) }
            var r = if (total > 0) rnd.nextInt(total) else 0
            for (rg in portRanges) {
                val len = rg[1] - rg[0] + 1
                if (r < len) return rg[0] + r
                r -= len
            }
            return portRanges[0][0]
        }
    }

    data class CountryRelays(val code: String, val name: String, val relays: List<Relay>)

    /**
     * تجزیهٔ پاسخ servers مطابق utils/models/servercountrymodel.cpp:
     * {countries:[{name, code, cities:[{name, servers:[{hostname, ipv4_addr_in,
     *  ipv4_gateway, public_key, weight, port_ranges}]}]}]}
     */
    fun parseServers(raw: String): List<CountryRelays> {
        val out = ArrayList<CountryRelays>()
        val countries = JSONObject(raw).optJSONArray("countries") ?: return out
        for (i in 0 until countries.length()) {
            val c = countries.getJSONObject(i)
            val code = c.optString("code", "").uppercase()
            val name = c.optString("name", code)
            if (code.length != 2) continue
            val relays = ArrayList<Relay>()
            val cities = c.optJSONArray("cities") ?: JSONArray()
            for (ci in 0 until cities.length()) {
                val servers = cities.getJSONObject(ci).optJSONArray("servers") ?: JSONArray()
                for (si in 0 until servers.length()) {
                    val s = servers.getJSONObject(si)
                    val pub = s.optString("public_key", "")
                    val v4in = s.optString("ipv4_addr_in", "")
                    if (pub.isBlank() || v4in.isBlank()) continue
                    val ranges = ArrayList<IntArray>()
                    val pr = s.optJSONArray("port_ranges") ?: JSONArray()
                    for (ri in 0 until pr.length()) {
                        val pair = pr.optJSONArray(ri) ?: continue
                        if (pair.length() >= 2) ranges.add(intArrayOf(pair.optInt(0), pair.optInt(1)))
                    }
                    relays.add(
                        Relay(
                            hostname = s.optString("hostname", ""),
                            ipv4AddrIn = v4in,
                            ipv4Gateway = s.optString("ipv4_gateway", ""),
                            publicKey = pub,
                            weight = s.optInt("weight", 1),
                            portRanges = ranges,
                        )
                    )
                }
            }
            if (relays.isNotEmpty()) out.add(CountryRelays(code, name, relays))
        }
        return out
    }

    /** weightChooser رسمی: انتخاب وزنی بین رله‌های یک کشور. */
    fun weightChoose(relays: List<Relay>, rnd: SecureRandom = SecureRandom()): Relay? {
        if (relays.isEmpty()) return null
        val sum = relays.sumOf { it.weight.coerceAtLeast(0) } + relays.size
        var r = rnd.nextInt(sum)
        for (relay in relays) {
            val w = relay.weight.coerceAtLeast(0) + 1
            if (r < w) return relay
            r -= w
        }
        return relays.last()
    }

    // ---------- HTTP مشترک ----------

    private fun request(method: String, url: String, body: JSONObject?, token: String?, expected: Int): JSONObject {
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = 12000
                readTimeout = 12000
                setRequestProperty("User-Agent", UA)
                setRequestProperty("Accept", "application/json")
                if (token != null) setRequestProperty("Authorization", "Bearer $token")
                if (body != null) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                }
            }
            if (body != null) conn.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.readText().orEmpty()
            if (code != expected) {
                // پیام خطای سرور guardian اگر در پاسخ بود (apiError رسمی)
                val apiMsg = runCatching { JSONObject(text).optString("error", "") }.getOrNull().orEmpty()
                throw MozillaApiException(code, apiMsg)
            }
            return if (text.isBlank()) JSONObject() else JSONObject(text)
        } finally {
            conn?.disconnect()
        }
    }
}

/** خطای API با کد HTTP — موتور بر اساس آن پیام صادقانهٔ فارسی می‌سازد. */
class MozillaApiException(val httpCode: Int, val apiMessage: String) : IOException(
    "HTTP $httpCode${if (apiMessage.isNotBlank()) " ($apiMessage)" else ""}"
)
