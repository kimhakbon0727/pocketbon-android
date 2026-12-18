package com.pocketbon.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import android.telecom.Call
import android.telecom.InCallService
import android.telephony.SmsManager
import androidx.core.app.NotificationCompat

object CallHolder {
    var service: InCallService? = null
    var onChange: (() -> Unit)? = null

    /** 화면에 보여줄 통화들 (끊는 중이거나 끊긴 통화는 제외) */
    val calls: List<Call>
        get() = (service?.calls ?: emptyList()).filter { it.state != Call.STATE_DISCONNECTED && it.state != Call.STATE_DISCONNECTING }

    /** 보여줄 순서: 걸려 오는 전화 → 통화 중 → 거는 중 → 보류 */
    fun rank(c: Call) = when (c.state) {
        Call.STATE_RINGING -> 0
        Call.STATE_ACTIVE -> 1
        Call.STATE_DIALING, Call.STATE_CONNECTING -> 2
        Call.STATE_HOLDING -> 3
        else -> 4
    }

    val sorted: List<Call> get() = calls.sortedBy { rank(it) }
    val ringing: Call? get() = calls.firstOrNull { it.state == Call.STATE_RINGING }
    val active: Call? get() = calls.firstOrNull { it.state == Call.STATE_ACTIVE }
}

object Util {
    @Suppress("DEPRECATION")
    fun smsManager(c: Context): SmsManager =
        if (Build.VERSION.SDK_INT >= 31) c.getSystemService(SmsManager::class.java) else SmsManager.getDefault()

    /** 번호 비교용: 숫자만 남겨 뒤 8자리 (+82 / 010 같은 표기 차이를 무시) */
    fun tail(n: String): String = n.filter { it.isDigit() }.takeLast(8).ifEmpty { n }

    /** 연락처 사진 (없으면 null) */
    fun photo(c: Context, number: String): Bitmap? = try {
        if (number.isEmpty()) null else {
            val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
            val p = c.contentResolver.query(uri, arrayOf(ContactsContract.PhoneLookup.PHOTO_THUMBNAIL_URI), null, null, null)
                ?.use { if (it.moveToFirst()) it.getString(0) else null }
            if (p == null) null else c.contentResolver.openInputStream(Uri.parse(p))?.use { BitmapFactory.decodeStream(it) }
        }
    } catch (e: Exception) { null }

    fun number(c: Call): String = c.details.handle?.schemeSpecificPart ?: ""

    fun notifyMessage(ctx: Context, addr: String, text: String) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("sms", "문자", NotificationManager.IMPORTANCE_HIGH))
        val open = Intent(ctx, MainActivity::class.java).putExtra("page", "assets/phone.html#sms/" + Uri.encode(addr))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pi = PendingIntent.getActivity(ctx, addr.hashCode(), open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        // 전화가 울리는 중이면 문자 알림음은 내지 않는다 (벨소리와 겹침 방지)
        val ringing = try { CallHolder.ringing != null } catch (e: Exception) { false }
        nm.notify(addr.hashCode(), NotificationCompat.Builder(ctx, "sms").setSmallIcon(android.R.drawable.sym_action_chat)
            .setContentTitle(contactName(ctx, addr) ?: addr).setContentText(text)
            .setAutoCancel(true).setContentIntent(pi).setSilent(ringing).build())
    }

    fun contactName(c: Context, number: String): String? = try {
        val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
        c.contentResolver.query(uri, arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
    } catch (e: Exception) { null }
}
