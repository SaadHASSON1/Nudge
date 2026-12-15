package com.x13labs.remindercall

import org.junit.Assert.assertEquals
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/** بيتأكد إنو الأوامر بالصوت والتذكير بالصوت بينفهموا صح. */
class VoiceParseTest {
    // الإثنين 14 كانون الأول 2026، الساعة 10:00 الصبح
    private val now = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 14, 10, 0, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
    private val fmt = SimpleDateFormat("EEE dd HH:mm", Locale.US)
    private fun p(s: String) = VoiceAdd.parse(s, now).let { "${it.time?.let { t -> fmt.format(t) }} | ${it.text} | ${Repeat.label(it.repeatDays)}" }

    @Test fun voiceAdd() {
        assertEquals("Tue 15 18:00 | ادرس | مرة وحدة", p("ذكرني بكرا الساعة 6 المسا ادرس"))
        assertEquals("Tue 15 18:00 | ادرس | مرة وحدة", p("ذكّرني بكرا الساعة ستة ادرس"))
        assertEquals("Mon 14 11:00 | اتصل بأمي | مرة وحدة", p("بعد ساعة اتصل بأمي"))
        assertEquals("Mon 14 10:15 | طفي الفرن | مرة وحدة", p("ذكرني بعد ربع ساعة طفي الفرن"))
        assertEquals("Mon 14 10:20 | الغسالة | مرة وحدة", p("بعد 20 دقيقة الغسالة"))
        assertEquals("Tue 15 09:00 | خود الدوا | كل يوم", p("كل يوم الساعة 9 الصبح خود الدوا"))
        assertEquals("Thu 17 15:30 | عندي موعد | مرة وحدة", p("يوم الخميس عالساعة 3 ونص عندي موعد"))
        assertEquals("Mon 14 18:45 | روح عالجيم | مرة وحدة", p("الساعة سبعة الا ربع روح عالجيم"))
        assertEquals("Mon 14 13:00 | الغدا | مرة وحدة", p("الساعة 1 الغدا"))
        assertEquals("Mon 14 21:30 | نام | مرة وحدة", p("ذكرني انو الساعة 21:30 نام"))
        assertEquals("null | اشتري خبز | مرة وحدة", p("ذكرني اشتري خبز"))
    }

    @Test fun callCommands() {
        assertEquals(VoiceCommands.Command.Snooze(15), VoiceCommands.parse(listOf("ذكّرني بعد ربع ساعة")))
        assertEquals(VoiceCommands.Command.Snooze(60), VoiceCommands.parse(listOf("اتصل فيني بعد ساعة")))
        assertEquals(VoiceCommands.Command.Snooze(10), VoiceCommands.parse(listOf("بعد 10 دقايق")))
        assertEquals(VoiceCommands.Command.Repeat, VoiceCommands.parse(listOf("عيد")))
        assertEquals(VoiceCommands.Command.Done, VoiceCommands.parse(listOf("خلاص")))
        assertEquals(VoiceCommands.Command.Done, VoiceCommands.parse(listOf("تمام شكرا")))
    }

    @Test fun repeatNext() {
        // من الإثنين 10:00 (مرق)، أيام الدوام: الجاية الثلاثاء 10:00
        assertEquals("Tue 15 10:00", fmt.format(Repeat.next(now, Repeat.WORK_DAYS, now)))
        // الجمعة -> الإثنين
        val fri = Calendar.getInstance().apply { timeInMillis = now; set(Calendar.DAY_OF_MONTH, 18) }.timeInMillis
        assertEquals("Mon 21 10:00", fmt.format(Repeat.next(fri, Repeat.WORK_DAYS, fri)))
    }
}
