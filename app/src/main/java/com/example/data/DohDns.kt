package com.example.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.InetAddress
import java.net.URLEncoder
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

@Serializable
private data class DohResponse(
    @SerialName("Answer") val answers: List<DohAnswer>? = null
)

@Serializable
private data class DohAnswer(
    val type: Int = 0,
    val data: String = ""
)

/**
 * Lightweight DNS-over-HTTPS resolver using Cloudflare (1.1.1.1) and Google (8.8.8.8)
 * bootstrapped directly by IP so ISP DNS blocks on VPN directories are bypassed cleanly.
 */
class DohDns : Dns {

    private val json = Json { ignoreUnknownKeys = true }
    private val cache = ConcurrentHashMap<String, CacheEntry>()

    private val bootstrapClient = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(3, TimeUnit.SECONDS)
        .dns(object : Dns {
            override fun lookup(hostname: String): List<InetAddress> = when (hostname) {
                "1.1.1.1" -> listOf(InetAddress.getByAddress(byteArrayOf(1, 1, 1, 1)))
                "1.0.0.1" -> listOf(InetAddress.getByAddress(byteArrayOf(1, 0, 0, 1)))
                "dns.google" -> listOf(
                    InetAddress.getByAddress(byteArrayOf(8, 8, 8, 8)),
                    InetAddress.getByAddress(byteArrayOf(8, 8, 4, 4))
                )
                else -> Dns.SYSTEM.lookup(hostname)
            }
        })
        .build()

    override fun lookup(hostname: String): List<InetAddress> {
        if (isIpLiteral(hostname)) {
            return Dns.SYSTEM.lookup(hostname)
        }
        val now = System.currentTimeMillis()
        cache[hostname]?.let { cached ->
            if (now - cached.timestampMs < DNS_CACHE_TTL_MS && cached.addresses.isNotEmpty()) {
                return cached.addresses
            }
        }

        // Try DoH first so poisoned/blocked ISP DNS entries don't fail or hijack connections
        val dohAddresses = queryDoh("https://1.1.1.1/dns-query", hostname)
            ?: queryDoh("https://dns.google/resolve", hostname)

        if (!dohAddresses.isNullOrEmpty()) {
            cache[hostname] = CacheEntry(now, dohAddresses)
            return dohAddresses
        }

        // Fallback to system DNS
        return try {
            val sys = Dns.SYSTEM.lookup(hostname)
            if (sys.isNotEmpty()) {
                cache[hostname] = CacheEntry(now, sys)
            }
            sys
        } catch (e: UnknownHostException) {
            throw e
        }
    }

    private fun queryDoh(endpointBase: String, hostname: String): List<InetAddress>? {
        return try {
            val encoded = URLEncoder.encode(hostname, "UTF-8")
            val request = Request.Builder()
                .url("$endpointBase?name=$encoded&type=A")
                .header("Accept", "application/dns-json")
                .build()

            bootstrapClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val body = response.body?.string() ?: return null
                val parsed = json.decodeFromString<DohResponse>(body)
                val ips = parsed.answers.orEmpty()
                    .filter { it.type == 1 && it.data.isNotBlank() }
                    .mapNotNull { ipStr ->
                        runCatching { InetAddress.getByName(ipStr.data.trim()) }.getOrNull()
                    }
                ips.ifEmpty { null }
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun isIpLiteral(host: String): Boolean {
        val parts = host.split('.')
        if (parts.size == 4 && parts.all { p -> p.toIntOrNull()?.let { it in 0..255 } == true }) {
            return true
        }
        return host.contains(':')
    }

    private data class CacheEntry(
        val timestampMs: Long,
        val addresses: List<InetAddress>
    )

    companion object {
        private const val DNS_CACHE_TTL_MS = 10 * 60 * 1000L
    }
}
