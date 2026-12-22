package com.est.nimit

import android.app.Activity
import android.net.Uri
import android.os.Bundle
import android.widget.MediaController
import android.widget.VideoView
import android.widget.FrameLayout

class PlayerActivity : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val path = intent.getStringExtra("path") ?: return finish()
        val vv = VideoView(this)
        setContentView(FrameLayout(this).apply { addView(vv, FrameLayout.LayoutParams(-1, -1)) })
        vv.setMediaController(MediaController(this).also { it.setAnchorView(vv) })
        vv.setVideoURI(Uri.fromFile(java.io.File(path)))
        vv.setOnPreparedListener { it.start() }
    }
}
