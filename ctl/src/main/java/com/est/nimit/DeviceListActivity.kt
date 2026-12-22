package com.est.nimit

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView

class DeviceListActivity : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        render()
    }
    override fun onResume() { super.onResume(); render() }

    private fun render() {
        val rows = ArrayList<View>()
        rows.add(tv("Nimit — อุปกรณ์ของเรา", 22f))
        val devs = Devices.list(this)
        if (devs.isEmpty()) rows.add(tv("ยังไม่มีอุปกรณ์ กด + เพิ่มอุปกรณ์ด้านล่าง", 14f))
        for (d in devs) {
            rows.add(LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                addView(btn(d.name) { startActivity(Intent(this@DeviceListActivity, ControllerActivity::class.java).putExtra("code", d.code).putExtra("name", d.name)) },
                    LinearLayout.LayoutParams(0, -2, 1f))
                addView(btn("ลบ") { Devices.remove(this@DeviceListActivity, d.code); render() })
            })
        }
        rows.add(btn("+ เพิ่มอุปกรณ์") { startActivity(Intent(this, AddDeviceActivity::class.java)) })
        setContentView(ScrollView(this).apply {
            addView(LinearLayout(this@DeviceListActivity).apply {
                orientation = LinearLayout.VERTICAL; setPadding(32, 96, 32, 32)
                rows.forEach { addView(it) }
            })
        })
    }
}
