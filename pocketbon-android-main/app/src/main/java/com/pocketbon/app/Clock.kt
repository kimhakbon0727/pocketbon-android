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
import android.net.Uri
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

/** 울림 한 건의 설정. 알람 예약 인텐트와 울림 서비스 사이에 extra 로 전달된다 */
data class Ring(
    val kind: String, val id: Int, val label: String,
    val sound: Boolean = true, val vib: Boolean = true,
    val snooze: Boolean = true, val snoozeMin: Int = 5, val snoozeMax: Int = 3,
    val snoozeCount: Int = 0,         // 지금까지 다시 알림을 쓴 횟수 (0 = 처음 울림)
    val soundUri: String = "",        // 빈 값 = 기본 알람음
    val vol: Int = 100,               // 소리 크기 10~100 (%)
    val rise: Boolean = false         // 점점 커지는 소리
) {
    /** 알람이면서 다시 알림이 켜져 있고 남은 횟수가 있을 때만 */
    val canSnooze get() = kind == "alarm" && snooze && snoozeCount < snoozeMax
    val remaining get() = (snoozeMax - snoozeCount).coerceAtLeast(0)

    fun put(i: Intent): Intent = i.putExtra("kind", kind).putExtra("id", id).putExtra("label", label)
        .putExtra("sound", sound).putExtra("vib", vib).putExtra("snooze", snooze)
        .putExtra("snoozeMin", snoozeMin).putExtra("snoozeMax", snoozeMax).putExtra("snoozeCount", snoozeCount)
        .putExtra("soundUri", soundUri).putExtra("vol", vol).putExtra("rise", rise)

    companion object {
        fun from(i: Intent) = Ring(
            i.getStringExtra("kind") ?: "alarm", i.getIntExtra("id", 0), i.getStringExtra("label") ?: "",
            i.getBooleanExtra("sound", true), i.getBooleanExtra("vib", true), i.getBooleanExtra("snooze", true),
            i.getIntExtra("snoozeMin", 5), i.getIntExtra("snoozeMax", 3), i.getIntExtra("snoozeCount", 0),
            i.getStringExtra("soundUri") ?: "", i.getIntExtra("vol", 100), i.getBooleanExtra("rise", false))

        fun ofAlarm(o: JSONObject) = Ring("alarm", o.getInt("id"), o.optString("label"),
            o.optBoolean("sound", true), o.optBoolean("vib", true), o.optBoolean("snooze", true),
            o.optInt("snoozeMin", 5).coerceIn(1, 60), o.optInt("snoozeMax", 3).coerceIn(1, 99),
            0, o.optString("soundUri", ""), o.optInt("vol", 100).coerceIn(10, 100), o.optBoolean("rise", false))
    }
}

/** 예약 도우미. requestCode: 알람=id, 타이머=100000+id, 다시알림=200000+id */
object Clock {
    private fun pi(c: Context, code: Int, r: Ring): PendingIntent =
        PendingIntent.getBroadcast(c, code, r.put(Intent(c, AlarmReceiver::class.java)),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    fun set(c: Context, code: Int, at: Long, r: Ring) {
        val am = c.getSystemService(AlarmManager::class.java)
        val p = pi(c, code, r)
        val show = PendingIntent.getActivity(c, 9, Intent(c, MainActivity::class.java).putExtra("page", "assets/clock.html"),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        try { am.setAlarmClock(AlarmManager.AlarmClockInfo(at, show), p) }
        catch (e: SecurityException) { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p) }
    }

    fun cancel(c: Context, code: Int) {
        c.getSystemService(AlarmManager::class.java).cancel(pi(c, code, Ring("alarm", 0, "")))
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
        set(c, id, nextAt(o.getInt("h"), o.getInt("m"), days(o)), Ring.ofAlarm(o))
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
                set(c, 100000 + o.getInt("id"), o.getLong("at"), Ring("timer", o.getInt("id"), o.optString("label"), snooze = false))
            }
        }
        ClockStore.saveTimers(c, keep)
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val r = Ring.from(i)
        val kind = r.kind
        val id = r.id
        if (kind == "alarm" && r.snoozeCount == 0) {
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
    private var cur: Ring? = null

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, f: Int, s: Int): Int {
        if (i == null) { stopSelf(); return START_NOT_STICKY }
        when (i.action) {
            "pb.dismiss" -> stopAll()
            "pb.snooze" -> {
                snoozeOf(Ring.from(i))
                stopAll()
            }
            else -> start(i)
        }
        return START_NOT_STICKY
    }

    /** 설정한 횟수를 넘기면 다시 알림을 예약하지 않는다 */
    private fun snoozeOf(r: Ring) {
        if (r.canSnooze)
            Clock.set(this, 200000 + r.id, System.currentTimeMillis() + r.snoozeMin * 60_000L, r.copy(snoozeCount = r.snoozeCount + 1))
    }

    private fun start(i: Intent) {
        h.removeCallbacksAndMessages(null)   // 이전 울림의 타이머·소리 키우기 정리 (아래에서 새로 건다)
        val r = Ring.from(i)
        cur = r
        val timer = r.kind == "timer"
        val label = r.label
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
        if (r.canSnooze) b.addAction(0, "${r.snoozeMin}분 후 다시", PendingIntent.getService(this, 3, Intent(this, RingService::class.java).setAction("pb.snooze").putExtras(i), fl))
        startForeground(77, b.build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)

        // 소리와 진동은 각각 따로 켜고 끈다
        if (r.sound) {
            try {
                val def = RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                player?.release()
                // 고른 알람음이 지워졌거나 열 수 없으면 기본 알람음으로
                player = try { makePlayer(if (r.soundUri.isEmpty()) def else Uri.parse(r.soundUri)) } catch (e: Exception) { makePlayer(def) }
                val vmax = r.vol / 100f
                if (r.rise) {          // 점점 커지는 소리: 30초에 걸쳐 설정한 크기까지
                    player?.setVolume(vmax * .05f, vmax * .05f)
                    val t0 = System.currentTimeMillis()
                    h.post(object : Runnable {
                        override fun run() {
                            val p = player ?: return
                            val f = ((System.currentTimeMillis() - t0) / 30_000f).coerceIn(.05f, 1f)
                            try { p.setVolume(vmax * f, vmax * f) } catch (e: Exception) { return }
                            if (f < 1f) h.postDelayed(this, 500)
                        }
                    })
                } else player?.setVolume(vmax, vmax)
            } catch (e: Exception) {}
        }
        if (r.vib) {
            try {
                @Suppress("DEPRECATION")
                getSystemService(Vibrator::class.java).vibrate(VibrationEffect.createWaveform(longArrayOf(0, 700, 500), 0),
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            } catch (e: Exception) {}
        }
        // 5분간 울리고 자동 종료. 다시 알림 횟수가 남아 있으면 그대로 다시 알림 예약
        h.postDelayed({ cur?.let { snoozeOf(it) }; stopAll() }, 5 * 60_000L)
    }

    private fun makePlayer(uri: Uri) = MediaPlayer().apply {
        setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
        setDataSource(this@RingService, uri)
        isLooping = true
        prepare(); start()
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
        val r = Ring.from(intent)
        val timer = r.kind == "timer"
        val label = r.label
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
        if (r.canSnooze) root.addView(btn("${r.snoozeMin}분 후 다시 알림 (${r.remaining}회 남음)", 0xFF252540.toInt(), "pb.snooze"))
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
