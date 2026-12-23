package app.masir.ui

import android.content.Intent
import android.os.Bundle
import android.provider.Settings as AndroidSettings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.masir.core.ConnectTrace
import app.masir.core.FailoverController
import app.masir.engine.MozillaEngine
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

class MainActivity : ComponentActivity() {
    private val vm: MasirViewModel by viewModels()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MasirTheme { MasirApp(vm) } }
    }
}

@Composable
fun MasirApp(vm: MasirViewModel) {
    val dir = if (vm.lang == "fa") LayoutDirection.Rtl else LayoutDirection.Ltr
    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        vm.consentHandled(r.resultCode == android.app.Activity.RESULT_OK)
    }
    // اتصال خودکار هنگام باز شدن اپ (اگر در تنظیمات فعال باشد)
    LaunchedEffect(Unit) {
        val i = vm.autoConnectIfNeeded()
        if (i != null) consent.launch(i)
    }
    CompositionLocalProvider(LocalLayoutDirection provides dir) {
        Scaffold(containerColor = MasirColors.Navy, bottomBar = { MasirDock(vm) }) { pad ->
            Box(Modifier.padding(pad)) {
                when (vm.tab) {
                    0 -> HomeScreen(vm, consent)
                    1 -> LocationsScreen(vm)
                    2 -> AppsScreen(vm)
                    else -> SettingsScreen(vm)
                }
            }
        }
    }
}

// ---------- header ----------

@Composable
fun Header(vm: MasirViewModel) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(
                shape = RoundedCornerShape(11.dp),
                color = MasirColors.TealDeep,
                modifier = Modifier.size(34.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("مسیر", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.width(10.dp))
            Column {
                Text(vm.t("appName"), color = MasirColors.Text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text(vm.t("appSub"), color = MasirColors.Muted, fontSize = 10.sp)
            }
        }
        Surface(
            shape = CircleShape,
            color = MasirColors.Card,
            border = androidx.compose.foundation.BorderStroke(1.dp, MasirColors.Line),
            modifier = Modifier.clickable { vm.toggleLang() },
        ) {
            Text(vm.t("langBtn"), color = MasirColors.Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp))
        }
    }
}

// ---------- dock ----------

@Composable
fun MasirDock(vm: MasirViewModel) {
    Surface(color = Color(0xFF0C1426)) {
        Row(
            Modifier.fillMaxWidth().padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceAround,
        ) {
            DockItem(vm, 0, Icons.Filled.Home, vm.t("dHome"))
            DockItem(vm, 1, Icons.Filled.LocationOn, vm.t("dLoc"))
            DockItem(vm, 2, Icons.Filled.List, vm.t("dApps"))
            DockItem(vm, 3, Icons.Filled.Settings, vm.t("dSet"))
        }
    }
}

@Composable
fun DockItem(vm: MasirViewModel, index: Int, icon: androidx.compose.ui.graphics.vector.ImageVector, label: String) {
    val on = vm.tab == index
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable { vm.goTab(index) }.padding(horizontal = 14.dp, vertical = 4.dp),
    ) {
        Icon(icon, label, tint = if (on) MasirColors.Teal else MasirColors.Muted, modifier = Modifier.size(22.dp))
        Text(label, color = if (on) MasirColors.Teal else MasirColors.Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}

// ---------- home ----------

@Composable
fun HomeScreen(vm: MasirViewModel, consent: androidx.activity.compose.ManagedActivityResultLauncher<android.content.Intent, androidx.activity.result.ActivityResult>) {
    val state by vm.controller.state.collectAsState()
    val stats by vm.controller.stats.collectAsState()
    val traceVer by vm.controller.traceVersion.collectAsState()
    var trace by remember { mutableStateOf(listOf<ConnectTrace.Event>()) }
    LaunchedEffect(traceVer) { trace = vm.traceSnapshot() }
    val connected = state is FailoverController.MasirState.Connected
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(connected) {
        if (connected) while (isActive) { delay(1000); tick++ }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Header(vm)
        val chipTitle = when (val s = state) {
            is FailoverController.MasirState.Connected -> if (vm.lang == "fa") s.locationTitleFa else s.locationTitleEn
            else -> selectedTitle(vm)
        }
        LocationChip(vm, chipTitle)
        Spacer(Modifier.height(24.dp))
        RingWithButton(vm, state, consent)
        Spacer(Modifier.height(20.dp))
        StateText(vm, state)
        if (connected) {
            Spacer(Modifier.height(10.dp))
            SpeedRow(vm, stats)
        }
        Spacer(Modifier.height(12.dp))
        if (trace.isNotEmpty()) TraceCard(vm, trace)
        if (connected) {
            Spacer(Modifier.height(14.dp))
            StatsGrid(vm, state as FailoverController.MasirState.Connected, stats, tick)
        }
    }
}

@Composable
fun SpeedRow(vm: MasirViewModel, stats: FailoverController.Stats) {
    Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        Text(
            "↓ " + fmtRate(stats.rxRate).faDigits(vm.lang),
            color = MasirColors.Teal, fontSize = 12.sp, fontWeight = FontWeight.Bold,
        )
        Text(
            "↑ " + fmtRate(stats.txRate).faDigits(vm.lang),
            color = MasirColors.Teal, fontSize = 12.sp, fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
fun selectedTitle(vm: MasirViewModel): String =
    if (vm.lang == "fa") vm.selected.titleFa else vm.selected.titleEn

@Composable
fun LocationChip(vm: MasirViewModel, title: String) {
    Surface(
        shape = CircleShape,
        color = MasirColors.Card,
        border = androidx.compose.foundation.BorderStroke(1.dp, MasirColors.Line),
        modifier = Modifier.clickable { vm.goTab(1) },
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (vm.selected.countryCode == "AUTO") "✳" else vm.selected.flagEmoji,
                fontSize = 15.sp,
            )
            Spacer(Modifier.width(8.dp))
            Text(title, color = MasirColors.Text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            if (vm.selected.countryCode != "AUTO") {
                Spacer(Modifier.width(6.dp))
                Text(vm.selected.countryCode, color = MasirColors.Muted, fontSize = 10.sp)
            }
            Spacer(Modifier.width(6.dp))
            Text(if (vm.lang == "fa") "▾" else "▴", color = MasirColors.Muted, fontSize = 11.sp)
        }
    }
}

@Composable
fun RingWithButton(
    vm: MasirViewModel,
    state: FailoverController.MasirState,
    consent: androidx.activity.compose.ManagedActivityResultLauncher<android.content.Intent, androidx.activity.result.ActivityResult>,
) {
    val busy = state is FailoverController.MasirState.Connecting
    val on = state is FailoverController.MasirState.Connected
    val progress by animateFloatAsState(
        targetValue = if (on) 1f else if (busy) 0.42f else 0f,
        animationSpec = tween(durationMillis = 700), label = "ring",
    )
    val ringColor = if (on) MasirColors.Teal else if (busy) MasirColors.Amber else MasirColors.Muted
    Box(Modifier.size(246.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(246.dp)) {
            val stroke = 7.dp.toPx()
            drawArc(
                color = MasirColors.Line, startAngle = -90f, sweepAngle = 360f, useCenter = false,
                style = Stroke(stroke, cap = StrokeCap.Round),
            )
            drawArc(
                color = ringColor, startAngle = -90f, sweepAngle = 360f * progress, useCenter = false,
                style = Stroke(stroke, cap = StrokeCap.Round),
            )
        }
        Surface(
            shape = CircleShape,
            color = MasirColors.Card2,
            modifier = Modifier.size(178.dp).clickable {
                if (on || busy) vm.disconnect()
                else {
                    val i = vm.connectClicked()
                    if (i != null) consent.launch(i)
                }
            },
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Icon(
                    if (on || busy) Icons.Filled.Close else Icons.Filled.PlayArrow,
                    null,
                    tint = ringColor,
                    modifier = Modifier.size(34.dp),
                )
                Text(
                    if (on || busy) vm.t("btnStop") else vm.t("btnConnect"),
                    color = MasirColors.Text, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                )
                Text(
                    if (on || busy) vm.t("btnStopSub") else vm.t("btnConnectSub"),
                    color = MasirColors.Muted, fontSize = 10.sp,
                )
            }
        }
    }
}

@Composable
fun StateText(vm: MasirViewModel, state: FailoverController.MasirState) {
    val (title, sub, color) = when (state) {
        is FailoverController.MasirState.Connecting -> Triple(
            (if (vm.lang == "fa") state.labelFa else state.labelEn).ifBlank { vm.t("busy") },
            vm.t("busySub"), MasirColors.Amber,
        )
        is FailoverController.MasirState.Connected -> Triple(vm.t("done"), vm.t("doneSub"), MasirColors.Teal)
        is FailoverController.MasirState.Failed -> Triple(vm.t("failed"), if (vm.lang == "fa") state.detailFa else state.detailEn, MasirColors.Red)
        else -> Triple(vm.t("idle"), vm.t("idleSub"), MasirColors.Text)
    }
    Text(title, color = color, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    Text(sub, color = MasirColors.Muted, fontSize = 11.sp, textAlign = TextAlign.Center)
}

@Composable
fun TraceCard(vm: MasirViewModel, trace: List<ConnectTrace.Event>) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MasirColors.Card,
        border = androidx.compose.foundation.BorderStroke(1.dp, MasirColors.Line),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp),
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(vm.t("traceTitle"), color = MasirColors.Muted, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            for (e in trace) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
                    Box(
                        Modifier.size(8.dp).background(
                            when (e.ok) { true -> MasirColors.Teal; false -> MasirColors.Red; null -> MasirColors.Muted },
                            CircleShape,
                        )
                    )
                    Spacer(Modifier.width(9.dp))
                    Text(vm.engineTitle(e.engineId), color = MasirColors.Text, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(8.dp))
                    Text(if (vm.lang == "fa") e.messageFa else e.messageEn, color = MasirColors.Muted, fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
fun StatsGrid(vm: MasirViewModel, state: FailoverController.MasirState.Connected, stats: FailoverController.Stats, tick: Int) {
    val dur = if (stats.startedAt > 0) (System.currentTimeMillis() - stats.startedAt) / 1000 else 0
    val durText = String.format(java.util.Locale.US, "%d:%02d", dur / 60, dur % 60).faDigits(vm.lang)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        StatCell(fmtBytes(stats.rx).faDigits(vm.lang), vm.t("rx"), Modifier.weight(1f))
        StatCell(fmtBytes(stats.tx).faDigits(vm.lang), vm.t("tx"), Modifier.weight(1f))
        StatCell(durText, vm.t("dur"), Modifier.weight(1f))
        StatCell(vm.engineTitle(state.engineId), vm.t("engine"), Modifier.weight(1.4f))
    }
}

@Composable
fun StatCell(value: String, label: String, modifier: Modifier = Modifier) {
    Surface(shape = RoundedCornerShape(14.dp), color = MasirColors.Card, border = androidx.compose.foundation.BorderStroke(1.dp, MasirColors.Line), modifier = modifier) {
        Column(Modifier.padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, color = MasirColors.Teal, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(label, color = MasirColors.Muted, fontSize = 9.5.sp)
        }
    }
}

// ---------- locations ----------

@Composable
fun LocationsScreen(vm: MasirViewModel) {
    var query by remember { mutableStateOf("") }
    val pings by vm.pings.collectAsState()
    val pinging by vm.pingsRunning.collectAsState()
    // پینگ‌ها یک‌بار هنگام ورود به صفحه سنجیده می‌شوند؛ با دکمهٔ ↻ بازبینی می‌شوند
    LaunchedEffect(Unit) { if (pings.isEmpty() && !pinging) vm.refreshPings() }

    Column(Modifier.fillMaxSize()) {
        Header(vm)
        Column(Modifier.padding(horizontal = 18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) {
                    Text(vm.t("locH"), color = MasirColors.Text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text(
                        if (pinging) vm.t("pinging") else vm.t("locSub"),
                        color = if (pinging) MasirColors.Teal else MasirColors.Muted, fontSize = 11.sp,
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = MasirColors.Card,
                    border = androidx.compose.foundation.BorderStroke(1.dp, MasirColors.Line),
                    modifier = Modifier.clickable { vm.refreshPings() },
                ) {
                    Row(Modifier.padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.Refresh, vm.t("refresh"),
                            tint = if (pinging) MasirColors.Teal else MasirColors.Muted,
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(vm.t("refresh"), color = MasirColors.Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(vm.t("phSearch"), color = MasirColors.Muted, fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Filled.Search, null, tint = MasirColors.Muted) },
                singleLine = true,
                shape = RoundedCornerShape(13.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MasirColors.Teal,
                    unfocusedBorderColor = MasirColors.Line,
                    cursorColor = MasirColors.Teal,
                    focusedTextColor = MasirColors.Text,
                    unfocusedTextColor = MasirColors.Text,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        val filtered = remember(query, pings) {
            val base = vm.locations.filter {
                query.isBlank() || it.titleEn.contains(query, true) || it.titleFa.contains(query) || it.countryCode.contains(query, true)
            }
            if (pings.isEmpty()) base
            else base.sortedBy { loc ->
                // AUTO همیشه اول؛ بقیه با پینگ (ناشناخته‌ها آخر)
                when {
                    loc.countryCode == "AUTO" -> -1
                    pings[loc.countryCode] != null -> pings[loc.countryCode]!!
                    else -> Int.MAX_VALUE
                }
            }
        }
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
            items(filtered, key = { it.countryCode }) { loc -> LocationRow(vm, loc, pings[loc.countryCode]) }
            item { Spacer(Modifier.height(20.dp)) }
        }
        if (filtered.isEmpty()) Text(vm.t("locEmpty"), color = MasirColors.Muted, fontSize = 12.sp, modifier = Modifier.padding(24.dp))
    }
}

@Composable
fun LocationRow(vm: MasirViewModel, loc: app.masir.engine.VpnLocation, pingMs: Int?) {
    val selected = vm.selected.countryCode == loc.countryCode
    Surface(
        color = if (selected) MasirColors.Card2 else Color.Transparent,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .then(if (loc.disabled) Modifier else Modifier.clickable { vm.select(loc) }),
    ) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (loc.countryCode == "AUTO") "✳" else loc.flagEmoji,
                fontSize = 20.sp,
                modifier = Modifier.width(34.dp),
            )
            Column(Modifier.weight(1f)) {
                Text(
                    if (vm.lang == "fa") loc.titleFa else loc.titleEn,
                    color = if (loc.disabled) MasirColors.Muted else MasirColors.Text,
                    fontSize = 14.sp, fontWeight = FontWeight.Bold,
                )
                Text(loc.titleEn, color = MasirColors.Muted, fontSize = 10.sp)
            }
            // پینگ واقعی سنجیده‌شده از همین شبکه — نه دادهٔ ساختگی
            PingBadge(vm, pingMs, loc.disabled)
            if (loc.disabled) {
                Spacer(Modifier.width(6.dp))
                Surface(shape = CircleShape, color = Color(0x1FF5A623)) {
                    Text(vm.t("offBadge"), color = MasirColors.Amber, fontSize = 9.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp))
                }
            }
            Spacer(Modifier.width(10.dp))
            Box(
                Modifier.size(18.dp).background(if (selected) MasirColors.Teal else Color.Transparent, CircleShape)
                    .border(1.5.dp, if (selected) MasirColors.Teal else MasirColors.Muted.copy(alpha = 0.4f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) Icon(Icons.Filled.Check, null, tint = Color(0xFF04211E), modifier = Modifier.size(11.dp))
            }
        }
    }
}

@Composable
fun PingBadge(vm: MasirViewModel, pingMs: Int?, disabled: Boolean) {
    val (text, color, bg) = when {
        disabled -> Triple("—", MasirColors.Muted, Color(0x00000000))
        pingMs == null -> Triple("—", MasirColors.Muted, Color(0x00000000))
        pingMs < 150 -> Triple(pingMs.toString(), MasirColors.Teal, Color(0x142DD4BF))
        pingMs < 400 -> Triple(pingMs.toString(), MasirColors.Amber, Color(0x1FF5A623))
        else -> Triple(pingMs.toString(), MasirColors.Red, Color(0x14F87171))
    }
    Surface(shape = CircleShape, color = bg) {
        Text(
            if (text == "—") text else text.faDigits(vm.lang),
            color = color, fontSize = 10.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

// ---------- apps (split tunneling) ----------

@Composable
fun AppsScreen(vm: MasirViewModel) {
    var query by remember { mutableStateOf("") }
    val apps by vm.apps.collectAsState()
    LaunchedEffect(Unit) { vm.loadInstalledApps() }

    Column(Modifier.fillMaxSize()) {
        Header(vm)
        Column(Modifier.padding(horizontal = 18.dp)) {
            Text(vm.t("appsH"), color = MasirColors.Text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(vm.t("appsSub"), color = MasirColors.Muted, fontSize = 11.sp)
            Spacer(Modifier.height(10.dp))
            // حالت اسپلیت: حذف این اپ‌ها از تونل / فقط این اپ‌ها در تونل
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ModeChip(vm, "exclude", vm.t("mExclude"), vm.splitMode == "exclude") { vm.chooseSplitMode("exclude") }
                ModeChip(vm, "include", vm.t("mInclude"), vm.splitMode == "include") { vm.chooseSplitMode("include") }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                vm.selectedApps.size.toString() + " " + vm.t("selCount"),
                color = MasirColors.Teal, fontSize = 11.sp, fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(vm.t("phApps"), color = MasirColors.Muted, fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Filled.Search, null, tint = MasirColors.Muted) },
                singleLine = true,
                shape = RoundedCornerShape(13.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MasirColors.Teal,
                    unfocusedBorderColor = MasirColors.Line,
                    cursorColor = MasirColors.Teal,
                    focusedTextColor = MasirColors.Text,
                    unfocusedTextColor = MasirColors.Text,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        val filtered = remember(query, apps) {
            apps.filter { query.isBlank() || it.label.contains(query, true) || it.pkg.contains(query, true) }
        }
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
            items(filtered, key = { it.pkg }) { app ->
                AppRow(vm, app, app.pkg in vm.selectedApps)
            }
            item { Spacer(Modifier.height(20.dp)) }
        }
        if (filtered.isEmpty() && apps.isNotEmpty()) Text(vm.t("appsEmpty"), color = MasirColors.Muted, fontSize = 12.sp, modifier = Modifier.padding(24.dp))
    }
}

@Composable
fun ModeChip(vm: MasirViewModel, mode: String, label: String, on: Boolean, onClick: () -> Unit) {
    Surface(
        shape = CircleShape,
        color = if (on) MasirColors.TealDeep else MasirColors.Card,
        border = androidx.compose.foundation.BorderStroke(1.dp, if (on) MasirColors.Teal else MasirColors.Line),
        modifier = Modifier.clickable { onClick() },
    ) {
        Text(
            label,
            color = if (on) Color.White else MasirColors.Muted,
            fontSize = 11.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
        )
    }
}

@Composable
fun AppRow(vm: MasirViewModel, app: MasirViewModel.MasirAppInfo, selected: Boolean) {
    Surface(
        color = if (selected) MasirColors.Card2 else Color.Transparent,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().clickable { vm.toggleApp(app.pkg) },
    ) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(34.dp).background(MasirColors.Card2, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(app.label.take(1).uppercase(), color = MasirColors.Teal, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(app.label, color = MasirColors.Text, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(app.pkg, color = MasirColors.Muted, fontSize = 9.sp, maxLines = 1)
            }
            if (app.isSystem) {
                Surface(shape = CircleShape, color = Color(0x148CA0B8)) {
                    Text(vm.t("sysApps"), color = MasirColors.Muted, fontSize = 9.sp,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
                }
                Spacer(Modifier.width(8.dp))
            }
            Box(
                Modifier.size(20.dp).background(if (selected) MasirColors.Teal else Color.Transparent, RoundedCornerShape(6.dp))
                    .border(1.5.dp, if (selected) MasirColors.Teal else MasirColors.Muted.copy(alpha = 0.4f), RoundedCornerShape(6.dp)),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) Icon(Icons.Filled.Check, null, tint = Color(0xFF04211E), modifier = Modifier.size(12.dp))
            }
        }
    }
}

// ---------- settings ----------

@Composable
fun SettingsScreen(vm: MasirViewModel) {
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 20.dp)) {
        Header(vm)
        Column(Modifier.padding(horizontal = 18.dp)) {
            Text(vm.t("setH"), color = MasirColors.Text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            Text(vm.t("gCore"), color = MasirColors.Muted, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
            SettingToggle(vm, vm.t("tSmart"), vm.t("dSmart"), vm.prefs.smartMode) { vm.toggleSmart(it) }
            SettingToggle(vm, vm.t("tAuto"), vm.t("dAuto"), vm.prefs.autoConnect) { vm.toggleAutoConnect(it) }
            SettingToggle(vm, vm.t("tKill"), vm.t("dKill"), vm.prefs.killSwitch) { vm.toggleKill(it) }
            SettingAction(vm, vm.t("btnAlwaysOn"), vm.t("dAlwaysOn")) {
                runCatching { context.startActivity(Intent(AndroidSettings.ACTION_VPN_SETTINGS)) }
            }
            SettingToggle(vm, vm.t("tDoh"), vm.t("dDoh"), vm.prefs.doh) { vm.toggleDoh(it) }
            Spacer(Modifier.height(14.dp))
            Text(vm.t("gSplit"), color = MasirColors.Muted, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
            SettingAction(vm, vm.t("btnPickApps"), vm.t("dSplit") + " — " + vm.selectedApps.size + " " + vm.t("selCount")) {
                vm.goTab(2)
            }
            Spacer(Modifier.height(14.dp))
            Text(vm.t("gLocal"), color = MasirColors.Muted, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
            SettingToggle(vm, vm.t("tRoute"), vm.t("dRoute"), vm.prefs.splitTunnel) { vm.toggleSplit(it) }
            SettingToggle(vm, vm.t("tAds"), vm.t("dAds"), vm.prefs.adblock) { vm.toggleAds(it) }
            Spacer(Modifier.height(14.dp))
            Text(vm.t("gEngines"), color = MasirColors.Muted, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
            MozillaCard(vm)
            EngineCard(vm, "warp")
            EngineCard(vm, "xray")
            Spacer(Modifier.height(14.dp))
            Text(vm.t("gDemo"), color = MasirColors.Muted, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
            Surface(shape = RoundedCornerShape(16.dp), color = MasirColors.Card, border = androidx.compose.foundation.BorderStroke(1.dp, MasirColors.Line), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp)) {
                    Text(vm.t("appName") + " v0.2.0", color = MasirColors.Text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Text(vm.t("lic"), color = MasirColors.Muted, fontSize = 11.sp)
                    Text(vm.t("off"), color = MasirColors.Muted, fontSize = 11.sp)
                    Spacer(Modifier.height(6.dp))
                    Text(vm.t("vNote"), color = MasirColors.Teal, fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
fun SettingToggle(vm: MasirViewModel, title: String, desc: String, initial: Boolean, onChange: (Boolean) -> Unit) {
    var on by remember(title) { mutableStateOf(initial) }
    Surface(shape = RoundedCornerShape(16.dp), color = MasirColors.Card, border = androidx.compose.foundation.BorderStroke(1.dp, MasirColors.Line), modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, color = MasirColors.Text, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                Text(desc, color = MasirColors.Muted, fontSize = 10.5.sp)
            }
            Switch(
                checked = on,
                onCheckedChange = { on = it; onChange(it) },
                colors = SwitchDefaults.colors(checkedTrackColor = MasirColors.TealDeep, checkedThumbColor = Color.White, uncheckedTrackColor = MasirColors.Muted.copy(alpha = 0.2f)),
            )
        }
    }
}

@Composable
fun SettingAction(vm: MasirViewModel, title: String, desc: String, onClick: () -> Unit) {
    Surface(shape = RoundedCornerShape(16.dp), color = MasirColors.Card, border = androidx.compose.foundation.BorderStroke(1.dp, MasirColors.Line), modifier = Modifier.fillMaxWidth().padding(top = 8.dp).clickable { onClick() }) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, color = MasirColors.Teal, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                Text(desc, color = MasirColors.Muted, fontSize = 10.5.sp)
            }
            Text(if (vm.lang == "fa") "‹" else "›", color = MasirColors.Muted, fontSize = 16.sp)
        }
    }
}

/** کارت موتور موزیلا — وضعیت واقعی نشست از guardian API، با دکمه‌های لاگین/بررسی/خروج. */
@Composable
fun MozillaCard(vm: MasirViewModel) {
    val context = LocalContext.current
    val loginLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == android.app.Activity.RESULT_OK) {
            val token = r.data?.getStringExtra("token").orEmpty()
            if (token.isNotBlank()) vm.onMozillaLoginResult(token, r.data?.getStringExtra("email").orEmpty())
        }
    }
    val st = vm.mzState
    Surface(
        shape = RoundedCornerShape(16.dp), color = MasirColors.Card,
        border = androidx.compose.foundation.BorderStroke(1.dp, MasirColors.Line),
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        if (vm.lang == "fa") "تونل موزیلا" else "Mozilla tunnel",
                        color = MasirColors.Text, fontSize = 13.5.sp, fontWeight = FontWeight.Bold,
                    )
                    Text(
                        when (st) {
                            is MozillaEngine.MzState.LoggedOut -> vm.t("mzLoggedOut")
                            is MozillaEngine.MzState.LoggedIn ->
                                if (st.subscriptionActive) vm.t("mzSubOk")
                                else vm.t("mzSubNo")
                        },
                        color = MasirColors.Muted, fontSize = 10.5.sp,
                    )
                }
                Surface(shape = CircleShape, color = when (st) {
                    is MozillaEngine.MzState.LoggedOut -> Color(0x14F5A623)
                    is MozillaEngine.MzState.LoggedIn ->
                        if (st.subscriptionActive) Color(0x140D9488) else Color(0x14F5A623)
                }) {
                    Text(
                        when (st) {
                            is MozillaEngine.MzState.LoggedOut ->
                                if (vm.lang == "fa") "لاگین‌نشده" else "signed out"
                            is MozillaEngine.MzState.LoggedIn ->
                                if (st.subscriptionActive)
                                    (if (vm.lang == "fa") "فعال" else "live")
                                else (if (vm.lang == "fa") "بدون اشتراک" else "no sub")
                        },
                        color = if (st is MozillaEngine.MzState.LoggedIn && st.subscriptionActive)
                            MasirColors.Teal else MasirColors.Amber,
                        fontSize = 10.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            when (st) {
                is MozillaEngine.MzState.LoggedOut -> MzPill(vm, vm.t("mzLogin")) {
                    loginLauncher.launch(android.content.Intent(context, MozillaLoginActivity::class.java))
                }
                is MozillaEngine.MzState.LoggedIn -> Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(st.email, color = MasirColors.Text, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            st.deviceCount.toString().faDigits(vm.lang) + " " + vm.t("mzDevices"),
                            color = MasirColors.Muted, fontSize = 10.5.sp,
                        )
                    }
                    if (vm.mzChecking) Text(vm.t("mzChecking"), color = MasirColors.Teal, fontSize = 10.5.sp)
                    Spacer(Modifier.height(6.dp))
                    Row {
                        MzPill(vm, vm.t("mzCheck")) { vm.refreshMozilla() }
                        Spacer(Modifier.width(8.dp))
                        MzPill(vm, vm.t("mzLogout")) { vm.logoutMozilla() }
                    }
                }
            }
            if (st is MozillaEngine.MzState.LoggedOut) {
                Spacer(Modifier.height(6.dp))
                Text(vm.t("mzRelays"), color = MasirColors.Muted, fontSize = 10.sp)
            }
        }
    }
}

@Composable
fun MzPill(vm: MasirViewModel, title: String, onClick: () -> Unit) {
    Surface(
        shape = CircleShape, color = Color(0x140D9488),
        modifier = Modifier.clickable { onClick() },
    ) {
        Text(
            title, color = MasirColors.Teal, fontSize = 11.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
        )
    }
}

@Composable
fun EngineCard(vm: MasirViewModel, id: String) {
    val card = when (id) {
        "mozilla" -> EngineCardInfo(
            "تونل موزیلا", "Mozilla tunnel",
            "۳۳ کشور؛ فعال‌سازی در نسخهٔ 0.2 (لاگین فایرفاکس).",
            "33 countries; goes live in v0.2 (Firefox login).", false,
        )
        "warp" -> EngineCardInfo(
            "WARP کلادفلر", "Cloudflare WARP",
            "بدون ثبت‌نام؛ با چرخش پورت UDP ضدفیلتر.",
            "No signup; UDP port-hopping for filtered networks.", true,
        )
        else -> EngineCardInfo(
            "Xray (کانفیگ شما)", "Xray (your config)",
            "ورود کانفیگ و هستهٔ Go در نسخهٔ 0.3.",
            "Config import and the Go core land in v0.3.", false,
        )
    }
    Surface(shape = RoundedCornerShape(16.dp), color = MasirColors.Card, border = androidx.compose.foundation.BorderStroke(1.dp, MasirColors.Line), modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (vm.lang == "fa") card.titleFa else card.titleEn, color = MasirColors.Text, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                Text(if (vm.lang == "fa") card.noteFa else card.noteEn, color = MasirColors.Muted, fontSize = 10.5.sp)
            }
            Surface(shape = CircleShape, color = if (card.live) Color(0x140D9488) else Color(0x14F5A623)) {
                Text(
                    if (card.live) (if (vm.lang == "fa") "فعال" else "live") else (if (vm.lang == "fa") "به‌زودی" else "soon"),
                    color = if (card.live) MasirColors.Teal else MasirColors.Amber,
                    fontSize = 10.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
    }
}

private data class EngineCardInfo(val titleFa: String, val titleEn: String, val noteFa: String, val noteEn: String, val live: Boolean)

// ---------- helpers ----------

fun fmtBytes(b: Long): String {
    val v = b / 1048576.0
    return if (v >= 100) String.format(java.util.Locale.US, "%.0f", v) else String.format(java.util.Locale.US, "%.1f", v)
}

/** سرعت لحظه‌ای — از اختلاف بایت‌های واقعی هر ثانیه. */
fun fmtRate(bytesPerSec: Long): String {
    if (bytesPerSec <= 0) return "0 KB/s"
    val kb = bytesPerSec / 1024.0
    return if (kb >= 1024) String.format(java.util.Locale.US, "%.1f MB/s", kb / 1024)
    else String.format(java.util.Locale.US, "%.0f KB/s", kb)
}

fun String.faDigits(lang: String): String =
    if (lang != "fa") this else this.map { c -> if (c in '0'..'9') ('۰' + (c - '0')) else c }.joinToString("")
