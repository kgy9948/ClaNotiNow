package com.namulabs.clanotinow

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.security.SecureRandom
import java.util.zip.Deflater
import java.util.zip.Inflater
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Store.init(this)
        Notifier.channels(this)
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
        if (options.isNotEmpty()) append("\n   선택지: ").append(options.joinToString(" / "))
        if (followups.isNotEmpty()) append("\n\n➕ 후속 작업 제안: ").append(followups.joinToString(", "))
    }.trim()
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

    fun init(ctx: Context) {
        p = ctx.getSharedPreferences("clanotinow", Context.MODE_PRIVATE)
        server = p.getString("server", "") ?: ""; topic = p.getString("topic", "") ?: ""; pcName = p.getString("pc", "") ?: ""
        resetFive = p.getBoolean("resetFive", true); resetWeek = p.getBoolean("resetWeek", true)
        theme = p.getString("theme", "system") ?: "system"
        usage = p.getString("usage", null)?.let { runCatching { JSONObject(it) }.getOrNull() }
        history.clear()
        runCatching { JSONArray(p.getString("history", "[]")).let { a -> for (i in 0 until a.length()) history.add(Alert(a.getJSONObject(i))) } }
    }

    fun saveTheme(t: String) { theme = t; p.edit().putString("theme", t).apply() }

    fun saveToggles() { p.edit().putBoolean("resetFive", resetFive).putBoolean("resetWeek", resetWeek).apply() }

    /** 페어링 코드: clanotinow://pair?v=1&s=<서버>&t=<토픽>&k=<키>&n=<PC 이름> */
    fun pair(code: String): String? {
        val u = runCatching { Uri.parse(code.trim()) }.getOrNull() ?: return "코드를 읽지 못했습니다"
        if (u.scheme != "clanotinow" || u.host != "pair") return "ClaNotiNow 페어링 코드가 아닙니다"
        val s = u.getQueryParameter("s") ?: return "서버 주소가 없습니다"
        val t = u.getQueryParameter("t") ?: return "토픽이 없습니다"
        val k = u.getQueryParameter("k") ?: return "키가 없습니다"
        if (runCatching { Crypto.b64(k) }.getOrNull()?.size != 32) return "키 형식이 맞지 않습니다"
        if (!s.startsWith("https://") && !s.startsWith("http://")) return "서버 주소 형식이 맞지 않습니다"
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
        p.edit().putString("history", JSONArray(history.map { it.json }).toString()).apply()
    }

    fun clearHistory() { history.clear(); p.edit().putString("history", "[]").apply() }

    fun saveUsage(u: JSONObject) { usage = u; p.edit().putString("usage", u.toString()).apply() }

    /** 같은 초기화를 두 번 알리지 않도록 */
    fun resetShown(key: String): Boolean = p.getBoolean("shown_$key", false)
    fun markResetShown(key: String) = p.edit().putBoolean("shown_$key", true).apply()
}
