package com.magiclight.pixel

import android.content.Context
import android.graphics.Color
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class VoiceActionActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val aliasAction = when (intent?.component?.className) {
            "com.magiclight.pixel.VoiceOnAlias" -> "on"
            "com.magiclight.pixel.VoiceOffAlias" -> "off"
            "com.magiclight.pixel.VoiceWarmAlias" -> "warm"
            "com.magiclight.pixel.VoiceToggleAlias" -> "toggle"
            else -> null
        }

        val actionName = aliasAction
            ?: intent?.getStringExtra(EXTRA_COMMAND)
            ?: intent?.data?.let { uri ->
                when (uri.host?.lowercase()) {
                    "on" -> "on"
                    "off" -> "off"
                    "toggle" -> "toggle"
                    "color" -> uri.lastPathSegment?.lowercase() ?: "warm"
                    else -> uri.lastPathSegment?.lowercase()
                }
            }
            ?: "toggle"

        val appCtx = applicationContext
        CoroutineScope(Dispatchers.Main).launch {
            val result = runAction(appCtx, actionName)
            val toastMsg = if (result.success) "Magic Light: ${actionName.uppercase()}" else result.message
            Toast.makeText(appCtx, toastMsg, Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    companion object {
        const val EXTRA_COMMAND = "command"

        private val namedColors = mapOf(
            "warm" to Color.rgb(255, 196, 120),
            "warm white" to Color.rgb(255, 196, 120),
            "cool" to Color.rgb(255, 255, 255),
            "white" to Color.rgb(255, 255, 255),
            "red" to Color.rgb(255, 30, 30),
            "coral" to Color.rgb(255, 95, 80),
            "orange" to Color.rgb(255, 120, 0),
            "yellow" to Color.rgb(255, 220, 0),
            "gold" to Color.rgb(255, 200, 30),
            "green" to Color.rgb(30, 255, 60),
            "mint" to Color.rgb(40, 255, 170),
            "cyan" to Color.rgb(0, 220, 255),
            "teal" to Color.rgb(0, 200, 190),
            "blue" to Color.rgb(30, 90, 255),
            "indigo" to Color.rgb(95, 55, 255),
            "purple" to Color.rgb(180, 40, 255),
            "violet" to Color.rgb(160, 50, 255),
            "pink" to Color.rgb(255, 40, 180),
            "magenta" to Color.rgb(255, 0, 200)
        )

        fun lookupColor(name: String): Int? = namedColors[name.lowercase().trim()]

        suspend fun runAction(ctx: Context, action: String): BleLightController.SendResult {
            val key = action.lowercase().trim()
            if (key == "on" || key == "turn on" || key == "turn_on") {
                return BleLightController.setPower(ctx, true)
            }
            if (key == "off" || key == "turn off" || key == "turn_off") {
                return BleLightController.setPower(ctx, false)
            }
            val rgb = lookupColor(key)
            if (rgb != null) {
                return BleLightController.setColor(ctx, rgb)
            }
            return BleLightController.togglePower(ctx)
        }
    }
}
