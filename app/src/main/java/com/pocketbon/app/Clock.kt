package com.pocketbon.app

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** 알람 목록 / 실행 중인 타이머 예약 목록 저장소 */
object ClockStore {
    private fun sp(c: Context) = c.getSharedPreferences("pb_clock", Context.MODE_PRIVATE)
    private fun arr(c: Context, k: String) = try { JSONArray(sp(c).getString(k, "[]")) } catch (e: Exception) { JSONArray() }
    fun alarms(c: Context) = arr(c, "alarms")
    fun saveAlarms(c: Context, a: JSONArray) { sp(c).edit().putString("alarms", a.toString()).apply() }
    fun timers(c: Context) = arr(c, "timers")
    fun saveTimers(c: Context, a: JSONArray) { sp(c).edit().putString("timers", a.toString()).apply() }
    fun removeTimer(c: Context, id: Int) {
        val t = timers(c); val keep = JSONArray()
        for (i in 0 until t.length()) if (t.getJSONObject(i).getInt("id") != id) keep.put(t.getJSONObject(i))
        saveTimers(c, keep)
    }
}

/** 예약 도우미. requestCode: 알람=id, 타이머=100000+id, 다시알림=200000+id */
object Clock {
    private fun pi(c: Context, code: Int, kind: String, id: Int, label: String, vib: Boolean, snooze: Boolean, snoozed: Boolean): PendingIntent =
        PendingIntent.getBroadcast(c, code,
            Intent(c, AlarmReceiver::class.java).putExtra("kind", kind).putExtra("id", id).putExtra("label", label)
                .putExtra("vib", vib).putExtra("snooze", snooze).putExtra("snoozed", snoozed),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    fun set(c: Context, code: Int, at: Long, kind: String, id: Int, label: String, vib: Boolean, snooze: Boolean, snoozed: Boolean = false) {
        val am = c.getSystemService(AlarmManager::class.java)
        val p = pi(c, code, kind, id, label, vib, snooze, snoozed)
        val show = PendingIntent.getActivity(c, 9, Intent(c, MainActivity::class.java).putExtra("page", "assets/clock.html"),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        try { am.setAlarmClock(AlarmManager.AlarmClockInfo(at, show), p) }
        catch (e: SecurityException) { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p) }
    }

    fun cancel(c: Context, code: Int) {
        c.getSystemService(AlarmManager::class.java).cancel(pi(c, code, "alarm", 0, "", false, false, false))
    }

    fun days(o: JSONObject): List<Int> {
        val d = o.optJSONArray("days") ?: return emptyList()
        return (0 until d.length()).map { d.getInt(it) }
    }

    /** 다음 울릴 시각. days: 0=일 … 6=토, 비어 있으면 한 번만 */
    fun nextAt(h: Int, m: Int, days: List<Int>, from: Long = System.currentTimeMillis()): Long {
        val c = Calendar.getInstance().apply {
            timeInMillis = from; set(Calendar.HOUR_OF_DAY, h); set(Calendar.MINUTE, m); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        for (i in 0..7) {
            if (c.timeInMillis > from && (days.isEmpty() || days.contains(c.get(Calendar.DAY_OF_WEEK) - 1))) return c.timeInMillis
            c.add(Calendar.DAY_OF_MONTH, 1)
        }
        return c.timeInMillis
    }

    fun schedAlarm(c: Context, o: JSONObject) {
        val id = o.getInt("id")
        set(c, id, nextAt(o.getInt("h"), o.getInt("m"), days(o)), "alarm", id,
            o.optString("label"), o.optBoolean("vib", true), o.optBoolean("snooze", true))
    }

    /** 저장/켜기/끄기 후 예약 상태를 맞춘다 */
    fun sync(c: Context, o: JSONObject) {
        val id = o.getInt("id")
        cancel(c, 200000 + id)
        if (o.optBoolean("on")) schedAlarm(c, o) else cancel(c, id)
    }

    /** 재부팅·앱 업데이트·시간 변경 뒤 전체 재예약 */
    fun rescheduleAll(c: Context) {
        val a = ClockStore.alarms(c)
        for (i in 0 until a.length()) { val o = a.getJSONObject(i); if (o.optBoolean("on")) schedAlarm(c, o) }
        val t = ClockStore.timers(c); val keep = JSONArray(); val now = System.currentTimeMillis()
        for (i in 0 until t.length()) {
            val o = t.getJSONObject(i)
            if (o.getLong("at") > now) {
                keep.put(o)
                set(c, 100000 + o.getInt("id"), o.getLong("at"), "timer", o.getInt("id"), o.optString("label"), true, false)
            }
        }
        ClockStore.saveTimers(c, keep)
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val kind = i.getStringExtra("kind") ?: "alarm"
        val id = i.getIntExtra("id", 0)
        if (kind == "alarm" && !i.getBooleanExtra("snoozed", false)) {
            val a = ClockStore.alarms(c); var ok = false
            for (n in 0 until a.length()) {
                val o = a.getJSONObject(n)
                if (o.getInt("id") == id && o.optBoolean("on")) {
                    ok = true
                    if (Clock.days(o).isNotEmpty()) Clock.schedAlarm(c, o) else o.put("on", false)  // 반복 알람은 다음 회차 예약, 1회 알람은 끔
                }
            }
            if (!ok) return
            ClockStore.saveAlarms(c, a)
        }
        if (kind == "timer") ClockStore.removeTimer(c, id)
        ContextCompat.startForegroundService(c, Intent(c, RingService::class.java).putExtras(i))
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { Clock.rescheduleAll(c) }
}

/** 소리·진동·알림을 담당. 앱이 꺼져 있어도 울린다 */
class RingService : Service() {
    companion object { var onEnd: (() -> Unit)? = null }
    private var player: MediaPlayer? = null
    private val h = Handler(Looper.getMainLooper())

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, f: Int, s: Int): Int {
        if (i == null) { stopSelf(); return START_NOT_STICKY }
        when (i.action) {
            "pb.dismiss" -> stopAll()
            "pb.snooze" -> {
                val id = i.getIntExtra("id", 0)
                Clock.set(this, 200000 + id, System.currentTimeMillis() + 5 * 60_000L, "alarm", id,
                    i.getStringExtra("label") ?: "", i.getBooleanExtra("vib", true), true, true)
                stopAll()
            }
            else -> start(i)
        }
        return START_NOT_STICKY
    }

    private fun start(i: Intent) {
        val timer = i.getStringExtra("kind") == "timer"
        val label = i.getStringExtra("label") ?: ""
        val canSnooze = !timer && i.getBooleanExtra("snooze", true)
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("ring", "알람·타이머", NotificationManager.IMPORTANCE_HIGH).apply { setSound(null, null); enableVibration(false) })
        val fl = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val full = PendingIntent.getActivity(this, 1, Intent(this, RingActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtras(i), fl)
        val dis = PendingIntent.getService(this, 2, Intent(this, RingService::class.java).setAction("pb.dismiss"), fl)
        val text = label.ifEmpty { if (timer) "타이머가 종료되었습니다" else SimpleDateFormat("a h:mm", Locale.KOREA).format(Date()) }
        val b = NotificationCompat.Builder(this, "ring").setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(if (timer) "타이머" else "알람").setContentText(text)
            .setCategory(NotificationCompat.CATEGORY_ALARM).setPriority(NotificationCompat.PRIORITY_HIGH)
            .setOngoing(true).setFullScreenIntent(full, true).setContentIntent(full)
            .addAction(0, if (timer) "종료" else "해제", dis)
        if (canSnooze) b.addAction(0, "5분 후 다시", PendingIntent.getService(this, 3, Intent(this, RingService::class.java).setAction("pb.snooze").putExtras(i), fl))
        startForeground(77, b.build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)

        try {
            val uri = RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            player?.release()
            player = MediaPlayer().apply {
                setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                setDataSource(this@RingService, uri)
                isLooping = true
                prepare(); start()
            }
        } catch (e: Exception) {}
        if (i.getBooleanExtra("vib", true)) {
            try { getSystemService(Vibrator::class.java).vibrate(VibrationEffect.createWaveform(longArrayOf(0, 700, 500), 0)) } catch (e: Exception) {}
        }
        h.removeCallbacksAndMessages(null)
        h.postDelayed({ stopAll() }, 5 * 60_000L)   // 5분간 울리고 자동 종료
    }

    private fun stopAll() {
        h.removeCallbacksAndMessages(null)
        try { player?.stop(); player?.release() } catch (e: Exception) {}
        player = null
        try { getSystemService(Vibrator::class.java).cancel() } catch (e: Exception) {}
        onEnd?.invoke()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() { try { player?.release() } catch (e: Exception) {}; super.onDestroy() }
}

/** 잠금화면 위에 뜨는 알람/타이머 화면 */
class RingActivity : AppCompatActivity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        setShowWhenLocked(true); setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val timer = intent.getStringExtra("kind") == "timer"
        val label = intent.getStringExtra("label") ?: ""
        val d = resources.displayMetrics.density
        fun tv(t: String, sp: Float, col: Int) = TextView(this).apply { text = t; textSize = sp; setTextColor(col); gravity = Gravity.CENTER }
        fun btn(t: String, bg: Int, act: String) = Button(this).apply {
            text = t; setTextColor(Color.WHITE); setBackgroundColor(bg)
            setOnClickListener { send(act) }
            layoutParams = LinearLayout.LayoutParams(-1, (64 * d).toInt()).apply { topMargin = (16 * d).toInt() }
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            setBackgroundColor(0xFF0F0F1A.toInt()); setPadding((32 * d).toInt(), 0, (32 * d).toInt(), 0)
        }
        root.addView(tv(if (timer) "타이머" else "알람", 20f, 0xFF9090B0.toInt()))
        root.addView(tv(SimpleDateFormat("a h:mm", Locale.KOREA).format(Date()), 56f, Color.WHITE))
        if (label.isNotEmpty()) root.addView(tv(label, 22f, Color.WHITE))
        if (!timer && intent.getBooleanExtra("snooze", true)) root.addView(btn("5분 후 다시 알림", 0xFF252540.toInt(), "pb.snooze"))
        root.addView(btn(if (timer) "종료" else "해제", 0xFF7C6FFF.toInt(), "pb.dismiss"))
        setContentView(root)
        RingService.onEnd = { finish() }
    }

    private fun send(action: String) {
        startService(Intent(this, RingService::class.java).setAction(action).putExtras(intent))
        finish()
    }

    override fun onDestroy() { RingService.onEnd = null; super.onDestroy() }
}
