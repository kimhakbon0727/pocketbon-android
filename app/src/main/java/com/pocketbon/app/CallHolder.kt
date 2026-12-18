package com.pocketbon.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import android.telecom.Call
import android.telecom.InCallService
import android.telephony.SmsManager
import androidx.core.app.NotificationCompat

object CallHolder {
    var call: Call? = null
    var service: InCallService? = null
    var onChange: (() -> Unit)? = null
}

object Util {
    @Suppress("DEPRECATION")
    fun smsManager(c: Context): SmsManager =
        if (Build.VERSION.SDK_INT >= 31) c.getSystemService(SmsManager::class.java) else SmsManager.getDefault()

    fun notifyMessage(ctx: Context, addr: String, text: String) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("sms", "문자", NotificationManager.IMPORTANCE_HIGH))
        val open = Intent(ctx, MainActivity::class.java).putExtra("page", "assets/phone.html#sms/" + Uri.encode(addr))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pi = PendingIntent.getActivity(ctx, addr.hashCode(), open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        nm.notify(addr.hashCode(), NotificationCompat.Builder(ctx, "sms").setSmallIcon(android.R.drawable.sym_action_chat)
            .setContentTitle(contactName(ctx, addr) ?: addr).setContentText(text)
            .setAutoCancel(true).setContentIntent(pi).build())
    }

    fun contactName(c: Context, number: String): String? = try {
        val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
        c.contentResolver.query(uri, arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
    } catch (e: Exception) { null }
}
