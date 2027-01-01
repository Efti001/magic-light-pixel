package com.magiclight.pixel

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/**
 * Manages launcher activity-aliases ("Light On", "Light Off", "Light Warm", "Light Toggle")
 * so Google Assistant / Gemini on Pixel can trigger them reliably via "Hey Google, open Light On"
 * or Google Assistant Routines -> "Open app", even on a sideloaded APK.
 */
object VoiceTriggerManager {
    private val aliases = listOf(
        "com.magiclight.pixel.VoiceOnAlias",
        "com.magiclight.pixel.VoiceOffAlias",
        "com.magiclight.pixel.VoiceWarmAlias",
        "com.magiclight.pixel.VoiceToggleAlias"
    )

    fun isEnabled(context: Context): Boolean {
        val pm = context.packageManager
        val state = pm.getComponentEnabledSetting(ComponentName(context, aliases.first()))
        return state != PackageManager.COMPONENT_ENABLED_STATE_DISABLED
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        val pm = context.packageManager
        val newState = if (enabled) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        } else {
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        }
        for (cls in aliases) {
            pm.setComponentEnabledSetting(
                ComponentName(context, cls),
                newState,
                PackageManager.DONT_KILL_APP
            )
        }
    }
}
