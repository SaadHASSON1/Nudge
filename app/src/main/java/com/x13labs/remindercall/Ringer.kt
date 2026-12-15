package com.x13labs.remindercall

import android.content.Context

/**
 * بيرن هلق: مكالمة واردة بشاشة كاملة وصوت.
 * بيستعملها التذكير وبيستعملها كمان تنبيه الرسائل العاجلة (الرد التلقائي)، فالرنة وحدة بالزبط.
 * النص بيمرق بالذاكرة وبإشعار المكالمة بس، وما بينحفظ بأي ملف.
 */
object Ringer {
    /** callBackAttempt: رقم المحاولة إذا بدك يرجع يتصل لما ما ترد، أو null إذا لا. */
    fun ringNow(context: Context, text: String, speak: String, callBackAttempt: Int? = null) {
        if (callBackAttempt != null && Prefs.get(context, Prefs.CALL_BACK) && callBackAttempt < Prefs.CALL_BACK_MAX) {
            AlarmScheduler.scheduleCallBack(context, text, speak, callBackAttempt + 1)
        }
        DndBypass.enter(context) // إذا الخيار شغّال: بيرن حتى مع عدم الإزعاج
        CallState.start(context, text, speak)
        CallNotification.showIncoming(context, text, speak)
    }
}
