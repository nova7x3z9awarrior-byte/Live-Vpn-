package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import com.example.data.CountrySummary
import com.example.data.VpnConnectionPhase
import com.example.data.VpnServer
import com.example.ui.screens.ControlsScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.theme.PulseGateTheme
import com.example.vpn.TrafficStats
import com.example.vpn.VpnControllerState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PulseGateUiRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val sampleServer = VpnServer(
        hostName = "jp-relay-01",
        ip = "203.0.113.10",
        score = 920000L,
        pingMs = 14,
        speedBps = 140_000_000L,
        countryLong = "Japan",
        countryShort = "JP",
        numVpnSessions = 10,
        uptimeMs = 86_400_000L,
        totalUsers = 500L,
        totalTrafficBytes = 10_000_000L,
        operator = "UnivRelay",
        openVpnBase64 = "",
        port = 443,
        protocol = "tcp",
        measuredLatencyMs = 18
    )

    private val sampleCountries = listOf(
        CountrySummary(
            countryCode = "JP",
            countryName = "Japan",
            flagEmoji = "\uD83C\uDDEF\uD83C\uDDF5",
            serverCount = 12,
            bestSpeedMbps = 140.0,
            bestPingMs = 14,
            topServers = listOf(sampleServer)
        )
    )

    @Test
    fun `onboarding allows picking country and continuing with shortcut enabled`() {
        var capturedCode = ""
        var capturedName = ""
        var capturedTileFlag = false

        composeRule.setContent {
            PulseGateTheme(darkTheme = true) {
                OnboardingScreen(
                    uiState = VpnControllerState(allServers = listOf(sampleServer), countries = sampleCountries),
                    countries = sampleCountries,
                    searchQuery = "",
                    onSearchQueryChange = {},
                    onRefresh = {},
                    onCompleteSetup = { code, name, addTile ->
                        capturedCode = code
                        capturedName = name
                        capturedTileFlag = addTile
                    }
                )
            }
        }

        composeRule.onNodeWithTag("onboarding_country_list")
            .performScrollToNode(androidx.compose.ui.test.hasTestTag("onboarding_country_JP"))
        composeRule.onNodeWithTag("onboarding_country_JP").performClick()
        composeRule.onNodeWithTag("onboarding_continue_button").performClick()

        assertEquals("JP", capturedCode)
        assertEquals("Japan", capturedName)
        assertTrue(capturedTileFlag)
    }

    @Test
    fun `home screen displays protected state and switch-next action`() {
        var switchClicked = false

        composeRule.setContent {
            PulseGateTheme(darkTheme = true) {
                HomeScreen(
                    uiState = VpnControllerState(
                        hasCompletedSetup = true,
                        phase = VpnConnectionPhase.CONNECTED,
                        selectedCountryCode = "JP",
                        selectedCountryName = "Japan",
                        activeServer = sampleServer,
                        candidateQueue = listOf(sampleServer, sampleServer.copy(ip = "203.0.113.11")),
                        currentCandidateIndex = 0,
                        countries = sampleCountries,
                        allServers = listOf(sampleServer),
                        connectedSinceEpochMs = System.currentTimeMillis() - 5000L
                    ),
                    trafficStats = TrafficStats(
                        downloadBytesPerSec = 2_621_440L,
                        uploadBytesPerSec = 524_288L,
                        totalInBytes = 10_485_760L,
                        totalOutBytes = 2_097_152L
                    ),
                    onConnectClick = {},
                    onDisconnectClick = {},
                    onSwitchNextClick = { switchClicked = true },
                    onChangeCountryClick = {},
                    onRefreshDirectory = {},
                    onAddControlPanelTile = {}
                )
            }
        }

        composeRule.onNodeWithText("PROTECTED").assertIsDisplayed()
        composeRule.onNodeWithTag("switch_next_button").performClick()
        assertTrue(switchClicked)
        composeRule.onNodeWithText("2.50 MB/s").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `controls screen toggles auto-failover and triggers control panel tile`() {
        var tileClicked = false
        var failoverToggledTo: Boolean? = null

        composeRule.setContent {
            PulseGateTheme(darkTheme = true) {
                ControlsScreen(
                    uiState = VpnControllerState(autoFailoverEnabled = true),
                    onAddControlPanelTile = { tileClicked = true },
                    onAutoFailoverChanged = { failoverToggledTo = it },
                    onStrictProbeChanged = {},
                    onDarkThemeChanged = {}
                )
            }
        }

        composeRule.onNodeWithTag("controls_add_tile_button").performClick()
        assertTrue(tileClicked)

        composeRule.onNodeWithTag("auto_failover_switch").performClick()
        assertEquals(false, failoverToggledTo)
    }
}
