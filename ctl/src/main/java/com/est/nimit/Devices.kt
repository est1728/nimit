package com.est.nimit

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class Device(val name: String, val code: String)

object Devices {
    private fun arr(c: Context) = JSONArray(K.prefs(c).getString("devices", "[]"))
    fun list(c: Context): List<Device> {
        val a = arr(c); val l = ArrayList<Device>()
        for (i in 0 until a.length()) { val o = a.getJSONObject(i); l.add(Device(o.getString("name"), o.getString("code"))) }
        return l
    }
    fun add(c: Context, d: Device) {
        val a = arr(c); a.put(JSONObject().put("name", d.name).put("code", d.code))
        K.prefs(c).edit().putString("devices", a.toString()).apply()
    }
    fun remove(c: Context, code: String) {
        val a = arr(c); val n = JSONArray()
        for (i in 0 until a.length()) { val o = a.getJSONObject(i); if (o.getString("code") != code) n.put(o) }
        K.prefs(c).edit().putString("devices", n.toString()).apply()
    }
}
