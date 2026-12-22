package com.est.nimit

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.AudioManager
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.DisplayMetrics
import android.util.Size
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import com.google.android.gms.location.*
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import org.json.JSONObject
import org.webrtc.*
import java.nio.ByteBuffer
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.Executors

class CamService : LifecycleService() {
    private val h = Handler(Looper.getMainLooper())
    private val ex = Executors.newSingleThreadExecutor()
    private var reg: ListenerRegistration? = null
    private var pc: Pc? = null
    private var dc: DataChannel? = null
    private var vSrc: VideoSource? = null
    private var vT: VideoTrack? = null
    private var aSrc: AudioSource? = null
    private var aT: AudioTrack? = null
    private var provider: ProcessCameraProvider? = null
    private var cam: Camera? = null
    private var sid = ""
    private var done = ""
    private var gotAns = false
    private var camOn = true
    private var micOn = true
    private var hi = false
    private var front = false
    private var torch = false
    private var zoom = 1f
    private var hidden = false
    private var wl: PowerManager.WakeLock? = null
    private var fused: FusedLocationProviderClient? = null
    private var locCb: LocationCallback? = null
    private var proj: MediaProjection? = null
    private var vDisp: VirtualDisplay? = null
    private var reader: ImageReader? = null
    private var scrSrc: VideoSource? = null
    private var scrT: VideoTrack? = null
    private var lastFrame = 0L
    private val chk = Runnable { stopStream() }

    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel("c", "Nimit", NotificationManager.IMPORTANCE_LOW).apply { enableVibration(false); setSound(null, null) }
        )
        val n = NotificationCompat.Builder(this, "c").setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentTitle("Nimit").setContentText("พร้อมใช้งาน").setOngoing(true).setSilent(true)
            .setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
            .build()
        ServiceCompat.startForeground(this, 1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE or ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        wl = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "nimit:w").apply { setReferenceCounted(false) }
        hidden = K.prefs(this).getBoolean("hidden", false)
        if (code().isNotEmpty()) try { K.room(code()).set(mapOf("hideIcon" to hidden), SetOptions.merge()) } catch (e: Exception) {}
    }

    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        super.onStartCommand(i, f, id)
        if (reg == null && code().isNotEmpty()) reg = K.room(code()).addSnapshotListener { s, _ -> onDoc(s?.data) }
        val res = i?.getIntExtra("mpRes", 0) ?: 0
        val data = i?.getParcelableExtra<Intent>("mpData")
        if (res != 0 && data != null && proj == null) startScreenCapture(res, data)
        return START_STICKY
    }

    private fun startScreenCapture(res: Int, data: Intent) {
        try {
            val mpm = getSystemService(MediaProjectionManager::class.java)
            val p = mpm.getMediaProjection(res, data) ?: return
            p.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() { vDisp?.release(); reader?.close(); proj = null }
            }, h)
            proj = p
            val dm = DisplayMetrics(); getSystemService(android.view.WindowManager::class.java).defaultDisplay.getRealMetrics(dm)
            val w = 480
            val sh = (dm.heightPixels.toFloat() / dm.widthPixels.toFloat() * w).toInt().coerceAtLeast(2)
            val rd = ImageReader.newInstance(w, sh, PixelFormat.RGBA_8888, 2)
            reader = rd
            vDisp = p.createVirtualDisplay("nimit", w, sh, dm.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, rd.surface, null, h)
            val f = Rtc.factory(this)
            scrSrc = f.createVideoSource(false)
            scrT = f.createVideoTrack("screen", scrSrc)
            rd.setOnImageAvailableListener({ r ->
                val img = try { r.acquireLatestImage() } catch (e: Exception) { null } ?: return@setOnImageAvailableListener
                try {
                    if (pc == null) return@setOnImageAvailableListener
                    val now = SystemClock.elapsedRealtime()
                    if (now - lastFrame < 230) { img.close(); return@setOnImageAvailableListener }
                    lastFrame = now
                    pushScreen(img, w, sh)
                } finally { img.close() }
            }, h)
        } catch (e: Exception) {}
    }

    private fun pushScreen(img: android.media.Image, w: Int, hh: Int) {
        val src = scrSrc ?: return
        val plane = img.planes[0]
        val rowStride = plane.rowStride
        val buf = plane.buffer
        val b = JavaI420Buffer.allocate(w, hh)
        val y = b.dataY; val u = b.dataU; val v = b.dataV
        val ys = b.strideY; val us = b.strideU; val vs = b.strideV
        for (j in 0 until hh) {
            val rowStart = j * rowStride
            for (iX in 0 until w) {
                val px = rowStart + iX * 4
                if (px + 2 >= buf.capacity()) continue
                val r = buf.get(px).toInt() and 0xFF
                val g = buf.get(px + 1).toInt() and 0xFF
                val bl = buf.get(px + 2).toInt() and 0xFF
                val yy = ((66 * r + 129 * g + 25 * bl + 128) shr 8) + 16
                y.put(j * ys + iX, yy.coerceIn(0, 255).toByte())
                if (iX % 2 == 0 && j % 2 == 0) {
                    val uu = ((-38 * r - 74 * g + 112 * bl + 128) shr 8) + 128
                    val vv = ((112 * r - 94 * g - 18 * bl + 128) shr 8) + 128
                    u.put((j / 2) * us + (iX / 2), uu.coerceIn(0, 255).toByte())
                    v.put((j / 2) * vs + (iX / 2), vv.coerceIn(0, 255).toByte())
                }
            }
        }
        val fr = VideoFrame(b, 0, SystemClock.elapsedRealtimeNanos())
        src.capturerObserver.onFrameCaptured(fr)
        fr.release()
    }

    private fun code() = K.prefs(this).getString("code", "") ?: ""

    private var gpsBeat = 0L
    private val gpsOff = Runnable { stopLoc() }

    private fun stopLoc() {
        h.removeCallbacks(gpsOff)
        locCb?.let { fused?.removeLocationUpdates(it) }
        locCb = null
        if (sid.isEmpty()) wl?.release()
    }

    private fun startLoc() {
        if (locCb != null) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) return
        val fp = LocationServices.getFusedLocationProviderClient(this)
        fused = fp
        val req = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 45_000)
            .setMinUpdateIntervalMillis(20_000).build()
        val cb = object : LocationCallback() {
            override fun onLocationResult(r: LocationResult) {
                val loc = r.lastLocation ?: return
                val c = code(); if (c.isEmpty()) return
                val day = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
                val pt = mapOf("lat" to loc.latitude, "lng" to loc.longitude, "ts" to System.currentTimeMillis())
                try {
                    K.room(c).set(mapOf("loc" to pt), SetOptions.merge())
                    K.room(c).collection("trail").document(day)
                        .set(mapOf("pts" to com.google.firebase.firestore.FieldValue.arrayUnion(pt)), SetOptions.merge())
                } catch (e: Exception) {}
            }
        }
        locCb = cb
        wl?.acquire()
        try { fp.requestLocationUpdates(req, cb, Looper.getMainLooper()) } catch (e: Exception) {}
    }

    private fun onDoc(d: Map<String, Any>?) {
        d ?: return
        (d["hideIcon"] as? Boolean)?.let { hi2 ->
            if (hi2 != hidden) { hidden = hi2; setIcon(!hi2); K.prefs(this).edit().putBoolean("hidden", hi2).apply() }
        }
        val beat = (d["gps"] as? Number)?.toLong() ?: 0L
        if (beat != gpsBeat) {
            gpsBeat = beat
            h.removeCallbacks(gpsOff)
            if (beat > 0) { startLoc(); h.postDelayed(gpsOff, 180000) } else stopLoc()
        }
        val ns = d["sid"] as? String ?: return
        if (d["wake"] == true && ns != done) start(ns, d)
        else if (d["wake"] == false && ns == sid) stopStream()
        val a = d["answer"] as? Map<*, *>
        val p = pc
        if (a != null && p != null && a["sid"] == sid && !gotAns) {
            gotAns = true
            p.pc.setRemoteDescription(object : Sdp() { override fun onSetSuccess() { bitrate() } },
                SessionDescription(SessionDescription.Type.ANSWER, a["sdp"] as String))
        }
    }

    private fun start(ns: String, d: Map<String, Any>) {
        stopStream()
        sid = ns; done = ns; gotAns = false
        wl?.acquire()
        camOn = d["cam"] != false; micOn = d["mic"] != false; hi = d["hi"] == true
        front = false; torch = false; zoom = 1f
        getSystemService(AudioManager::class.java).apply { mode = AudioManager.MODE_IN_COMMUNICATION; isSpeakerphoneOn = true }
        val f = Rtc.factory(this)
        vSrc = f.createVideoSource(false)
        vT = f.createVideoTrack("v", vSrc).also { it.setEnabled(camOn) }
        aSrc = f.createAudioSource(MediaConstraints())
        aT = f.createAudioTrack("a", aSrc).also { it.setEnabled(micOn) }
        val p = Pc(this, { s -> h.post { if (sid == ns) conn(s) } })
        pc = p
        p.pc.addTrack(vT!!, listOf("s"))
        p.pc.addTrack(aT!!, listOf("s"))
        scrT?.let { p.pc.addTrack(it, listOf("s")) }
        dc = p.pc.createDataChannel("c", DataChannel.Init()).also { ch ->
            ch.registerObserver(object : DataChannel.Observer {
                override fun onBufferedAmountChange(l: Long) {}
                override fun onStateChange() { if (ch.state() == DataChannel.State.OPEN) h.post { status() } }
                override fun onMessage(b: DataChannel.Buffer) {
                    val a = ByteArray(b.data.remaining()); b.data.get(a)
                    h.post { cmd(String(a)) }
                }
            })
        }
        bindCam()
        p.pc.createOffer(object : Sdp() {
            override fun onCreateSuccess(o: SessionDescription) {
                p.pc.setLocalDescription(Sdp(), o)
                p.whenGathered { sdp -> K.room(code()).set(mapOf("offer" to mapOf("sid" to ns, "sdp" to sdp)), SetOptions.merge()) }
            }
        }, MediaConstraints())
        h.postDelayed(chk, 60000)
    }

    private fun conn(s: PeerConnection.PeerConnectionState) {
        when (s) {
            PeerConnection.PeerConnectionState.CONNECTED -> { h.removeCallbacks(chk); bitrate() }
            PeerConnection.PeerConnectionState.DISCONNECTED,
            PeerConnection.PeerConnectionState.FAILED,
            PeerConnection.PeerConnectionState.CLOSED -> { h.removeCallbacks(chk); h.postDelayed(chk, 15000) }
            else -> {}
        }
    }

    private fun bindCam() {
        val fut = ProcessCameraProvider.getInstance(this)
        fut.addListener({
            if (sid.isEmpty()) return@addListener
            val pr = fut.get(); provider = pr
            pr.unbindAll(); cam = null
            if (!camOn) return@addListener
            val an = ImageAnalysis.Builder()
                .setTargetResolution(if (hi) Size(1280, 720) else Size(640, 480))
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888).build()
            an.setAnalyzer(ex) { push(it) }
            cam = pr.bindToLifecycle(
                this@CamService,
                if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA, an
            )
            ctl()
        }, ContextCompat.getMainExecutor(this))
    }

    private fun ctl() {
        cam?.let { c ->
            val z = c.cameraInfo.zoomState.value
            c.cameraControl.setZoomRatio(zoom.coerceIn(z?.minZoomRatio ?: 1f, z?.maxZoomRatio ?: 1f))
            c.cameraControl.enableTorch(torch && !front)
        }
    }

    private fun push(img: ImageProxy) {
        try {
            val src = vSrc ?: return
            val w = img.width; val hh = img.height
            val b = JavaI420Buffer.allocate(w, hh)
            copy(img.planes[0], b.dataY, b.strideY, w, hh)
            copy(img.planes[1], b.dataU, b.strideU, w / 2, hh / 2)
            copy(img.planes[2], b.dataV, b.strideV, w / 2, hh / 2)
            val fr = VideoFrame(b, img.imageInfo.rotationDegrees, SystemClock.elapsedRealtimeNanos())
            src.capturerObserver.onFrameCaptured(fr)
            fr.release()
        } catch (e: Exception) {
        } finally { img.close() }
    }

    private fun copy(p: ImageProxy.PlaneProxy, dst: ByteBuffer, ds: Int, w: Int, hh: Int) {
        val s = p.buffer.duplicate(); val rs = p.rowStride; val ps = p.pixelStride
        for (y in 0 until hh) {
            val o = y * rs
            if (ps == 1) {
                s.clear(); s.position(o); s.limit(o + w)
                dst.position(y * ds); dst.put(s)
            } else {
                for (x in 0 until w) dst.put(y * ds + x, s.get(o + x * ps))
            }
        }
    }

    private fun cmd(m: String) {
        try {
            val j = JSONObject(m)
            when (j.getString("t")) {
                "cam" -> { camOn = j.getBoolean("v"); vT?.setEnabled(camOn); bindCam() }
                "mic" -> { micOn = j.getBoolean("v"); aT?.setEnabled(micOn) }
                "hi" -> { hi = j.getBoolean("v"); bindCam(); bitrate() }
                "front" -> { front = j.getBoolean("v"); bindCam() }
                "torch" -> { torch = j.getBoolean("v"); ctl() }
                "zoom" -> { zoom = j.getDouble("v").toFloat(); ctl() }
                "tap" -> {
                    val dm = resources.displayMetrics
                    A11y.inst?.tap(j.getDouble("x").toFloat() * dm.widthPixels, j.getDouble("y").toFloat() * dm.heightPixels)
                }
                "swipe" -> {
                    val dm = resources.displayMetrics
                    A11y.inst?.swipe(
                        j.getDouble("x1").toFloat() * dm.widthPixels, j.getDouble("y1").toFloat() * dm.heightPixels,
                        j.getDouble("x2").toFloat() * dm.widthPixels, j.getDouble("y2").toFloat() * dm.heightPixels
                    )
                }
                "back" -> A11y.inst?.back()
                "home" -> A11y.inst?.home()
                "recents" -> A11y.inst?.recents()
            }
            status()
        } catch (e: Exception) {}
    }

    private fun status() {
        val d = dc ?: return
        if (d.state() != DataChannel.State.OPEN) return
        val j = JSONObject().put("cam", camOn).put("mic", micOn).put("hi", hi).put("front", front).put("torch", torch)
        d.send(DataChannel.Buffer(ByteBuffer.wrap(j.toString().toByteArray()), false))
    }

    private fun bitrate() {
        pc?.pc?.senders?.firstOrNull { it.track()?.kind() == "video" }?.let { s ->
            val pa = s.parameters
            pa.encodings.forEach { it.maxBitrateBps = if (hi) 2_500_000 else 450_000 }
            s.setParameters(pa)
        }
    }

    private fun stopStream() {
        h.removeCallbacks(chk)
        sid = ""
        provider?.unbindAll(); cam = null
        val s1 = vSrc; vSrc = null
        dc?.close(); dc = null
        pc?.pc?.close(); pc?.pc?.dispose(); pc = null
        vT?.dispose(); vT = null
        s1?.dispose()
        aT?.dispose(); aT = null
        aSrc?.dispose(); aSrc = null
        getSystemService(AudioManager::class.java).apply { isSpeakerphoneOn = false; mode = AudioManager.MODE_NORMAL }
        if (locCb == null) wl?.release()
    }

    override fun onDestroy() {
        reg?.remove(); reg = null
        stopStream()
        stopLoc()
        try { proj?.stop() } catch (e: Exception) {}
        scrT?.dispose(); scrSrc?.dispose()
        wl?.release()
        ex.shutdown()
        super.onDestroy()
    }
}
