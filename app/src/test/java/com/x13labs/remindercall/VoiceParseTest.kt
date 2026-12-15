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
    private fun p(s: String) = VoiceAdd.parse(s, now).let { "${it.time?.let { t -> fmt.format(t) }} | ${it.text} | ${Repeat.label(it.repeatDays, true)}" }

    @Test fun voiceAdd() {
        assertEquals("Tue 15 18:00 | ادرس | مرة واحدة", p("ذكرني بكرا الساعة 6 المسا ادرس"))
        assertEquals("Tue 15 18:00 | ادرس | مرة واحدة", p("ذكّرني بكرا الساعة ستة ادرس"))
        assertEquals("Mon 14 11:00 | اتصل بأمي | مرة واحدة", p("بعد ساعة اتصل بأمي"))
        assertEquals("Mon 14 10:15 | طفي الفرن | مرة واحدة", p("ذكرني بعد ربع ساعة طفي الفرن"))
        assertEquals("Mon 14 10:20 | الغسالة | مرة واحدة", p("بعد 20 دقيقة الغسالة"))
        assertEquals("Tue 15 09:00 | خود الدوا | كل يوم", p("كل يوم الساعة 9 الصبح خود الدوا"))
        assertEquals("Thu 17 15:30 | عندي موعد | مرة واحدة", p("يوم الخميس عالساعة 3 ونص عندي موعد"))
        assertEquals("Mon 14 18:45 | روح عالجيم | مرة واحدة", p("الساعة سبعة الا ربع روح عالجيم"))
        assertEquals("Mon 14 13:00 | الغدا | مرة واحدة", p("الساعة 1 الغدا"))
        assertEquals("Mon 14 21:30 | نام | مرة واحدة", p("ذكرني انو الساعة 21:30 نام"))
        assertEquals("null | اشتري خبز | مرة واحدة", p("ذكرني اشتري خبز"))
    }

    private fun e(s: String) = VoiceAdd.parse(s, now).let { "${it.time?.let { t -> fmt.format(t) }} | ${it.text} | ${Repeat.label(it.repeatDays, false)}" }

    @Test fun voiceAddFusha() {
        assertEquals("Tue 15 18:00 | أدرس | مرة واحدة", p("ذكّرني غداً الساعة 6 مساءً أن أدرس"))
        assertEquals("Mon 14 10:30 | أطفئ الفرن | مرة واحدة", p("ذكّرني بعد نصف ساعة أن أطفئ الفرن"))
    }

    @Test fun voiceAddEnglish() {
        assertEquals("Tue 15 18:00 | study | Once", e("remind me tomorrow at 6 pm to study"))
        assertEquals("Mon 14 10:20 | call mom | Once", e("in 20 minutes call mom"))
        assertEquals("Mon 14 11:00 | check the oven | Once", e("remind me in an hour to check the oven"))
        assertEquals("Tue 15 09:00 | take medicine | Every day", e("every day at 9 am take medicine"))
        assertEquals("Thu 17 15:30 | dentist | Once", e("on Thursday at 3:30pm dentist"))
        assertEquals("Mon 14 18:30 | gym | Once", e("at half past 6 gym"))
        assertEquals("Mon 14 21:00 | sleep | Once", e("remind me at 9 at night to sleep"))
        assertEquals("Wed 16 08:00 | exam | Once", e("the day after tomorrow at 8 in the morning exam"))
        assertEquals("Tue 15 10:00 | standup | Weekdays", e("every weekday at 10 am standup"))
        assertEquals("null | buy bread | Once", e("remind me to buy bread"))
    }

    @Test fun labels() {
        assertEquals("كل الإثنين والخميس", Repeat.label(Repeat.bit(java.util.Calendar.MONDAY) or Repeat.bit(java.util.Calendar.THURSDAY), true))
        assertEquals("Every Mon, Thu", Repeat.label(Repeat.bit(java.util.Calendar.MONDAY) or Repeat.bit(java.util.Calendar.THURSDAY), false))
        assertEquals("نصف ساعة", VoiceCommands.minutesLabel(30, true))
        assertEquals("20 minutes", VoiceCommands.minutesLabel(20, false))
        assertEquals("8 صباحاً", QuietHours.format(8 * 60, true))
        assertEquals("11:30 PM", QuietHours.format(23 * 60 + 30, false))
    }

    @Test fun callCommands() {
        assertEquals(VoiceCommands.Command.Snooze(10), VoiceCommands.parse(listOf("remind me in 10 minutes")))
        assertEquals(VoiceCommands.Command.Snooze(60), VoiceCommands.parse(listOf("call me back in an hour")))
        assertEquals(VoiceCommands.Command.Repeat, VoiceCommands.parse(listOf("repeat please")))
        assertEquals(VoiceCommands.Command.Repeat, VoiceCommands.parse(listOf("أعد")))
        assertEquals(VoiceCommands.Command.Done, VoiceCommands.parse(listOf("انتهيت")))
        assertEquals(VoiceCommands.Command.Done, VoiceCommands.parse(listOf("okay thanks")))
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
