package com.pocketbon.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.media.Ringtone
import android.media.RingtoneManager
import android.telecom.Call
import android.telecom.InCallService
import androidx.core.app.NotificationCompat

class CallService : InCallService() {
    private var ringtone: Ringtone? = null
    private val cb = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) {
            if (state != Call.STATE_RINGING) stopRing()
            CallHolder.onChange?.invoke()
        }
    }

    override fun onCreate() { super.onCreate(); CallHolder.service = this }
    override fun onDestroy() { CallHolder.service = null; stopRing(); super.onDestroy() }

    override fun onCallAdded(call: Call) {
        CallHolder.call = call
        call.registerCallback(cb)
        val ui = Intent(this, InCallActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (call.state == Call.STATE_RINGING) {
            ringtone = RingtoneManager.getRingtone(this, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE))?.also { it.play() }
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel("call", "수신 전화", NotificationManager.IMPORTANCE_HIGH))
            val pi = PendingIntent.getActivity(this, 0, ui, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val num = call.details.handle?.schemeSpecificPart ?: ""
            nm.notify(1, NotificationCompat.Builder(this, "call")
                .setSmallIcon(android.R.drawable.sym_call_incoming)
                .setContentTitle("수신 전화").setContentText(Util.contactName(this, num) ?: num)
                .setCategory(NotificationCompat.CATEGORY_CALL).setPriority(NotificationCompat.PRIORITY_HIGH)
                .setFullScreenIntent(pi, true).setOngoing(true).build())
        }
        try { startActivity(ui) } catch (e: Exception) {}
        CallHolder.onChange?.invoke()
    }

    override fun onCallRemoved(call: Call) {
        call.unregisterCallback(cb)
        stopRing()
        getSystemService(NotificationManager::class.java).cancel(1)
        if (CallHolder.call == call) CallHolder.call = null
        CallHolder.onChange?.invoke()
    }

    private fun stopRing() { ringtone?.stop(); ringtone = null }
}
