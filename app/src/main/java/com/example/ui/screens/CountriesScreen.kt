package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.CountrySummary
import com.example.data.UserPreferences
import com.example.data.VpnServer
import com.example.ui.components.SolidTag
import com.example.ui.components.formatMbps
import com.example.ui.theme.LocalPulseGateColors
import com.example.vpn.VpnControllerState

@Composable
fun CountriesScreen(
    uiState: VpnControllerState,
    countries: List<CountrySummary>,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onRefresh: () -> Unit,
    onSelectCountry: (countryCode: String, countryName: String) -> Unit
) {
    val semantic = LocalPulseGateColors.current
    var expandedCode by remember { mutableStateOf<String?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        // Header + Search
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "VPN Countries",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Tap any country to auto-connect its fastest node",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                IconButton(
                    onClick = onRefresh,
                    enabled = !uiState.isRefreshingDirectory,
                    modifier = Modifier.testTag("refresh_countries_button")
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

            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = { Text(stringResource(R.string.search_countries_hint)) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("countries_search_input")
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = UserPreferences.COUNTRY_AUTO, contentType = "auto_card") {
                val isSelected = uiState.selectedCountryCode == UserPreferences.COUNTRY_AUTO
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            onSelectCountry(UserPreferences.COUNTRY_AUTO, "Fastest Global")
                        }
                        .testTag("country_card_AUTO"),
                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(
                        width = if (isSelected) 2.dp else 1.dp,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else semantic.cardBorder
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(text = "\uD83C\uDF10", fontSize = 26.sp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Fastest Global (Auto)",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${uiState.allServers.size} total nodes • Best worldwide speed",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = "Selected",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            if (countries.isEmpty() && !uiState.isRefreshingDirectory) {
                item(key = "empty_state", contentType = "empty_state") {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, semantic.cardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Public,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(32.dp)
                            )
                            val emptyMessage = when {
                                searchQuery.isNotBlank() ->
                                    "No countries match \"$searchQuery\"."
                                !uiState.errorMessage.isNullOrBlank() ->
                                    "Unable to reach directory: ${uiState.errorMessage}"
                                else ->
                                    "No public countries loaded yet. Tap below to retry sync."
                            }
                            Text(
                                text = emptyMessage,
                                style = MaterialTheme.typography.bodyLarge
                            )
                            OutlinedButton(onClick = onRefresh) {
                                Text(stringResource(R.string.action_refresh_servers))
                            }
                        }
                    }
                }
            } else {
                items(
                    items = countries,
                    key = { it.countryCode },
                    contentType = { "country_card" }
                ) { country ->
                    val isSelected = uiState.selectedCountryCode.equals(country.countryCode, ignoreCase = true)
                    val isExpanded = expandedCode == country.countryCode

                    CountryRelayCard(
                        country = country,
                        isSelected = isSelected,
                        isExpanded = isExpanded,
                        activeIp = uiState.activeServer?.ip,
                        onSelect = { onSelectCountry(country.countryCode, country.countryName) },
                        onToggleExpand = {
                            expandedCode = if (isExpanded) null else country.countryCode
                        }
                    )
                }
            }

            item(key = "bottom_spacer", contentType = "spacer") { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun CountryRelayCard(
    country: CountrySummary,
    isSelected: Boolean,
    isExpanded: Boolean,
    activeIp: String?,
    onSelect: () -> Unit,
    onToggleExpand: () -> Unit
) {
    val semantic = LocalPulseGateColors.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("country_card_${country.countryCode}"),
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected) MaterialTheme.colorScheme.primary else semantic.cardBorder
        )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onSelect)
                    .padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(text = country.flagEmoji, fontSize = 26.sp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = country.countryName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${country.serverCount} nodes • ${country.bestPingMs} ms ping",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                SolidTag(
                    text = formatMbps(country.bestSpeedMbps),
                    containerColor = if (isSelected) MaterialTheme.colorScheme.primary else semantic.subtleSurface,
                    contentColor = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                )

                // Unsized IconButton preserves 48.dp touch target
                IconButton(
                    onClick = onToggleExpand,
                    modifier = Modifier.testTag("expand_country_${country.countryCode}")
                ) {
                    Icon(
                        imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (isExpanded) "Collapse nodes" else "Inspect nodes"
                    )
                }
            }

            AnimatedVisibility(visible = isExpanded) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(color = semantic.cardBorder)
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Top Ranked Nodes (Fastest First)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        country.topServers.take(6).forEachIndexed { idx, server ->
                            ServerRankRow(
                                rank = idx + 1,
                                server = server,
                                isActive = server.ip == activeIp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ServerRankRow(
    rank: Int,
    server: VpnServer,
    isActive: Boolean
) {
    val semantic = LocalPulseGateColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "#$rank • ${server.ip}:${server.port} (${server.protocol.uppercase()})",
                style = MaterialTheme.typography.labelMedium,
                color = if (isActive) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${server.numVpnSessions} sessions • ${server.operator.ifBlank { server.hostName }}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        SolidTag(
            text = "${formatMbps(server.speedMbps)} • ${server.effectivePingMs}ms",
            containerColor = if (isActive) semantic.connectedSubtleBg else semantic.subtleSurface,
            contentColor = MaterialTheme.colorScheme.onSurface
        )
    }
}
