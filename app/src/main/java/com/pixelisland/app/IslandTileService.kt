package com.pixelisland.app

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.pixelisland.app.data.IslandRepository
import com.pixelisland.app.system.IslandLauncher

/** Kafelek w Szybkich ustawieniach: włącza i wyłącza wyspę. */
class IslandTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        refresh()
    }

    override fun onClick() {
        super.onClick()
        IslandRepository.updateOptions { it.copy(enabled = !it.enabled) }
        IslandLauncher.sync(this)
        refresh()
    }

    private fun refresh() {
        val tile = qsTile ?: return
        tile.state = if (IslandRepository.state.value.options.enabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.updateTile()
    }
}
