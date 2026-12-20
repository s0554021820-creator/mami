package com.mami.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle
import android.widget.RemoteViews

// "לוח מאמי" - ווידג'ט גמיש שמאמי מציירת לתוכו כל תוכן שתרצה (כתמונה).
// אפשר להוסיף כמה עותקים, כל אחד קשור ל"מפרט" אחר (ראה WidgetStore).
class MamiBoardWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, awm: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) render(context, awm, id)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        awm: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle?
    ) {
        render(context, awm, appWidgetId)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        for (id in appWidgetIds) WidgetStore.unbind(context, id)
    }

    private fun render(context: Context, awm: AppWidgetManager, id: Int) {
        WidgetStore.bindIfNeeded(context, id)
        val views = RemoteViews(context.packageName, R.layout.mami_board_widget)
        val spec = WidgetStore.specForWidget(context, id)
        if (spec != null) {
            try {
                val (wPx, hPx) = sizePx(context, awm, id)
                views.setImageViewBitmap(R.id.board_image, WidgetStore.renderBitmap(context, spec, wPx, hPx))
            } catch (e: Exception) {}
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val pi = PendingIntent.getActivity(context, id, WidgetStore.openIntent(context, id), flags)
        views.setOnClickPendingIntent(R.id.board_root, pi)
        awm.updateAppWidget(id, views)
    }

    private fun sizePx(context: Context, awm: AppWidgetManager, id: Int): Pair<Int, Int> {
        val d = context.resources.displayMetrics.density
        return try {
            val opts = awm.getAppWidgetOptions(id)
            val minW = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 180)
            val minH = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 150)
            ((minW * d * 1.3f).toInt().coerceIn(240, 1000)) to ((minH * d * 1.3f).toInt().coerceIn(240, 1000))
        } catch (e: Exception) { 480 to 420 }
    }
}
