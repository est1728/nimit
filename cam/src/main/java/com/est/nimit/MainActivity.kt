package com.est.nimit

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.graphics.Bitmap
import android.graphics.Color
import android.text.InputType
import android.view.View
import android.view.accessibility.AccessibilityManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.core.content.ContextCompat
import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter

class MainActivity : Activity() {
    private val p get() = K.prefs(this)
    private var t = 0L

    private fun page(vararg v: View) {
        setContentView(ScrollView(this).apply {
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(32, 64, 32, 32)
                v.forEach { addView(it) }
            })
        })
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        if ((p.getString("code", "") ?: "").isEmpty()) setup() else lock()
    }

    override fun onStop() { super.onStop(); t = SystemClock.elapsedRealtime() }
    override fun onStart() {
        super.onStart()
        if ((p.getString("code", "") ?: "").isNotEmpty() && t > 0 && SystemClock.elapsedRealtime() - t > 30_000) lock()
    }

    private fun setup() {
        val e1 = EditText(this).apply { hint = "ตั้งรหัส (อย่างน้อย 4 ตัว)"; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD }
        val e2 = EditText(this).apply { hint = "ยืนยันรหัส"; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD }
        page(tv("Nimit", 24f), e1, e2, btn("ตั้งรหัส") {
            val a = e1.text.toString(); val bb = e2.text.toString()
            if (a.length < 4) toast("สั้นไป อย่างน้อย 4 ตัว")
            else if (a != bb) toast("รหัสไม่ตรงกัน")
            else { p.edit().putString("code", a).apply(); panel() }
        })
    }

    private fun lock() {
        val e = EditText(this).apply { hint = "รหัส"; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD }
        page(tv("Nimit", 24f), e, btn("เข้า") {
            if (e.text.toString() == p.getString("code", "")) { setIcon(true); clearRemoteHide(); panel() }
            else toast("รหัสผิด")
        })
    }

    private fun clearRemoteHide() {
        val c = p.getString("code", "") ?: ""
        if (c.isNotEmpty()) try { K.room(c).update("hideIcon", false) } catch (e: Exception) {}
    }

    private fun qr(text: String): Bitmap {
        val size = 500
        val bits = MultiFormatWriter().encode(text, BarcodeFormat.QR_CODE, size, size)
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.RGB_565)
        for (x in 0 until size) for (y in 0 until size) bmp.setPixel(x, y, if (bits.get(x, y)) Color.BLACK else Color.WHITE)
        return bmp
    }

    private fun a11yOn(): Boolean {
        val en = (getSystemService(ACCESSIBILITY_SERVICE) as AccessibilityManager).getEnabledAccessibilityServiceList(0)
        return en.any { it.id.contains(packageName) }
    }

    private fun panel() {
        val svc = Intent(this, CamService::class.java)
        val img = ImageView(this).apply { setImageBitmap(qr(p.getString("code", "") ?: "")) }
        page(
            tv("Nimit — พร้อมใช้งาน", 20f),
            img,
            tv("ให้เครื่องควบคุมสแกน QR นี้ หรือพิมพ์: ${p.getString("code", "")}", 13f),
            btn("1) เริ่มใช้งาน (ขอสิทธิ์)") {
                requestPermissions(arrayOf(
                    Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO,
                    Manifest.permission.POST_NOTIFICATIONS,
                    Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION
                ), 1)
            },
            btn("2) ไม่จำกัดแบต") { noKill() },
            btn("3) เริ่มอัตโนมัติ / ตั้งค่าแอพ") { oemSettings() },
            btn("4) อนุญาตตำแหน่งตลอดเวลา") {
                if (Build.VERSION.SDK_INT >= 29) requestPermissions(arrayOf(Manifest.permission.ACCESS_BACKGROUND_LOCATION), 2)
            },
            btn("5) อนุญาตแชร์จอ (ควบคุมจอระยะไกล)") { startActivity(Intent(this, GrantActivity::class.java)) },
            btn("6) เปิดบริการควบคุมจอ (Accessibility)") {
                if (a11yOn()) toast("เปิดอยู่แล้ว") else startActivity(Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS))
            },
            btn("ปักหมุดแอพ") { startLockTask() },
            btn("ตรวจอัปเดต") { Updater.check(this, true) },
            btn("ล็อกแอพ") { lock() },
            btn("หยุดบริการ") { stopService(svc) },
            btn("รีเซ็ตเครื่องนี้") { stopService(svc); p.edit().clear().apply(); recreate() }
        )
        Updater.check(this)
    }

    override fun onRequestPermissionsResult(rc: Int, perms: Array<out String>, res: IntArray) {
        super.onRequestPermissionsResult(rc, perms, res)
        if (rc == 1) {
            if (res.isNotEmpty() && res[0] == PackageManager.PERMISSION_GRANTED &&
                res.size > 1 && res[1] == PackageManager.PERMISSION_GRANTED) {
                ContextCompat.startForegroundService(this, Intent(this, CamService::class.java))
                toast("เริ่มบริการแล้ว")
            } else toast("ต้องอนุญาตกล้องและไมค์")
        } else if (rc == 2) {
            toast(if (res.isNotEmpty() && res[0] == PackageManager.PERMISSION_GRANTED) "เปิดตำแหน่งตลอดเวลาแล้ว" else "ไม่ได้อนุญาต")
        }
    }
}
