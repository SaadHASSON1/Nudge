package com.x13labs.remindercall.autoreply

import android.app.Notification
import android.app.Person
import android.os.Build
import android.os.Bundle
import android.os.Parcelable
import android.service.notification.StatusBarNotification

/** بيفهم إشعار واتساب أو تلغرام: آخر رسالة بس، ومين بعتها، وإذا فيه زر رد. */
object NotificationParser {
    val PACKAGES = mapOf(
        "com.whatsapp" to ChatApp.WHATSAPP,
        "com.whatsapp.w4b" to ChatApp.WHATSAPP_BUSINESS,
        "org.telegram.messenger" to ChatApp.TELEGRAM,
        "org.telegram.messenger.web" to ChatApp.TELEGRAM,
    )

    class Parsed(val incoming: Incoming, val replyAction: Notification.Action?)

    // "5 new messages" و "3 messages from 2 chats" و "رسائل جديدة" و "yeni mesaj"
    private val summaryText = Regex(
        """(\d+\s+(new\s+)?messages?)|(رسائل)|(رسالة جديدة)|(yeni mesaj)|(\d+\s+mesaj)""",
        RegexOption.IGNORE_CASE,
    )
    // واتساب أحياناً بيكتب "أحمد (3 messages)"
    private val countSuffix = Regex("""\s*\(\d+[^)]*\)\s*$""")

    fun parse(sbn: StatusBarNotification): Parsed? {
        val app = PACKAGES[sbn.packageName] ?: return null
        val n = sbn.notification
        val ex = n.extras ?: return null
        val isSummaryFlag = n.flags and Notification.FLAG_GROUP_SUMMARY != 0

        val selfName = selfName(ex)
        val messages = messages(ex)
        val last = messages.lastOrNull()

        val sender: String
        val text: String
        val time: Long
        val fromSelf: Boolean
        if (last != null) {
            val person = personOf(last)
            val name = person?.name ?: last.getCharSequence(KEY_SENDER)
            text = last.getCharSequence(KEY_TEXT)?.toString().orEmpty()
            time = last.getLong(KEY_TIME).takeIf { it > 0 } ?: n.`when`
            fromSelf = name == null || (selfName != null && name.toString() == selfName)
            sender = name?.toString() ?: selfName.orEmpty()
        } else {
            sender = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty().replace(countSuffix, "")
            text = ex.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
            time = n.`when`
            fromSelf = false
        }

        val convTitle = ex.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()
        val isGroup = ex.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION) ||
            (convTitle != null && !fromSelf && convTitle.replace(countSuffix, "") != sender)
        val isSummary = isSummaryFlag || (last == null && summaryText.containsMatchIn(text))

        val key = n.shortcutId ?: sbn.tag ?: sender
        val action = replyAction(n)
        return Parsed(
            Incoming(app, "${app.name}:$key", sender, text, time, isGroup, isSummary, action != null, fromSelf),
            action,
        )
    }

    /** زر الرد: الزر المعلَّم "رد"، وإلا أي زر بيقبل كتابة حرّة (وزرار الساعة كمان). */
    fun replyAction(n: Notification): Notification.Action? {
        val all = (n.actions ?: emptyArray()).toList() + Notification.WearableExtender(n).actions
        val writable = all.filter { a -> a.remoteInputs?.any { it.allowFreeFormInput } == true }
        if (Build.VERSION.SDK_INT >= 28) {
            writable.firstOrNull { it.semanticAction == Notification.Action.SEMANTIC_ACTION_REPLY }?.let { return it }
        }
        return writable.firstOrNull()
    }

    @Suppress("DEPRECATION")
    private fun messages(ex: Bundle): List<Bundle> {
        val arr: Array<out Parcelable>? = if (Build.VERSION.SDK_INT >= 33) {
            ex.getParcelableArray(Notification.EXTRA_MESSAGES, Parcelable::class.java)
        } else {
            ex.getParcelableArray(Notification.EXTRA_MESSAGES)
        }
        return arr?.filterIsInstance<Bundle>().orEmpty()
    }

    @Suppress("DEPRECATION")
    private fun personOf(b: Bundle): Person? =
        if (Build.VERSION.SDK_INT >= 33) b.getParcelable(KEY_PERSON, Person::class.java) else b.getParcelable(KEY_PERSON)

    @Suppress("DEPRECATION")
    private fun selfName(ex: Bundle): String? {
        val p: Person? = if (Build.VERSION.SDK_INT >= 33) {
            ex.getParcelable(Notification.EXTRA_MESSAGING_PERSON, Person::class.java)
        } else {
            ex.getParcelable(Notification.EXTRA_MESSAGING_PERSON)
        }
        return (p?.name ?: ex.getCharSequence(Notification.EXTRA_SELF_DISPLAY_NAME))?.toString()
    }

    // أسماء الحقول جوّا كل رسالة بـ MessagingStyle
    private const val KEY_TEXT = "text"
    private const val KEY_TIME = "time"
    private const val KEY_SENDER = "sender"
    private const val KEY_PERSON = "sender_person"
}
