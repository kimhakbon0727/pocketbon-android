package com.pocketbon.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** 차단 목록 + 차단 기록 (전화 · 문자 · MMS) */
object BlockStore {
    private fun sp(c: Context) = c.getSharedPreferences("pb_block", Context.MODE_PRIVATE)

    fun list(c: Context): JSONArray = try { JSONArray(sp(c).getString("list", "[]")) } catch (e: Exception) { JSONArray() }

    /** 같은 번호인지 (010-1234-5678 / +82 10 1234 5678 같은 표기 차이는 무시) */
    fun same(a: String, b: String): Boolean = a.isNotEmpty() && b.isNotEmpty() && Util.tail(a) == Util.tail(b)

    /** 차단 추가. 이미 있으면 설정만 덮어쓴다 */
    fun add(c: Context, number: String, call: Boolean, sms: Boolean): Boolean {
        val n = number.trim()
        if (n.isEmpty() || !(call || sms)) return false
        val old = list(c)
        val out = JSONArray()
        for (i in 0 until old.length()) {
            val o = old.getJSONObject(i)
            if (!same(o.optString("number"), n)) out.put(o)
        }
        out.put(JSONObject().put("number", n).put("call", call).put("sms", sms).put("ts", System.currentTimeMillis()))
        sp(c).edit().putString("list", out.toString()).apply()
        return true
    }

    fun remove(c: Context, number: String): Boolean {
        val old = list(c)
        val out = JSONArray()
        for (i in 0 until old.length()) {
            val o = old.getJSONObject(i)
            if (!same(o.optString("number"), number)) out.put(o)
        }
        sp(c).edit().putString("list", out.toString()).apply()
        return true
    }

    /** call=true 면 전화 차단 여부, false 면 문자·MMS 차단 여부 */
    fun isBlocked(c: Context, number: String, call: Boolean): Boolean {
        if (number.isEmpty()) return false
        val a = list(c)
        for (i in 0 until a.length()) {
            val o = a.getJSONObject(i)
            if (o.optBoolean(if (call) "call" else "sms", true) && same(o.optString("number"), number)) return true
        }
        return false
    }

    /** 막은 내역 기록 (최근 300건만 보관). type: call / sms / mms */
    fun log(c: Context, type: String, number: String, body: String) {
        val old = try { JSONArray(sp(c).getString("log", "[]")) } catch (e: Exception) { JSONArray() }
        val out = JSONArray()
        out.put(JSONObject().put("type", type).put("number", number).put("body", body).put("ts", System.currentTimeMillis()))
        var i = 0
        while (i < old.length() && out.length() < 300) { out.put(old.getJSONObject(i)); i++ }
        sp(c).edit().putString("log", out.toString()).apply()
    }

    fun logList(c: Context): JSONArray = try { JSONArray(sp(c).getString("log", "[]")) } catch (e: Exception) { JSONArray() }
    fun logClear(c: Context) { sp(c).edit().putString("log", "[]").apply() }
}
