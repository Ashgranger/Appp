package com.fevro.browser.engine

import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.fevro.browser.data.SecureDnsProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.ConnectionSpec
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class DnsTestResult(
    val success: Boolean,
    val latencyMs: Long,
    val resolvedIp: String,
    val message: String
)

/**
 * Lightweight DNS-over-HTTPS (DoH) resolver + OkHttp Dns implementation.
 * Supports both DNS-JSON and RFC 8484 binary wire format (application/dns-message)
 * over standard HTTPS port 443 for IPv4 (A) and IPv6 (AAAA), with bounded TTL caching,
 * strict RCODE/label validation, and DNS-rebinding guards.
 */
object SecureDnsResolver : Dns {

    private data class CacheEntry(
        val addresses: List<InetAddress>,
        val expiresAtMs: Long
    )

    private data class DohAnswer(
        val addresses: List<InetAddress>,
        val minTtlSeconds: Long
    )

    private const val MAX_CACHE_ENTRIES = 512
    private const val MIN_TTL_SECONDS = 30L
    private const val MAX_TTL_SECONDS = 3600L
    private const val DEFAULT_TTL_SECONDS = 300L
    private const val MAX_DOH_RESPONSE_BYTES = 64 * 1024

    @Volatile
    private var activeProvider: SecureDnsProvider = SecureDnsProvider.SYSTEM

    @Volatile
    private var customDohUrl: String = ""

    private val cache = ConcurrentHashMap<String, CacheEntry>()

    /**
     * OkHttp [Dns] wrapper that prevents DNS-rebinding SSRF attacks by rejecting
     * private, loopback, link-local, or CGNAT resolved IP addresses for any hostname.
     */
    val PublicOnlyDns: Dns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            val resolved = this@SecureDnsResolver.lookup(hostname)
            val safe = resolved.filterNot { BrowserEngineGuards.isPrivateOrLoopbackAddress(it) }
            if (safe.isEmpty()) {
                throw UnknownHostException("Blocked DNS resolution to private or loopback address for $hostname")
            }
            return safe
        }
    }

    /**
     * OkHttp [Dns] wrapper for general downloads: allows local LAN targets ONLY when the
     * requested hostname itself is explicitly a local/private literal or `.local` host;
     * blocks DNS-rebinding when a public hostname resolves to a private/loopback IP.
     */
    val RebindingSafeDownloadDns: Dns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            val resolved = this@SecureDnsResolver.lookup(hostname)
            return if (BrowserEngineGuards.isPrivateOrLoopbackHost(hostname)) {
                resolved
            } else {
                val safe = resolved.filterNot { BrowserEngineGuards.isPrivateOrLoopbackAddress(it) }
                if (safe.isEmpty()) {
                    throw UnknownHostException("Blocked DNS rebinding to private address for $hostname")
                }
                safe
            }
        }
    }

    private val bootstrapDns: Dns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            val resolved = Dns.SYSTEM.lookup(hostname)
            val safe = resolved.filterNot { BrowserEngineGuards.isPrivateOrLoopbackAddress(it) }
            if (safe.isEmpty()) {
                throw UnknownHostException("Blocked DoH bootstrap resolution to private address for $hostname")
            }
            return safe
        }
    }

    private val bootstrapClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dns(bootstrapDns)
            .connectionSpecs(listOf(ConnectionSpec.MODERN_TLS))
            .followRedirects(false)
            .followSslRedirects(false)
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

    /**
     * Validates that a URL is an HTTPS endpoint targeting a public host (blocks loopback,
     * link-local, private RFC-1918/ULA addresses, non-dotted IP literals, and internal hostnames).
     */
    fun isPublicRemoteHttpsUrl(rawUrl: String): Boolean {
        val parsed = rawUrl.trim().toHttpUrlOrNull() ?: return false
        if (!parsed.isHttps) return false
        val host = parsed.host.lowercase().trimEnd('.')
        if (host.isBlank() || isPrivateOrInternalHost(host)) return false
        return true
    }

    fun isPrivateOrInternalHost(host: String): Boolean {
        return BrowserEngineGuards.isPrivateOrLoopbackHost(host)
    }

    fun resolveEndpointUrl(
        provider: SecureDnsProvider = activeProvider,
        customUrl: String = customDohUrl
    ): String? {
        return when (provider) {
            SecureDnsProvider.SYSTEM -> null
            SecureDnsProvider.CUSTOM -> customUrl.trim().takeIf { isPublicRemoteHttpsUrl(it) }
            else -> provider.dohEndpoint
        }
    }

    override fun lookup(hostname: String): List<InetAddress> {
        val cleanHost = hostname.trim().lowercase().trimEnd('.')
        if (cleanHost.isBlank()) return Dns.SYSTEM.lookup(hostname)
        val endpoint = resolveEndpointUrl() ?: return Dns.SYSTEM.lookup(hostname)
        val endpointHost = endpoint.toHttpUrlOrNull()?.host
        // Avoid recursive lookup on the DoH resolver's own hostname
        if (endpointHost != null && cleanHost.equals(endpointHost, ignoreCase = true)) {
            return Dns.SYSTEM.lookup(hostname)
        }

        val now = System.currentTimeMillis()
        cache[cleanHost]?.takeIf { it.expiresAtMs > now }?.let { return it.addresses }

        val resolved = runCatching { queryDohDualStack(endpoint, cleanHost) }.getOrNull()
        if (resolved != null && resolved.addresses.isNotEmpty()) {
            putCacheEntry(cleanHost, resolved.addresses, now + resolved.minTtlSeconds * 1000L)
            return resolved.addresses
        }
        return Dns.SYSTEM.lookup(hostname)
    }

    private fun putCacheEntry(hostname: String, addresses: List<InetAddress>, expiresAtMs: Long) {
        if (cache.size >= MAX_CACHE_ENTRIES) {
            val now = System.currentTimeMillis()
            cache.entries.removeIf { it.value.expiresAtMs <= now }
            if (cache.size >= MAX_CACHE_ENTRIES) {
                val toDrop = cache.entries
                    .sortedBy { it.value.expiresAtMs }
                    .take((cache.size - MAX_CACHE_ENTRIES) + 32)
                toDrop.forEach { cache.remove(it.key) }
            }
        }
        cache[hostname] = CacheEntry(addresses, expiresAtMs)
    }

    private fun queryDohDualStack(endpoint: String, hostname: String): DohAnswer {
        val ipv4 = runCatching { queryDohSingleType(endpoint, hostname, recordType = 1) }.getOrNull()
        val ipv6 = runCatching { queryDohSingleType(endpoint, hostname, recordType = 28) }.getOrNull()
        val combined = LinkedHashSet<InetAddress>()
        ipv4?.addresses?.let(combined::addAll)
        ipv6?.addresses?.let(combined::addAll)
        val ttls = listOfNotNull(
            ipv4?.takeIf { it.addresses.isNotEmpty() }?.minTtlSeconds,
            ipv6?.takeIf { it.addresses.isNotEmpty() }?.minTtlSeconds
        )
        val ttl = (ttls.minOrNull() ?: DEFAULT_TTL_SECONDS).coerceIn(MIN_TTL_SECONDS, MAX_TTL_SECONDS)
        return DohAnswer(combined.toList(), ttl)
    }

    private fun queryDohSingleType(endpoint: String, hostname: String, recordType: Int): DohAnswer {
        if (endpoint.contains("/dns-query", ignoreCase = true)) {
            val wireResult = runCatching { queryDohWire(endpoint, hostname, recordType) }.getOrNull()
            if (wireResult != null && wireResult.addresses.isNotEmpty()) return wireResult
        }
        val jsonResult = runCatching { queryDohJson(endpoint, hostname, recordType) }.getOrNull()
        if (jsonResult != null && jsonResult.addresses.isNotEmpty()) return jsonResult
        return runCatching { queryDohWire(endpoint, hostname, recordType) }
            .getOrDefault(DohAnswer(emptyList(), DEFAULT_TTL_SECONDS))
    }

    private fun readBoundedBytes(stream: java.io.InputStream, maxBytes: Int): ByteArray? {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(4096)
        var total = 0
        while (true) {
            val read = stream.read(buf)
            if (read < 0) break
            total += read
            if (total > maxBytes) return null
            out.write(buf, 0, read)
        }
        return out.toByteArray()
    }

    private fun queryDohJson(endpoint: String, hostname: String, recordType: Int): DohAnswer {
        val baseUrl = endpoint.toHttpUrlOrNull() ?: return DohAnswer(emptyList(), DEFAULT_TTL_SECONDS)
        val typeLabel = if (recordType == 28) "AAAA" else "A"
        val queryUrl = baseUrl.newBuilder()
            .addQueryParameter("name", hostname)
            .addQueryParameter("type", typeLabel)
            .build()
        val req = Request.Builder()
            .url(queryUrl)
            .header("Accept", "application/dns-json")
            .get()
            .build()
        bootstrapClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return DohAnswer(emptyList(), DEFAULT_TTL_SECONDS)
            if (!isPublicRemoteHttpsUrl(resp.request.url.toString())) return DohAnswer(emptyList(), DEFAULT_TTL_SECONDS)
            val bytes = resp.body?.byteStream()?.use { readBoundedBytes(it, MAX_DOH_RESPONSE_BYTES) }
                ?: return DohAnswer(emptyList(), DEFAULT_TTL_SECONDS)
            val body = bytes.toString(Charsets.UTF_8)
            if (body.isBlank()) return DohAnswer(emptyList(), DEFAULT_TTL_SECONDS)
            val json = JSONObject(body)
            // DNS RCODE must be NOERROR (0)
            if (json.optInt("Status", 0) != 0) return DohAnswer(emptyList(), DEFAULT_TTL_SECONDS)
            val answers = json.optJSONArray("Answer") ?: return DohAnswer(emptyList(), DEFAULT_TTL_SECONDS)
            val out = mutableListOf<InetAddress>()
            var minTtl = MAX_TTL_SECONDS
            for (i in 0 until answers.length()) {
                val ans = answers.optJSONObject(i) ?: continue
                val type = ans.optInt("type", -1)
                if (type == 1 || type == 28) {
                    val data = ans.optString("data").trim()
                    if (data.isNotEmpty()) {
                        runCatching { InetAddress.getByName(data) }.getOrNull()?.let { addr ->
                            out.add(addr)
                            val ansTtl = ans.optLong("TTL", DEFAULT_TTL_SECONDS)
                            if (ansTtl > 0L) minTtl = minOf(minTtl, ansTtl)
                        }
                    }
                }
            }
            return DohAnswer(out, minTtl.coerceIn(MIN_TTL_SECONDS, MAX_TTL_SECONDS))
        }
    }

    private fun queryDohWire(endpoint: String, hostname: String, recordType: Int): DohAnswer {
        val queryBytes = buildDnsQueryPacket(hostname, recordType)
        val dnsMediaType = "application/dns-message".toMediaType()
        val req = Request.Builder()
            .url(endpoint)
            .header("Accept", "application/dns-message")
            .post(queryBytes.toRequestBody(dnsMediaType))
            .build()
        bootstrapClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return DohAnswer(emptyList(), DEFAULT_TTL_SECONDS)
            if (!isPublicRemoteHttpsUrl(resp.request.url.toString())) return DohAnswer(emptyList(), DEFAULT_TTL_SECONDS)
            val payload = resp.body?.byteStream()?.use { readBoundedBytes(it, MAX_DOH_RESPONSE_BYTES) }
                ?: return DohAnswer(emptyList(), DEFAULT_TTL_SECONDS)
            return parseDnsResponse(payload)
        }
    }

    private fun buildDnsQueryPacket(hostname: String, qtype: Int): ByteArray {
        val out = ByteArrayOutputStream()
        // 12-byte DNS header: ID=0x0000, Flags=0x0100 (RD=1), QDCOUNT=1
        out.write(byteArrayOf(0x00, 0x00, 0x01, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00))
        hostname.trim().trimEnd('.').split('.').forEach { label ->
            val bytes = label.toByteArray(Charsets.US_ASCII)
            if (bytes.isNotEmpty() && bytes.size <= 63) {
                out.write(bytes.size)
                out.write(bytes)
            }
        }
        out.write(0) // root terminator
        out.write(byteArrayOf(((qtype ushr 8) and 0xFF).toByte(), (qtype and 0xFF).toByte()))
        out.write(byteArrayOf(0x00, 0x01)) // QCLASS = IN (1)
        return out.toByteArray()
    }

    private fun parseDnsResponse(data: ByteArray): DohAnswer {
        if (data.size < 12) return DohAnswer(emptyList(), DEFAULT_TTL_SECONDS)
        // Check QR=1 (response) and RCODE=0 (NOERROR)
        val flagsHigh = data[2].toInt() and 0xFF
        val flagsLow = data[3].toInt() and 0xFF
        val isResponse = (flagsHigh and 0x80) != 0
        val rcode = flagsLow and 0x0F
        if (!isResponse || rcode != 0) return DohAnswer(emptyList(), DEFAULT_TTL_SECONDS)

        val qdCount = ((data[4].toInt() and 0xFF) shl 8) or (data[5].toInt() and 0xFF)
        val anCount = ((data[6].toInt() and 0xFF) shl 8) or (data[7].toInt() and 0xFF)
        if (anCount <= 0) return DohAnswer(emptyList(), DEFAULT_TTL_SECONDS)

        var offset = 12
        repeat(qdCount) {
            offset = skipDnsName(data, offset)
            if (offset < 0 || offset + 4 > data.size) return DohAnswer(emptyList(), DEFAULT_TTL_SECONDS)
            offset += 4
        }

        val results = mutableListOf<InetAddress>()
        var minTtl = MAX_TTL_SECONDS
        repeat(anCount) {
            offset = skipDnsName(data, offset)
            if (offset < 0 || offset + 10 > data.size) {
                return DohAnswer(results, minTtl.coerceIn(MIN_TTL_SECONDS, MAX_TTL_SECONDS))
            }
            val type = ((data[offset].toInt() and 0xFF) shl 8) or (data[offset + 1].toInt() and 0xFF)
            val ttl = ((data[offset + 4].toLong() and 0xFFL) shl 24) or
                ((data[offset + 5].toLong() and 0xFFL) shl 16) or
                ((data[offset + 6].toLong() and 0xFFL) shl 8) or
                (data[offset + 7].toLong() and 0xFFL)
            val rdLength = ((data[offset + 8].toInt() and 0xFF) shl 8) or (data[offset + 9].toInt() and 0xFF)
            offset += 10
            if (offset + rdLength > data.size) {
                return DohAnswer(results, minTtl.coerceIn(MIN_TTL_SECONDS, MAX_TTL_SECONDS))
            }
            if ((type == 1 && rdLength == 4) || (type == 28 && rdLength == 16)) {
                val addrBytes = data.copyOfRange(offset, offset + rdLength)
                runCatching { InetAddress.getByAddress(addrBytes) }.getOrNull()?.let { addr ->
                    results.add(addr)
                    if (ttl > 0L) minTtl = minOf(minTtl, ttl)
                }
            }
            offset += rdLength
        }
        return DohAnswer(results, minTtl.coerceIn(MIN_TTL_SECONDS, MAX_TTL_SECONDS))
    }

    private fun skipDnsName(data: ByteArray, start: Int): Int {
        var pos = start
        var labels = 0
        while (pos < data.size && labels < 128) {
            val len = data[pos].toInt() and 0xFF
            if (len == 0) return pos + 1
            val highBits = len and 0xC0
            if (highBits == 0xC0) {
                return if (pos + 2 <= data.size) pos + 2 else -1
            }
            // Reject reserved DNS label compression bits (0x40 / 0x80)
            if (highBits != 0) return -1
            pos += 1 + len
            labels++
        }
        return -1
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
            val ips = queryDohDualStack(endpoint, "example.com").addresses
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
