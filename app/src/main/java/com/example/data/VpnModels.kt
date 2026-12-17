package com.example.data

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

@Immutable
@Serializable
data class VpnServer(
    val hostName: String,
    val ip: String,
    val score: Long,
    val pingMs: Int,
    val speedBps: Long,
    val countryLong: String,
    val countryShort: String,
    val numVpnSessions: Int,
    val uptimeMs: Long,
    val totalUsers: Long,
    val totalTrafficBytes: Long,
    val operator: String,
    val openVpnBase64: String,
    val port: Int = 1194,
    val protocol: String = "udp",
    val measuredLatencyMs: Int? = null
) {
    val speedMbps: Double
        get() = speedBps / 1_000_000.0

    val effectivePingMs: Int
        get() = measuredLatencyMs ?: if (pingMs > 0) pingMs else 999
}

@Serializable
data class CachedDirectory(
    val fetchedAtEpochMs: Long,
    val servers: List<VpnServer>
)

@Immutable
data class CountrySummary(
    val countryCode: String,
    val countryName: String,
    val flagEmoji: String,
    val serverCount: Int,
    val bestSpeedMbps: Double,
    val bestPingMs: Int,
    val topServers: List<VpnServer>
)

enum class VpnConnectionPhase {
    DISCONNECTED,
    FETCHING_NODES,
    PROBING_FASTEST,
    CONNECTING,
    AUTO_SWITCHING,
    CONNECTED,
    ERROR
}

@Immutable
data class FailoverLogEntry(
    val id: Long,
    val timestampEpochMs: Long,
    val message: String,
    val isWarning: Boolean = false,
    val isSuccess: Boolean = false
)

@Immutable
data class UserPreferences(
    val hasCompletedSetup: Boolean = false,
    val selectedCountryCode: String = COUNTRY_AUTO,
    val selectedCountryName: String = "Fastest Global",
    val autoFailoverEnabled: Boolean = true,
    val strictLatencyProbe: Boolean = true,
    val darkThemeEnabled: Boolean = true
) {
    companion object {
        const val COUNTRY_AUTO = "AUTO"
    }
}

fun countryCodeToFlag(code: String): String {
    if (code == UserPreferences.COUNTRY_AUTO) return "\uD83C\uDF10"
    val clean = code.trim().uppercase()
    if (clean.length != 2 || !clean[0].isLetter() || !clean[1].isLetter()) {
        return "\uD83C\uDF10"
    }
    val first = Character.codePointAt(clean, 0) - 0x41 + 0x1F1E6
    val second = Character.codePointAt(clean, 1) - 0x41 + 0x1F1E6
    return String(Character.toChars(first)) + String(Character.toChars(second))
}
