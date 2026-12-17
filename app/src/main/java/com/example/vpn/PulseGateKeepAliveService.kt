package com.example.vpn

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.MainActivity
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

private data class KeepAliveRenderKey(
    val phase: VpnConnectionPhase,
    val selectedCountryCode: String,
    val selectedCountryName: String,
    val activeIp: String?,
    val activeCountryShort: String?,
    val activeCountryLong: String?,
    val activePing: Int?,
    val candidateIndex: Int
)

class PulseGateKeepAliveService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var stateJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_DISCONNECT) {
            PulseGateApplication.controller.disconnect()
            stopForegroundAndSelf()
            return START_NOT_STICKY
        }

        val initialNotification = buildNotification(PulseGateApplication.controller.state.value)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                initialNotification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, initialNotification)
        }

        if (stateJob == null) {
            stateJob = scope.launch {
                PulseGateApplication.controller.state
                    .map { s ->
                        KeepAliveRenderKey(
                            phase = s.phase,
                            selectedCountryCode = s.selectedCountryCode,
                            selectedCountryName = s.selectedCountryName,
                            activeIp = s.activeServer?.ip,
                            activeCountryShort = s.activeServer?.countryShort,
                            activeCountryLong = s.activeServer?.countryLong,
                            activePing = s.activeServer?.effectivePingMs,
                            candidateIndex = s.currentCandidateIndex
                        )
                    }
                    .distinctUntilChanged()
                    .collect { key ->
                        when (key.phase) {
                            VpnConnectionPhase.DISCONNECTED,
                            VpnConnectionPhase.ERROR -> stopForegroundAndSelf()
                            else -> {
                                val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                                manager.notify(
                                    NOTIFICATION_ID,
                                    buildNotification(PulseGateApplication.controller.state.value)
                                )
                            }
                        }
                    }
            }
        }
        return START_NOT_STICKY
    }

    private fun stopForegroundAndSelf() {
        stateJob?.cancel()
        stateJob = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun buildNotification(state: VpnControllerState): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val disconnectIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, PulseGateKeepAliveService::class.java).apply {
                action = ACTION_DISCONNECT
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val active = state.activeServer
        val title = when (state.phase) {
            VpnConnectionPhase.CONNECTED -> "PulseGate • Protected (${active?.countryShort ?: state.selectedCountryCode})"
            VpnConnectionPhase.AUTO_SWITCHING -> "PulseGate • Switching to #${state.currentCandidateIndex + 1} fastest…"
            VpnConnectionPhase.CONNECTING -> "PulseGate • Connecting ${state.selectedCountryName}…"
            VpnConnectionPhase.PROBING_FASTEST -> "PulseGate • Benchmarking fastest nodes…"
            VpnConnectionPhase.FETCHING_NODES -> "PulseGate • Finding live nodes…"
            VpnConnectionPhase.DISCONNECTED,
            VpnConnectionPhase.ERROR -> "PulseGate VPN"
        }

        val text = if (active != null && state.phase == VpnConnectionPhase.CONNECTED) {
            "${active.countryLong} #${state.currentCandidateIndex + 1} • ${active.ip} • ${active.effectivePingMs} ms"
        } else if (active != null) {
            "Trying ${active.ip} (${active.effectivePingMs} ms)"
        } else {
            "Target: ${state.selectedCountryName}"
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_qs_tile)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(0, getString(R.string.action_disconnect), disconnectIntent)
            .build()
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }

    companion object {
        const val CHANNEL_ID = "pulsegate_vpn_status"
        const val NOTIFICATION_ID = 4102
        const val ACTION_DISCONNECT = "com.example.vpn.ACTION_DISCONNECT"
    }
}
