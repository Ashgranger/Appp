package com.example.engine

import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.example.data.SecureDnsProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.InetAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class DnsTestResult(
    val success: Boolean,
    val latencyMs: Long,
    val resolvedIp: String,
    val message: String
)

/**
 * Lightweight DNS-over-HTTPS (DoH) JSON resolver + OkHttp Dns implementation.
 * Resolves A/AAAA records over encrypted HTTPS when a Secure DNS provider is selected,
 * with in-memory TTL caching and automatic fallback to system DNS.
 */
object SecureDnsResolver : Dns {

    private data class CacheEntry(
        val addresses: List<InetAddress>,
        val expiresAtMs: Long
    )

    @Volatile
    private var activeProvider: SecureDnsProvider = SecureDnsProvider.SYSTEM

    @Volatile
    private var customDohUrl: String = ""

    private val cache = ConcurrentHashMap<String, CacheEntry>()

    private val bootstrapClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(4, TimeUnit.SECONDS)
            .build()
    }

    fun configure(provider: SecureDnsProvider, customUrl: String) {
        if (activeProvider != provider || customDohUrl != customUrl.trim()) {
            activeProvider = provider
            customDohUrl = customUrl.trim()
            cache.clear()
        }
    }

    fun resolveEndpointUrl(
        provider: SecureDnsProvider = activeProvider,
        customUrl: String = customDohUrl
    ): String? {
        return when (provider) {
            SecureDnsProvider.SYSTEM -> null
            SecureDnsProvider.CUSTOM -> customUrl.trim().takeIf {
                it.startsWith("https://", ignoreCase = true)
            }
            else -> provider.dohEndpoint
        }
    }

    override fun lookup(hostname: String): List<InetAddress> {
        val endpoint = resolveEndpointUrl() ?: return Dns.SYSTEM.lookup(hostname)
        val endpointHost = endpoint.toHttpUrlOrNull()?.host
        // Avoid recursive lookup on the DoH resolver's own hostname
        if (endpointHost != null && hostname.equals(endpointHost, ignoreCase = true)) {
            return Dns.SYSTEM.lookup(hostname)
        }

        val now = System.currentTimeMillis()
        cache[hostname]?.takeIf { it.expiresAtMs > now }?.let { return it.addresses }

        val resolved = runCatching { queryDohJson(endpoint, hostname) }.getOrNull()
        if (!resolved.isNullOrEmpty()) {
            cache[hostname] = CacheEntry(resolved, now + 5 * 60_000L)
            return resolved
        }
        return Dns.SYSTEM.lookup(hostname)
    }

    private fun queryDohJson(endpoint: String, hostname: String): List<InetAddress> {
        val separator = if (endpoint.contains("?")) "&" else "?"
        val url = "${endpoint}${separator}name=${hostname}&type=A"
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/dns-json")
            .get()
            .build()
        bootstrapClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            val body = resp.body?.string().orEmpty()
            if (body.isBlank()) return emptyList()
            val json = JSONObject(body)
            val answers = json.optJSONArray("Answer") ?: return emptyList()
            val out = mutableListOf<InetAddress>()
            for (i in 0 until answers.length()) {
                val ans = answers.optJSONObject(i) ?: continue
                val type = ans.optInt("type", -1)
                if (type == 1 || type == 28) {
                    val data = ans.optString("data").trim()
                    if (data.isNotEmpty()) {
                        runCatching { InetAddress.getByName(data) }.getOrNull()?.let(out::add)
                    }
                }
            }
            return out
        }
    }

    suspend fun testConnection(
        provider: SecureDnsProvider,
        customUrl: String
    ): DnsTestResult = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        val endpoint = resolveEndpointUrl(provider, customUrl)
        if (provider == SecureDnsProvider.SYSTEM) {
            return@withContext runCatching {
                val ips = Dns.SYSTEM.lookup("example.com")
                val elapsed = (System.currentTimeMillis() - start).coerceAtLeast(1L)
                DnsTestResult(
                    success = ips.isNotEmpty(),
                    latencyMs = elapsed,
                    resolvedIp = ips.firstOrNull()?.hostAddress.orEmpty(),
                    message = "System DNS reachable (${elapsed} ms)"
                )
            }.getOrElse {
                DnsTestResult(false, 0L, "", "System DNS lookup failed")
            }
        }
        if (endpoint == null) {
            return@withContext DnsTestResult(false, 0L, "", "Enter a valid https:// DoH URL")
        }
        runCatching {
            val ips = queryDohJson(endpoint, "example.com")
            val elapsed = (System.currentTimeMillis() - start).coerceAtLeast(1L)
            if (ips.isNotEmpty()) {
                DnsTestResult(
                    success = true,
                    latencyMs = elapsed,
                    resolvedIp = ips.first().hostAddress.orEmpty(),
                    message = "${provider.label} verified (${elapsed} ms)"
                )
            } else {
                DnsTestResult(false, elapsed, "", "No DNS records returned")
            }
        }.getOrElse { err ->
            DnsTestResult(false, 0L, "", err.message ?: "Connection failed")
        }
    }

    fun openAndroidPrivateDnsSettings(context: Context): Boolean {
        val intents = listOf(
            Intent("android.settings.PRIVATE_DNS_SETTINGS"),
            Intent(Settings.ACTION_WIRELESS_SETTINGS),
            Intent(Settings.ACTION_SETTINGS)
        )
        for (intent in intents) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val launched = runCatching { context.startActivity(intent) }.isSuccess
            if (launched) return true
        }
        return false
    }
}
