package com.pocketbon.app

import android.app.Service
import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.provider.Telephony

class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val msgs = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        val addr = msgs.firstOrNull()?.originatingAddress ?: return
        val body = msgs.joinToString("") { it.messageBody ?: "" }
        // 차단한 번호의 문자는 받은 문자함에 넣지 않고 차단 기록에만 남긴다 (알림 없음)
        if (BlockStore.isBlocked(ctx, addr, false)) { BlockStore.log(ctx, "sms", addr, body.take(200)); return }
        val v = ContentValues().apply {
            put(Telephony.Sms.ADDRESS, addr); put(Telephony.Sms.BODY, body)
            put(Telephony.Sms.DATE, System.currentTimeMillis()); put(Telephony.Sms.READ, 0)
        }
        try { ctx.contentResolver.insert(Telephony.Sms.Inbox.CONTENT_URI, v) } catch (e: Exception) {}
        Util.notifyMessage(ctx, addr, body)
    }
}

class RespondViaMessageService : Service() { override fun onBind(i: Intent?): IBinder? = null }
