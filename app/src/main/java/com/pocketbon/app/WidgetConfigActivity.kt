package com.pocketbon.app

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView

/** 위젯을 올릴 때(그리고 위젯을 길게 눌러 설정을 열 때) 나오는 투명도 조절 화면 */
class WidgetConfigActivity : Activity() {
    private var wid = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        wid = intent?.extras?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        // 뒤로가기로 닫으면 위젯을 추가하지 않는다
        setResult(RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, wid))
        if (wid == AppWidgetManager.INVALID_APPWIDGET_ID) { finish(); return }

        val d = resources.displayMetrics.density
        fun px(v: Int) = (v * d).toInt()
        var pct = PocketWidget.alpha(this, wid)

        val title = TextView(this).apply { text = "위젯 배경 투명도"; textSize = 20f; setTextColor(Color.WHITE) }
        val value = TextView(this).apply { textSize = 15f; setTextColor(Color.parseColor("#B8B8D0")); setPadding(0, px(8), 0, px(4)) }

        // 미리보기: 배경 위에 위젯 모양 상자를 올려서 투명해지는 정도를 보여 준다
        val bar = TextView(this).apply {
            text = "09:41   전화 · 문자 · 알람 · 즐겨찾기"
            textSize = 14f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
        }
        fun paint(p: Int) {
            value.text = "불투명도 " + p + "%  (0% = 완전 투명)"
            bar.background = GradientDrawable().apply {
                cornerRadius = px(22).toFloat()
                setColor(Color.parseColor("#1A1A2E"))
                setStroke(px(1), Color.parseColor("#33FFFFFF"))
                alpha = p * 255 / 100
            }
        }
        val preview = FrameLayout(this).apply {
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(Color.parseColor("#FFB347"), Color.parseColor("#7C6FFF")))
            setPadding(px(16), px(32), px(16), px(32))
            addView(bar, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, px(72)))
        }

        val seek = SeekBar(this).apply {
            max = 100; progress = pct
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) { pct = p; paint(p) }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }
        val ok = Button(this).apply {
            text = "적용"
            setOnClickListener {
                PocketWidget.setAlpha(this@WidgetConfigActivity, wid, pct)
                PocketWidget.refresh(this@WidgetConfigActivity, wid)
                setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, wid))
                finish()
            }
        }

        paint(pct)
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#12121C"))
            setPadding(px(24), px(40), px(24), px(24))
            addView(title); addView(value); addView(seek)
            addView(preview, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = px(20) })
            addView(ok, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = px(24) })
        })
    }
}
