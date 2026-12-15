package com.x13labs.remindercall

import android.app.Activity
import android.os.Build
import android.view.Display
import android.view.Window

/**
 * بيطلب أعلى ريفريش بتدعمه الشاشة (120Hz على Honor) بدل الـ60 اللي النظام بيعطيه افتراضياً.
 * الرسم أصلاً سريع (6ms للفريم)، بس الشاشة كانت عم تعرض 60 بس.
 */
fun Window.useMaxRefreshRate(display: Display?) {
    val d = display ?: return
    val current = d.mode
    val best = d.supportedModes
        .filter { it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight }
        .maxByOrNull { it.refreshRate } ?: return
    attributes = attributes.apply {
        preferredDisplayModeId = best.modeId
        preferredRefreshRate = best.refreshRate
    }
}

fun Activity.useMaxRefreshRate() {
    val d = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) display else {
        @Suppress("DEPRECATION") windowManager.defaultDisplay
    }
    window.useMaxRefreshRate(d)
}
