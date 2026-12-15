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

    private val arabic = Locale.forLanguageTag("ar-u-nu-latn")
    private val hourFormat = SimpleDateFormat("HH:mm", Locale.US)
    private val longDay = SimpleDateFormat("EEEE d MMMM", arabic)

    private val changedReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = refresh()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        useMaxRefreshRate()
        setContentView(R.layout.activity_main)

        txtHeroLabel = findViewById(R.id.txtHeroLabel)
        txtHeroTime = findViewById(R.id.txtHeroTime)
        txtHeroDay = findViewById(R.id.txtHeroDay)
        txtHeroText = findViewById(R.id.txtHeroText)
        hero = findViewById(R.id.hero)
        cardStatus = findViewById(R.id.cardStatus)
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
        btnMic.setOnClickListener { listenForReminder() }
        btnPlus.setOnClickListener { toggleAdd() }
        findViewById<View>(R.id.btnSettings).setOnClickListener { startActivity(Intent(this, SettingsActivity::class.java)) }
        findViewById<View>(R.id.txtTitle).setOnLongClickListener { addTestCall(); true }

        CallNotification.createChannel(this)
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
                startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, appUri))

            else -> toast("كلشي جاهز ✅")
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_MIC) {
            if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) listenForReminder()
            else toast("بدها إذن المايك")
            return
        }
        permissions.forEachIndexed { i, perm ->
            if (grantResults.getOrNull(i) != PackageManager.PERMISSION_GRANTED &&
                !shouldShowRequestPermissionRationale(perm)
            ) {
                toast("فعّل الإذن من الإعدادات")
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
        btnPickTime.text = "اختار اليوم والساعة"
        setRepeat(0)
        btnAdd.text = "أضف"
    }

    private fun setRepeat(mask: Int) {
        repeatMask = mask
        btnRepeat.text = "↻  " + Repeat.label(mask)
    }

    private fun setPicked(millis: Long) {
        pickedTime = Calendar.getInstance().apply { timeInMillis = millis }
        btnPickTime.text = dayLabel(millis) + "  " + hourFormat.format(Date(millis))
    }

    /** مرة وحدة / كل يوم / أيام الدوام / اختار أيام. */
    private fun pickRepeat() {
        val choices = arrayOf("مرة وحدة", "كل يوم", "أيام الدوام (الإثنين للجمعة)", "اختار أيام…")
        AlertDialog.Builder(this).setTitle("يتكرر").setItems(choices) { _, which ->
            when (which) {
                0 -> setRepeat(0)
                1 -> setRepeat(Repeat.EVERY_DAY)
                2 -> setRepeat(Repeat.WORK_DAYS)
                else -> {
                    val names = Repeat.DAYS.map { it.second }.toTypedArray()
                    val checked = Repeat.DAYS.map { Repeat.has(repeatMask, it.first) }.toBooleanArray()
                    AlertDialog.Builder(this).setTitle("أيام التكرار")
                        .setMultiChoiceItems(names, checked) { _, i, on -> checked[i] = on }
                        .setPositiveButton("تمام") { _, _ ->
                            setRepeat(Repeat.DAYS.filterIndexed { i, _ -> checked[i] }.fold(0) { m, d -> m or Repeat.bit(d.first) })
                        }
                        .setNegativeButton("إلغاء", null).show()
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
            toast("التعرّف على الكلام مو متوفر عالتلفون")
            return
        }
        val rec = recognizer ?: SpeechRecognizer.createSpeechRecognizer(this).also { recognizer = it }
        var lang = "ar-SY"
        fun start() = rec.startListening(
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang)
                .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
        )
        rec.setRecognitionListener(object : RecognitionListener {
            override fun onResults(results: Bundle?) {
                btnMic.text = "🎙  قول التذكير بصوتك"
                val heard = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (heard.isNullOrBlank()) { toast("ما سمعت شي"); return }
                val r = VoiceAdd.parse(heard)
                edtText.setText(r.text)
                if (Prefs.get(this@MainActivity, Prefs.REPEAT)) setRepeat(r.repeatDays)
                if (r.time != null) setPicked(r.time) else toast("ما فهمت الوقت، اختاره بإيدك")
            }

            override fun onError(error: Int) {
                if ((error == 12 || error == 13) && lang != "ar") { lang = "ar"; start(); return }
                btnMic.text = "🎙  قول التذكير بصوتك"
                toast("ما سمعت منيح، جرّب مرة تانية")
            }

            override fun onReadyForSpeech(params: Bundle?) { btnMic.text = "عم اسمعك…  «بكرا الساعة 6 المسا ادرس»" }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { btnMic.text = "لحظة…" }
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
            text.isEmpty() -> toast("اكتب شو بدك أذكّرك")
            time == null -> toast("اختار الوقت أول")
            time <= System.currentTimeMillis() -> toast("هاد الوقت مرق")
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
                toast((if (old != null) "انحفظ، " else "تمام، ") + "رح اتصل فيك " + dayLabel(time) + " " + hourFormat.format(Date(time)))
            }
        }
    }

    private fun addTestCall() {
        val text = "هاد اختبار، التطبيق شغال تمام"
        addReminder(System.currentTimeMillis() + 10_000, text)
        toast("سكّر الشاشة واستنى 10 ثواني")
    }

    private fun addReminder(time: Long, text: String, speak: String? = null, repeat: Int = 0) {
        val reminder = Reminder(
            "manual_${System.currentTimeMillis()}", time, text, speak = speak, repeatDays = repeat,
        )
        ReminderStore.add(this, reminder)
        AlarmScheduler.schedule(this, reminder)
        refresh()
    }

    // ───────────── العرض ─────────────

    private fun dayLabel(millis: Long): String {
        val target = Calendar.getInstance().apply { timeInMillis = millis }
        val today = Calendar.getInstance()
        val tomorrow = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 1) }
        fun same(a: Calendar, b: Calendar) =
            a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
        return when {
            same(target, today) -> "اليوم"
            same(target, tomorrow) -> "بكرا"
            else -> longDay.format(Date(millis))
        }
    }

    private fun refresh() {
        val reminders = ReminderStore.load(this).filter { it.timeMillis > System.currentTimeMillis() }

        // البطاقة الكبيرة
        val next = reminders.firstOrNull()
        if (next == null) {
            txtHeroLabel.text = "ما في مكالمات جاية"
            txtHeroTime.visibility = View.GONE
            txtHeroDay.visibility = View.GONE
            txtHeroText.text = "اطلب من Claude يذكّرك بشي"
            hero.setOnClickListener(null)
            hero.isClickable = false
        } else {
            txtHeroLabel.text = "المكالمة الجاية · " + sourceLabel(next) +
                if (next.repeatDays != 0) " · ↻ " + Repeat.label(next.repeatDays) else ""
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
                missing == 1 -> "في إذن واحد ناقص، بدونه ممكن ما يرن."
                missing > 1 -> "في $missing أذونات ناقصة، بدونهن ممكن ما يرن."
                else -> "Claude مو مربوط لسا. افتح الإعدادات ⚙️ ← Claude." + Push.problem.let { if (it.isBlank()) "" else "\n$it" }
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
        r.fromClaude -> "من Claude"
        r.id.startsWith("snooze_") -> "تأجيل"
        r.id.startsWith("quiet_") -> "بعد ساعات الهدوء"
        else -> "منك"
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
            text = sourceLabel(r) + if (r.repeatDays != 0) "  ·  ↻ " + Repeat.label(r.repeatDays) else ""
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
            title = "إلغاء التذكير؟",
            message = "${hourFormat.format(Date(r.timeMillis))} · ${dayLabel(r.timeMillis)}\n${r.text}",
            destructive = "إلغاء التذكير",
            cancel = "خلّيه",
            extra = if (Prefs.get(this, Prefs.EDIT)) "تعديل" else null,
            onExtra = { startEdit(r) },
        ) {
            AlarmScheduler.cancel(this, r)
            ReminderStore.remove(this, r.id)
            if (r.fromClaude) ServerSync.cancelOnServer(this, r.id)
            refresh()
            toast("انلغى")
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
        btnAdd.text = "احفظ"
        findViewById<View>(R.id.content).parent.let { (it as? android.widget.ScrollView)?.smoothScrollTo(0, 0) }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

    companion object {
        private const val REQ_PERMS = 42
        private const val REQ_MIC = 43
    }
}
