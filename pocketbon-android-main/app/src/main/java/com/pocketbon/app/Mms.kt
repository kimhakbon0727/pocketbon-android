package com.pocketbon.app

import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Telephony
import androidx.core.content.FileProvider
import java.io.File
import java.nio.charset.Charset

class MmsPart(val mime: String, val data: ByteArray, val charset: String?)
class MmsMessage(val from: String, val parts: List<MmsPart>)

/** MMS PDU(바이너리) 해석 */
object MmsPdu {
    private val TYPES = mapOf(
        0x02 to "text/html", 0x03 to "text/plain",
        0x1D to "image/gif", 0x1E to "image/jpeg", 0x1F to "image/tiff", 0x20 to "image/png", 0x21 to "image/vnd.wap.wbmp"
    )
    private val CHARSETS = mapOf(3 to "US-ASCII", 4 to "ISO-8859-1", 38 to "EUC-KR", 106 to "UTF-8")

    private class Reader(val b: ByteArray) {
        var p = 0
        fun more() = p < b.size
        fun peek(): Int = b[p].toInt() and 0xFF
        fun u8(): Int = b[p++].toInt() and 0xFF
        fun uintvar(): Int {
            var r = 0
            while (true) {
                val x = u8()
                r = (r shl 7) or (x and 0x7F)
                if ((x and 0x80) == 0) break
            }
            return r
        }
        fun cstr(): String {
            val s = p
            while (p < b.size && b[p].toInt() != 0) p++
            val t = String(b, s, p - s, Charsets.UTF_8)
            p++
            return t
        }
        fun skipValue() {
            val c = peek()
            if (c >= 0x80) {
                p++
            } else if (c == 31) {
                p++
                val n = uintvar()
                p += n
            } else if (c < 31) {
                p++
                p += c
            } else {
                cstr()
            }
        }
    }

    /** 수신 알림 PDU 에서 내려받을 주소(Content-Location)를 꺼냄 */
    fun contentLocation(pdu: ByteArray): String? {
        var i = 0
        while (i < pdu.size - 1) {
            if ((pdu[i].toInt() and 0xFF) == 0x83) {
                var e = i + 1
                while (e < pdu.size && pdu[e].toInt() != 0) e++
                val s = String(pdu, i + 1, e - i - 1, Charsets.ISO_8859_1)
                if (s.startsWith("http")) return s
            }
            i++
        }
        return null
    }

    private fun contentType(r: Reader): Pair<String, String?> {
        val c = r.peek()
        if (c >= 0x80) {
            r.p++
            return Pair(TYPES[c and 0x7F] ?: "application/octet-stream", null)
        }
        if (c > 31) return Pair(r.cstr(), null)
        r.p++
        val len = if (c == 31) r.uintvar() else c
        val end = r.p + len
        val first = r.peek()
        val mime: String
        if (first >= 0x80) {
            r.p++
            mime = TYPES[first and 0x7F] ?: "application/octet-stream"
        } else {
            mime = r.cstr()
        }
        var charset: String? = null
        while (r.p < end) {
            val k = r.u8()
            if (k == 0x81 && r.p < end) {
                val v = r.u8()
                if (v >= 0x80) charset = CHARSETS[v and 0x7F]
            } else if (k >= 0x80) {
                if (r.p < end) r.skipValue()
            } else {
                r.p--
                r.cstr()
                if (r.p < end) r.skipValue()
            }
        }
        r.p = end
        return Pair(mime, charset)
    }

    /** 내려받은 M-Retrieve.conf 해석 */
    fun parse(b: ByteArray): MmsMessage? {
        try {
            val r = Reader(b)
            var from = ""
            while (r.more()) {
                val f = r.peek()
                r.p++
                if (f == 0x84) {
                    r.skipValue()
                    break
                }
                if (f == 0x89) {
                    var len = r.u8()
                    if (len == 31) len = r.uintvar()
                    val end = r.p + len
                    if (len > 0 && r.u8() == 0x80) {
                        from = String(b, r.p, end - r.p, Charsets.ISO_8859_1)
                            .filter { it.code in 0x20..0x7E }.substringBefore("/TYPE=")
                    }
                    r.p = end
                } else {
                    r.skipValue()
                }
            }
            val n = r.uintvar()
            val parts = ArrayList<MmsPart>()
            for (k in 0 until n) {
                val hl = r.uintvar()
                val dl = r.uintvar()
                val hEnd = r.p + hl
                val ct = contentType(r)
                r.p = hEnd
                val data = b.copyOfRange(r.p, r.p + dl)
                r.p += dl
                parts.add(MmsPart(ct.first.lowercase(), data, ct.second))
            }
            return MmsMessage(from, parts)
        } catch (e: Exception) {
            return null
        }
    }
}

/** 받은 MMS 를 시스템 문자 DB(content://mms)에 저장 */
object MmsStore {
    fun save(ctx: Context, m: MmsMessage): String {
        val cr = ctx.contentResolver
        val addr = if (m.from.isEmpty()) "알 수 없음" else m.from
        val tid = try { Telephony.Threads.getOrCreateThreadId(ctx, addr) } catch (e: Exception) { 0L }
        val v = ContentValues()
        v.put("date", System.currentTimeMillis() / 1000)
        v.put("msg_box", 1)
        v.put("read", 0)
        v.put("seen", 0)
        v.put("m_type", 132)
        v.put("v", 18)
        v.put("ct_t", "application/vnd.wap.multipart.related")
        v.put("thread_id", tid)
        val uri = cr.insert(Uri.parse("content://mms/inbox"), v) ?: return ""
        val id = uri.lastPathSegment ?: return ""

        val av = ContentValues()
        av.put("address", addr)
        av.put("type", 137)
        av.put("charset", 106)
        cr.insert(Uri.parse("content://mms/$id/addr"), av)

        val partUri = Uri.parse("content://mms/$id/part")
        var text = ""
        var imgs = 0
        for ((i, p) in m.parts.withIndex()) {
            val pv = ContentValues()
            pv.put("mid", id.toLong())
            pv.put("ct", p.mime)
            pv.put("cid", "<part$i>")
            pv.put("cl", "part$i")
            if (p.mime == "text/plain") {
                val body = try { String(p.data, Charset.forName(p.charset ?: "UTF-8")) } catch (e: Exception) { String(p.data, Charsets.UTF_8) }
                pv.put("text", body)
                pv.put("chset", 106)
                cr.insert(partUri, pv)
                text += body
            } else if (p.mime.startsWith("image/")) {
                val u = cr.insert(partUri, pv) ?: continue
                cr.openOutputStream(u)?.use { it.write(p.data) }
                imgs++
            }
        }
        return if (text.isNotBlank()) text else "사진 " + imgs + "장"
    }
}

/** 시스템이 보낸 MMS 수신 알림 → 본문을 내려받도록 요청 */
class MmsReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val pdu = intent.getByteArrayExtra("data") ?: return
        val url = MmsPdu.contentLocation(pdu) ?: return
        try {
            val dir = File(ctx.cacheDir, "mms")
            dir.mkdirs()
            val f = File(dir, "dl" + System.currentTimeMillis() + ".pdu")
            f.createNewFile()
            val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".mmsfile", f)
            for (pkg in listOf("com.android.phone", "com.android.mms.service")) {
                try {
                    ctx.grantUriPermission(pkg, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                } catch (e: Exception) {}
            }
            val done = Intent(ctx, MmsDownloadedReceiver::class.java).putExtra("path", f.absolutePath)
            val code = (System.currentTimeMillis() and 0x7FFFFFFF).toInt()
            val pi = PendingIntent.getBroadcast(ctx, code, done, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
            Util.smsManager(ctx).downloadMultimediaMessage(ctx, url, uri, null, pi)
        } catch (e: Exception) {}
    }
}

/** 내려받기 완료 → 해석해서 저장하고 알림 */
class MmsDownloadedReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val f = File(intent.getStringExtra("path") ?: return)
        try {
            if (resultCode != Activity.RESULT_OK) return
            val msg = MmsPdu.parse(f.readBytes()) ?: return
            // 차단한 번호의 MMS 는 저장·알림 없이 차단 기록에만 남긴다
            if (BlockStore.isBlocked(ctx, msg.from, false)) {
                val t = msg.parts.filter { it.mime == "text/plain" }.joinToString(" ") { String(it.data, Charsets.UTF_8) }
                val imgs = msg.parts.count { it.mime.startsWith("image/") }
                BlockStore.log(ctx, "mms", msg.from, if (t.isNotBlank()) t.take(200) else "사진 " + imgs + "장")
                return
            }
            val preview = MmsStore.save(ctx, msg)
            if (preview.isNotEmpty()) Util.notifyMessage(ctx, if (msg.from.isEmpty()) "알 수 없음" else msg.from, preview)
        } catch (e: Exception) {
        } finally {
            f.delete()
        }
    }
}
