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

private val Green = Color(0xFF2E8B57)
private val Coral = Color(0xFFFF8A5B)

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
            val scheme = if (dark) darkColorScheme(primary = Color(0xFF6FD69B), onPrimary = Color(0xFF0B3D22), secondary = Coral, background = Color(0xFF0F1512), surface = Color(0xFF0F1512), surfaceVariant = Color(0xFF1C2621))
                         else lightColorScheme(primary = Green, secondary = Coral, background = Color(0xFFF6FAF7), surface = Color(0xFFF6FAF7), surfaceVariant = Color(0xFFE6F0E9))
            MaterialTheme(colorScheme = scheme) { Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { Screen() } }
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
    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
        contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(R.drawable.app_logo), null, Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("ClaNotiNow", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text("Claude Code 가 일을 마치면 알려 드려요", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { showSettings = !showSettings }) { Icon(Icons.Filled.Settings, "설정") }
            }
        }
        UpdateCheck.offer?.let { r -> item { UpdateCard(ctx, scope, r) } }
        item { StatusCard(ctx) }
        if (Store.usage != null) item { UsageCard() }
        if (showSettings || !Store.paired) item { SettingsCard(ctx, scope) }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("받은 알림", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                if (Store.history.isNotEmpty()) TextButton(onClick = { Store.clearHistory() }) { Text("모두 지우기") }
            }
        }
        if (Store.history.isEmpty()) item {
            Text("아직 없습니다. PC 의 ClaNotiNow 창에서 '테스트 알림 보내기'를 눌러 보세요.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
        }
        items(Store.history, key = { it.ts.toString() + it.title }) { AlertCard(it) }
    }
}

@Composable
private fun StatusCard(ctx: MainActivity) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            if (!Store.paired) {
                Text("PC 와 연결해 주세요", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text("PC 에서 ClaNotiNow.exe 를 열면 QR 코드가 보입니다.", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                PairButtons(ctx)
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(if (Store.connected) Color(0xFF3CB371) else Color(0xFFE0A030)))
                    Spacer(Modifier.width(8.dp))
                    Text(if (Store.connected) "연결됨 · 알림을 기다리는 중" else Store.status.ifEmpty { "연결 준비 중" }, fontWeight = FontWeight.Bold)
                }
                Text("PC: ${Store.pcName}", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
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
        }) { Icon(Icons.Filled.QrCodeScanner, null); Spacer(Modifier.width(6.dp)); Text("QR 찍기") }
        OutlinedButton(onClick = {
            val clip = ctx.getSystemService(ClipboardManager::class.java).primaryClip?.getItemAt(0)?.coerceToText(ctx)?.toString()
            if (clip.isNullOrBlank()) Toast.makeText(ctx, "클립보드가 비어 있습니다. PC 창에서 '코드 복사'를 누르세요.", Toast.LENGTH_LONG).show() else ctx.pairWith(clip)
        }) { Text("코드 붙여넣기") }
    }
}

@Composable
private fun UsageCard() {
    val u = Store.usage ?: return
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Claude 사용량", fontWeight = FontWeight.Bold)
            for ((k, label) in listOf("five" to "5시간", "week" to "주간")) {
                val w = u.optJSONObject(k) ?: continue
                val pct = w.optDouble("pct", 0.0).toFloat()
                val color = when { pct >= 90 -> Color(0xFFE5484D); pct >= 80 -> Color(0xFFF08C2E); else -> MaterialTheme.colorScheme.primary }
                Row { Text("$label  ${pct.toInt()}%", Modifier.weight(1f), fontSize = 14.sp); Text("초기화 ${ResetAlarm.fmt(w.optLong("reset"))}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                LinearProgressIndicator(progress = { (pct / 100f).coerceIn(0f, 1f) }, Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)), color = color, trackColor = color.copy(alpha = 0.18f))
            }
            Text("${SimpleDateFormat("M/d HH:mm", Locale.KOREA).format(Date(u.optLong("at") * 1000))} 기준", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@SuppressLint("BatteryLife")
@Composable
private fun SettingsCard(ctx: MainActivity, scope: kotlinx.coroutines.CoroutineScope) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("설정", fontWeight = FontWeight.Bold)
            Toggle("5시간 사용량 초기화 알림", Store.resetFive) { Store.resetFive = it; Store.saveToggles(); ResetAlarm.schedule(ctx) }
            Toggle("주간 사용량 완전 초기화 알림", Store.resetWeek) { Store.resetWeek = it; Store.saveToggles(); ResetAlarm.schedule(ctx) }
            Text("사용량 경고(80 · 90 · 99 · 100%)와 작업 알림 규칙은 PC 의 ClaNotiNow 창에서 고릅니다.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            val pm = ctx.getSystemService(PowerManager::class.java)
            if (!pm.isIgnoringBatteryOptimizations(ctx.packageName)) {
                Text("알림이 늦게 오면 배터리 최적화에서 빼 주세요.", fontSize = 13.sp)
                OutlinedButton(onClick = {
                    runCatching { ctx.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + ctx.packageName))) }
                }) { Text("배터리 최적화 제외") }
            }
            Spacer(Modifier.height(6.dp))
            Text("화면 테마", fontWeight = FontWeight.Bold)
            Toggle("시스템 테마 따라가기", Store.theme == "system") { on ->
                Store.saveTheme(if (on) "system" else if ((ctx.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES) "dark" else "light")
            }
            if (Store.theme != "system") Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((key, label) in listOf("dark" to "다크", "light" to "라이트")) {
                    FilterChip(selected = Store.theme == key, onClick = { Store.saveTheme(key) }, label = { Text(label) },
                        leadingIcon = if (Store.theme == key) ({ Icon(Icons.Filled.Check, null, Modifier.size(18.dp)) }) else null)
                }
            }
            Spacer(Modifier.height(6.dp))
            Text("업데이트", fontWeight = FontWeight.Bold)
            Toggle("하루 한 번 새 버전 확인", UpdateCheck.auto) { UpdateCheck.changeAuto(it) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("지금 버전 ${UpdateCheck.current(ctx)}", Modifier.weight(1f), fontSize = 14.sp)
                OutlinedButton(enabled = !UpdateCheck.checking, onClick = { scope.launch { UpdateCheck.autoCheck(ctx, force = true) } }) {
                    Text(if (UpdateCheck.checking) "확인 중…" else "업데이트 확인")
                }
            }
            if (UpdateCheck.offer == null) UpdateCheck.status?.let { Text(it, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            Spacer(Modifier.height(6.dp))
            if (Store.paired) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { scope.launch { selfTest(ctx) } }) { Text("이 폰으로 테스트") }
                    TextButton(onClick = { Store.unpair(); ListenService.stop(ctx) }) { Text("연결 끊기") }
                }
                Text("다른 PC 로 바꾸려면:", fontSize = 13.sp)
                PairButtons(ctx)
            }
        }
    }
}

@Composable
private fun UpdateCard(ctx: MainActivity, scope: kotlinx.coroutines.CoroutineScope, r: UpdateCheck.Release) {
    Card(colors = CardDefaults.cardColors(containerColor = Green.copy(alpha = 0.16f))) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("새 버전 ${r.versionText} 이 나왔어요", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text("지금 ${UpdateCheck.current(ctx)}" + (if (r.apkSize > 0) " · ${r.apkSize / 1_048_576} MB" else ""), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (r.notes.isNotBlank()) Text(r.notes.lines().filter { it.isNotBlank() }.take(6).joinToString(" · "), fontSize = 13.sp, maxLines = 6, overflow = TextOverflow.Ellipsis)
            if (UpdateCheck.progress >= 0) LinearProgressIndicator(progress = { UpdateCheck.progress / 100f }, Modifier.fillMaxWidth())
            UpdateCheck.status?.let { Text(it, fontSize = 13.sp) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(enabled = UpdateCheck.progress < 0, onClick = {
                    if (r.apkUrl != null) scope.launch { UpdateCheck.downloadAndInstall(ctx, r) }
                    else runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(r.url))) }
                }) { Text(if (UpdateCheck.progress >= 0) "받는 중 ${UpdateCheck.progress}%" else if (r.apkUrl != null) "받아서 설치" else "릴리스 열기") }
                TextButton(onClick = { UpdateCheck.later(r) }) { Text("나중에") }
            }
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
private fun Toggle(label: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!value) }.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), fontSize = 15.sp)
        Switch(checked = value, onCheckedChange = onChange)
    }
}

@Composable
private fun AlertCard(a: Alert) {
    var open by remember { mutableStateOf(false) }
    val accent = when (a.kind) { "ask", "input" -> Coral; "usage" -> Color(0xFFE5484D); "reset" -> Color(0xFF4A90D9); else -> MaterialTheme.colorScheme.primary }
    Card(Modifier.fillMaxWidth().animateContentSize().clickable { open = !open },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Row {
            Box(Modifier.width(4.dp).heightIn(min = 64.dp).background(accent))
            Column(Modifier.padding(14.dp).weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(a.title, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.weight(1f), maxLines = if (open) 3 else 1, overflow = TextOverflow.Ellipsis)
                    Text(SimpleDateFormat("M/d HH:mm", Locale.KOREA).format(Date(a.ts)), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (a.body != a.ask) Text(a.body, fontSize = 14.sp, maxLines = if (open) 30 else 3, overflow = TextOverflow.Ellipsis)
                a.how?.let { Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                a.ask?.let {
                    Surface(color = Coral.copy(alpha = 0.15f), shape = RoundedCornerShape(8.dp)) {
                        Column(Modifier.padding(10.dp)) {
                            Text("❓ $it", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            if (a.options.isNotEmpty()) Text("선택지: " + a.options.joinToString(" / "), fontSize = 12.sp)
                            Text("답은 PC 의 Claude 에서 해 주세요", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                if (a.followups.isNotEmpty()) Text("➕ 후속 작업 제안: " + a.followups.joinToString(", "), fontSize = 13.sp)
                if (open) {
                    if (a.files.isNotEmpty()) Text("수정한 파일: " + a.files.joinToString(", "), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    a.detail?.let { HorizontalDivider(Modifier.padding(vertical = 6.dp)); Text(it, fontSize = 13.sp) }
                } else if (a.detail != null) Text("눌러서 전문 보기", fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}
