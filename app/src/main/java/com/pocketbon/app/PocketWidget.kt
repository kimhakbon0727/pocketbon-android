package com.pocketbon.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

/** 홈 화면 위젯: 시계 + 전화 · 문자 · 알람 · 즐겨찾기 바로가기 (배경 투명도 조절 가능) */
class PocketWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        for (id in ids) mgr.updateAppWidget(id, build(ctx, id))
    }

    override fun onDeleted(ctx: Context, ids: IntArray) {
        val e = sp(ctx).edit()
        for (id in ids) e.remove("alpha_" + id)
        e.apply()
    }

    companion object {
        private fun sp(c: Context) = c.getSharedPreferences("pb_widget", Context.MODE_PRIVATE)

        /** 배경 불투명도(%). 0 = 완전 투명, 100 = 불투명 */
        fun alpha(c: Context, id: Int): Int = sp(c).getInt("alpha_" + id, 94)
        fun setAlpha(c: Context, id: Int, pct: Int) { sp(c).edit().putInt("alpha_" + id, pct).apply() }

        fun refresh(c: Context, id: Int) { AppWidgetManager.getInstance(c).updateAppWidget(id, build(c, id)) }

        fun build(ctx: Context, id: Int): RemoteViews {
            val v = RemoteViews(ctx.packageName, R.layout.widget_pocketbon)
            v.setInt(R.id.w_bg, "setImageAlpha", alpha(ctx, id) * 255 / 100)
            v.setOnClickPendingIntent(R.id.w_open, open(ctx, 1, "assets/index.html"))
            v.setOnClickPendingIntent(R.id.w_phone, open(ctx, 2, "assets/phone.html"))
            v.setOnClickPendingIntent(R.id.w_sms, open(ctx, 3, "assets/phone.html#sms"))
            v.setOnClickPendingIntent(R.id.w_alarm, open(ctx, 4, "assets/clock.html"))
            v.setOnClickPendingIntent(R.id.w_fav, open(ctx, 5, "assets/index.html#fav"))
            return v
        }

        /** MainActivity 가 'page' 값을 읽어 해당 화면으로 연다 */
        private fun open(ctx: Context, code: Int, page: String): PendingIntent {
            val i = Intent(ctx, MainActivity::class.java)
                .setAction("pocketbon.widget." + code)
                .putExtra("page", page)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            return PendingIntent.getActivity(ctx, code, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }
    }
}
