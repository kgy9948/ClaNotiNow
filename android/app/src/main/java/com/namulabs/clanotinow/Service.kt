package com.namulabs.clanotinow

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.*
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.TimeUnit

/**
 * 중계 서버(ntfy)의 비밀 토픽을 계속 구독한다. 서버는 줄마다 JSON 이벤트를 보내고 45초마다 keepalive 를 보낸다.
 * 메시지가 오면 풀어서(Crypto.open) 알림을 띄운다. 끊기면 점점 늦게 다시 붙고, 네트워크가 바뀌면 바로 다시 붙는다.
 */
class ListenService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private var call: okhttp3.Call? = null
    private val http = OkHttpClient.Builder().readTimeout(100, TimeUnit.SECONDS).connectTimeout(15, TimeUnit.SECONDS).retryOnConnectionFailure(true).build()
    private var netCb: ConnectivityManager.NetworkCallback? = null
    /** 실험실 '잠금 화면에서 내용 숨기기': 잠금을 풀면 숨겨 둔 알림을 내용과 함께 다시 그림 */
    private var unlockRx: BroadcastReceiver? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val n = Notifier.ongoing(this)
        running = true
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE) else startForeground(1, n)
        if (!Store.paired) { stopSelf(); return START_NOT_STICKY }
        restart()
        if (netCb == null) {
            val cm = getSystemService(ConnectivityManager::class.java)
            netCb = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) { if (!Store.connected) restart() }
            }.also { runCatching { cm.registerDefaultNetworkCallback(it) } }
        }
        if (unlockRx == null) unlockRx = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) { Notifier.reveal(c) }
        }.also { runCatching { ContextCompat.registerReceiver(this, it, android.content.IntentFilter(Intent.ACTION_USER_PRESENT), ContextCompat.RECEIVER_NOT_EXPORTED) } }
        return START_STICKY
    }

    private fun restart() {
        call?.cancel(); job?.cancel()
        job = scope.launch { loop() }
    }

    private suspend fun loop() {
        var wait = 2_000L
        while (currentCoroutineContext().isActive && Store.paired) {
            try {
                val since = Store.lastId ?: Store.pairedAt.toString()
                val req = Request.Builder().url("${Store.server}/${Store.topic}/json?since=$since").header("User-Agent", "ClaNotiNow-Android/" + UpdateCheck.current(this)).build()
                Store.status = Store.s(R.string.st_connecting)
                val c = http.newCall(req); call = c
                c.execute().use { res ->
                    if (!res.isSuccessful) throw java.io.IOException("HTTP ${res.code}")
                    Store.connected = true; Store.status = Store.s(R.string.st_ok); wait = 2_000L
                    val src = res.body!!.source()
                    while (currentCoroutineContext().isActive) {
                        val line = src.readUtf8Line() ?: break
                        if (line.isBlank()) continue
                        handle(JSONObject(line))
                    }
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { Store.status = Store.s(R.string.st_retry, e.javaClass.simpleName) }
            Store.connected = false
            delay(wait); wait = (wait * 2).coerceAtMost(60_000L)
        }
    }

    private fun handle(ev: JSONObject) {
        // 연결 · keepalive 때마다 업데이트 자동 확인 차례인지 본다 (20시간에 한 번만 실제로 확인)
        if (ev.optString("event") in setOf("open", "keepalive")) scope.launch { runCatching { UpdateCheck.autoCheck(this@ListenService, fromService = true) } }
        if (ev.optString("event") != "message") return
        val id = ev.optString("id")
        val key = Store.key ?: return
        val a = try { Alert(Crypto.open(ev.optString("message"), key)) } catch (_: Exception) { Store.lastId = id; return }   // 다른 키 · 깨진 메시지는 건너뜀
        Store.lastId = id
        Notifier.receive(this, a)
    }

    override fun onDestroy() {
        call?.cancel(); scope.cancel()
        netCb?.let { runCatching { getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(it) } }
        unlockRx?.let { runCatching { unregisterReceiver(it) } }
        Store.connected = false
        running = false
        super.onDestroy()
    }

    companion object {
        @Volatile var running = false
        /** 대기 알림 다시 그리기 (실험실 '대기 표시에 사용량'을 바꿨거나 사용량이 새로 왔을 때) */
        fun refresh(ctx: Context) {
            if (running) runCatching { NotificationManagerCompat.from(ctx).notify(1, Notifier.ongoing(ctx)) }
        }
        fun start(ctx: Context) {
            if (!Store.paired) return
            runCatching { ContextCompat.startForegroundService(ctx, Intent(ctx, ListenService::class.java)) }
        }
        fun stop(ctx: Context) { ctx.stopService(Intent(ctx, ListenService::class.java)) }
    }
}

object Notifier {
    const val CH_SERVICE = "service"
    private const val CH_DONE = "done"
    const val CH_ASK = "ask"
    private const val CH_USAGE = "usage"
    private const val CH_RESET = "reset"

    fun channels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        fun ch(id: String, name: Int, imp: Int, desc: Int) = NotificationChannel(id, ctx.getString(name), imp).apply { description = ctx.getString(desc) }
        nm.createNotificationChannels(listOf(
            ch(CH_DONE, R.string.ch_done, NotificationManager.IMPORTANCE_DEFAULT, R.string.ch_done_d),
            ch(CH_ASK, R.string.ch_ask, NotificationManager.IMPORTANCE_HIGH, R.string.ch_ask_d),
            ch(CH_USAGE, R.string.ch_usage, NotificationManager.IMPORTANCE_HIGH, R.string.ch_usage_d),
            ch(CH_RESET, R.string.ch_reset, NotificationManager.IMPORTANCE_DEFAULT, R.string.ch_reset_d),
            ch(CH_SERVICE, R.string.ch_service, NotificationManager.IMPORTANCE_MIN, R.string.ch_service_d).apply { setShowBadge(false) },
        ))
    }

    /** 늘 떠 있는 대기 알림. 실험실 '대기 표시에 사용량'이 켜져 있으면 사용량 % 를 제목 옆에 */
    fun ongoing(ctx: Context): Notification {
        val text = if (Store.pcName.isNotEmpty()) ctx.getString(R.string.svc_text, Store.pcName) else ctx.getString(R.string.svc_unpaired)
        val usage = if (Store.lab("usageStatus")) usageShort(ctx) else null
        return NotificationCompat.Builder(ctx, CH_SERVICE)
            .setSmallIcon(R.drawable.ic_stat).setContentTitle(ctx.getString(R.string.svc_title) + (usage?.let { " · $it" } ?: ""))
            .setContentText(text).setOngoing(true).setOnlyAlertOnce(true).setPriority(NotificationCompat.PRIORITY_MIN)
            .setContentIntent(openApp(ctx)).build()
    }

    /** "5시간 75% · 주간 40%" (초기화 시각이 지난 값은 0%) */
    fun usageShort(ctx: Context): String? {
        val u = Store.usage ?: return null
        val now = System.currentTimeMillis() / 1000
        fun pct(k: String): Int { val w = u.optJSONObject(k) ?: return 0; val r = w.optLong("reset"); return if (r in 1..now) 0 else w.optDouble("pct", 0.0).toInt() }
        return ctx.getString(R.string.usage_short, pct("five"), pct("week"))
    }

    fun openApp(ctx: Context): PendingIntent = PendingIntent.getActivity(ctx, 0,
        Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    /** PC 에서 온 알림 처리: 기록 · 알림 · 사용량 갱신과 초기화 알람 */
    fun receive(ctx: Context, a: Alert) {
        a.usage?.let { Store.saveUsage(it); ResetAlarm.schedule(ctx); ListenService.refresh(ctx) }
        if (a.kind == "sync") return
        Store.add(a)
        val ch = when (a.kind) { "ask", "input" -> CH_ASK; "usage" -> CH_USAGE; else -> CH_DONE }
        val silent = silentFor(ch)
        clearAnswered(ctx, a)
        show(ctx, if (ch == CH_ASK) SysLabs.askChannel(ctx, CH_ASK) else ch, a.title, a.body, a.expanded(), notifId(a), silent)
        if (!silent && Store.lab("tts")) Speaker.say(ctx, a.title)
        if (ch == CH_ASK && Store.lab("nagAsk")) Nag.schedule(ctx, a.ts, 1, System.currentTimeMillis())
    }

    fun notifId(a: Alert) = (a.ts % Int.MAX_VALUE).toInt()

    /** 실험실 '답한 질문 알림 치우기': 같은 세션에서 새 알림이 오면 (= Claude 가 다시 움직임) 그 세션의 앞 질문 알림을 치운다 */
    private fun clearAnswered(ctx: Context, a: Alert) {
        val s = a.session ?: return
        if (!Store.lab("clearAnswered") || a.group == "usage" || a.group == "reset") return
        val prev = Store.openAsk(s)
        if (prev != 0L && prev != a.ts) runCatching { NotificationManagerCompat.from(ctx).cancel((prev % Int.MAX_VALUE).toInt()) }
        Store.setOpenAsk(s, if (a.group == "ask") a.ts else null)
    }

    /** 잠금 중이라 내용을 숨기고 띄운 알림 (id → 다시 그릴 내용). 프로세스가 죽으면 잊지만 기록은 앱에 남아 있음 */
    private class Hidden(val ch: String, val title: String, val text: String, val big: String)
    private val hidden = java.util.concurrent.ConcurrentHashMap<Int, Hidden>()

    private fun locked(ctx: Context) = ctx.getSystemService(android.app.KeyguardManager::class.java).isKeyguardLocked

    /** 잠금을 풀었을 때: 숨겨 둔 알림을 소리 없이 내용과 함께 다시 그림 (사용자가 이미 지운 것은 건너뜀) */
    fun reveal(ctx: Context) {
        if (hidden.isEmpty()) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val alive = runCatching { nm.activeNotifications.map { it.id }.toSet() }.getOrDefault(emptySet())
        for ((id, h) in hidden.entries.toList()) {
            hidden.remove(id)
            if (id in alive) post(ctx, h.ch, h.title, h.text, h.big, id, silent = true)
        }
    }
    /** 방해 금지 시간이면 조용히 (질문 · 권한 확인은 설정에 따라 그대로 울림) */
    fun silentFor(ch: String) = Store.quietNow() && !(ch == CH_ASK && Store.quietAllowAsk)

    fun show(ctx: Context, ch: String, title: String, text: String, big: String, id: Int, silent: Boolean = false) {
        if (Store.lab("lockHide") && ch != CH_SERVICE && locked(ctx)) {
            hidden[id] = Hidden(ch, title, text, big)
            post(ctx, ch, ctx.getString(R.string.hidden_title), ctx.getString(R.string.hidden_text), ctx.getString(R.string.hidden_text), id, silent, secretLock = true)
            return
        }
        hidden.remove(id)
        post(ctx, ch, title, text, big, id, silent)
    }

    private fun post(ctx: Context, ch: String, title: String, text: String, big: String, id: Int, silent: Boolean = false, secretLock: Boolean = false) {
        val n: Notification = NotificationCompat.Builder(ctx, ch)
            .setSmallIcon(R.drawable.ic_stat).setColor(0xFF2E8B57.toInt())
            .setContentTitle(title).setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(big))
            .setAutoCancel(true).setContentIntent(openApp(ctx))
            .setSilent(silent)
            .apply { if (secretLock) setVisibility(NotificationCompat.VISIBILITY_PUBLIC) }
            .setPriority(if (silent) NotificationCompat.PRIORITY_LOW else if (ch == CH_ASK || ch == SysLabs.CH_ASK_DND || ch == CH_USAGE) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .build()
        runCatching { NotificationManagerCompat.from(ctx).notify(id, n) }
    }

    /** 실험실 '답 안 한 질문 다시 알리기': 같은 알림 번호로 다시 띄움 */
    fun nag(ctx: Context, a: Alert) {
        if (silentFor(CH_ASK)) return
        val title = ctx.getString(R.string.nag_prefix, a.title)
        show(ctx, SysLabs.askChannel(ctx, CH_ASK), title, a.body, a.expanded(), notifId(a))
        if (Store.lab("tts")) Speaker.say(ctx, title)
    }

    fun showReset(ctx: Context, which: String) {
        val week = which == "week"
        val title = ctx.getString(if (week) R.string.reset_w_title else R.string.reset_5_title)
        val text = ctx.getString(if (week) R.string.reset_w_text else R.string.reset_5_text)
        val a = Alert(JSONObject().put("kind", "reset").put("title", title).put("body", text).put("ts", System.currentTimeMillis()))
        Store.add(a)
        ListenService.refresh(ctx)
        show(ctx, CH_RESET, title, text, text, if (week) 902 else 901, silentFor(CH_RESET))
    }
}

/** 사용량 초기화 시각에 폰이 직접 알린다 (PC 가 꺼져 있어도). 시각은 PC 가 보낸 usage.five/week.reset */
object ResetAlarm {
    fun schedule(ctx: Context) {
        val u = Store.usage ?: return
        val am = ctx.getSystemService(AlarmManager::class.java)
        for ((which, on) in listOf("five" to Store.resetFive, "week" to Store.resetWeek)) {
            val pi = PendingIntent.getBroadcast(ctx, if (which == "five") 11 else 12,
                Intent(ctx, ResetReceiver::class.java).putExtra("which", which), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            am.cancel(pi)
            val reset = u.optJSONObject(which)?.optLong("reset") ?: 0L
            if (!on || reset <= 0 || Store.resetShown("$which:$reset")) continue
            val at = reset * 1000 + 5_000
            if (at < System.currentTimeMillis() - 6 * 3600_000L) continue   // 너무 오래된 값
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, maxOf(at, System.currentTimeMillis() + 1000), pi)
        }
    }

    fun fmt(sec: Long): String = SimpleDateFormat("M/d (E) a h:mm", Locale.getDefault()).format(Date(sec * 1000))
}

class ResetReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val which = intent.getStringExtra("which") ?: return
        val reset = Store.usage?.optJSONObject(which)?.optLong("reset") ?: return
        val k = "$which:$reset"
        if (Store.resetShown(k) || System.currentTimeMillis() < reset * 1000) return
        Store.markResetShown(k)
        Notifier.showReset(ctx, which)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        ListenService.start(ctx)
        ResetAlarm.schedule(ctx)
    }
}

/**
 * 실험실 '답 안 한 질문 다시 알리기': 질문 알림 뒤 5분마다 (최대 3번) 다시 울린다.
 * 그 사이 앱을 열었거나(lastSeen), 기록에서 지웠거나, 실험 기능을 껐으면 멈춘다.
 */
object Nag {
    private const val GAP = 5 * 60_000L
    const val MAX = 3

    /** since: 폰이 질문을 받은 시각 (PC 와 폰 시계가 달라도 '그 뒤에 앱을 열었나'를 바로 비교하려고) */
    fun schedule(ctx: Context, ts: Long, n: Int, since: Long) {
        val pi = PendingIntent.getBroadcast(ctx, (ts % 1_000_000).toInt() + 1000,
            Intent(ctx, NagReceiver::class.java).putExtra("ts", ts).putExtra("n", n).putExtra("since", since), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        ctx.getSystemService(AlarmManager::class.java).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + GAP, pi)
    }
}

class NagReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val ts = intent.getLongExtra("ts", 0); val n = intent.getIntExtra("n", 1); val since = intent.getLongExtra("since", 0)
        if (!Store.lab("nagAsk") || Store.lastSeen >= since || MainActivity.visible) return
        val a = Store.history.firstOrNull { it.ts == ts && it.group == "ask" } ?: return
        // 실험실 '답한 질문 알림 치우기'로 치운 질문은 다시 알리지 않음
        if (Store.lab("clearAnswered") && a.session != null && Store.openAsk(a.session!!) != ts) return
        Notifier.nag(ctx, a)
        if (n < Nag.MAX) Nag.schedule(ctx, ts, n + 1, since)
    }
}

/** 실험실 '알림 소리 내어 읽기': TextToSpeech 를 필요할 때만 켜고, 1분 동안 말할 게 없으면 끈다 */
object Speaker {
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    private var tts: android.speech.tts.TextToSpeech? = null
    private var ready = false
    private val pending = mutableListOf<String>()
    private val shutdown = Runnable { tts?.shutdown(); tts = null; ready = false }

    fun say(ctx: Context, text: String) {
        // 그림 문자는 읽지 않음
        val t = text.replace(Regex("[\\p{So}\\p{Sk}\\p{Cs}\\uFE0F\\u200D]"), "").trim()
        if (t.isEmpty()) return
        val am = ctx.getSystemService(android.media.AudioManager::class.java)
        if (am.ringerMode != android.media.AudioManager.RINGER_MODE_NORMAL) return   // 무음 · 진동 모드면 말하지 않음
        val app = ctx.applicationContext
        main.post {
            main.removeCallbacks(shutdown)
            val e = tts
            if (e != null && ready) { speak(e, t); return@post }
            pending += t
            if (e == null) tts = android.speech.tts.TextToSpeech(app) { st ->
                val engine = tts
                ready = st == android.speech.tts.TextToSpeech.SUCCESS && engine != null
                if (ready) { pending.forEach { speak(engine!!, it) } } else { engine?.shutdown(); tts = null }
                pending.clear()
            }
        }
    }

    private fun speak(e: android.speech.tts.TextToSpeech, t: String) {
        runCatching { e.language = if (t.any { it in '\uAC00'..'\uD7A3' }) Locale.KOREAN else Locale.getDefault() }
        val b = android.os.Bundle().apply { putInt(android.speech.tts.TextToSpeech.Engine.KEY_PARAM_STREAM, android.media.AudioManager.STREAM_NOTIFICATION) }
        e.speak(t, android.speech.tts.TextToSpeech.QUEUE_ADD, b, "cn" + System.nanoTime())
        main.removeCallbacks(shutdown); main.postDelayed(shutdown, 60_000)
    }
}
