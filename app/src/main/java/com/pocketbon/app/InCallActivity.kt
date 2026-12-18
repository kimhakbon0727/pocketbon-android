package com.pocketbon.app

import android.annotation.SuppressLint
import android.graphics.Color
import android.os.Bundle
import android.telecom.Call
import android.telecom.CallAudioState
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

@Suppress("DEPRECATION")
class InCallActivity : AppCompatActivity() {
    private lateinit var box: LinearLayout        // 통화 카드들 (통화 대기 시 2개 이상)
    private lateinit var pad: LinearLayout        // 키패드 영역
    private lateinit var typed: TextView          // 키패드로 누른 숫자 표시
    private lateinit var ctrl: LinearLayout       // 키패드 / 음소거 / 스피커
    private lateinit var btnPad: Button
    private lateinit var btnMute: Button
    private lateinit var btnSpk: Button
    private var padOpen = false
    private var heldKey: Char? = null
    private val d by lazy { resources.displayMetrics.density }
    private fun dp(v: Int) = (v * d).toInt()

    private fun button(t: String, bg: Int, onClick: () -> Unit) = Button(this).apply {
        text = t; setTextColor(Color.WHITE); setBackgroundColor(bg); isAllCaps = false
        setOnClickListener { onClick() }
        layoutParams = LinearLayout.LayoutParams(0, dp(52), 1f).apply { setMargins(dp(4), dp(4), dp(4), dp(4)) }
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        setShowWhenLocked(true); setTurnScreenOn(true)

        box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        typed = TextView(this).apply { setTextColor(Color.WHITE); textSize = 26f; gravity = Gravity.CENTER; minHeight = dp(40) }
        val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        listOf("123", "456", "789", "*0#").forEach { rowKeys ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            rowKeys.forEach { k -> row.addView(keyButton(k)) }
            grid.addView(row)
        }
        pad = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; visibility = View.GONE
            addView(typed); addView(grid)
        }

        btnPad = button("키패드", 0xFF252540.toInt()) { togglePad() }
        btnMute = button("음소거", 0xFF252540.toInt()) { CallHolder.service?.setMuted(!(CallHolder.service?.callAudioState?.isMuted ?: false)) }
        btnSpk = button("스피커", 0xFF252540.toInt()) {
            val on = CallHolder.service?.callAudioState?.route == CallAudioState.ROUTE_SPEAKER
            CallHolder.service?.setAudioRoute(if (on) CallAudioState.ROUTE_EARPIECE else CallAudioState.ROUTE_SPEAKER)
        }
        ctrl = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(btnPad); addView(btnMute); addView(btnSpk)
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(16), dp(32), dp(16), dp(24))
            addView(box); addView(pad); addView(ctrl)
        }
        setContentView(ScrollView(this).apply {
            setBackgroundColor(0xFF0F0F1A.toInt()); isFillViewport = true; addView(root)
        })
    }

    /** 키패드 버튼: 누르는 동안 신호음(DTMF)이 나가고, 떼면 멈춘다 (ARS 번호 입력용) */
    @SuppressLint("ClickableViewAccessibility")
    private fun keyButton(k: Char) = Button(this).apply {
        text = k.toString(); textSize = 22f; setTextColor(Color.WHITE); setBackgroundColor(0xFF1A1A2E.toInt())
        layoutParams = LinearLayout.LayoutParams(0, dp(60), 1f).apply { setMargins(dp(6), dp(6), dp(6), dp(6)) }
        setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { v.isPressed = true; pressKey(k) }
                MotionEvent.ACTION_UP -> { v.isPressed = false; releaseKey() }
                MotionEvent.ACTION_CANCEL -> { v.isPressed = false; releaseKey() }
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
        // 통화 대상은 눌렀던 통화. 상태가 바뀌었을 수 있어 모두에게 안전하게 멈춤 신호를 보낸다
        CallHolder.calls.forEach { try { it.stopDtmfTone() } catch (e: Exception) {} }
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
    }

    override fun onPause() { releaseKey(); CallHolder.onChange = null; super.onPause() }

    private fun card(c: Call, all: List<Call>): View {
        val num = Util.number(c).ifEmpty { "알 수 없음" }
        val state = when (c.state) {
            Call.STATE_RINGING -> if (all.any { it != c && it.state != Call.STATE_RINGING }) "통화 중 수신" else "수신 중"
            Call.STATE_DIALING, Call.STATE_CONNECTING -> "발신 중"
            Call.STATE_ACTIVE -> "통화 중"
            Call.STATE_HOLDING -> "보류 중"
            else -> ""
        }
        val name = Util.contactName(this, num)
        val big = all.size == 1
        val tv = TextView(this).apply {
            setTextColor(Color.WHITE); gravity = Gravity.CENTER
            textSize = if (big) 24f else 18f
            text = (if (name != null) "$name\n$num" else num) + "\n$state"
            setPadding(0, dp(if (big) 24 else 8), 0, dp(12))
        }
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val others = all.any { it != c }
        when (c.state) {
            Call.STATE_RINGING -> {
                row.addView(button(if (others) "받기 (현재 통화 보류)" else "받기", 0xFF2FBF6C.toInt()) { c.answer(0) })
                row.addView(button("거절", 0xFFE5534B.toInt()) { c.reject(false, null) })
            }
            Call.STATE_HOLDING -> {
                row.addView(button("통화 전환", 0xFF7C6FFF.toInt()) { c.unhold() })
                row.addView(button("종료", 0xFFE5534B.toInt()) { c.disconnect() })
            }
            else -> {
                if (c.state == Call.STATE_ACTIVE && others && c.details.can(Call.Details.CAPABILITY_HOLD))
                    row.addView(button("보류", 0xFF252540.toInt()) { c.hold() })
                row.addView(button("종료", 0xFFE5534B.toInt()) { c.disconnect() })
            }
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            if (!big) { setBackgroundColor(0xFF1A1A2E.toInt()); setPadding(dp(8), dp(4), dp(8), dp(4)); layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) } }
            addView(tv); addView(row)
        }
    }

    private fun refresh() {
        val all = CallHolder.sorted
        if (all.isEmpty()) { finish(); return }
        box.removeAllViews()
        all.forEach { box.addView(card(it, all)) }
        // 키패드·음소거·스피커는 이미 연결된(또는 거는 중인) 통화가 있을 때만
        val inCall = all.any { it.state != Call.STATE_RINGING }
        ctrl.visibility = if (inCall) View.VISIBLE else View.GONE
        if (!inCall && padOpen) togglePad()
        refreshCtrl()
    }

    private fun refreshCtrl() {
        val st = CallHolder.service?.callAudioState
        val on = 0xFF7C6FFF.toInt(); val off = 0xFF252540.toInt()
        btnPad.setBackgroundColor(if (padOpen) on else off); btnPad.text = if (padOpen) "키패드 닫기" else "키패드"
        btnMute.setBackgroundColor(if (st?.isMuted == true) on else off)
        btnSpk.setBackgroundColor(if (st?.route == CallAudioState.ROUTE_SPEAKER) on else off)
    }
}
