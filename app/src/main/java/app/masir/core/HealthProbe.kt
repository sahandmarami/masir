package app.masir.core

import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * پروب سلامت — معیار داوری فقط «دادهٔ واقعی» است، نه هندشیک موفق.
 * در شبکه‌هایی که هندشیک را جواب می‌دهند و داده را سیاه‌چاله می‌کنند،
 * یک DoH واقعی روی تونل تنها راه صادقانهٔ فهمیدن وصل بودن است.
 */
class HealthProbe(private val dohEnabled: () -> Boolean) {

    suspend fun check(): Boolean = withContext(Dispatchers.IO) {
        if (dohEnabled()) probeDoh() else probeHttp()
    }

    /** استعلام DoH واقعی؛ تونل 0.0.0.0/0 یعنی این درخواست فقط از تونل می‌گذرد. */
    private fun probeDoh(): Boolean = try {
        val url = URL("https://dns.google/resolve?name=cloudflare.com&type=A")
        val conn = url.openConnection() as HttpURLConnection
        conn.connectTimeout = 4000
        conn.readTimeout = 4000
        conn.setRequestProperty("Accept", "application/dns-json")
        conn.connect()
        val body = conn.inputStream.bufferedReader().readText()
        conn.disconnect()
        val json = JSONObject(body)
        json.optInt("Status", -1) == 0 && json.optJSONArray("Answer") != null
    } catch (_: Exception) {
        false
    }

    /** مسیر پشتیبان: HTTP 204 گوگل. */
    private fun probeHttp(): Boolean = try {
        val conn = URL("https://www.gstatic.com/generate_204").openConnection() as HttpURLConnection
        conn.connectTimeout = 4000
        conn.readTimeout = 4000
        conn.requestMethod = "HEAD"
        conn.connect()
        val ok = conn.responseCode == 204
        conn.disconnect()
        ok
    } catch (_: Exception) {
        false
    }
}
