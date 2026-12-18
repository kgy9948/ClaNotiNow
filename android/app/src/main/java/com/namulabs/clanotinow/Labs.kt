package com.namulabs.clanotinow

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings

/**
 * 실험실 2차: 시스템을 건드리는 실험 기능. 바꾸기 전 값은 Store.setBak 으로 저장하고, 끄거나 '모두 되돌리기'에서 정확히 복원한다.
 *  - dndAsk: 방해 금지 접근 권한(사용자가 시스템 화면에서 줌)으로 '방해 금지 무시' 질문 채널을 만든다
 *  - mobileData: Settings.Global.mobile_data_always_on = 1 (WRITE_SECURE_SETTINGS 를 adb 로 준 경우만)
 */
object SysLabs {
    const val CH_ASK_DND = "ask_dnd"
    const val MOBILE_KEY = "mobile_data_always_on"
    private const val NULL = "<null>"
    val ADB_GRANT = "adb shell pm grant com.namulabs.clanotinow android.permission.WRITE_SECURE_SETTINGS"
    fun adbRestore(v: String?) = if (v == null || v == NULL) "adb shell settings delete global $MOBILE_KEY" else "adb shell settings put global $MOBILE_KEY $v"

    // ── 방해 금지 뚫기 ──
    fun dndAccess(ctx: Context) = ctx.getSystemService(NotificationManager::class.java).isNotificationPolicyAccessGranted

    fun openDndSettings(ctx: Context) {
        runCatching { ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    /** 켜기: 원래 권한 상태를 백업하고, 권한이 없으면 시스템 화면을 연다 (채널은 권한이 생긴 뒤 처음 보낼 때 만든다) */
    fun dndOn(ctx: Context) {
        if (Store.bak("dndAsk") == null) Store.setBak("dndAsk", dndAccess(ctx).toString())
        Store.setLab("dndAsk", true)
        if (!dndAccess(ctx)) openDndSettings(ctx)
    }

    /** 끄기: 채널을 지우고, 원래 권한이 없었는데 지금 있으면 권한 화면을 열어 사용자가 끄게 한다 (앱은 스스로 권한을 내려놓을 수 없음). 화면을 열었으면 true */
    fun dndOff(ctx: Context): Boolean {
        Store.setLab("dndAsk", false)
        runCatching { ctx.getSystemService(NotificationManager::class.java).deleteNotificationChannel(CH_ASK_DND) }
        val hadAccess = Store.bak("dndAsk")
        Store.setBak("dndAsk", null)
        if (hadAccess == "false" && dndAccess(ctx)) { openDndSettings(ctx); return true }
        return false
    }

    /** 질문 알림 채널: 실험 기능이 켜져 있고 권한이 있으면 방해 금지를 무시하는 채널 */
    fun askChannel(ctx: Context, normal: String): String {
        if (!Store.lab("dndAsk") || !dndAccess(ctx)) return normal
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CH_ASK_DND) == null) runCatching {
            nm.createNotificationChannel(NotificationChannel(CH_ASK_DND, ctx.getString(R.string.ch_ask_dnd), NotificationManager.IMPORTANCE_HIGH).apply {
                description = ctx.getString(R.string.ch_ask_dnd_d); setBypassDnd(true)
            })
        }
        return CH_ASK_DND
    }

    // ── 모바일 데이터 항상 켜 두기 ──
    fun canWriteSecure(ctx: Context) = ctx.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    fun mobileNow(ctx: Context): String? = runCatching { Settings.Global.getString(ctx.contentResolver, MOBILE_KEY) }.getOrNull()

    /** 켜기: 원래 값을 백업하고 1 로. 실패하면 오류 글 */
    fun mobileOn(ctx: Context): String? {
        if (!canWriteSecure(ctx)) return ctx.getString(R.string.lab_need_adb)
        return try {
            // 읽기가 막히면(예외) 정확한 백업을 못 하므로 바꾸지 않는다
            val cur = Settings.Global.getString(ctx.contentResolver, MOBILE_KEY)
            if (Store.bak("mobileData") == null) Store.setBak("mobileData", cur ?: NULL)
            Settings.Global.putString(ctx.contentResolver, MOBILE_KEY, "1")
            Store.setLab("mobileData", true); null
        } catch (e: Exception) { if (!Store.lab("mobileData")) Store.setBak("mobileData", null); e.message ?: e.javaClass.simpleName }
    }

    /** 끄기: 백업한 값을 그대로 다시 쓴다 (원래 없던 키면 지움). 못 쓰면 adb 되돌리기 명령을 담은 오류 글, 백업은 남겨 둔다 */
    fun mobileOff(ctx: Context): String? {
        Store.setLab("mobileData", false)
        val old = Store.bak("mobileData") ?: return null
        return try {
            if (!canWriteSecure(ctx)) throw SecurityException("WRITE_SECURE_SETTINGS")
            Settings.Global.putString(ctx.contentResolver, MOBILE_KEY, if (old == NULL) null else old)
            Store.setBak("mobileData", null); null
        } catch (_: Exception) { ctx.getString(R.string.lab_restore_fail, adbRestore(old)) }
    }

    /** 실험실 › 모두 되돌리기: 실험 기능을 모두 끄고 시스템 값을 원래대로. 사용자에게 보여 줄 글 (남은 할 일) 목록 */
    fun revertAll(ctx: Context): List<String> {
        val notes = mutableListOf<String>()
        if (Store.lab("dndAsk") || Store.bak("dndAsk") != null) { if (dndOff(ctx)) notes += ctx.getString(R.string.lab_dnd_revoke) }
        if (Store.lab("mobileData") || Store.bak("mobileData") != null) mobileOff(ctx)?.let { notes += it }
        for (k in Store.LABS) if (Store.lab(k)) Store.setLab(k, false)
        ListenService.refresh(ctx)
        return notes
    }
}
