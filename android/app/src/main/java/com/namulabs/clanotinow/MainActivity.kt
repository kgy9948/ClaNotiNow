package com.namulabs.clanotinow

import android.Manifest
import android.annotation.SuppressLint
import android.app.TimePickerDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.*

/**
 * Now 앱(ReNow · DeckNow) 공통 '심플 라이트 · 심플 다크' 팔레트 — DeckNow ui/Theme.kt 와 같은 값.
 * 바탕 · 글자는 무채색, 포인트 색만 ClaNotiNow 초록.
 */
private class Pal(
    val dark: Boolean, val window: Color, val surface: Color, val surface2: Color, val border: Color,
    val text: Color, val sub: Color, val accent: Color, val selBg: Color, val selText: Color,
    val danger: Color, val warn: Color, val good: Color,
)
private fun c(rgb: Long) = Color(0xFF000000 or rgb)
private val SimpleLight = Pal(false, c(0xF5F6FA), c(0xFFFFFF), c(0xF0F1F6), c(0xE3E5EC), c(0x15171C), c(0x6A6F7E),
    c(0x2C7A2E), c(0xE8F3E8), c(0x256827), c(0xDC3545), c(0xD68C00), c(0x2EA043))
private val SimpleDark = Pal(true, c(0x111215), c(0x1B1C21), c(0x24262D), c(0x2E3038), c(0xECECF1), c(0x9A9CAA),
    c(0x3EAB40), c(0x1F2027), c(0xFFFFFF), c(0xFF5D6C), c(0xFFC14D), c(0x46D17E))
/** 켤 때 나오는 'Android 개발자 확인' 안내의 색 (설정 '안내 다시 보기'도 같이 씀) */
private fun warnLook(c: Context) = (if (when (Store.theme) { "dark" -> true; "light" -> false; else -> NowBoot.systemDark(c) }) SimpleDark else SimpleLight).let { FreeDroidWarn.Look(it.surface.toArgb(), it.text.toArgb(), it.sub.toArgb(), it.border.toArgb(), it.accent.toArgb(), 16f) }
private val LocalPal = staticCompositionLocalOf { SimpleDark }
private val Coral = Color(0xFFFF8A5B)
/** 카드 모서리 (DeckNow 12px × 4/3) · 컨트롤 모서리 (8px × 4/3) */
private val CardShape = RoundedCornerShape(16.dp)
private val CtlShape = RoundedCornerShape(11.dp)

private fun scheme(p: Pal) = if (p.dark)
    darkColorScheme(primary = p.accent, onPrimary = c(0x101114), primaryContainer = p.selBg, onPrimaryContainer = p.selText,
        secondary = Coral, background = p.window, onBackground = p.text, surface = p.window, onSurface = p.text,
        surfaceVariant = p.surface2, onSurfaceVariant = p.sub, outline = p.border, outlineVariant = p.border, error = p.danger,
        surfaceContainerHighest = p.surface2)
else lightColorScheme(primary = p.accent, onPrimary = Color.White, primaryContainer = p.selBg, onPrimaryContainer = p.selText,
        secondary = Coral, background = p.window, onBackground = p.text, surface = p.window, onSurface = p.text,
        surfaceVariant = p.surface2, onSurfaceVariant = p.sub, outline = p.border, outlineVariant = p.border, error = p.danger,
        surfaceContainerHighest = Color(0xFFCFD2DC))

/** Now 앱 카드: 흰(다크는 짙은 회색) 면 · 라이트에서만 얇은 테두리 · 제목 */
@Composable
private fun NowCard(title: String? = null, sub: String? = null, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val p = LocalPal.current
    Surface(modifier.fillMaxWidth(), shape = CardShape, color = p.surface,
        border = if (p.dark) null else androidx.compose.foundation.BorderStroke(1.dp, p.border)) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            title?.let { Text(it, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = p.text) }
            sub?.let { Text(it, fontSize = 13.sp, color = p.sub) }
            if (title != null || sub != null) Spacer(Modifier.height(2.dp))
            content()
        }
    }
}


class MainActivity : ComponentActivity() {
    private val notifPerm = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    // 고른 화면 언어 (설정 › 언어 · 처음 설정). '자동'이면 기기 언어 그대로
    override fun attachBaseContext(newBase: Context) { super.attachBaseContext(Store.localize(newBase)) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState); AfterUpdate.seen(this)
        enableEdgeToEdge()
        handleLink(intent)
        // 처음 켰으면 설정 마법사 (열리는 순간 '본 것'으로 쳐서 중간에 닫아도 다시 뜨지 않음). 알림 권한은 마법사 안에서 · 끝날 때 묻는다
        if (!Store.setupDone) { Store.wizardStep = 0; Store.wizardOpen = true; Store.markSetupDone() }
        if (!Store.wizardOpen) askNotif()
        ListenService.start(this)
        ResetAlarm.schedule(this)
        UpdateCheck.init(this); UpdateCheck.cleanup(this)
        setContent {
            val sys = isSystemInDarkTheme()
            val dark = when (Store.theme) { "dark" -> true; "light" -> false; else -> sys }
            // 상태 표시줄 · 내비게이션 바 아이콘도 앱 테마에 맞춘다 (시스템과 다르게 고른 경우)
            DisposableEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT) { dark },
                    navigationBarStyle = SystemBarStyle.auto(0xE6FFFFFF.toInt(), 0x801B1B1B.toInt()) { dark })
                onDispose {}
            }
            val pal = if (dark) SimpleDark else SimpleLight
            val shapes = Shapes(extraSmall = CtlShape, small = CtlShape, medium = CardShape, large = CardShape)
            CompositionLocalProvider(LocalPal provides pal) {
                MaterialTheme(colorScheme = scheme(pal), shapes = shapes) { Surface(Modifier.fillMaxSize(), color = pal.window) { Screen() } }
            }
        }
        NowBoot.play(this, savedInstanceState, when (Store.theme) { "dark" -> true; "light" -> false; else -> NowBoot.systemDark(this) })
        FreeDroidWarn.korean = { resources.configuration.locales[0].language == "ko" }
        FreeDroidWarn.attach(this, savedInstanceState, { warnLook(this) }, ready = { !Store.wizardOpen && !NowBoot.showing })
    }

    // 앱을 보고 있는 동안 · 본 뒤에는 '답 안 한 질문 다시 알리기'를 멈춘다
    override fun onResume() { super.onResume(); visible = true; Store.lastSeen = System.currentTimeMillis() }
    override fun onPause() { visible = false; Store.lastSeen = System.currentTimeMillis(); super.onPause() }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); FreeDroidWarn.newIntent(this, intent); handleLink(intent) }

    private fun handleLink(i: Intent?) {
        val d = i?.data ?: return
        if (d.scheme == "clanotinow") pairWith(d.toString())
    }

    val notifAllowed get() = Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    fun askNotif() { if (!notifAllowed) notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS) }

    fun pairWith(code: String) {
        val err = Store.pair(code)
        if (err != null) { Toast.makeText(this, err, Toast.LENGTH_LONG).show(); return }
        Toast.makeText(this, getString(R.string.paired_with, Store.pcName), Toast.LENGTH_SHORT).show()
        ListenService.stop(this); ListenService.start(this)
    }

    companion object { @Volatile var visible = false }
}

private val FILTERS = listOf("all" to R.string.f_all, "done" to R.string.f_done, "ask" to R.string.f_ask, "usage" to R.string.f_usage, "reset" to R.string.f_reset)

@Composable
private fun Screen() {
    val ctx = LocalContext.current as MainActivity
    val scope = rememberCoroutineScope()
    var showSettings by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf("all") }
    var query by remember { mutableStateOf("") }
    var askClear by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { UpdateCheck.autoCheck(ctx) }
    val p = LocalPal.current
    if (Store.wizardOpen) { SetupWizard(ctx); return }
    val shown = Store.history.filter { a ->
        (filter == "all" || a.group == filter) &&
            (query.isBlank() || listOf(a.title, a.body, a.ask ?: "", a.detail ?: "", a.files.joinToString(" ")).any { it.contains(query.trim(), ignoreCase = true) })
    }
    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            // 머리: 아이콘 · 큰 제목 · 작은 설명 (DeckNow · ReNow 페이지 머리와 같은 모양)
            Row(Modifier.padding(top = 6.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(R.drawable.app_logo), null, Modifier.size(52.dp).clip(RoundedCornerShape(14.dp)))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("PingMen", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = p.text)
                    Text(stringResource(R.string.app_tagline, UpdateCheck.current(ctx)), fontSize = 13.sp, color = p.sub)
                }
                FilledTonalIconButton(onClick = { showSettings = !showSettings }, shape = CtlShape,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = if (showSettings) p.selBg else p.surface2, contentColor = if (showSettings) p.selText else p.text)) {
                    Icon(Icons.Filled.Settings, stringResource(R.string.settings))
                }
            }
        }
        UpdateCheck.offer?.let { r -> item { UpdateCard(ctx, scope, r) } }
        item { StatusCard(ctx) }
        item { UsageCard() }
        if (showSettings || !Store.paired) item { SettingsCard(ctx, scope) }
        item {
            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.received), fontWeight = FontWeight.Bold, fontSize = 20.sp, color = p.text, modifier = Modifier.weight(1f))
                if (Store.history.isNotEmpty()) TextButton(onClick = { askClear = true }) { Text(stringResource(R.string.clear_all)) }
            }
        }
        if (Store.history.isEmpty()) item {
            NowCard { Text(stringResource(R.string.empty_history), color = p.sub, fontSize = 14.sp) }
        } else item {
            // 기록 거르기 · 검색
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((k, label) in FILTERS) FilterChip(selected = filter == k, onClick = { filter = k }, label = { Text(stringResource(label)) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = p.selBg, selectedLabelColor = p.selText))
                }
                OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true, shape = CtlShape,
                    placeholder = { Text(stringResource(R.string.search_hint)) }, leadingIcon = { Icon(Icons.Filled.Search, null) },
                    trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Close, stringResource(R.string.cancel)) } })
            }
        }
        if (Store.history.isNotEmpty() && shown.isEmpty()) item {
            NowCard { Text(stringResource(R.string.no_match), color = p.sub, fontSize = 14.sp) }
        }
        items(shown, key = { it.ts.toString() + it.title }) { AlertCard(ctx, it) }
    }
    if (askClear) AlertDialog(onDismissRequest = { askClear = false },
        text = { Text(stringResource(R.string.clear_all_q, Store.history.size)) },
        confirmButton = { TextButton(onClick = { Store.clearHistory(); askClear = false }) { Text(stringResource(R.string.delete), color = p.danger) } },
        dismissButton = { TextButton(onClick = { askClear = false }) { Text(stringResource(R.string.cancel)) } })
}

@Composable
private fun StatusCard(ctx: MainActivity) {
    val p = LocalPal.current
    if (!Store.paired) NowCard(stringResource(R.string.connect_title), stringResource(R.string.connect_sub)) { PairButtons(ctx) }
    else NowCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(12.dp).clip(CircleShape).background(if (Store.connected) p.good else p.warn))
            Spacer(Modifier.width(10.dp))
            Text(if (Store.connected) stringResource(R.string.st_connected) else Store.status.ifEmpty { stringResource(R.string.st_preparing) }, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = p.text)
        }
        Text(stringResource(R.string.pc_label, Store.pcName), fontSize = 14.sp, color = p.sub)
        if (Store.quietNow()) Text("🌙 " + stringResource(R.string.quiet_now), fontSize = 13.sp, color = p.sub)
    }
}

@Composable
private fun PairButtons(ctx: MainActivity) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = {
            val opts = GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
            GmsBarcodeScanning.getClient(ctx, opts).startScan()
                .addOnSuccessListener { b -> b.rawValue?.let { ctx.pairWith(it) } }
                .addOnFailureListener { Toast.makeText(ctx, ctx.getString(R.string.qr_fail, it.message ?: ""), Toast.LENGTH_LONG).show() }
        }, shape = CtlShape) { Icon(Icons.Filled.QrCodeScanner, null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.qr_scan), fontWeight = FontWeight.Bold) }
        NowButton(stringResource(R.string.paste_code)) {
            val clip = ctx.getSystemService(ClipboardManager::class.java).primaryClip?.getItemAt(0)?.coerceToText(ctx)?.toString()
            if (clip.isNullOrBlank()) Toast.makeText(ctx, ctx.getString(R.string.clip_empty), Toast.LENGTH_LONG).show() else ctx.pairWith(clip)
        }
    }
}

@Composable
private fun UsageCard() {
    val p = LocalPal.current
    val ctx = LocalContext.current
    val u = Store.usage
    if (u == null) {
        NowCard(stringResource(R.string.usage_title)) {
            Text(stringResource(R.string.usage_none), fontSize = 13.sp, color = p.sub)
        }
        return
    }
    val now = System.currentTimeMillis() / 1000
    NowCard(stringResource(R.string.usage_title)) {
        for ((k, label) in listOf("five" to R.string.five_h, "week" to R.string.week)) {
            val w = u.optJSONObject(k) ?: continue
            val reset = w.optLong("reset")
            val gone = reset in 1..now
            val pct = if (gone) 0f else w.optDouble("pct", 0.0).toFloat()
            val color = when { pct >= 90 -> p.danger; pct >= 80 -> p.warn; else -> p.accent }
            val left = (reset - now).coerceAtLeast(0)
            val dur = if (left >= 86400) ctx.getString(R.string.dur_dh, (left / 86400).toInt(), (left % 86400 / 3600).toInt())
                else if (left >= 3600) ctx.getString(R.string.dur_hm, (left / 3600).toInt(), (left % 3600 / 60).toInt())
                else ctx.getString(R.string.dur_m, (left / 60).toInt())
            val leftText = if (gone) stringResource(R.string.reset_done) else if (reset <= 0) "" else ctx.getString(R.string.reset_in, dur, ResetAlarm.fmt(reset))
            Row { Text("${stringResource(label)}  ${pct.toInt()}%", Modifier.weight(1f), fontSize = 14.sp, color = p.text); Text(leftText, fontSize = 12.sp, color = p.sub) }
            LinearProgressIndicator(progress = { (pct / 100f).coerceIn(0f, 1f) }, Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                color = color, trackColor = color.copy(alpha = if (p.dark) 0.24f else 0.16f), gapSize = 0.dp, drawStopIndicator = {})
            Spacer(Modifier.height(2.dp))
        }
        Text(stringResource(R.string.usage_at, SimpleDateFormat("M/d HH:mm", Locale.getDefault()).format(Date(u.optLong("at") * 1000))), fontSize = 12.sp, color = p.sub)
    }
}

private fun hm(m: Int) = String.format(Locale.ROOT, "%02d:%02d", m / 60, m % 60)

private fun pickTime(ctx: Context, minutes: Int, done: (Int) -> Unit) {
    TimePickerDialog(ctx, { _, h, m -> done(h * 60 + m) }, minutes / 60, minutes % 60, android.text.format.DateFormat.is24HourFormat(ctx)).show()
}

@SuppressLint("BatteryLife")
@Composable
private fun SettingsCard(ctx: MainActivity, scope: kotlinx.coroutines.CoroutineScope) {
    val p = LocalPal.current
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(stringResource(R.string.settings), fontSize = 28.sp, fontWeight = FontWeight.Bold, color = p.text, modifier = Modifier.padding(top = 6.dp))
        NowCard(stringResource(R.string.card_alerts)) {
            Toggle(stringResource(R.string.reset5), Store.resetFive, stringResource(R.string.reset5_d)) { Store.resetFive = it; Store.saveToggles(); ResetAlarm.schedule(ctx) }
            Toggle(stringResource(R.string.resetw), Store.resetWeek, stringResource(R.string.resetw_d)) { Store.resetWeek = it; Store.saveToggles(); ResetAlarm.schedule(ctx) }
            Text(stringResource(R.string.alerts_pc_note), fontSize = 12.sp, color = p.sub)
            HorizontalDivider(Modifier.padding(vertical = 4.dp), color = p.border)
            // 방해 금지 시간: 알림은 받아서 목록에 남기되 소리 · 진동 없이
            QuietBody(ctx)
            NowButton(stringResource(R.string.channel_btn)) {
                runCatching { ctx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)) }
            }
            val pm = ctx.getSystemService(PowerManager::class.java)
            if (!pm.isIgnoringBatteryOptimizations(ctx.packageName)) {
                Spacer(Modifier.height(4.dp))
                Text(stringResource(R.string.battery_note), fontSize = 13.sp, color = p.text)
                NowButton(stringResource(R.string.battery_btn)) {
                    runCatching { ctx.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + ctx.packageName))) }
                }
            }
        }
        NowCard(stringResource(R.string.theme), stringResource(R.string.theme_sub)) {
            ThemeBody(ctx)
            var boot by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(NowBoot.wanted(ctx)) }
            Toggle(stringResource(R.string.boot_anim), boot) { boot = it; NowBoot.setWanted(ctx, it) }
        }
        NowCard(stringResource(R.string.update)) {
            Toggle(stringResource(R.string.update_daily), UpdateCheck.auto) { UpdateCheck.changeAuto(it) }
            val again = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(AfterUpdate.on(ctx)) }
            Toggle(stringResource(R.string.update_reopen), again.value) { again.value = it; AfterUpdate.setOn(ctx, it) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.version_now, UpdateCheck.current(ctx)), Modifier.weight(1f), fontSize = 14.sp, color = p.text)
                NowButton(stringResource(if (UpdateCheck.checking) R.string.checking else R.string.check_update), enabled = !UpdateCheck.checking) { scope.launch { UpdateCheck.autoCheck(ctx, force = true) } }
            }
            if (UpdateCheck.offer == null) UpdateCheck.status?.let { Text(it, fontSize = 13.sp, color = p.sub) }
        }
        if (Store.paired) NowCard(stringResource(R.string.conn), stringResource(R.string.pc_label, Store.pcName)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NowButton(stringResource(R.string.test_phone)) { scope.launch { selfTest(ctx) } }
                NowButton(stringResource(R.string.unpair), danger = true) { Store.unpair(); ListenService.stop(ctx) }
            }
            Text(stringResource(R.string.other_pc), fontSize = 13.sp, color = p.sub, modifier = Modifier.padding(top = 4.dp))
            PairButtons(ctx)
        }
        LabsCard(ctx)
        AboutCard(ctx)
    }
}

/** 실험실: 기본 꺼짐 · 켜도 되돌릴 수 있는 것만. 데이터를 지우는 것은 켤 때 한 번 더 묻는다.
 *  ⚙ 표시(시스템 설정 · 권한을 바꾸는 것)는 켤 때 경고 창(바꾸는 키 · 값, 생길 문제, 되돌리는 법)을 보여 주고 원래 값을 백업한다 */
@Composable
private fun LabsCard(ctx: MainActivity) {
    val p = LocalPal.current
    var askPrune by remember { mutableStateOf(false) }
    var warn by remember { mutableStateOf<String?>(null) }        // "dnd" · "mobile"
    var info by remember { mutableStateOf<Pair<String, String?>?>(null) }   // 알릴 글, 복사할 명령
    // 권한 화면에서 돌아왔을 때 다시 그리도록
    var tick by remember { mutableIntStateOf(0) }
    val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val o = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) tick++ }
        owner.lifecycle.addObserver(o); onDispose { owner.lifecycle.removeObserver(o) }
    }
    NowCard("🧪 " + stringResource(R.string.labs)) {
        Surface(color = p.warn.copy(alpha = 0.14f), shape = CtlShape) {
            Text("⚠ " + stringResource(R.string.labs_warn), Modifier.padding(10.dp), fontSize = 13.sp, color = p.text)
        }
        Toggle(stringResource(R.string.lab_tts), Store.lab("tts"), stringResource(R.string.lab_tts_d)) { Store.setLab("tts", it) }
        Toggle(stringResource(R.string.lab_usage), Store.lab("usageStatus"), stringResource(R.string.lab_usage_d)) { Store.setLab("usageStatus", it); ListenService.refresh(ctx) }
        Toggle(stringResource(R.string.lab_nag), Store.lab("nagAsk"), stringResource(R.string.lab_nag_d)) { Store.setLab("nagAsk", it) }
        Toggle(stringResource(R.string.lab_prune), Store.lab("autoPrune"), stringResource(R.string.lab_prune_d)) { on ->
            if (on) askPrune = true else Store.setLab("autoPrune", false)
        }
        Toggle(stringResource(R.string.lab_lock), Store.lab("lockHide"), stringResource(R.string.lab_lock_d)) { Store.setLab("lockHide", it) }
        Toggle(stringResource(R.string.lab_clear), Store.lab("clearAnswered"), stringResource(R.string.lab_clear_d)) { Store.setLab("clearAnswered", it) }
        HorizontalDivider(Modifier.padding(vertical = 4.dp), color = p.border)
        Text(stringResource(R.string.lab_sys_note), fontSize = 12.sp, color = p.sub)
        key(tick) {
            Toggle(stringResource(R.string.lab_dnd), Store.lab("dndAsk"), stringResource(R.string.lab_dnd_d)) { on ->
                if (on) warn = "dnd" else if (SysLabs.dndOff(ctx)) info = ctx.getString(R.string.lab_dnd_revoke) to null
            }
            if (Store.lab("dndAsk") && !SysLabs.dndAccess(ctx)) NowButton("⚠ " + stringResource(R.string.lab_dnd_grant)) { SysLabs.openDndSettings(ctx) }
            Toggle(stringResource(R.string.lab_mobile), Store.lab("mobileData"), stringResource(R.string.lab_mobile_d)) { on ->
                if (!on) SysLabs.mobileOff(ctx)?.let { info = it to null }
                else if (!SysLabs.canWriteSecure(ctx)) info = ctx.getString(R.string.lab_need_adb) to SysLabs.ADB_GRANT
                else warn = "mobile"
            }
        }
        NowButton(stringResource(R.string.revert_all), danger = true) {
            val notes = SysLabs.revertAll(ctx); tick++
            info = (listOf(ctx.getString(R.string.revert_done)) + notes).joinToString("\n\n") to null
        }
        Text(stringResource(R.string.revert_all_d), fontSize = 12.sp, color = p.sub)
    }
    if (askPrune) {
        val n = Store.history.count { it.ts < Store.pruneBefore() }
        AlertDialog(onDismissRequest = { askPrune = false },
            title = { Text(stringResource(R.string.lab_prune)) },
            text = { Text(stringResource(R.string.lab_prune_q, n)) },
            confirmButton = { TextButton(onClick = { Store.setLab("autoPrune", true); Store.prune(); askPrune = false }) { Text(stringResource(R.string.turn_on), color = p.danger) } },
            dismissButton = { TextButton(onClick = { askPrune = false }) { Text(stringResource(R.string.cancel)) } })
    }
    warn?.let { w ->
        val cur = if (w == "mobile") SysLabs.mobileNow(ctx) else null
        AlertDialog(onDismissRequest = { warn = null },
            title = { Text("⚠ " + stringResource(if (w == "dnd") R.string.lab_dnd else R.string.lab_mobile)) },
            text = { Text(if (w == "dnd") stringResource(R.string.lab_dnd_warn) else stringResource(R.string.lab_mobile_warn, cur ?: "(null)", SysLabs.adbRestore(cur)),
                Modifier.heightIn(max = 420.dp).then(Modifier.verticalScroll(rememberScrollState())), fontSize = 13.sp) },
            confirmButton = { TextButton(onClick = {
                warn = null
                if (w == "dnd") SysLabs.dndOn(ctx) else SysLabs.mobileOn(ctx)?.let { info = it to null }
                tick++
            }) { Text(stringResource(R.string.understood_on), color = p.danger) } },
            dismissButton = { TextButton(onClick = { warn = null }) { Text(stringResource(R.string.cancel)) } })
    }
    info?.let { (msg, cmd) ->
        AlertDialog(onDismissRequest = { info = null },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(msg, fontSize = 13.sp)
                cmd?.let { Text(it, fontSize = 12.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, color = p.sub) }
            } },
            confirmButton = { TextButton(onClick = { info = null }) { Text(stringResource(R.string.ok)) } },
            dismissButton = cmd?.let { c -> { TextButton(onClick = {
                ctx.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("adb", c))
                Toast.makeText(ctx, ctx.getString(R.string.copied), Toast.LENGTH_SHORT).show()
            }) { Text(stringResource(R.string.copy_cmd)) } } })
    }
}

private const val EMAIL = "kgy9948@naver.com"

private fun openUrl(ctx: Context, url: String) {
    try { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    catch (_: Exception) { Toast.makeText(ctx, ctx.getString(R.string.no_app), Toast.LENGTH_SHORT).show() }
}

private fun mail(ctx: Context, subject: String, body: String) {
    val i = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).putExtra(Intent.EXTRA_EMAIL, arrayOf(EMAIL))
        .putExtra(Intent.EXTRA_SUBJECT, subject).putExtra(Intent.EXTRA_TEXT, body)
    try { ctx.startActivity(i) } catch (_: Exception) { openUrl(ctx, "mailto:$EMAIL?subject=" + Uri.encode(subject) + "&body=" + Uri.encode(body)) }
}

/** 버그 리포트 메일 본문: 앱 · 기기 · 연결 상태만 (페어링 키 · 토픽 · 서버 주소 · 알림 내용은 넣지 않음) */
private fun bugBody(ctx: Context): String {
    fun yn(b: Boolean) = ctx.getString(if (b) R.string.yes else R.string.no)
    val pm = ctx.getSystemService(PowerManager::class.java)
    val code = runCatching { androidx.core.content.pm.PackageInfoCompat.getLongVersionCode(ctx.packageManager.getPackageInfo(ctx.packageName, 0)) }.getOrDefault(0L)
    return buildString {
        append(ctx.getString(R.string.bug_intro)).append('\n')
        append("App: PingMen ${UpdateCheck.current(ctx)} ($code)\n")
        append("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})\n")
        append("Device: ${Build.MANUFACTURER} ${Build.MODEL}\n")
        append("Language: ${Locale.getDefault().toLanguageTag()}\n")
        append("Paired: ${yn(Store.paired)} · Connected: ${yn(Store.connected)} · Status: ${Store.status}\n")
        append("Notifications allowed: ${yn(androidx.core.app.NotificationManagerCompat.from(ctx).areNotificationsEnabled())}\n")
        append("Battery optimization off: ${yn(pm.isIgnoringBatteryOptimizations(ctx.packageName))}\n")
        append("Alerts in list: ${Store.history.size}")
        Store.history.firstOrNull()?.let { append(" · last ${SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT).format(Date(it.ts))} (${it.kind})") }
        append('\n')
        append("Quiet hours: ${if (Store.quiet) hm(Store.quietFrom) + "-" + hm(Store.quietTo) else "off"}\n")
        append("Labs on: ${Store.LABS.filter { Store.lab(it) }.ifEmpty { listOf("none") }.joinToString(", ")}\n")
    }
}

/** 도움 · 문의: 버그 리포트 · 이메일 · X · 후원 · 웹사이트 (PC 창의 정보 카드와 같은 곳으로) */
@Composable
private fun AboutCard(ctx: MainActivity) {
    val p = LocalPal.current
    NowCard(stringResource(R.string.about)) {
        Button(onClick = { mail(ctx, ctx.getString(R.string.bug_subject), bugBody(ctx)) }, shape = CtlShape) {
            Icon(Icons.Filled.BugReport, null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.bug_report), fontWeight = FontWeight.Bold)
        }
        Text(stringResource(R.string.bug_report_d), fontSize = 12.sp, color = p.sub)
        NowButton("✨ " + stringResource(R.string.setup_again)) { Store.wizardStep = 0; Store.wizardOpen = true }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NowButton(stringResource(R.string.email)) { mail(ctx, ctx.getString(R.string.contact_subject), "") }
            NowButton("X") { openUrl(ctx, "https://x.com/daenamu_Labs") }
            NowButton(stringResource(R.string.donate)) { openUrl(ctx, "https://kgy9948.github.io/#support") }
            NowButton(stringResource(R.string.website)) { openUrl(ctx, "https://kgy9948.github.io/PingMen/") }
            NowButton("GitHub") { openUrl(ctx, UpdateCheck.REPO_URL) }
        }
        NowButton(FreeDroidWarn.againText()) { FreeDroidWarn.again(ctx) { warnLook(ctx) } }
        Text(FreeDroidWarn.creditText(), fontSize = 12.sp, color = p.sub)
        Text(stringResource(R.string.about_note), fontSize = 12.sp, color = p.sub)
    }
}

/** Now 앱 보통 버튼: 옅은 회색 면 · 테두리 (primary 는 Material Button 그대로 = 초록) */
@Composable
private fun NowButton(text: String, enabled: Boolean = true, danger: Boolean = false, onClick: () -> Unit) {
    val p = LocalPal.current
    OutlinedButton(onClick = onClick, enabled = enabled, shape = CtlShape,
        colors = ButtonDefaults.outlinedButtonColors(containerColor = p.surface2, contentColor = if (danger) p.danger else p.text),
        border = androidx.compose.foundation.BorderStroke(1.dp, p.border)) { Text(text) }
}

/** 테마 미리보기 (DeckNow 테마 고르기와 같은 작은 창 그림) */
@Composable
private fun ThemeTile(name: String, t: Pal, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val p = LocalPal.current
    Column(modifier.clip(CardShape).clickable(onClick = onClick)) {
        val shape = RoundedCornerShape(12.dp)
        Row(Modifier.fillMaxWidth().height(96.dp).clip(shape).background(t.window)
            .then(Modifier.border(if (selected) 2.5.dp else 1.dp, if (selected) p.accent else p.border, shape))) {
            Column(Modifier.width(36.dp).fillMaxHeight().background(if (t.dark) Color(0xFF0C0D10) else t.surface).padding(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(2.dp)).background(t.selBg))
                repeat(3) { Box(Modifier.fillMaxWidth().height(4.dp).background(t.sub.copy(alpha = 0.35f))) }
            }
            Column(Modifier.padding(8.dp).fillMaxSize().clip(RoundedCornerShape(8.dp)).background(t.surface)
                .then(if (t.dark) Modifier else Modifier.border(1.dp, t.border, RoundedCornerShape(8.dp))).padding(8.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(Modifier.width(48.dp).height(5.dp).background(t.text.copy(alpha = 0.75f)))
                Box(Modifier.width(66.dp).height(4.dp).background(t.sub.copy(alpha = 0.5f)))
                Spacer(Modifier.weight(1f))
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(Modifier.width(34.dp).height(10.dp).clip(RoundedCornerShape(4.dp)).background(t.accent))
                    Box(Modifier.width(16.dp).height(10.dp).clip(RoundedCornerShape(4.dp)).background(t.accent))
                }
            }
        }
        Text(name + if (selected) "  ✓" else "", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = if (selected) p.accent else p.text, modifier = Modifier.padding(top = 6.dp, start = 2.dp))
    }
}

@Composable
private fun UpdateCard(ctx: MainActivity, scope: kotlinx.coroutines.CoroutineScope, r: UpdateCheck.Release) {
    val p = LocalPal.current
    NowCard(stringResource(R.string.upd_title, r.versionText), stringResource(R.string.upd_now, UpdateCheck.current(ctx)) + (if (r.apkSize > 0) " · ${r.apkSize / 1_048_576} MB" else ""),
        Modifier.border(1.5.dp, p.accent, CardShape)) {
        if (r.notes.isNotBlank()) Text(r.notes.lines().filter { it.isNotBlank() }.take(6).joinToString(" · "), fontSize = 13.sp, color = p.text, maxLines = 6, overflow = TextOverflow.Ellipsis)
        if (UpdateCheck.progress >= 0) LinearProgressIndicator(progress = { UpdateCheck.progress / 100f }, Modifier.fillMaxWidth(), gapSize = 0.dp, drawStopIndicator = {})
        UpdateCheck.status?.let { Text(it, fontSize = 13.sp, color = p.sub) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(enabled = UpdateCheck.progress < 0, shape = CtlShape, onClick = {
                if (r.apkUrl != null) scope.launch { UpdateCheck.downloadAndInstall(ctx, r) }
                else runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(r.url))) }
            }) { Text(if (UpdateCheck.progress >= 0) stringResource(R.string.upd_downloading, UpdateCheck.progress) else stringResource(if (r.apkUrl != null) R.string.upd_install else R.string.upd_open), fontWeight = FontWeight.Bold) }
            NowButton(stringResource(R.string.later)) { UpdateCheck.later(r) }
        }
    }
}

/** 이 폰에서 같은 비밀 토픽으로 암호화한 테스트를 올려, 구독 경로가 살아 있는지 확인 */
private suspend fun selfTest(ctx: MainActivity) {
    val key = Store.key ?: return
    val j = JSONObject().put("v", 1).put("kind", "test").put("title", ctx.getString(R.string.selftest_title))
        .put("body", ctx.getString(R.string.selftest_body)).put("ts", System.currentTimeMillis())
    val r = withContext(Dispatchers.IO) {
        runCatching {
            OkHttpClient().newCall(Request.Builder().url("${Store.server}/${Store.topic}")
                .post(Crypto.seal(j, key).toRequestBody("text/plain".toMediaType())).build()).execute().use { it.code }
        }
    }
    Toast.makeText(ctx, r.fold({ if (it in 200..299) ctx.getString(R.string.selftest_ok) else ctx.getString(R.string.selftest_fail, "HTTP $it") }, { ctx.getString(R.string.selftest_fail, it.message ?: "") }), Toast.LENGTH_LONG).show()
}

@Composable
private fun Toggle(label: String, value: Boolean, desc: String? = null, onChange: (Boolean) -> Unit) {
    val p = LocalPal.current
    Row(Modifier.fillMaxWidth().clip(CtlShape).clickable { onChange(!value) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, fontSize = 15.sp, color = p.text)
            desc?.let { Text(it, fontSize = 12.sp, color = p.sub) }
        }
        Spacer(Modifier.width(10.dp))
        Switch(checked = value, onCheckedChange = onChange, colors = SwitchDefaults.colors(
            checkedThumbColor = Color.White, checkedTrackColor = p.accent, checkedBorderColor = p.accent,
            uncheckedThumbColor = Color.White, uncheckedTrackColor = if (p.dark) Color(0xFF32343D) else Color(0xFFCFD2DC), uncheckedBorderColor = Color.Transparent))
    }
}

@Composable
private fun AlertCard(ctx: MainActivity, a: Alert) {
    var open by remember { mutableStateOf(false) }
    val p = LocalPal.current
    // 종류 표시는 왼쪽 점 하나만 (바탕은 무채색 카드 그대로)
    val dot = when (a.kind) { "ask", "input" -> p.warn; "usage" -> p.danger; "reset" -> p.sub; else -> p.accent }
    Surface(Modifier.fillMaxWidth().animateContentSize().clip(CardShape).clickable { open = !open }, shape = CardShape, color = p.surface,
        border = if (p.dark) null else androidx.compose.foundation.BorderStroke(1.dp, p.border)) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(9.dp).clip(CircleShape).background(dot))
                Spacer(Modifier.width(9.dp))
                Text(a.title, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = p.text, modifier = Modifier.weight(1f), maxLines = if (open) 3 else 1, overflow = TextOverflow.Ellipsis)
                Text(SimpleDateFormat("M/d HH:mm", Locale.getDefault()).format(Date(a.ts)), fontSize = 12.sp, color = p.sub)
            }
            if (a.body != a.ask) Text(a.body, fontSize = 14.sp, color = p.text, maxLines = if (open) 30 else 3, overflow = TextOverflow.Ellipsis)
            a.how?.let { Text(it, fontSize = 12.sp, color = p.sub) }
            a.ask?.let {
                Surface(color = p.surface2, shape = CtlShape) {
                    Column(Modifier.padding(10.dp)) {
                        Text("❓ $it", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = p.text)
                        if (a.options.isNotEmpty()) Text(stringResource(R.string.options, a.options.joinToString(" / ")), fontSize = 12.sp, color = p.text)
                        Text(stringResource(R.string.answer_on_pc), fontSize = 11.sp, color = p.sub)
                    }
                }
            }
            if (a.followups.isNotEmpty()) Text(stringResource(R.string.followups, a.followups.joinToString(", ")), fontSize = 13.sp, color = p.text)
            if (open) {
                if (a.files.isNotEmpty()) Text(stringResource(R.string.files, a.files.joinToString(", ")), fontSize = 12.sp, color = p.sub)
                a.detail?.let { HorizontalDivider(Modifier.padding(vertical = 6.dp), color = p.border); Text(it, fontSize = 13.sp, color = p.text) }
                // 펼쳤을 때: 복사 · 공유 · 이 알림만 지우기
                Row(Modifier.padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = {
                        ctx.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("PingMen", a.fullText()))
                        if (Build.VERSION.SDK_INT < 33) Toast.makeText(ctx, ctx.getString(R.string.copied), Toast.LENGTH_SHORT).show()
                    }) { Icon(Icons.Filled.ContentCopy, null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text(stringResource(R.string.copy)) }
                    TextButton(onClick = {
                        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, a.title).putExtra(Intent.EXTRA_TEXT, a.fullText())
                        runCatching { ctx.startActivity(Intent.createChooser(send, ctx.getString(R.string.share))) }
                    }) { Icon(Icons.Filled.Share, null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text(stringResource(R.string.share)) }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { Store.remove(a) }) { Icon(Icons.Filled.Delete, null, Modifier.size(16.dp), tint = p.danger); Spacer(Modifier.width(4.dp)); Text(stringResource(R.string.delete), color = p.danger) }
                }
            } else if (a.detail != null) Text(stringResource(R.string.tap_full), fontSize = 11.sp, color = p.accent)
        }
    }
}

/** 테마(자동 · 심플 라이트 · 심플 다크) + 화면 언어: 설정 › 테마 카드와 처음 설정 마법사가 함께 씀 */
@Composable
private fun ColumnScope.ThemeBody(ctx: MainActivity) {
    val p = LocalPal.current
    val sysDark = (ctx.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
    Toggle(stringResource(R.string.theme_follow), Store.theme == "system", stringResource(R.string.theme_now, stringResource(if (sysDark) R.string.dark_word else R.string.light_word))) { on ->
        Store.saveTheme(if (on) "system" else if (p.dark) "dark" else "light")
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 4.dp)) {
        ThemeTile(stringResource(R.string.simple_light), SimpleLight, !p.dark, Modifier.weight(1f)) { Store.saveTheme("light") }
        ThemeTile(stringResource(R.string.simple_dark), SimpleDark, p.dark, Modifier.weight(1f)) { Store.saveTheme("dark") }
    }
    Text(stringResource(R.string.language), fontSize = 15.sp, color = p.text, modifier = Modifier.padding(top = 8.dp))
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((k, label) in listOf("system" to stringResource(R.string.lang_auto), "ko" to "한국어", "en" to "English"))
            FilterChip(selected = Store.lang == k, label = { Text(label) },
                onClick = {
                    if (Store.lang != k) {
                        Store.saveLang(k)
                        Notifier.channels(Store.app); ListenService.refresh(ctx)   // 알림 채널 이름 · 대기 알림도 새 언어로
                        ctx.recreate()
                    }
                },
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = p.selBg, selectedLabelColor = p.selText))
    }
}

/** 방해 금지 시간 (설정 › 알림 카드와 마법사가 함께 씀) */
@Composable
private fun QuietBody(ctx: MainActivity) {
    Toggle("🌙 " + stringResource(R.string.quiet), Store.quiet, stringResource(R.string.quiet_d, hm(Store.quietFrom), hm(Store.quietTo))) { Store.saveQuiet(on = it) }
    if (Store.quiet) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NowButton(stringResource(R.string.quiet_from, hm(Store.quietFrom))) { pickTime(ctx, Store.quietFrom) { Store.saveQuiet(from = it) } }
            NowButton(stringResource(R.string.quiet_to, hm(Store.quietTo))) { pickTime(ctx, Store.quietTo) { Store.saveQuiet(to = it) } }
        }
        Toggle(stringResource(R.string.quiet_ask), Store.quietAllowAsk) { Store.saveQuiet(allowAsk = it) }
    }
}

private const val WIZ_STEPS = 6

/**
 * 처음 설정 마법사 (처음 켤 때 한 번 · 설정 › 도움 › '처음 설정 다시'):
 *   ① 모양(테마 · 언어) → ② 알림 받기(알림 권한 · 배터리 최적화) → ③ 알림 옵션(초기화 알림 · 방해 금지 시간 · 업데이트)
 *   → ④ PC 연결(QR · 코드) → ⑤ 실험실(기존 경고 창 그대로) → ⑥ 끝(요약)
 * 고르지 않으면 지금 기본값 그대로. 모든 단계 건너뛰기 가능, 뒤로 가기 = 이전 단계
 */
@SuppressLint("BatteryLife")
@Composable
private fun SetupWizard(ctx: MainActivity) {
    val p = LocalPal.current
    val scope = rememberCoroutineScope()
    val step = Store.wizardStep.coerceIn(0, WIZ_STEPS - 1)
    fun close() { Store.wizardOpen = false; Store.wizardStep = 0; ctx.askNotif() }
    BackHandler { if (step > 0) Store.wizardStep = step - 1 else close() }
    // 권한 · 배터리 화면에서 돌아오면 상태를 다시 읽음
    var tick by remember { mutableIntStateOf(0) }
    val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val o = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) tick++ }
        owner.lifecycle.addObserver(o); onDispose { owner.lifecycle.removeObserver(o) }
    }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 8.dp, top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(R.drawable.app_logo), null, Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)))
            Spacer(Modifier.width(10.dp))
            Text(stringResource(R.string.wiz_step, step + 1, WIZ_STEPS), Modifier.weight(1f), fontSize = 13.sp, color = p.sub)
            TextButton(onClick = { close() }) { Text(stringResource(R.string.wiz_skip)) }
        }
        LinearProgressIndicator(progress = { (step + 1f) / WIZ_STEPS }, Modifier.fillMaxWidth().padding(horizontal = 18.dp).height(4.dp).clip(RoundedCornerShape(2.dp)),
            color = p.accent, trackColor = p.accent.copy(alpha = if (p.dark) 0.22f else 0.15f), gapSize = 0.dp, drawStopIndicator = {})
        key(step) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                val (title, sub) = when (step) {
                    0 -> R.string.wiz_look_t to R.string.wiz_look_d
                    1 -> R.string.wiz_perm_t to R.string.wiz_perm_d
                    2 -> R.string.wiz_alerts_t to R.string.wiz_alerts_d
                    3 -> R.string.wiz_pair_t to R.string.wiz_pair_d
                    4 -> R.string.wiz_labs_t to R.string.wiz_labs_d
                    else -> R.string.wiz_done_t to R.string.wiz_done_d
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (step == 0) Text(stringResource(R.string.wiz_welcome), fontSize = 14.sp, color = p.accent, fontWeight = FontWeight.Bold)
                    Text(stringResource(title), fontSize = 26.sp, fontWeight = FontWeight.Bold, color = p.text)
                    Text(stringResource(sub), fontSize = 14.sp, color = p.sub)
                }
                key(tick) {
                    when (step) {
                        0 -> NowCard(stringResource(R.string.theme), stringResource(R.string.theme_sub)) { ThemeBody(ctx) }
                        1 -> {
                            NowCard(stringResource(R.string.wiz_notif)) {
                                if (ctx.notifAllowed) Text("✓ " + stringResource(R.string.wiz_notif_ok), fontSize = 15.sp, color = p.good, fontWeight = FontWeight.Bold)
                                else {
                                    Text(stringResource(R.string.wiz_notif_off), fontSize = 14.sp, color = p.warn)
                                    Button(onClick = { ctx.askNotif() }, shape = CtlShape) { Text(stringResource(R.string.wiz_notif_btn), fontWeight = FontWeight.Bold) }
                                }
                                NowButton(stringResource(R.string.channel_btn)) {
                                    runCatching { ctx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)) }
                                }
                            }
                            NowCard(stringResource(R.string.wiz_battery)) {
                                val pm = ctx.getSystemService(PowerManager::class.java)
                                if (pm.isIgnoringBatteryOptimizations(ctx.packageName)) Text("✓ " + stringResource(R.string.wiz_battery_ok), fontSize = 15.sp, color = p.good, fontWeight = FontWeight.Bold)
                                else {
                                    Text(stringResource(R.string.battery_note), fontSize = 13.sp, color = p.text)
                                    NowButton(stringResource(R.string.battery_btn)) {
                                        runCatching { ctx.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + ctx.packageName))) }
                                    }
                                }
                                Text(stringResource(R.string.wiz_boot_note), fontSize = 12.sp, color = p.sub)
                            }
                        }
                        2 -> {
                            NowCard(stringResource(R.string.card_alerts)) {
                                Toggle(stringResource(R.string.reset5), Store.resetFive, stringResource(R.string.reset5_d)) { Store.resetFive = it; Store.saveToggles(); ResetAlarm.schedule(ctx) }
                                Toggle(stringResource(R.string.resetw), Store.resetWeek, stringResource(R.string.resetw_d)) { Store.resetWeek = it; Store.saveToggles(); ResetAlarm.schedule(ctx) }
                                Text(stringResource(R.string.alerts_pc_note), fontSize = 12.sp, color = p.sub)
                            }
                            NowCard(stringResource(R.string.wiz_quiet_t), stringResource(R.string.wiz_quiet_d)) { QuietBody(ctx) }
                            NowCard(stringResource(R.string.update)) { Toggle(stringResource(R.string.update_daily), UpdateCheck.auto) { UpdateCheck.changeAuto(it) } }
                        }
                        3 -> NowCard {
                            if (Store.paired) {
                                Text("✓ " + stringResource(R.string.paired_with, Store.pcName), fontSize = 15.sp, color = p.good, fontWeight = FontWeight.Bold)
                                NowButton(stringResource(R.string.test_phone)) { scope.launch { selfTest(ctx) } }
                                Text(stringResource(R.string.other_pc), fontSize = 13.sp, color = p.sub, modifier = Modifier.padding(top = 4.dp))
                            } else Text(stringResource(R.string.wiz_pair_none), fontSize = 13.sp, color = p.sub)
                            PairButtons(ctx)
                        }
                        4 -> LabsCard(ctx)
                        else -> NowCard {
                            val onOff = { b: Boolean -> ctx.getString(if (b) R.string.wiz_on else R.string.wiz_off) }
                            val lines = listOf(
                                R.string.theme to when (Store.theme) { "dark" -> ctx.getString(R.string.simple_dark); "light" -> ctx.getString(R.string.simple_light); else -> ctx.getString(R.string.wiz_auto) },
                                R.string.language to when (Store.lang) { "ko" -> "한국어"; "en" -> "English"; else -> ctx.getString(R.string.lang_auto) },
                                R.string.wiz_notif to ctx.getString(if (ctx.notifAllowed) R.string.wiz_allowed else R.string.wiz_denied),
                                R.string.wiz_sum_reset to "${ctx.getString(R.string.five_h)} ${onOff(Store.resetFive)} · ${ctx.getString(R.string.week)} ${onOff(Store.resetWeek)}",
                                R.string.quiet to if (Store.quiet) "${hm(Store.quietFrom)}–${hm(Store.quietTo)}" else onOff(false),
                                R.string.update to onOff(UpdateCheck.auto),
                                R.string.wiz_sum_pc to if (Store.paired) Store.pcName else ctx.getString(R.string.wiz_not_paired),
                                R.string.labs to Store.LABS.count { Store.lab(it) }.let { if (it == 0) ctx.getString(R.string.wiz_none) else ctx.getString(R.string.wiz_labs_on, it) },
                            )
                            for ((k, v) in lines) Row {
                                Text(stringResource(k), Modifier.width(120.dp), fontSize = 14.sp, color = p.sub)
                                Text(v, fontSize = 14.sp, color = p.text, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (step > 0) NowButton(stringResource(R.string.wiz_back)) { Store.wizardStep = step - 1 }
            Spacer(Modifier.weight(1f))
            Button(onClick = { if (step < WIZ_STEPS - 1) Store.wizardStep = step + 1 else close() }, shape = CtlShape) {
                Text(stringResource(if (step < WIZ_STEPS - 1) R.string.wiz_next else R.string.wiz_start), fontWeight = FontWeight.Bold)
            }
        }
    }
}
