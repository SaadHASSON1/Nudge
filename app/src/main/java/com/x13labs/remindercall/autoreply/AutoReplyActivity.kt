package com.x13labs.remindercall.autoreply

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.text.InputType
import android.text.format.DateFormat
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import com.x13labs.remindercall.Lang
import com.x13labs.remindercall.Prefs
import com.x13labs.remindercall.QuietHours
import com.x13labs.remindercall.R
import com.x13labs.remindercall.useMaxRefreshRate
import java.util.Date
import com.x13labs.remindercall.autoreply.AutoReplyStore.Companion as K

/** شاشة الرد التلقائي: كل شي قابل للتعديل، والسجل تحت. */
class AutoReplyActivity : Activity() {

    private val store by lazy { AutoReplyStore(this) }
    private lateinit var sections: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        useMaxRefreshRate()
        setContentView(R.layout.activity_autoreply)
        findViewById<View>(R.id.btnBack).setOnClickListener { finish() }
        sections = findViewById(R.id.sections)
    }

    override fun onResume() {
        super.onResume()
        store.purge()
        build()
    }

    private fun build() {
        sections.removeAllViews()
        buildSetup()
        buildMain()
        buildPeople()
        buildMessages()
        buildLimits()
        buildLog()
        sections.addView(note(getString(R.string.auto_footer)))
    }

    // ───────── الإعداد: الأذونات ─────────

    private fun buildSetup() {
        val g = section(R.string.sec_setup)
        val access = AutoReplyService.hasAccess(this)
        val contacts = ContactNames.granted(this)
        val battery = getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)
        g.addRow(checkRow(R.string.setup_access, R.string.setup_access_sub, access) {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        })
        g.addRow(checkRow(R.string.setup_contacts, R.string.setup_contacts_sub, contacts) {
            requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), REQ_CONTACTS)
        })
        g.addRow(checkRow(R.string.setup_battery, R.string.setup_battery_sub, battery) {
            @Suppress("BatteryLife")
            startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
        })
    }

    // ───────── التشغيل ─────────

    private fun buildMain() {
        val g = section(R.string.sec_main)
        g.addRow(switchRow(getString(R.string.opt_study), getString(R.string.opt_study_sub), store.bool(K.K_ENABLED, false)) {
            store.setBool(K.K_ENABLED, it)
            if (it && !AutoReplyService.hasAccess(this)) startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        })
        g.addRow(switchRow(getString(R.string.opt_dry), getString(R.string.opt_dry_sub), store.bool(K.K_DRY, true)) {
            store.setBool(K.K_DRY, it)
            if (!it) store.clearLimits() // التجربة ما بتمنع الردود الحقيقية
        })
        val s = store.int(K.K_START, 8 * 60)
        val e = store.int(K.K_END, 23 * 60)
        g.addRow(switchRow(getString(R.string.opt_schedule), getString(R.string.schedule_sub, clock(s), clock(e)),
            store.bool(K.K_SCHEDULE, false), onRowClick = { pickSchedule() }) { store.setBool(K.K_SCHEDULE, it) })
    }

    private fun clock(minute: Int) = QuietHours.format(minute, Lang.isArabic(this))

    private fun pickSchedule() {
        val s = store.int(K.K_START, 8 * 60)
        TimePickerDialog(this, { _, h1, m1 ->
            val e = store.int(K.K_END, 23 * 60)
            TimePickerDialog(this, { _, h2, m2 ->
                store.setInt(K.K_START, h1 * 60 + m1)
                store.setInt(K.K_END, h2 * 60 + m2)
                store.setBool(K.K_SCHEDULE, true)
                build()
            }, e / 60, e % 60, true).apply { setTitle(R.string.schedule_to) }.show()
        }, s / 60, s % 60, true).apply { setTitle(R.string.schedule_from) }.show()
    }

    // ───────── مين بيوصله رد ─────────

    private fun buildPeople() {
        val g = section(R.string.sec_people)
        g.addRow(switchRow(getString(R.string.opt_use_contacts), getString(R.string.opt_use_contacts_sub), store.bool(K.K_CONTACTS, true)) {
            store.setBool(K.K_CONTACTS, it)
            if (it && !ContactNames.granted(this)) requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), REQ_CONTACTS)
        })
        g.addRow(switchRow(getString(R.string.opt_unsaved), getString(R.string.opt_unsaved_sub), store.bool(K.K_UNSAVED, false)) {
            store.setBool(K.K_UNSAVED, it)
        })
        g.addRow(switchRow(getString(R.string.opt_w4b), getString(R.string.opt_w4b_sub), store.bool(K.K_W4B, false)) {
            store.setBool(K.K_W4B, it)
        })

        val n = section(R.string.extra_names)
        store.names().forEach { name ->
            n.addRow(textRow(name, null) {
                AlertDialog.Builder(this)
                    .setTitle(getString(R.string.remove_name, name))
                    .setPositiveButton(R.string.remove) { _, _ -> store.setNames(store.names() - name); build() }
                    .setNegativeButton(R.string.cancel, null)
                    .show()
            })
        }
        n.addRow(actionRow(getString(R.string.add_name)) { addName() })
        sections.addView(note(getString(R.string.extra_names_sub)))
    }

    private fun addName() {
        val input = EditText(this).apply {
            hint = getString(R.string.add_name_hint)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
            isSingleLine = true
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.add_name)
            .setView(padded(input))
            .setPositiveButton(R.string.save) { _, _ ->
                val v = input.text.toString().trim()
                if (v.isNotEmpty()) { store.setNames(store.names() + v); build() }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    // ───────── الرسائل ─────────

    private fun buildMessages() {
        val g = section(R.string.sec_messages)
        val cfg = store.config().copy(name = Prefs.string(this, Prefs.USER_NAME))
        listOf(
            Triple(K.K_REPLY, Language.AR, R.string.tpl_reply_ar),
            Triple(K.K_REPLY, Language.EN, R.string.tpl_reply_en),
            Triple(K.K_REPLY, Language.TR, R.string.tpl_reply_tr),
            Triple(K.K_CONFIRM, Language.AR, R.string.tpl_confirm_ar),
            Triple(K.K_CONFIRM, Language.EN, R.string.tpl_confirm_en),
            Triple(K.K_CONFIRM, Language.TR, R.string.tpl_confirm_tr),
        ).forEach { (kind, lang, title) ->
            val preview = if (kind == K.K_REPLY) Templates.reply(cfg, lang) else Templates.confirm(cfg, lang)
            g.addRow(textRow(getString(title), preview, maxLines = 3) { editTemplate(kind, lang, title) })
        }
        val def = Language.of(store.string(K.K_LANG)) ?: Language.AR
        g.addRow(textRow(getString(R.string.default_lang), getString(R.string.default_lang_sub, langName(def))) { pickLanguage() })
        sections.addView(note(getString(R.string.messages_help)))
    }

    private fun editTemplate(kind: String, lang: Language, title: Int) {
        val input = EditText(this).apply {
            setText(store.template(kind, lang))
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            minLines = 3
            gravity = Gravity.TOP or Gravity.START
            textDirection = if (lang == Language.AR) View.TEXT_DIRECTION_RTL else View.TEXT_DIRECTION_LTR
        }
        AlertDialog.Builder(this)
            .setTitle(title)
            .setView(padded(input))
            .setPositiveButton(R.string.save) { _, _ ->
                val v = input.text.toString().trim()
                store.setTemplate(kind, lang, v.ifEmpty { null })
                if (kind == K.K_REPLY && v.isNotEmpty() && !NudgeKeyword.contains(v)) {
                    Toast.makeText(this, R.string.tpl_no_nudge, Toast.LENGTH_LONG).show()
                }
                build()
            }
            .setNeutralButton(R.string.tpl_default) { _, _ -> store.setTemplate(kind, lang, null); build() }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun langName(l: Language) = getString(
        when (l) { Language.AR -> R.string.lang_ar; Language.EN -> R.string.lang_en; Language.TR -> R.string.lang_tr }
    )

    private fun pickLanguage() {
        val langs = Language.entries
        AlertDialog.Builder(this)
            .setTitle(R.string.default_lang)
            .setItems(langs.map { langName(it) }.toTypedArray()) { _, i -> store.setString(K.K_LANG, langs[i].code); build() }
            .show()
    }

    // ───────── الحدود ─────────

    private fun buildLimits() {
        val g = section(R.string.sec_limits)
        val rate = store.rateMinutes()
        g.addRow(textRow(getString(R.string.rate_limit), getString(R.string.rate_limit_sub, duration(rate))) {
            chooseDuration(R.string.rate_limit, K.K_RATE_MIN, rate, listOf(30, 60, 180, 360, 720, 1440), null)
        })
        val win = store.int(K.K_WINDOW, 30)
        val winSub = if (win <= 0) getString(R.string.nudge_window_sub_any) else getString(R.string.nudge_window_sub, duration(win))
        g.addRow(textRow(getString(R.string.nudge_window), winSub) {
            chooseDuration(R.string.nudge_window, K.K_WINDOW, win, listOf(5, 10, 30, 60, 120), R.string.nudge_any)
        })
        val gap = store.int(K.K_GAP, 10)
        val gapSub = if (gap <= 0) getString(R.string.nudge_gap_sub_every) else getString(R.string.nudge_gap_sub, duration(gap))
        g.addRow(textRow(getString(R.string.nudge_gap), gapSub) {
            chooseDuration(R.string.nudge_gap, K.K_GAP, gap, listOf(1, 5, 10, 30, 60), R.string.nudge_gap_every)
        })
    }

    /** "10 دقائق" أو "ساعتان" حسب المدة، بصيغة الجمع الصحيحة لكل لغة. */
    private fun duration(m: Int): String =
        if (m >= 60 && m % 60 == 0) resources.getQuantityString(R.plurals.dur_hours, m / 60, m / 60)
        else resources.getQuantityString(R.plurals.dur_minutes, m, m)

    /** مدد جاهزة + "مدة أخرى…" بيكتبها المستخدم بالدقايق. zeroLabel: خيار أول قيمته 0. */
    private fun chooseDuration(title: Int, key: String, current: Int, presets: List<Int>, zeroLabel: Int?) {
        val values = (if (zeroLabel != null) listOf(0) else emptyList()) + presets
        val labels = values.map { if (it == 0) getString(zeroLabel!!) else duration(it) } + getString(R.string.custom_duration)
        AlertDialog.Builder(this)
            .setTitle(title)
            .setItems(labels.toTypedArray()) { _, i ->
                if (i < values.size) { store.setInt(key, values[i]); build() } else customDuration(key, current)
            }
            .show()
    }

    private fun customDuration(key: String, current: Int) {
        val input = EditText(this).apply {
            hint = getString(R.string.custom_minutes_hint)
            inputType = InputType.TYPE_CLASS_NUMBER
            isSingleLine = true
            if (current > 0) setText(current.toString())
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.custom_duration)
            .setView(padded(input))
            .setPositiveButton(R.string.save) { _, _ ->
                val v = input.text.toString().trim().toIntOrNull()
                if (v != null && v > 0) { store.setInt(key, v.coerceAtMost(7 * 24 * 60)); build() }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun choose(title: Int, values: List<Int>, label: Int, onPick: (Int) -> Unit) {
        AlertDialog.Builder(this)
            .setTitle(title)
            .setItems(values.map { getString(label, it) }.toTypedArray()) { _, i -> onPick(values[i]); build() }
            .show()
    }

    // ───────── السجل ─────────

    private fun buildLog() {
        val g = section(R.string.sec_log)
        val list = store.entries().asReversed().take(60)
        if (list.isEmpty()) g.addRow(textRow(getString(R.string.log_empty), null))
        val fmt = DateFormat.getTimeFormat(this)
        val day = java.text.SimpleDateFormat("EEE", Lang.dateLocale(this))
        list.forEach { e ->
            val app = getString(
                when (e.app) {
                    ChatApp.WHATSAPP_BUSINESS.name -> R.string.auto_app_w4b
                    ChatApp.TELEGRAM.name -> R.string.auto_app_telegram
                    else -> R.string.auto_app_whatsapp
                }
            )
            val lang = Language.of(e.language)?.let { langName(it) }.orEmpty()
            val what = when (e.kind) {
                "reply" -> getString(if (e.dryRun) R.string.log_would_reply else R.string.log_reply, lang)
                "nudge" -> getString(if (e.dryRun) R.string.log_would_nudge else R.string.log_nudge, lang)
                "failed" -> getString(R.string.log_failed)
                else -> getString(R.string.log_skip, reasonText(e.reason))
            }
            val title = "${e.sender} · $app"
            val sub = "${day.format(Date(e.time))} ${fmt.format(Date(e.time))} · $what"
            g.addRow(textRow(title, sub))
        }
        if (list.isNotEmpty()) g.addRow(actionRow(getString(R.string.clear_log), destructive = true) { store.clearLog(); build() })
    }

    private fun reasonText(r: String?): String {
        val id = resources.getIdentifier("reason_$r", "string", packageName)
        return if (id != 0) getString(id) else r.orEmpty()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_CONTACTS && grantResults.firstOrNull() != PackageManager.PERMISSION_GRANTED &&
            !shouldShowRequestPermissionRationale(Manifest.permission.READ_CONTACTS)
        ) {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        }
        build()
    }

    // ───────── أدوات الشكل (نفس شكل شاشة الإعدادات) ─────────

    private fun section(title: Int): LinearLayout {
        sections.addView(TextView(this).apply {
            text = getString(title)
            textSize = 13f
            setTextColor(getColor(R.color.label2))
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            setPadding(dp(16), dp(24), dp(16), dp(6))
            isAllCaps = false
        })
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_card)
            setPadding(dp(16), 0, dp(16), 0)
        }
        sections.addView(card)
        return card
    }

    private fun LinearLayout.addRow(v: View) {
        if (childCount > 0) addView(View(context).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1)
            setBackgroundColor(getColor(R.color.separator))
        })
        addView(v)
    }

    private fun texts(title: String, sub: String?, maxLines: Int = 0) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        addView(TextView(context).apply {
            text = title
            textSize = 17f
            setTextColor(getColor(R.color.label))
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        })
        if (!sub.isNullOrEmpty()) addView(TextView(context).apply {
            text = sub
            textSize = 13f
            setTextColor(getColor(R.color.label2))
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            setPadding(0, dp(2), 0, 0)
            if (maxLines > 0) { this.maxLines = maxLines; ellipsize = android.text.TextUtils.TruncateAt.END }
        })
    }

    private fun row(content: View, end: View?, onClick: (() -> Unit)?) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, dp(12), 0, dp(12))
        addView(content)
        end?.let { addView(it) }
        onClick?.let { c -> setOnClickListener { c() } }
    }

    private fun textRow(title: String, sub: String?, maxLines: Int = 0, onClick: (() -> Unit)? = null) =
        row(texts(title, sub, maxLines), null, onClick)

    private fun switchRow(
        title: String, sub: String, checked: Boolean,
        onRowClick: (() -> Unit)? = null, onChange: (Boolean) -> Unit,
    ): View {
        val sw = Switch(this).apply {
            isChecked = checked
            setThumbResource(R.drawable.switch_thumb)
            setTrackResource(R.drawable.switch_track)
            thumbTintList = null
            trackTintList = null
            showText = false
            setPadding(dp(12), 0, 0, 0)
            setOnCheckedChangeListener { _, on -> onChange(on) }
        }
        return row(texts(title, sub), sw, onRowClick ?: { sw.toggle() })
    }

    private fun checkRow(title: Int, sub: Int, ok: Boolean, fix: () -> Unit): View {
        val status = TextView(this).apply {
            text = getString(if (ok) R.string.setup_ok else R.string.setup_fix)
            textSize = 15f
            setTextColor(getColor(if (ok) R.color.green else R.color.blue))
            setPadding(dp(12), 0, 0, 0)
        }
        return row(texts(getString(title), getString(sub)), status, if (ok) null else fix)
    }

    private fun actionRow(label: String, destructive: Boolean = false, onClick: () -> Unit) = TextView(this).apply {
        text = label
        textSize = 17f
        setTextColor(getColor(if (destructive) R.color.red else R.color.blue))
        textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        setPadding(0, dp(12), 0, dp(12))
        setOnClickListener { onClick() }
    }

    private fun note(text: String) = TextView(this).apply {
        this.text = text
        textSize = 13f
        setTextColor(getColor(R.color.label2))
        textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        setPadding(dp(16), dp(8), dp(16), 0)
    }

    private fun padded(v: View) = LinearLayout(this).apply {
        setPadding(dp(20), dp(8), dp(20), 0)
        addView(v, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    companion object {
        private const val REQ_CONTACTS = 11
    }
}
