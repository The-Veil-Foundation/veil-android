package dev.local.veil.controls

import android.annotation.SuppressLint
import android.net.VpnService
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import dev.local.veil.platform.VeilVpnService
import dev.local.veil.platform.VpnPhase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class VeilQuickSettingsTile : TileService() {
    private var listening: Job? = null

    override fun onStartListening() {
        listening?.cancel()
        listening = CoroutineScope(Dispatchers.Main.immediate).launch {
            VeilVpnService.status.collect { status ->
                val tile = qsTile ?: return@collect
                tile.state = when (status.phase) {
                    VpnPhase.CONNECTED -> Tile.STATE_ACTIVE
                    VpnPhase.CONNECTING -> Tile.STATE_UNAVAILABLE
                    else -> Tile.STATE_INACTIVE
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = getString(status.phase.controlLabel)
                }
                tile.updateTile()
            }
        }
    }

    override fun onStopListening() {
        listening?.cancel()
        listening = null
        super.onStopListening()
    }

    override fun onDestroy() {
        listening?.cancel()
        super.onDestroy()
    }

    override fun onClick() {
        if (isLocked) unlockAndRun { toggle() } else toggle()
    }

    private fun toggle() {
        val status = VeilVpnService.status.value
        if (status.isBusy) return
        if (!status.isConnected && VpnService.prepare(this) != null) {
            openControlActivity()
            return
        }
        try {
            VeilVpnService.toggleFromControl(this)
        } catch (_: IllegalStateException) {
            // Some Android builds require a visible activity to start the VPN.
            openControlActivity()
        }
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    @Suppress("DEPRECATION")
    private fun openControlActivity() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(VpnControlActivity.pendingIntent(this))
        } else {
            startActivityAndCollapse(VpnControlActivity.intent(this))
        }
    }
}
