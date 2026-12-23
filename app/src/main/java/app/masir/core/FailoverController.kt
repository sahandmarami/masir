package app.masir.core

import app.masir.engine.EngineRegistry
import app.masir.engine.MasirEngine
import app.masir.engine.VpnLocation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * قلب مسیر: کاربر فقط «در حال اتصال…» را می‌بیند و در پایان یا «متصل» یا یک پیام صادقانهٔ شکست.
 * هر موتور چند بار با تنظیمات متفاوت (چرخش پورت برای دور زدن فیلتر UDP) امتحان می‌شود؛
 * پروب فقط به «دادهٔ واقعی» اعتماد می‌کند.
 */
class FailoverController(
    private val registry: EngineRegistry,
    private val trace: ConnectTrace,
    private val prefs: PrefsRepository,
    private val probe: HealthProbe,
) {
    sealed interface MasirState {
        data object Idle : MasirState
        data class Connecting(val engineId: String, val labelFa: String, val labelEn: String) : MasirState
        data class Connected(
            val engineId: String,
            val labelFa: String,
            val labelEn: String,
            val locationTitleFa: String,
            val locationTitleEn: String,
        ) : MasirState

        data class Failed(val detailFa: String, val detailEn: String) : MasirState
    }

    data class Stats(
        val rx: Long = 0,
        val tx: Long = 0,
        val rxRate: Long = 0,
        val txRate: Long = 0,
        val startedAt: Long = 0,
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow<MasirState>(MasirState.Idle)
    val state: StateFlow<MasirState> = _state.asStateFlow()

    private val _traceVersion = MutableStateFlow(0)
    val traceVersion: StateFlow<Int> = _traceVersion.asStateFlow()

    private val _stats = MutableStateFlow(Stats())
    val stats: StateFlow<Stats> = _stats.asStateFlow()

    private var current: MasirEngine? = null
    private var connectedAt = 0L
    private var monitorJob: Job? = null
    private var statsJob: Job? = null

    fun requestConnect(requested: VpnLocation?) = scope.launch { connect(requested) }

    fun requestDisconnect() = scope.launch { shutdown(fa = "اتصال قطع شد", en = "Disconnected") }

    private suspend fun connect(requested: VpnLocation?) {
        if (_state.value is MasirState.Connecting) return
        shutdownInternal()
        _state.value = MasirState.Connecting("*", "در حال اتصال…", "Connecting…")
        withContext(Dispatchers.IO) { trace.clear() }
        bumpTrace()
        traceGlobal("بهترین مسیر را خودم پیدا می‌کنم", "I will find the best path myself")

        val order = registry.ordered(requested)
        if (order.isEmpty()) {
            // صادق‌گویی: هیچ موتوری این درخواست را نمی‌تواند — وانمود نکن که وصل شد
            val fa = if (requested != null)
                "کشور «${requested.titleFa}» فقط با تونل موزیلا قابل ارائه است — از تنظیمات لاگین کن"
            else "هیچ مسیری در دسترس نبود"
            val en = if (requested != null)
                "“${requested.titleEn}” needs the Mozilla tunnel — log in from settings"
            else "No path was reachable"
            traceGlobal(fa, en)
            _state.value = MasirState.Failed(fa, en)
            shutdownInternal()
            return
        }
        var lastFailFa = "هیچ مسیری در دسترس نبود"
        var lastFailEn = "No path was reachable"

        for (engine in order) {
            var attempt = 1
            while (attempt <= ATTEMPTS_PER_ENGINE) {
                val attemptFa = if (attempt > 1) " (تلاش $attempt)" else ""
                val attemptEn = if (attempt > 1) " (attempt $attempt)" else ""
                _state.value = MasirState.Connecting(
                    engine.info.id,
                    "تلاش با «${engine.info.titleFa}»$attemptFa",
                    "Trying “${engine.info.titleEn}”$attemptEn",
                )
                traceEngine(engine, "اتصال$attemptFa", "connecting$attemptFa")
                try {
                    withContext(Dispatchers.IO) { engine.prepare() }
                    withContext(Dispatchers.IO) { engine.start(if (engine.info.supportsLocation) requested else null) }

                    _state.value = MasirState.Connecting(engine.info.id, "بررسی دادهٔ واقعی…", "checking real traffic…")
                    // داوری فقط با دادهٔ واقعی: پروب موتور (rx از رله) + DoH روی تونل
                    var ok = false
                    repeat(PROBE_ATTEMPTS) {
                        if (withContext(Dispatchers.IO) { engine.probe() } && probe.check()) ok = true
                        else delay(PROBE_INTERVAL_MS)
                    }
                    if (!ok) throw IllegalStateException("probe failed")

                    // ✅ متصل
                    current = engine
                    connectedAt = System.currentTimeMillis()
                    prefs.lastGoodEngine = engine.info.id
                    val locFa = requested?.titleFa ?: "خودکار"
                    val locEn = requested?.titleEn ?: "Auto"
                    traceEngine(engine, "متصل", "connected", ok = true)
                    _state.value = MasirState.Connected(
                        engine.info.id, engine.info.titleFa, engine.info.titleEn, locFa, locEn,
                    )
                    _stats.value = Stats(startedAt = connectedAt)
                    startJobs()
                    return
                } catch (e: Exception) {
                    lastFailFa = "«${engine.info.titleFa}» جواب نداد"
                    lastFailEn = "“${engine.info.titleEn}” failed"
                    traceEngine(
                        engine,
                        "جواب نداد${e.message?.let { " — $it" } ?: ""}",
                        "failed${e.message?.let { " — $it" } ?: ""}",
                        ok = false,
                    )
                    runCatching { engine.stop() }
                }
                attempt++
                if (attempt <= ATTEMPTS_PER_ENGINE && !prefs.smartMode) {
                    traceGlobal(
                        "حالت هوشمند خاموش است؛ چرخش پورت ادامه دارد",
                        "Smart mode is OFF; port rotation continues",
                    )
                }
                delay(RETRY_DELAY_MS)
            }
            if (!prefs.smartMode) break
        }
        _state.value = MasirState.Failed(lastFailFa, lastFailEn)
        shutdownInternal()
    }

    /** نظارت دوره‌ای + بازیابی بی‌سروصدا روی شبکه‌های متغیر. */
    private suspend fun monitorLoop() {
        while (current != null && _state.value is MasirState.Connected) {
            delay(MONITOR_INTERVAL_MS)
            val engine = current ?: return
            val state = _state.value
            if (state is MasirState.Connected) {
                var ok = withContext(Dispatchers.IO) { engine.probe() } && probe.check()
                if (!ok) {
                    // یک شکستِ تک‌لحظه‌ای را نکش؛ دو بار دیگر بپرس
                    repeat(2) {
                        delay(PROBE_INTERVAL_MS)
                        ok = withContext(Dispatchers.IO) { engine.probe() } && probe.check()
                    }
                    if (!ok) {
                        traceGlobal("مسیر قطع شد؛ تعویض بی‌سروصدا…", "path lost; switching silently…")
                        val again = registry.ordered(null).firstOrNull()
                        shutdownInternal()
                        if (again != null) connect(null) else _state.value = MasirState.Failed("اتصال از دست رفت", "connection lost")
                        return
                    }
                }
            }
        }
    }

    private suspend fun shutdown(fa: String, en: String) {
        shutdownInternal()
        traceGlobal(fa, en)
        bumpTrace()
        _state.value = MasirState.Idle
    }

    private fun shutdownInternal() {
        monitorJob?.cancel(); monitorJob = null
        statsJob?.cancel(); statsJob = null
        current?.let { runCatching { scope.launch { withContext(Dispatchers.IO) { it.stop() } } } }
        current = null
    }

    private fun startJobs() {
        monitorJob = scope.launch { monitorLoop() }
        statsJob = scope.launch {
            var prevRx = 0L
            var prevTx = 0L
            var first = true
            while (isActive) {
                val engine = current ?: return@launch
                val s = withContext(Dispatchers.IO) { engine.stats() }
                val rxRate = if (first || s[0] < prevRx) 0L else s[0] - prevRx
                val txRate = if (first || s[1] < prevTx) 0L else s[1] - prevTx
                prevRx = s[0]; prevTx = s[1]; first = false
                _stats.value = Stats(s[0], s[1], rxRate, txRate, connectedAt)
                delay(1000)
            }
        }
    }

    private suspend fun traceGlobal(fa: String, en: String) {
        withContext(Dispatchers.IO) { trace.event("*", fa, en) }
        bumpTrace()
    }

    private suspend fun traceEngine(engine: MasirEngine, fa: String, en: String, ok: Boolean? = null) {
        withContext(Dispatchers.IO) { trace.event(engine.info.id, fa, en, ok) }
        bumpTrace()
    }

    private suspend fun bumpTrace() { _traceVersion.value++ }

    companion object {
        const val PROBE_ATTEMPTS = 3
        const val PROBE_INTERVAL_MS = 4000L
        const val MONITOR_INTERVAL_MS = 15000L

        /** برای هر موتور: ۴ تلاش (چرخش پورت 2408→500→1701→4500 در موتور WARP). */
        const val ATTEMPTS_PER_ENGINE = 4
        const val RETRY_DELAY_MS = 800L
    }
}
