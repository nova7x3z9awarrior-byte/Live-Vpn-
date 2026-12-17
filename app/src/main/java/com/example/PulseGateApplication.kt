package com.example

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.example.data.PreferencesRepository
import com.example.data.VpnGateRepository
import com.example.vpn.PulseGateController
import com.example.vpn.PulseGateKeepAliveService

class PulseGateApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannels()

        val prefsRepo = PreferencesRepository(applicationContext)
        val vpnGateRepo = VpnGateRepository(prefsRepo)
        _controller = PulseGateController(
            appContext = applicationContext,
            preferencesRepository = prefsRepo,
            vpnGateRepository = vpnGateRepo
        )
    }

    private fun ensureNotificationChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java) ?: return

        val pulseGateChannel = NotificationChannel(
            PulseGateKeepAliveService.CHANNEL_ID,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.notification_channel_desc)
            setShowBadge(false)
        }

        // Channels expected internally by OpenVPNService (com.fleetvpn:openvpn)
        val openVpnStatChannel = NotificationChannel(
            "openvpn_newstat",
            "VPN Tunnel Status",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Active OpenVPN tunnel telemetry"
            setShowBadge(false)
        }

        val openVpnBgChannel = NotificationChannel(
            "openvpn_bg",
            "VPN Background Service",
            NotificationManager.IMPORTANCE_MIN
        ).apply {
            description = "Background OpenVPN engine status"
            setShowBadge(false)
        }

        manager.createNotificationChannels(
            listOf(pulseGateChannel, openVpnStatChannel, openVpnBgChannel)
        )
    }

    companion object {
        @Volatile
        private var _controller: PulseGateController? = null

        val controller: PulseGateController
            get() = requireNotNull(_controller) {
                "PulseGateApplication has not initialized PulseGateController yet"
            }
    }
}
