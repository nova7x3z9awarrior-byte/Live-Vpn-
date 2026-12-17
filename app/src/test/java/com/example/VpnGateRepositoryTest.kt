package com.example

import android.util.Base64
import com.example.data.PreferencesRepository
import com.example.data.UserPreferences
import com.example.data.VpnGateRepository
import com.example.data.countryCodeToFlag
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class VpnGateRepositoryTest {

    @Test
    fun `parses VPNGate CSV and ranks fastest server first per country`() = runTest {
        val context = RuntimeEnvironment.getApplication()
        val repo = VpnGateRepository(PreferencesRepository(context))

        val sampleOvpnTcp = Base64.encodeToString(
            "client\ndev tun\nproto tcp\nremote 203.0.113.10 443\n".toByteArray(),
            Base64.NO_WRAP
        )
        val sampleOvpnUdp = Base64.encodeToString(
            "client\ndev tun\nproto udp\nremote 198.51.100.20 1194\n".toByteArray(),
            Base64.NO_WRAP
        )

        val csv = """
            *vpn_servers
            #HostName,IP,Score,Ping,Speed,CountryLong,CountryShort,NumVpnSessions,Uptime,TotalUsers,TotalTraffic,LogType,Operator,Message,OpenVPN_ConfigData_Base64
            jp-slow,198.51.100.20,100000,45,15000000,Japan,JP,12,100000,500,1000000,2weeks,"Univ, A",,$sampleOvpnUdp
            jp-fast,203.0.113.10,950000,12,180000000,Japan,JP,8,200000,900,5000000,2weeks,UnivB,,$sampleOvpnTcp
            us-fast,192.0.2.50,800000,22,95000000,United States,US,4,300000,200,2000000,2weeks,NodeUS,,$sampleOvpnTcp
            *
        """.trimIndent()

        val parsed = repo.parseVpnGateCsv(csv)
        assertEquals(3, parsed.size)

        val jpFast = parsed.first { it.hostName == "jp-fast" }
        assertEquals(443, jpFast.port)
        assertEquals("tcp", jpFast.protocol)

        val jpSlow = parsed.first { it.hostName == "jp-slow" }
        assertEquals("Univ, A", jpSlow.operator)

        val countries = repo.buildCountrySummaries(parsed)
        assertEquals(2, countries.size)
        assertEquals("JP", countries.first().countryCode)
        assertEquals("jp-fast", countries.first().topServers.first().hostName)
        assertEquals("jp-slow", countries.first().topServers[1].hostName)
    }

    @Test
    fun `parses mirror CSV header without leading hash prefix`() {
        val context = RuntimeEnvironment.getApplication()
        val repo = VpnGateRepository(PreferencesRepository(context))

        val sampleOvpnTcp = Base64.encodeToString(
            "client\ndev tun\nproto tcp\nremote 203.0.113.77 443\n".toByteArray(),
            Base64.NO_WRAP
        )

        val mirrorCsv = """
            HostName,IP,Score,Ping,Speed,CountryLong,CountryShort,NumVpnSessions,Uptime,TotalUsers,TotalTraffic,LogType,Operator,Message,OpenVPN_ConfigData_Base64
            sg-mirror-01,203.0.113.77,880000,19,110000000,Singapore,SG,7,150000,320,4000000,2weeks,MirrorOp,,$sampleOvpnTcp
        """.trimIndent()

        val parsed = repo.parseVpnGateCsv(mirrorCsv)
        assertEquals(1, parsed.size)
        assertEquals("SG", parsed.first().countryShort)
        assertEquals(443, parsed.first().port)
    }

    @Test
    fun `failover exclusion shifts to second fastest node in selected country`() = runTest {
        val context = RuntimeEnvironment.getApplication()
        val repo = VpnGateRepository(PreferencesRepository(context))

        val ovpn = Base64.encodeToString(
            "client\ndev tun\nproto udp\nremote 198.51.100.1 1194\n".toByteArray(),
            Base64.NO_WRAP
        )

        val csv = """
            *vpn_servers
            #HostName,IP,Score,Ping,Speed,CountryLong,CountryShort,NumVpnSessions,Uptime,TotalUsers,TotalTraffic,LogType,Operator,Message,OpenVPN_ConfigData_Base64
            jp-1,198.51.100.1,990000,10,200000000,Japan,JP,5,100000,100,100000,2weeks,Op1,,$ovpn
            jp-2,198.51.100.2,850000,18,120000000,Japan,JP,6,100000,100,100000,2weeks,Op2,,$ovpn
            us-1,192.0.2.10,999999,5,300000000,United States,US,2,100000,100,100000,2weeks,OpUS,,$ovpn
            *
        """.trimIndent()

        val servers = repo.parseVpnGateCsv(csv)
        val firstPass = repo.getRankedCandidatesForCountry(
            allServers = servers,
            countryCode = "JP",
            excludedIps = emptySet(),
            probeLatency = false
        )
        assertEquals(2, firstPass.size)
        assertEquals("jp-1", firstPass.first().hostName)

        // Exclude jp-1 after simulated drop/timeout -> jp-2 must become #1 candidate
        val failoverPass = repo.getRankedCandidatesForCountry(
            allServers = servers,
            countryCode = "JP",
            excludedIps = setOf("198.51.100.1"),
            probeLatency = false
        )
        assertEquals(1, failoverPass.size)
        assertEquals("jp-2", failoverPass.first().hostName)

        // Global AUTO returns all countries ranked fastest first
        val autoPass = repo.getRankedCandidatesForCountry(
            allServers = servers,
            countryCode = UserPreferences.COUNTRY_AUTO,
            excludedIps = emptySet(),
            probeLatency = false
        )
        assertEquals(3, autoPass.size)
        assertEquals("us-1", autoPass.first().hostName)
    }

    @Test
    fun `sanitize config adds non-blocking auth and timeout directives`() {
        val context = RuntimeEnvironment.getApplication()
        val repo = VpnGateRepository(PreferencesRepository(context))

        val rawOvpn = Base64.encodeToString(
            "client\ndev tun\nproto tcp\nremote 203.0.113.10 443\n".toByteArray(),
            Base64.NO_WRAP
        )
        val server = repo.parseVpnGateCsv(
            """
            *vpn_servers
            #HostName,IP,Score,Ping,Speed,CountryLong,CountryShort,NumVpnSessions,Uptime,TotalUsers,TotalTraffic,LogType,Operator,Message,OpenVPN_ConfigData_Base64
            node1,203.0.113.10,500,15,50000000,Japan,JP,1,1000,10,1000,2weeks,Op,,$rawOvpn
            *
            """.trimIndent()
        ).first()

        val sanitized = repo.decodeAndSanitizeOvpnConfig(server)
        assertTrue(sanitized.contains("auth-user-pass"))
        assertTrue(sanitized.contains("connect-retry-max 1"))
        assertTrue(sanitized.contains("connect-timeout 10"))
    }

    @Test
    fun `country code produces valid regional flag emoji`() {
        val jpFlag = countryCodeToFlag("JP")
        assertTrue(jpFlag.isNotBlank())
        assertEquals("\uD83C\uDDEF\uD83C\uDDF5", jpFlag)
    }
}
