package com.est.nimit

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.webkit.WebView
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.google.firebase.firestore.ListenerRegistration
import java.text.SimpleDateFormat
import java.util.*

class MapActivity : Activity() {
    private val beatH = android.os.Handler(android.os.Looper.getMainLooper())
    private val beat = object : Runnable {
        override fun run() { gps(System.currentTimeMillis()); beatH.postDelayed(this, 60000) }
    }
    private fun gps(v: Long) {
        K.room(code).set(mapOf("gps" to v), com.google.firebase.firestore.SetOptions.merge())
    }
    override fun onStart() { super.onStart(); beat.run() }
    override fun onStop() { beatH.removeCallbacks(beat); gps(0); super.onStop() }

    private lateinit var web: WebView
    private var reg: ListenerRegistration? = null
    private val code get() = intent.getStringExtra("code") ?: ""

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        web = WebView(this).apply {
            settings.javaScriptEnabled = true
            loadDataWithBaseURL("https://localhost/", HTML, "text/html", "utf-8", null)
        }
        val bar = LinearLayout(this).apply {
            setBackgroundColor(Color.parseColor("#DD000000"))
            addView(btn("ตอนนี้") { loadDay(day(0)) })
            addView(btn("วันนี้") { loadDay(day(0)) })
            addView(btn("เมื่อวาน") { loadDay(day(-1)) })
            addView(btn("ปิด") { finish() })
        }
        setContentView(FrameLayout(this).apply {
            addView(web, FrameLayout.LayoutParams(-1, -1))
            addView(bar, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
        })
        reg = K.room(code).addSnapshotListener { s, _ ->
            val l = s?.get("loc") as? Map<*, *> ?: return@addSnapshotListener
            val lat = (l["lat"] as? Number)?.toDouble() ?: return@addSnapshotListener
            val lng = (l["lng"] as? Number)?.toDouble() ?: return@addSnapshotListener
            web.post { web.evaluateJavascript("setMarker($lat,$lng)", null) }
        }
    }

    private fun day(offset: Int): String {
        val c = Calendar.getInstance(); c.add(Calendar.DAY_OF_YEAR, offset)
        return SimpleDateFormat("yyyyMMdd", Locale.US).format(c.time)
    }

    private fun loadDay(d: String) {
        K.room(code).collection("trail").document(d).get().addOnSuccessListener { doc ->
            val pts = doc.get("pts") as? List<*> ?: emptyList<Any>()
            val js = pts.joinToString(",", "[", "]") { m ->
                val mm = m as Map<*, *>
                "[${(mm["lat"] as Number).toDouble()},${(mm["lng"] as Number).toDouble()}]"
            }
            web.post { web.evaluateJavascript("setTrail($js)", null) }
        }
    }

    override fun onDestroy() { reg?.remove(); super.onDestroy() }
}

private const val HTML = """<!doctype html><html><head><meta name=viewport content='width=device-width,initial-scale=1'>
<link rel=stylesheet href=https://unpkg.com/leaflet@1.9.4/dist/leaflet.css>
<script src=https://unpkg.com/leaflet@1.9.4/dist/leaflet.js></script>
<style>html,body,#m{height:100%;margin:0}</style></head><body><div id=m></div><script>
var map=L.map('m').setView([13.75,100.5],12);
L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png').addTo(map);
var mk=null,ln=null;
function setMarker(a,b){ if(!mk){mk=L.marker([a,b]).addTo(map);} else {mk.setLatLng([a,b]);} map.setView([a,b],15); }
function setTrail(p){ if(ln) map.removeLayer(ln); if(p.length){ ln=L.polyline(p,{color:'red'}).addTo(map); map.fitBounds(ln.getBounds()); } }
</script></body></html>"""
