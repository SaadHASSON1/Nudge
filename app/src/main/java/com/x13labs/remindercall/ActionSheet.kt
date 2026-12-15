package com.x13labs.remindercall

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView

/**
 * قائمة بتطلع من تحت متل الـ Action Sheet بالآيفون:
 * بطاقة فيها العنوان والزر الأحمر، وتحتها بطاقة لحالها لزر "خلّيه".
 */
object ActionSheet {

    fun show(
        activity: Activity,
        title: String,
        message: String,
        destructive: String,
        cancel: String,
        extra: String? = null,
        onExtra: () -> Unit = {},
        onDestructive: () -> Unit,
    ) {
        val dialog = Dialog(activity)
        val density = activity.resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()
        val tint = activity.getColor(R.color.blue)

        fun button(text: String, color: Int, bold: Boolean, onClick: () -> Unit) = TextView(activity).apply {
            this.text = text
            textSize = 20f
            gravity = Gravity.CENTER
            setTextColor(color)
            if (bold) setTypeface(typeface, Typeface.BOLD)
            minHeight = dp(57)
            foreground = activity.getDrawable(android.R.drawable.list_selector_background)
            setOnClickListener { dialog.dismiss(); onClick() }
        }

        val top = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            background = activity.getDrawable(R.drawable.bg_sheet)
            clipToOutline = true
            addView(TextView(activity).apply {
                text = title
                textSize = 13f
                setTypeface(typeface, Typeface.BOLD)
                gravity = Gravity.CENTER
                setTextColor(activity.getColor(R.color.label2))
                setPadding(dp(16), dp(14), dp(16), dp(2))
            })
            addView(TextView(activity).apply {
                text = message
                textSize = 13f
                gravity = Gravity.CENTER
                setTextColor(activity.getColor(R.color.label2))
                setPadding(dp(16), 0, dp(16), dp(14))
            })
            addView(View(activity).apply {
                setBackgroundColor(activity.getColor(R.color.separator))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1)
            })
            if (extra != null) {
                addView(button(extra, tint, false, onExtra))
                addView(View(activity).apply {
                    setBackgroundColor(activity.getColor(R.color.separator))
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1)
                })
            }
            addView(button(destructive, Color.parseColor("#FF3B30"), false, onDestructive))
        }
        val bottom = LinearLayout(activity).apply {
            background = activity.getDrawable(R.drawable.bg_sheet)
            clipToOutline = true
            addView(button(cancel, tint, true) {}, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(57)))
        }
        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_LOCALE
            setPadding(dp(8), 0, dp(8), dp(8))
            addView(top)
            addView(bottom, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply { topMargin = dp(8) })
        }

        dialog.setContentView(root)
        dialog.window?.apply {
            useMaxRefreshRate(activity.window.decorView.display)
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            setGravity(Gravity.BOTTOM)
            setWindowAnimations(R.style.SheetAnim)
            addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            setDimAmount(0.35f)
        }
        dialog.show()
    }
}
