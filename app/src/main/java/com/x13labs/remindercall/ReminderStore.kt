package com.x13labs.remindercall

import android.content.Context
import org.json.JSONArray

/**
 * المخزن: بيحفظ قائمة التذكيرات جوّا التلفون (SharedPreferences) كنص JSON.
 * هيك ما بتضيع التذكيرات إذا سكّرت التطبيق أو طفيت التلفون.
 */
object ReminderStore {
    private const val PREFS = "reminders"
    private const val KEY = "list"

    @Synchronized
    fun load(context: Context): List<Reminder> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "[]") ?: "[]"
        val arr = JSONArray(raw)
        return (0 until arr.length()).map { Reminder.fromJson(arr.getJSONObject(it)) }
    }

    @Synchronized
    fun save(context: Context, list: List<Reminder>) {
        val cutoff = System.currentTimeMillis() - 60_000 // اللي وقته مرق من أكتر من دقيقة منرميه
        val arr = JSONArray()
        list.filter { it.timeMillis > cutoff }
            .sortedBy { it.timeMillis }
            .forEach { arr.put(it.toJson()) }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, arr.toString()).commit()
        NudgeWidget.refresh(context) // الويدجيت بيبيّن المكالمة الجاية
    }

    @Synchronized
    fun add(context: Context, reminder: Reminder) = save(context, load(context) + reminder)

    @Synchronized
    fun remove(context: Context, id: String) = save(context, load(context).filter { it.id != id })
}
