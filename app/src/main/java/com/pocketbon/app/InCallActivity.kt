package com.pocketbon.app

import android.graphics.Color
import android.os.Bundle
import android.telecom.Call
import android.telecom.CallAudioState
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class InCallActivity : AppCompatActivity() {
    private lateinit var info: TextView
    private lateinit var answer: Button
    private var speaker = false
    private var muted = false

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        setShowWhenLocked(true); setTurnScreenOn(true)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            setBackgroundColor(0xFF0F0F1A.toInt()); setPadding(48, 48, 48, 48)
        }
        info = TextView(this).apply { setTextColor(Color.WHITE); textSize = 24f; gravity = Gravity.CENTER; setPadding(0, 0, 0, 64) }
        answer = Button(this).apply { text = "받기"; setOnClickListener { CallHolder.call?.answer(0) } }
        val hang = Button(this).apply {
            text = "거절 / 종료"
            setOnClickListener {
                val c = CallHolder.call
                if (c?.state == Call.STATE_RINGING) c.reject(false, null) else c?.disconnect()
            }
        }
        val spk = Button(this).apply {
            text = "스피커 켜기/끄기"
            setOnClickListener {
                speaker = !speaker
                CallHolder.service?.setAudioRoute(if (speaker) CallAudioState.ROUTE_SPEAKER else CallAudioState.ROUTE_EARPIECE)
            }
        }
        val mute = Button(this).apply {
            text = "음소거 켜기/끄기"
            setOnClickListener { muted = !muted; CallHolder.service?.setMuted(muted) }
        }
        listOf(info, answer, hang, spk, mute).forEach { root.addView(it) }
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        CallHolder.onChange = { runOnUiThread { refresh() } }
        refresh()
    }

    override fun onPause() { CallHolder.onChange = null; super.onPause() }

    private fun refresh() {
        val c = CallHolder.call
        if (c == null) { finish(); return }
        val num = c.details.handle?.schemeSpecificPart ?: "알 수 없음"
        val state = when (c.state) {
            Call.STATE_RINGING -> "수신 중"
            Call.STATE_DIALING, Call.STATE_CONNECTING -> "발신 중"
            Call.STATE_ACTIVE -> "통화 중"
            Call.STATE_HOLDING -> "보류"
            else -> ""
        }
        info.text = "${Util.contactName(this, num) ?: num}\n$num\n$state"
        answer.visibility = if (c.state == Call.STATE_RINGING) View.VISIBLE else View.GONE
    }
}
