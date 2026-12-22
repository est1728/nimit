package com.est.nimit

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.text.InputType
import android.view.View
import android.view.WindowManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView

class MainActivity : Activity() {
    private val p get() = K.prefs(this)
    private var t = 0L

    private fun page(vararg v: View) {
        setContentView(ScrollView(this).apply {
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(32, 96, 32, 32)
                v.forEach { addView(it) }
            })
        })
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        if ((p.getString("ctlpw", "") ?: "").isEmpty()) setpw() else lock()
    }

    override fun onStop() { super.onStop(); t = SystemClock.elapsedRealtime() }
    override fun onStart() {
        super.onStart()
        if ((p.getString("ctlpw", "") ?: "").isNotEmpty() && t > 0 && SystemClock.elapsedRealtime() - t > 30_000) lock()
    }

    private fun setpw() {
        val e1 = EditText(this).apply { hint = "ตั้งรหัสเข้าแอพ Nimit"; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD }
        val e2 = EditText(this).apply { hint = "ยืนยันรหัส"; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD }
        page(tv("Nimit", 24f), e1, e2, btn("ตั้งรหัส") {
            val a = e1.text.toString(); val bb = e2.text.toString()
            if (a.length < 4) toast("สั้นไป อย่างน้อย 4 ตัว")
            else if (a != bb) toast("รหัสไม่ตรงกัน")
            else { p.edit().putString("ctlpw", a).apply(); openList() }
        })
    }

    private fun lock() {
        val e = EditText(this).apply { hint = "รหัส"; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD }
        page(tv("Nimit", 24f), e, btn("เข้า") {
            if (e.text.toString() == p.getString("ctlpw", "")) openList() else toast("รหัสผิด")
        })
    }

    private fun openList() { startActivity(Intent(this, DeviceListActivity::class.java)) }
}
