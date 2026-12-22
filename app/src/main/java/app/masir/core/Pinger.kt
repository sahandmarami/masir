package app.masir.core

import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * پینگ واقعی — زمان دست‌دادن TCP به سرورِ واقعی هر لوکیشن.
 * نه دادهٔ ساختگی: اگر سرور از شبکهٔ کاربر در دسترس نباشد، صادقانه «—» می‌ماند.
 */
object Pinger {

    suspend fun ping(host: String, port: Int, timeoutMs: Int = 2500): Int? = withContext(Dispatchers.IO) {
        try {
            val addr = InetAddress.getByName(host) // رزولوشن جدا؛ فقط اتصال زمان‌سنجی می‌شود
            val socket = Socket()
            val t0 = System.nanoTime()
            socket.connect(InetSocketAddress(addr, port), timeoutMs)
            val ms = ((System.nanoTime() - t0) / 1_000_000L).toInt()
            runCatching { socket.close() }
            ms
        } catch (_: Exception) {
            null
        }
    }
}
