package com.x13labs.remindercall

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.TimePickerDialog
import android.text.InputType
import android.widget.EditText
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

/** شاشة الإعدادات: كل خيار سطر فيه عنوان وشرح صغير ومفتاح. */
class SettingsActivity : Activity() {

    private class Option(val key: String, val title: String, val subtitle: String)

    private val callOptions by lazy {
        listOf(
            Option(Prefs.VOICE, getString(R.string.opt_voice), getString(R.string.opt_voice_sub)),
            Option(Prefs.CALL_BACK, getString(R.string.opt_callback), getString(R.string.opt_callback_sub)),
            Option(Prefs.BYPASS_DND, getString(R.string.opt_bypass_dnd), getString(R.string.opt_bypass_dnd_sub)),
            Option(Prefs.SPEAKER, getString(R.string.opt_speaker), getString(R.string.opt_speaker_sub)),
            Option(Prefs.TWICE, getString(R.string.opt_twice), getString(R.string.opt_twice_sub)),
            Option(Prefs.SLOW, getString(R.string.opt_slow), getString(R.string.opt_slow_sub)),
        )
    }

    private val featureOptions by lazy {
        listOf(
            Option(Prefs.REPEAT, getString(R.string.opt_repeat), getString(R.string.opt_repeat_sub)),
            Option(Prefs.MISSED, getString(R.string.opt_missed), getString(R.string.opt_missed_sub)),
            Option(Prefs.EDIT, getString(R.string.opt_edit), getString(R.string.opt_edit_sub)),
            Option(Prefs.VOICE_ADD, getString(R.string.opt_voice_add), getString(R.string.opt_voice_add_sub)),
            Option(Prefs.QUIET, getString(R.string.opt_quiet), ""),
        )
    }
    private var quietSubtitle: TextView? = null

    private val switches = mutableMapOf<String, Switch>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        useMaxRefreshRate()
        setContentView(R.layout.activity_settings)
        findViewById<View>(R.id.btnBack).setOnClickListener { finish() }
        findViewById<TextView>(R.id.txtVersion).text = getString(R.string.version_label, BuildConfig.VERSION_NAME)

        findViewById<View>(R.id.btnPrivacy).setOnClickListener {
            runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(BuildConfig.NUDGE_SERVER + "/privacy"))) }
        }

        buildClaude()
        // الأصوات: بدها محرك النطق يجهز أول، وبعدها منعبّي القسم
        voiceTts = android.speech.tts.TextToSpeech(this) { status ->
            voiceReady = status == android.speech.tts.TextToSpeech.SUCCESS
            runOnUiThread { buildVoice() }
        }
        fill(findViewById(R.id.groupCall), callOptions)
        fill(findViewById(R.id.groupFeatures), featureOptions)
        updateQuietSubtitle()
    }

    private fun fill(group: LinearLayout, list: List<Option>) {
        list.forEachIndexed { i, opt ->
            if (i > 0) group.addView(View(this).apply {
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1)
                setBackgroundColor(getColor(R.color.separator))
            })
            group.addView(row(opt))
        }
    }

    // ───────── قسم Claude: الرابط الشخصي واسمك ─────────

    private var claudeStatus: TextView? = null

    private fun buildClaude() {
        val group = findViewById<LinearLayout>(R.id.groupClaude)
        group.removeAllViews()
        val connected = Push.isConnected(this)

        claudeStatus = TextView(this).apply {
            text = if (connected) getString(R.string.claude_connected)
                else (getString(R.string.claude_not_connected) + " " + Push.problem).trim()
            textSize = 15f
            setTextColor(getColor(if (connected) R.color.green else R.color.label2))
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            setPadding(0, dp(12), 0, dp(4))
        }
        group.addView(claudeStatus)
        group.addView(actionRow(getString(if (connected) R.string.copy_link else R.string.connect_now)) {
            if (Push.isConnected(this)) copyLink() else reconnect()
        })
        group.addView(separator())
        group.addView(actionRow(getString(R.string.guide_title)) { GuideActivity.open(this) })
        if (connected) {
            group.addView(separator())
            group.addView(actionRow(getString(R.string.new_link), destructive = true) { confirmNewLink() })
        }
        group.addView(separator())
        group.addView(nameRow())
    }

    private fun copyLink() {
        if (!Push.copyLink(this)) return
        Toast.makeText(this, R.string.link_copied, Toast.LENGTH_SHORT).show()
    }

    private fun reconnect() {
        claudeStatus?.text = getString(R.string.connecting)
        Push.resetLink(this) { ok -> runOnUiThread { buildClaude(); if (ok) copyLink() } }
    }

    private fun confirmNewLink() {
        AlertDialog.Builder(this)
            .setTitle(R.string.new_link_title)
            .setMessage(R.string.new_link_msg)
            .setPositiveButton(R.string.new_link) { _, _ -> reconnect() }
            .setNegativeButton(R.string.no, null)
            .show()
    }

    private fun nameRow(): View {
        val input = EditText(this).apply {
            setText(Prefs.string(context, Prefs.USER_NAME))
            hint = getString(R.string.optional)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
            isSingleLine = true
            background = null
            textSize = 17f
            setTextColor(getColor(R.color.label))
            setHintTextColor(getColor(R.color.label2))
            textAlignment = View.TEXT_ALIGNMENT_VIEW_END
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnFocusChangeListener { _, has -> if (!has) Prefs.setString(context, Prefs.USER_NAME, text.toString().trim()) }
        }
        nameInput = input
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(4), 0, dp(4))
            addView(TextView(context).apply {
                text = getString(R.string.your_name)
                textSize = 17f
                setTextColor(getColor(R.color.label))
                setPadding(0, 0, dp(12), 0)
            })
            addView(input)
        }
    }

    private var nameInput: EditText? = null

    override fun onPause() {
        super.onPause()
        nameInput?.let { Prefs.setString(this, Prefs.USER_NAME, it.text.toString().trim()) }
    }

    private fun actionRow(label: String, destructive: Boolean = false, onClick: () -> Unit): View =
        TextView(this).apply {
            text = label
            textSize = 17f
            setTextColor(getColor(if (destructive) R.color.red else R.color.blue))
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            setPadding(0, dp(12), 0, dp(12))
            setOnClickListener { onClick() }
        }

    private fun separator() = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1)
        setBackgroundColor(getColor(R.color.separator))
    }

    private fun updateQuietSubtitle() {
        val ar = Lang.isArabic(this)
        val s = QuietHours.format(Prefs.int(this, Prefs.QUIET_START), ar)
        val e = QuietHours.format(Prefs.int(this, Prefs.QUIET_END), ar)
        quietSubtitle?.text = getString(R.string.quiet_sub, s, e)
    }

    /** ساعات الهدوء: من وإيمتى. */
    private fun pickQuietHours() {
        val s = Prefs.int(this, Prefs.QUIET_START)
        TimePickerDialog(this, { _, h1, m1 ->
            val e = Prefs.int(this, Prefs.QUIET_END)
            TimePickerDialog(this, { _, h2, m2 ->
                Prefs.setInt(this, Prefs.QUIET_START, h1 * 60 + m1)
                Prefs.setInt(this, Prefs.QUIET_END, h2 * 60 + m2)
                updateQuietSubtitle()
            }, e / 60, e % 60, true).apply { setTitle(R.string.quiet_to) }.show()
        }, s / 60, s % 60, true).apply { setTitle(R.string.quiet_from) }.show()
    }

    /** سطر "الرد التلقائي" بيفتح شاشته، وبيبيّن إذا شغّال. */
    private fun buildAuto() {
        val group = findViewById<LinearLayout>(R.id.groupAuto)
        group.removeAllViews()
        val store = com.x13labs.remindercall.autoreply.AutoReplyStore(this)
        val status = getString(
            when {
                !store.enabled() -> R.string.auto_off
                store.config().dryRun -> R.string.auto_test
                else -> R.string.auto_on
            }
        )
        group.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(12), 0, dp(12))
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                addView(TextView(context).apply {
                    text = getString(R.string.auto_title)
                    textSize = 17f
                    setTextColor(getColor(R.color.label))
                    textAlignment = View.TEXT_ALIGNMENT_VIEW_START
                })
                addView(TextView(context).apply {
                    text = getString(R.string.auto_entry_sub)
                    textSize = 13f
                    setTextColor(getColor(R.color.label2))
                    textAlignment = View.TEXT_ALIGNMENT_VIEW_START
                })
            })
            addView(TextView(context).apply {
                text = "$status  ›"
                textSize = 15f
                setTextColor(getColor(R.color.label2))
                setPadding(dp(12), 0, 0, 0)
            })
            setOnClickListener {
                startActivity(Intent(this@SettingsActivity, com.x13labs.remindercall.autoreply.AutoReplyActivity::class.java))
            }
        })
    }

    // ───────── الصوت ─────────

    private var voiceTts: android.speech.tts.TextToSpeech? = null
    private var voiceReady = false

    override fun onDestroy() {
        voiceTts?.shutdown()
        super.onDestroy()
    }

    /** العربي + لغة التلفون (أو الإنجليزي إذا التلفون عربي). */
    private fun voiceLangs(): List<String> {
        val device = java.util.Locale.getDefault().language
        return listOf("ar", if (device == "ar") "en" else device).distinct()
    }

    private fun langTitle(lang: String) = when (lang) {
        "ar" -> getString(R.string.voice_ar)
        "en" -> getString(R.string.voice_en)
        else -> getString(R.string.voice_other, java.util.Locale(lang).getDisplayLanguage(Lang.dateLocale(this)))
    }

    private fun voiceLabel(v: android.speech.tts.Voice, index: Int): String {
        val q = getString(
            when {
                v.quality >= android.speech.tts.Voice.QUALITY_VERY_HIGH -> R.string.voice_q_very_high
                v.quality >= android.speech.tts.Voice.QUALITY_HIGH -> R.string.voice_q_high
                else -> R.string.voice_q_normal
            }
        )
        val net = if (v.isNetworkConnectionRequired) " · " + getString(R.string.voice_needs_net) else ""
        return getString(R.string.voice_n, index + 1) + " · " + q + net
    }

    private fun buildVoice() {
        val group = findViewById<LinearLayout>(R.id.groupVoice)
        group.removeAllViews()
        val tts = voiceTts
        if (!voiceReady || tts == null) {
            group.addView(simpleRow(getString(R.string.section_voice), getString(R.string.tts_failed)) {})
            return
        }
        voiceLangs().forEach { lang ->
            val list = Voices.all(tts, lang)
            val name = Voices.saved(this, lang)
            val idx = list.indexOfFirst { it.name == name }
            val sub = when {
                list.isEmpty() -> getString(R.string.voice_none)
                idx < 0 -> getString(R.string.voice_auto_sub, Voices.best(tts, lang)?.let { voiceLabel(it, list.indexOf(it)) } ?: getString(R.string.voice_none))
                else -> voiceLabel(list[idx], idx)
            }
            group.addView(simpleRow(langTitle(lang), sub) { if (list.isNotEmpty()) chooseVoice(lang, list) })
        }
        group.addView(simpleRow(getString(R.string.voice_more), getString(R.string.voice_more_sub)) {
            val tts = Intent("com.android.settings.TTS_SETTINGS")
            runCatching { startActivity(tts) }.onFailure {
                runCatching { startActivity(Intent(android.speech.tts.TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA)) }
            }
        })
    }

    private fun chooseVoice(lang: String, list: List<android.speech.tts.Voice>) {
        val tts = voiceTts ?: return
        val labels = listOf(getString(R.string.voice_auto)) + list.mapIndexed { i, v -> voiceLabel(v, i) }
        val current = list.indexOfFirst { it.name == Voices.saved(this, lang) } + 1
        var picked = current
        val sample = Lang.speech(this, lang == "ar").getString(R.string.voice_sample)
        fun preview(i: Int) {
            val v = if (i == 0) Voices.best(tts, lang) else list[i - 1]
            tts.language = java.util.Locale(lang)
            v?.let { runCatching { tts.voice = it } }
            tts.speak(sample, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "preview")
        }
        android.app.AlertDialog.Builder(this)
            .setTitle(langTitle(lang))
            .setSingleChoiceItems(labels.toTypedArray(), current) { _, i -> picked = i; preview(i) }
            .setPositiveButton(R.string.save) { _, _ ->
                Voices.save(this, lang, if (picked == 0) "" else list[picked - 1].name)
                buildVoice()
            }
            .setNegativeButton(R.string.cancel, null)
            .setOnDismissListener { tts.stop() }
            .show()
    }

    /** سطر بعنوان وشرح وسهم، متل سطر الرد التلقائي. */
    private fun simpleRow(title: String, sub: String, onClick: () -> Unit) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, dp(12), 0, dp(12))
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            addView(TextView(context).apply {
                text = title
                textSize = 17f
                setTextColor(getColor(R.color.label))
                textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            })
            addView(TextView(context).apply {
                text = sub
                textSize = 13f
                setTextColor(getColor(R.color.label2))
                textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            })
        })
        addView(TextView(context).apply {
            text = "›"
            textSize = 17f
            setTextColor(getColor(R.color.label2))
            setPadding(dp(12), 0, 0, 0)
        })
        setOnClickListener { onClick() }
    }

    override fun onResume() {
        super.onResume()
        buildAuto()
        // إذا سكّرت إذن المايك من الإعدادات، الأوامر بالصوت بتطفى
        if (Prefs.get(this, Prefs.VOICE) && !micOk()) switches[Prefs.VOICE]?.isChecked = false
        // رجعت من إعدادات التلفون بدون ما تعطي إذن عدم الإزعاج: المفتاح بيرجع يطفى
        if (Prefs.get(this, Prefs.BYPASS_DND) && !DndBypass.hasAccess(this)) switches[Prefs.BYPASS_DND]?.isChecked = false
    }

    private fun micOk() = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun row(opt: Option): View {
        val texts = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            addView(TextView(context).apply {
                text = opt.title
                textSize = 17f
                setTextColor(getColor(R.color.label))
                textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            })
            addView(TextView(context).apply {
                text = opt.subtitle
                if (opt.key == Prefs.QUIET) quietSubtitle = this
                textSize = 13f
                setTextColor(getColor(R.color.label2))
                textAlignment = View.TEXT_ALIGNMENT_VIEW_START
                setPadding(0, dp(2), 0, 0)
            })
        }
        val sw = Switch(this).apply {
            isChecked = Prefs.get(context, opt.key) && (opt.key != Prefs.VOICE || micOk()) &&
                (opt.key != Prefs.BYPASS_DND || DndBypass.hasAccess(context))
            setThumbResource(R.drawable.switch_thumb)
            setTrackResource(R.drawable.switch_track)
            thumbTintList = null
            trackTintList = null
            showText = false
            setPadding(dp(12), 0, 0, 0)
            setOnCheckedChangeListener { _, on -> changed(opt.key, on) }
        }
        switches[opt.key] = sw
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(12), 0, dp(12))
            addView(texts)
            addView(sw)
            setOnClickListener { if (opt.key == Prefs.QUIET) pickQuietHours() else sw.toggle() }
        }
    }

    private fun changed(key: String, on: Boolean) {
        Prefs.set(this, key, on)
        // الأوامر بالصوت بدها المايك
        if (key == Prefs.VOICE && on && !micOk()) requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQ_MIC)
        if (key == Prefs.BYPASS_DND && on && !DndBypass.hasAccess(this)) {
            Toast.makeText(this, R.string.dnd_allow_toast, Toast.LENGTH_LONG).show()
            startActivity(Intent(android.provider.Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQ_MIC) return
        if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) return
        switches[Prefs.VOICE]?.isChecked = false
        if (!shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)) {
            Toast.makeText(this, R.string.enable_mic_settings, Toast.LENGTH_SHORT).show()
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    companion object {
        private const val REQ_MIC = 7
    }
}
