package com.est.nimit

import android.app.Activity
import android.content.ContentValues
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.widget.LinearLayout
import android.widget.ScrollView
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

class ClipsActivity : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        render()
    }

    private fun render() {
        val dir = File(filesDir, "clips")
        val files = dir.listFiles()?.sortedByDescending { it.lastModified() } ?: emptyList()
        val rows = ArrayList<android.view.View>()
        rows.add(tv("วิดีโอที่บันทึกไว้ (${files.size} ไฟล์)", 20f))
        if (files.isEmpty()) rows.add(tv("ยังไม่มีไฟล์", 14f))
        for (f in files) {
            val label = SimpleDateFormat("dd MMM HH:mm", Locale("th")).format(Date(f.lastModified())) + "  (${f.length() / 1_000_000}MB)"
            rows.add(LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                addView(btn(label) { startActivity(Intent(this@ClipsActivity, PlayerActivity::class.java).putExtra("path", f.absolutePath)) },
                    LinearLayout.LayoutParams(0, -2, 1f))
                addView(btn("ส่งออก") { export(f) })
                addView(btn("ลบ") { f.delete(); render() })
            })
        }
        setContentView(ScrollView(this).apply {
            addView(LinearLayout(this@ClipsActivity).apply {
                orientation = LinearLayout.VERTICAL; setPadding(32, 64, 32, 32)
                rows.forEach { addView(it) }
            })
        })
    }

    private fun export(f: File) {
        try {
            val v = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, f.name)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/Nimit")
            }
            val uri = contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, v)
            if (uri == null) { toast("ส่งออกไม่สำเร็จ"); return }
            contentResolver.openOutputStream(uri)?.use { o -> f.inputStream().use { i -> i.copyTo(o) } }
            toast("ส่งออกไปที่คลังภาพ > Nimit แล้ว")
        } catch (e: Exception) { toast("ส่งออกไม่สำเร็จ") }
    }
}
