package com.est.nimit

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Button
import android.widget.TextView
import android.widget.Toast

fun Context.btn(t: String, f: () -> Unit) = Button(this).apply { text = t; setOnClickListener { f() } }
fun Context.tv(t: String, sp: Float = 16f) = TextView(this).apply { text = t; textSize = sp; setPadding(24, 16, 24, 16) }
fun Context.toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_LONG).show()

fun Activity.noKill() {
    try {
        startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
    } catch (e: Exception) {
        startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
    }
}

fun Activity.oemSettings() {
    val l = listOf(
        "com.miui.securitycenter" to "com.miui.permcenter.autostart.AutoStartManagementActivity",
        "com.coloros.safecenter" to "com.coloros.safecenter.permission.startup.StartupAppListActivity",
        "com.oppo.safe" to "com.oppo.safe.permission.startup.StartupAppListActivity",
        "com.vivo.permissionmanager" to "com.vivo.permissionmanager.activity.BgStartUpManagerActivity",
        "com.huawei.systemmanager" to "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity",
        "com.samsung.android.lool" to "com.samsung.android.sm.ui.battery.BatteryActivity"
    )
    for ((p, c) in l) {
        try { startActivity(Intent().setComponent(ComponentName(p, c))); return } catch (e: Exception) {}
    }
    startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
}

fun Context.setIcon(show: Boolean) {
    val cn = ComponentName(packageName, "com.est.nimit.Launcher")
    packageManager.setComponentEnabledSetting(
        cn,
        if (show) android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        else android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
        android.content.pm.PackageManager.DONT_KILL_APP
    )
}

fun Context.dp(v: Int) = (v * resources.displayMetrics.density).toInt()
fun Context.round(c: Int, r: Int) = android.graphics.drawable.GradientDrawable().apply { setColor(c); cornerRadius = dp(r).toFloat() }
fun Context.iconBtn(icon: String, label: String, f: () -> Unit) = android.widget.LinearLayout(this).apply {
    orientation = android.widget.LinearLayout.VERTICAL
    gravity = android.view.Gravity.CENTER
    setPadding(0, dp(4), 0, dp(4))
    addView(android.widget.ImageView(context).apply {
        setImageResource(resources.getIdentifier("ic_$icon", "drawable", context.packageName))
        setPadding(dp(11), dp(11), dp(11), dp(11))
        background = round(0x33FFFFFF, 23)
    }, android.widget.LinearLayout.LayoutParams(dp(46), dp(46)))
    addView(TextView(context).apply { text = label; textSize = 10f; gravity = android.view.Gravity.CENTER; setTextColor(-1) })
    setOnClickListener { f() }
}
