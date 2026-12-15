package com.x13labs.remindercall

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Person
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build

/**
 * "المكالمة الواردة": إشعار من نوع مكالمة، بيرن بنغمة الرنين تبع تلفونك،
 * وبيفتح شاشة CallActivity كاملة إذا التلفون مقفول.
 */
object CallNotification {
    const val CALLER_NAME = "Claude"         // غيّر الاسم اللي بيطلع كإنو هو المتصل
    private const val CHANNEL_ID = "incoming_calls_v1"
    private const val NOTIFICATION_ID = 1313
    private const val ONGOING_CHANNEL_ID = "ongoing_calls_v1"
    private const val ONGOING_ID = 1314
    private const val MISSED_CHANNEL_ID = "missed_calls_v1"
    private const val MISSED_ID = 1315
    const val RING_TIMEOUT_MS = 45_000L      // إذا ما رديت خلال 45 ثانية بتوقف الرنة

    fun createChannel(context: Context) {
        val ringtone = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        val audio = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val channel = NotificationChannel(CHANNEL_ID, context.getString(R.string.ch_calls), NotificationManager.IMPORTANCE_HIGH).apply {
            description = context.getString(R.string.ch_calls_desc)
            setSound(ringtone, audio)
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 1000, 1000)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel)
    }

    /**
     * شو بيحكي بالمكالمة. Claude بيكتب الجملة كاملة وطبيعية (متل "كيفك؟ لا تنسى...")،
     * فبتنقرا متل ما هي. التذكيرات اللي من التطبيق منزيد عليها تحية، باسمك إذا كاتبه بالإعدادات.
     */
    fun spokenFor(context: Context, id: String, text: String): String {
        if (id.startsWith("claude_")) return text
        val name = Prefs.string(context, Prefs.USER_NAME).trim()
        val talk = Lang.speech(context, Lang.hasArabic(text)) // التحية بلغة التذكير
        return if (name.isEmpty()) talk.getString(R.string.greet, text) else talk.getString(R.string.greet_named, name, text)
    }

    fun showIncoming(context: Context, text: String, speak: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return // بلا إذن الإشعارات ما منقدر نرن

        createChannel(context)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        try {
            manager.notify(NOTIFICATION_ID, build(context, text, speak, useCallStyle = true))
        } catch (e: IllegalArgumentException) {
            // بعض النسخ بترفض شكل "المكالمة" إذا إذن الشاشة الكاملة مسكّر، فمنطلّع إشعار عادي فيه زرين
            manager.notify(NOTIFICATION_ID, build(context, text, speak, useCallStyle = false))
        }
    }

    fun cancel(context: Context) {
        (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(NOTIFICATION_ID)
    }

    /**
     * بعد ما ترد: إشعار "مكالمة جارية" ساكت فيه عدّاد، متل المكالمات العادية.
     * هاد كمان بيخلّي الشاشة تضل فوق قفل التلفون (Honor بيرجّع القفل إذا ما في مكالمة).
     */
    fun showOngoing(context: Context, text: String, speak: String, since: Long) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel(ONGOING_CHANNEL_ID, context.getString(R.string.ch_ongoing), NotificationManager.IMPORTANCE_LOW).apply {
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
        )
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val open = PendingIntent.getActivity(context, 4, CallActivity.intent(context, text, speak, answered = true), flags)
        val hangUp = PendingIntent.getActivity(context, 5, CallActivity.hangUpIntent(context), flags)
        val builder = Notification.Builder(context, ONGOING_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_call)
            .setContentTitle(CALLER_NAME)
            .setContentText(text)
            .setCategory(Notification.CATEGORY_CALL)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setWhen(since)
            .setUsesChronometer(true)
            .setContentIntent(open)
            .setFullScreenIntent(open, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val caller = Person.Builder().setName(CALLER_NAME).setImportant(true).build()
            builder.setStyle(Notification.CallStyle.forOngoingCall(caller, hangUp))
        } else {
            val icon = Icon.createWithResource(context, R.drawable.ic_call_end)
            builder.addAction(Notification.Action.Builder(icon, context.getString(R.string.end_call), hangUp).build())
        }
        try {
            manager.notify(ONGOING_ID, builder.build())
        } catch (e: IllegalArgumentException) {
            builder.setStyle(null)
            manager.notify(ONGOING_ID, builder.build())
        }
    }

    /** "مكالمة فايتة" فيها زر "رجّع اتصل" وزر "بعد ربع ساعة". */
    fun showMissed(context: Context, text: String, speak: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel(MISSED_CHANNEL_ID, context.getString(R.string.ch_missed), NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = context.getString(R.string.ch_missed_desc)
            }
        )
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val callBack = PendingIntent.getActivity(context, 6, CallActivity.intent(context, text, speak, answered = true), flags)
        val snooze = PendingIntent.getBroadcast(
            context, 7,
            Intent(context, AlarmReceiver::class.java).setAction(AlarmReceiver.ACTION_SNOOZE)
                .putExtra(AlarmReceiver.EXTRA_TEXT, text)
                .putExtra(AlarmReceiver.EXTRA_SPEAK, speak)
                .putExtra(AlarmReceiver.EXTRA_MINUTES, 15),
            flags,
        )
        val icon = Icon.createWithResource(context, R.drawable.ic_call)
        val n = Notification.Builder(context, MISSED_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_call)
            .setContentTitle(context.getString(R.string.missed_title, CALLER_NAME))
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setCategory(Notification.CATEGORY_MISSED_CALL)
            .setColor(context.getColor(R.color.primary))
            .setContentIntent(callBack)
            .setAutoCancel(true)
            .addAction(Notification.Action.Builder(icon, context.getString(R.string.call_back), callBack).build())
            .addAction(Notification.Action.Builder(icon, context.getString(R.string.in_15_min), snooze).build())
            .build()
        manager.notify(MISSED_ID, n)
    }

    fun cancelMissed(context: Context) {
        (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(MISSED_ID)
    }

    fun cancelOngoing(context: Context) {
        (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(ONGOING_ID)
    }

    private fun build(context: Context, text: String, speak: String, useCallStyle: Boolean): Notification {
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val fullScreen = PendingIntent.getActivity(context, 1, CallActivity.intent(context, text, speak, answered = false), flags)
        val answer = PendingIntent.getActivity(context, 2, CallActivity.intent(context, text, speak, answered = true), flags)
        val decline = PendingIntent.getBroadcast(
            context, 3, Intent(context, AlarmReceiver::class.java).setAction(AlarmReceiver.ACTION_DECLINE), flags
        )

        val builder = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_call)
            .setContentTitle(CALLER_NAME)
            .setContentText(context.getString(R.string.reminder_call))
            .setCategory(Notification.CATEGORY_CALL)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setTimeoutAfter(RING_TIMEOUT_MS)
            .setFullScreenIntent(fullScreen, true)

        if (useCallStyle && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // شكل المكالمة الرسمي تبع أندرويد 12+ (زر أخضر وزر أحمر)
            val caller = Person.Builder().setName(CALLER_NAME).setImportant(true).build()
            builder.setStyle(Notification.CallStyle.forIncomingCall(caller, decline, answer))
        } else {
            val icon = Icon.createWithResource(context, R.drawable.ic_call)
            builder.addAction(Notification.Action.Builder(icon, context.getString(R.string.decline), decline).build())
            builder.addAction(Notification.Action.Builder(icon, context.getString(R.string.answer), answer).build())
        }

        val notification = builder.build()
        notification.flags = notification.flags or Notification.FLAG_INSISTENT // الرنة بتضل تعيد لحتى ترد
        return notification
    }
}
