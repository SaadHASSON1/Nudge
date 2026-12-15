package com.x13labs.remindercall

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * بيستقبل التذكير اللي بعتو Claude (رسالة Firebase فيها text و time)،
 * بيحفظو وبيجدول المكالمة. إذا الوقت هلق أو مرق، بيرن بعد ثانية ونص.
 */
class PushService : FirebaseMessagingService() {

    override fun onMessageReceived(message: RemoteMessage) {
        val data = message.data
        if (data["action"] == "cancel") {
            cancelReminder(data["id"].orEmpty())
            return
        }
        val text = data["text"]?.trim().orEmpty()
        if (text.isEmpty()) return

        val now = System.currentTimeMillis()
        val time = (data["time"]?.toLongOrNull() ?: now).coerceAtLeast(now + 1_500)
        val id = data["id"] ?: "claude_$now"
        if (ReminderStore.load(this).any { it.id == id }) return // وصلت مرتين

        val reminder = Reminder(id, time, text, fromClaude = true)
        ReminderStore.add(this, reminder)
        AlarmScheduler.schedule(this, reminder)
        Push.notifyChanged(this)

        // إذا المكالمة بعد أكتر من دقيقة، إشعار صغير يقلّك إنو وصل
        if (time - now > 60_000) showAdded(time, text)
    }

    /** Claude لغى تذكير: منشيل المنبّه ومنمحيه من المخزن. */
    private fun cancelReminder(id: String) {
        val reminder = ReminderStore.load(this).firstOrNull { it.id == id } ?: return
        AlarmScheduler.cancel(this, reminder)
        ReminderStore.remove(this, id)
        Push.notifyChanged(this)
        showNote(getString(R.string.reminder_cancelled), reminder.text, id.hashCode())
    }

    override fun onNewToken(token: String) {
        Push.updateServer(this, token)
    }

    private fun showAdded(time: Long, text: String) {
        val clock = SimpleDateFormat("HH:mm", Locale.US).format(Date(time))
        showNote(getString(R.string.will_call_at, clock), text, time.hashCode())
    }

    private fun showNote(title: String, text: String, notifId: Int) {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, getString(R.string.ch_updates), NotificationManager.IMPORTANCE_DEFAULT)
        )
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val n = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_call)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        nm.notify(notifId, n)
    }

    companion object {
        private const val CHANNEL_ID = "claude_updates_v1"
    }
}
