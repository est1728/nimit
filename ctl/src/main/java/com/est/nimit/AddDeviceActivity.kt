package com.est.nimit

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView

class AddDeviceActivity : Activity() {
    private lateinit var codeField: EditText
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val name = EditText(this).apply { hint = "ตั้งชื่ออุปกรณ์ (เช่น หลังบ้าน)" }
        codeField = EditText(this).apply { hint = "รหัสจากเครื่องกล้อง" }
        setContentView(ScrollView(this).apply {
            addView(LinearLayout(this@AddDeviceActivity).apply {
                orientation = LinearLayout.VERTICAL; setPadding(32, 96, 32, 32)
                addView(tv("เพิ่มอุปกรณ์", 20f))
                addView(name)
                addView(codeField)
                addView(btn("สแกน QR") { startActivityForResult(Intent(this@AddDeviceActivity, ScanActivity::class.java), 7) })
                addView(btn("บันทึก") {
                    val c = codeField.text.toString().trim().uppercase()
                    val n = name.text.toString().trim().ifEmpty { "อุปกรณ์" }
                    if (c.length < 4) toast("ใส่รหัสก่อน") else { Devices.add(this@AddDeviceActivity, Device(n, c)); finish() }
                })
            })
        })
    }

    override fun onActivityResult(rc: Int, res: Int, data: Intent?) {
        super.onActivityResult(rc, res, data)
        if (rc == 7) data?.getStringExtra("code")?.let { codeField.setText(it) }
    }
}
