package com.x13labs.remindercall.autoreply

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract

/** أسماء جهات الاتصال (موحّدة)، محفوظة بالذاكرة نص ساعة لحتى ما نقرا الجهات مع كل رسالة. */
object ContactNames {
    @Volatile private var cache: Set<String> = emptySet()
    @Volatile private var loadedAt = 0L
    private const val REFRESH_MS = 30 * 60_000L

    fun granted(context: Context) =
        context.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    fun has(context: Context, name: String): Boolean {
        if (!granted(context)) return false
        val now = System.currentTimeMillis()
        if (now - loadedAt > REFRESH_MS) {
            cache = load(context)
            loadedAt = now
        }
        return Names.normalize(name) in cache
    }

    private fun load(context: Context): Set<String> = runCatching {
        val out = HashSet<String>()
        context.contentResolver.query(
            ContactsContract.Contacts.CONTENT_URI,
            arrayOf(ContactsContract.Contacts.DISPLAY_NAME_PRIMARY), null, null, null,
        )?.use { c ->
            while (c.moveToNext()) c.getString(0)?.let { out += Names.normalize(it) }
        }
        out
    }.getOrDefault(emptySet())
}
