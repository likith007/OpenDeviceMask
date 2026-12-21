package io.github.likith007.opendevicemask.ui.tools

import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import io.github.likith007.opendevicemask.core.ConfigStore
import io.github.likith007.opendevicemask.core.Randomizer
import io.github.likith007.opendevicemask.model.CountryProfiles
import io.github.likith007.opendevicemask.model.DeviceProfiles

class QuickMaskTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        val cfg = ConfigStore.load(this)
        val randomized = Randomizer.randomizeAllUnpinned(cfg.globalProfile)
        ConfigStore.save(this, cfg.copy(globalProfile = randomized))
        refreshTile()
        Toast.makeText(this, "DeviceMask IDs randomized", Toast.LENGTH_SHORT).show()
    }

    private fun refreshTile() {
        val tile = qsTile ?: return
        val cfg = ConfigStore.load(this)
        val dev = DeviceProfiles.byId(cfg.globalProfile.deviceId)
        val ctry = CountryProfiles.byIso(cfg.globalProfile.countryIso)
        tile.label = "DeviceMask"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = "${dev.model} • ${ctry.iso}"
        }
        tile.state = if (cfg.targetPackages.isNotEmpty()) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.updateTile()
    }
}
