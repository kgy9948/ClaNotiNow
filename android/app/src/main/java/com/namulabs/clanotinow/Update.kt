package com.namulabs.clanotinow

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * 업데이트 확인: GitHub 저장소(kgy9948/ClaNotiNow)의 최신 릴리스와 지금 버전을 비교한다.
 * 폰 APK 는 릴리스에 ClaNotiNow-<버전>.apk 로 올라간다.
 *  - 하루(20시간)에 한 번 자동 확인: 앱을 열 때 + 대기 서비스가 연결될 때 (설정에서 끔)
 *    새 버전이면 앱 위에 카드, 앱이 닫혀 있으면 '업데이트' 채널 알림 한 번 (버전마다 한 번만)
 *  - '받아서 설치': APK 를 앱 캐시에 받아 Android 설치 화면을 연다 (처음 한 번은 '이 출처 허용' 필요)
 */
object UpdateCheck {
    const val REPO = "kgy9948/PingMen"
    const val REPO_URL = "https://github.com/$REPO"
    private const val CH_UPDATE = "update"

    data class Release(val tag: String = "", val version: List<Int>? = null, val url: String = "$REPO_URL/releases",
                       val apkUrl: String? = null, val apkSize: Long = 0, val notes: String = "", val error: String? = null) {
        fun newerThan(current: String): Boolean {
            val v = version ?: return false
            val c = parse(current) ?: return true
            for (i in 0 until 3) { if (v[i] != c[i]) return v[i] > c[i] }
            return false
        }
        val versionText: String get() = version?.joinToString(".") ?: tag
    }

    fun parse(s: String?): List<Int>? {
        val m = Regex("""(\d+)\.(\d+)(?:\.(\d+))?""").find(s ?: "") ?: return null
        return listOf(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].ifEmpty { "0" }.toInt())
    }

    // ── 상태 (화면이 지켜봄) ──
    var last by mutableStateOf<Release?>(null)
    /** 화면 위 카드로 보여 줄 새 버전 (닫으면 null) */
    var offer by mutableStateOf<Release?>(null)
    /** 받는 중이면 0..100, 아니면 -1 */
    var progress by mutableStateOf(-1)
    var status by mutableStateOf<String?>(null)
    var checking by mutableStateOf(false)
    var auto by mutableStateOf(true)
        private set

    private lateinit var p: android.content.SharedPreferences

    fun init(ctx: Context) {
        if (::p.isInitialized) return
        p = ctx.getSharedPreferences("update", Context.MODE_PRIVATE)
        auto = p.getBoolean("auto", true)
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_UPDATE, ctx.getString(R.string.ch_update), NotificationManager.IMPORTANCE_LOW).apply { description = ctx.getString(R.string.ch_update_d) })
    }

    /** 앱을 열 때 한 번: 지난번에 받은 APK 정리 */
    fun cleanup(ctx: Context) { runCatching { File(ctx.cacheDir, "update").listFiles()?.forEach { it.delete() } } }

    fun changeAuto(on: Boolean) { auto = on; p.edit().putBoolean("auto", on).apply() }

    fun current(ctx: Context): String =
        runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "?"

    private val http by lazy { OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS).build() }

    suspend fun latest(current: String): Release = withContext(Dispatchers.IO) {
        val r = try {
            val req = Request.Builder().url("https://api.github.com/repos/$REPO/releases/latest")
                .header("Accept", "application/vnd.github+json").header("User-Agent", "PingMen-Android/$current").build()
            http.newCall(req).execute().use { r ->
                if (r.code == 404) return@use Release(error = Store.s(R.string.upd_no_release))
                if (r.code == 403) return@use Release(error = Store.s(R.string.upd_rate))
                if (!r.isSuccessful) return@use Release(error = "HTTP ${r.code}")
                val j = JSONObject(r.body?.string() ?: "{}")
                val tag = j.optString("tag_name")
                var apk: String? = null; var size = 0L
                val assets = j.optJSONArray("assets")
                if (assets != null) for (i in 0 until assets.length()) {
                    val a = assets.getJSONObject(i)
                    if (a.optString("name").endsWith(".apk", true)) { apk = a.optString("browser_download_url"); size = a.optLong("size") }
                }
                val v = parse(tag)
                Release(tag = tag, version = v, url = j.optString("html_url").ifEmpty { "$REPO_URL/releases" }, apkUrl = apk, apkSize = size,
                        notes = j.optString("body"), error = if (v == null) Store.s(R.string.upd_bad_tag, tag) else null)
            }
        } catch (e: Exception) { Release(error = e.message ?: e.javaClass.simpleName) }
        withContext(Dispatchers.Main) { last = r }
        r
    }

    /** 자동 확인 (20시간에 한 번). fromService 면 화면 대신 알림으로 (버전마다 한 번) */
    suspend fun autoCheck(ctx: Context, force: Boolean = false, fromService: Boolean = false) {
        init(ctx)
        if (!force && (!auto || System.currentTimeMillis() - p.getLong("lastCheck", 0) < 20 * 3600_000L)) return
        withContext(Dispatchers.Main) { checking = true }
        val cur = current(ctx)
        val r = latest(cur)
        withContext(Dispatchers.Main) { checking = false }
        if (r.error != null) { if (force) withContext(Dispatchers.Main) { status = ctx.getString(R.string.upd_failed, r.error) }; return }
        p.edit().putLong("lastCheck", System.currentTimeMillis()).apply()
        if (!r.newerThan(cur)) { if (force) withContext(Dispatchers.Main) { status = ctx.getString(R.string.upd_latest, cur) }; return }
        withContext(Dispatchers.Main) { status = null; if (force || p.getString("skip", null) != r.versionText) offer = r }
        if (fromService && p.getString("notified", null) != r.versionText) {
            p.edit().putString("notified", r.versionText).apply()
            val n = NotificationCompat.Builder(ctx, CH_UPDATE).setSmallIcon(R.drawable.ic_stat).setColor(0xFF2C7A2E.toInt())
                .setContentTitle(ctx.getString(R.string.upd_n_title, r.versionText)).setContentText(ctx.getString(R.string.upd_n_text, cur))
                .setAutoCancel(true).setContentIntent(Notifier.openApp(ctx)).build()
            runCatching { NotificationManagerCompat.from(ctx).notify(9, n) }
        }
    }

    /** 카드 '나중에': 이 버전은 다시 카드로 띄우지 않음 (설정에서는 그대로 보임) */
    fun later(r: Release) { p.edit().putString("skip", r.versionText).apply(); offer = null }

    /** APK 를 받아 Android 설치 화면을 연다 */
    suspend fun downloadAndInstall(ctx: Context, r: Release) {
        val url = r.apkUrl ?: run { status = ctx.getString(R.string.upd_no_apk); return }
        if (progress >= 0) return
        if (Build.VERSION.SDK_INT >= 26 && !ctx.packageManager.canRequestPackageInstalls()) {
            status = ctx.getString(R.string.upd_allow)
            runCatching { ctx.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + ctx.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            return
        }
        status = null; progress = 0
        val file = try {
            withContext(Dispatchers.IO) {
                val dir = File(ctx.cacheDir, "update").apply { mkdirs() }
                val f = File(dir, "PingMen-${r.versionText}.apk")
                val part = File(dir, f.name + ".part")
                http.newCall(Request.Builder().url(url).header("User-Agent", "PingMen-Android").build()).execute().use { resp ->
                    if (!resp.isSuccessful) throw java.io.IOException("HTTP ${resp.code}")
                    val body = resp.body ?: throw java.io.IOException(ctx.getString(R.string.upd_empty))
                    val total = body.contentLength().takeIf { it > 0 } ?: r.apkSize
                    var done = 0L; var lastP = -1
                    body.byteStream().use { inp ->
                        part.outputStream().use { out ->
                            val buf = ByteArray(64 * 1024)
                            while (true) {
                                val n = inp.read(buf); if (n < 0) break
                                out.write(buf, 0, n); done += n
                                if (total > 0) { val pc = (done * 100 / total).toInt(); if (pc != lastP) { lastP = pc; withContext(Dispatchers.Main) { progress = pc } } }
                            }
                        }
                    }
                    if (total > 0 && done != total) throw java.io.IOException(ctx.getString(R.string.upd_size, done, total))
                }
                f.delete(); if (!part.renameTo(f)) throw java.io.IOException(ctx.getString(R.string.upd_save))
                f
            }
        } catch (e: Exception) {
            progress = -1; status = ctx.getString(R.string.upd_dl_fail, e.message ?: e.javaClass.simpleName); return
        }
        progress = -1
        try {
            val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".update", file)
            AfterUpdate.mark(ctx)
            ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
            status = ctx.getString(R.string.upd_opened)
        } catch (e: Exception) { status = ctx.getString(R.string.upd_open_fail, e.message ?: e.javaClass.simpleName) }
    }
}
