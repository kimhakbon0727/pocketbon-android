package com.pocketbon.app

import android.app.role.RoleManager
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.provider.CallLog
import android.provider.ContactsContract
import android.provider.Telephony
import android.telecom.TelecomManager
import android.telephony.SmsManager
import android.webkit.JavascriptInterface
import org.json.JSONArray
import org.json.JSONObject

/** JS에서 window.Android.* 로 호출 */
class Bridge(private val a: MainActivity) {
    private fun q(uri: Uri, cols: Array<String>, sel: String?, args: Array<String>?, order: String, limit: Int, map: (Cursor) -> JSONObject): String {
        val arr = JSONArray()
        try {
            a.contentResolver.query(uri, cols, sel, args, order)?.use { c ->
                var i = 0
                while (c.moveToNext() && i++ < limit) arr.put(map(c))
            }
        } catch (_: Exception) {}
        return arr.toString()
    }

    @JavascriptInterface fun isDefault(): String = JSONObject()
        .put("dialer", a.hasRole(RoleManager.ROLE_DIALER)).put("sms", a.hasRole(RoleManager.ROLE_SMS)).toString()

    @JavascriptInterface fun requestDefaults() { a.runOnUiThread { a.requestRoles() } }

    @JavascriptInterface fun call(n: String) {
        a.runOnUiThread {
            try { a.getSystemService(TelecomManager::class.java).placeCall(Uri.fromParts("tel", n, null), Bundle()) }
            catch (e: SecurityException) { a.askPerms() }
        }
    }

    @JavascriptInterface fun callLog(): String = q(CallLog.Calls.CONTENT_URI,
        arrayOf(CallLog.Calls.NUMBER, CallLog.Calls.TYPE, CallLog.Calls.DATE, CallLog.Calls.CACHED_NAME),
        null, null, "date DESC", 100) { c ->
        JSONObject().put("number", c.getString(0) ?: "").put("type", c.getInt(1)).put("date", c.getLong(2)).put("name", c.getString(3) ?: "")
    }

    @JavascriptInterface fun contacts(): String = q(ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
        arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER),
        null, null, ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, 5000) { c ->
        JSONObject().put("name", c.getString(0) ?: "").put("number", c.getString(1) ?: "")
    }

    private val smsCols = arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE, Telephony.Sms.TYPE)
    private fun smsMap(c: Cursor) = JSONObject().put("address", c.getString(0) ?: "").put("body", c.getString(1) ?: "")
        .put("date", c.getLong(2)).put("type", c.getInt(3))

    @JavascriptInterface fun sms(): String = q(Telephony.Sms.CONTENT_URI, smsCols, null, null, "date DESC", 1000, ::smsMap)

    @JavascriptInterface fun conv(n: String): String {
        val tail = n.filter { it.isDigit() }.takeLast(8).ifEmpty { n }
        return q(Telephony.Sms.CONTENT_URI, smsCols, "address LIKE ?", arrayOf("%$tail"), "date ASC", 2000, ::smsMap)
    }

    @JavascriptInterface fun sendSms(to: String, text: String): Boolean = try {
        val sm = a.getSystemService(SmsManager::class.java)
        sm.sendMultipartTextMessage(to, null, sm.divideMessage(text), null, null)
        val v = ContentValues().apply {
            put(Telephony.Sms.ADDRESS, to); put(Telephony.Sms.BODY, text)
            put(Telephony.Sms.DATE, System.currentTimeMillis()); put(Telephony.Sms.READ, 1)
        }
        a.contentResolver.insert(Telephony.Sms.Sent.CONTENT_URI, v)
        true
    } catch (e: Exception) { false }
}
