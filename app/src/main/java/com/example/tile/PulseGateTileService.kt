package com.example.tile

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import android.net.VpnService
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.example.PulseGateApplication
import com.example.R
import com.example.data.VpnConnectionPhase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

private data class TileRenderKey(
    val phase: VpnConnectionPhase,
    val selectedCountryCode: String,
    val selectedCountryName: String,
    val activeCountryShort: String?,
    val activePing: Int?,
    val candidateIndex: Int
)

class PulseGateTileService : TileService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var collectorJob: Job? = null

    override fun onTileAdded() {
        super.onTileAdded()
        syncTileWithState()
    }

    override fun onStartListening() {
        super.onStartListening()
        collectorJob?.cancel()
        collectorJob = scope.launch {
            PulseGateApplication.controller.state
                .map { s ->
                    TileRenderKey(
                        phase = s.phase,
                        selectedCountryCode = s.selectedCountryCode,
                        selectedCountryName = s.selectedCountryName,
                        activeCountryShort = s.activeServer?.countryShort,
                        activePing = s.activeServer?.effectivePingMs,
                        candidateIndex = s.currentCandidateIndex
                    )
                }
                .distinctUntilChanged()
                .collect {
                    syncTileWithState()
                }
        }
    }

    override fun onStopListening() {
        super.onStopListening()
        collectorJob?.cancel()
        collectorJob = null
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        super.onClick()
        val controller = PulseGateApplication.controller
        val current = controller.state.value

        if (controller.isActiveOrConnecting(current.phase)) {
            controller.disconnect()
            syncTileWithState()
            return
        }

        val prepareIntent = VpnService.prepare(this)
        if (prepareIntent == null) {
            controller.connect(resetFailures = true)
            syncTileWithState()
        } else {
            val activityIntent = Intent(this, TilePermissionActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val pendingIntent = PendingIntent.getActivity(
                    this,
                    1001,
                    activityIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                startActivityAndCollapse(pendingIntent)
            } else {
                @Suppress("DEPRECATION")
                startActivityAndCollapse(activityIntent)
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }

    private fun syncTileWithState() {
        val tile = qsTile ?: return
        val state = PulseGateApplication.controller.state.value

        tile.icon = Icon.createWithResource(this, R.drawable.ic_qs_tile)
        tile.label = getString(R.string.qs_tile_label)

        when (state.phase) {
            VpnConnectionPhase.CONNECTED -> {
                tile.state = Tile.STATE_ACTIVE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val server = state.activeServer
                    tile.subtitle = if (server != null) {
                        "${server.countryShort} • #${state.currentCandidateIndex + 1} (${server.effectivePingMs}ms)"
                    } else {
                        "Protected"
                    }
                }
            }

            VpnConnectionPhase.FETCHING_NODES,
            VpnConnectionPhase.PROBING_FASTEST,
            VpnConnectionPhase.CONNECTING,
            VpnConnectionPhase.AUTO_SWITCHING -> {
                tile.state = Tile.STATE_ACTIVE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = if (state.phase == VpnConnectionPhase.AUTO_SWITCHING) {
                        "Switching #${state.currentCandidateIndex + 1}…"
                    } else {
                        "Connecting ${state.selectedCountryCode}…"
                    }
                }
            }

            VpnConnectionPhase.DISCONNECTED,
            VpnConnectionPhase.ERROR -> {
                tile.state = Tile.STATE_INACTIVE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = state.selectedCountryName
                }
            }
        }
        tile.updateTile()
    }
}
