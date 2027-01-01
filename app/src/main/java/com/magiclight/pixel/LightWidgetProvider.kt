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
                    ACTION_WARM -> BleLightController.setColor(context, Color.rgb(255, 196, 120))
                    ACTION_RED -> BleLightController.setColor(context, Color.rgb(255, 40, 40))
                    ACTION_BLUE -> BleLightController.setColor(context, Color.rgb(40, 120, 255))
                    ACTION_PURPLE -> BleLightController.setColor(context, Color.rgb(180, 40, 255))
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
        const val ACTION_WARM = "${ACTION_PREFIX}WARM"
        const val ACTION_RED = "${ACTION_PREFIX}RED"
        const val ACTION_BLUE = "${ACTION_PREFIX}BLUE"
        const val ACTION_PURPLE = "${ACTION_PREFIX}PURPLE"

        fun updateAllWidgets(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, LightWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            for (id in ids) {
                updateWidget(context, manager, id)
            }
        }

        private fun updateWidget(
            context: Context,
            manager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val views = RemoteViews(context.packageName, R.layout.widget_light)
            val name = LightPrefs.getDeviceName(context)
            val isOn = LightPrefs.isOn(context)
            val statusText = if (LightPrefs.getDeviceAddress(context) == null) {
                "Tap to pair light"
            } else if (isOn) {
                "$name • ON"
            } else {
                "$name • OFF"
            }
            views.setTextViewText(R.id.widget_title, statusText)

            val openAppIntent = Intent(context, MainActivity::class.java)
            val openAppPending = PendingIntent.getActivity(
                context,
                0,
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_title, openAppPending)

            views.setOnClickPendingIntent(R.id.btn_widget_on, actionPendingIntent(context, ACTION_ON, 1))
            views.setOnClickPendingIntent(R.id.btn_widget_off, actionPendingIntent(context, ACTION_OFF, 2))
            views.setOnClickPendingIntent(R.id.btn_widget_warm, actionPendingIntent(context, ACTION_WARM, 3))
            views.setOnClickPendingIntent(R.id.btn_widget_red, actionPendingIntent(context, ACTION_RED, 4))
            views.setOnClickPendingIntent(R.id.btn_widget_blue, actionPendingIntent(context, ACTION_BLUE, 5))
            views.setOnClickPendingIntent(R.id.btn_widget_purple, actionPendingIntent(context, ACTION_PURPLE, 6))

            manager.updateAppWidget(appWidgetId, views)
        }

        private fun actionPendingIntent(context: Context, action: String, reqCode: Int): PendingIntent {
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
    }
}
