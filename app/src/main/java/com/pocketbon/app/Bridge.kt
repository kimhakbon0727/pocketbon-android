package com.pocketbon.app

import android.app.role.RoleManager
import android.content.ContentProviderOperation
import android.content.ContentUris
import android.content.ContentValues
import android.os.Environment
import android.provider.MediaStore
import android.database.Cursor
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import java.io.ByteArrayOutputStream
import android.net.Uri
import android.os.Bundle
import android.provider.CallLog
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Phone as P
import android.provider.ContactsContract.CommonDataKinds.StructuredName as SN
import android.provider.Telephony
import android.telecom.TelecomManager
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
        } catch (e: Exception) {}
        return arr.toString()
    }

    @JavascriptInterface fun isDefault(): String = JSONObject()
        .put("dialer", a.hasRole(RoleManager.ROLE_DIALER)).put("sms", a.hasRole(RoleManager.ROLE_SMS)).toString()

    @JavascriptInterface fun requestDefaults() { a.runOnUiThread { a.requestRoles() } }

    @JavascriptInterface fun startVoice() { a.runOnUiThread { a.startVoice() } }

    @JavascriptInterface fun call(n: String) {
        a.runOnUiThread {
            try { a.getSystemService(TelecomManager::class.java).placeCall(Uri.fromParts("tel", n, null), Bundle()) }
            catch (e: SecurityException) { a.askPerms() }
        }
    }

    @JavascriptInterface fun callLog(): String = q(CallLog.Calls.CONTENT_URI,
        arrayOf(CallLog.Calls.NUMBER, CallLog.Calls.TYPE, CallLog.Calls.DATE, CallLog.Calls.CACHED_NAME, CallLog.Calls._ID),
        null, null, "date DESC", 100) { c ->
        JSONObject().put("number", c.getString(0) ?: "").put("type", c.getInt(1)).put("date", c.getLong(2)).put("name", c.getString(3) ?: "").put("id", c.getLong(4).toString())
    }

    @JavascriptInterface fun contacts(): String = q(P.CONTENT_URI,
        arrayOf(P.DISPLAY_NAME, P.NUMBER, P.CONTACT_ID, P._ID, ContactsContract.Contacts.STARRED),
        null, null, P.DISPLAY_NAME, 5000) { c ->
        JSONObject().put("name", c.getString(0) ?: "").put("number", c.getString(1) ?: "")
            .put("cid", c.getLong(2).toString()).put("did", c.getLong(3).toString()).put("star", c.getInt(4))
    }

    @JavascriptInterface fun setStar(cid: String, on: Boolean): Boolean = try {
        val v = ContentValues()
        v.put(ContactsContract.Contacts.STARRED, if (on) 1 else 0)
        a.contentResolver.update(ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, cid.toLong()), v, null, null) > 0
    } catch (e: Exception) { false }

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





    
    /** 백업 파일을 다운로드 폴더에 저장. 한 번 만든 파일은 위치를 기억해 두고 계속 그 파일에 덮어쓴다 */
    @JavascriptInterface fun saveFile(name: String, text: String): Boolean = try {
        val bytes = text.toByteArray()
        val sp = a.getSharedPreferences("pb_backup", android.content.Context.MODE_PRIVATE)
        var done = false

        // 1) 지난번에 만든 파일이 있으면 그 위치에 덮어쓰기
        val saved = sp.getString(name, null)
        if (saved != null) {
            try {
                val os = a.contentResolver.openOutputStream(Uri.parse(saved), "wt")
                if (os != null) { os.use { it.write(bytes) }; done = true } else sp.edit().remove(name).apply()
            } catch (e: Exception) { sp.edit().remove(name).apply() }
        }

        // 2) 없으면 새로 만들고, 위치를 기억해 둔다
        if (!done) {
            val v = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, name); put(MediaStore.Downloads.MIME_TYPE, "application/json")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            }
            val uri = a.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v)!!
            a.contentResolver.openOutputStream(uri)!!.use { it.write(bytes) }
            sp.edit().putString(name, uri.toString()).apply()
        }
        true
    } catch (e: Exception) { false }





    
    private val smsCols = arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE, Telephony.Sms.TYPE, Telephony.Sms._ID, Telephony.Sms.READ)
    private fun smsMap(c: Cursor) = JSONObject().put("address", c.getString(0) ?: "").put("body", c.getString(1) ?: "")
        .put("date", c.getLong(2)).put("type", c.getInt(3)).put("id", c.getLong(4).toString()).put("read", c.getInt(5))

    @JavascriptInterface fun sms(): String = q(Telephony.Sms.CONTENT_URI, smsCols, null, null, "date DESC", 1000) { smsMap(it) }

    @JavascriptInterface fun conv(n: String): String {
        val tail = Util.tail(n)
        return q(Telephony.Sms.CONTENT_URI, smsCols, "address LIKE ?", arrayOf("%$tail"), "date ASC", 2000) { smsMap(it) }
    }

    private fun mmsText(id: Long): Pair<String, JSONArray> {
        val text = StringBuilder()
        val imgs = JSONArray()
        a.contentResolver.query(Uri.parse("content://mms/part"), arrayOf("_id", "ct", "text"), "mid=?", arrayOf(id.toString()), null)?.use { c ->
            while (c.moveToNext()) {
                val ct = c.getString(1) ?: ""
                if (ct == "text/plain") {
                    text.append(c.getString(2) ?: "")
                } else if (ct.startsWith("image/")) {
                    imgs.put(c.getLong(0).toString())
                }
            }
        }
        return Pair(text.toString(), imgs)
    }

    private fun mmsAddr(id: Long, box: Int): String {
        val want = if (box == 1) 137 else 151
        var res = ""
        try {
            a.contentResolver.query(Uri.parse("content://mms/$id/addr"), arrayOf("address", "type"), null, null, null)?.use { c ->
                while (c.moveToNext()) {
                    val ad = c.getString(0) ?: ""
                    if (c.getInt(1) == want && ad.isNotEmpty() && ad != "insert-address-token") {
                        res = ad
                        break
                    }
                }
            }
        } catch (e: Exception) {}
        return res
    }

    private val mmsCols = arrayOf("_id", "date", "msg_box", "read")

    private fun mmsRow(c: Cursor): JSONObject {
        val id = c.getLong(0)
        val box = c.getInt(2)
        val t = mmsText(id)
        val body = if (t.first.isNotEmpty()) t.first else if (t.second.length() > 0) "📷 사진" else ""
        return JSONObject().put("address", mmsAddr(id, box)).put("body", body)
            .put("date", c.getLong(1) * 1000).put("type", if (box == 1) 1 else 2).put("mms", 1).put("imgs", t.second).put("id", id.toString()).put("read", c.getInt(3))
    }

    /** 문자 목록용: 최근 MMS */
    @JavascriptInterface fun mmsList(): String = q(Uri.parse("content://mms"), mmsCols, null, null, "date DESC", 100) { mmsRow(it) }

    /** 대화방용: 해당 번호와 주고받은 MMS (본문 + 이미지 id) */
    @JavascriptInterface fun mmsConv(n: String): String {
        if (n.isEmpty()) return "[]"
        return try {
            val tid = Telephony.Threads.getOrCreateThreadId(a, n)
            q(Uri.parse("content://mms"), mmsCols, "thread_id=?", arrayOf(tid.toString()), "date ASC", 500) { mmsRow(it) }
        } catch (e: Exception) { "[]" }
    }

    /** MMS 이미지를 줄여서 data URL 로 반환 */
    @JavascriptInterface fun mmsImg(id: String): String {
        try {
            val uri = Uri.parse("content://mms/part/" + id)
            val opts = BitmapFactory.Options()
            opts.inJustDecodeBounds = true
            a.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            var s = 1
            while (opts.outWidth / s > 1280 || opts.outHeight / s > 1280) s *= 2
            val o2 = BitmapFactory.Options()
            o2.inSampleSize = s
            val bmp = a.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o2) } ?: return ""
            val bo = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.JPEG, 85, bo)
            return "data:image/jpeg;base64," + Base64.encodeToString(bo.toByteArray(), Base64.NO_WRAP)
        } catch (e: Exception) {
            return ""
        }
    }

    /** 대화방을 열면 그 번호의 안 읽은 문자(SMS·MMS)를 읽음으로 바꾸고, 해당 알림도 지운다 */
    @JavascriptInterface fun markRead(n: String): Boolean {
        if (n.isEmpty()) return false
        var ok = false
        val tail = Util.tail(n)
        val addrs = HashSet<String>().apply { add(n) }
        try {
            a.contentResolver.query(Telephony.Sms.Inbox.CONTENT_URI, arrayOf(Telephony.Sms.ADDRESS),
                "read=0 AND address LIKE ?", arrayOf("%$tail"), null)?.use { c ->
                while (c.moveToNext()) c.getString(0)?.let { addrs.add(it) }
            }
            val v = ContentValues().apply { put(Telephony.Sms.READ, 1); put(Telephony.Sms.SEEN, 1) }
            a.contentResolver.update(Telephony.Sms.CONTENT_URI, v, "read=0 AND address LIKE ?", arrayOf("%$tail"))
            ok = true
        } catch (e: Exception) {}
        try {
            val tid = Telephony.Threads.getOrCreateThreadId(a, n)
            val v = ContentValues().apply { put("read", 1); put("seen", 1) }
            a.contentResolver.update(Uri.parse("content://mms"), v, "read=0 AND thread_id=?", arrayOf(tid.toString()))
        } catch (e: Exception) {}
        try {
            val nm = a.getSystemService(android.app.NotificationManager::class.java)
            addrs.forEach { nm.cancel(it.hashCode()) }
        } catch (e: Exception) {}
        return ok
    }

    private val photos = HashMap<String, String>()

    /** 연락처 사진(작게 줄인 data URL). 사진이 없으면 빈 문자열 */
    @JavascriptInterface fun photo(number: String): String {
        val k = Util.tail(number)
        photos[k]?.let { return it }
        val r = try {
            Util.photo(a, number)?.let { b ->
                val s = Bitmap.createScaledBitmap(b, 96, 96, true)
                val bo = ByteArrayOutputStream()
                s.compress(Bitmap.CompressFormat.JPEG, 80, bo)
                "data:image/jpeg;base64," + Base64.encodeToString(bo.toByteArray(), Base64.NO_WRAP)
            } ?: ""
        } catch (e: Exception) { "" }
        photos[k] = r
        return r
    }

    @JavascriptInterface fun deleteCall(id: String): Boolean = try {
        a.contentResolver.delete(CallLog.Calls.CONTENT_URI, "_id=?", arrayOf(id)) > 0
    } catch (e: Exception) { false }

    @JavascriptInterface fun clearCalls(): Boolean = try {
        a.contentResolver.delete(CallLog.Calls.CONTENT_URI, null, null)
        true
    } catch (e: Exception) { false }

    @JavascriptInterface fun deleteMsg(id: String, mms: Boolean): Boolean = try {
        val base = if (mms) "content://mms/" else "content://sms/"
        a.contentResolver.delete(Uri.parse(base + id), null, null) > 0
    } catch (e: Exception) { false }

    @JavascriptInterface fun deleteConv(n: String): Boolean = try {
        val tail = Util.tail(n)
        a.contentResolver.delete(Telephony.Sms.CONTENT_URI, "address LIKE ?", arrayOf("%$tail"))
        try {
            val tid = Telephony.Threads.getOrCreateThreadId(a, n)
            a.contentResolver.delete(Uri.parse("content://mms"), "thread_id=?", arrayOf(tid.toString()))
        } catch (e: Exception) {}
        true
    } catch (e: Exception) { false }

    @JavascriptInterface fun sendSms(to: String, text: String): Boolean = try {
        val sm = Util.smsManager(a)
        sm.sendMultipartTextMessage(to, null, sm.divideMessage(text), null, null)
        val v = ContentValues().apply {
            put(Telephony.Sms.ADDRESS, to); put(Telephony.Sms.BODY, text)
            put(Telephony.Sms.DATE, System.currentTimeMillis()); put(Telephony.Sms.READ, 1)
        }
        a.contentResolver.insert(Telephony.Sms.Sent.CONTENT_URI, v)
        true
    } catch (e: Exception) { false }

    /** 기기의 기본 카메라 / 갤러리 / 녹음 앱을 연다. kind: camera, gallery, recorder */
    @JavascriptInterface fun openApp(kind: String): Boolean {
        // 자주 쓰는 외부 앱: 설치돼 있으면 실행, 없으면 스토어 페이지를 연다
        val pkg = mapOf(
            "kakaotalk" to "com.kakao.talk", "kakaotaxi" to "com.kakao.taxi", "navermap" to "com.nhn.android.nmap",
            "kakaosubway" to "com.kakao.subway", "gov24" to "kr.go.minwon.m")[kind]
        // 패키지 이름을 확신할 수 없는 앱은 '설치된 앱 이름'으로도 찾는다
        val labels = if (kind == "kakaosubway") listOf("카카오지하철", "KakaoMetro") else emptyList()
        if (pkg != null) { a.runOnUiThread { launchOrStore(pkg, labels) }; return true }
        val list = ArrayList<android.content.Intent>()
        when (kind) {
            "camera" -> {
                list.add(android.content.Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))
                list.add(android.content.Intent(MediaStore.ACTION_IMAGE_CAPTURE))
            }
            "gallery" -> {
                // 1) 삼성 갤러리가 설치돼 있으면 그 앱을 바로 실행 (삼성 폰 기본 갤러리)
                a.packageManager.getLaunchIntentForPackage("com.sec.android.gallery3d")?.let { list.add(it) }
                // 2) 그 외 기기: 기본 갤러리 앱 (앱 목록 화면으로 열림)
                list.add(android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_APP_GALLERY).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                list.add(android.content.Intent.makeMainSelectorActivity(android.content.Intent.ACTION_MAIN, android.content.Intent.CATEGORY_APP_GALLERY))
                // 3) 그래도 안 되면 다른 갤러리 앱을 패키지 이름으로 실행
                for (pkg in listOf("com.google.android.apps.photos", "com.miui.gallery", "com.google.android.apps.photosgo")) {
                    a.packageManager.getLaunchIntentForPackage(pkg)?.let { list.add(it) }
                }
            }
            "recorder" -> {
                for (pkg in listOf("com.sec.android.app.voicenote", "com.google.android.apps.recorder")) {
                    a.packageManager.getLaunchIntentForPackage(pkg)?.let { list.add(it) }
                }
                list.add(android.content.Intent(MediaStore.Audio.Media.RECORD_SOUND_ACTION))
            }
            else -> return false
        }
        a.runOnUiThread {
            var opened = false
            for (i in list) {
                try { a.startActivity(i); opened = true; break } catch (e: Exception) {}
            }
            if (!opened) android.widget.Toast.makeText(a, "열 수 있는 앱을 찾지 못했어요", android.widget.Toast.LENGTH_SHORT).show()
        }
        return true
    }

    /** 설치된 앱 목록(런처에 보이는 앱) → [{p: 패키지, l: 이름}] 이름순 */
    @JavascriptInterface fun installedApps(): String {
        val pm = a.packageManager
        val main = android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_LAUNCHER)
        val arr = JSONArray()
        pm.queryIntentActivities(main, 0)
            .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
            .filter { it.first != a.packageName }
            .distinctBy { it.first }
            .sortedBy { it.second.lowercase() }
            .forEach { arr.put(JSONObject().put("p", it.first).put("l", it.second)) }
        return arr.toString()
    }

    /** 패키지 이름으로 앱 실행 (설치돼 있지 않으면 스토어) */
    @JavascriptInterface fun openPkg(pkg: String): Boolean { a.runOnUiThread { launchOrStore(pkg) }; return true }

    /** http/https 주소만 브라우저로 연다 */
    @JavascriptInterface fun openUrl(url: String): Boolean {
        val u = url.trim()
        if (!(u.startsWith("http://") || u.startsWith("https://"))) return false
        a.runOnUiThread { try { a.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse(u))) } catch (e: Exception) {} }
        return true
    }

    private fun launchOrStore(pkg: String, labels: List<String> = emptyList()) {
        try {
            val pm = a.packageManager
            var li = pm.getLaunchIntentForPackage(pkg)
            if (li == null && labels.isNotEmpty()) {
                // 패키지 이름이 달라도, 설치된 앱 중 이름이 같은 앱을 찾아 연다
                val main = android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_LAUNCHER)
                val hit = pm.queryIntentActivities(main, 0).firstOrNull { r ->
                    val name = r.loadLabel(pm).toString().replace(" ", "")
                    labels.any { name.contains(it.replace(" ", ""), ignoreCase = true) }
                }
                if (hit != null) li = pm.getLaunchIntentForPackage(hit.activityInfo.packageName)
            }
            if (li != null) { a.startActivity(li); return }
            android.widget.Toast.makeText(a, "설치되어 있지 않아 스토어를 열어요", android.widget.Toast.LENGTH_SHORT).show()
            val uri = if (labels.isNotEmpty()) "market://search?q=" + Uri.encode(labels[0]) + "&c=apps" else "market://details?id=" + pkg
            a.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse(uri)))
        } catch (e: Exception) {
            try { a.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=" + pkg))) } catch (x: Exception) {}
        }
    }

    /** 사진(base64 JPEG)과 글을 MMS 로 보낸다. 사진 없이 글만이면 b64 는 빈 문자열 */
    @JavascriptInterface fun sendMms(to: String, text: String, b64: String): Boolean = try {
        val bytes = if (b64.isEmpty()) null else Base64.decode(b64, Base64.DEFAULT)
        MmsSend.send(a, to, text, bytes)
    } catch (e: Exception) { false }

    // ───────── 차단 ─────────
    @JavascriptInterface fun blockList(): String = BlockStore.list(a).toString()
    @JavascriptInterface fun blockAdd(n: String, call: Boolean, sms: Boolean): Boolean = BlockStore.add(a, n, call, sms)
    @JavascriptInterface fun blockRemove(n: String): Boolean = BlockStore.remove(a, n)
    @JavascriptInterface fun blockLog(): String = BlockStore.logList(a).toString()
    @JavascriptInterface fun blockLogClear(): Boolean { BlockStore.logClear(a); return true }

    // ───────── 통화 녹음 ─────────
    @JavascriptInterface fun recAuto(): Boolean = Recorder.enabled(a)
    @JavascriptInterface fun recSetAuto(on: Boolean): Boolean {
        Recorder.setEnabled(a, on)
        if (on && a.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) a.runOnUiThread { a.askPerms() }
        return Recorder.enabled(a)
    }
    @JavascriptInterface fun recList(): String {
        val arr = JSONArray()
        Recorder.dir(a).listFiles()?.filter { it.isFile && it.name.endsWith(".m4a") }?.sortedByDescending { it.name }?.forEach {
            val p = it.name.removeSuffix(".m4a").split("_")
            val num = p.getOrElse(2) { "" }
            arr.put(JSONObject().put("name", it.name).put("number", if (num == "unknown") "" else num).put("size", it.length()))
        }
        return arr.toString()
    }
    @JavascriptInterface fun recPlay(name: String) { a.runOnUiThread { Recorder.play(a, name) } }
    @JavascriptInterface fun recStop() { a.runOnUiThread { Recorder.stopPlay() } }
    @JavascriptInterface fun recPlaying(): String = Recorder.playing
    @JavascriptInterface fun recDelete(name: String): Boolean = Recorder.delete(a, name)

    // ───────── 백업: 시계·차단 목록 / 연락처·통화·문자 ─────────
    @JavascriptInterface fun nativeData(): String = PhoneBackup.nativeData(a).toString()
    @JavascriptInterface fun restoreNative(json: String): Boolean = try { PhoneBackup.restoreNative(a, JSONObject(json)); true } catch (e: Exception) { false }
    @JavascriptInterface fun phoneData(): String = PhoneBackup.phoneData(a).toString()
    @JavascriptInterface fun restorePhone(json: String): String = try { PhoneBackup.restorePhone(a, JSONObject(json)).toString() } catch (e: Exception) { "{}" }

    // ───────── 시계 (알람 · 타이머) ─────────
    @JavascriptInterface fun alarmList(): String = ClockStore.alarms(a).toString()

    @JavascriptInterface fun alarmSave(json: String): String = try {
        val o = JSONObject(json)
        val all = ClockStore.alarms(a)
        var id = o.optInt("id", 0)
        if (id <= 0) { id = 1; for (i in 0 until all.length()) id = maxOf(id, all.getJSONObject(i).getInt("id") + 1); o.put("id", id) }
        var hit = false
        for (i in 0 until all.length()) if (all.getJSONObject(i).getInt("id") == id) { all.put(i, o); hit = true }
        if (!hit) all.put(o)
        ClockStore.saveAlarms(a, all)
        Clock.sync(a, o)
        id.toString()
    } catch (e: Exception) { "0" }

    @JavascriptInterface fun alarmDelete(id: String): Boolean = try {
        val n = id.toInt(); val all = ClockStore.alarms(a); val keep = JSONArray()
        for (i in 0 until all.length()) if (all.getJSONObject(i).getInt("id") != n) keep.put(all.getJSONObject(i))
        ClockStore.saveAlarms(a, keep); Clock.cancel(a, n); Clock.cancel(a, 200000 + n); true
    } catch (e: Exception) { false }

    @JavascriptInterface fun timerSet(id: String, atMs: String, label: String) {
        try {
            val n = id.toInt(); val t = atMs.toLong()
            ClockStore.removeTimer(a, n)
            val all = ClockStore.timers(a)
            all.put(JSONObject().put("id", n).put("at", t).put("label", label))
            ClockStore.saveTimers(a, all)
            Clock.set(a, 100000 + n, t, Ring("timer", n, label, snooze = false))
        } catch (e: Exception) {}
    }

    @JavascriptInterface fun timerCancel(id: String) {
        try { val n = id.toInt(); ClockStore.removeTimer(a, n); Clock.cancel(a, 100000 + n) } catch (e: Exception) {}
    }

    @JavascriptInterface fun pickSound(cur: String) { a.runOnUiThread { a.pickRingtone(cur) } }

    @JavascriptInterface fun exactOk(): Boolean =
        android.os.Build.VERSION.SDK_INT < 31 || a.getSystemService(android.app.AlarmManager::class.java).canScheduleExactAlarms()

    @JavascriptInterface fun exactSettings() {
        a.runOnUiThread {
            try { a.startActivity(android.content.Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + a.packageName))) } catch (e: Exception) {}
        }
    }
}
