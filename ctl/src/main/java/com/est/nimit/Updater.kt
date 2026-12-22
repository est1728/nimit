package com.est.nimit

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

object Updater {
    private const val MATCH = "nimit-ctl"
    fun check(a: Activity, manual: Boolean = false) {
        Thread {
            try {
                val c = URL("https://api.github.com/repos/${K.REPO}/releases/latest").openConnection() as HttpURLConnection
                c.connectTimeout = 8000; c.readTimeout = 8000
                val j = JSONObject(c.inputStream.bufferedReader().readText())
                val v = j.getString("tag_name").trim('v', 'V').toInt()
                if (v <= BuildConfig.VERSION_CODE) {
                    if (manual) a.runOnUiThread { a.toast("เป็นรุ่นล่าสุดแล้ว") }
                    return@Thread
                }
                val arr = j.getJSONArray("assets")
                var url = ""
                for (i in 0 until arr.length()) {
                    val u = arr.getJSONObject(i).getString("browser_download_url")
                    if (u.contains(MATCH) && u.endsWith(".apk")) url = u
                }
                if (url.isEmpty()) return@Thread
                a.runOnUiThread {
                    AlertDialog.Builder(a).setTitle("มีรุ่นใหม่ v$v").setMessage("อัปเดตเลยไหม")
                        .setPositiveButton("อัปเดต") { _, _ -> install(a, url) }
                        .setNegativeButton("ไว้ก่อน", null).show()
                }
            } catch (e: Exception) {
                if (manual) a.runOnUiThread { a.toast("ตรวจอัปเดตไม่ได้") }
            }
        }.start()
    }

    private fun install(a: Activity, url: String) {
        if (!a.packageManager.canRequestPackageInstalls()) {
            a.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${a.packageName}")))
            a.toast("อนุญาตแล้วกดอัปเดตอีกครั้ง")
            return
        }
        a.toast("กำลังโหลด…")
        Thread {
            try {
                val f = File(a.cacheDir, "u.apk")
                URL(url).openStream().use { i -> f.outputStream().use { o -> i.copyTo(o) } }
                a.runOnUiThread {
                    a.startActivity(
                        Intent(Intent.ACTION_VIEW)
                            .setDataAndType(FileProvider.getUriForFile(a, "${a.packageName}.fp", f), "application/vnd.android.package-archive")
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    )
                }
            } catch (e: Exception) {
                a.runOnUiThread { a.toast("โหลดไม่สำเร็จ") }
            }
        }.start()
    }
}
