package com.example.ui

import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.PulseGateApplication
import com.example.R
import com.example.data.CountrySummary
import com.example.tile.PulseGateTileService
import com.example.vpn.TrafficStats
import com.example.vpn.VpnControllerState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class MainViewModel : ViewModel() {

    private val controller = PulseGateApplication.controller

    val uiState: StateFlow<VpnControllerState> = controller.state
    val trafficStats: StateFlow<TrafficStats> = controller.trafficStats

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _tilePromptMessage = MutableStateFlow<String?>(null)
    val tilePromptMessage: StateFlow<String?> = _tilePromptMessage.asStateFlow()

    val filteredCountries: StateFlow<List<CountrySummary>> =
        combine(
            controller.state.map { it.countries }.distinctUntilChanged(),
            _searchQuery
        ) { countries, query ->
            val trimmed = query.trim()
            if (trimmed.isEmpty()) {
                countries
            } else {
                countries.filter { country ->
                    country.countryName.contains(trimmed, ignoreCase = true) ||
                        country.countryCode.contains(trimmed, ignoreCase = true)
                }
            }
        }
            .flowOn(Dispatchers.Default)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = emptyList()
            )

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun completeInitialSetup(countryCode: String, countryName: String) {
        controller.completeInitialSetup(countryCode, countryName)
    }

    fun selectCountry(countryCode: String, countryName: String, connectNow: Boolean) {
        controller.selectCountry(countryCode, countryName, connectNow)
    }

    fun connect() {
        controller.connect(resetFailures = true)
    }

    fun disconnect() {
        controller.disconnect()
    }

    fun switchToNextFastest() {
        controller.switchToNextFastest()
    }

    fun refreshDirectory() {
        controller.refreshDirectory(forceRefresh = true)
    }

    fun setAutoFailoverEnabled(enabled: Boolean) {
        controller.setAutoFailoverEnabled(enabled)
    }

    fun setStrictLatencyProbe(enabled: Boolean) {
        controller.setStrictLatencyProbe(enabled)
    }

    fun setDarkThemeEnabled(enabled: Boolean) {
        controller.setDarkThemeEnabled(enabled)
    }

    fun clearTilePromptMessage() {
        _tilePromptMessage.value = null
    }

    fun requestAddControlPanelTile(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val statusBarManager = context.getSystemService(StatusBarManager::class.java)
            if (statusBarManager == null) {
                _tilePromptMessage.value = "Swipe down twice from the top of your screen, tap Edit, and drag PulseGate VPN into Quick Settings."
                return
            }
            statusBarManager.requestAddTileService(
                ComponentName(context, PulseGateTileService::class.java),
                context.getString(R.string.qs_tile_label),
                Icon.createWithResource(context, R.drawable.ic_qs_tile),
                ContextCompat.getMainExecutor(context)
            ) { resultCode ->
                _tilePromptMessage.value = when (resultCode) {
                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED ->
                        "PulseGate VPN added to your Control Panel!"
                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED ->
                        "PulseGate VPN is already in your Control Panel."
                    else ->
                        "Swipe down twice from the top, tap Edit, and drag PulseGate VPN into your tiles."
                }
            }
        } else {
            _tilePromptMessage.value =
                "Swipe down twice from the top of your screen, tap the Edit (pencil) icon, and drag PulseGate VPN into your Control Panel."
        }
    }
}
