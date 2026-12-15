package com.x13labs.remindercall

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.TimePickerDialog
import android.content.ClipData
import android.content.ClipboardManager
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

    private val callOptions = listOf(
        Option(Prefs.VOICE, "الأوامر بالصوت", "بعد ما يخلص الكلام بيسمعك: «ذكّرني بعد ربع ساعة»، «عيد»، أو «خلص»."),
        Option(Prefs.CALL_BACK, "يرجع يتصل إذا ما رديت", "بعد ${Prefs.CALL_BACK_MINUTES} دقايق، لمرتين بالكتير. إذا رفضت بإيدك ما بيرجع."),
        Option(Prefs.SPEAKER, "يبلّش عالمكبّر", "بدل سماعة الأدن. فيك تبدّل خلال المكالمة."),
        Option(Prefs.TWICE, "يقول الجملة مرتين", "مفيد إذا كنت مشغول وما انتبهت أول مرة."),
        Option(Prefs.SLOW, "حكي أبطأ", "الصوت بيحكي أبطأ شوي وأوضح."),
    )

    private val featureOptions = listOf(
        Option(Prefs.REPEAT, "تذكيرات بتتكرر", "كل يوم، أيام الدوام، أو أيام بتختارها. متل الدوا أو الدراسة."),
        Option(Prefs.MISSED, "إشعار المكالمة الفايتة", "إذا ما رديت، بيضل إشعار فيه «رجّع اتصل» و«بعد ربع ساعة»."),
        Option(Prefs.EDIT, "تعديل التذكير", "كبسة على التذكير بتعطيك «تعديل» للوقت أو الجملة."),
        Option(Prefs.VOICE_ADD, "تضيف تذكير بصوتك", "بتكبس المايك وبتقول: «ذكّرني بكرا الساعة 6 المسا ادرس»."),
        Option(Prefs.QUIET, "ساعات الهدوء", ""),
    )
    private var quietSubtitle: TextView? = null

    private val switches = mutableMapOf<String, Switch>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        useMaxRefreshRate()
        setContentView(R.layout.activity_settings)
        findViewById<View>(R.id.btnBack).setOnClickListener { finish() }

        buildClaude()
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
            text = if (connected) "مربوط ✓ رابطك جاهز" else "لسا مو مربوط. ${Push.problem}".trim()
            textSize = 15f
            setTextColor(getColor(if (connected) R.color.green else R.color.label2))
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            setPadding(0, dp(12), 0, dp(4))
        }
        group.addView(claudeStatus)
        group.addView(actionRow(if (connected) "انسخ رابط Claude" else "اربط هلق") {
            if (Push.isConnected(this)) copyLink() else reconnect()
        })
        if (connected) {
            group.addView(separator())
            group.addView(actionRow("رابط جديد", destructive = true) { confirmNewLink() })
        }
        group.addView(separator())
        group.addView(nameRow())
    }

    private fun copyLink() {
        val url = Push.connectorUrl(this)
        if (url.isEmpty()) return
        val cm = getSystemService(ClipboardManager::class.java)
        cm.setPrimaryClip(ClipData.newPlainText("Nudge", url))
        Toast.makeText(this, "نسخت الرابط. الصقه بـ Claude.", Toast.LENGTH_SHORT).show()
    }

    private fun reconnect() {
        claudeStatus?.text = "عم إربط…"
        Push.resetLink(this) { ok -> runOnUiThread { buildClaude(); if (ok) copyLink() } }
    }

    private fun confirmNewLink() {
        AlertDialog.Builder(this)
            .setTitle("رابط جديد؟")
            .setMessage("الرابط القديم رح يوقف، ولازم تحط الجديد بـ Claude بدالو. استعملها إذا حدا شاف رابطك.")
            .setPositiveButton("رابط جديد") { _, _ -> reconnect() }
            .setNegativeButton("لا", null)
            .show()
    }

    private fun nameRow(): View {
        val input = EditText(this).apply {
            setText(Prefs.string(context, Prefs.USER_NAME))
            hint = "اختياري"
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
                text = "اسمك"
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
        val s = QuietHours.format(Prefs.int(this, Prefs.QUIET_START))
        val e = QuietHours.format(Prefs.int(this, Prefs.QUIET_END))
        quietSubtitle?.text = "ما بيرن من $s لـ $e، بيأجّل لآخرها. اكبس هون لتغيّر الوقت."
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
            }, e / 60, e % 60, true).apply { setTitle("لإيمتى؟") }.show()
        }, s / 60, s % 60, true).apply { setTitle("من إيمتى؟") }.show()
    }

    override fun onResume() {
        super.onResume()
        // إذا سكّرت إذن المايك من الإعدادات، الأوامر بالصوت بتطفى
        if (Prefs.get(this, Prefs.VOICE) && !micOk()) switches[Prefs.VOICE]?.isChecked = false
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
            isChecked = Prefs.get(context, opt.key) && (opt.key != Prefs.VOICE || micOk())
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
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQ_MIC) return
        if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) return
        switches[Prefs.VOICE]?.isChecked = false
        if (!shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)) {
            Toast.makeText(this, "فعّل إذن المايك من الإعدادات", Toast.LENGTH_SHORT).show()
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    companion object {
        private const val REQ_MIC = 7
    }
}
