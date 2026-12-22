package com.x13labs.remindercall

import android.Manifest
import android.app.Activity
import android.app.DatePickerDialog
import android.app.NotificationManager
import android.app.AlertDialog
import android.app.TimePickerDialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.text.format.DateFormat
import android.view.View
import android.widget.Button
import android.widget.ImageButton
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * الشاشة الرئيسية بشكل بسيط متل تطبيقات Apple:
 *  - بطاقة كبيرة بالمكالمة الجاية، وتحتها قائمة "بعدين"
 *  - كبسة على أي تذكير (حتى اللي بعته Claude) بتخليك تلغيه
 *  - زر ＋ بيفتح إضافة تذكير بإيدك
 *  - بطاقة الأذونات بتبيّن بس إذا في شي ناقص
 *  - كبسة مطوّلة على العنوان = مكالمة تجربة بعد 10 ثواني
 */
class MainActivity : Activity() {

    private lateinit var txtHeroLabel: TextView
    private lateinit var txtHeroTime: TextView
    private lateinit var txtHeroDay: TextView
    private lateinit var txtHeroText: TextView
    private lateinit var hero: View
    private lateinit var cardStatus: View
    private lateinit var cardUpdate: View
    private lateinit var swStudy: android.widget.Switch
    private lateinit var txtStudy: TextView
    private var showingStudy = false
    private lateinit var txtUpdate: TextView
    private lateinit var btnUpdate: Button
    private lateinit var barUpdate: android.widget.ProgressBar
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private lateinit var cardAdd: View
    private lateinit var btnPlus: ImageButton
    private lateinit var txtStatus: TextView
    private lateinit var edtText: EditText
    private lateinit var btnPickTime: Button
    private lateinit var hdrLater: View
    private lateinit var listContainer: LinearLayout
    private var pickedTime: Calendar? = null
    private lateinit var btnRepeat: Button
    private lateinit var btnMic: Button
    private lateinit var btnAdd: Button
    private var repeatMask = 0
    private var editing: Reminder? = null
    private var recognizer: SpeechRecognizer? = null

    private val ar by lazy { Lang.isArabic(this) }
    private val hourFormat = SimpleDateFormat("HH:mm", Locale.US)
    private val longDay by lazy { SimpleDateFormat("EEEE d MMMM", Lang.dateLocale(this)) }

    private val changedReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = refresh()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        useMaxRefreshRate()
        setContentView(R.layout.activity_main)
        window.decorView.post { openAddFrom(intent) }

        txtHeroLabel = findViewById(R.id.txtHeroLabel)
        txtHeroTime = findViewById(R.id.txtHeroTime)
        txtHeroDay = findViewById(R.id.txtHeroDay)
        txtHeroText = findViewById(R.id.txtHeroText)
        hero = findViewById(R.id.hero)
        cardStatus = findViewById(R.id.cardStatus)
        cardUpdate = findViewById(R.id.cardUpdate)
        txtUpdate = findViewById(R.id.txtUpdate)
        btnUpdate = findViewById(R.id.btnUpdate)
        barUpdate = findViewById(R.id.barUpdate)
        btnUpdate.setOnClickListener { startUpdate() }
        findViewById<androidx.swiperefreshlayout.widget.SwipeRefreshLayout>(R.id.swipe).apply {
            setColorSchemeColors(getColor(R.color.primary))
            setOnRefreshListener { pullToRefresh(this) }
        }
        findViewById<View>(R.id.btnInboxDone).setOnClickListener {
            com.x13labs.remindercall.autoreply.StudyInbox.clear(this)
            showStudy()
        }
        swStudy = findViewById(R.id.swStudy)
        txtStudy = findViewById(R.id.txtStudy)
        findViewById<View>(R.id.cardStudy).setOnClickListener { openAutoReply() }
        swStudy.setOnCheckedChangeListener { _, on -> if (!showingStudy) setStudy(on) }
        cardAdd = findViewById(R.id.cardAdd)
        btnPlus = findViewById(R.id.btnPlus)
        txtStatus = findViewById(R.id.txtStatus)
        edtText = findViewById(R.id.edtText)
        btnPickTime = findViewById(R.id.btnPickTime)
        btnRepeat = findViewById(R.id.btnRepeat)
        btnMic = findViewById(R.id.btnMic)
        btnAdd = findViewById(R.id.btnAdd)
        hdrLater = findViewById(R.id.hdrLater)
        listContainer = findViewById(R.id.listContainer)

        findViewById<Button>(R.id.btnSetup).setOnClickListener { fixNextPermission() }
        btnPickTime.setOnClickListener { pickDateTime() }
        btnAdd.setOnClickListener { addManualReminder() }
        btnRepeat.setOnClickListener { pickRepeat() }
        setRepeat(0) // لحتى يبيّن "مرة وحدة" من أول فتحة
        findViewById<View>(R.id.btnGuide).setOnClickListener { GuideActivity.open(this) }
        findViewById<View>(R.id.btnGuideHide).setOnClickListener {
            Prefs.set(this, Prefs.GUIDE_DONE, true)
            showGuide()
        }
        btnMic.setOnClickListener { listenForReminder() }
        btnPlus.setOnClickListener { toggleAdd() }
        findViewById<View>(R.id.btnSettings).setOnClickListener { startActivity(Intent(this, SettingsActivity::class.java)) }
        findViewById<View>(R.id.txtTitle).setOnLongClickListener { addTestCall(); true }

        CallNotification.createChannel(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openAddFrom(intent)
    }

    /** زر ＋ بالويدجيت بيفتح التطبيق على بطاقة تذكير جديد. */
    private fun openAddFrom(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_ADD, false) != true) return
        intent.removeExtra(EXTRA_ADD)
        if (cardAdd.visibility != View.VISIBLE) toggleAdd()
    }

    override fun onResume() {
        super.onResume()
        val filter = IntentFilter(Push.ACTION_CHANGED)
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(changedReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            registerReceiver(changedReceiver, filter)
        }
        if (!Push.isConnected(this)) Push.subscribe(this) // بس إذا لسا مو مربوط
        applyFeatures()
        refresh()
        showGuide()
        showUpdate()
        Updater.check(this) { runOnUiThread { showUpdate() } }
        showStudy()
    }

    override fun onPause() {
        super.onPause()
        recognizer?.destroy()
        recognizer = null
        runCatching { unregisterReceiver(changedReceiver) }
    }

    // ───────────── الأذونات ─────────────

    private fun notificationsOk() =
        (Build.VERSION.SDK_INT < 33 ||
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).areNotificationsEnabled()

    private fun exactAlarmOk() = AlarmScheduler.canScheduleExact(this)

    private fun fullScreenOk() =
        Build.VERSION.SDK_INT < 34 || (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).canUseFullScreenIntent()

    private fun batteryOk() =
        (getSystemService(POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(packageName)

    private fun missingCount() =
        listOf(notificationsOk(), exactAlarmOk(), fullScreenOk(), batteryOk()).count { !it }

    /** كل ضغطة بتصلّح أول إذن ناقص. */
    private fun fixNextPermission() {
        val appUri = Uri.parse("package:$packageName")
        when {
            !notificationsOk() ->
                if (Build.VERSION.SDK_INT >= 33 &&
                    checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) {
                    requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_PERMS)
                } else {
                    startActivity(
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                    )
                }

            !exactAlarmOk() && Build.VERSION.SDK_INT >= 31 ->
                startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, appUri))

            !fullScreenOk() && Build.VERSION.SDK_INT >= 34 ->
                startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, appUri))

            !batteryOk() ->
                startActivity(Battery.intent(this))

            else -> toast(getString(R.string.all_set))
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_MIC) {
            if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) listenForReminder()
            else toast(getString(R.string.need_mic))
            return
        }
        permissions.forEachIndexed { i, perm ->
            if (grantResults.getOrNull(i) != PackageManager.PERMISSION_GRANTED &&
                !shouldShowRequestPermissionRationale(perm)
            ) {
                toast(getString(R.string.enable_in_settings))
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
            }
        }
        refresh()
    }

    // ───────────── إضافة تذكير ─────────────

    /** ＋ بيفتح ويسكّر بطاقة الإضافة، والإشارة بتلف لـ × بنعومة. */
    private fun toggleAdd(forceClose: Boolean = false) {
        val open = !forceClose && cardAdd.visibility != View.VISIBLE
        cardAdd.visibility = if (open) View.VISIBLE else View.GONE
        btnPlus.animate().rotation(if (open) 45f else 0f).setDuration(260)
            .setInterpolator(android.view.animation.PathInterpolator(0.2f, 0.9f, 0.1f, 1f)).withLayer().start()
        if (open) edtText.requestFocus() else resetAddCard()
    }

    private fun showGuide() {
        findViewById<View>(R.id.cardGuide).visibility =
            if (Prefs.get(this, Prefs.GUIDE_DONE)) View.GONE else View.VISIBLE
    }

    /** الميزات اللي طفيتها من الإعدادات بتختفي من هون. */
    private fun applyFeatures() {
        btnMic.visibility = if (Prefs.get(this, Prefs.VOICE_ADD)) View.VISIBLE else View.GONE
        btnRepeat.visibility = if (Prefs.get(this, Prefs.REPEAT)) View.VISIBLE else View.GONE
        if (!Prefs.get(this, Prefs.REPEAT)) setRepeat(0)
    }

    private fun resetAddCard() {
        editing = null
        edtText.setText("")
        pickedTime = null
        btnPickTime.text = getString(R.string.pick_time)
        setRepeat(0)
        btnAdd.text = getString(R.string.add)
    }

    private fun setRepeat(mask: Int) {
        repeatMask = mask
        btnRepeat.text = "↻  " + Repeat.label(mask, ar)
    }

    private fun setPicked(millis: Long) {
        pickedTime = Calendar.getInstance().apply { timeInMillis = millis }
        btnPickTime.text = dayLabel(millis) + "  " + hourFormat.format(Date(millis))
    }

    /** مرة وحدة / كل يوم / أيام الدوام / اختار أيام. */
    private fun pickRepeat() {
        val choices = arrayOf(
            Repeat.label(0, ar), Repeat.label(Repeat.EVERY_DAY, ar),
            getString(R.string.repeat_weekdays_long), getString(R.string.repeat_choose_days),
        )
        AlertDialog.Builder(this).setTitle(R.string.repeat_title).setItems(choices) { _, which ->
            when (which) {
                0 -> setRepeat(0)
                1 -> setRepeat(Repeat.EVERY_DAY)
                2 -> setRepeat(Repeat.WORK_DAYS)
                else -> {
                    val names = Repeat.DAYS.map { Repeat.dayName(it, ar) }.toTypedArray()
                    val checked = Repeat.DAYS.map { Repeat.has(repeatMask, it) }.toBooleanArray()
                    AlertDialog.Builder(this).setTitle(R.string.repeat_days_title)
                        .setMultiChoiceItems(names, checked) { _, i, on -> checked[i] = on }
                        .setPositiveButton(R.string.ok) { _, _ ->
                            setRepeat(Repeat.DAYS.filterIndexed { i, _ -> checked[i] }.fold(0) { m, d -> m or Repeat.bit(d) })
                        }
                        .setNegativeButton(R.string.cancel, null).show()
                }
            }
        }.show()
    }

    // ───────────── تضيف تذكير بصوتك ─────────────

    private fun listenForReminder() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQ_MIC)
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            toast(getString(R.string.speech_unavailable))
            return
        }
        val rec = recognizer ?: SpeechRecognizer.createSpeechRecognizer(this).also { recognizer = it }
        // العربي: منجرب اللهجة الشامية وبعدين العربي العام. غير هيك: لغة التلفون.
        var lang = if (ar) "ar-SY" else Locale.getDefault().toLanguageTag()
        fun start() = rec.startListening(
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang)
                .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
        )
        rec.setRecognitionListener(object : RecognitionListener {
            override fun onResults(results: Bundle?) {
                btnMic.text = getString(R.string.voice_add_button)
                val heard = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (heard.isNullOrBlank()) { toast(getString(R.string.heard_nothing)); return }
                val r = VoiceAdd.parse(heard)
                edtText.setText(r.text)
                if (Prefs.get(this@MainActivity, Prefs.REPEAT)) setRepeat(r.repeatDays)
                if (r.time != null) setPicked(r.time) else toast(getString(R.string.time_not_understood))
            }

            override fun onError(error: Int) {
                if ((error == 12 || error == 13) && lang == "ar-SY") { lang = "ar"; start(); return }
                btnMic.text = getString(R.string.voice_add_button)
                toast(getString(R.string.try_again))
            }

            override fun onReadyForSpeech(params: Bundle?) { btnMic.text = getString(R.string.voice_add_listening) }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { btnMic.text = getString(R.string.one_moment) }
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        start()
    }

    private fun pickDateTime() {
        // سكّر الكيبورد لحتى ما يغطّي اختيار التاريخ
        (getSystemService(INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager)
            .hideSoftInputFromWindow(edtText.windowToken, 0)
        val now = Calendar.getInstance()
        DatePickerDialog(this, { _, year, month, day ->
            TimePickerDialog(this, { _, hour, minute ->
                setPicked(Calendar.getInstance().apply {
                    set(year, month, day, hour, minute, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis)
            }, now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE), DateFormat.is24HourFormat(this)).show()
        }, now.get(Calendar.YEAR), now.get(Calendar.MONTH), now.get(Calendar.DAY_OF_MONTH)).show()
    }

    private fun addManualReminder() {
        val text = edtText.text.toString().trim()
        // التذكير اللي بيتكرر: إذا الوقت مرق اليوم، بيبلّش من المرة الجاية
        val time = pickedTime?.timeInMillis?.let {
            if (repeatMask != 0) Repeat.next(it, repeatMask, System.currentTimeMillis()) else it
        }
        when {
            text.isEmpty() -> toast(getString(R.string.write_reminder))
            time == null -> toast(getString(R.string.pick_time_first))
            time <= System.currentTimeMillis() -> toast(getString(R.string.time_passed))
            else -> {
                val old = editing
                if (old != null) {
                    // التعديل = منلغي القديم ومنحط الجديد
                    AlarmScheduler.cancel(this, old)
                    ReminderStore.remove(this, old.id)
                    if (old.fromClaude) ServerSync.cancelOnServer(this, old.id)
                }
                // جمل Claude بتنقرا متل ما هي، فمنضل نقراها متل ما انكتبت
                val speak = if (old != null && (old.fromClaude || old.speak == old.text)) text else null
                addReminder(time, text, speak, repeatMask)
                toggleAdd(forceClose = true)
                val day = dayLabel(time).let { if (it == getString(R.string.today) || it == getString(R.string.tomorrow)) it.lowercase() else it }
                toast(getString(if (old != null) R.string.saved_will_call else R.string.will_call, day, hourFormat.format(Date(time))))
            }
        }
    }

    private fun addTestCall() {
        val text = getString(R.string.test_call_text)
        addReminder(System.currentTimeMillis() + 10_000, text, speak = text)
        toast(getString(R.string.test_call_toast))
    }

    private fun addReminder(time: Long, text: String, speak: String? = null, repeat: Int = 0) {
        val reminder = Reminder(
            "manual_${System.currentTimeMillis()}", time, text, speak = speak, repeatDays = repeat,
        )
        ReminderStore.add(this, reminder)
        AlarmScheduler.schedule(this, reminder)
        refresh()
    }

    // ───────────── وضع الدراسة (الرد التلقائي) ─────────────

    private val autoStore by lazy { com.x13labs.remindercall.autoreply.AutoReplyStore(this) }

    private fun showStudy() {
        val on = autoStore.enabled()
        val access = com.x13labs.remindercall.autoreply.AutoReplyService.hasAccess(this)
        showingStudy = true
        swStudy.isChecked = on
        showingStudy = false
        txtStudy.text = getString(
            when {
                !on -> R.string.study_off
                !access -> R.string.study_needs_access
                autoStore.config().dryRun -> R.string.study_test
                else -> R.string.study_on
            }
        )
        txtStudy.setTextColor(getColor(if (on && !access) R.color.red else R.color.label2))
        showInbox(on)
    }

    /** بعد الدراسة: مين بعتلك (الأسماء بس). بتضل لحتى تكبس "تم". */
    private fun showInbox(studying: Boolean) {
        val inbox = com.x13labs.remindercall.autoreply.StudyInbox
        val people = if (studying) emptyList() else inbox.people(this)
        val card = findViewById<View>(R.id.cardInbox)
        card.visibility = if (people.isEmpty()) View.GONE else View.VISIBLE
        if (people.isEmpty()) return
        findViewById<TextView>(R.id.txtInboxTitle).text =
            resources.getQuantityString(R.plurals.inbox_title, people.size, people.size)
        findViewById<TextView>(R.id.txtInbox).text = people.joinToString("\n") { inbox.line(this, it) }
    }

    private fun setStudy(on: Boolean) {
        autoStore.setBool(com.x13labs.remindercall.autoreply.AutoReplyStore.K_ENABLED, on)
        // أول مرة: بدها إذن الإشعارات، فمنفتح شاشة الإعداد
        if (on && !com.x13labs.remindercall.autoreply.AutoReplyService.hasAccess(this)) openAutoReply()
        showStudy()
    }

    private fun openAutoReply() =
        startActivity(Intent(this, com.x13labs.remindercall.autoreply.AutoReplyActivity::class.java))

    /** السحب لتحت: منرجّع نعبّي كلشي ومنشيّك عالتحديثات هلق. */
    private fun pullToRefresh(swipe: androidx.swiperefreshlayout.widget.SwipeRefreshLayout) {
        Push.init(this)
        refresh()
        showStudy()
        Updater.check(this, force = true, onDone = { runOnUiThread { swipe.isRefreshing = false } }) {
            runOnUiThread { showUpdate() }
        }
    }

    // ───────────── التحديثات ─────────────

    private fun showUpdate() {
        val latest = Updater.available(this)
        cardUpdate.visibility = if (latest == null) View.GONE else View.VISIBLE
        if (latest != null) txtUpdate.text = getString(R.string.update_available, latest.versionName)
    }

    private fun startUpdate() {
        val latest = Updater.available(this) ?: return
        // أول مرة: أندرويد بدو إذن "تثبيت تطبيقات" لـ Nudge
        if (!packageManager.canRequestPackageInstalls()) {
            toast(getString(R.string.update_allow))
            startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")))
            return
        }
        var id = Updater.downloadId(this, latest)
        if (Updater.state(this, id) == Updater.State.FAILED) id = Updater.download(this, latest)
        btnUpdate.isEnabled = false
        btnUpdate.text = getString(R.string.update_downloading)
        barUpdate.progress = 0
        barUpdate.isIndeterminate = true
        barUpdate.visibility = View.VISIBLE
        waitForDownload(id)
    }

    private fun waitForDownload(id: Long) {
        when (Updater.state(this, id)) {
            Updater.State.RUNNING -> {
                val p = Updater.percent(this, id)
                if (p >= 0) {
                    barUpdate.isIndeterminate = false
                    barUpdate.setProgress(p, true)
                    btnUpdate.text = getString(R.string.update_progress, p)
                }
                handler.postDelayed({ if (!isFinishing) waitForDownload(id) }, 300)
            }
            Updater.State.DONE -> {
                resetUpdateButton()
                Updater.fileUri(this, id)?.let { Updater.install(this, it) }
            }
            Updater.State.FAILED -> {
                resetUpdateButton()
                toast(getString(R.string.update_failed))
            }
        }
    }

    private fun resetUpdateButton() {
        barUpdate.visibility = View.GONE
        btnUpdate.isEnabled = true
        btnUpdate.text = getString(R.string.update_button)
    }

    // ───────────── العرض ─────────────

    private fun dayLabel(millis: Long): String {
        val target = Calendar.getInstance().apply { timeInMillis = millis }
        val today = Calendar.getInstance()
        val tomorrow = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 1) }
        fun same(a: Calendar, b: Calendar) =
            a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
        return when {
            same(target, today) -> getString(R.string.today)
            same(target, tomorrow) -> getString(R.string.tomorrow)
            else -> longDay.format(Date(millis))
        }
    }

    private fun refresh() {
        val reminders = ReminderStore.load(this).filter { it.timeMillis > System.currentTimeMillis() }

        // البطاقة الكبيرة
        val next = reminders.firstOrNull()
        if (next == null) {
            txtHeroLabel.text = getString(R.string.no_calls)
            txtHeroTime.visibility = View.GONE
            txtHeroDay.visibility = View.GONE
            txtHeroText.text = getString(R.string.ask_claude)
            hero.setOnClickListener(null)
            hero.isClickable = false
        } else {
            txtHeroLabel.text = getString(R.string.next_call) + " · " + sourceLabel(next) +
                if (next.repeatDays != 0) " · ↻ " + Repeat.label(next.repeatDays, ar) else ""
            txtHeroTime.visibility = View.VISIBLE
            txtHeroDay.visibility = View.VISIBLE
            txtHeroTime.text = hourFormat.format(Date(next.timeMillis))
            txtHeroDay.text = dayLabel(next.timeMillis)
            txtHeroText.text = next.text
            hero.setOnClickListener { confirmCancel(next) }
        }

        // الأذونات: بس إذا في شي ناقص
        val missing = missingCount()
        val connected = Push.isConnected(this)
        if (missing == 0 && connected) {
            cardStatus.visibility = View.GONE
        } else {
            cardStatus.visibility = View.VISIBLE
            txtStatus.text = when {
                missing == 1 -> getString(R.string.missing_one)
                missing > 1 -> getString(R.string.missing_many, missing)
                else -> getString(R.string.not_connected) + Push.problem.let { if (it.isBlank()) "" else "\n$it" }
            }
        }

        // "بعدين": كل اللي بعد الجاية
        val later = reminders.drop(1)
        listContainer.removeAllViews()
        hdrLater.visibility = if (later.isEmpty()) View.GONE else View.VISIBLE
        listContainer.visibility = hdrLater.visibility
        later.forEachIndexed { i, r ->
            if (i > 0) listContainer.addView(View(this).apply {
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1)
                setBackgroundColor(getColor(R.color.separator))
            })
            listContainer.addView(row(r))
        }
    }

    private fun sourceLabel(r: Reminder) = when {
        r.fromClaude -> getString(R.string.from_claude)
        r.id.startsWith("snooze_") -> getString(R.string.snoozed)
        r.id.startsWith("quiet_") -> getString(R.string.after_quiet)
        else -> getString(R.string.from_you)
    }

    private fun row(r: Reminder): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(0, dp(12), 0, dp(12))
        background = getDrawable(android.R.drawable.list_selector_background)
        addView(TextView(context).apply {
            text = "${hourFormat.format(Date(r.timeMillis))}  ·  ${dayLabel(r.timeMillis)}"
            textSize = 17f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(getColor(R.color.label))
        })
        addView(TextView(context).apply {
            text = r.text
            textSize = 15f
            setTextColor(getColor(R.color.label))
            setPadding(0, dp(2), 0, 0)
        })
        addView(TextView(context).apply {
            text = sourceLabel(r) + if (r.repeatDays != 0) "  ·  ↻ " + Repeat.label(r.repeatDays, ar) else ""
            textSize = 12f
            setTextColor(getColor(if (r.fromClaude) R.color.blue else R.color.label2))
            setPadding(0, dp(4), 0, 0)
        })
        setOnClickListener { confirmCancel(r) }
    }

    /** إلغاء أي تذكير من التطبيق نفسو، حتى اللي بعته Claude. */
    private fun confirmCancel(r: Reminder) {
        ActionSheet.show(
            this,
            title = getString(R.string.cancel_title),
            message = "${hourFormat.format(Date(r.timeMillis))} · ${dayLabel(r.timeMillis)}\n${r.text}",
            destructive = getString(R.string.cancel_reminder),
            cancel = getString(R.string.keep),
            extra = if (Prefs.get(this, Prefs.EDIT)) getString(R.string.edit) else null,
            onExtra = { startEdit(r) },
        ) {
            AlarmScheduler.cancel(this, r)
            ReminderStore.remove(this, r.id)
            if (r.fromClaude) ServerSync.cancelOnServer(this, r.id)
            refresh()
            toast(getString(R.string.cancelled))
        }
    }

    /** تعديل: بيفتح بطاقة الإضافة معبّاية بالتذكير. */
    private fun startEdit(r: Reminder) {
        if (cardAdd.visibility != View.VISIBLE) toggleAdd()
        editing = r
        edtText.setText(r.text)
        edtText.setSelection(edtText.text.length)
        setPicked(r.timeMillis)
        setRepeat(if (Prefs.get(this, Prefs.REPEAT)) r.repeatDays else 0)
        btnAdd.text = getString(R.string.save)
        findViewById<View>(R.id.content).parent.let { (it as? android.widget.ScrollView)?.smoothScrollTo(0, 0) }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

    companion object {
        const val EXTRA_ADD = "open_add"
        private const val REQ_PERMS = 42
        private const val REQ_MIC = 43
    }
}
