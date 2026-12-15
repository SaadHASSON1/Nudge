package com.x13labs.remindercall.autoreply

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoReplyEngineTest {

    private class MemState : AutoReplyState {
        val handled = mutableMapOf<String, Long>()
        val replies = mutableMapOf<String, Long>()
        val nudges = mutableMapOf<String, Long>()
        val langs = mutableMapOf<String, String>()
        override fun lastHandled(conversation: String) = handled[conversation] ?: 0L
        override fun setLastHandled(conversation: String, time: Long) { handled[conversation] = time }
        override fun lastReply(sender: String) = replies[sender] ?: 0L
        override fun setLastReply(sender: String, time: Long) { replies[sender] = time }
        override fun lastNudge(sender: String) = nudges[sender] ?: 0L
        override fun setLastNudge(sender: String, time: Long) { nudges[sender] = time }
        override fun lastLanguage(sender: String) = langs[sender]
        override fun setLastLanguage(sender: String, language: String) { langs[sender] = language }
    }

    private val now = 1_800_000_000_000L
    private val contacts = setOf("ahmad", "mehmet yilmaz", "sara")
    private val noml: (String) -> Detected? = { null }

    private fun config(block: Config.() -> Config = { this }) =
        Config(enabled = true, dryRun = false, name = "Test").block()

    private fun msg(
        text: String = "hi",
        sender: String = "Ahmad",
        app: ChatApp = ChatApp.WHATSAPP,
        time: Long = now - 1000,
        group: Boolean = false,
        summary: Boolean = false,
        reply: Boolean = true,
        self: Boolean = false,
        conv: String = "wa:$sender",
    ) = Incoming(app, conv, sender, text, time, group, summary, reply, self)

    private fun engine(c: Config = config(), s: AutoReplyState = MemState()) =
        AutoReplyEngine(c, s) { Names.normalize(it) in contacts }

    private fun reasonOf(d: Decision) = (d as? Decision.Skip)?.reason

    @Test fun repliesToContact() {
        val d = engine().decide(msg("hello there"), now, 600, noml)
        assertTrue(d is Decision.Reply)
    }

    @Test fun studyModeOffAndSchedule() {
        assertEquals(Reason.OFF, reasonOf(engine(config { copy(enabled = false) }).decide(msg(), now, 600, noml)))
        val sched = config { copy(scheduleOn = true, startMinute = 8 * 60, endMinute = 23 * 60) }
        assertEquals(Reason.OUTSIDE_SCHEDULE, reasonOf(engine(sched).decide(msg(), now, 7 * 60, noml)))
        assertTrue(engine(sched).decide(msg(), now, 22 * 60, noml) is Decision.Reply)
        // جدول بيقطع نص الليل
        val night = config { copy(scheduleOn = true, startMinute = 22 * 60, endMinute = 2 * 60) }
        assertTrue(engine(night).decide(msg(), now, 60, noml) is Decision.Reply)
        assertEquals(Reason.OUTSIDE_SCHEDULE, reasonOf(engine(night).decide(msg(), now, 12 * 60, noml)))
    }

    @Test fun groupAndSummarySkipped() {
        assertEquals(Reason.GROUP, reasonOf(engine().decide(msg(group = true), now, 600, noml)))
        assertEquals(Reason.SUMMARY, reasonOf(engine().decide(msg(summary = true), now, 600, noml)))
    }

    @Test fun noReplyActionSkipped() {
        assertEquals(Reason.NO_REPLY_ACTION, reasonOf(engine().decide(msg(reply = false), now, 600, noml)))
    }

    @Test fun allowlist() {
        assertEquals(Reason.NOT_ALLOWED, reasonOf(engine().decide(msg(sender = "Stranger"), now, 600, noml)))
        // اسم مضاف يدوياً (تلغرام) بيمرق حتى لو مو بجهات الاتصال
        val manual = config { copy(manualNames = setOf("Ali 🎓")) }
        assertTrue(engine(manual).decide(msg(sender = "ali", app = ChatApp.TELEGRAM), now, 600, noml) is Decision.Reply)
        // جهات الاتصال مطفية
        assertEquals(Reason.NOT_ALLOWED, reasonOf(engine(config { copy(useContacts = false) }).decide(msg(), now, 600, noml)))
        // رقم مو محفوظ بواتساب: بس إذا الخيار مفعّل
        assertEquals(Reason.NOT_ALLOWED, reasonOf(engine().decide(msg(sender = "+90 555 123 45 67"), now, 600, noml)))
        val unsaved = config { copy(replyUnsaved = true) }
        assertTrue(engine(unsaved).decide(msg(sender = "+90 555 123 45 67"), now, 600, noml) is Decision.Reply)
        assertEquals(Reason.NOT_ALLOWED, reasonOf(engine(unsaved).decide(msg(sender = "+90 555 123 45 67", app = ChatApp.TELEGRAM), now, 600, noml)))
        // بوت
        val bots = config { copy(manualNames = setOf("Study Bot")) }
        assertEquals(Reason.BOT, reasonOf(engine(bots).decide(msg(sender = "Study Bot", app = ChatApp.TELEGRAM), now, 600, noml)))
    }

    @Test fun whatsappBusinessOffByDefault() {
        assertEquals(Reason.APP_OFF, reasonOf(engine().decide(msg(app = ChatApp.WHATSAPP_BUSINESS), now, 600, noml)))
        val on = config { copy(whatsappBusiness = true) }
        assertTrue(engine(on).decide(msg(app = ChatApp.WHATSAPP_BUSINESS), now, 600, noml) is Decision.Reply)
    }

    @Test fun ownMessageAndEchoSkipped() {
        val c = config()
        assertEquals(Reason.OWN_MESSAGE, reasonOf(engine(c).decide(msg(self = true), now, 600, noml)))
        assertEquals(Reason.ECHO, reasonOf(engine(c).decide(msg(Templates.reply(c)), now, 600, noml)))
        assertEquals(Reason.ECHO, reasonOf(engine(c).decide(msg(Templates.confirm(c)), now, 600, noml)))
        // ترجمة انبعتت قبل (بأي لغة) كمان منعرفها
        val translated = "Otomatik yanıt: Test şu an ders çalışıyor. Acil ise NUDGE yazın."
        val withKnown = config { copy(knownTexts = setOf(translated)) }
        assertEquals(Reason.ECHO, reasonOf(engine(withKnown).decide(msg(translated), now, 600, noml)))
    }

    @Test fun repeatedNotificationUpdatesDoNotRetrigger() {
        val s = MemState()
        val e = engine(s = s)
        val m = msg("hey")
        val d = e.decide(m, now, 600, noml)
        e.record(m, d, now)
        assertEquals(Reason.ALREADY_HANDLED, reasonOf(e.decide(m, now + 5000, 600, noml)))
    }

    @Test fun oldMessagesSkipped() {
        assertEquals(Reason.OLD_MESSAGE, reasonOf(engine().decide(msg(time = now - 20 * 60_000), now, 600, noml)))
    }

    @Test fun rateLimit() {
        val s = MemState()
        val e = engine(config { copy(rateLimitHours = 6) }, s)
        val first = msg("one", time = now - 1000)
        e.record(first, e.decide(first, now, 600, noml), now)
        val second = msg("two", time = now + 60_000)
        assertEquals(Reason.RATE_LIMITED, reasonOf(e.decide(second, now + 61_000, 600, noml)))
        val later = msg("three", time = now + 6 * 3_600_000L)
        assertTrue(e.decide(later, now + 6 * 3_600_000L + 1000, 600, noml) is Decision.Reply)
    }

    @Test fun nudgeAfterReplyAndAsFirstMessage() {
        val s = MemState()
        val e = engine(s = s)
        val first = msg("hi", time = now - 1000)
        e.record(first, e.decide(first, now, 600, noml), now)
        val n = msg("ok NUDGE please", time = now + 60_000)
        val d = e.decide(n, now + 61_000, 600, noml)
        assertTrue(d is Decision.Nudge)
        e.record(n, d, now + 61_000)
        // مرة وحدة بكل مهلة
        val again = msg("nudge", time = now + 120_000)
        assertEquals(Reason.RATE_LIMITED, reasonOf(e.decide(again, now + 121_000, 600, noml)))
        // كأول رسالة من شخص تاني
        assertTrue(engine().decide(msg("Nudge", sender = "Sara"), now, 600, noml) is Decision.Nudge)
        // بعد ما خلصت المهلة (وقبل ما يخلص حد الرد): مو Nudge
        val s2 = MemState(); val e2 = engine(s = s2)
        val f2 = msg("hi", time = now - 1000)
        e2.record(f2, e2.decide(f2, now, 600, noml), now)
        assertEquals(Reason.RATE_LIMITED, reasonOf(e2.decide(msg("nudge", time = now + 45 * 60_000), now + 45 * 60_000 + 1, 600, noml)))
    }

    @Test fun nudgeKeywordInsideArabicAndTurkish() {
        assertTrue(NudgeKeyword.contains("ضروري nudge الله يخليك"))
        assertTrue(NudgeKeyword.contains("كتبتلكNudge"))
        assertTrue(NudgeKeyword.contains("Acil! Nudge'a basıyorum"))
        assertTrue(NudgeKeyword.contains("NUDGE lütfen"))
        assertTrue(NudgeKeyword.contains("(nudge)"))
        assertFalse(NudgeKeyword.contains("he nudged me"))
        assertFalse(NudgeKeyword.contains("nudges"))
        assertFalse(NudgeKeyword.contains("مرحبا"))
    }

    @Test fun languageChoiceAndFallback() {
        // ML Kit متأكد: أي لغة، مو بس التلات
        assertEquals("tr", LanguagePicker.pick("merhaba", Detected("tr", 0.9f), null, "ar"))
        assertEquals("de", LanguagePicker.pick("wie geht es dir", Detected("de", 0.9f), null, "ar"))
        // ML Kit مو متأكد: شكل الأحرف
        assertEquals("ar", LanguagePicker.pick("هلا", Detected("und", 0f), null, "en"))
        assertEquals("tr", LanguagePicker.pick("naber, nasılsın", Detected("tr", 0.2f), null, "ar"))
        // لا هيك ولا هيك: آخر لغة مع هالشخص، وبعدين لغة رسالة المستخدم
        assertEquals("en", LanguagePicker.pick("ok", null, "en", "ar"))
        assertEquals("ar", LanguagePicker.pick("ok", null, null, "ar"))
        // داخل المحرك: القرار فيه لغة المرسل، والنص بلغة رسالة المستخدم (بيترجم بعدين)
        val c = config { copy(reply = "Busy now, {name} will reply. Send Nudge if urgent.", messageLanguage = "en") }
        val d = engine(c).decide(msg("hallo wie geht's"), now, 600) { Detected("de", 0.95f) }
        assertEquals("de", (d as Decision.Reply).language)
        assertEquals("Busy now, Test will reply. Send Nudge if urgent.", d.text)
        // ما عرفنا اللغة: منرد بلغة رسالة المستخدم
        val d2 = engine(c).decide(msg("ok", sender = "Sara"), now, 600, noml)
        assertEquals("en", (d2 as Decision.Reply).language)
    }

    @Test fun nameFallbackWhenEmpty() {
        assertTrue(Templates.reply(Config(name = "")).contains("صاحب الحساب"))
        val en = Config(name = "", reply = Templates.DEFAULT_REPLY_EN, messageLanguage = "en")
        assertTrue(Templates.reply(en).contains("the account owner"))
        assertEquals("Busy, Ali will reply later", Templates.reply(Config(name = "Ali", reply = "Busy, {name} will reply later")))
    }
}
