package com.pocketbon.app

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.telecom.Call
import android.telecom.CallAudioState
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

@Suppress("DEPRECATION")
class InCallActivity : AppCompatActivity() {
    private companion object {
        const val BG = 0xFF0F0F1A.toInt(); const val SURF = 0xFF1A1A2E.toInt(); const val SURF2 = 0xFF252540.toInt()
        const val ACC = 0xFF7C6FFF.toInt(); const val OK = 0xFF2FBF6C.toInt(); const val DN = 0xFFE5534B.toInt()
        const val SUB = 0xFF9090B0.toInt()
    }

    private lateinit var box: LinearLayout        // 통화 카드들 (통화 대기 시 2개 이상)
    private lateinit var pad: LinearLayout        // 키패드 영역
    private lateinit var typed: TextView          // 키패드로 누른 숫자 표시
    private lateinit var ctrl: LinearLayout       // 키패드 / 음소거 / 스피커
    private lateinit var btnPad: Button
    private lateinit var btnMute: Button
    private lateinit var btnSpk: Button
    private lateinit var btnRec: Button
    private lateinit var ctrl2: LinearLayout       // 녹음 버튼 줄
    private var routeBeforeRec: Int? = null        // 녹음 켜기 전 소리 경로 (멈출 때 되돌린다)
    private var padOpen = false
    private var heldKey: Char? = null
    private val handler = Handler(Looper.getMainLooper())
    private val timers = mutableListOf<Pair<TextView, Call>>()     // 통화 시간을 매초 갱신할 글자들
    private val tick = object : Runnable { override fun run() { updateTimers(); refreshCtrl(); handler.postDelayed(this, 1000) } }
    private val names = HashMap<String, String?>()
    private val photos = HashMap<String, android.graphics.Bitmap?>()
    private val d by lazy { resources.displayMetrics.density }
    private fun dp(v: Int) = (v * d).toInt()

    private fun shape(color: Int, radiusDp: Int = 28, oval: Boolean = false) = GradientDrawable().apply {
        setColor(color)
        if (oval) shape = GradientDrawable.OVAL else cornerRadius = dp(radiusDp).toFloat()
    }

    private fun button(t: String, bg: Int, weight: Float = 1f, onClick: () -> Unit) = Button(this).apply {
        text = t; setTextColor(Color.WHITE); background = shape(bg); isAllCaps = false; stateListAnimator = null
        setOnClickListener { onClick() }
        layoutParams = LinearLayout.LayoutParams(0, dp(52), weight).apply { setMargins(dp(4), dp(4), dp(4), dp(4)) }
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        setShowWhenLocked(true); setTurnScreenOn(true)

        box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        typed = TextView(this).apply { setTextColor(Color.WHITE); textSize = 26f; gravity = Gravity.CENTER; minHeight = dp(40) }
        val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        listOf("123", "456", "789", "*0#").forEach { rowKeys ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
            rowKeys.forEach { k -> row.addView(keyButton(k)) }
            grid.addView(row)
        }
        pad = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; visibility = View.GONE
            setPadding(0, dp(8), 0, dp(8))
            addView(typed); addView(grid)
        }

        btnPad = button("🔢 키패드", SURF2) { togglePad() }
        btnMute = button("🎙️ 음소거", SURF2) { CallHolder.service?.setMuted(!(CallHolder.service?.callAudioState?.isMuted ?: false)) }
        btnSpk = button("🔊 스피커", SURF2) {
            val on = CallHolder.service?.callAudioState?.route == CallAudioState.ROUTE_SPEAKER
            CallHolder.service?.setAudioRoute(if (on) CallAudioState.ROUTE_EARPIECE else CallAudioState.ROUTE_SPEAKER)
        }
        ctrl = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(8), 0, 0)
            addView(btnPad); addView(btnMute); addView(btnSpk)
        }

        btnRec = button("⏺ 녹음 (스피커폰 자동)", SURF2) { toggleRec() }
        ctrl2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; addView(btnRec) }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(16), dp(32), dp(16), dp(24))
            addView(box); addView(pad); addView(ctrl); addView(ctrl2)
        }
        setContentView(ScrollView(this).apply { setBackgroundColor(BG); isFillViewport = true; addView(root) })
        handleIntent(intent)
    }

    override fun onNewIntent(i: Intent) { super.onNewIntent(i); setIntent(i); handleIntent(i) }

    /** 알림의 '받기' 버튼으로 들어온 경우 */
    private fun handleIntent(i: Intent?) {
        if (i != null && i.getStringExtra("act") == "answer") {
            i.removeExtra("act")
            try { CallHolder.ringing?.answer(0) } catch (e: Exception) {}
        }
    }

    /** 키패드 버튼: 누르는 동안 신호음(DTMF)이 나가고, 떼면 멈춘다 (ARS 번호 입력용) */
    @SuppressLint("ClickableViewAccessibility")
    private fun keyButton(k: Char) = Button(this).apply {
        text = k.toString(); textSize = 22f; setTextColor(Color.WHITE); background = shape(SURF, oval = true); stateListAnimator = null
        layoutParams = LinearLayout.LayoutParams(dp(68), dp(68)).apply { setMargins(dp(10), dp(6), dp(10), dp(6)) }
        setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { v.isPressed = true; v.alpha = .6f; pressKey(k) }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { v.isPressed = false; v.alpha = 1f; releaseKey() }
            }
            true
        }
    }

    private fun pressKey(k: Char) {
        val c = CallHolder.active ?: CallHolder.sorted.firstOrNull { it.state == Call.STATE_HOLDING || it.state == Call.STATE_DIALING } ?: return
        releaseKey()
        c.playDtmfTone(k)
        heldKey = k
        typed.text = (typed.text.toString() + k).takeLast(24)
    }

    private fun releaseKey() {
        if (heldKey == null) return
        heldKey = null
        // 상태가 바뀌었을 수 있어 모든 통화에 안전하게 멈춤 신호를 보낸다
        CallHolder.calls.forEach { try { it.stopDtmfTone() } catch (e: Exception) {} }
    }

    /** 녹음 시작: 스피커폰으로 바꿔서 상대 목소리까지 담는다. 녹음 중지: 소리 경로를 원래대로 */
    private fun toggleRec() {
        val svc = CallHolder.service
        if (Recorder.active) {
            Recorder.stop()
            val r = routeBeforeRec
            if (r != null) try { svc?.setAudioRoute(r) } catch (e: Exception) {}
            routeBeforeRec = null
        } else {
            val c = CallHolder.active
            if (c == null) { Toast.makeText(this, "통화가 연결된 뒤에 눌러 주세요", Toast.LENGTH_SHORT).show(); return }
            if (!Recorder.start(this, Util.number(c))) {
                Toast.makeText(this, "마이크 권한을 허용해 주세요 (설정 > 앱 > PocketBon > 권한)", Toast.LENGTH_LONG).show(); return
            }
            val cur = svc?.callAudioState?.route
            if (cur != null && cur != CallAudioState.ROUTE_SPEAKER) {
                routeBeforeRec = cur
                try { svc?.setAudioRoute(CallAudioState.ROUTE_SPEAKER) } catch (e: Exception) {}
            }
        }
        refreshCtrl()
    }

    private fun togglePad() {
        padOpen = !padOpen
        pad.visibility = if (padOpen) View.VISIBLE else View.GONE
        if (!padOpen) typed.text = ""
        refreshCtrl()
    }

    override fun onResume() {
        super.onResume()
        CallHolder.onChange = { runOnUiThread { refresh() } }
        refresh()
        handler.removeCallbacks(tick); handler.post(tick)
    }

    override fun onPause() { releaseKey(); handler.removeCallbacks(tick); CallHolder.onChange = null; super.onPause() }

    private fun fmt(ms: Long): String {
        val s = (ms / 1000).coerceAtLeast(0)
        return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%02d:%02d".format(s / 60, s % 60)
    }

    private fun stateText(c: Call, all: List<Call>): String = when (c.state) {
        Call.STATE_RINGING -> if (all.any { it != c && it.state != Call.STATE_RINGING }) "통화 중 수신" else "수신 중"
        Call.STATE_DIALING, Call.STATE_CONNECTING -> "발신 중…"
        Call.STATE_ACTIVE -> "통화 중 " + fmt(System.currentTimeMillis() - c.details.connectTimeMillis)
        Call.STATE_HOLDING -> "보류 중"
        else -> ""
    }

    private fun updateTimers() {
        val all = CallHolder.sorted
        timers.forEach { (tv, c) -> if (c.state == Call.STATE_ACTIVE) tv.text = stateText(c, all) }
    }

    private fun avatar(name: String?, num: String, sizeDp: Int): View {
        val photo = photos.getOrPut(num) { Util.photo(this, num) }
        val lp = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)).apply { bottomMargin = dp(8); gravity = Gravity.CENTER_HORIZONTAL }
        if (photo != null) return ImageView(this).apply {
            setImageBitmap(photo); scaleType = ImageView.ScaleType.CENTER_CROP
            background = shape(SURF, oval = true); outlineProvider = ViewOutlineProvider.BACKGROUND; clipToOutline = true
            layoutParams = lp
        }
        val ini = (name ?: "").firstOrNull { it.isLetter() }?.toString()?.uppercase() ?: "👤"
        return TextView(this).apply {
            text = ini; gravity = Gravity.CENTER; setTextColor(Color.WHITE); textSize = sizeDp / 2.4f
            background = shape(ACC, oval = true); layoutParams = lp
        }
    }

    private fun card(c: Call, all: List<Call>): View {
        val num = Util.number(c)
        val name = names.getOrPut(num) { if (num.isEmpty()) null else Util.contactName(this, num) }
        val big = c === all.first()
        val others = all.filter { it != c }

        val title = TextView(this).apply {
            setTextColor(Color.WHITE); gravity = Gravity.CENTER; textSize = if (big) 28f else 18f
            text = name ?: num.ifEmpty { "알 수 없음" }
        }
        val sub = TextView(this).apply {
            setTextColor(SUB); gravity = Gravity.CENTER; textSize = 14f
            text = if (name != null) num else ""; visibility = if (name != null) View.VISIBLE else View.GONE
        }
        val st = TextView(this).apply {
            setTextColor(if (c.state == Call.STATE_ACTIVE) OK else SUB); gravity = Gravity.CENTER; textSize = if (big) 17f else 14f
            text = stateText(c, all); setPadding(0, dp(4), 0, dp(14))
        }
        if (c.state == Call.STATE_ACTIVE) timers.add(st to c)

        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val row2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        when (c.state) {
            Call.STATE_RINGING -> {
                row.addView(button(if (others.isNotEmpty()) "받기 (현재 통화 보류)" else "받기", OK) { c.answer(0) })
                row.addView(button("거절", DN) { c.reject(false, null) })
                if (others.isNotEmpty()) row2.addView(button("현재 통화 종료 후 받기", ACC) {
                    others.forEach { try { it.disconnect() } catch (e: Exception) {} }
                    c.answer(0)
                })
            }
            Call.STATE_HOLDING -> {
                row.addView(button("통화 전환", ACC) { c.unhold() })
                row.addView(button("종료", DN) { c.disconnect() })
            }
            else -> {
                if (c.state == Call.STATE_ACTIVE && others.isNotEmpty() && c.details.can(Call.Details.CAPABILITY_HOLD))
                    row.addView(button("보류", SURF2) { c.hold() })
                row.addView(button("종료", DN) { c.disconnect() })
            }
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            if (big) setPadding(0, dp(if (all.size == 1) 24 else 4), 0, dp(8))
            else { background = shape(SURF, 20); setPadding(dp(10), dp(10), dp(10), dp(6)); layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) } }
            addView(avatar(name, num, if (big) 104 else 48)); addView(title); addView(sub); addView(st); addView(row)
            if (row2.childCount > 0) addView(row2)
        }
    }

    private fun refresh() {
        val all = CallHolder.sorted
        if (all.isEmpty()) { finish(); return }
        box.removeAllViews(); timers.clear()
        all.forEach { box.addView(card(it, all)) }
        // 키패드·음소거·스피커는 이미 연결된(또는 거는 중인) 통화가 있을 때만
        val inCall = all.any { it.state != Call.STATE_RINGING }
        ctrl.visibility = if (inCall) View.VISIBLE else View.GONE
        ctrl2.visibility = ctrl.visibility
        if (!inCall && padOpen) togglePad()
        refreshCtrl()
    }

    private fun refreshCtrl() {
        val st = CallHolder.service?.callAudioState
        btnPad.background = shape(if (padOpen) ACC else SURF2); btnPad.text = if (padOpen) "🔢 닫기" else "🔢 키패드"
        btnMute.background = shape(if (st?.isMuted == true) ACC else SURF2)
        btnSpk.background = shape(if (st?.route == CallAudioState.ROUTE_SPEAKER) ACC else SURF2)
        btnRec.background = shape(if (Recorder.active) DN else SURF2)
        btnRec.text = if (Recorder.active) "⏹ 녹음 중지" else "⏺ 녹음 (스피커폰 자동)"
    }
}
