package com.est.nimit

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.FrameLayout
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

class ScanActivity : Activity(), LifecycleOwner {
    private val life = LifecycleRegistry(this)
    override val lifecycle: Lifecycle get() = life
    override fun onStart() { super.onStart(); life.currentState = Lifecycle.State.STARTED }
    override fun onResume() { super.onResume(); life.currentState = Lifecycle.State.RESUMED }
    override fun onPause() { life.currentState = Lifecycle.State.STARTED; super.onPause() }
    override fun onStop() { life.currentState = Lifecycle.State.CREATED; super.onStop() }
    override fun onDestroy() { life.currentState = Lifecycle.State.DESTROYED; super.onDestroy() }
    private val done = AtomicBoolean(false)
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        life.currentState = Lifecycle.State.CREATED
        val pv = PreviewView(this)
        setContentView(FrameLayout(this).apply { addView(pv) })
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.CAMERA), 1); return
        }
        start(pv)
    }

    override fun onRequestPermissionsResult(rc: Int, perms: Array<out String>, res: IntArray) {
        super.onRequestPermissionsResult(rc, perms, res)
        if (res.isNotEmpty() && res[0] == PackageManager.PERMISSION_GRANTED) start(findViewById<FrameLayout>(android.R.id.content).getChildAt(0) as PreviewView)
        else { toast("ต้องอนุญาตกล้อง"); finish() }
    }

    private fun start(pv: PreviewView) {
        val fut = ProcessCameraProvider.getInstance(this)
        fut.addListener({
            if (isFinishing || isDestroyed) return@addListener
            val pr = fut.get()
            val prev = androidx.camera.core.Preview.Builder().build().also { it.setSurfaceProvider(pv.surfaceProvider) }
            val an = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
            val scanner = BarcodeScanning.getClient()
            an.setAnalyzer(Executors.newSingleThreadExecutor()) { proxy: ImageProxy ->
                val mi = proxy.image
                if (mi != null && !done.get()) {
                    scanner.process(InputImage.fromMediaImage(mi, proxy.imageInfo.rotationDegrees))
                        .addOnSuccessListener { codes ->
                            val v = codes.firstOrNull()?.rawValue
                            if (v != null && done.compareAndSet(false, true)) {
                                setResult(RESULT_OK, Intent().putExtra("code", v.trim().uppercase()))
                                finish()
                            }
                        }
                        .addOnCompleteListener { proxy.close() }
                } else proxy.close()
            }
            pr.unbindAll()
            pr.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, prev, an)
        }, ContextCompat.getMainExecutor(this))
    }
}
