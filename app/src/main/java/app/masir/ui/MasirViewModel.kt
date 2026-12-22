package app.masir.ui

import android.app.Application
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import app.masir.core.ConnectTrace
import app.masir.core.FailoverController
import app.masir.core.HealthProbe
import app.masir.core.PrefsRepository
import app.masir.core.ServerlistRepository
import app.masir.engine.EngineRegistry
import app.masir.engine.MozillaEngine
import app.masir.engine.VpnLocation
import app.masir.engine.WarpEngine
import app.masir.engine.XrayEngine

class MasirViewModel(app: Application) : AndroidViewModel(app) {

    val prefs = PrefsRepository(app)
    private val serverlist = ServerlistRepository(app)
    private val trace = ConnectTrace()
    private val probe = HealthProbe { prefs.doh }
    private val registry = EngineRegistry(
        listOf(MozillaEngine(serverlist), WarpEngine(app, prefs, trace), XrayEngine()),
    ) { prefs.lastGoodEngine }

    val controller = FailoverController(registry, trace, prefs, probe)

    /** عنوان موتور برای کارت trace — با زبان فعلی. */
    fun engineTitle(id: String): String {
        val e = registry.byId(id) ?: return t("appName")
        return if (lang == "fa") e.info.titleFa else e.info.titleEn
    }

    val locations: List<VpnLocation> = serverlist.load()
    val warp: WarpEngine get() = registry.byId("warp") as WarpEngine

    var lang by mutableStateOf(prefs.lang); private set
    var tab by mutableIntStateOf(0); private set
    var selected by mutableStateOf(ServerlistRepository.AUTO); private set
    var pendingConsent by mutableStateOf<Intent?>(null); private set

    fun t(key: String) = MasirStrings.t(lang, key)

    fun toggleLang() {
        lang = if (lang == "fa") "en" else "fa"
        prefs.lang = lang
    }

    fun goTab(i: Int) { tab = i }

    fun select(loc: VpnLocation) {
        selected = loc
        tab = 0
    }

    /** اگر رضایت VPN لازم باشد، اینتنت را برمی‌گرداند؛ وگرنه اتصال را شروع می‌کند. */
    fun connectClicked(): Intent? {
        val consent = warp.consentIntent()
        if (consent != null && pendingConsent == null) return consent.also { pendingConsent = it }
        controller.requestConnect(selected.takeIf { it.countryCode != "AUTO" })
        return null
    }

    fun consentHandled(granted: Boolean) {
        pendingConsent = null
        if (granted) controller.requestConnect(selected.takeIf { it.countryCode != "AUTO" })
    }

    fun disconnect() = controller.requestDisconnect()

    fun toggleSmart(v: Boolean) { prefs.smartMode = v }
    fun toggleDoh(v: Boolean) { prefs.doh = v }
    fun toggleKill(v: Boolean) { prefs.killSwitch = v }
    fun toggleSplit(v: Boolean) { prefs.splitTunnel = v }
    fun toggleAds(v: Boolean) { prefs.adblock = v }

    suspend fun traceSnapshot() = trace.snapshot()
}
