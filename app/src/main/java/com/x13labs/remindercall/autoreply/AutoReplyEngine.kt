package com.x13labs.remindercall.autoreply

/**
 * القرار لكل رسالة: نتجاهلها (ومع السبب)، أو نرد، أو نرن لأنو كتب Nudge.
 * الفلاتر بالترتيب، وأي وحدة بتفشل منتجاهل الرسالة بصمت. إذا مو متأكدين، ما منرد.
 */
class AutoReplyEngine(
    private val config: Config,
    private val state: AutoReplyState,
    private val isContact: (String) -> Boolean,
) {
    private val limiter = RateLimiter(state, config.rateLimitHours)

    /** detect: بيستدعيه بس إذا رح نرد فعلاً، لحتى ما نشغّل ML Kit عالفاضي. */
    fun decide(msg: Incoming, now: Long, minuteOfDay: Int, detect: (String) -> Detected?): Decision {
        // 1) وضع الدراسة
        if (!config.enabled) return skip(Reason.OFF)
        if (config.scheduleOn && !inSchedule(minuteOfDay)) return skip(Reason.OUTSIDE_SCHEDULE)
        if (msg.app == ChatApp.WHATSAPP_BUSINESS && !config.whatsappBusiness) return skip(Reason.APP_OFF)

        // 2) محادثة فردية، مو مجموعة ولا ملخّص
        if (msg.isSummary) return skip(Reason.SUMMARY)
        if (msg.isGroup) return skip(Reason.GROUP)

        // 3) لازم يكون في زر رد (القنوات وكتير بوتات ما فيها)
        if (!msg.hasReplyAction) return skip(Reason.NO_REPLY_ACTION)

        // 4) الشخص مسموح
        if (Names.looksLikeBot(msg.sender)) return skip(Reason.BOT)
        if (!allowed(msg)) return skip(Reason.NOT_ALLOWED)

        // 5) مو رسالتي، ومو ردّي راجع، ومو رسالة تعاملنا معها قبل
        if (msg.fromSelf) return skip(Reason.OWN_MESSAGE)
        if (msg.text.isBlank()) return skip(Reason.EMPTY)
        if (isEcho(msg.text)) return skip(Reason.ECHO)
        if (msg.time <= state.lastHandled(msg.conversation)) return skip(Reason.ALREADY_HANDLED)
        if (now - msg.time > MAX_AGE_MS) return skip(Reason.OLD_MESSAGE)

        val sender = Names.senderKey(msg.app, msg.sender)

        // كتب Nudge: بعد ردّنا بفترة قصيرة، أو كأول رسالة
        if (NudgeKeyword.contains(msg.text) && nudgeAllowed(sender, now)) {
            val lang = language(msg, sender, detect)
            return Decision.Nudge(lang, Templates.confirm(config, lang))
        }

        // 6) رد واحد كل كم ساعة للشخص
        if (!limiter.canReply(sender, now)) return skip(Reason.RATE_LIMITED)
        val lang = language(msg, sender, detect)
        return Decision.Reply(lang, Templates.reply(config, lang))
    }

    /** بعد ما ننفّذ القرار: منسجّل لحتى ما نكرّر. */
    fun record(msg: Incoming, decision: Decision, now: Long) {
        state.setLastHandled(msg.conversation, msg.time)
        val sender = Names.senderKey(msg.app, msg.sender)
        when (decision) {
            is Decision.Reply -> {
                limiter.record(sender, now)
                state.setLastLanguage(sender, decision.language)
            }
            is Decision.Nudge -> {
                state.setLastNudge(sender, now)
                state.setLastLanguage(sender, decision.language)
            }
            is Decision.Skip -> Unit
        }
    }

    private fun skip(r: Reason) = Decision.Skip(r)

    private fun inSchedule(minute: Int): Boolean {
        val s = config.startMinute
        val e = config.endMinute
        return if (s <= e) minute in s until e else minute >= s || minute < e
    }

    private fun allowed(msg: Incoming): Boolean {
        val name = Names.normalize(msg.sender)
        if (name.isNotEmpty() && config.manualNames.any { Names.normalize(it) == name }) return true
        if (Names.isPhoneNumber(msg.sender)) {
            return (msg.app == ChatApp.WHATSAPP || msg.app == ChatApp.WHATSAPP_BUSINESS) && config.replyUnsaved
        }
        return config.useContacts && name.isNotEmpty() && isContact(msg.sender)
    }

    private fun isEcho(text: String): Boolean {
        val t = Names.normalize(text)
        if (t.isEmpty()) return false
        return Templates.allRendered(config).any {
            val n = Names.normalize(it)
            n == t || (t.length >= 20 && (n.startsWith(t) || t.startsWith(n.take(40))))
        }
    }

    /** Nudge بينقبل كأول رسالة أو خلال المهلة بعد ردّنا، ومرة وحدة بكل مهلة. */
    private fun nudgeAllowed(sender: String, now: Long): Boolean {
        val lastNudge = state.lastNudge(sender)
        // مهلة 0 = بأي وقت، بس مرة كل 10 دقايق بالكتير لحتى ما يرن التلفون كل شوي
        if (config.nudgeWindowMinutes <= 0) return lastNudge == 0L || now - lastNudge >= ANY_TIME_GAP_MS
        val window = config.nudgeWindowMinutes * 60_000L
        if (lastNudge != 0L && now - lastNudge < window) return false
        val lastReply = state.lastReply(sender)
        if (lastReply == 0L) return true
        val since = now - lastReply
        return since <= window || since >= config.rateLimitHours.coerceAtLeast(1) * 3_600_000L
    }

    private fun language(msg: Incoming, sender: String, detect: (String) -> Detected?): Language =
        LanguagePicker.pick(msg.text, detect(msg.text), state.lastLanguage(sender), config.defaultLanguage)

    companion object {
        /** رسائل أقدم من ربع ساعة ما منرد عليها (متلاً لما تشغّل الميزة وعندك رسائل قديمة). */
        const val MAX_AGE_MS = 15 * 60_000L
        /** لما مهلة Nudge "بأي وقت": أقل وقت بين رنتين من نفس الشخص. */
        const val ANY_TIME_GAP_MS = 10 * 60_000L
    }
}
