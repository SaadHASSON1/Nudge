package com.x13labs.remindercall

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.view.animation.PathInterpolator
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

/** بطاقات بتشرح خطوة خطوة كيف تربط Nudge بـ Claude (الرابط الشخصي = MCP connector). */
class GuideActivity : Activity() {

    private class Step(val title: Int, val body: Int, val action: Int = 0, val onAction: () -> Unit = {})

    private val steps by lazy {
        listOf(
            Step(R.string.guide_1_title, R.string.guide_1_body),
            Step(R.string.guide_2_title, R.string.guide_2_body, R.string.copy_link) { copyLink() },
            Step(R.string.guide_3_title, R.string.guide_3_body, R.string.guide_3_action) { openClaude() },
            Step(R.string.guide_4_title, R.string.guide_4_body, R.string.guide_4_action) { copyLink() },
            Step(R.string.guide_5_title, R.string.guide_5_body, R.string.guide_5_action) { copyExample() },
        )
    }
    private var index = 0

    private lateinit var card: View
    private lateinit var btnAction: Button
    private lateinit var btnNext: Button
    private lateinit var btnPrev: Button
    private lateinit var dots: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        useMaxRefreshRate()
        setContentView(R.layout.activity_guide)
        card = findViewById(R.id.guideCard)
        btnAction = findViewById(R.id.btnGuideAction)
        btnNext = findViewById(R.id.btnGuideNext)
        btnPrev = findViewById(R.id.btnGuidePrev)
        dots = findViewById(R.id.guideDots)
        findViewById<View>(R.id.btnBack).setOnClickListener { finish() }
        btnNext.setOnClickListener { if (index == steps.lastIndex) done() else go(index + 1) }
        btnPrev.setOnClickListener { go(index - 1) }

        // المستخدم بيروح لـ Claude وبيرجع: لازم يلاقي حاله بنفس الخطوة
        index = (savedInstanceState?.getInt(KEY_STEP) ?: 0).coerceIn(0, steps.lastIndex)
        show()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_STEP, index)
    }

    private fun go(to: Int) {
        val forward = to > index
        index = to.coerceIn(0, steps.lastIndex)
        show()
        val rtl = card.layoutDirection == View.LAYOUT_DIRECTION_RTL
        val from = 48 * resources.displayMetrics.density * (if (forward != rtl) 1 else -1)
        card.translationX = from
        card.alpha = 0f
        card.animate().translationX(0f).alpha(1f).setDuration(260)
            .setInterpolator(PathInterpolator(0.2f, 0.9f, 0.1f, 1f)).withLayer().start()
    }

    private fun show() {
        val step = steps[index]
        findViewById<TextView>(R.id.txtGuideStep).text = getString(R.string.guide_step, "${index + 1}", "${steps.size}")
        findViewById<TextView>(R.id.txtGuideTitle).setText(step.title)
        findViewById<TextView>(R.id.txtGuideBody).setText(step.body)
        btnAction.visibility = if (step.action == 0) View.GONE else View.VISIBLE
        if (step.action != 0) btnAction.setText(step.action)
        btnAction.setOnClickListener { step.onAction() }
        btnNext.setText(if (index == steps.lastIndex) R.string.guide_done else R.string.guide_next)
        btnPrev.visibility = if (index == 0) View.INVISIBLE else View.VISIBLE
        showDots()
    }

    private fun showDots() {
        val size = (8 * resources.displayMetrics.density).toInt()
        dots.removeAllViews()
        steps.indices.forEach { i ->
            dots.addView(View(this).apply {
                setBackgroundResource(R.drawable.guide_dot)
                alpha = if (i == index) 1f else 0.25f
                layoutParams = LinearLayout.LayoutParams(size, size).apply {
                    marginStart = size / 2
                    marginEnd = size / 2
                }
            })
        }
    }

    private fun copyLink() {
        if (Push.copyLink(this)) return toast(R.string.link_copied)
        // لسا ما في رابط (أول تشغيل أو ما كان في نت): منربط وبعدها مننسخ
        toast(R.string.connecting)
        Push.resetLink(this) { ok ->
            runOnUiThread {
                if (!isFinishing) toast(if (ok && Push.copyLink(this)) R.string.link_copied else R.string.guide_no_link)
            }
        }
    }

    private fun openClaude() {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(CONNECTORS_URL)))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, CONNECTORS_URL, Toast.LENGTH_LONG).show()
        }
    }

    private fun copyExample() {
        Push.copyText(this, getString(R.string.guide_example))
        toast(R.string.guide_example_copied)
    }

    private fun done() {
        Prefs.set(this, Prefs.GUIDE_DONE, true)
        finish()
    }

    private fun toast(text: Int) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()

    companion object {
        private const val KEY_STEP = "step"
        private const val CONNECTORS_URL = "https://claude.ai/customize/connectors"

        fun open(context: Context) = context.startActivity(Intent(context, GuideActivity::class.java))
    }
}
