package app.masir.core

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** ردیابی گام‌به‌گام اتصال — همان کارتِ «مسیری که امتحان شد» در UI. */
class ConnectTrace {
    data class Event(val ts: Long, val engineId: String, val messageFa: String, val messageEn: String, val ok: Boolean? = null)

    private val buf = ArrayDeque<Event>(64)
    private val mutex = Mutex()

    suspend fun event(engineId: String, messageFa: String, messageEn: String, ok: Boolean? = null) =
        mutex.withLock {
            if (buf.size >= 64) buf.removeFirst()
            buf.addLast(Event(System.currentTimeMillis(), engineId, messageFa, messageEn, ok))
        }

    suspend fun clear() = mutex.withLock { buf.clear() }

    suspend fun snapshot(): List<Event> = mutex.withLock { buf.toList() }
}
