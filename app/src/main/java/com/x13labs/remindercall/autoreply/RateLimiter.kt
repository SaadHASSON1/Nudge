package com.x13labs.remindercall.autoreply

/** رد واحد لكل شخص بكل فترة بيختارها المستخدم (افتراضياً 6 ساعات)، لحتى ما ندخل بحلقة مع رد آلي تاني. */
class RateLimiter(private val state: AutoReplyState, private val minutes: Int) {
    private val windowMs get() = minutes.coerceAtLeast(1) * 60_000L

    fun canReply(sender: String, now: Long): Boolean {
        val last = state.lastReply(sender)
        return last == 0L || now - last >= windowMs
    }

    fun record(sender: String, now: Long) = state.setLastReply(sender, now)
}
