package com.pocketbon.app

import android.app.role.RoleManager
import android.content.ContentProviderOperation
import android.content.ContentUris
import android.content.ContentValues
import android.os.Environment
import android.provider.MediaStore
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.provider.CallLog
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Phone as P
import android.provider.ContactsContract.CommonDataKinds.StructuredName as SN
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

    @JavascriptInterface fun contacts(): String = q(P.CONTENT_URI,
        arrayOf(P.DISPLAY_NAME, P.NUMBER, P.CONTACT_ID, P._ID),
        null, null, P.DISPLAY_NAME, 5000) { c ->
        JSONObject().put("name", c.getString(0) ?: "").put("number", c.getString(1) ?: "")
            .put("cid", c.getLong(2).toString()).put("did", c.getLong(3).toString())
    }

    @JavascriptInterface fun addContact(name: String, number: String): Boolean = try {
        val ops = arrayListOf(
            ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI)
                .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, null)
                .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, null).build(),
            ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                .withValue(ContactsContract.Data.MIMETYPE, SN.CONTENT_ITEM_TYPE)
                .withValue(SN.DISPLAY_NAME, name).build(),
            ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                .withValue(ContactsContract.Data.MIMETYPE, P.CONTENT_ITEM_TYPE)
                .withValue(P.NUMBER, number).withValue(P.TYPE, P.TYPE_MOBILE).build())
        a.contentResolver.applyBatch(ContactsContract.AUTHORITY, ops); true
    } catch (e: Exception) { false }

    @JavascriptInterface fun editContact(cid: String, did: String, name: String, number: String): Boolean = try {
        val d = ContactsContract.Data.CONTENT_URI
        val ops = arrayListOf(
            ContentProviderOperation.newUpdate(d)
                .withSelection("${ContactsContract.Data.CONTACT_ID}=? AND ${ContactsContract.Data.MIMETYPE}=?", arrayOf(cid, SN.CONTENT_ITEM_TYPE))
                .withValue(SN.DISPLAY_NAME, name).build(),
            ContentProviderOperation.newUpdate(d)
                .withSelection("${ContactsContract.Data._ID}=?", arrayOf(did))
                .withValue(P.NUMBER, number).build())
        a.contentResolver.applyBatch(ContactsContract.AUTHORITY, ops); true
    } catch (e: Exception) { false }

    @JavascriptInterface fun deleteContact(cid: String): Boolean = try {
        a.contentResolver.delete(ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, cid.toLong()), null, null) > 0
    } catch (e: Exception) { false }

    /** 백업 파일을 다운로드 폴더에 저장 */
    @JavascriptInterface fun saveFile(name: String, text: String): Boolean = try {
        val v = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name); put(MediaStore.Downloads.MIME_TYPE, "application/json")
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
        }
        val uri = a.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v)!!
        a.contentResolver.openOutputStream(uri)!!.use { it.write(text.toByteArray()) }
        true
    } catch (e: Exception) { false }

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
