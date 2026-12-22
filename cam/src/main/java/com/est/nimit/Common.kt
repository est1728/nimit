package com.est.nimit

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.google.firebase.firestore.FirebaseFirestore
import org.webrtc.*
import org.webrtc.audio.JavaAudioDeviceModule
import java.util.concurrent.atomic.AtomicBoolean

object K {
    const val REPO = "est1728/nimit"
    fun prefs(c: Context) = c.getSharedPreferences("p", 0)
    fun room(code: String) = FirebaseFirestore.getInstance().collection("rooms").document(code)
}

object Rtc {
    val eglBase: EglBase by lazy { EglBase.create() }
    private var f: PeerConnectionFactory? = null

    @Synchronized
    fun factory(c: Context): PeerConnectionFactory {
        f?.let { return it }
        val app = c.applicationContext
        PeerConnectionFactory.initialize(PeerConnectionFactory.InitializationOptions.builder(app).createInitializationOptions())
        val adm = JavaAudioDeviceModule.builder(app)
            .setUseHardwareAcousticEchoCanceler(true).setUseHardwareNoiseSuppressor(true).createAudioDeviceModule()
        return PeerConnectionFactory.builder()
            .setAudioDeviceModule(adm)
            .setVideoEncoderFactory(DefaultVideoEncoderFactory(eglBase.eglBaseContext, true, true))
            .setVideoDecoderFactory(DefaultVideoDecoderFactory(eglBase.eglBaseContext))
            .createPeerConnectionFactory().also { f = it }
    }

    fun ice(): List<PeerConnection.IceServer> {
        val l = mutableListOf(PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer())
        if (BuildConfig.TURN_URLS.isNotBlank()) {
            l.add(
                PeerConnection.IceServer.builder(BuildConfig.TURN_URLS.split(",").map { it.trim() })
                    .setUsername(BuildConfig.TURN_USER).setPassword(BuildConfig.TURN_PASS).createIceServer()
            )
        }
        return l
    }
}

open class Sdp : SdpObserver {
    override fun onCreateSuccess(d: SessionDescription) {}
    override fun onSetSuccess() {}
    override fun onCreateFailure(e: String?) {}
    override fun onSetFailure(e: String?) {}
}

class Pc(
    c: Context,
    onConn: (PeerConnection.PeerConnectionState) -> Unit,
    onTr: (MediaStreamTrack) -> Unit = {},
    onData: (DataChannel) -> Unit = {}
) {
    private var gather: (() -> Unit)? = null
    val pc: PeerConnection = Rtc.factory(c).createPeerConnection(
        PeerConnection.RTCConfiguration(Rtc.ice()).apply { sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN },
        object : PeerConnection.Observer {
            override fun onSignalingChange(s: PeerConnection.SignalingState?) {}
            override fun onIceConnectionChange(s: PeerConnection.IceConnectionState?) {}
            override fun onIceConnectionReceivingChange(b: Boolean) {}
            override fun onIceGatheringChange(s: PeerConnection.IceGatheringState?) {
                if (s == PeerConnection.IceGatheringState.COMPLETE) gather?.invoke()
            }
            override fun onIceCandidate(c: IceCandidate?) {}
            override fun onIceCandidatesRemoved(c: Array<out IceCandidate>?) {}
            override fun onAddStream(s: MediaStream?) {}
            override fun onRemoveStream(s: MediaStream?) {}
            override fun onDataChannel(d: DataChannel) { onData(d) }
            override fun onRenegotiationNeeded() {}
            override fun onConnectionChange(s: PeerConnection.PeerConnectionState) { onConn(s) }
            override fun onTrack(t: RtpTransceiver) { t.receiver.track()?.let(onTr) }
        }
    )!!

    fun whenGathered(cb: (String) -> Unit) {
        val d = AtomicBoolean(false)
        fun fin() { if (d.compareAndSet(false, true)) cb(pc.localDescription.description) }
        gather = { fin() }
        Handler(Looper.getMainLooper()).postDelayed({ fin() }, 6000)
    }
}
