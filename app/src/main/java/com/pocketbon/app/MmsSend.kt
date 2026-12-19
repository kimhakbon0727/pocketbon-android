package com.pocketbon.app

import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.Telephony
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.File

/** 보내는 MMS 의 M-Send.req PDU(바이너리) 만들기 */
object MmsBuilder {
    private fun ByteArrayOutputStream.str(s: String) { write(s.toByteArray(Charsets.UTF_8)); write(0) }

    private fun ByteArrayOutputStream.uintvar(v: Int) {
        var n = v
        val tmp = ArrayList<Int>()
        tmp.add(n and 0x7F)
        n = n shr 7
        while (n > 0) { tmp.add((n and 0x7F) or 0x80); n = n shr 7 }
        for (i in tmp.indices.reversed()) write(tmp[i])
    }

    private class Part(val head: ByteArray, val data: ByteArray)

    /** 숫자와 + 만 남긴 수신 번호 */
    fun number(to: String): String = to.filter { it.isDigit() || it == '+' }

    fun build(to: String, text: String, jpeg: ByteArray?, txId: String, nowSec: Long): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(0x8C); out.write(0x80)                       // message-type = m-send-req
        out.write(0x98); out.str(txId)                         // transaction-id
        out.write(0x8D); out.write(0x92)                       // MMS 1.2
        out.write(0x85); out.write(4)                          // date (초 단위, 4바이트)
        out.write(((nowSec shr 24) and 0xFF).toInt()); out.write(((nowSec shr 16) and 0xFF).toInt())
        out.write(((nowSec shr 8) and 0xFF).toInt()); out.write((nowSec and 0xFF).toInt())
        out.write(0x89); out.write(1); out.write(0x81)         // from = insert-address-token (통신사가 채움)
        out.write(0x97); out.str(number(to) + "/TYPE=PLMN")    // to
        out.write(0x8F); out.write(0x81)                       // priority = normal
        out.write(0x84); out.write(0xA3)                       // content-type = multipart/mixed

        val parts = ArrayList<Part>()
        if (text.isNotEmpty()) {
            val h = ByteArrayOutputStream()
            h.write(3); h.write(0x83); h.write(0x81); h.write(0xEA)   // text/plain; charset=utf-8
            h.write(0x8E); h.str("text_0.txt")                        // content-location
            parts.add(Part(h.toByteArray(), text.toByteArray(Charsets.UTF_8)))
        }
        if (jpeg != null) {
            val h = ByteArrayOutputStream()
            h.write(0x9E)                                             // image/jpeg
            h.write(0x8E); h.str("image_0.jpg")
            parts.add(Part(h.toByteArray(), jpeg))
        }
        out.uintvar(parts.size)
        for (p in parts) {
            out.uintvar(p.head.size); out.uintvar(p.data.size)
            out.write(p.head); out.write(p.data)
        }
        return out.toByteArray()
    }

    /** 통신사 용량 제한을 넘지 않도록 사진을 줄인다 (기본 300KB 이하) */
    fun shrink(b: ByteArray, maxBytes: Int = 300 * 1024): ByteArray {
        if (b.size <= maxBytes) return b
        val bmp = BitmapFactory.decodeByteArray(b, 0, b.size) ?: return b
        var scale = 1.0f
        var q = 80
        var res = b
        var tries = 0
        while (res.size > maxBytes && tries++ < 8) {
            val k = Math.min(1f, 1024f / Math.max(bmp.width, bmp.height)) * scale
            val w = Math.max(1, (bmp.width * k).toInt())
            val h = Math.max(1, (bmp.height * k).toInt())
            val s = Bitmap.createScaledBitmap(bmp, w, h, true)
            val bo = ByteArrayOutputStream()
            s.compress(Bitmap.CompressFormat.JPEG, q, bo)
            res = bo.toByteArray()
            q = Math.max(40, q - 10)
            scale *= 0.85f
        }
        return res
    }
}

/** MMS 보내기: 보낸 MMS 를 시스템 문자 DB 에 먼저 저장하고, 시스템 MMS 서비스에 전송을 맡긴다 */
object MmsSend {
    fun send(ctx: Context, toRaw: String, text: String, jpegIn: ByteArray?): Boolean {
        val to = MmsBuilder.number(toRaw)
        if (to.isEmpty() || (text.isEmpty() && jpegIn == null)) return false
        return try {
            val jpeg = if (jpegIn == null) null else MmsBuilder.shrink(jpegIn)
            val id = saveOutbox(ctx, to, text, jpeg)
            val now = System.currentTimeMillis()
            val pdu = MmsBuilder.build(to, text, jpeg, "pb" + now, now / 1000)
            val dir = File(ctx.cacheDir, "mms")
            dir.mkdirs()
            val f = File(dir, "send$now.pdu")
            f.writeBytes(pdu)
            val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".mmsfile", f)
            for (pkg in listOf("com.android.phone", "com.android.mms.service")) {
                try { ctx.grantUriPermission(pkg, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (e: Exception) {}
            }
            val done = Intent(ctx, MmsSentReceiver::class.java)
                .putExtra("path", f.absolutePath).putExtra("id", id).putExtra("to", to)
            val pi = PendingIntent.getBroadcast(ctx, (now and 0x7FFFFFFF).toInt(), done,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
            Util.smsManager(ctx).sendMultimediaMessage(ctx, uri, null, null, pi)
            true
        } catch (e: Exception) { false }
    }

    /** 보낸 MMS 를 '보내는 중(outbox)' 상태로 저장 → 대화방에 바로 보인다. 실패하면 -1 */
    private fun saveOutbox(ctx: Context, to: String, text: String, jpeg: ByteArray?): Long {
        val cr = ctx.contentResolver
        val tid = try { Telephony.Threads.getOrCreateThreadId(ctx, to) } catch (e: Exception) { 0L }
        val v = ContentValues()
        v.put("date", System.currentTimeMillis() / 1000)
        v.put("msg_box", 4)
        v.put("read", 1)
        v.put("seen", 1)
        v.put("m_type", 128)
        v.put("v", 18)
        v.put("ct_t", "application/vnd.wap.multipart.mixed")
        v.put("thread_id", tid)
        val uri = try { cr.insert(Uri.parse("content://mms/outbox"), v) } catch (e: Exception) { null } ?: return -1
        val id = uri.lastPathSegment?.toLongOrNull() ?: return -1
        try {
            val from = ContentValues()
            from.put("address", "insert-address-token"); from.put("type", 137); from.put("charset", 106)
            cr.insert(Uri.parse("content://mms/$id/addr"), from)
            val dest = ContentValues()
            dest.put("address", to); dest.put("type", 151); dest.put("charset", 106)
            cr.insert(Uri.parse("content://mms/$id/addr"), dest)

            val partUri = Uri.parse("content://mms/$id/part")
            if (text.isNotEmpty()) {
                val pv = ContentValues()
                pv.put("mid", id); pv.put("ct", "text/plain"); pv.put("cid", "<text_0>"); pv.put("cl", "text_0.txt")
                pv.put("text", text); pv.put("chset", 106)
                cr.insert(partUri, pv)
            }
            if (jpeg != null) {
                val pv = ContentValues()
                pv.put("mid", id); pv.put("ct", "image/jpeg"); pv.put("cid", "<image_0>"); pv.put("cl", "image_0.jpg")
                val u = cr.insert(partUri, pv)
                if (u != null) cr.openOutputStream(u)?.use { it.write(jpeg) }
            }
        } catch (e: Exception) {}
        return id
    }
}

/** 전송 결과: 성공이면 '보낸 문자', 실패면 '실패' 상태로 바꾸고 알려준다 */
class MmsSentReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val ok = resultCode == Activity.RESULT_OK
        val id = intent.getLongExtra("id", -1L)
        if (id > 0) {
            try {
                val v = ContentValues()
                v.put("msg_box", if (ok) 2 else 5)
                ctx.contentResolver.update(Uri.parse("content://mms/$id"), v, null, null)
            } catch (e: Exception) {}
        }
        try { File(intent.getStringExtra("path") ?: "").delete() } catch (e: Exception) {}
        if (!ok) Util.notifyMessage(ctx, intent.getStringExtra("to") ?: "", "MMS를 보내지 못했어요. 모바일 데이터가 켜져 있는지 확인해 주세요.")
    }
}
