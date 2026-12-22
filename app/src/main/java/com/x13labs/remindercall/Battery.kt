package com.x13labs.remindercall

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings

/** استثناء البطارية: النسخة العادية بتسأل مباشرة، ونسخة المتجر بتفتح القائمة (سياسة Google بتقيّد السؤال المباشر). */
object Battery {
    @SuppressLint("BatteryLife")
    fun intent(context: Context): Intent =
        if (BuildConfig.PLAY) Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        else Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}"))
}
