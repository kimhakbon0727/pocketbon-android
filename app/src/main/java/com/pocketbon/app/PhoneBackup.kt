package com.pocketbon.app

import android.Manifest
import android.content.ContentProviderOperation
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.CallLog
import android.provider.ContactsContract
import android.provider.Telephony
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import org.json.JSONArray
import org.json.JSONObject

/** 시계·차단 목록, 연락처·통화 기록·문자 백업과 복원 */
object PhoneBackup {
    private fun items(a: JSONArray?): List<JSONObject> = if (a == null) emptyList() else (0 until a.length()).map { a.getJSONObject(it) }
    private fun allowed(c: Context, p: String) = c.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

    fun nativeData(c: Context): JSONObject = JSONObject()
        .put("alarms", ClockStore.alarms(c)).put("timers", ClockStore.timers(c)).put("block", BlockStore.list(c))

    fun restoreNative(c: Context, d: JSONObject) {
        d.optJSONArray("alarms")?.let { list ->
            items(ClockStore.alarms(c)).forEach { Clock.cancel(c, it.getInt("id")); Clock.cancel(c, 200000 + it.getInt("id")) }
            ClockStore.saveAlarms(c, list)
        }
        d.optJSONArray("timers")?.let { ClockStore.saveTimers(c, it) }
        items(d.optJSONArray("block")).forEach { BlockStore.add(c, it.optString("number"), it.optBoolean("call", true), it.optBoolean("sms", true)) }
        Clock.rescheduleAll(c)   // 켜진 알람과 남은 타이머를 다시 예약
    }

    /** 열 이름 → 값(문자열) 목록. 읽지 못하면 null */
    private fun read(c: Context, uri: Uri, cols: Array<String>): JSONArray? = try {
        c.contentResolver.query(uri, cols, null, null, null)?.use { q ->
            val out = JSONArray()
            while (q.moveToNext()) {
                val o = JSONObject()
                cols.forEachIndexed { i, k -> o.put(k, q.getString(i) ?: "") }
                out.put(o)
            }
            out
        }
    } catch (e: Exception) { null }

    private val contactCols = arrayOf(Phone.DISPLAY_NAME, Phone.NUMBER)
    private val callCols = arrayOf(CallLog.Calls.NUMBER, CallLog.Calls.TYPE, CallLog.Calls.DATE, CallLog.Calls.DURATION)
    private val smsCols = arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE, Telephony.Sms.TYPE, Telephony.Sms.READ)

    /** 권한이 없어 읽지 못한 항목은 빠진다 */
    fun phoneData(c: Context): JSONObject {
        val d = JSONObject()
        if (allowed(c, Manifest.permission.READ_CONTACTS)) read(c, Phone.CONTENT_URI, contactCols)?.let { d.put("contacts", it) }
        if (allowed(c, Manifest.permission.READ_CALL_LOG)) read(c, CallLog.Calls.CONTENT_URI, callCols)?.let { d.put("calls", it) }
        if (allowed(c, Manifest.permission.READ_SMS)) read(c, Telephony.Sms.CONTENT_URI, smsCols)?.let { d.put("sms", it) }
        return d
    }

    private fun contactKey(o: JSONObject) = o.optString(Phone.DISPLAY_NAME) + "|" + Util.tail(o.optString(Phone.NUMBER))
    private fun callKey(o: JSONObject) = o.optString(CallLog.Calls.NUMBER) + "|" + o.optString(CallLog.Calls.DATE)
    private fun smsKey(o: JSONObject) = o.optString(Telephony.Sms.ADDRESS) + "|" + o.optString(Telephony.Sms.DATE) + "|" + o.optString(Telephony.Sms.TYPE)

    private fun values(o: JSONObject, cols: Array<String>) = ContentValues().apply { cols.forEach { put(it, o.optString(it)) } }

    private fun addContact(c: Context, o: JSONObject) {
        fun row(type: String) = ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
            .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
            .withValue(ContactsContract.Data.MIMETYPE, type)
        c.contentResolver.applyBatch(ContactsContract.AUTHORITY, arrayListOf(
            ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI)
                .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, null)
                .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, null).build(),
            row(StructuredName.CONTENT_ITEM_TYPE).withValue(StructuredName.DISPLAY_NAME, o.optString(Phone.DISPLAY_NAME)).build(),
            row(Phone.CONTENT_ITEM_TYPE).withValue(Phone.NUMBER, o.optString(Phone.NUMBER)).withValue(Phone.TYPE, Phone.TYPE_MOBILE).build()))
    }

    /** 이미 있는 것은 건너뛰고 없는 것만 넣는다. 돌려주는 값: 항목별 추가 개수, -1 = 권한이 없어 못 함 */
    private fun merge(backup: JSONArray?, now: JSONArray?, key: (JSONObject) -> String, insert: (JSONObject) -> Unit): Int {
        if (backup == null) return 0
        if (now == null) return -1
        val have = items(now).map(key).toHashSet()
        var n = 0
        items(backup).forEach { if (have.add(key(it))) { try { insert(it); n++ } catch (e: Exception) {} } }
        return n
    }

    fun restorePhone(c: Context, d: JSONObject): JSONObject {
        val now = phoneData(c)
        val contacts = merge(d.optJSONArray("contacts"),
            if (allowed(c, Manifest.permission.WRITE_CONTACTS)) now.optJSONArray("contacts") else null, ::contactKey) { addContact(c, it) }
        val calls = merge(d.optJSONArray("calls"),
            if (allowed(c, Manifest.permission.WRITE_CALL_LOG)) now.optJSONArray("calls") else null, ::callKey) {
            c.contentResolver.insert(CallLog.Calls.CONTENT_URI, values(it, callCols))
        }
        // 문자는 기본 문자앱일 때만 저장할 수 있다
        val canSms = Telephony.Sms.getDefaultSmsPackage(c) == c.packageName
        val sms = merge(d.optJSONArray("sms"), if (canSms) now.optJSONArray("sms") else null, ::smsKey) {
            c.contentResolver.insert(Telephony.Sms.CONTENT_URI, values(it, smsCols))
        }
        return JSONObject().put("contacts", contacts).put("calls", calls).put("sms", sms)
    }
}
