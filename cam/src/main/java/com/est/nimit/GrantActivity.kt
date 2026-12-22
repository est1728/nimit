package com.est.nimit

import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle

class GrantActivity : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val mpm = getSystemService(MediaProjectionManager::class.java)
        startActivityForResult(mpm.createScreenCaptureIntent(), 9)
    }
    override fun onActivityResult(rc: Int, res: Int, data: Intent?) {
        super.onActivityResult(rc, res, data)
        if (data != null) {
            startService(Intent(this, CamService::class.java).putExtra("mpRes", res).putExtra("mpData", data))
        } else toast("ไม่ได้อนุญาต")
        finish()
    }
}
