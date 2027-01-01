package com.magiclight.pixel

import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class LightQuickTileService : TileService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onStartListening() {
        super.onStartListening()
        refreshTileVisuals()
    }

    override fun onClick() {
        super.onClick()
        if (LightPrefs.getDeviceAddress(this) == null) {
            Toast.makeText(this, "Open Magic Light app to pair your light first", Toast.LENGTH_SHORT).show()
            return
        }

        val tile = qsTile ?: return
        tile.state = Tile.STATE_UNAVAILABLE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = "Sending..."
        }
        tile.updateTile()

        scope.launch {
            val res = BleLightController.togglePower(applicationContext)
            if (!res.success) {
                Toast.makeText(applicationContext, res.message, Toast.LENGTH_SHORT).show()
            }
            refreshTileVisuals()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }

    private fun refreshTileVisuals() {
        val tile = qsTile ?: return
        val hasDevice = LightPrefs.getDeviceAddress(this) != null
        val isOn = LightPrefs.isOn(this)
        tile.label = "Magic Light"
        tile.state = when {
            !hasDevice -> Tile.STATE_INACTIVE
            isOn -> Tile.STATE_ACTIVE
            else -> Tile.STATE_INACTIVE
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = when {
                !hasDevice -> "Not paired"
                isOn -> "On"
                else -> "Off"
            }
        }
        tile.updateTile()
    }

    companion object {
        fun requestRefresh(context: Context) {
            try {
                requestListeningState(
                    context.applicationContext,
                    ComponentName(context.applicationContext, LightQuickTileService::class.java)
                )
            } catch (_: Exception) {
            }
        }
    }
}
