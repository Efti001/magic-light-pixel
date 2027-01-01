package com.magiclight.pixel

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.graphics.Color
import android.widget.RemoteViews

class PaletteWidgetProvider : AppWidgetProvider() {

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
            val ids = manager.getAppWidgetIds(ComponentName(context, PaletteWidgetProvider::class.java))
            for (id in ids) updateOne(context, manager, id)
        }

        private fun updateOne(context: Context, manager: AppWidgetManager, id: Int) {
            val views = RemoteViews(context.packageName, R.layout.widget_palette)
            views.setTextViewText(R.id.palette_title, LightWidgetProvider.statusLabel(context))
            views.setOnClickPendingIntent(R.id.palette_title, LightWidgetProvider.openAppPendingIntent(context, 200))
            views.setOnClickPendingIntent(R.id.palette_mic, LightWidgetProvider.voiceListenPendingIntent(context, 201))
            views.setOnClickPendingIntent(
                R.id.palette_on,
                LightWidgetProvider.powerPendingIntent(context, LightWidgetProvider.ACTION_ON, 202)
            )
            views.setOnClickPendingIntent(
                R.id.palette_off,
                LightWidgetProvider.powerPendingIntent(context, LightWidgetProvider.ACTION_OFF, 203)
            )

            // Brightness buttons
            views.setOnClickPendingIntent(R.id.palette_b25, LightWidgetProvider.brightnessPendingIntent(context, 25, 204))
            views.setOnClickPendingIntent(R.id.palette_b50, LightWidgetProvider.brightnessPendingIntent(context, 50, 205))
            views.setOnClickPendingIntent(R.id.palette_b75, LightWidgetProvider.brightnessPendingIntent(context, 75, 206))
            views.setOnClickPendingIntent(R.id.palette_b100, LightWidgetProvider.brightnessPendingIntent(context, 100, 207))

            // 12-color palette grid
            val swatches = listOf(
                R.id.pal_c1 to Color.rgb(255, 196, 120),
                R.id.pal_c2 to Color.rgb(255, 255, 255),
                R.id.pal_c3 to Color.rgb(255, 30, 30),
                R.id.pal_c4 to Color.rgb(255, 95, 80),
                R.id.pal_c5 to Color.rgb(255, 120, 0),
                R.id.pal_c6 to Color.rgb(255, 220, 0),
                R.id.pal_c7 to Color.rgb(30, 255, 60),
                R.id.pal_c8 to Color.rgb(40, 255, 170),
                R.id.pal_c9 to Color.rgb(0, 220, 255),
                R.id.pal_c10 to Color.rgb(30, 90, 255),
                R.id.pal_c11 to Color.rgb(95, 55, 255),
                R.id.pal_c12 to Color.rgb(180, 40, 255)
            )
            swatches.forEachIndexed { idx, (viewId, rgb) ->
                views.setOnClickPendingIntent(
                    viewId,
                    LightWidgetProvider.colorPendingIntent(context, rgb, 210 + idx)
                )
            }

            manager.updateAppWidget(id, views)
        }
    }
}
