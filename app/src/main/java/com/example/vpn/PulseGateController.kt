package com.example.vpn

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.service.quicksettings.TileService
import androidx.core.content.ContextCompat
import com.example.data.CountrySummary
import com.example.data.FailoverLogEntry
import com.example.data.PreferencesRepository
import com.example.data.UserPreferences
import com.example.data.VpnConnectionPhase
import com.example.data.VpnGateRepository
import com.example.data.VpnServer
import com.example.tile.PulseGateTileService
import de.blinkt.openvpn.R as OpenVpnR
import de.blinkt.openvpn.VpnProfile
import de.blinkt.openvpn.core.ConfigParser
import de.blinkt.openvpn.core.ConnectionStatus
import de.blinkt.openvpn.core.OpenVPNService
import de.blinkt.openvpn.core.ProfileManager
import de.blinkt.openvpn.core.VpnStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.StringReader
import java.util.concurrent.atomic.AtomicLong

data class VpnControllerState(
    val hasCompletedSetup: Boolean = false,
    val setupLoaded: Boolean = false,
    val phase: VpnConnectionPhase = VpnConnectionPhase.DISCONNECTED,
    val selectedCountryCode: String = UserPreferences.COUNTRY_AUTO,
    val selectedCountryName: String = "Fastest Global",
    val autoFailoverEnabled: Boolean = true,
    val strictLatencyProbe: Boolean = true,
    val darkThemeEnabled: Boolean = true,
    val activeServer: VpnServer? = null,
    val candidateQueue: List<VpnServer> = emptyList(),
    val currentCandidateIndex: Int = 0,
    val allServers: List<VpnServer> = emptyList(),
    val countries: List<CountrySummary> = emptyList(),
    val isRefreshingDirectory: Boolean = false,
    val downloadBytesPerSec: Long = 0L,
    val uploadBytesPerSec: Long = 0L,
    val totalInBytes: Long = 0L,
    val totalOutBytes: Long = 0L,
    val connectedSinceEpochMs: Long? = null,
    val failoverLogs: List<FailoverLogEntry> = emptyList(),
    val errorMessage: String? = null
)

class PulseGateController(
    private val appContext: Context,
    val preferencesRepository: PreferencesRepository,
    val vpnGateRepository: VpnGateRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val logIdCounter = AtomicLong(1L)

    private val _state = MutableStateFlow(VpnControllerState())
    val state: StateFlow<VpnControllerState> = _state.asStateFlow()

    private var connectJob: Job? = null
    private var watchdogJob: Job? = null

    private val failedServerIps = linkedSetOf<String>()
    private var userWantsConnected = false
    private var attemptGeneration = 0L
    private var isTransitioningNode = false

    private val stateListener = object : VpnStatus.StateListener {
        override fun updateState(
            state: String?,
            logmessage: String?,
            localizedResId: Int,
            level: ConnectionStatus?,
            intent: Intent?
        ) {
            scope.launch {
                handleOpenVpnState(state.orEmpty(), logmessage.orEmpty(), level)
            }
        }

        override fun setConnectedVPN(uuid: String?) = Unit
    }

    private val byteCountListener = VpnStatus.ByteCountListener { inBytes, outBytes, diffIn, diffOut ->
        scope.launch {
            if (_state.value.phase == VpnConnectionPhase.CONNECTED) {
                val dlRate = (diffIn / 2L).coerceAtLeast(0L)
                val ulRate = (diffOut / 2L).coerceAtLeast(0L)
                _state.update {
                    it.copy(
                        downloadBytesPerSec = dlRate,
                        uploadBytesPerSec = ulRate,
                        totalInBytes = inBytes,
                        totalOutBytes = outBytes
                    )
                }
            }
        }
    }

    init {
        VpnStatus.addStateListener(stateListener)
        VpnStatus.addByteCountListener(byteCountListener)

        scope.launch {
            preferencesRepository.userPreferencesFlow.collect { prefs ->
                _state.update {
                    it.copy(
                        hasCompletedSetup = prefs.hasCompletedSetup,
                        setupLoaded = true,
                        selectedCountryCode = prefs.selectedCountryCode,
                        selectedCountryName = prefs.selectedCountryName,
                        autoFailoverEnabled = prefs.autoFailoverEnabled,
                        strictLatencyProbe = prefs.strictLatencyProbe,
                        darkThemeEnabled = prefs.darkThemeEnabled
                    )
                }
                notifyQuickSettingsTile()
            }
        }

        refreshDirectory(forceRefresh = false)
    }

    fun hasVpnPermission(): Boolean = VpnService.prepare(appContext) == null

    fun refreshDirectory(forceRefresh: Boolean = true) {
        if (_state.value.isRefreshingDirectory) return
        scope.launch {
            _state.update { it.copy(isRefreshingDirectory = true) }
            val result = vpnGateRepository.fetchServers(forceRefresh = forceRefresh)
            result.onSuccess { servers ->
                val countries = vpnGateRepository.buildCountrySummaries(servers)
                _state.update {
                    it.copy(
                        allServers = servers,
                        countries = countries,
                        isRefreshingDirectory = false,
                        errorMessage = if (it.phase == VpnConnectionPhase.ERROR) null else it.errorMessage
                    )
                }
                appendLog("Synced ${servers.size} live nodes across ${countries.size} countries", isSuccess = true)
            }.onFailure { err ->
                _state.update {
                    it.copy(
                        isRefreshingDirectory = false,
                        errorMessage = if (it.allServers.isEmpty()) {
                            err.message ?: "Unable to fetch public servers"
                        } else {
                            it.errorMessage
                        }
                    )
                }
                appendLog("Directory refresh failed: ${err.message ?: "Network error"}", isWarning = true)
            }
        }
    }

    fun completeInitialSetup(countryCode: String, countryName: String) {
        scope.launch {
            preferencesRepository.saveInitialCountry(countryCode, countryName)
            _state.update {
                it.copy(
                    hasCompletedSetup = true,
                    selectedCountryCode = countryCode,
                    selectedCountryName = countryName
                )
            }
            appendLog("Default region set to $countryName ($countryCode)", isSuccess = true)
            notifyQuickSettingsTile()
        }
    }

    fun selectCountry(
        countryCode: String,
        countryName: String,
        connectNow: Boolean = false
    ) {
        scope.launch {
            val previousCode = _state.value.selectedCountryCode
            preferencesRepository.setSelectedCountry(countryCode, countryName)
            _state.update {
                it.copy(
                    selectedCountryCode = countryCode,
                    selectedCountryName = countryName
                )
            }
            appendLog("Target country changed to $countryName")
            notifyQuickSettingsTile()

            val currentlyActive = isActiveOrConnecting(_state.value.phase)
            if ((currentlyActive && !previousCode.equals(countryCode, ignoreCase = true)) || connectNow) {
                if (hasVpnPermission()) {
                    connect(resetFailures = true, forceRestart = true)
                }
            }
        }
    }

    fun setAutoFailoverEnabled(enabled: Boolean) {
        scope.launch {
            preferencesRepository.setAutoFailoverEnabled(enabled)
            appendLog(if (enabled) "Auto-failover enabled" else "Auto-failover paused")
        }
    }

    fun setStrictLatencyProbe(enabled: Boolean) {
        scope.launch {
            preferencesRepository.setStrictLatencyProbe(enabled)
        }
    }

    fun setDarkThemeEnabled(enabled: Boolean) {
        scope.launch {
            preferencesRepository.setDarkThemeEnabled(enabled)
        }
    }

    fun connect(resetFailures: Boolean = true, forceRestart: Boolean = false) {
        if (!hasVpnPermission()) {
            _state.update {
                it.copy(
                    phase = VpnConnectionPhase.ERROR,
                    errorMessage = "VPN permission is required by Android before connecting."
                )
            }
            notifyQuickSettingsTile()
            return
        }

        val currentPhase = _state.value.phase
        if (!forceRestart && (currentPhase == VpnConnectionPhase.FETCHING_NODES ||
                currentPhase == VpnConnectionPhase.PROBING_FASTEST)
        ) {
            return
        }

        connectJob?.cancel()
        watchdogJob?.cancel()
        userWantsConnected = true
        val gen = ++attemptGeneration

        if (resetFailures) {
            failedServerIps.clear()
        }

        // Start our own FGS immediately so Android's background/FGS privileges stay valid
        // throughout network fetch, TCP latency probing, and multi-node auto-failover.
        startKeepAliveForegroundService()

        connectJob = scope.launch {
            val currentPrefs = preferencesRepository.getSnapshot()
            val targetCode = currentPrefs.selectedCountryCode
            val targetName = currentPrefs.selectedCountryName

            _state.update {
                it.copy(
                    phase = VpnConnectionPhase.FETCHING_NODES,
                    errorMessage = null,
                    downloadBytesPerSec = 0L,
                    uploadBytesPerSec = 0L,
                    totalInBytes = 0L,
                    totalOutBytes = 0L,
                    connectedSinceEpochMs = null
                )
            }
            notifyQuickSettingsTile()

            val servers = _state.value.allServers.ifEmpty {
                vpnGateRepository.fetchServers(forceRefresh = true).getOrElse { err ->
                    disconnectWithError(err.message ?: "Could not load public VPN directory")
                    return@launch
                }
            }

            if (!userWantsConnected || gen != attemptGeneration) return@launch

            val countries = vpnGateRepository.buildCountrySummaries(servers)
            _state.update {
                it.copy(
                    allServers = servers,
                    countries = countries,
                    phase = VpnConnectionPhase.PROBING_FASTEST
                )
            }
            appendLog("Benchmarking fastest nodes in $targetName…")
            notifyQuickSettingsTile()

            val ranked = vpnGateRepository.getRankedCandidatesForCountry(
                allServers = servers,
                countryCode = targetCode,
                excludedIps = failedServerIps,
                probeLatency = currentPrefs.strictLatencyProbe
            )

            if (!userWantsConnected || gen != attemptGeneration) return@launch

            if (ranked.isEmpty()) {
                disconnectWithError("No live servers currently listed for $targetName. Refresh or try another country.")
                return@launch
            }

            _state.update {
                it.copy(
                    candidateQueue = ranked,
                    currentCandidateIndex = 0
                )
            }
            attemptConnectCandidate(index = 0, generation = gen, isFailover = false)
        }
    }

    fun switchToNextFastest() {
        if (!userWantsConnected && !isActiveOrConnecting(_state.value.phase)) {
            connect(resetFailures = false)
            return
        }
        scope.launch {
            triggerFailover(reason = "Manual switch to next fastest node")
        }
    }

    fun disconnect() {
        userWantsConnected = false
        attemptGeneration++
        connectJob?.cancel()
        watchdogJob?.cancel()
        isTransitioningNode = false

        stopOpenVpnEngine()
        stopKeepAliveForegroundService()

        _state.update {
            it.copy(
                phase = VpnConnectionPhase.DISCONNECTED,
                activeServer = null,
                downloadBytesPerSec = 0L,
                uploadBytesPerSec = 0L,
                connectedSinceEpochMs = null,
                errorMessage = null
            )
        }
        appendLog("VPN disconnected")
        notifyQuickSettingsTile()
    }

    private fun attemptConnectCandidate(index: Int, generation: Long, isFailover: Boolean) {
        if (!userWantsConnected || generation != attemptGeneration) return
        val queue = _state.value.candidateQueue
        if (index !in queue.indices) {
            scope.launch { handleQueueExhausted(generation) }
            return
        }

        val server = queue[index]
        isTransitioningNode = true
        watchdogJob?.cancel()

        _state.update {
            it.copy(
                phase = if (isFailover) VpnConnectionPhase.AUTO_SWITCHING else VpnConnectionPhase.CONNECTING,
                activeServer = server,
                currentCandidateIndex = index,
                connectedSinceEpochMs = null,
                downloadBytesPerSec = 0L,
                uploadBytesPerSec = 0L,
                errorMessage = null
            )
        }
        notifyQuickSettingsTile()

        val pingLabel = "${server.effectivePingMs} ms"
        appendLog(
            if (isFailover) {
                "Auto-switching to #${index + 1} fastest: ${server.countryShort} (${server.ip}, $pingLabel)"
            } else {
                "Connecting to #${index + 1} fastest: ${server.countryShort} (${server.ip}, $pingLabel)"
            }
        )

        try {
            val ovpnConfig = vpnGateRepository.decodeAndSanitizeOvpnConfig(server)
            val label = "${server.countryLong} • #${index + 1} (${server.ip})"
            launchOpenVpnProfileSafely(ovpnConfig, label)
        } catch (t: Throwable) {
            isTransitioningNode = false
            failedServerIps.add(server.ip)
            appendLog("Config launch error on ${server.ip}: ${t.message}", isWarning = true)
            scope.launch {
                delay(300)
                attemptConnectCandidate(index + 1, generation, isFailover = true)
            }
            return
        }

        // Allow brief settle window for OpenVPN to replace any prior profile before listening for drops
        scope.launch {
            delay(1800)
            if (generation == attemptGeneration) {
                isTransitioningNode = false
            }
        }

        // Handshake timeout watchdog: if not connected within 16s, automatically fail over to next fastest
        watchdogJob = scope.launch {
            delay(HANDSHAKE_TIMEOUT_MS)
            if (userWantsConnected &&
                generation == attemptGeneration &&
                _state.value.phase != VpnConnectionPhase.CONNECTED
            ) {
                if (_state.value.autoFailoverEnabled) {
                    triggerFailover("Handshake timeout (16s) on #${index + 1} (${server.ip})")
                } else {
                    disconnectWithError("Connection timed out on ${server.ip}")
                }
            }
        }
    }

    /**
     * Parses the OpenVPN profile and launches OpenVPNService with startService() while
     * PulseGateKeepAliveService holds foreground status—preventing ForegroundServiceDidNotStartInTimeException
     * caused by OpenVPNService suppressing its notification until LEVEL_CONNECTED.
     */
    private fun launchOpenVpnProfileSafely(inlineConfig: String, profileLabel: String) {
        val parser = ConfigParser()
        parser.parseConfig(StringReader(inlineConfig))
        val profile = parser.convertProfile()
        profile.mName = profileLabel
        val checkResult = profile.checkProfile(appContext)
        if (checkResult != OpenVpnR.string.no_error_found) {
            throw IllegalStateException(appContext.getString(checkResult))
        }
        profile.mProfileCreator = appContext.packageName
        profile.mUsername = "vpn"
        profile.mPassword = "vpn"
        VpnProfile.mDoUseOpenVPN3 = false

        ProfileManager.setTemporaryProfile(appContext, profile)
        val startIntent = profile.getStartServiceIntent(appContext, "PulseGate", true)
        try {
            appContext.startService(startIntent)
        } catch (_: IllegalStateException) {
            // Fallback if OS temporarily restricted background startService before FGS finished binding
            ContextCompat.startForegroundService(appContext, startIntent)
        }
    }

    private suspend fun handleOpenVpnState(
        stateName: String,
        logMessage: String,
        level: ConnectionStatus?
    ) {
        if (!userWantsConnected || level == null) return

        // If the user revoked VPN permission in Android System Settings, stop cleanly
        if (!hasVpnPermission()) {
            disconnectWithError("VPN permission was revoked in Android settings.")
            return
        }

        when (level) {
            ConnectionStatus.LEVEL_CONNECTED -> {
                watchdogJob?.cancel()
                isTransitioningNode = false
                if (_state.value.phase != VpnConnectionPhase.CONNECTED) {
                    val server = _state.value.activeServer
                    val idx = _state.value.currentCandidateIndex
                    _state.update {
                        it.copy(
                            phase = VpnConnectionPhase.CONNECTED,
                            connectedSinceEpochMs = System.currentTimeMillis(),
                            errorMessage = null
                        )
                    }
                    if (server != null) {
                        appendLog(
                            "Protected via ${server.countryLong} #${idx + 1} (${server.ip})",
                            isSuccess = true
                        )
                    }
                    notifyQuickSettingsTile()
                }
            }

            ConnectionStatus.LEVEL_AUTH_FAILED,
            ConnectionStatus.LEVEL_WAITING_FOR_USER_INPUT,
            ConnectionStatus.LEVEL_NONETWORK -> {
                if (!isTransitioningNode) {
                    if (_state.value.autoFailoverEnabled) {
                        triggerFailover("Relay dropped ($stateName)")
                    } else {
                        disconnectWithError("Relay disconnected: $logMessage")
                    }
                }
            }

            ConnectionStatus.LEVEL_NOTCONNECTED -> {
                // If OpenVPN's notification "Cancel Connection" button was clicked,
                // OpenVPNService clears ProfileManager's connected VPN profile before stopping.
                if (ProfileManager.getLastConnectedVpn() == null &&
                    _state.value.phase == VpnConnectionPhase.CONNECTED
                ) {
                    disconnect()
                    return
                }

                if (!isTransitioningNode &&
                    (_state.value.phase == VpnConnectionPhase.CONNECTED ||
                        _state.value.phase == VpnConnectionPhase.CONNECTING ||
                        _state.value.phase == VpnConnectionPhase.AUTO_SWITCHING)
                ) {
                    if (_state.value.autoFailoverEnabled) {
                        triggerFailover("Node disconnected ($stateName)")
                    } else {
                        disconnectWithError("Connection closed by remote relay")
                    }
                }
            }

            ConnectionStatus.LEVEL_CONNECTING_SERVER_REPLIED,
            ConnectionStatus.LEVEL_CONNECTING_NO_SERVER_REPLY_YET,
            ConnectionStatus.LEVEL_START,
            ConnectionStatus.LEVEL_VPNPAUSED,
            ConnectionStatus.UNKNOWN_LEVEL -> Unit
        }
    }

    private suspend fun triggerFailover(reason: String) {
        if (!userWantsConnected) return
        val gen = attemptGeneration
        val currentIdx = _state.value.currentCandidateIndex
        val currentServer = _state.value.activeServer
        if (currentServer != null) {
            failedServerIps.add(currentServer.ip)
        }
        watchdogJob?.cancel()
        appendLog("$reason → advancing to next fastest node", isWarning = true)

        val nextIdx = currentIdx + 1
        val queue = _state.value.candidateQueue
        if (nextIdx < queue.size) {
            attemptConnectCandidate(index = nextIdx, generation = gen, isFailover = true)
        } else {
            handleQueueExhausted(gen)
        }
    }

    private suspend fun handleQueueExhausted(generation: Long) {
        if (!userWantsConnected || generation != attemptGeneration) return

        appendLog("All cached nodes tried — fetching fresh public nodes…", isWarning = true)
        _state.update { it.copy(phase = VpnConnectionPhase.FETCHING_NODES) }
        notifyQuickSettingsTile()

        val refreshed = vpnGateRepository.fetchServers(forceRefresh = true)
        val targetCode = _state.value.selectedCountryCode
        val servers = refreshed.getOrNull()
        if (servers != null && servers.isNotEmpty() && userWantsConnected && generation == attemptGeneration) {
            val countries = vpnGateRepository.buildCountrySummaries(servers)
            val freshCandidates = vpnGateRepository.getRankedCandidatesForCountry(
                allServers = servers,
                countryCode = targetCode,
                excludedIps = failedServerIps,
                probeLatency = _state.value.strictLatencyProbe
            ).filterNot { it.ip in failedServerIps }

            if (freshCandidates.isNotEmpty()) {
                _state.update {
                    it.copy(
                        allServers = servers,
                        countries = countries,
                        candidateQueue = freshCandidates,
                        currentCandidateIndex = 0
                    )
                }
                attemptConnectCandidate(index = 0, generation = generation, isFailover = true)
                return
            }
        }

        disconnectWithError(
            "All public relays for ${_state.value.selectedCountryName} are currently busy or unreachable. Try refreshing or switching country."
        )
    }

    private fun disconnectWithError(message: String) {
        userWantsConnected = false
        attemptGeneration++
        watchdogJob?.cancel()
        isTransitioningNode = false
        stopOpenVpnEngine()
        stopKeepAliveForegroundService()

        _state.update {
            it.copy(
                phase = VpnConnectionPhase.ERROR,
                activeServer = null,
                downloadBytesPerSec = 0L,
                uploadBytesPerSec = 0L,
                connectedSinceEpochMs = null,
                errorMessage = message
            )
        }
        appendLog(message, isWarning = true)
        notifyQuickSettingsTile()
    }

    private fun startKeepAliveForegroundService() {
        runCatching {
            val intent = Intent(appContext, PulseGateKeepAliveService::class.java)
            ContextCompat.startForegroundService(appContext, intent)
        }
    }

    private fun stopKeepAliveForegroundService() {
        runCatching {
            appContext.stopService(Intent(appContext, PulseGateKeepAliveService::class.java))
        }
    }

    private fun stopOpenVpnEngine() {
        runCatching {
            val disconnectIntent = Intent(appContext, OpenVPNService::class.java).apply {
                action = OpenVPNService.DISCONNECT_VPN
            }
            appContext.startService(disconnectIntent)
        }
    }

    private fun appendLog(message: String, isWarning: Boolean = false, isSuccess: Boolean = false) {
        val entry = FailoverLogEntry(
            id = logIdCounter.getAndIncrement(),
            timestampEpochMs = System.currentTimeMillis(),
            message = message,
            isWarning = isWarning,
            isSuccess = isSuccess
        )
        _state.update { current ->
            current.copy(failoverLogs = (listOf(entry) + current.failoverLogs).take(40))
        }
    }

    fun notifyQuickSettingsTile() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            runCatching {
                TileService.requestListeningState(
                    appContext,
                    ComponentName(appContext, PulseGateTileService::class.java)
                )
            }
        }
    }

    fun isActiveOrConnecting(phase: VpnConnectionPhase): Boolean {
        return phase == VpnConnectionPhase.CONNECTED ||
            phase == VpnConnectionPhase.CONNECTING ||
            phase == VpnConnectionPhase.AUTO_SWITCHING ||
            phase == VpnConnectionPhase.FETCHING_NODES ||
            phase == VpnConnectionPhase.PROBING_FASTEST
    }

    companion object {
        private const val HANDSHAKE_TIMEOUT_MS = 16_000L
    }
}
