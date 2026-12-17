package com.example.ui.screens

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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoMode
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.FailoverLogEntry
import com.example.ui.theme.LocalPulseGateColors
import com.example.vpn.VpnControllerState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ControlsScreen(
    uiState: VpnControllerState,
    onAddControlPanelTile: () -> Unit,
    onAutoFailoverChanged: (Boolean) -> Unit,
    onStrictProbeChanged: (Boolean) -> Unit,
    onDarkThemeChanged: (Boolean) -> Unit
) {
    val semantic = LocalPulseGateColors.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "header", contentType = "header") {
            Column {
                Text(
                    text = "Controls & Failover",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Manage Control Panel shortcut, auto-switching, and live logs",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Control Panel Quick Settings Tile
        item(key = "control_panel_card", contentType = "control_panel_card") {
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
                            modifier = Modifier.size(42.dp)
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
                                text = "Android Control Panel Shortcut",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Toggle PulseGate ON or OFF directly from the top Quick Settings panel.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Button(
                        onClick = onAddControlPanelTile,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("controls_add_tile_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DashboardCustomize,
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

        // Settings Switches Card
        item(key = "failover_settings", contentType = "settings_card") {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, semantic.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SettingSwitchRow(
                        icon = Icons.Rounded.AutoMode,
                        title = "Auto-Switch Fastest Server",
                        subtitle = "Automatically fail over to #2, #3… in your selected country if a relay stalls or drops.",
                        checked = uiState.autoFailoverEnabled,
                        onCheckedChange = onAutoFailoverChanged,
                        switchTestTag = "auto_failover_switch"
                    )
                    HorizontalDivider(color = semantic.cardBorder)
                    SettingSwitchRow(
                        icon = Icons.Rounded.Speed,
                        title = "Pre-Connect Latency Probe",
                        subtitle = "Measure real TCP reachability across top nodes before connecting.",
                        checked = uiState.strictLatencyProbe,
                        onCheckedChange = onStrictProbeChanged,
                        switchTestTag = "strict_probe_switch"
                    )
                    HorizontalDivider(color = semantic.cardBorder)
                    SettingSwitchRow(
                        icon = Icons.Rounded.DarkMode,
                        title = "Dark Matte Theme",
                        subtitle = "High-contrast dark solid-color surface palette.",
                        checked = uiState.darkThemeEnabled,
                        onCheckedChange = onDarkThemeChanged,
                        switchTestTag = "dark_theme_switch"
                    )
                }
            }
        }

        // Live Failover Activity Log Header
        item(key = "logs_header", contentType = "logs_header") {
            Text(
                text = "Live Auto-Switch Activity",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        if (uiState.failoverLogs.isEmpty()) {
            item(key = "logs_empty", contentType = "logs_empty") {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, semantic.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No connection events yet. Tap Connect to start benchmarking fastest nodes.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(
                items = uiState.failoverLogs,
                key = { it.id },
                contentType = { "log_row" }
            ) { entry ->
                FailoverLogRow(entry = entry)
            }
        }

        item(key = "bottom_spacer", contentType = "spacer") { Spacer(modifier = Modifier.height(12.dp)) }
    }
}

@Composable
private fun SettingSwitchRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    switchTestTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(switchTestTag)
        )
    }
}

@Composable
private fun FailoverLogRow(entry: FailoverLogEntry) {
    val semantic = LocalPulseGateColors.current
    val timeText = remember(entry.timestampEpochMs) {
        SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(entry.timestampEpochMs))
    }
    val bgColor = when {
        entry.isSuccess -> semantic.connectedSubtleBg
        entry.isWarning -> semantic.connectingSubtleBg
        else -> MaterialTheme.colorScheme.surface
    }

    Surface(
        color = bgColor,
        shape = MaterialTheme.shapes.small,
        border = BorderStroke(1.dp, semantic.cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top
        ) {
            Text(
                text = timeText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = entry.message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
        }
    }
}
