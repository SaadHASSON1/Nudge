package com.x13labs.remindercall

import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.animation.PathInterpolator
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Toast
import java.util.Locale

/**
 * شاشة المكالمة بشكل مكالمات الآيفون، وبتتصرف متل مكالمة عادية:
 *  - قبل الرد: صورة واسم + زر أحمر وزر أخضر بينبض.
 *  - بعد الرد: الصوت من سماعة الأدن، والشاشة بتطفى لما تقرّب التلفون من وجهك (حساس القرب).
 *    زر "مكبّر" بيبدّل بين السماعة والمكبّر، و"عيد" بيعيد الجملة، و"إنهاء" بيسكّر.
 *  - إشعار "مكالمة جارية" بعدّاد طول المكالمة.
 *  - بعد ما يخلص الكلام بيسمعك (إذا الخيار شغّال): «ذكّرني بعد ربع ساعة»، «عيد»، «خلص».
 * كل الحركات ValueAnimator على طبقة GPU، يعني بتمشي مع ريفريش الشاشة (60 فريم أو أكتر).
 */
class CallActivity : Activity(), TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var answered = false
    private var speakerOn = false
    private var text = ""
    private var spoken = ""
    private val handler = Handler(Looper.getMainLooper())
    private val missedCall = Runnable { if (!answered) finish() }

    private lateinit var audio: AudioManager
    private var recognizer: SpeechRecognizer? = null
    private var listening = false
    private var misses = 0
    private var timesSaid = 0
    private var recogLang = "ar-SY"
    private lateinit var txtListen: TextView
    private var proximityLock: PowerManager.WakeLock? = null

    private lateinit var txtState: TextView
    private lateinit var txtMessage: TextView
    private lateinit var btnLeft: ImageButton
    private lateinit var btnRight: ImageButton
    private lateinit var lblLeft: TextView
    private lateinit var lblRight: TextView
    private lateinit var colMid: View
    private lateinit var pulseView: View
    private var pulse: ValueAnimator? = null
    private var answeredAt = 0L
    private val ticker = object : Runnable {
        override fun run() {
            val s = (System.currentTimeMillis() - answeredAt) / 1000
            txtState.text = String.format(Locale.US, "%02d:%02d", s / 60, s % 60)
            handler.postDelayed(this, 1000)
        }
    }
    private val appleEase = PathInterpolator(0.2f, 0.9f, 0.1f, 1f)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        useMaxRefreshRate()
        showOverLockScreen()
        setContentView(R.layout.activity_call)
        audio = getSystemService(AUDIO_SERVICE) as AudioManager

        findViewById<TextView>(R.id.txtCaller).text = CallNotification.CALLER_NAME
        txtState = findViewById(R.id.txtCallState)
        txtMessage = findViewById(R.id.txtMessage)
        txtListen = findViewById(R.id.txtListen)
        btnLeft = findViewById(R.id.btnLeft)
        btnRight = findViewById(R.id.btnRight)
        lblLeft = findViewById(R.id.lblLeft)
        lblRight = findViewById(R.id.lblRight)
        colMid = findViewById(R.id.colMid)
        pulseView = findViewById(R.id.pulse)

        // الحلقة اللي بتنبض لازم تطلع برّا حدود أهلها
        var p = pulseView.parent
        while (p is ViewGroup) { p.clipChildren = false; p.clipToPadding = false; p = p.parent }

        btnLeft.setOnClickListener { if (answered) toggleSpeaker() else hangUp() }
        findViewById<View>(R.id.btnMid).setOnClickListener { hangUp() }
        btnRight.setOnClickListener { if (answered) { timesSaid = 0; speak() } else answer() }

        enterAnimation()
        startPulse()
        tts = TextToSpeech(this, this) // بيجهز بالخلفية، ولما يخلص بينادي onInit
        handleIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent) {
        if (intent.getBooleanExtra(EXTRA_HANGUP, false)) {
            hangUp() // "إنهاء" من الإشعار
            return
        }
        text = intent.getStringExtra(EXTRA_TEXT).orEmpty()
        spoken = intent.getStringExtra(EXTRA_SPEAK).orEmpty().ifEmpty { text }
        if (intent.getBooleanExtra(EXTRA_ANSWERED, false)) {
            answer() // ضغطت "رد" من الإشعار مباشرة
        } else if (!answered) {
            handler.removeCallbacks(missedCall)
            handler.postDelayed(missedCall, CallNotification.RING_TIMEOUT_MS)
        }
    }

    // ───────────── الحركة ─────────────

    /** الصورة والاسم بيطلعوا لفوق بنعومة. */
    private fun enterAnimation() {
        val header = findViewById<View>(R.id.header)
        header.alpha = 0f
        header.translationY = dp(24f)
        header.animate().alpha(1f).translationY(0f).setDuration(450)
            .setInterpolator(appleEase).withLayer().start()
    }

    /** الزر الأخضر بينبض متل الآيفون لحتى ترد. */
    private fun startPulse() {
        pulseView.setLayerType(View.LAYER_TYPE_HARDWARE, null)
        pulse = ObjectAnimator.ofPropertyValuesHolder(
            pulseView,
            PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.55f),
            PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.55f),
            PropertyValuesHolder.ofFloat(View.ALPHA, 0.9f, 0f),
        ).apply {
            duration = 1400
            repeatCount = ValueAnimator.INFINITE
            interpolator = DecelerateInterpolator()
            start()
        }
    }

    private fun swapButton(btn: ImageButton, label: TextView, bg: Int, icon: Int, title: String) {
        btn.animate().scaleX(0.6f).scaleY(0.6f).alpha(0f).setDuration(120).withLayer().withEndAction {
            btn.setBackgroundResource(bg)
            btn.setImageResource(icon)
            btn.contentDescription = title
            label.text = title
            btn.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(260)
                .setInterpolator(appleEase).withLayer().start()
        }.start()
    }

    private fun dp(v: Float) = v * resources.displayMetrics.density

    // ───────────── المكالمة ─────────────

    private fun answer() {
        if (answered) return
        answered = true
        handler.removeCallbacks(missedCall)
        AlarmScheduler.cancelCallBack(this) // رديت، فما في داعي يرجع يتصل
        CallState.clear(this)
        answeredAt = System.currentTimeMillis()

        // أول شي إشعار "مكالمة جارية"، بعدين منوقف الرنة (هيك الشاشة بتضل فوق القفل)
        CallNotification.showOngoing(this, text, spoken, answeredAt)
        CallNotification.cancel(this)

        // الصوت متل المكالمات: من سماعة الأدن، ومفاتيح الصوت بتتحكم بصوت المكالمة
        volumeControlStream = AudioManager.STREAM_VOICE_CALL
        audio.mode = AudioManager.MODE_IN_COMMUNICATION
        setSpeaker(Prefs.get(this, Prefs.SPEAKER))

        pulse?.cancel()
        pulseView.visibility = View.GONE
        handler.post(ticker)

        // الأزرار: يسار "مكبّر"، بالنص "إنهاء" أحمر، يمين "عيد"
        swapButton(btnLeft, lblLeft, if (speakerOn) R.drawable.circle_white else R.drawable.circle_glass, R.drawable.ic_speaker, "مكبّر")
        if (speakerOn) btnLeft.imageTintList = ColorStateList.valueOf(0xFF111111.toInt())
        swapButton(btnRight, lblRight, R.drawable.circle_glass, R.drawable.ic_replay, "عيد")
        colMid.visibility = View.VISIBLE
        colMid.alpha = 0f
        colMid.scaleX = 0.6f
        colMid.scaleY = 0.6f
        colMid.animate().alpha(1f).scaleX(1f).scaleY(1f).setStartDelay(120).setDuration(300)
            .setInterpolator(appleEase).withLayer().start()

        // الجملة بتطلع بنعومة بالنص
        txtMessage.text = text
        txtMessage.alpha = 0f
        txtMessage.scaleX = 0.94f
        txtMessage.scaleY = 0.94f
        txtMessage.visibility = View.VISIBLE
        txtMessage.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(420)
            .setInterpolator(appleEase).withLayer().start()

        // فرصة صغيرة لحتى توصّل التلفون لأدنك قبل ما يحكي
        handler.postDelayed({ speak() }, 700)
    }

    private fun toggleSpeaker() {
        setSpeaker(!speakerOn)
        // المكبّر شغّال = زر أبيض والإشارة غامقة، متل الآيفون
        if (speakerOn) {
            btnLeft.setBackgroundResource(R.drawable.circle_white)
            btnLeft.imageTintList = ColorStateList.valueOf(0xFF111111.toInt())
        } else {
            btnLeft.setBackgroundResource(R.drawable.circle_glass)
            btnLeft.imageTintList = null
        }
        btnLeft.animate().scaleX(0.9f).scaleY(0.9f).setDuration(80).withLayer().withEndAction {
            btnLeft.animate().scaleX(1f).scaleY(1f).setDuration(180).setInterpolator(appleEase).withLayer().start()
        }.start()
    }

    /** بيبدّل بين سماعة الأدن والمكبّر، وبيشغّل حساس القرب بس مع سماعة الأدن. */
    private fun setSpeaker(on: Boolean) {
        speakerOn = on
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val type = if (on) AudioDeviceInfo.TYPE_BUILTIN_SPEAKER else AudioDeviceInfo.TYPE_BUILTIN_EARPIECE
            audio.availableCommunicationDevices.firstOrNull { it.type == type }?.let { audio.setCommunicationDevice(it) }
        } else {
            @Suppress("DEPRECATION")
            audio.isSpeakerphoneOn = on
        }
        if (on) releaseProximity() else acquireProximity()
    }

    private fun acquireProximity() {
        val pm = getSystemService(POWER_SERVICE) as PowerManager
        if (!pm.isWakeLockLevelSupported(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK)) return
        if (proximityLock == null) {
            proximityLock = pm.newWakeLock(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK, "nudge:proximity")
        }
        proximityLock?.takeIf { !it.isHeld }?.acquire(10 * 60 * 1000L)
    }

    private fun releaseProximity() {
        proximityLock?.takeIf { it.isHeld }?.release(PowerManager.RELEASE_FLAG_WAIT_FOR_NO_PROXIMITY)
    }

    private fun restoreAudio() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            audio.clearCommunicationDevice()
        } else {
            @Suppress("DEPRECATION")
            audio.isSpeakerphoneOn = false
        }
        audio.mode = AudioManager.MODE_NORMAL
    }

    private val arabic get() = spoken.any { it in '\u0600'..'\u06FF' }

    private fun speak() = say(spoken, UTT_REMINDER)

    /** بيحكي جملة. id بيقرر شو بيصير بعد ما يخلص (يسمعك، يعيد، أو يسكّر). */
    private fun say(sentence: String, id: String) {
        val engine = tts ?: return
        if (!ttsReady) return // لسا عم يجهز، رح يحكي لحالو من onInit
        stopListening()

        val ar = sentence.any { it in '\u0600'..'\u06FF' }
        val result = engine.setLanguage(if (ar) Locale.forLanguageTag("ar") else Locale.getDefault())
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            Toast.makeText(this, "صوت هاللغة مو منزّل. نزّلو من إعدادات تحويل النص لكلام", Toast.LENGTH_LONG).show()
        }
        engine.setSpeechRate(if (Prefs.get(this, Prefs.SLOW)) 0.85f else 1f)
        engine.speak(sentence, TextToSpeech.QUEUE_FLUSH, null, id)
    }

    /** خلص الكلام: منقرر الخطوة الجاية. */
    private fun onSpoken(id: String) {
        if (isFinishing || !answered) return
        when (id) {
            UTT_REMINDER -> {
                timesSaid++
                if (timesSaid == 1 && Prefs.get(this, Prefs.TWICE)) {
                    handler.postDelayed({ speak() }, 900)
                } else {
                    listen()
                }
            }
            UTT_HINT -> listen()
            UTT_BYE -> handler.postDelayed({ hangUp() }, 300)
        }
    }

    // ───────────── الأوامر بالصوت ─────────────

    private fun canListen() =
        Prefs.get(this, Prefs.VOICE) &&
            checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED &&
            SpeechRecognizer.isRecognitionAvailable(this)

    private fun listen() {
        if (!canListen() || isFinishing) return
        val rec = recognizer ?: SpeechRecognizer.createSpeechRecognizer(this).also {
            it.setRecognitionListener(recognitionListener)
            recognizer = it
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, if (arabic) recogLang else Locale.getDefault().toLanguageTag())
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
        listening = true
        showListening(true)
        rec.startListening(intent)
    }

    private fun stopListening() {
        if (!listening) return
        listening = false
        recognizer?.cancel()
        showListening(false)
    }

    private fun showListening(on: Boolean) {
        if (on) {
            txtListen.text = if (arabic) "عم اسمعك… «ذكّرني بعد ربع ساعة» · «عيد» · «خلص»"
            else "Listening… “remind me in 15 minutes” · “repeat” · “done”"
            if (txtListen.visibility != View.VISIBLE) {
                txtListen.alpha = 0f
                txtListen.visibility = View.VISIBLE
                txtListen.animate().alpha(1f).setDuration(250).withLayer().start()
            }
        } else if (txtListen.visibility == View.VISIBLE) {
            txtListen.animate().alpha(0f).setDuration(200).withLayer()
                .withEndAction { txtListen.visibility = View.INVISIBLE }.start()
        }
    }

    private val recognitionListener = object : RecognitionListener {
        override fun onResults(results: Bundle?) {
            listening = false
            showListening(false)
            val heard = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
            handleCommand(VoiceCommands.parse(heard))
        }

        override fun onError(error: Int) {
            listening = false
            showListening(false)
            if (isFinishing || !answered) return
            when (error) {
                // اللغة السورية مو متوفرة: منجرب العربي العام
                12, 13 -> if (recogLang != "ar") { recogLang = "ar"; listen() }
                SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                    if (++misses < 2) listen() // ما حكيت شي، منسمع مرة كمان وبعدين منسكت
            }
        }

        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onPartialResults(partialResults: Bundle?) {}
        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    private fun handleCommand(cmd: VoiceCommands.Command) {
        when (cmd) {
            is VoiceCommands.Command.Snooze -> {
                snooze(cmd.minutes)
                val label = VoiceCommands.minutesLabel(cmd.minutes)
                say(if (arabic) "تمام، برجع بتصل فيك بعد $label." else "Okay, I'll call you again in ${cmd.minutes} minutes.", UTT_BYE)
            }
            VoiceCommands.Command.Repeat -> { timesSaid = 1; speak() }
            VoiceCommands.Command.Done -> say(if (arabic) "تمام، يلا باي." else "Great, bye.", UTT_BYE)
            VoiceCommands.Command.Unknown ->
                if (++misses <= 2) {
                    say(
                        if (arabic) "ما فهمت عليك. قول: ذكّرني بعد ربع ساعة، أو عيد، أو خلص."
                        else "Sorry, say: remind me in 15 minutes, repeat, or done.",
                        UTT_HINT,
                    )
                }
        }
    }

    private fun snooze(minutes: Int) = AlarmScheduler.snooze(this, text, spoken, minutes)

    override fun onInit(status: Int) {
        ttsReady = status == TextToSpeech.SUCCESS
        if (!ttsReady) {
            Toast.makeText(this, "محرك الصوت ما اشتغل", Toast.LENGTH_LONG).show()
            return
        }
        // صوت "مكالمة": بيطلع من السماعة أو المكبّر حسب الاختيار
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) { runOnUiThread { onSpoken(utteranceId.orEmpty()) } }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {}
        })
        tts?.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        )
        if (answered && answeredAt > 0 && System.currentTimeMillis() - answeredAt > 700) speak()
    }

    private fun hangUp() {
        if (!answered) {
            AlarmScheduler.cancelCallBack(this) // رفضت عن قصد
            CallState.clear(this)
        }
        stopListening()
        CallNotification.cancel(this)
        CallNotification.cancelOngoing(this)
        tts?.stop()
        finish()
        overridePendingTransition(0, android.R.anim.fade_out)
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        pulse?.cancel()
        releaseProximity()
        recognizer?.destroy()
        recognizer = null
        if (answered) {
            restoreAudio()
            CallNotification.cancelOngoing(this)
        }
        tts?.shutdown()
        super.onDestroy()
    }

    /** خلّي الشاشة تشعل وتطلع فوق قفل الشاشة، متل المكالمة الحقيقية. */
    private fun showOverLockScreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    companion object {
        private const val EXTRA_TEXT = "text"
        private const val EXTRA_SPEAK = "speak"
        private const val EXTRA_ANSWERED = "answered"
        private const val EXTRA_HANGUP = "hangup"
        private const val UTT_REMINDER = "reminder"
        private const val UTT_HINT = "hint"
        private const val UTT_BYE = "bye"

        fun intent(context: Context, text: String, speak: String, answered: Boolean): Intent =
            Intent(context, CallActivity::class.java)
                .putExtra(EXTRA_TEXT, text)
                .putExtra(EXTRA_SPEAK, speak)
                .putExtra(EXTRA_ANSWERED, answered)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        fun hangUpIntent(context: Context): Intent =
            Intent(context, CallActivity::class.java)
                .putExtra(EXTRA_HANGUP, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }
}
