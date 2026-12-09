package com.namulabs.clanotinow

import android.Manifest
import android.annotation.SuppressLint
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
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
    c(0x22935A), c(0xE7F5EC), c(0x1B7A4A), c(0xDC3545), c(0xD68C00), c(0x2EA043))
private val SimpleDark = Pal(true, c(0x111215), c(0x1B1C21), c(0x24262D), c(0x2E3038), c(0xECECF1), c(0x9A9CAA),
    c(0x2FA463), c(0x1F2027), c(0xFFFFFF), c(0xFF5D6C), c(0xFFC14D), c(0x46D17E))
private val LocalPal = staticCompositionLocalOf { SimpleDark }
private val Coral = Color(0xFFFF8A5B)
/** 카드 모서리 (DeckNow 12px × 4/3) · 컨트롤 모서리 (8px × 4/3) */
private val CardShape = RoundedCornerShape(16.dp)
private val CtlShape = RoundedCornerShape(11.dp)

private fun scheme(p: Pal) = if (p.dark)
    darkColorScheme(primary = p.accent, onPrimary = Color.White, primaryContainer = p.selBg, onPrimaryContainer = p.selText,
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleLink(intent)
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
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
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); handleLink(intent) }

    private fun handleLink(i: Intent?) {
        val d = i?.data ?: return
        if (d.scheme == "clanotinow") pairWith(d.toString())
    }

    fun pairWith(code: String) {
        val err = Store.pair(code)
        if (err != null) { Toast.makeText(this, err, Toast.LENGTH_LONG).show(); return }
        Toast.makeText(this, "${Store.pcName} 와 연결했습니다", Toast.LENGTH_SHORT).show()
        ListenService.stop(this); ListenService.start(this)
    }
}

@Composable
private fun Screen() {
    val ctx = LocalContext.current as MainActivity
    val scope = rememberCoroutineScope()
    var showSettings by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { UpdateCheck.autoCheck(ctx) }
    val p = LocalPal.current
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
                    Text("ClaNotiNow", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = p.text)
                    Text("Claude Code 완료 알림 · v${UpdateCheck.current(ctx)}", fontSize = 13.sp, color = p.sub)
                }
                FilledTonalIconButton(onClick = { showSettings = !showSettings }, shape = CtlShape,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = if (showSettings) p.selBg else p.surface2, contentColor = if (showSettings) p.selText else p.text)) {
                    Icon(Icons.Filled.Settings, "설정")
                }
            }
        }
        UpdateCheck.offer?.let { r -> item { UpdateCard(ctx, scope, r) } }
        item { StatusCard(ctx) }
        item { UsageCard() }
        if (showSettings || !Store.paired) item { SettingsCard(ctx, scope) }
        item {
            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("받은 알림", fontWeight = FontWeight.Bold, fontSize = 20.sp, color = p.text, modifier = Modifier.weight(1f))
                if (Store.history.isNotEmpty()) TextButton(onClick = { Store.clearHistory() }) { Text("모두 지우기") }
            }
        }
        if (Store.history.isEmpty()) item {
            NowCard { Text("아직 없습니다. PC 의 ClaNotiNow 창에서 '테스트 알림 보내기'를 눌러 보세요.", color = p.sub, fontSize = 14.sp) }
        }
        items(Store.history, key = { it.ts.toString() + it.title }) { AlertCard(it) }
    }
}

@Composable
private fun StatusCard(ctx: MainActivity) {
    val p = LocalPal.current
    if (!Store.paired) NowCard("PC 와 연결해 주세요", "PC 에서 ClaNotiNow 를 열고 '폰 연결'의 QR 코드를 찍습니다.") { PairButtons(ctx) }
    else NowCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(12.dp).clip(CircleShape).background(if (Store.connected) p.good else p.warn))
            Spacer(Modifier.width(10.dp))
            Text(if (Store.connected) "연결됨 · 알림을 기다리는 중" else Store.status.ifEmpty { "연결 준비 중" }, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = p.text)
        }
        Text("PC: ${Store.pcName}", fontSize = 14.sp, color = p.sub)
    }
}

@Composable
private fun PairButtons(ctx: MainActivity) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = {
            val opts = GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
            GmsBarcodeScanning.getClient(ctx, opts).startScan()
                .addOnSuccessListener { b -> b.rawValue?.let { ctx.pairWith(it) } }
                .addOnFailureListener { Toast.makeText(ctx, "QR 스캐너를 열지 못했습니다. '코드 붙여넣기'를 쓰세요. (${it.message})", Toast.LENGTH_LONG).show() }
        }, shape = CtlShape) { Icon(Icons.Filled.QrCodeScanner, null); Spacer(Modifier.width(6.dp)); Text("QR 찍기", fontWeight = FontWeight.Bold) }
        NowButton("코드 붙여넣기") {
            val clip = ctx.getSystemService(ClipboardManager::class.java).primaryClip?.getItemAt(0)?.coerceToText(ctx)?.toString()
            if (clip.isNullOrBlank()) Toast.makeText(ctx, "클립보드가 비어 있습니다. PC 창에서 '코드 복사'를 누르세요.", Toast.LENGTH_LONG).show() else ctx.pairWith(clip)
        }
    }
}

@Composable
private fun UsageCard() {
    val p = LocalPal.current
    val u = Store.usage
    if (u == null) {
        NowCard("Claude 사용량") {
            Text("아직 받은 적 없음. PC 에서 터미널의 claude 를 쓰면 5시간 · 주간 사용량이 여기에 나옵니다.", fontSize = 13.sp, color = p.sub)
        }
        return
    }
    val now = System.currentTimeMillis() / 1000
    NowCard("Claude 사용량") {
        for ((k, label) in listOf("five" to "5시간", "week" to "주간")) {
            val w = u.optJSONObject(k) ?: continue
            val reset = w.optLong("reset")
            val gone = reset in 1..now
            val pct = if (gone) 0f else w.optDouble("pct", 0.0).toFloat()
            val color = when { pct >= 90 -> p.danger; pct >= 80 -> p.warn; else -> p.accent }
            val left = (reset - now).coerceAtLeast(0)
            val leftText = if (gone) "초기화됨" else if (reset <= 0) "" else "초기화까지 " + (if (left >= 86400) "${left / 86400}일 ${left % 86400 / 3600}시간" else if (left >= 3600) "${left / 3600}시간 ${left % 3600 / 60}분" else "${left / 60}분") + " (${ResetAlarm.fmt(reset)})"
            Row { Text("$label  ${pct.toInt()}%", Modifier.weight(1f), fontSize = 14.sp, color = p.text); Text(leftText, fontSize = 12.sp, color = p.sub) }
            LinearProgressIndicator(progress = { (pct / 100f).coerceIn(0f, 1f) }, Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                color = color, trackColor = color.copy(alpha = if (p.dark) 0.24f else 0.16f), gapSize = 0.dp, drawStopIndicator = {})
            Spacer(Modifier.height(2.dp))
        }
        Text("${SimpleDateFormat("M/d HH:mm", Locale.KOREA).format(Date(u.optLong("at") * 1000))} 기준 · 80 · 90 · 99 · 100% 에서 경고", fontSize = 12.sp, color = p.sub)
    }
}

@SuppressLint("BatteryLife")
@Composable
private fun SettingsCard(ctx: MainActivity, scope: kotlinx.coroutines.CoroutineScope) {
    val p = LocalPal.current
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("설정", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = p.text, modifier = Modifier.padding(top = 6.dp))
        NowCard("알림") {
            Toggle("5시간 사용량 초기화 알림", Store.resetFive, "5시간 창이 다시 채워지는 시각에 알림") { Store.resetFive = it; Store.saveToggles(); ResetAlarm.schedule(ctx) }
            Toggle("주간 사용량 완전 초기화 알림", Store.resetWeek, "주간 사용량이 0 으로 돌아가는 시각에 알림") { Store.resetWeek = it; Store.saveToggles(); ResetAlarm.schedule(ctx) }
            Text("사용량 경고(80 · 90 · 99 · 100%)와 작업 알림 규칙은 PC 의 ClaNotiNow 창에서 고릅니다.", fontSize = 12.sp, color = p.sub)
            val pm = ctx.getSystemService(PowerManager::class.java)
            if (!pm.isIgnoringBatteryOptimizations(ctx.packageName)) {
                Spacer(Modifier.height(4.dp))
                Text("알림이 늦게 오면 배터리 최적화에서 빼 주세요.", fontSize = 13.sp, color = p.text)
                NowButton("배터리 최적화 제외") {
                    runCatching { ctx.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + ctx.packageName))) }
                }
            }
        }
        NowCard("테마", "ReNow · DeckNow 와 같은 심플 라이트 · 심플 다크") {
            val sysDark = (ctx.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
            Toggle("이 기기의 밝은/어두운 모드 따라가기 (자동)", Store.theme == "system", "지금 기기: " + if (sysDark) "어두움" else "밝음") { on ->
                Store.saveTheme(if (on) "system" else if (p.dark) "dark" else "light")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 4.dp)) {
                ThemeTile("심플 라이트", SimpleLight, !p.dark, Modifier.weight(1f)) { Store.saveTheme("light") }
                ThemeTile("심플 다크", SimpleDark, p.dark, Modifier.weight(1f)) { Store.saveTheme("dark") }
            }
        }
        NowCard("업데이트") {
            Toggle("하루 한 번 새 버전 확인", UpdateCheck.auto) { UpdateCheck.changeAuto(it) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("지금 버전 ${UpdateCheck.current(ctx)}", Modifier.weight(1f), fontSize = 14.sp, color = p.text)
                NowButton(if (UpdateCheck.checking) "확인 중…" else "업데이트 확인", enabled = !UpdateCheck.checking) { scope.launch { UpdateCheck.autoCheck(ctx, force = true) } }
            }
            if (UpdateCheck.offer == null) UpdateCheck.status?.let { Text(it, fontSize = 13.sp, color = p.sub) }
        }
        if (Store.paired) NowCard("연결", "PC: ${Store.pcName}") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NowButton("이 폰으로 테스트") { scope.launch { selfTest(ctx) } }
                NowButton("연결 끊기", danger = true) { Store.unpair(); ListenService.stop(ctx) }
            }
            Text("다른 PC 로 바꾸려면:", fontSize = 13.sp, color = p.sub, modifier = Modifier.padding(top = 4.dp))
            PairButtons(ctx)
        }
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
    NowCard("새 버전 ${r.versionText} 이 나왔어요", "지금 ${UpdateCheck.current(ctx)}" + (if (r.apkSize > 0) " · ${r.apkSize / 1_048_576} MB" else ""),
        Modifier.border(1.5.dp, p.accent, CardShape)) {
        if (r.notes.isNotBlank()) Text(r.notes.lines().filter { it.isNotBlank() }.take(6).joinToString(" · "), fontSize = 13.sp, color = p.text, maxLines = 6, overflow = TextOverflow.Ellipsis)
        if (UpdateCheck.progress >= 0) LinearProgressIndicator(progress = { UpdateCheck.progress / 100f }, Modifier.fillMaxWidth(), gapSize = 0.dp, drawStopIndicator = {})
        UpdateCheck.status?.let { Text(it, fontSize = 13.sp, color = p.sub) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(enabled = UpdateCheck.progress < 0, shape = CtlShape, onClick = {
                if (r.apkUrl != null) scope.launch { UpdateCheck.downloadAndInstall(ctx, r) }
                else runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(r.url))) }
            }) { Text(if (UpdateCheck.progress >= 0) "받는 중 ${UpdateCheck.progress}%" else if (r.apkUrl != null) "받아서 설치" else "릴리스 열기", fontWeight = FontWeight.Bold) }
            NowButton("나중에") { UpdateCheck.later(r) }
        }
    }
}

/** 이 폰에서 같은 비밀 토픽으로 암호화한 테스트를 올려, 구독 경로가 살아 있는지 확인 */
private suspend fun selfTest(ctx: MainActivity) {
    val key = Store.key ?: return
    val j = JSONObject().put("v", 1).put("kind", "test").put("title", "🔔 폰에서 보낸 테스트")
        .put("body", "중계 서버를 거쳐 다시 이 폰으로 돌아왔습니다. 연결이 잘 되어 있어요.").put("ts", System.currentTimeMillis())
    val r = withContext(Dispatchers.IO) {
        runCatching {
            OkHttpClient().newCall(Request.Builder().url("${Store.server}/${Store.topic}")
                .post(Crypto.seal(j, key).toRequestBody("text/plain".toMediaType())).build()).execute().use { it.code }
        }
    }
    Toast.makeText(ctx, r.fold({ if (it in 200..299) "보냈습니다. 곧 알림이 와야 합니다." else "실패: HTTP $it" }, { "실패: ${it.message}" }), Toast.LENGTH_LONG).show()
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
private fun AlertCard(a: Alert) {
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
                Text(SimpleDateFormat("M/d HH:mm", Locale.KOREA).format(Date(a.ts)), fontSize = 12.sp, color = p.sub)
            }
            if (a.body != a.ask) Text(a.body, fontSize = 14.sp, color = p.text, maxLines = if (open) 30 else 3, overflow = TextOverflow.Ellipsis)
            a.how?.let { Text(it, fontSize = 12.sp, color = p.sub) }
            a.ask?.let {
                Surface(color = p.surface2, shape = CtlShape) {
                    Column(Modifier.padding(10.dp)) {
                        Text("❓ $it", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = p.text)
                        if (a.options.isNotEmpty()) Text("선택지: " + a.options.joinToString(" / "), fontSize = 12.sp, color = p.text)
                        Text("답은 PC 의 Claude 에서 해 주세요", fontSize = 11.sp, color = p.sub)
                    }
                }
            }
            if (a.followups.isNotEmpty()) Text("➕ 후속 작업 제안: " + a.followups.joinToString(", "), fontSize = 13.sp, color = p.text)
            if (open) {
                if (a.files.isNotEmpty()) Text("수정한 파일: " + a.files.joinToString(", "), fontSize = 12.sp, color = p.sub)
                a.detail?.let { HorizontalDivider(Modifier.padding(vertical = 6.dp), color = p.border); Text(it, fontSize = 13.sp, color = p.text) }
            } else if (a.detail != null) Text("눌러서 전문 보기", fontSize = 11.sp, color = p.accent)
        }
    }
}
