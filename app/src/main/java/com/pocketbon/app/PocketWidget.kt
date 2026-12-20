package com.pocketbon.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

/** 홈 화면 위젯: 시계 + 전화 · 문자 · 알람 · 즐겨찾기 바로가기 */
class PocketWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        for (id in ids) mgr.updateAppWidget(id, build(ctx))
    }

    private fun build(ctx: Context): RemoteViews {
        val v = RemoteViews(ctx.packageName, R.layout.widget_pocketbon)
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
