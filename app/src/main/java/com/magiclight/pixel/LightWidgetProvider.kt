package com.magiclight.pixel

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.widget.RemoteViews
import android.widget.Toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class LightWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            updateWidget(context, appWidgetManager, appWidgetId)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val action = intent.action ?: return
        if (!action.startsWith(ACTION_PREFIX)) return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.Main).launch {
            try {
                val res = when (action) {
                    ACTION_ON -> BleLightController.setPower(context, true)
                    ACTION_OFF -> BleLightController.setPower(context, false)
                    ACTION_TOGGLE -> BleLightController.togglePower(context)
                    ACTION_SET_COLOR -> {
                        val rgb = intent.getIntExtra(EXTRA_COLOR, Color.rgb(255, 196, 120))
                        BleLightController.setColor(context, rgb)
                    }
                    ACTION_SET_BRIGHTNESS -> {
                        val pct = intent.getIntExtra(EXTRA_BRIGHTNESS, 100)
                        BleLightController.setBrightness(context, pct)
                    }
                    else -> null
                }
                if (res != null && !res.success) {
                    Toast.makeText(context, res.message, Toast.LENGTH_SHORT).show()
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val ACTION_PREFIX = "com.magiclight.pixel.WIDGET_"
        const val ACTION_ON = "${ACTION_PREFIX}ON"
        const val ACTION_OFF = "${ACTION_PREFIX}OFF"
        const val ACTION_TOGGLE = "${ACTION_PREFIX}TOGGLE"
        const val ACTION_SET_COLOR = "${ACTION_PREFIX}SET_COLOR"
        const val ACTION_SET_BRIGHTNESS = "${ACTION_PREFIX}SET_BRIGHTNESS"
        const val EXTRA_COLOR = "extra_color"
        const val EXTRA_BRIGHTNESS = "extra_brightness"

        fun updateAllWidgets(context: Context) {
            val manager = AppWidgetManager.getInstance(context)

            val quickIds = manager.getAppWidgetIds(ComponentName(context, LightWidgetProvider::class.java))
            for (id in quickIds) updateWidget(context, manager, id)

            CompactWidgetProvider.updateAll(context, manager)
            PaletteWidgetProvider.updateAll(context, manager)
        }

        fun statusLabel(context: Context): String {
            val name = LightPrefs.getDeviceName(context)
            return when {
                LightPrefs.getDeviceAddress(context) == null -> "Tap to pair light"
                LightPrefs.isOn(context) -> "$name • ON"
                else -> "$name • OFF"
            }
        }

        fun openAppPendingIntent(context: Context, reqCode: Int): PendingIntent {
            val intent = Intent(context, MainActivity::class.java)
            return PendingIntent.getActivity(
                context,
                reqCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        fun voiceListenPendingIntent(context: Context, reqCode: Int): PendingIntent {
            val intent = Intent(context, VoiceListenActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            return PendingIntent.getActivity(
                context,
                reqCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        fun powerPendingIntent(context: Context, action: String, reqCode: Int): PendingIntent {
            val intent = Intent(context, LightWidgetProvider::class.java).apply {
                this.action = action
            }
            return PendingIntent.getBroadcast(
                context,
                reqCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        fun colorPendingIntent(context: Context, colorInt: Int, reqCode: Int): PendingIntent {
            val intent = Intent(context, LightWidgetProvider::class.java).apply {
                action = ACTION_SET_COLOR
                putExtra(EXTRA_COLOR, colorInt)
            }
            return PendingIntent.getBroadcast(
                context,
                reqCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        fun brightnessPendingIntent(context: Context, percent: Int, reqCode: Int): PendingIntent {
            val intent = Intent(context, LightWidgetProvider::class.java).apply {
                action = ACTION_SET_BRIGHTNESS
                putExtra(EXTRA_BRIGHTNESS, percent)
            }
            return PendingIntent.getBroadcast(
                context,
                reqCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        private fun updateWidget(
            context: Context,
            manager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val views = RemoteViews(context.packageName, R.layout.widget_light)
            views.setTextViewText(R.id.widget_title, statusLabel(context))
            views.setOnClickPendingIntent(R.id.widget_title, openAppPendingIntent(context, 10))
            views.setOnClickPendingIntent(R.id.btn_widget_mic, voiceListenPendingIntent(context, 11))

            views.setOnClickPendingIntent(R.id.btn_widget_on, powerPendingIntent(context, ACTION_ON, 12))
            views.setOnClickPendingIntent(R.id.btn_widget_off, powerPendingIntent(context, ACTION_OFF, 13))

            views.setOnClickPendingIntent(R.id.btn_widget_warm, colorPendingIntent(context, Color.rgb(255, 196, 120), 14))
            views.setOnClickPendingIntent(R.id.btn_widget_cool, colorPendingIntent(context, Color.rgb(255, 255, 255), 15))
            views.setOnClickPendingIntent(R.id.btn_widget_red, colorPendingIntent(context, Color.rgb(255, 30, 30), 16))
            views.setOnClickPendingIntent(R.id.btn_widget_green, colorPendingIntent(context, Color.rgb(30, 255, 60), 17))
            views.setOnClickPendingIntent(R.id.btn_widget_blue, colorPendingIntent(context, Color.rgb(30, 90, 255), 18))
            views.setOnClickPendingIntent(R.id.btn_widget_purple, colorPendingIntent(context, Color.rgb(180, 40, 255), 19))

            manager.updateAppWidget(appWidgetId, views)
        }
    }
}
