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

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val n = NotificationCompat.Builder(this, Notifier.CH_SERVICE)
            .setSmallIcon(R.drawable.ic_stat).setContentTitle("ClaNotiNow 대기 중")
            .setContentText(if (Store.pcName.isNotEmpty()) "${Store.pcName} 의 Claude Code 알림을 기다립니다" else "PC 와 연결해 주세요")
            .setOngoing(true).setPriority(NotificationCompat.PRIORITY_MIN)
            .setContentIntent(Notifier.openApp(this)).build()
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE) else startForeground(1, n)
        if (!Store.paired) { stopSelf(); return START_NOT_STICKY }
        restart()
        if (netCb == null) {
            val cm = getSystemService(ConnectivityManager::class.java)
            netCb = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) { if (!Store.connected) restart() }
            }.also { runCatching { cm.registerDefaultNetworkCallback(it) } }
        }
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
                Store.status = "연결 중…"
                val c = http.newCall(req); call = c
                c.execute().use { res ->
                    if (!res.isSuccessful) throw java.io.IOException("HTTP ${res.code}")
                    Store.connected = true; Store.status = "연결됨"; wait = 2_000L
                    val src = res.body!!.source()
                    while (currentCoroutineContext().isActive) {
                        val line = src.readUtf8Line() ?: break
                        if (line.isBlank()) continue
                        handle(JSONObject(line))
                    }
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { Store.status = "다시 연결 대기 (${e.javaClass.simpleName})" }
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
        Store.connected = false
        super.onDestroy()
    }

    companion object {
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
    private const val CH_ASK = "ask"
    private const val CH_USAGE = "usage"
    private const val CH_RESET = "reset"

    fun channels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannels(listOf(
            NotificationChannel(CH_DONE, "작업 완료", NotificationManager.IMPORTANCE_DEFAULT).apply { description = "Claude 가 일을 마쳤을 때" },
            NotificationChannel(CH_ASK, "답 · 확인이 필요함", NotificationManager.IMPORTANCE_HIGH).apply { description = "Claude 가 질문하거나 권한 확인을 기다릴 때" },
            NotificationChannel(CH_USAGE, "사용량 경고", NotificationManager.IMPORTANCE_HIGH).apply { description = "5시간 · 주간 사용량이 80 · 90 · 99 · 100% 를 넘을 때" },
            NotificationChannel(CH_RESET, "사용량 초기화", NotificationManager.IMPORTANCE_DEFAULT).apply { description = "5시간 · 주간 사용량이 초기화될 때" },
            NotificationChannel(CH_SERVICE, "대기 중 표시", NotificationManager.IMPORTANCE_MIN).apply { description = "알림을 기다리는 동안 보이는 표시 (꺼도 됨)"; setShowBadge(false) },
        ))
    }

    fun openApp(ctx: Context): PendingIntent = PendingIntent.getActivity(ctx, 0,
        Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    /** PC 에서 온 알림 처리: 기록 · 알림 · 사용량 갱신과 초기화 알람 */
    fun receive(ctx: Context, a: Alert) {
        a.usage?.let { Store.saveUsage(it); ResetAlarm.schedule(ctx) }
        if (a.kind == "sync") return
        Store.add(a)
        val ch = when (a.kind) { "ask", "input" -> CH_ASK; "usage" -> CH_USAGE; else -> CH_DONE }
        show(ctx, ch, a.title, a.body, a.expanded(), (a.ts % Int.MAX_VALUE).toInt())
    }

    fun show(ctx: Context, ch: String, title: String, text: String, big: String, id: Int) {
        val n: Notification = NotificationCompat.Builder(ctx, ch)
            .setSmallIcon(R.drawable.ic_stat).setColor(0xFF2E8B57.toInt())
            .setContentTitle(title).setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(big))
            .setAutoCancel(true).setContentIntent(openApp(ctx))
            .setPriority(if (ch == CH_ASK || ch == CH_USAGE) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .build()
        runCatching { NotificationManagerCompat.from(ctx).notify(id, n) }
    }

    fun showReset(ctx: Context, which: String) {
        val week = which == "week"
        val title = if (week) "🎉 주간 사용량 완전 초기화" else "🔄 5시간 사용량 초기화"
        val text = if (week) "이번 주 한도가 새로 시작되었습니다. Claude 를 다시 마음껏 쓸 수 있어요." else "5시간 한도가 다시 채워졌습니다."
        val a = Alert(JSONObject().put("kind", "reset").put("title", title).put("body", text).put("ts", System.currentTimeMillis()))
        Store.add(a)
        show(ctx, CH_RESET, title, text, text, if (week) 902 else 901)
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

    fun fmt(sec: Long): String = SimpleDateFormat("M/d (E) a h:mm", Locale.KOREA).format(Date(sec * 1000))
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
