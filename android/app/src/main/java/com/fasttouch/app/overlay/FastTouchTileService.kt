package com.fasttouch.app.overlay

import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.fasttouch.app.R
import com.fasttouch.app.data.FastTouchRepository

/** Quick Settings tile in the Pixel shade to toggle Fast Touch on or off in one tap. */
class FastTouchTileService : TileService() {

    companion object {
        fun requestUpdate(context: Context) {
            try {
                requestListeningState(
                    context,
                    ComponentName(context, FastTouchTileService::class.java)
                )
            } catch (_: Exception) {
            }
        }
    }

    override fun onStartListening() {
        super.onStartListening()
        syncTile()
    }

    override fun onClick() {
        super.onClick()
        val current = FastTouchRepository.loadSettings(this)
        val next = current.copy(enabled = !current.enabled)
        FastTouchRepository.saveSettings(this, next)
        FastTouchOverlayService.syncServiceState(this)
        syncTile()
    }

    private fun syncTile() {
        val tile = qsTile ?: return
        val enabled = FastTouchRepository.loadSettings(this).enabled
        tile.state = if (enabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = getString(R.string.app_name)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = getString(if (enabled) R.string.tile_state_on else R.string.tile_state_off)
        }
        tile.updateTile()
    }
}
