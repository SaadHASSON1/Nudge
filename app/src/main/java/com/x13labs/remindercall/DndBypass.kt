package com.x13labs.remindercall

import android.app.NotificationManager
import android.content.Context

/**
 * «يرن حتى مع عدم الإزعاج»: وقت الرنة بس منطفي عدم الإزعاج، ولما ترد أو ترفض أو تخلص الرنة
 * منرجّعه متل ما كان بالزبط. بدها إذن «الوصول إلى عدم الإزعاج» من إعدادات التلفون.
 */
object DndBypass {
    private const val NAME = "dnd_bypass"
    private const val SAVED = "saved_filter"

    private fun nm(context: Context) = context.getSystemService(NotificationManager::class.java)

    fun hasAccess(context: Context) = nm(context).isNotificationPolicyAccessGranted

    /** قبل الرنة: إذا عدم الإزعاج شغّال، منحفظ وضعه ومنطفيه. */
    fun enter(context: Context) {
        if (!Prefs.get(context, Prefs.BYPASS_DND) || !hasAccess(context)) return
        val nm = nm(context)
        val now = nm.currentInterruptionFilter
        if (now == NotificationManager.INTERRUPTION_FILTER_ALL || now == NotificationManager.INTERRUPTION_FILTER_UNKNOWN) return
        val prefs = context.getSharedPreferences(NAME, Context.MODE_PRIVATE)
        // إذا في رنة قبلها لسا ما رجّعنا وضعها، منخلّي الوضع الأصلي المحفوظ
        if (prefs.getInt(SAVED, 0) == 0) prefs.edit().putInt(SAVED, now).commit()
        runCatching { nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL) }
    }

    /** بعد الرنة: منرجّع عدم الإزعاج متل ما كان. */
    fun restore(context: Context) {
        val prefs = context.getSharedPreferences(NAME, Context.MODE_PRIVATE)
        val saved = prefs.getInt(SAVED, 0)
        if (saved == 0) return
        prefs.edit().putInt(SAVED, 0).commit()
        if (hasAccess(context)) runCatching { nm(context).setInterruptionFilter(saved) }
    }
}
