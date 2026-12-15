package com.x13labs.remindercall

import android.app.Application

/** أول شي بيشتغل بالتطبيق: بيجهّز الربط مع Firebase وبيرجّع المنبهات. */
class ReminderApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Push.init(this)
        // إذا النظام سكّر التطبيق غصب (Honor بيعملها لتوفير البطارية) بتنمسح المنبهات،
        // فكل ما يشتغل التطبيق منرجع نجدولها. ما بتضر لأنها بتستبدل نفس المنبه.
        AlarmScheduler.rescheduleAll(this)
        removeOldCalendarJobs()
        com.x13labs.remindercall.autoreply.AutoReplyStore(this).migrateFromTranslation() // مرة وحدة بس
    }

    /** النسخ القديمة كانت تقرا التقويم بالخلفية كل ربع ساعة. منمسح هالشغلات إذا لسا موجودة. */
    private fun removeOldCalendarJobs() {
        val js = getSystemService(android.app.job.JobScheduler::class.java) ?: return
        js.allPendingJobs.filter { it.service.className.endsWith("CalendarSyncJob") }.forEach { js.cancel(it.id) }
    }
}
