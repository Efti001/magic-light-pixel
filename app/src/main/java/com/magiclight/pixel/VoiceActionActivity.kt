package com.magiclight.pixel

import android.graphics.Color
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Headless transparent activity invoked by:
 * - Android App Shortcuts (long-press icon / pinned 1x1 shortcuts)
 * - Google Assistant / Gemini App Actions & Routines
 * - Deep links (magiclight://on, magiclight://off, magiclight://toggle, magiclight://color/red, etc.)
 */
class VoiceActionActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val command = intent?.getStringExtra(EXTRA_COMMAND)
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
            val res = when (command.lowercase()) {
                "on", "turn_on", "turn on" -> BleLightController.setPower(appCtx, true)
                "off", "turn_off", "turn off" -> BleLightController.setPower(appCtx, false)
                "warm", "warm_white" -> BleLightController.setColor(appCtx, Color.rgb(255, 196, 120))
                "cool", "white" -> BleLightController.setColor(appCtx, Color.rgb(255, 255, 255))
                "red" -> BleLightController.setColor(appCtx, Color.rgb(255, 30, 30))
                "green" -> BleLightController.setColor(appCtx, Color.rgb(30, 255, 60))
                "blue" -> BleLightController.setColor(appCtx, Color.rgb(30, 90, 255))
                "purple" -> BleLightController.setColor(appCtx, Color.rgb(180, 40, 255))
                else -> BleLightController.togglePower(appCtx)
            }
            val msg = if (res.success) "Magic Light: ${command.uppercase()}" else res.message
            Toast.makeText(appCtx, msg, Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    companion object {
        const val EXTRA_COMMAND = "command"
    }
}
