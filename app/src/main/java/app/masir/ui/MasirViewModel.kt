package app.masir.ui

import android.app.Application
import android.content.Intent
import android.content.pm.ApplicationInfo
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.masir.core.ConnectTrace
import app.masir.core.FailoverController
import app.masir.core.HealthProbe
import app.masir.core.Pinger
import app.masir.core.PrefsRepository
import app.masir.core.ServerlistRepository
import app.masir.engine.EngineRegistry
import app.masir.engine.MozillaApi
import app.masir.engine.MozillaApiException
import app.masir.engine.MozillaEngine
import app.masir.engine.VpnLocation
import app.masir.engine.WarpEngine
import app.masir.engine.XrayEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class MasirViewModel(app: Application) : AndroidViewModel(app) {

    val prefs = PrefsRepository(app)
    private val serverlist = ServerlistRepository(app)
    private val trace = ConnectTrace()
    private val probe = HealthProbe { prefs.doh }
    private val registry = EngineRegistry(
        listOf(
            MozillaEngine(app, prefs, trace),
            WarpEngine(app, prefs, trace),
            XrayEngine(),
        ),
    ) { prefs.lastGoodEngine }

    val controller = FailoverController(registry, trace, prefs, probe)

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

    /** عنوان موتور برای کارت trace — با زبان فعلی. */
    fun engineTitle(id: String): String {
        val e = registry.byId(id) ?: return t("appName")
        return if (lang == "fa") e.info.titleFa else e.info.titleEn
    }

    val locations: List<VpnLocation> = serverlist.load()
    val warp: WarpEngine get() = registry.byId("warp") as WarpEngine
    val mozilla: MozillaEngine get() = registry.byId("mozilla") as MozillaEngine

    // ---------- نشست موزیلا ----------

    var mzState by mutableStateOf(mozilla.sessionState()); private set
    var mzChecking by mutableStateOf(false); private set

    /** نتیجهٔ لاگین (از MozillaLoginActivity) → ذخیرهٔ توکن + نوسازی وضعیت اکانت. */
    fun onMozillaLoginResult(token: String, email: String) {
        mozilla.loginTokenHandled(token, MozillaApi.User(email, email, 5, true))
        viewModelScope.launch {
            mzChecking = true
            try { mzState = mozilla.refreshSession() } catch (_: Exception) { mzState = mozilla.sessionState() }
            finally { mzChecking = false }
        }
    }

    /** دکمهٔ «بررسی وضعیت» — تماس واقعی account() برای اطمینان از اشتراک. */
    fun refreshMozilla() {
        viewModelScope.launch {
            mzChecking = true
            try { mzState = mozilla.refreshSession() }
            catch (e: MozillaApiException) {
                if (e.httpCode == 401) mzState = mozilla.sessionState() // توکن منقضی — پاک شده
            }
            catch (_: Exception) { }
            finally { mzChecking = false }
        }
    }

    fun logoutMozilla() {
        mozilla.logout()
        mzState = mozilla.sessionState()
    }

    var lang by mutableStateOf(prefs.lang); private set
    var tab by mutableIntStateOf(0); private set
    var selected by mutableStateOf(ServerlistRepository.AUTO); private set
    var pendingConsent by mutableStateOf<Intent?>(null); private set

    // ---------- پینگ واقعی لوکیشن‌ها ----------
    private val _pings = MutableStateFlow<Map<String, Int?>>(emptyMap())
    val pings: StateFlow<Map<String, Int?>> = _pings.asStateFlow()
    private val _pingsRunning = MutableStateFlow(false)
    val pingsRunning: StateFlow<Boolean> = _pingsRunning.asStateFlow()

    fun refreshPings() {
        if (_pingsRunning.value) return
        _pingsRunning.value = true
        _pings.value = emptyMap()
        viewModelScope.launch {
            try {
                coroutineScope {
                    locations.filter { it.countryCode != "AUTO" && it.serverHost != null }.map { loc ->
                        async(Dispatchers.IO) {
                            val r = Pinger.ping(loc.serverHost!!, loc.serverPort)
                            _pings.update { it + (loc.countryCode to r) }
                        }
                    }.awaitAll()
                }
            } finally {
                _pingsRunning.value = false
            }
        }
    }

    // ---------- اسپلیت تونلینگ واقعی ----------

    data class MasirAppInfo(val label: String, val pkg: String, val isSystem: Boolean)

    private val _apps = MutableStateFlow<List<MasirAppInfo>>(emptyList())
    val apps: StateFlow<List<MasirAppInfo>> = _apps.asStateFlow()
    private var appsLoaded = false
    var selectedApps by mutableStateOf(prefs.splitApps); private set
    var splitMode by mutableStateOf(prefs.splitMode); private set

    fun loadInstalledApps() {
        if (appsLoaded) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val pm = getApplication<Application>().packageManager
                val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                val apps = pm.queryIntentActivities(intent, 0).asSequence()
                    .mapNotNull { ri ->
                        val pkg = ri.activityInfo.packageName
                        if (pkg == getApplication<Application>().packageName) return@mapNotNull null
                        MasirAppInfo(
                            label = ri.loadLabel(pm).toString(),
                            pkg = pkg,
                            isSystem = (ri.activityInfo.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0,
                        )
                    }
                    .sortedBy { it.label.lowercase() }
                    .toList()
                _apps.value = apps
                appsLoaded = true
            } catch (_: Exception) {
                _apps.value = emptyList()
            }
        }
    }

    fun toggleApp(pkg: String) {
        val next = if (pkg in selectedApps) selectedApps - pkg else selectedApps + pkg
        selectedApps = next
        prefs.splitApps = next
    }

    fun chooseSplitMode(mode: String) {
        splitMode = mode
        prefs.splitMode = mode
    }

    // ---------- اتصال ----------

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

    /** اتصال خودکار هنگام باز شدن اپ (اگر فعال باشد). */
    fun autoConnectIfNeeded(): Intent? {
        if (!prefs.autoConnect) return null
        if (controller.state.value !is FailoverController.MasirState.Idle) return null
        val consent = warp.consentIntent()
        if (consent != null && pendingConsent == null) return consent.also { pendingConsent = it }
        controller.requestConnect(selected.takeIf { it.countryCode != "AUTO" })
        return null
    }

    fun disconnect() = controller.requestDisconnect()

    fun toggleSmart(v: Boolean) { prefs.smartMode = v }
    fun toggleDoh(v: Boolean) { prefs.doh = v }
    fun toggleKill(v: Boolean) { prefs.killSwitch = v }
    fun toggleSplit(v: Boolean) { prefs.splitTunnel = v }
    fun toggleAds(v: Boolean) { prefs.adblock = v }
    fun toggleAutoConnect(v: Boolean) { prefs.autoConnect = v }

    suspend fun traceSnapshot() = trace.snapshot()
}
