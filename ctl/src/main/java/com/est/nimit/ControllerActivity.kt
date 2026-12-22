package com.est.nimit

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import org.json.JSONObject
import org.webrtc.*
import java.nio.ByteBuffer
import java.util.UUID
import kotlin.math.abs

class ControllerActivity : Activity() {
    private lateinit var vr: SurfaceViewRenderer
    private lateinit var st: TextView
    private val bs = HashMap<String, Button>()
    private val h = Handler(Looper.getMainLooper())
    private var pc: Pc? = null
    private var dc: DataChannel? = null
    private var reg: ListenerRegistration? = null
    private var aSrc: AudioSource? = null
    private var aT: AudioTrack? = null
    private var vT: VideoTrack? = null
    private var scrT: VideoTrack? = null
    private var rec: Recorder? = null
    private var sid = ""
    private var on = false
    private var up = false
    private var cam = true
    private var mic = false
    private var hi = false
    private var front = false
    private var torch = false
    private var talk = false
    private var hideIcon = false
    private var screenMode = false
    private var zoom = 1f
    private val sink = VideoSink { rec?.onFrame(it) }
    private val code get() = intent.getStringExtra("code") ?: ""
    private val devName get() = intent.getStringExtra("name") ?: "อุปกรณ์"

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1)
        if (code.isEmpty()) { finish(); return }
        ui()
        Updater.check(this)
    }

    private fun ui() {
        vr = SurfaceViewRenderer(this).apply {
            init(Rtc.eglBase.eglBaseContext, null)
            setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FIT)
        }
        st = tv(devName, 14f).apply { setTextColor(Color.WHITE); setBackgroundColor(0x88000000.toInt()) }
        val sg = ScaleGestureDetector(this, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(d: ScaleGestureDetector): Boolean {
                if (screenMode) return true
                val z = (zoom * d.scaleFactor).coerceIn(1f, 10f)
                if (abs(z - zoom) > 0.05f) { zoom = z; send("zoom", zoom.toDouble()) }
                return true
            }
        })
        vr.setOnTouchListener { view, e ->
            sg.onTouchEvent(e)
            if (screenMode && e.action == MotionEvent.ACTION_UP) {
                send("tap", mapOf("x" to e.x / view.width, "y" to e.y / view.height))
            }
            true
        }
        fun row(vararg ks: String) = LinearLayout(this).apply {
            ks.forEach { k ->
                addView(Button(this@ControllerActivity).apply {
                    textSize = 10f; setOnClickListener { click(k) }; bs[k] = this
                }, LinearLayout.LayoutParams(0, -2, 1f))
            }
        }
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(st)
            addView(row("conn", "cam", "mic", "hi"))
            addView(row("front", "torch", "talk", "screen"))
            addView(row("back", "home", "hide", "files", "map"))
        }
        setContentView(FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            addView(vr, FrameLayout.LayoutParams(-1, -1))
            addView(bar, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
        })
        refresh()
    }

    private fun refresh() {
        fun t(k: String, s: String) { bs[k]?.text = s }
        t("conn", if (on) "ตัด" else "เชื่อมต่อ")
        t("cam", if (cam) "กล้อง:เปิด" else "กล้อง:ปิด")
        t("mic", if (mic) "เสียง:เปิด" else "เสียง:ปิด")
        t("hi", if (hi) "ชัด" else "ประหยัด")
        t("front", if (front) "หน้า" else "หลัง")
        t("torch", if (torch) "ไฟฉาย:เปิด" else "ไฟฉาย:ปิด")
        t("talk", if (talk) "พูด:เปิด" else "พูด:ปิด")
        t("screen", if (screenMode) "ดู:จอ" else "ดู:กล้อง")
        t("back", "⬅ย้อนกลับ"); t("home", "⌂โฮม")
        t("hide", if (hideIcon) "ไอคอน:ซ่อนอยู่" else "ซ่อนไอคอนกล้อง")
        t("files", "ไฟล์บันทึก"); t("map", "แผนที่")
    }

    private fun click(k: String) {
        when (k) {
            "conn" -> if (on) disconnect(true) else connect()
            "cam" -> { cam = !cam; send("cam", cam) }
            "mic" -> { mic = !mic; send("mic", mic) }
            "hi" -> { hi = !hi; send("hi", hi) }
            "front" -> { front = !front; send("front", front) }
            "torch" -> { torch = !torch; send("torch", torch) }
            "talk" -> { talk = !talk; aT?.setEnabled(talk) }
            "screen" -> { screenMode = !screenMode; swapView() }
            "back" -> send("back", true)
            "home" -> send("home", true)
            "hide" -> {
                hideIcon = !hideIcon
                try { K.room(code).set(mapOf("hideIcon" to hideIcon), SetOptions.merge()) } catch (e: Exception) {}
            }
            "files" -> startActivity(Intent(this, ClipsActivity::class.java))
            "map" -> startActivity(Intent(this, MapActivity::class.java).putExtra("code", code))
        }
        refresh()
    }

    private fun swapView() {
        val src = if (screenMode) scrT else vT
        vT?.removeSink(vr); scrT?.removeSink(vr)
        src?.addSink(vr)
    }

    private fun send(t: String, v: Any) {
        val d = dc ?: return
        if (d.state() != DataChannel.State.OPEN) return
        d.send(DataChannel.Buffer(ByteBuffer.wrap(JSONObject().put("t", t).put("v", v).toString().toByteArray()), false))
    }

    private fun send(t: String, v: Map<String, Any>) {
        val d = dc ?: return
        if (d.state() != DataChannel.State.OPEN) return
        val j = JSONObject().put("t", t)
        for ((k, vv) in v) j.put(k, vv)
        d.send(DataChannel.Buffer(ByteBuffer.wrap(j.toString().toByteArray()), false))
    }

    private fun connect() {
        val me = UUID.randomUUID().toString().take(8)
        sid = me; on = true; up = false; zoom = 1f; talk = false; mic = false
        st.text = "กำลังปลุกเครื่องกล้อง…"
        getSystemService(AudioManager::class.java).apply { mode = AudioManager.MODE_IN_COMMUNICATION; isSpeakerphoneOn = true }
        val f = Rtc.factory(this)
        aSrc = f.createAudioSource(MediaConstraints())
        aT = f.createAudioTrack("t", aSrc).also { it.setEnabled(false) }
        val p = Pc(this,
            { s -> h.post { if (sid == me) conn(s) } },
            { t ->
                if (t is VideoTrack) h.post {
                    if (sid == me) {
                        if (t.id() == "screen") { scrT = t; if (screenMode) t.addSink(vr) }
                        else { vT = t; if (!screenMode) t.addSink(vr); rec = Recorder(this); t.addSink(sink) }
                    }
                }
            },
            { d ->
                dc = d
                d.registerObserver(object : DataChannel.Observer {
                    override fun onBufferedAmountChange(l: Long) {}
                    override fun onStateChange() {}
                    override fun onMessage(b: DataChannel.Buffer) {
                        val a = ByteArray(b.data.remaining()); b.data.get(a)
                        h.post { status(String(a)) }
                    }
                })
            })
        pc = p
        val room = K.room(code)
        var got = false
        reg = room.addSnapshotListener { s, _ ->
            val o = s?.get("offer") as? Map<*, *>
            if (o != null && o["sid"] == me && !got) {
                got = true
                p.pc.setRemoteDescription(object : Sdp() {
                    override fun onSetSuccess() {
                        p.pc.addTrack(aT!!, listOf("s"))
                        p.pc.createAnswer(object : Sdp() {
                            override fun onCreateSuccess(d: SessionDescription) {
                                p.pc.setLocalDescription(Sdp(), d)
                                p.whenGathered { sdp -> room.set(mapOf("answer" to mapOf("sid" to me, "sdp" to sdp)), SetOptions.merge()) }
                            }
                        }, MediaConstraints())
                    }
                }, SessionDescription(SessionDescription.Type.OFFER, o["sdp"] as String))
            }
        }
        room.set(mapOf("sid" to me, "wake" to true, "cam" to cam, "mic" to mic, "hi" to hi, "ts" to FieldValue.serverTimestamp()), SetOptions.merge())
        h.postDelayed({ if (sid == me && !up) { st.text = "กล้องไม่ตอบ"; disconnect(true) } }, 45000)
        refresh()
    }

    private fun conn(s: PeerConnection.PeerConnectionState) {
        when (s) {
            PeerConnection.PeerConnectionState.CONNECTED -> { up = true; st.text = "$devName — เชื่อมต่อสำเร็จ ● บันทึก" }
            PeerConnection.PeerConnectionState.DISCONNECTED -> st.text = "สัญญาณไม่ดี…"
            PeerConnection.PeerConnectionState.FAILED -> { disconnect(true); st.text = "สัญญาณหลุด" }
            else -> {}
        }
    }

    private fun status(m: String) {
        try {
            val j = JSONObject(m)
            cam = j.getBoolean("cam"); mic = j.getBoolean("mic"); hi = j.getBoolean("hi")
            front = j.getBoolean("front"); torch = j.getBoolean("torch")
            refresh()
        } catch (e: Exception) {}
    }

    private fun disconnect(tell: Boolean) {
        if (tell && on) try { K.room(code).update("wake", false) } catch (e: Exception) {}
        on = false; sid = ""
        reg?.remove(); reg = null
        vT?.removeSink(vr); vT?.removeSink(sink); scrT?.removeSink(vr); vT = null; scrT = null
        rec?.close(); rec = null
        dc?.close(); dc = null
        pc?.pc?.close(); pc?.pc?.dispose(); pc = null
        aT?.dispose(); aT = null
        aSrc?.dispose(); aSrc = null
        vr.clearImage()
        getSystemService(AudioManager::class.java).apply { isSpeakerphoneOn = false; mode = AudioManager.MODE_NORMAL }
        st.text = devName
        refresh()
    }

    override fun onStop() {
        if (::vr.isInitialized && on) disconnect(true)
        super.onStop()
    }

    override fun onDestroy() {
        if (::vr.isInitialized) { disconnect(true); vr.release() }
        super.onDestroy()
    }
}
