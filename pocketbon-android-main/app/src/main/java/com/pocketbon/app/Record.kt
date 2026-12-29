package com.pocketbon.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import android.telecom.Call
import androidx.core.app.NotificationCompat
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 통화 자동 녹음 설정 · 파일 · 재생 */
object Recorder {
    @Volatile var active = false        // 지금 녹음 중인지
    @Volatile var playing = ""          // 재생 중인 파일 이름 (없으면 빈 문자열)
    private var player: MediaPlayer? = null

    private fun sp(c: Context) = c.getSharedPreferences("pb_rec", Context.MODE_PRIVATE)
    fun enabled(c: Context) = sp(c).getBoolean("auto", false)
    fun setEnabled(c: Context, on: Boolean) { sp(c).edit().putBoolean("auto", on).apply() }

    fun dir(c: Context): File = File(c.filesDir, "recordings").also { it.mkdirs() }

    /** 통화가 연결되면 호출: 자동 녹음 설정이 켜져 있을 때만 녹음 시작 */
    fun maybeStart(c: Context, call: Call) {
        if (!enabled(c) || active) return
        start(c, Util.number(call))
    }

    /** 설정과 상관없이 지금 바로 녹음 시작 (통화 화면의 녹음 버튼). 마이크 권한이 없으면 false */
    fun start(c: Context, number: String): Boolean {
        if (active) return true
        if (c.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return false
        return try {
            c.startForegroundService(Intent(c, RecordService::class.java).putExtra("number", number))
            active = true
            true
        } catch (e: Exception) { false }
    }

    fun stop() {
        active = false
        RecordService.instance?.finish()
    }

    fun play(c: Context, name: String): Boolean {
        stopPlay()
        val f = File(dir(c), File(name).name)
        if (!f.exists()) return false
        return try {
            val mp = MediaPlayer()
            mp.setDataSource(f.absolutePath)
            mp.setOnCompletionListener { stopPlay() }
            mp.prepare()
            mp.start()
            player = mp
            playing = f.name
            true
        } catch (e: Exception) { stopPlay(); false }
    }

    fun stopPlay() {
        try { player?.stop() } catch (e: Exception) {}
        try { player?.release() } catch (e: Exception) {}
        player = null
        playing = ""
    }

    fun delete(c: Context, name: String): Boolean {
        val f = File(dir(c), File(name).name)
        if (f.name == playing) stopPlay()
        return f.delete()
    }
}

/** 통화 중 마이크로 녹음하는 포그라운드 서비스 */
@Suppress("DEPRECATION")
class RecordService : Service() {
    companion object { @Volatile var instance: RecordService? = null }

    private var rec: MediaRecorder? = null
    private var file: File? = null

    override fun onBind(i: Intent?): IBinder? = null

    override fun onCreate() { super.onCreate(); instance = this }

    override fun onStartCommand(i: Intent?, flags: Int, startId: Int): Int {
        // startForegroundService 로 시작됐으므로 곧바로 알림을 띄워야 한다
        if (!goForeground()) { stopSelf(); return START_NOT_STICKY }
        if (rec == null) start(i?.getStringExtra("number") ?: "")
        return START_NOT_STICKY
    }

    private fun goForeground(): Boolean = try {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("rec", "통화 녹음", NotificationManager.IMPORTANCE_LOW))
        val n: Notification = NotificationCompat.Builder(this, "rec")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("통화 녹음 중").setOngoing(true).setSilent(true).build()
        if (Build.VERSION.SDK_INT >= 30) startForeground(7, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        else startForeground(7, n)
        true
    } catch (e: Exception) { false }

    private fun start(number: String) {
        val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val safe = number.filter { it.isDigit() || it == '+' }.ifEmpty { "unknown" }
        val f = File(Recorder.dir(this), ts + "_" + safe + ".m4a")
        try {
            val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(this) else MediaRecorder()
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioEncodingBitRate(64000)
            r.setAudioSamplingRate(16000)
            r.setOutputFile(f.absolutePath)
            r.prepare()
            r.start()
            rec = r
            file = f
            Recorder.active = true
        } catch (e: Exception) {
            try { f.delete() } catch (x: Exception) {}
            finish()
        }
    }

    /** 녹음을 끝내고 파일을 저장한 뒤 서비스 종료 */
    fun finish() {
        val r = rec
        val f = file
        rec = null
        file = null
        Recorder.active = false
        if (r != null) {
            try { r.stop() } catch (e: Exception) { f?.delete() }   // 녹음된 내용이 거의 없으면 stop() 이 예외를 던진다
            try { r.release() } catch (e: Exception) {}
            if (f != null && f.exists() && f.length() < 2048) f.delete()
        }
        try { stopForeground(STOP_FOREGROUND_REMOVE) } catch (e: Exception) {}
        stopSelf()
    }

    override fun onDestroy() {
        if (rec != null) finish()
        instance = null
        super.onDestroy()
    }
}
