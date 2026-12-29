package com.pocketbon.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import androidx.core.app.NotificationCompat

@Suppress("DEPRECATION")
class CallService : InCallService() {
    private var ringtone: Ringtone? = null
    private val cb = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) {
            // 다른 통화의 상태가 바뀌어도, 걸려 오는 전화가 남아 있으면 벨소리는 계속 울린다
            if (state != Call.STATE_RINGING) syncRing()
            if (state == Call.STATE_ACTIVE) Recorder.maybeStart(this@CallService, call) else syncRec()
            CallHolder.onChange?.invoke()
        }
    }

    override fun onCreate() { super.onCreate(); CallHolder.service = this }
    override fun onDestroy() { CallHolder.service = null; stopRing(); Recorder.stop(); super.onDestroy() }

    override fun onCallAudioStateChanged(audioState: CallAudioState?) { CallHolder.onChange?.invoke() }

    override fun onCallAdded(call: Call) {
        // 차단한 번호의 전화는 화면·벨소리 없이 바로 거절하고 기록만 남긴다
        if (call.state == Call.STATE_RINGING) {
            val blockedNum = Util.number(call)
            if (BlockStore.isBlocked(this, blockedNum, true)) {
                try { call.reject(false, null) } catch (e: Exception) {}
                BlockStore.log(this, "call", blockedNum, "")
                return
            }
        }
        call.registerCallback(cb)
        val ui = Intent(this, InCallActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (call.state == Call.STATE_RINGING) {
            // 이미 통화 중에 온 전화(통화 대기)면 벨소리 대신 짧은 알림만
            val waiting = calls.any { it != call && it.state != Call.STATE_RINGING && it.state != Call.STATE_DISCONNECTED }
            startRing(waiting)
            val nm = getSystemService(NotificationManager::class.java)
            nm.deleteNotificationChannel("call")  // 예전 채널(기본 소리·진동 포함) 정리
            // 소리·진동은 앱이 직접 처리하므로 채널은 무음 → 벨소리와 알림음이 겹치지 않는다
            nm.createNotificationChannel(NotificationChannel("call_ring", "수신 전화", NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null); enableVibration(false)
            })
            val pi = PendingIntent.getActivity(this, 0, ui, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val fl = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            // 받기: 통화 화면을 열면서 받는다 / 거절: 화면 없이 바로 거절
            val answerPi = PendingIntent.getActivity(this, 11, Intent(this, InCallActivity::class.java)
                .putExtra("act", "answer").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), fl)
            val rejectPi = PendingIntent.getBroadcast(this, 12, Intent(this, CallActionReceiver::class.java).setAction("pb.reject"), fl)
            val num = Util.number(call)
            nm.notify(1, NotificationCompat.Builder(this, "call_ring")
                .setSmallIcon(android.R.drawable.sym_call_incoming)
                .setContentTitle("수신 전화").setContentText(Util.contactName(this, num) ?: num)
                .setCategory(NotificationCompat.CATEGORY_CALL).setPriority(NotificationCompat.PRIORITY_HIGH)
                .setSilent(true)
                .addAction(0, "받기", answerPi).addAction(0, "거절", rejectPi)
                .setFullScreenIntent(pi, true).setOngoing(true).build())
        }
        try { startActivity(ui) } catch (e: Exception) {}
        CallHolder.onChange?.invoke()
    }

    override fun onCallRemoved(call: Call) {
        call.unregisterCallback(cb)
        syncRing()
        syncRec()
        CallHolder.onChange?.invoke()
    }

    /** 연결 중인 통화가 하나도 없으면 녹음을 끝낸다 */
    private fun syncRec() {
        if (calls.none { it.state == Call.STATE_ACTIVE || it.state == Call.STATE_HOLDING }) Recorder.stop()
    }

    /** 걸려 오는 전화가 더 없으면 벨소리·진동·알림을 멈춘다 */
    private fun syncRing() {
        if (calls.none { it.state == Call.STATE_RINGING }) {
            stopRing()
            getSystemService(NotificationManager::class.java).cancel(1)
        }
    }

    private fun vibrator(): Vibrator? = getSystemService(Vibrator::class.java)?.takeIf { it.hasVibrator() }

    private fun vibrate(effect: VibrationEffect) {
        try {
            vibrator()?.vibrate(effect, AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
        } catch (e: Exception) {}
    }

    /**
     * 벨소리 모드에 맞춰 울린다.
     * 소리 모드: 벨소리 (+ 시스템 '벨소리와 함께 진동'이 켜져 있으면 진동)
     * 진동 모드: 진동만 / 무음 모드: 아무것도 안 함
     */
    private fun startRing(waiting: Boolean) {
        stopRing()
        val mode = getSystemService(AudioManager::class.java).ringerMode
        if (mode == AudioManager.RINGER_MODE_SILENT) return
        if (waiting) {
            if (mode == AudioManager.RINGER_MODE_NORMAL) {
                ringtone = RingtoneManager.getRingtone(this, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))?.also {
                    it.audioAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_COMMUNICATION_REQUEST)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
                    it.play()
                }
            }
            vibrate(VibrationEffect.createOneShot(400, VibrationEffect.DEFAULT_AMPLITUDE))
            return
        }
        val vibWithRing = try { Settings.System.getInt(contentResolver, "vibrate_when_ringing", 0) == 1 } catch (e: Exception) { false }
        if (mode == AudioManager.RINGER_MODE_NORMAL) {
            try {
                ringtone = RingtoneManager.getRingtone(this, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE))?.also {
                    it.audioAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
                    it.isLooping = true
                    it.play()
                }
            } catch (e: Exception) {}
        }
        if (mode == AudioManager.RINGER_MODE_VIBRATE || vibWithRing) {
            vibrate(VibrationEffect.createWaveform(longArrayOf(0, 800, 800), 0))
        }
    }

    private fun stopRing() {
        try { ringtone?.stop() } catch (e: Exception) {}
        ringtone = null
        try { vibrator()?.cancel() } catch (e: Exception) {}
    }
}

/** 수신 알림의 '거절' 버튼 */
class CallActionReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.action == "pb.reject") try { CallHolder.ringing?.reject(false, null) } catch (e: Exception) {}
    }
}
