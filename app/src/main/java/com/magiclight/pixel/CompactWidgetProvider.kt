package com.magiclight.pixel

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.graphics.Color
import android.widget.RemoteViews

class CompactWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (id in appWidgetIds) {
            updateOne(context, appWidgetManager, id)
        }
    }

    companion object {
        fun updateAll(context: Context, manager: AppWidgetManager) {
            val ids = manager.getAppWidgetIds(ComponentName(context, CompactWidgetProvider::class.java))
            for (id in ids) updateOne(context, manager, id)
        }

        private fun updateOne(context: Context, manager: AppWidgetManager, id: Int) {
            val views = RemoteViews(context.packageName, R.layout.widget_compact)
            val isOn = LightPrefs.isOn(context)
            views.setTextViewText(R.id.btn_compact_toggle, if (isOn) "LIGHT ON" else "LIGHT OFF")
            views.setInt(
                R.id.btn_compact_toggle,
                "setBackgroundResource",
                if (isOn) R.drawable.btn_pill_on else R.drawable.btn_pill_off
            )

            views.setOnClickPendingIntent(
                R.id.btn_compact_toggle,
                LightWidgetProvider.powerPendingIntent(context, LightWidgetProvider.ACTION_TOGGLE, 101)
            )
            views.setOnClickPendingIntent(
                R.id.btn_compact_warm,
                LightWidgetProvider.colorPendingIntent(context, Color.rgb(255, 196, 120), 102)
            )
            views.setOnClickPendingIntent(
                R.id.btn_compact_mic,
                LightWidgetProvider.voiceListenPendingIntent(context, 103)
            )
            manager.updateAppWidget(id, views)
        }
    }
}
