package com.x13labs.remindercall.autoreply

/** رد واحد لكل شخص بكل فترة (افتراضياً 6 ساعات)، لحتى ما ندخل بحلقة مع رد آلي تاني. */
class RateLimiter(private val state: AutoReplyState, private val hours: Int) {
    private val windowMs get() = hours.coerceAtLeast(1) * 3_600_000L

    fun canReply(sender: String, now: Long): Boolean {
        val last = state.lastReply(sender)
        return last == 0L || now - last >= windowMs
    }

    fun record(sender: String, now: Long) = state.setLastReply(sender, now)
}
