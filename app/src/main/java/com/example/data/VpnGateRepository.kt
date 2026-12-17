package com.example.data

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.TimeUnit

class VpnGateRepository(
    private val preferencesRepository: PreferencesRepository
) {
    private val dohDns by lazy { DohDns() }

    private val httpClient by lazy {
        OkHttpClient.Builder()
            .dns(dohDns)
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    private val cdnAndMirrorEndpoints = listOf(
        "https://download.vpngate.jp/api/iphone/",
        "https://cdn.jsdelivr.net/gh/GeorgeXie2333/vpngate-list-mirror@latest/data/vpngate.csv",
        "https://raw.githubusercontent.com/GeorgeXie2333/vpngate-list-mirror/main/data/vpngate.csv",
        "https://cdn.jsdelivr.net/gh/GeorgeXie2333/vpngate-list-mirror@latest/vpngate.csv",
        "https://raw.githubusercontent.com/GeorgeXie2333/vpngate-list-mirror/main/vpngate.csv"
    )

    private val mirrorDirectoryEndpoints = listOf(
        "https://raw.githubusercontent.com/kusrabyzarc/vpngate-daily-mirrors/main/mirrors.csv",
        "https://cdn.jsdelivr.net/gh/kusrabyzarc/vpngate-daily-mirrors@latest/mirrors.csv"
    )

    suspend fun fetchServers(forceRefresh: Boolean = false): Result<List<VpnServer>> =
        withContext(Dispatchers.IO) {
            if (!forceRefresh) {
                val cached = preferencesRepository.loadCachedDirectory()
                if (cached != null &&
                    cached.servers.isNotEmpty() &&
                    System.currentTimeMillis() - cached.fetchedAtEpochMs < CACHE_TTL_MS
                ) {
                    return@withContext Result.success(cached.servers)
                }
            }

            var lastError: Throwable? = null

            // 1. Race primary VPNGate API against CDN/GitHub mirrors concurrently so ISP blocks never stall startup
            val tieredResult = coroutineScope {
                val directJob = async { fetchCsvFromUrl("https://www.vpngate.net/api/iphone/") }
                val mirrorJob = async { fetchFirstSuccessfulFeed(cdnAndMirrorEndpoints) }

                val directFast = withTimeoutOrNull(2600L) {
                    directJob.await()
                }
                if (directFast != null && directFast.isSuccess) {
                    mirrorJob.cancel()
                    return@coroutineScope directFast
                }

                val mirrorResult = mirrorJob.await()
                if (mirrorResult.isSuccess) {
                    directJob.cancel()
                    return@coroutineScope mirrorResult
                }

                val directLate = runCatching { directJob.await() }.getOrNull()
                if (directLate != null && directLate.isSuccess) {
                    return@coroutineScope directLate
                }

                directLate ?: directFast ?: mirrorResult
            }

            if (tieredResult.isSuccess) {
                val list = tieredResult.getOrThrow()
                preferencesRepository.saveCachedDirectory(
                    CachedDirectory(
                        fetchedAtEpochMs = System.currentTimeMillis(),
                        servers = list
                    )
                )
                return@withContext Result.success(list)
            } else {
                lastError = tieredResult.exceptionOrNull()
            }

            // 2. Discover dynamic official VPNGate mirrors from daily mirror feed if primary & CDN mirrors both fail
            val dynamicMirrors = fetchDynamicMirrorUrls()
            if (dynamicMirrors.isNotEmpty()) {
                val mirrorUrls = dynamicMirrors.take(5).map { "${it.trimEnd('/')}/api/iphone/" }
                val dynamicResult = fetchFirstSuccessfulFeed(mirrorUrls)
                if (dynamicResult.isSuccess) {
                    val list = dynamicResult.getOrThrow()
                    preferencesRepository.saveCachedDirectory(
                        CachedDirectory(
                            fetchedAtEpochMs = System.currentTimeMillis(),
                            servers = list
                        )
                    )
                    return@withContext Result.success(list)
                } else {
                    lastError = dynamicResult.exceptionOrNull() ?: lastError
                }
            }

            // 3. Fallback to stale cache if all network fetches failed
            val staleCache = preferencesRepository.loadCachedDirectory()
            if (staleCache != null && staleCache.servers.isNotEmpty()) {
                return@withContext Result.success(staleCache.servers)
            }

            Result.failure(
                lastError ?: IllegalStateException(
                    "Unable to reach VPN server directory. Check internet connection and tap Retry."
                )
            )
        }

    private suspend fun fetchFirstSuccessfulFeed(urls: List<String>): Result<List<VpnServer>> =
        coroutineScope {
            val channel = kotlinx.coroutines.channels.Channel<Result<List<VpnServer>>>(urls.size)
            val jobs = urls.map { url ->
                async {
                    val res = fetchCsvFromUrl(url)
                    channel.trySend(res)
                }
            }
            var lastFailure: Result<List<VpnServer>> = Result.failure(
                IllegalStateException("No mirror feeds available")
            )
            repeat(urls.size) {
                val result = channel.receive()
                if (result.isSuccess) {
                    jobs.forEach { it.cancel() }
                    channel.close()
                    return@coroutineScope result
                } else {
                    lastFailure = result
                }
            }
            channel.close()
            lastFailure
        }

    private suspend fun fetchCsvFromUrl(url: String): Result<List<VpnServer>> =
        kotlinx.coroutines.suspendCancellableCoroutine { cont ->
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "PulseGateAndroid/1.0")
                .build()

            val call = httpClient.newCall(request)
            cont.invokeOnCancellation { call.cancel() }

            call.enqueue(object : okhttp3.Callback {
                override fun onFailure(call: okhttp3.Call, e: java.io.IOException) {
                    if (cont.isActive) {
                        cont.resumeWith(Result.success(Result.failure(e)))
                    }
                }

                override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {
                    val outcome: Result<List<VpnServer>> = try {
                        response.use { res ->
                            if (!res.isSuccessful) {
                                Result.failure(IllegalStateException("HTTP ${res.code} from relay index"))
                            } else {
                                val body = res.body?.string()
                                if (body.isNullOrBlank()) {
                                    Result.failure(IllegalStateException("Empty response from relay index"))
                                } else {
                                    val parsed = parseVpnGateCsv(body)
                                    if (parsed.isNotEmpty()) {
                                        Result.success(parsed)
                                    } else {
                                        Result.failure(IllegalStateException("No OpenVPN nodes found in feed"))
                                    }
                                }
                            }
                        }
                    } catch (t: Throwable) {
                        Result.failure(t)
                    }
                    if (cont.isActive) {
                        cont.resumeWith(Result.success(outcome))
                    }
                }
            })
        }

    private fun fetchDynamicMirrorUrls(): List<String> {
        val urls = linkedSetOf<String>()
        for (feed in mirrorDirectoryEndpoints) {
            try {
                val request = Request.Builder()
                    .url(feed)
                    .header("User-Agent", "PulseGateAndroid/1.0")
                    .build()
                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use
                    val text = response.body?.string() ?: return@use
                    val regex = Regex("""https://[^\s,"']+""")
                    regex.findAll(text).forEach { match ->
                        val url = match.value.trim()
                        if (!url.contains("github.com") && !url.contains("vpngate.net")) {
                            urls.add(url.substringBefore("/en").substringBefore("/api"))
                        }
                    }
                }
                if (urls.isNotEmpty()) break
            } catch (_: Throwable) {
                // Try next mirror feed
            }
        }
        return urls.toList()
    }

    suspend fun buildCountrySummaries(servers: List<VpnServer>): List<CountrySummary> =
        withContext(Dispatchers.Default) {
            val grouped = servers.groupBy { it.countryShort.uppercase() }
            grouped.mapNotNull { (code, list) ->
                if (code.isBlank() || list.isEmpty()) return@mapNotNull null
                val sorted = rankServersByStaticMetrics(list)
                val best = sorted.first()
                val minPing = sorted.mapNotNull {
                    val p = it.pingMs
                    if (p in 1..2000) p else null
                }.minOrNull() ?: 999
                CountrySummary(
                    countryCode = code,
                    countryName = best.countryLong.ifBlank { code },
                    flagEmoji = countryCodeToFlag(code),
                    serverCount = sorted.size,
                    bestSpeedMbps = best.speedMbps,
                    bestPingMs = minPing,
                    topServers = sorted
                )
            }.sortedWith(
                compareByDescending<CountrySummary> { it.bestSpeedMbps }
                    .thenByDescending { it.serverCount }
            )
        }

    /**
     * Ranks nodes within a country and probes the top candidates concurrently over TCP
     * so dead/firewalled nodes are filtered out before handshake and fastest nodes come first.
     */
    suspend fun getRankedCandidatesForCountry(
        allServers: List<VpnServer>,
        countryCode: String,
        excludedIps: Set<String>,
        probeLatency: Boolean
    ): List<VpnServer> = withContext(Dispatchers.IO) {
        val countryFiltered = if (countryCode == UserPreferences.COUNTRY_AUTO) {
            allServers
        } else {
            allServers.filter { it.countryShort.equals(countryCode, ignoreCase = true) }
        }

        val activePool = countryFiltered
            .filterNot { it.ip in excludedIps }
            .ifEmpty { countryFiltered }

        val staticallyRanked = rankServersByStaticMetrics(activePool)
        if (!probeLatency || staticallyRanked.isEmpty()) {
            return@withContext staticallyRanked
        }

        val probeSlice = staticallyRanked.take(16)
        val remainder = staticallyRanked.drop(16)

        val probed = coroutineScope {
            probeSlice.map { server ->
                async {
                    val tcpLatency = withTimeoutOrNull(2200L) {
                        measureTcpLatencyMs(server.ip, server.port)
                    }
                    server.copy(measuredLatencyMs = tcpLatency)
                }
            }.awaitAll()
        }

        val reachableTcp = probed
            .filter { it.measuredLatencyMs != null }
            .sortedWith(
                compareBy<VpnServer> { it.measuredLatencyMs ?: Int.MAX_VALUE }
                    .thenByDescending { it.speedBps }
            )

        val udpOrUnverified = probed.filter { it.measuredLatencyMs == null }

        if (reachableTcp.isNotEmpty()) {
            reachableTcp + udpOrUnverified + remainder
        } else {
            staticallyRanked
        }
    }

    fun rankServersByStaticMetrics(servers: List<VpnServer>): List<VpnServer> {
        return servers.sortedWith(
            compareByDescending<VpnServer> { computeCompositeScore(it) }
                .thenByDescending { it.speedBps }
                .thenBy { if (it.pingMs > 0) it.pingMs else 9999 }
        )
    }

    private fun computeCompositeScore(server: VpnServer): Double {
        val mbps = server.speedMbps.coerceAtMost(300.0)
        val pingPenalty = if (server.pingMs in 1..2000) server.pingMs * 0.25 else 150.0
        val scoreBonus = (server.score / 100_000.0).coerceAtMost(50.0)
        return (mbps * 2.5) + scoreBonus - pingPenalty
    }

    private fun measureTcpLatencyMs(ip: String, port: Int): Int? {
        return try {
            val start = System.nanoTime()
            Socket().use { socket ->
                socket.connect(InetSocketAddress(ip, port), 1600)
            }
            val elapsedMs = ((System.nanoTime() - start) / 1_000_000L).toInt()
            elapsedMs.coerceAtLeast(1)
        } catch (_: Throwable) {
            null
        }
    }

    fun decodeAndSanitizeOvpnConfig(server: VpnServer): String {
        val rawBytes = Base64.decode(server.openVpnBase64.trim(), Base64.DEFAULT)
        val rawConfig = String(rawBytes, Charsets.UTF_8)
        val lines = rawConfig.lines().toMutableList()

        val hasAuthUserPass = lines.any { it.trim().startsWith("auth-user-pass") }
        if (!hasAuthUserPass) {
            lines.add("auth-user-pass")
        }
        if (lines.none { it.trim().startsWith("connect-retry-max") }) {
            lines.add("connect-retry-max 1")
        }
        if (lines.none { it.trim().startsWith("connect-timeout") }) {
            lines.add("connect-timeout 10")
        }
        return lines.joinToString("\n")
    }

    internal fun parseVpnGateCsv(csv: String): List<VpnServer> {
        val servers = mutableListOf<VpnServer>()
        var headerReached = false

        for (rawLine in csv.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("*")) continue

            if (!headerReached) {
                val lower = line.lowercase()
                if (lower.contains("hostname") && lower.contains("openvpn_configdata_base64")) {
                    headerReached = true
                }
                continue
            }
            if (line.startsWith("#")) continue

            val cols = parseCsvRow(line)
            if (cols.size < 15) continue

            val hostName = cols[0].trim()
            val ip = cols[1].trim()
            val score = cols[2].trim().toLongOrNull() ?: 0L
            val ping = cols[3].trim().toIntOrNull() ?: -1
            val speed = cols[4].trim().toLongOrNull() ?: 0L
            val countryLong = cols[5].trim()
            val countryShort = cols[6].trim().uppercase()
            val sessions = cols[7].trim().toIntOrNull() ?: 0
            val uptime = cols[8].trim().toLongOrNull() ?: 0L
            val totalUsers = cols[9].trim().toLongOrNull() ?: 0L
            val totalTraffic = cols[10].trim().toLongOrNull() ?: 0L
            val operator = cols[12].trim()
            val base64Config = cols[14].trim()

            if (ip.isBlank() || countryShort.isBlank() || base64Config.isBlank()) continue

            val endpointInfo = extractRemoteEndpoint(base64Config)
            servers.add(
                VpnServer(
                    hostName = hostName.ifBlank { ip },
                    ip = ip,
                    score = score,
                    pingMs = ping,
                    speedBps = speed,
                    countryLong = countryLong.ifBlank { countryShort },
                    countryShort = countryShort,
                    numVpnSessions = sessions,
                    uptimeMs = uptime,
                    totalUsers = totalUsers,
                    totalTrafficBytes = totalTraffic,
                    operator = operator,
                    openVpnBase64 = base64Config,
                    port = endpointInfo.first,
                    protocol = endpointInfo.second
                )
            )
        }
        return servers
    }

    private fun extractRemoteEndpoint(base64Config: String): Pair<Int, String> {
        return try {
            // Only decode the first ~1024 base64 chars where remote/proto headers live (before certs)
            val prefixLen = base64Config.length.coerceAtMost(1024)
            val alignedLen = prefixLen - (prefixLen % 4)
            val slice = if (alignedLen >= 4) base64Config.substring(0, alignedLen) else base64Config
            val decoded = String(Base64.decode(slice, Base64.DEFAULT), Charsets.UTF_8)
            var port = 1194
            var proto = "udp"
            for (line in decoded.lineSequence()) {
                val trimmed = line.trim()
                if (trimmed.startsWith("proto ", ignoreCase = true)) {
                    val value = trimmed.substringAfter(" ").trim().lowercase()
                    if (value.startsWith("tcp")) proto = "tcp" else if (value.startsWith("udp")) proto = "udp"
                } else if (trimmed.startsWith("remote ", ignoreCase = true)) {
                    val parts = trimmed.split(' ')
                    if (parts.size >= 3) {
                        port = parts[2].toIntOrNull() ?: port
                    }
                }
            }
            port to proto
        } catch (_: Throwable) {
            1194 to "udp"
        }
    }

    private fun parseCsvRow(line: String): List<String> {
        val result = ArrayList<String>(16)
        val current = StringBuilder()
        var inQuotes = false
        for (ch in line) {
            when {
                ch == '"' -> inQuotes = !inQuotes
                ch == ',' && !inQuotes -> {
                    result.add(current.toString())
                    current.clear()
                }
                else -> current.append(ch)
            }
        }
        result.add(current.toString())
        return result
    }

    companion object {
        private const val CACHE_TTL_MS = 5 * 60 * 1000L
    }
}
