package com.est.nimit

import android.content.Context
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.SystemClock
import org.webrtc.VideoFrame
import java.io.File
import java.nio.ByteBuffer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** บันทึกภาพที่รับมาเป็น mp4 เก็บไว้ในพื้นที่ส่วนตัวของแอพ (filesDir/clips) ไม่ใช่คลังภาพเครื่อง
 *  แบ่งไฟล์ทุก 10 นาที ลบไฟล์เก่าเมื่อรวมเกิน 4GB */
class Recorder(private val c: Context) {
    private var codec: MediaCodec? = null
    private var mux: MediaMuxer? = null
    private var track = -1
    private var t0 = 0L
    private var w = 0
    private var h = 0
    private var rot = 0
    private var began = 0L
    private var closed = false
    private var file: File? = null
    private val info = MediaCodec.BufferInfo()
    private val dir = File(c.filesDir, "clips").also { it.mkdirs() }

    @Synchronized
    fun onFrame(f: VideoFrame) {
        if (closed) return
        val b = f.buffer.toI420() ?: return
        try {
            if (codec != null && (b.width != w || b.height != h || f.rotation != rot || SystemClock.elapsedRealtime() - began > 600_000)) stop()
            if (codec == null) begin(b.width, b.height, f.rotation)
            val cd = codec ?: return
            val i = cd.dequeueInputBuffer(10_000)
            if (i < 0) return
            val img = cd.getInputImage(i) ?: return
            put(b.dataY, b.strideY, img.planes[0], w, h)
            put(b.dataU, b.strideU, img.planes[1], w / 2, h / 2)
            put(b.dataV, b.strideV, img.planes[2], w / 2, h / 2)
            if (t0 == 0L) t0 = f.timestampNs
            cd.queueInputBuffer(i, 0, w * h * 3 / 2, (f.timestampNs - t0) / 1000, 0)
            drain()
        } catch (e: Exception) {
            stop()
        } finally { b.release() }
    }

    private fun put(src: ByteBuffer, ss: Int, d: Image.Plane, pw: Int, ph: Int) {
        val db = d.buffer; val ds = d.rowStride; val dp = d.pixelStride
        for (y in 0 until ph) for (x in 0 until pw) db.put(y * ds + x * dp, src.get(y * ss + x))
    }

    private fun begin(w: Int, h: Int, rot: Int) {
        this.w = w; this.h = h; this.rot = rot
        trim()
        val f = File(dir, "clip_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".mp4")
        file = f
        mux = MediaMuxer(f.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4).also { it.setOrientationHint(rot) }
        val fmt = MediaFormat.createVideoFormat("video/avc", w, h).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
            setInteger(MediaFormat.KEY_BIT_RATE, 1_500_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, 15)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
        }
        codec = MediaCodec.createEncoderByType("video/avc").also {
            it.configure(fmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE); it.start()
        }
        t0 = 0; track = -1; began = SystemClock.elapsedRealtime()
    }

    private fun drain() {
        val cd = codec ?: return
        while (true) {
            val o = cd.dequeueOutputBuffer(info, 0)
            if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                track = mux!!.addTrack(cd.outputFormat); mux!!.start()
            } else if (o >= 0) {
                val buf = cd.getOutputBuffer(o)!!
                if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0
                if (info.size > 0 && track >= 0) mux!!.writeSampleData(track, buf, info)
                cd.releaseOutputBuffer(o, false)
            } else return
        }
    }

    @Synchronized
    fun close() { closed = true; stop() }

    private fun stop() {
        val had = track >= 0
        try { codec?.stop() } catch (e: Exception) {}
        try { codec?.release() } catch (e: Exception) {}
        try { if (had) mux?.stop() } catch (e: Exception) {}
        try { mux?.release() } catch (e: Exception) {}
        if (!had) file?.delete()
        codec = null; mux = null; track = -1; file = null
    }

    private fun trim() {
        val files = dir.listFiles()?.sortedBy { it.lastModified() } ?: return
        var tot = files.sumOf { it.length() }
        for (f in files) {
            if (tot < 4_000_000_000L) break
            tot -= f.length(); f.delete()
        }
    }
}
