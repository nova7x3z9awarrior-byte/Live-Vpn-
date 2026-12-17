package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoMode
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.UserPreferences
import com.example.data.VpnConnectionPhase
import com.example.data.countryCodeToFlag
import com.example.ui.components.MetricCard
import com.example.ui.components.PulseGateLogoMark
import com.example.ui.components.SolidTag
import com.example.ui.components.formatDuration
import com.example.ui.components.formatMbps
import com.example.ui.components.formatThroughput
import com.example.ui.components.formatTotalData
import com.example.ui.theme.LocalPulseGateColors
import com.example.ui.theme.PureWhite
import com.example.vpn.TrafficStats
import com.example.vpn.VpnControllerState
import kotlinx.coroutines.delay

@Composable
fun HomeScreen(
    uiState: VpnControllerState,
    trafficStats: TrafficStats = TrafficStats(),
    onConnectClick: () -> Unit,
    onDisconnectClick: () -> Unit,
    onSwitchNextClick: () -> Unit,
    onChangeCountryClick: () -> Unit,
    onRefreshDirectory: () -> Unit,
    onAddControlPanelTile: () -> Unit
) {
    val semantic = LocalPulseGateColors.current

    val isConnectingOrActive = uiState.phase == VpnConnectionPhase.CONNECTED ||
        uiState.phase == VpnConnectionPhase.CONNECTING ||
        uiState.phase == VpnConnectionPhase.AUTO_SWITCHING ||
        uiState.phase == VpnConnectionPhase.FETCHING_NODES ||
        uiState.phase == VpnConnectionPhase.PROBING_FASTEST

    val targetHeroColor = when (uiState.phase) {
        VpnConnectionPhase.CONNECTED -> semantic.connectedBg
        VpnConnectionPhase.FETCHING_NODES,
        VpnConnectionPhase.PROBING_FASTEST,
        VpnConnectionPhase.CONNECTING,
        VpnConnectionPhase.AUTO_SWITCHING -> semantic.connectingBg
        VpnConnectionPhase.ERROR -> semantic.errorBg
        VpnConnectionPhase.DISCONNECTED -> MaterialTheme.colorScheme.surface
    }
    val heroBg by animateColorAsState(
        targetValue = targetHeroColor,
        animationSpec = tween(220),
        label = "hero_bg"
    )
    val heroOnColor = if (uiState.phase == VpnConnectionPhase.DISCONNECTED) {
        MaterialTheme.colorScheme.onSurface
    } else {
        PureWhite
    }
    val heroMutedOnColor = if (uiState.phase == VpnConnectionPhase.DISCONNECTED) {
        MaterialTheme.colorScheme.onSurfaceVariant
    } else {
        PureWhite.copy(alpha = 0.85f)
    }

    val selectedCountrySummary = remember(uiState.countries, uiState.selectedCountryCode) {
        uiState.countries.firstOrNull {
            it.countryCode.equals(uiState.selectedCountryCode, ignoreCase = true)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Top Header
        item(key = "header", contentType = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    PulseGateLogoMark(
                        size = 40.dp,
                        contentDescriptionText = stringResource(R.string.cd_app_logo)
                    )
                    Column {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "${uiState.allServers.size} public nodes online",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (uiState.autoFailoverEnabled) {
                        SolidTag(
                            text = "AUTO-SWITCH",
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                    IconButton(
                        onClick = onRefreshDirectory,
                        enabled = !uiState.isRefreshingDirectory,
                        modifier = Modifier.testTag("home_refresh_button")
                    ) {
                        if (uiState.isRefreshingDirectory) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = stringResource(R.string.cd_refresh)
                            )
                        }
                    }
                }
            }
        }

        // Solid Hero Status Card
        item(key = "hero_card", contentType = "hero_card") {
            val statusLabel = when (uiState.phase) {
                VpnConnectionPhase.DISCONNECTED -> stringResource(R.string.status_disconnected)
                VpnConnectionPhase.FETCHING_NODES -> stringResource(R.string.status_fetching)
                VpnConnectionPhase.PROBING_FASTEST -> "BENCHMARKING SPEED"
                VpnConnectionPhase.CONNECTING -> stringResource(R.string.status_connecting)
                VpnConnectionPhase.AUTO_SWITCHING -> stringResource(R.string.status_switching)
                VpnConnectionPhase.CONNECTED -> stringResource(R.string.status_connected)
                VpnConnectionPhase.ERROR -> stringResource(R.string.status_error)
            }

            Surface(
                color = heroBg,
                shape = MaterialTheme.shapes.large,
                border = if (uiState.phase == VpnConnectionPhase.DISCONNECTED) {
                    BorderStroke(1.dp, semantic.cardBorder)
                } else {
                    null
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = if (uiState.phase == VpnConnectionPhase.DISCONNECTED) {
                                semantic.subtleSurface
                            } else {
                                Color.Black.copy(alpha = 0.22f)
                            },
                            shape = MaterialTheme.shapes.small
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    color = if (uiState.phase == VpnConnectionPhase.DISCONNECTED) {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    } else {
                                        PureWhite
                                    },
                                    shape = CircleShape,
                                    modifier = Modifier.size(8.dp)
                                ) {}
                                Text(
                                    text = statusLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = heroOnColor
                                )
                            }
                        }

                        SessionTimerText(
                            isConnected = uiState.phase == VpnConnectionPhase.CONNECTED,
                            connectedSinceEpochMs = uiState.connectedSinceEpochMs,
                            color = heroOnColor
                        )
                    }

                    // Active Country + Relay Details
                    val activeServer = uiState.activeServer
                    val displayCountry = activeServer?.countryLong ?: uiState.selectedCountryName
                    val displayFlag = countryCodeToFlag(activeServer?.countryShort ?: uiState.selectedCountryCode)

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(text = displayFlag, fontSize = 36.sp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = displayCountry,
                                style = MaterialTheme.typography.headlineMedium,
                                color = heroOnColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val subline = when {
                                activeServer != null ->
                                    "Node #${uiState.currentCandidateIndex + 1} • ${activeServer.ip} • ${activeServer.effectivePingMs} ms"
                                uiState.selectedCountryCode == UserPreferences.COUNTRY_AUTO ->
                                    "Automatically selects fastest worldwide node"
                                selectedCountrySummary != null ->
                                    "${selectedCountrySummary.serverCount} live nodes • Top ${formatMbps(selectedCountrySummary.bestSpeedMbps)}"
                                else ->
                                    "Tap Connect to benchmark fastest node"
                            }
                            Text(
                                text = subline,
                                style = MaterialTheme.typography.bodyMedium,
                                color = heroMutedOnColor,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (!uiState.errorMessage.isNullOrBlank()) {
                        Surface(
                            color = Color.Black.copy(alpha = 0.22f),
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = uiState.errorMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = PureWhite,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    // Primary Solid Connect / Disconnect CTA
                    val buttonBg = if (isConnectingOrActive) {
                        PureWhite
                    } else {
                        MaterialTheme.colorScheme.primary
                    }
                    val buttonContentColor = if (isConnectingOrActive) {
                        heroBg
                    } else {
                        MaterialTheme.colorScheme.onPrimary
                    }

                    Button(
                        onClick = {
                            if (isConnectingOrActive) onDisconnectClick() else onConnectClick()
                        },
                        shape = MaterialTheme.shapes.medium,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = buttonBg,
                            contentColor = buttonContentColor
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .testTag("vpn_connect_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PowerSettingsNew,
                            contentDescription = stringResource(R.string.cd_connect_toggle),
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = when {
                                uiState.phase == VpnConnectionPhase.CONNECTED -> stringResource(R.string.action_disconnect)
                                isConnectingOrActive -> "Cancel Connection"
                                else -> stringResource(R.string.action_connect)
                            },
                            style = MaterialTheme.typography.labelLarge
                        )
                    }

                    if (isConnectingOrActive && uiState.candidateQueue.size > 1) {
                        OutlinedButton(
                            onClick = onSwitchNextClick,
                            shape = MaterialTheme.shapes.medium,
                            border = BorderStroke(1.dp, PureWhite.copy(alpha = 0.55f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = PureWhite),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("switch_next_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SwapHoriz,
                                contentDescription = stringResource(R.string.cd_switch_next),
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.action_switch_next),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }
        }

        // Live Speed & Queue Telemetry
        item(key = "telemetry_row", contentType = "telemetry_row") {
            SpeedTelemetryRow(trafficStats = trafficStats)
        }

        // Fastest Rank & Failover Card
        item(key = "failover_row", contentType = "failover_row") {
            val active = uiState.activeServer
            val queueTotal = uiState.candidateQueue.size
            val queueValue = if (active != null && queueTotal > 0) {
                "#${uiState.currentCandidateIndex + 1} of $queueTotal"
            } else if (selectedCountrySummary != null) {
                "${selectedCountrySummary.serverCount} nodes"
            } else {
                "${uiState.allServers.size} nodes"
            }
            val speedText = if (active != null) {
                "${formatMbps(active.speedMbps)} • ${active.protocol.uppercase()}"
            } else if (selectedCountrySummary != null) {
                "Top ${formatMbps(selectedCountrySummary.bestSpeedMbps)}"
            } else {
                "Ready to rank"
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MetricCard(
                    label = "Relay Rank",
                    value = queueValue,
                    subtitle = speedText,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Speed,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    modifier = Modifier.weight(1f)
                )
                MetricCard(
                    label = "Auto-Failover",
                    value = if (uiState.autoFailoverEnabled) "Active" else "Off",
                    subtitle = if (uiState.strictLatencyProbe) "TCP probe enabled" else "Directory score",
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.AutoMode,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Selected Country Quick-Switch Strip
        item(key = "selected_country_card", contentType = "country_card") {
            Surface(
                onClick = onChangeCountryClick,
                color = MaterialTheme.colorScheme.surface,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, semantic.cardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("change_country_button")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = countryCodeToFlag(uiState.selectedCountryCode),
                        fontSize = 26.sp
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Target Country: ${uiState.selectedCountryName}",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.action_change_country) + " • Switches to fastest node automatically",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Quick Settings Control Panel Shortcut Card
        item(key = "qs_tile_card", contentType = "qs_tile_card") {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, semantic.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DashboardCustomize,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(9.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Control Panel Quick Toggle",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Turn PulseGate VPN on or off straight from your top Android Quick Settings panel.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = onAddControlPanelTile,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("add_qs_tile_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.action_add_tile),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SessionTimerText(
    isConnected: Boolean,
    connectedSinceEpochMs: Long?,
    color: Color
) {
    var nowMs by remember(isConnected, connectedSinceEpochMs) {
        mutableLongStateOf(System.currentTimeMillis())
    }
    LaunchedEffect(isConnected, connectedSinceEpochMs) {
        if (isConnected && connectedSinceEpochMs != null) {
            while (true) {
                nowMs = System.currentTimeMillis()
                delay(1000L)
            }
        }
    }
    val text = if (isConnected && connectedSinceEpochMs != null) {
        formatDuration(nowMs - connectedSinceEpochMs)
    } else {
        "00:00:00"
    }
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = color
    )
}

@Composable
private fun SpeedTelemetryRow(trafficStats: TrafficStats) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        MetricCard(
            label = "Download",
            value = formatThroughput(trafficStats.downloadBytesPerSec),
            subtitle = "Total ${formatTotalData(trafficStats.totalInBytes)}",
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.ArrowDownward,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(16.dp)
                )
            },
            modifier = Modifier.weight(1f)
        )
        MetricCard(
            label = "Upload",
            value = formatThroughput(trafficStats.uploadBytesPerSec),
            subtitle = "Total ${formatTotalData(trafficStats.totalOutBytes)}",
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.ArrowUpward,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
            },
            modifier = Modifier.weight(1f)
        )
    }
}
