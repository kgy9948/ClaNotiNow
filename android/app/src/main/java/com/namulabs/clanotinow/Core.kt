package com.namulabs.clanotinow

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.security.SecureRandom
import java.util.Calendar
import java.util.zip.Deflater
import java.util.zip.Inflater
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Store.init(this)
        Notifier.channels(Store.app)
    }
}

/** PC 에서 온 알림 한 건 (PC 의 Alert JSON 그대로) */
data class Alert(val json: JSONObject) {
    val kind get() = json.optString("kind", "done")
    val title get() = json.optString("title")
    val body get() = json.optString("body")
    val how get() = json.optString("how").ifEmpty { null }
    val ask get() = json.optString("ask").ifEmpty { null }
    val detail get() = json.optString("detail").ifEmpty { null }
    val session get() = json.optString("session").ifEmpty { null }
    val ts get() = json.optLong("ts", System.currentTimeMillis())
    val options get() = json.optJSONArray("options").strings()
    val followups get() = json.optJSONArray("followups").strings()
    val files get() = json.optJSONArray("files").strings()
    val usage get() = json.optJSONObject("usage")

    /** 알림을 펼쳤을 때 보이는 전문 */
    fun expanded(): String = buildString {
        append(body)
        how?.let { append("\n").append(it) }
        ask?.takeIf { it != body }?.let { append("\n\n❓ ").append(it) }
        if (options.isNotEmpty()) append("\n   ").append(Store.s(R.string.options, options.joinToString(" / ")))
        if (followups.isNotEmpty()) append("\n\n").append(Store.s(R.string.followups, followups.joinToString(", ")))
    }.trim()

    /** 복사 · 공유용 전문: 펼친 글 + 수정한 파일 + 마지막 답변 */
    fun fullText(): String = buildString {
        append(title).append("\n\n").append(expanded())
        if (files.isNotEmpty()) append("\n\n").append(Store.s(R.string.files, files.joinToString(", ")))
        detail?.let { append("\n\n").append(it) }
    }.trim()

    /** 기록 거르기 묶음: done · ask · usage · reset */
    val group get() = when (kind) { "ask", "input" -> "ask"; "usage" -> "usage"; "reset" -> "reset"; else -> "done" }
}

private fun JSONArray?.strings(): List<String> = if (this == null) emptyList() else (0 until length()).map { optString(it) }.filter { it.isNotEmpty() }

/** PC 와 같은 형식: "cn1." + base64url(nonce12 + 암호문 + tag16), 평문은 raw deflate 로 줄인 JSON */
object Crypto {
    private val aad = "cn1".toByteArray()

    fun open(msg: String, key: ByteArray): JSONObject {
        require(msg.startsWith("cn1.")) { "ClaNotiNow 메시지가 아닙니다" }
        val all = b64(msg.substring(4))
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, all, 0, 12))
        c.updateAAD(aad)
        val packed = c.doFinal(all, 12, all.size - 12)
        val inf = Inflater(true); inf.setInput(packed)
        val out = ByteArrayOutputStream(); val buf = ByteArray(4096)
        while (!inf.finished()) { val n = inf.inflate(buf); if (n == 0 && (inf.needsInput() || inf.needsDictionary())) break; out.write(buf, 0, n) }
        inf.end()
        return JSONObject(out.toString("UTF-8"))
    }

    fun seal(json: JSONObject, key: ByteArray): String {
        val def = Deflater(9, true); def.setInput(json.toString().toByteArray()); def.finish()
        val out = ByteArrayOutputStream(); val buf = ByteArray(4096)
        while (!def.finished()) out.write(buf, 0, def.deflate(buf))
        def.end()
        val nonce = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
        c.updateAAD(aad)
        return "cn1." + Base64.encodeToString(nonce + c.doFinal(out.toByteArray()), Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    }

    fun b64(s: String): ByteArray = Base64.decode(s, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
}

/** 설정 · 기록 (SharedPreferences). Compose 화면이 바로 따라오도록 상태 값으로도 둔다 */
object Store {
    private lateinit var p: SharedPreferences
    /** 서비스 · 알림처럼 화면 밖에서 쓰는 문구 (기기 언어에 맞춘 values / values-ko) */
    lateinit var app: Context; private set
    fun s(id: Int, vararg a: Any): String = app.getString(id, *a)
    var server by mutableStateOf(""); private set
    var topic by mutableStateOf(""); private set
    var pcName by mutableStateOf(""); private set
    var resetFive by mutableStateOf(true)
    var resetWeek by mutableStateOf(true)
    /** 화면 테마: system(폰 설정 따라가기) · dark · light */
    var theme by mutableStateOf("system")
    var usage by mutableStateOf<JSONObject?>(null); private set
    val history = mutableStateListOf<Alert>()
    /** 연결 상태 (서비스가 바꿈) */
    var status by mutableStateOf("")
    var connected by mutableStateOf(false)

    val paired get() = topic.isNotEmpty() && key != null
    val key: ByteArray? get() = p.getString("key", null)?.let { runCatching { Crypto.b64(it) }.getOrNull() }
    var lastId: String?
        get() = p.getString("lastId", null)
        set(v) { p.edit().putString("lastId", v).apply() }
    val pairedAt get() = p.getLong("pairedAt", 0)

    /** 방해 금지 시간: 분 단위 (0..1439). from == to 이면 꺼진 것과 같음 */
    var quiet by mutableStateOf(false); private set
    var quietFrom by mutableStateOf(23 * 60); private set
    var quietTo by mutableStateOf(7 * 60); private set
    var quietAllowAsk by mutableStateOf(true); private set

    fun saveQuiet(on: Boolean = quiet, from: Int = quietFrom, to: Int = quietTo, allowAsk: Boolean = quietAllowAsk) {
        quiet = on; quietFrom = from; quietTo = to; quietAllowAsk = allowAsk
        p.edit().putBoolean("quiet", on).putInt("quietFrom", from).putInt("quietTo", to).putBoolean("quietAllowAsk", allowAsk).apply()
    }

    /** 지금 방해 금지 시간인지 */
    fun quietNow(now: Calendar = Calendar.getInstance()): Boolean {
        if (!quiet || quietFrom == quietTo) return false
        val m = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        return if (quietFrom < quietTo) m in quietFrom until quietTo else m >= quietFrom || m < quietTo
    }

    /** 실험실: 설정 키 lab.<이름>, 기본 꺼짐 */
    val labs = mutableStateMapOf<String, Boolean>()
    fun lab(name: String): Boolean = labs[name] ?: false
    fun setLab(name: String, on: Boolean) { labs[name] = on; p.edit().putBoolean("lab.$name", on).apply() }

    /** 앱을 마지막으로 본 시각 (답 안 한 질문 다시 알리기에서 씀) */
    var lastSeen: Long
        get() = p.getLong("lastSeen", 0)
        set(v) { p.edit().putLong("lastSeen", v).apply() }

    /** 화면 언어: system(기기 언어) · ko · en */
    var lang by mutableStateOf("system"); private set
    /** 기기 언어 대신 고른 언어로 문구를 읽는 Context (system 이면 그대로) */
    fun localize(base: Context, l: String = lang): Context {
        if (l != "ko" && l != "en") return base
        val conf = android.content.res.Configuration(base.resources.configuration)
        conf.setLocale(java.util.Locale.forLanguageTag(l))
        return base.createConfigurationContext(conf)
    }
    fun saveLang(l: String) { lang = l; p.edit().putString("lang", l).apply(); app = localize(app0) }
    private lateinit var app0: Context

    /** 첫 실행 설정 마법사: 한 번 열리면 '본 것' (setupDone). wizardOpen · wizardStep 은 화면을 다시 만들 때(언어 바꿈)도 이어지도록 여기에 */
    var setupDone by mutableStateOf(true); private set
    fun markSetupDone() { setupDone = true; p.edit().putBoolean("setupDone", true).apply() }
    var wizardOpen by mutableStateOf(false)
    var wizardStep by mutableStateOf(0)

    fun init(ctx: Context) {
        p = ctx.getSharedPreferences("clanotinow", Context.MODE_PRIVATE)
        app0 = ctx.applicationContext
        lang = p.getString("lang", "system") ?: "system"
        app = localize(app0)
        quiet = p.getBoolean("quiet", false); quietFrom = p.getInt("quietFrom", 23 * 60); quietTo = p.getInt("quietTo", 7 * 60)
        quietAllowAsk = p.getBoolean("quietAllowAsk", true)
        for (k in LABS) labs[k] = p.getBoolean("lab.$k", false)
        server = p.getString("server", "") ?: ""; topic = p.getString("topic", "") ?: ""; pcName = p.getString("pc", "") ?: ""
        resetFive = p.getBoolean("resetFive", true); resetWeek = p.getBoolean("resetWeek", true)
        theme = p.getString("theme", "system") ?: "system"
        usage = p.getString("usage", null)?.let { runCatching { JSONObject(it) }.getOrNull() }
        history.clear()
        runCatching { JSONArray(p.getString("history", "[]")).let { a -> for (i in 0 until a.length()) history.add(Alert(a.getJSONObject(i))) } }
        prune()
        // 1.5.0 전부터 쓰던 사람(연결했거나 기록 · 설정이 있음)에게는 업데이트 뒤 마법사를 띄우지 않는다
        setupDone = p.getBoolean("setupDone", false)
        if (!setupDone && (paired || history.isNotEmpty() || p.contains("lastSeen") || p.contains("theme"))) markSetupDone()
    }

    val LABS = listOf("tts", "usageStatus", "nagAsk", "autoPrune", "dndAsk", "mobileData", "lockHide", "clearAnswered")

    /** 실험실 시스템 튜닝의 원래 값 백업 (lab.bak.<이름>). 되돌리면 지운다 */
    fun bak(name: String): String? = p.getString("lab.bak.$name", null)
    fun setBak(name: String, v: String?) { p.edit().apply { if (v == null) remove("lab.bak.$name") else putString("lab.bak.$name", v) }.apply() }

    /** 실험실 '답한 질문 알림 치우기': 세션마다 아직 열려 있는 질문 알림의 ts */
    fun openAsk(session: String): Long = runCatching { JSONObject(p.getString("openAsk", "{}")!!).optLong(session, 0) }.getOrDefault(0)
    fun setOpenAsk(session: String, ts: Long?) {
        val j = runCatching { JSONObject(p.getString("openAsk", "{}")!!) }.getOrDefault(JSONObject())
        if (ts == null) j.remove(session) else j.put(session, ts)
        while (j.length() > 30) j.remove(j.keys().next())
        p.edit().putString("openAsk", j.toString()).apply()
    }

    fun saveTheme(t: String) { theme = t; p.edit().putString("theme", t).apply() }

    fun saveToggles() { p.edit().putBoolean("resetFive", resetFive).putBoolean("resetWeek", resetWeek).apply() }

    /** 페어링 코드: clanotinow://pair?v=1&s=<서버>&t=<토픽>&k=<키>&n=<PC 이름> */
    fun pair(code: String): String? {
        val u = runCatching { Uri.parse(code.trim()) }.getOrNull() ?: return s(R.string.pe_read)
        if (u.scheme != "clanotinow" || u.host != "pair") return s(R.string.pe_not)
        val s = u.getQueryParameter("s") ?: return s(R.string.pe_server)
        val t = u.getQueryParameter("t") ?: return s(R.string.pe_topic)
        val k = u.getQueryParameter("k") ?: return s(R.string.pe_key)
        if (runCatching { Crypto.b64(k) }.getOrNull()?.size != 32) return s(R.string.pe_keyfmt)
        if (!s.startsWith("https://") && !s.startsWith("http://")) return s(R.string.pe_serverfmt)
        p.edit().putString("server", s.trimEnd('/')).putString("topic", t).putString("key", k).putString("pc", u.getQueryParameter("n") ?: "PC")
            .putLong("pairedAt", System.currentTimeMillis() / 1000).remove("lastId").apply()
        server = s.trimEnd('/'); topic = t; pcName = u.getQueryParameter("n") ?: "PC"
        return null
    }

    fun unpair() {
        p.edit().remove("server").remove("topic").remove("key").remove("pc").remove("lastId").apply()
        server = ""; topic = ""; pcName = ""
    }

    fun add(a: Alert) {
        history.add(0, a)
        while (history.size > 100) history.removeAt(history.size - 1)
        if (!prune()) saveHistory()
    }

    private fun saveHistory() = p.edit().putString("history", JSONArray(history.map { it.json }).toString()).apply()

    fun remove(a: Alert) { if (history.remove(a)) saveHistory() }

    /** 실험실 '오래된 알림 자동 지우기'가 켜져 있으면 7일 지난 기록을 지운다. 지웠으면 true */
    fun prune(): Boolean {
        if (!lab("autoPrune")) return false
        val old = history.filter { it.ts < pruneBefore() }
        if (old.isEmpty()) return false
        history.removeAll(old.toSet()); saveHistory(); return true
    }
    fun pruneBefore() = System.currentTimeMillis() - 7 * 86_400_000L

    fun clearHistory() { history.clear(); p.edit().putString("history", "[]").apply() }

    fun saveUsage(u: JSONObject) { usage = u; p.edit().putString("usage", u.toString()).apply() }

    /** 같은 초기화를 두 번 알리지 않도록 */
    fun resetShown(key: String): Boolean = p.getBoolean("shown_$key", false)
    fun markResetShown(key: String) = p.edit().putBoolean("shown_$key", true).apply()
}
