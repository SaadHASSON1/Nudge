package com.x13labs.remindercall

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.x13labs.remindercall.autoreply.AutoReplyActivity
import com.x13labs.remindercall.autoreply.AutoReplyService
import com.x13labs.remindercall.autoreply.AutoReplyStore
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * ويدجيت الشاشة الرئيسية: المكالمة الجاية، ومفتاح وضع الدراسة، وزر ＋.
 * ما بيشتغل بالخلفية: بيتحدّث بس لما تتغيّر التذكيرات أو وضع الدراسة، ومرة كل نص ساعة لحتى "اليوم/غداً" يضل صح.
 */
class NudgeWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { manager.updateAppWidget(it, views(context)) }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_TOGGLE_STUDY) {
            val store = AutoReplyStore(context)
            store.setBool(AutoReplyStore.K_ENABLED, !store.enabled())
            refresh(context)
        }
    }

    companion object {
        const val ACTION_TOGGLE_STUDY = "com.x13labs.remindercall.TOGGLE_STUDY"

        /** نادِها كل ما يتغيّر شي بيبيّن بالويدجيت. ما بتعمل شي إذا ما في ويدجيت عالشاشة. */
        fun refresh(context: Context) {
            val app = context.applicationContext
            val manager = AppWidgetManager.getInstance(app) ?: return
            val ids = runCatching { manager.getAppWidgetIds(ComponentName(app, NudgeWidget::class.java)) }.getOrNull()
            if (ids == null || ids.isEmpty()) return
            val v = views(app)
            ids.forEach { manager.updateAppWidget(it, v) }
        }

        private fun views(context: Context): RemoteViews {
            val v = RemoteViews(context.packageName, R.layout.widget_nudge)
            // الويدجيت بيترسم بتطبيق الشاشة الرئيسية بلغته هو، فمنفرض اتجاه لغة Nudge (عربي = من اليمين)
            v.setInt(R.id.wRoot, "setLayoutDirection", context.resources.configuration.layoutDirection)
            val next = ReminderStore.load(context)
                .filter { it.timeMillis > System.currentTimeMillis() }
                .minByOrNull { it.timeMillis }
            if (next == null) {
                v.setTextViewText(R.id.wLabel, context.getString(R.string.no_calls))
                v.setTextViewText(R.id.wTime, "—")
                v.setTextViewText(R.id.wDay, "")
                v.setTextViewText(R.id.wText, "")
            } else {
                v.setTextViewText(R.id.wLabel, context.getString(R.string.next_call))
                v.setTextViewText(R.id.wTime, SimpleDateFormat("HH:mm", Locale.US).format(Date(next.timeMillis)))
                v.setTextViewText(R.id.wDay, day(context, next.timeMillis))
                v.setTextViewText(R.id.wText, next.text)
            }

            // وضع الدراسة
            val store = AutoReplyStore(context)
            val on = store.enabled()
            val access = AutoReplyService.hasAccess(context)
            v.setTextViewText(
                R.id.wStudy,
                context.getString(
                    when {
                        !on -> R.string.widget_study_off
                        store.config().dryRun -> R.string.widget_study_test
                        else -> R.string.widget_study_on
                    }
                )
            )
            v.setInt(R.id.wStudy, "setBackgroundResource", if (on) R.drawable.widget_pill_on else R.drawable.widget_pill_off)
            v.setTextColor(R.id.wStudy, if (on) 0xFFFF3D7F.toInt() else 0xFFFFFFFF.toInt())
            // إذا لسا ما في إذن الإشعارات، الكبسة بتفتح شاشة الإعداد بدل ما تشغّل شي ما رح يشتغل
            v.setOnClickPendingIntent(
                R.id.wStudy,
                if (access) PendingIntent.getBroadcast(
                    context, 1,
                    Intent(context, NudgeWidget::class.java).setAction(ACTION_TOGGLE_STUDY),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                ) else activity(context, 2, Intent(context, AutoReplyActivity::class.java))
            )

            v.setOnClickPendingIntent(R.id.wRoot, activity(context, 3, Intent(context, MainActivity::class.java)))
            v.setOnClickPendingIntent(
                R.id.wAdd,
                activity(context, 4, Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_ADD, true))
            )
            return v
        }

        private fun activity(context: Context, code: Int, intent: Intent) = PendingIntent.getActivity(
            context, code,
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        private fun day(context: Context, millis: Long): String {
            val t = Calendar.getInstance().apply { timeInMillis = millis }
            val today = Calendar.getInstance()
            val tomorrow = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 1) }
            fun same(a: Calendar, b: Calendar) =
                a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
            return when {
                same(t, today) -> context.getString(R.string.today)
                same(t, tomorrow) -> context.getString(R.string.tomorrow)
                else -> SimpleDateFormat("EEE d MMM", Lang.dateLocale(context)).format(Date(millis))
            }
        }
    }
}
