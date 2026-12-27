package com.fevro.browser.engine

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.CookieManager
import android.webkit.MimeTypeMap
import android.webkit.URLUtil
import androidx.core.content.FileProvider
import com.fevro.browser.data.BrowserPreferencesState
import com.fevro.browser.data.DownloadDao
import com.fevro.browser.data.DownloadEntity
import com.fevro.browser.data.DownloadStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.ConnectionSpec
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class ActiveDownloadTelemetry(
    val speedBytesPerSec: Long = 0L
)

private data class QueuedTransfer(
    val id: Long,
    val fileName: String,
    val url: String,
    val localPath: String,
    val userAgent: String?,
    val isIncognito: Boolean
)

private data class ActiveTransferSnapshot(
    val fileName: String,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = -1L,
    val speedBytesPerSec: Long = 0L,
    val isIncognito: Boolean = false
)

/**
 * Robust, zero-permission OkHttp streaming download engine with true HTTP Range
 * Pause / Resume / Cancel / Retry support, configurable max concurrent queue,
 * Wi-Fi-only guard, auto-retry on transient errors, and live byte-level speed telemetry.
 */
class SwiftDownloadEngine(
    private val context: Context,
    private val downloadDao: DownloadDao
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<Long, Job>()
    private val activeSnapshots = ConcurrentHashMap<Long, ActiveTransferSnapshot>()
    private val pausedByUser = ConcurrentHashMap.newKeySet<Long>()
    private val cancelledByUser = ConcurrentHashMap.newKeySet<Long>()
    private val pendingQueue = ArrayDeque<QueuedTransfer>()
    private val queueLock = Any()
    @Volatile
    private var lastForegroundSyncMs: Long = 0L

    @Volatile
    private var currentPrefs: BrowserPreferencesState = BrowserPreferencesState()

    private val _liveSpeedById = MutableStateFlow<Map<Long, Long>>(emptyMap())
    val liveSpeedById: StateFlow<Map<Long, Long>> = _liveSpeedById.asStateFlow()

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dns(SecureDnsResolver.RebindingSafeDownloadDns)
            .connectionSpecs(listOf(ConnectionSpec.MODERN_TLS, ConnectionSpec.CLEARTEXT))
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }

    private fun isInsideDownloadsDir(file: File): Boolean {
        return runCatching {
            val canonicalDir = downloadsDir().canonicalPath + File.separator
            file.canonicalPath.startsWith(canonicalDir)
        }.getOrDefault(false)
    }

    private fun isInsidePublicDownloadsDir(file: File): Boolean {
        return runCatching {
            val publicDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            val canonicalDir = publicDir.canonicalPath + File.separator
            file.canonicalPath.startsWith(canonicalDir)
        }.getOrDefault(false)
    }

    private fun isAllowedLocalFile(file: File): Boolean =
        isInsideDownloadsDir(file) || isInsidePublicDownloadsDir(file)

    private fun deleteStoredEntry(localPath: String) {
        if (localPath.isBlank()) return
        if (isContentUri(localPath)) {
            runCatching {
                context.contentResolver.delete(Uri.parse(localPath), null, null)
            }
            return
        }
        val file = File(localPath)
        if (isAllowedLocalFile(file)) {
            runCatching { file.delete() }
        }
    }

    private data class PublishedDownload(
        val localPath: String,
        val fileName: String,
        val mimeType: String
    )

    private fun allocateUniquePublicFile(dir: File, desiredName: String): File {
        val baseOnly = File(desiredName).name
        val safeName = baseOnly.replace(Regex("[^a-zA-Z0-9._\\- ()]"), "_")
            .trimStart('.')
            .ifBlank { "download.bin" }
        var candidate = File(dir, safeName)
        if (!candidate.exists()) return candidate
        val dotIdx = safeName.lastIndexOf('.')
        val base = if (dotIdx > 0) safeName.substring(0, dotIdx) else safeName
        val ext = if (dotIdx > 0) safeName.substring(dotIdx) else ""
        var counter = 1
        while (candidate.exists()) {
            candidate = File(dir, "$base ($counter)$ext")
            counter++
        }
        return candidate
    }

    /**
     * Publishes a completed non-incognito file from app-private storage into the system
     * Downloads folder so downloaded photos, videos, and files appear in Gallery & Files.
     */
    private fun publishToPublicDownloads(
        sourceFile: File,
        desiredName: String,
        rawMimeType: String?
    ): PublishedDownload? {
        if (!sourceFile.exists()) return null
        val resolvedMime = resolveFinalMimeType(desiredName, rawMimeType)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return runCatching {
                val resolver = context.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, desiredName)
                    put(MediaStore.MediaColumns.MIME_TYPE, resolvedMime)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: return@runCatching null
                try {
                    val out = resolver.openOutputStream(uri)
                        ?: throw IOException("Unable to open MediaStore output stream")
                    out.use { output ->
                        sourceFile.inputStream().use { input ->
                            input.copyTo(output, bufferSize = 32 * 1024)
                        }
                        output.flush()
                    }
                    val finalizeValues = ContentValues().apply {
                        put(MediaStore.MediaColumns.IS_PENDING, 0)
                    }
                    resolver.update(uri, finalizeValues, null, null)

                    // Query finalized display name and underlying path (if exposed) to refresh Gallery immediately
                    var actualName = desiredName
                    var mediaPath: String? = null
                    runCatching {
                        resolver.query(
                            uri,
                            arrayOf(MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.DATA),
                            null,
                            null,
                            null
                        )?.use { cursor ->
                            if (cursor.moveToFirst()) {
                                val nameIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                                if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                                    actualName = cursor.getString(nameIdx).ifBlank { desiredName }
                                }
                                val dataIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
                                if (dataIdx >= 0 && !cursor.isNull(dataIdx)) {
                                    mediaPath = cursor.getString(dataIdx)
                                }
                            }
                        }
                    }
                    if (!mediaPath.isNullOrBlank() &&
                        (resolvedMime.startsWith("image/") || resolvedMime.startsWith("video/"))
                    ) {
                        runCatching {
                            MediaScannerConnection.scanFile(
                                context,
                                arrayOf(mediaPath),
                                arrayOf(resolvedMime),
                                null
                            )
                        }
                    }
                    runCatching { sourceFile.delete() }
                    PublishedDownload(
                        localPath = uri.toString(),
                        fileName = actualName,
                        mimeType = resolvedMime
                    )
                } catch (t: Throwable) {
                    runCatching { resolver.delete(uri, null, null) }
                    throw t
                }
            }.getOrNull()
        }

        // Legacy Android 7–9 fallback: move to public Downloads folder if writable and scan into Gallery
        return runCatching {
            val publicDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            if (!publicDir.exists()) publicDir.mkdirs()
            if (!publicDir.exists() || !publicDir.canWrite()) return@runCatching null
            val destFile = allocateUniquePublicFile(publicDir, desiredName)
            sourceFile.inputStream().use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output, bufferSize = 32 * 1024)
                    output.flush()
                }
            }
            runCatching {
                MediaScannerConnection.scanFile(
                    context,
                    arrayOf(destFile.absolutePath),
                    arrayOf(resolvedMime),
                    null
                )
            }
            runCatching { sourceFile.delete() }
            PublishedDownload(
                localPath = destFile.absolutePath,
                fileName = destFile.name,
                mimeType = resolvedMime
            )
        }.getOrNull()
    }

    /**
     * Executes a download request with bounded manual redirect handling (max 5 hops):
     * - Strips Cookie / Authorization headers whenever a redirect crosses to another host or downgrades scheme.
     * - Blocks HTTPS -> HTTP downgrades on public hosts, non-HTTP(S) schemes, and private/loopback targets from public origins.
     */
    private fun executeWithSafeRedirects(initialRequest: Request): okhttp3.Response {
        val originalHost = initialRequest.url.host
        val originalScheme = initialRequest.url.scheme
        var currentRequest = initialRequest
        var hops = 0
        while (true) {
            val response = httpClient.newCall(currentRequest).execute()
            val code = response.code
            val isRedirect = code == 301 || code == 302 || code == 303 || code == 307 || code == 308
            if (!isRedirect) {
                return response
            }
            val location = response.header("Location")
            if (location.isNullOrBlank() || hops >= 5) {
                return response
            }
            val nextUrl = currentRequest.url.resolve(location)
            if (nextUrl == null ||
                BrowserEngineGuards.isUnsafeRedirectTarget(
                    originalHost = originalHost,
                    targetScheme = nextUrl.scheme,
                    targetHost = nextUrl.host,
                    originalScheme = originalScheme
                )
            ) {
                response.close()
                throw IOException("Blocked unsafe download redirect")
            }
            response.close()
            val nextBuilder = currentRequest.newBuilder().url(nextUrl)
            if (BrowserEngineGuards.shouldStripSensitiveHeadersOnRedirect(
                    originalHost = originalHost,
                    targetHost = nextUrl.host,
                    originalScheme = originalScheme,
                    targetScheme = nextUrl.scheme
                )
            ) {
                nextBuilder.removeHeader("Cookie")
                nextBuilder.removeHeader("Authorization")
            }
            currentRequest = nextBuilder.build()
            hops++
        }
    }

    private val connectivityManager: ConnectivityManager? =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val wifiNetworkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            if (currentPrefs.downloadWifiOnly && isOnUnmeteredOrWifi()) {
                resumeWifiWaitingDownloads()
            }
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            val unmetered = networkCapabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                networkCapabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
            if (unmetered && currentPrefs.downloadWifiOnly) {
                resumeWifiWaitingDownloads()
            } else if (!unmetered && currentPrefs.downloadWifiOnly && !isOnUnmeteredOrWifi()) {
                pauseActiveDownloadsForWifi()
            }
        }

        override fun onLost(network: Network) {
            if (currentPrefs.downloadWifiOnly && !isOnUnmeteredOrWifi()) {
                pauseActiveDownloadsForWifi()
            }
        }
    }

    init {
        DownloadForegroundHub.setPauseAllHandler { pauseAllDownloads() }
        runCatching {
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            connectivityManager?.registerNetworkCallback(request, wifiNetworkCallback)
        }
    }

    private fun syncForegroundService(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && now - lastForegroundSyncMs < 750L) return
        lastForegroundSyncMs = now

        val snapshots = activeSnapshots.values.toList()
        if (snapshots.isEmpty()) {
            DownloadForegroundHub.stop(context)
            return
        }
        val knownTotals = snapshots.filter { it.totalBytes > 0L }
        val isIndeterminate = knownTotals.isEmpty()
        val progressPercent = if (isIndeterminate) {
            0
        } else {
            val sumDownloaded = knownTotals.sumOf { it.downloadedBytes }
            val sumTotal = knownTotals.sumOf { it.totalBytes }.coerceAtLeast(1L)
            ((sumDownloaded * 100L) / sumTotal).toInt().coerceIn(0, 100)
        }
        val totalSpeed = snapshots.sumOf { it.speedBytesPerSec }
        val primary = snapshots.first()
        val displayTitle = if (primary.isIncognito) "Private download" else primary.fileName
        DownloadForegroundHub.updateActiveDownloads(
            context = context,
            activeCount = snapshots.size,
            primaryFileName = displayTitle,
            progressPercent = progressPercent,
            isIndeterminate = isIndeterminate,
            totalSpeedBytesPerSec = totalSpeed
        )
    }

    fun updatePreferences(prefs: BrowserPreferencesState) {
        val prevWifiOnly = currentPrefs.downloadWifiOnly
        currentPrefs = prefs
        if (prefs.downloadWifiOnly && !isOnUnmeteredOrWifi()) {
            pauseActiveDownloadsForWifi()
        } else if (prevWifiOnly && !prefs.downloadWifiOnly) {
            resumeWifiWaitingDownloads()
        }
        pumpQueue()
    }

    private fun pauseActiveDownloadsForWifi() {
        val activeIds = activeJobs.keys.toList()
        if (activeIds.isEmpty()) return
        activeIds.forEach { id ->
            pausedByUser.add(id)
            activeJobs.remove(id)?.cancel()
            clearSpeed(id)
            scope.launch {
                val cur = downloadDao.getById(id) ?: return@launch
                if (cur.downloadStatus == DownloadStatus.DOWNLOADING || cur.downloadStatus == DownloadStatus.QUEUED) {
                    downloadDao.updateStatus(id, DownloadStatus.PAUSED.name, "Waiting for Wi-Fi")
                }
            }
        }
    }

    private fun resumeWifiWaitingDownloads() {
        scope.launch {
            val all = downloadDao.getAllOnce()
            all.filter {
                it.downloadStatus == DownloadStatus.PAUSED &&
                    it.errorMessage.equals("Waiting for Wi-Fi", ignoreCase = true)
            }.forEach { item ->
                resumeDownload(item.id)
            }
        }
    }

    fun release() {
        runCatching { connectivityManager?.unregisterNetworkCallback(wifiNetworkCallback) }
        activeSnapshots.clear()
        DownloadForegroundHub.stop(context)
    }

    private fun isOnUnmeteredOrWifi(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    private fun downloadsDir(): File {
        val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            ?: File(context.filesDir, "downloads")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun parseContentDispositionFileName(contentDisposition: String?): String? {
        if (contentDisposition.isNullOrBlank()) return null
        // 1. RFC 5987 extended filename*=UTF-8''encoded-name
        val extRegex = Regex("""filename\*\s*=\s*(?:[A-Za-z0-9_-]*'[^']*')([^;\r\n]+)""", RegexOption.IGNORE_CASE)
        extRegex.find(contentDisposition)?.groupValues?.getOrNull(1)?.let { raw ->
            val decoded = runCatching {
                java.net.URLDecoder.decode(raw.trim().trim('"', '\''), "UTF-8")
            }.getOrNull()
            if (!decoded.isNullOrBlank()) return decoded
        }
        // 2. Quoted filename="..."
        val quotedRegex = Regex("""filename\s*=\s*"([^"]+)"""", RegexOption.IGNORE_CASE)
        quotedRegex.find(contentDisposition)?.groupValues?.getOrNull(1)?.let { raw ->
            val trimmed = raw.trim()
            if (trimmed.isNotBlank()) return trimmed
        }
        // 3. Unquoted filename=token
        val plainRegex = Regex("""filename\s*=\s*([^;\r\n]+)""", RegexOption.IGNORE_CASE)
        plainRegex.find(contentDisposition)?.groupValues?.getOrNull(1)?.let { raw ->
            val trimmed = raw.trim().trim('"', '\'')
            if (trimmed.isNotBlank()) return trimmed
        }
        return null
    }

    private fun resolveSmartFileName(
        url: String,
        contentDisposition: String?,
        mimeType: String?
    ): String {
        val cleanMime = mimeType?.substringBefore(';')?.trim()?.lowercase()
        val mimeExt = cleanMime
            ?.takeIf { it.isNotBlank() && it != "application/octet-stream" }
            ?.let { android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(it) }
            ?.takeIf { it.isNotBlank() }

        val fromHeader = parseContentDispositionFileName(contentDisposition)
        val fromUrlPath = runCatching {
            val path = android.net.Uri.parse(url).lastPathSegment.orEmpty()
            java.net.URLDecoder.decode(path, "UTF-8").substringBefore('?').substringBefore('#')
        }.getOrNull()?.takeIf { it.isNotBlank() && !it.equals("download", true) && !it.equals("index", true) }

        val rawCandidate = fromHeader
            ?: fromUrlPath
            ?: URLUtil.guessFileName(url, contentDisposition, cleanMime)

        var safeName = File(rawCandidate).name
            .replace(Regex("[\\\\/:*?\"<>|\\r\\n\\t]+"), "_")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trimStart('.')
            .take(120)

        val lower = safeName.lowercase()
        val isGeneric = safeName.isBlank() ||
            lower == "download.bin" ||
            lower == "download" ||
            lower == "file.bin" ||
            lower == "index.html" ||
            lower.endsWith(".php") ||
            lower.endsWith(".aspx")

        if (isGeneric) {
            val hostLabel = runCatching {
                android.net.Uri.parse(url).host?.removePrefix("www.")?.substringBefore('.')
            }.getOrNull()?.replace(Regex("[^a-zA-Z0-9_-]"), "")?.takeIf { it.isNotBlank() } ?: "fevro"
            val stamp = java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.US).format(java.util.Date())
            val ext = mimeExt ?: "bin"
            safeName = "${hostLabel}_download_$stamp.$ext"
        } else {
            val dotIdx = safeName.lastIndexOf('.')
            val currentExt = if (dotIdx > 0 && dotIdx < safeName.lastIndex) safeName.substring(dotIdx + 1).lowercase() else ""
            if ((currentExt.isBlank() || currentExt == "bin") && !mimeExt.isNullOrBlank()) {
                val base = if (dotIdx > 0 && currentExt == "bin") safeName.substring(0, dotIdx) else safeName
                safeName = "$base.$mimeExt"
            }
        }
        return safeName
    }

    private fun allocateTargetFile(desiredName: String, allowOverwrite: Boolean): File {
        val baseOnly = File(desiredName).name
        val safeName = baseOnly.replace(Regex("[^a-zA-Z0-9._\\- ()]"), "_")
            .trimStart('.')
            .ifBlank { "download.bin" }
        val dir = downloadsDir()
        val canonicalDir = dir.canonicalPath + File.separator
        var candidate = File(dir, safeName)
        if (allowOverwrite || !candidate.exists()) {
            require(candidate.canonicalPath.startsWith(canonicalDir)) { "Invalid download destination" }
            return candidate
        }

        val dotIdx = safeName.lastIndexOf('.')
        val base = if (dotIdx > 0) safeName.substring(0, dotIdx) else safeName
        val ext = if (dotIdx > 0) safeName.substring(dotIdx) else ""
        var counter = 1
        while (candidate.exists()) {
            candidate = File(dir, "$base ($counter)$ext")
            counter++
        }
        require(candidate.canonicalPath.startsWith(canonicalDir)) { "Invalid download destination" }
        return candidate
    }

    fun startDownload(
        url: String,
        userAgent: String? = null,
        contentDisposition: String? = null,
        mimeType: String? = null,
        isIncognito: Boolean = false,
        onStarted: ((String) -> Unit)? = null,
        onPausedForWifi: ((String) -> Unit)? = null
    ) {
        scope.launch {
            val rawUrl = url.trim()
            if (!rawUrl.startsWith("https://", ignoreCase = true) &&
                !rawUrl.startsWith("http://", ignoreCase = true)
            ) {
                return@launch
            }
            val cleanUrl = BrowserEngineGuards.upgradeToHttpsIfEligible(rawUrl, currentPrefs.httpsOnlyMode)
            val policy = currentPrefs.downloadDuplicatePolicy
            val existingCompleted = if (!isIncognito) downloadDao.findCompletedByUrl(cleanUrl) else null
            if (existingCompleted != null && doesDownloadExist(context, existingCompleted.localPath)) {
                when (policy) {
                    com.fevro.browser.data.DownloadDuplicatePolicy.SKIP_EXISTING -> {
                        onStarted?.invoke("Already downloaded: ${existingCompleted.fileName}")
                        return@launch
                    }
                    com.fevro.browser.data.DownloadDuplicatePolicy.REPLACE -> {
                        deleteStoredEntry(existingCompleted.localPath)
                        downloadDao.deleteById(existingCompleted.id)
                    }
                    com.fevro.browser.data.DownloadDuplicatePolicy.AUTO_RENAME -> Unit
                }
            }

            val smartName = resolveSmartFileName(cleanUrl, contentDisposition, mimeType)
            val targetFile = runCatching {
                allocateTargetFile(
                    desiredName = smartName,
                    allowOverwrite = policy == com.fevro.browser.data.DownloadDuplicatePolicy.REPLACE
                )
            }.getOrNull() ?: return@launch

            val wifiBlocked = currentPrefs.downloadWifiOnly && !isOnUnmeteredOrWifi()
            val initialStatus = if (wifiBlocked) DownloadStatus.PAUSED.name else DownloadStatus.QUEUED.name
            val initialMessage = if (wifiBlocked) "Waiting for Wi-Fi" else ""

            val entity = DownloadEntity(
                fileName = targetFile.name,
                url = cleanUrl,
                mimeType = mimeType?.takeIf { it.isNotBlank() } ?: "application/octet-stream",
                status = initialStatus,
                bytesDownloaded = 0L,
                totalBytes = -1L,
                localPath = targetFile.absolutePath,
                errorMessage = initialMessage,
                isIncognito = isIncognito,
                timestamp = System.currentTimeMillis()
            )
            val id = downloadDao.insert(entity)

            if (wifiBlocked) {
                onPausedForWifi?.invoke(targetFile.name)
                return@launch
            }

            onStarted?.invoke(targetFile.name)
            enqueueTransfer(
                QueuedTransfer(
                    id = id,
                    fileName = targetFile.name,
                    url = cleanUrl,
                    localPath = targetFile.absolutePath,
                    userAgent = userAgent,
                    isIncognito = isIncognito
                )
            )
        }
    }

    private fun enqueueTransfer(transfer: QueuedTransfer) {
        val startImmediately = synchronized(queueLock) {
            pendingQueue.removeAll { it.id == transfer.id }
            val limit = currentPrefs.maxConcurrentDownloads.coerceIn(1, 5)
            if (activeJobs.size < limit) {
                true
            } else {
                pendingQueue.addLast(transfer)
                false
            }
        }
        if (startImmediately) {
            launchTransfer(transfer)
        } else {
            scope.launch {
                downloadDao.updateStatus(transfer.id, DownloadStatus.QUEUED.name, "Queued")
            }
        }
    }

    private fun pumpQueue() {
        val toLaunch = mutableListOf<QueuedTransfer>()
        synchronized(queueLock) {
            val limit = currentPrefs.maxConcurrentDownloads.coerceIn(1, 5)
            while (activeJobs.size + toLaunch.size < limit && pendingQueue.isNotEmpty()) {
                toLaunch.add(pendingQueue.removeFirst())
            }
        }
        toLaunch.forEach { launchTransfer(it) }
    }

    fun pauseDownload(id: Long) {
        pausedByUser.add(id)
        synchronized(queueLock) { pendingQueue.removeAll { it.id == id } }
        activeJobs.remove(id)?.cancel()
        clearSpeed(id)
        scope.launch {
            val current = downloadDao.getById(id) ?: return@launch
            if (current.downloadStatus == DownloadStatus.DOWNLOADING || current.downloadStatus == DownloadStatus.QUEUED) {
                downloadDao.updateStatus(id, DownloadStatus.PAUSED.name)
            }
        }
        pumpQueue()
    }

    fun pauseAllDownloads() {
        val activeIds = activeJobs.keys.toList()
        val queuedIds = synchronized(queueLock) {
            val ids = pendingQueue.map { it.id }
            pendingQueue.clear()
            ids
        }
        (activeIds + queuedIds).distinct().forEach { pauseDownload(it) }
    }

    fun resumeDownload(id: Long) {
        pausedByUser.remove(id)
        cancelledByUser.remove(id)
        scope.launch {
            val current = downloadDao.getById(id) ?: return@launch
            if (current.downloadStatus == DownloadStatus.COMPLETED) return@launch
            if (currentPrefs.downloadWifiOnly && !isOnUnmeteredOrWifi()) {
                downloadDao.updateStatus(id, DownloadStatus.PAUSED.name, "Waiting for Wi-Fi")
                return@launch
            }
            downloadDao.updateStatus(id, DownloadStatus.QUEUED.name, "")
            enqueueTransfer(
                QueuedTransfer(
                    id = current.id,
                    fileName = current.fileName,
                    url = current.url,
                    localPath = current.localPath,
                    userAgent = null,
                    isIncognito = current.isIncognito
                )
            )
        }
    }

    /**
     * Cancels in-progress Incognito downloads and removes Incognito download records from
     * the local database when the user exits Private browsing.
     */
    fun purgeIncognitoDownloads() {
        scope.launch {
            val incognitoRecords = downloadDao.getIncognitoDownloads()
            incognitoRecords.forEach { rec ->
                cancelledByUser.add(rec.id)
                synchronized(queueLock) { pendingQueue.removeAll { it.id == rec.id } }
                activeJobs.remove(rec.id)?.cancel()
                activeSnapshots.remove(rec.id)
                clearSpeed(rec.id)
                if (rec.downloadStatus != DownloadStatus.COMPLETED && rec.localPath.isNotBlank()) {
                    val file = File(rec.localPath)
                    if (isInsideDownloadsDir(file)) {
                        runCatching { file.delete() }
                    }
                }
            }
            downloadDao.deleteIncognitoDownloads()
            syncForegroundService(force = true)
            pumpQueue()
        }
    }

    fun resumeAllDownloads() {
        scope.launch {
            val all = downloadDao.getAllOnce()
            all.filter { it.downloadStatus == DownloadStatus.PAUSED || it.downloadStatus == DownloadStatus.FAILED }
                .forEach { resumeDownload(it.id) }
        }
    }

    fun cancelDownload(id: Long) {
        cancelledByUser.add(id)
        pausedByUser.remove(id)
        synchronized(queueLock) { pendingQueue.removeAll { it.id == id } }
        activeJobs.remove(id)?.cancel()
        clearSpeed(id)
        scope.launch {
            val current = downloadDao.getById(id) ?: return@launch
            val file = File(current.localPath)
            if (isInsideDownloadsDir(file)) {
                runCatching { file.delete() }
            }
            downloadDao.updateProgress(
                id = id,
                bytesDownloaded = 0L,
                totalBytes = current.totalBytes,
                status = DownloadStatus.CANCELLED.name,
                errorMessage = "Cancelled"
            )
        }
        pumpQueue()
    }

    fun deleteDownload(id: Long, deleteLocalFile: Boolean = true) {
        cancelledByUser.add(id)
        synchronized(queueLock) { pendingQueue.removeAll { it.id == id } }
        activeJobs.remove(id)?.cancel()
        clearSpeed(id)
        scope.launch {
            val current = downloadDao.getById(id)
            if (deleteLocalFile && current != null && current.localPath.isNotBlank()) {
                deleteStoredEntry(current.localPath)
            }
            downloadDao.deleteById(id)
        }
        pumpQueue()
    }

    fun clearCompletedDownloads() {
        scope.launch {
            downloadDao.deleteByStatuses(listOf(DownloadStatus.COMPLETED.name))
        }
    }

    fun clearFailedDownloads() {
        scope.launch {
            downloadDao.deleteByStatuses(
                listOf(DownloadStatus.FAILED.name, DownloadStatus.CANCELLED.name)
            )
        }
    }

    fun clearFinishedDownloads() {
        scope.launch {
            downloadDao.deleteByStatuses(
                listOf(
                    DownloadStatus.COMPLETED.name,
                    DownloadStatus.FAILED.name,
                    DownloadStatus.CANCELLED.name
                )
            )
        }
    }

    private fun launchTransfer(transfer: QueuedTransfer, attempt: Int = 0) {
        val id = transfer.id
        activeJobs[id]?.cancel()
        activeSnapshots[id] = ActiveTransferSnapshot(
            fileName = transfer.fileName,
            isIncognito = transfer.isIncognito
        )
        syncForegroundService(force = true)
        val job = scope.launch {
            val file = File(transfer.localPath)
            if (!isInsideDownloadsDir(file)) {
                downloadDao.updateStatus(id, DownloadStatus.FAILED.name, "Invalid destination path")
                clearSpeed(id)
                return@launch
            }
            val existingBytes = if (file.exists()) file.length() else 0L
            var currentActiveFile = file

            try {
                downloadDao.updateStatus(id, DownloadStatus.DOWNLOADING.name, "")
                val cookies = if (transfer.isIncognito) {
                    null
                } else {
                    runCatching { CookieManager.getInstance().getCookie(transfer.url) }.getOrNull()
                }
                val resolvedUa = transfer.userAgent
                    ?: WebViewSessionManager.resolveUserAgent(isDesktopMode = currentPrefs.defaultDesktopMode)
                val reqBuilder = Request.Builder()
                    .url(transfer.url)
                    .header("User-Agent", resolvedUa)
                if (currentPrefs.sendDoNotTrack) {
                    reqBuilder.header("DNT", "1")
                }
                if (currentPrefs.sendGlobalPrivacyControl) {
                    reqBuilder.header("Sec-GPC", "1")
                }
                if (!cookies.isNullOrBlank()) {
                    reqBuilder.header("Cookie", cookies)
                }
                if (existingBytes > 0L) {
                    reqBuilder.header("Range", "bytes=$existingBytes-")
                }

                executeWithSafeRedirects(reqBuilder.build()).use { response ->
                    if (response.code == 416 && existingBytes > 0L && attempt < 1) {
                        // Range no longer valid on remote server: cleanly restart from byte 0 once
                        val removed = runCatching { !file.exists() || file.delete() }.getOrDefault(false)
                        if (removed) {
                            clearSpeed(id)
                            activeJobs.remove(id)
                            launchTransfer(transfer, attempt = attempt + 1)
                            return@launch
                        }
                    }
                    if (!response.isSuccessful && response.code != 206) {
                        downloadDao.updateStatus(id, DownloadStatus.FAILED.name, "HTTP ${response.code}")
                        clearSpeed(id)
                        return@launch
                    }

                    val body = response.body
                    if (body == null) {
                        downloadDao.updateStatus(id, DownloadStatus.FAILED.name, "Empty response")
                        clearSpeed(id)
                        return@launch
                    }

                    val isResumedPartial = response.code == 206 && existingBytes > 0L
                    val startOffset = if (isResumedPartial) existingBytes else 0L
                    var activeFile = file
                    var activeFileName = transfer.fileName

                    // Smart live response auto-naming: refine filename/extension from final HTTP headers
                    if (!isResumedPartial) {
                        val respDisposition = response.header("Content-Disposition")
                        val respMime = response.header("Content-Type")?.substringBefore(';')?.trim()
                        val finalUrl = response.request.url.toString()
                        val refinedName = resolveSmartFileName(finalUrl, respDisposition, respMime)
                        val shouldRefine = !respDisposition.isNullOrBlank() ||
                            activeFileName.endsWith(".bin", true) ||
                            activeFileName.endsWith(".php", true) ||
                            !activeFileName.contains('.')
                        if (shouldRefine && !refinedName.equals(activeFileName, ignoreCase = true)) {
                            val refinedTarget = runCatching {
                                allocateTargetFile(
                                    desiredName = refinedName,
                                    allowOverwrite = currentPrefs.downloadDuplicatePolicy == com.fevro.browser.data.DownloadDuplicatePolicy.REPLACE
                                )
                            }.getOrNull()
                            if (refinedTarget != null) {
                                if (refinedTarget.absolutePath != activeFile.absolutePath && activeFile.exists() && activeFile.length() == 0L) {
                                    runCatching { activeFile.delete() }
                                }
                                activeFile = refinedTarget
                                currentActiveFile = refinedTarget
                                activeFileName = refinedTarget.name
                                downloadDao.updateFileMetadata(
                                    id = id,
                                    fileName = activeFileName,
                                    localPath = activeFile.absolutePath,
                                    mimeType = respMime?.takeIf { it.isNotBlank() } ?: "application/octet-stream"
                                )
                                activeSnapshots[id] = ActiveTransferSnapshot(
                                    fileName = activeFileName,
                                    isIncognito = transfer.isIncognito
                                )
                            }
                        }
                    }

                    val contentLength = body.contentLength()
                    val totalBytes = if (contentLength > 0L) startOffset + contentLength else -1L

                    var downloaded = startOffset
                    downloadDao.updateProgress(id, downloaded, totalBytes, DownloadStatus.DOWNLOADING.name)

                    val buffer = ByteArray(16 * 1024)
                    var lastEmitTime = System.currentTimeMillis()
                    var bytesSinceLastEmit = 0L

                    body.byteStream().use { input ->
                        FileOutputStream(activeFile, isResumedPartial).use { output ->
                            var lastWifiCheck = System.currentTimeMillis()
                            while (isActive) {
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                downloaded += read
                                bytesSinceLastEmit += read

                                val now = System.currentTimeMillis()
                                if (currentPrefs.downloadWifiOnly && now - lastWifiCheck >= 2000L) {
                                    lastWifiCheck = now
                                    if (!isOnUnmeteredOrWifi()) {
                                        output.flush()
                                        downloadDao.updateProgress(
                                            id = id,
                                            bytesDownloaded = downloaded,
                                            totalBytes = totalBytes,
                                            status = DownloadStatus.PAUSED.name,
                                            errorMessage = "Waiting for Wi-Fi"
                                        )
                                        clearSpeed(id)
                                        return@launch
                                    }
                                }
                                val elapsedMs = now - lastEmitTime
                                if (elapsedMs >= 250L) {
                                    val speed = (bytesSinceLastEmit * 1000L) / elapsedMs.coerceAtLeast(1L)
                                    updateSpeed(id, speed)
                                    activeSnapshots[id] = ActiveTransferSnapshot(
                                        fileName = activeFileName,
                                        downloadedBytes = downloaded,
                                        totalBytes = totalBytes,
                                        speedBytesPerSec = speed,
                                        isIncognito = transfer.isIncognito
                                    )
                                    syncForegroundService(force = false)
                                    downloadDao.updateProgress(
                                        id = id,
                                        bytesDownloaded = downloaded,
                                        totalBytes = totalBytes,
                                        status = DownloadStatus.DOWNLOADING.name
                                    )
                                    lastEmitTime = now
                                    bytesSinceLastEmit = 0L
                                }
                            }
                            output.flush()
                        }
                    }

                    if (!isActive) {
                        val nextStatus = when {
                            cancelledByUser.remove(id) -> DownloadStatus.CANCELLED.name
                            pausedByUser.remove(id) -> DownloadStatus.PAUSED.name
                            else -> DownloadStatus.PAUSED.name
                        }
                        downloadDao.updateProgress(id, downloaded, totalBytes, nextStatus)
                        clearSpeed(id)
                        return@launch
                    }

                    val rawFinalMime = response.header("Content-Type")
                        ?.substringBefore(';')
                        ?.trim()
                        ?.takeIf { it.isNotBlank() }
                        ?: downloadDao.getById(id)?.mimeType
                    val finalMime = resolveFinalMimeType(activeFileName, rawFinalMime)
                    var finalLocalPath = activeFile.absolutePath
                    var finalFileName = activeFileName

                    if (!transfer.isIncognito) {
                        val published = publishToPublicDownloads(
                            sourceFile = activeFile,
                            desiredName = activeFileName,
                            rawMimeType = finalMime
                        )
                        if (published != null) {
                            finalLocalPath = published.localPath
                            finalFileName = published.fileName
                            downloadDao.updateFileMetadata(
                                id = id,
                                fileName = published.fileName,
                                localPath = published.localPath,
                                mimeType = published.mimeType
                            )
                        } else if (finalMime != rawFinalMime) {
                            downloadDao.updateFileMetadata(
                                id = id,
                                fileName = activeFileName,
                                localPath = activeFile.absolutePath,
                                mimeType = finalMime
                            )
                        }
                    }

                    val finalTotal = if (totalBytes > 0L) totalBytes else downloaded
                    downloadDao.updateProgress(
                        id = id,
                        bytesDownloaded = downloaded,
                        totalBytes = finalTotal,
                        status = DownloadStatus.COMPLETED.name
                    )
                    clearSpeed(id)
                    val completedLabel = if (transfer.isIncognito) "Private download" else finalFileName
                    SwiftDownloadForegroundService.notifyDownloadCompleted(
                        context = context,
                        fileName = completedLabel,
                        localPath = finalLocalPath,
                        mimeType = finalMime,
                        isIncognito = transfer.isIncognito
                    )
                }
            } catch (ce: CancellationException) {
                val nextStatus = when {
                    cancelledByUser.remove(id) -> DownloadStatus.CANCELLED.name
                    pausedByUser.remove(id) -> DownloadStatus.PAUSED.name
                    else -> DownloadStatus.PAUSED.name
                }
                val currentLen = if (currentActiveFile.exists()) currentActiveFile.length() else existingBytes
                downloadDao.updateProgress(
                    id = id,
                    bytesDownloaded = if (nextStatus == DownloadStatus.CANCELLED.name) 0L else currentLen,
                    totalBytes = downloadDao.getById(id)?.totalBytes ?: -1L,
                    status = nextStatus
                )
                clearSpeed(id)
            } catch (ioe: IOException) {
                if (currentPrefs.autoRetryDownloads && attempt < 1 && id !in pausedByUser && id !in cancelledByUser) {
                    clearSpeed(id)
                    downloadDao.updateStatus(id, DownloadStatus.QUEUED.name, "Retrying...")
                    delay(1500L)
                    activeJobs.remove(id)
                    launchTransfer(transfer, attempt = attempt + 1)
                    return@launch
                }
                downloadDao.updateStatus(
                    id = id,
                    status = DownloadStatus.FAILED.name,
                    errorMessage = ioe.localizedMessage?.take(120) ?: "Network error"
                )
                clearSpeed(id)
            } catch (e: Exception) {
                downloadDao.updateStatus(
                    id = id,
                    status = DownloadStatus.FAILED.name,
                    errorMessage = e.localizedMessage?.take(120) ?: "Download error"
                )
                clearSpeed(id)
            } finally {
                activeJobs.remove(id)
                activeSnapshots.remove(id)
                syncForegroundService(force = true)
                pumpQueue()
            }
        }
        activeJobs[id] = job
    }

    private fun updateSpeed(id: Long, bytesPerSec: Long) {
        _liveSpeedById.update { it + (id to bytesPerSec) }
    }

    private fun clearSpeed(id: Long) {
        _liveSpeedById.update { it - id }
    }

    internal fun resolveShareableUri(activityContext: Context, localPath: String): Uri? {
        if (localPath.isBlank()) return null
        if (isContentUri(localPath)) return Uri.parse(localPath)
        val file = File(localPath)
        if (!file.exists() || !isAllowedLocalFile(file)) return null
        return runCatching {
            FileProvider.getUriForFile(
                activityContext,
                "${activityContext.packageName}.fileprovider",
                file
            )
        }.getOrNull()
    }

    fun openDownloadedFile(activityContext: Context, item: DownloadEntity): Boolean {
        val uri = resolveShareableUri(activityContext, item.localPath) ?: return false
        return runCatching {
            val resolvedMime = when {
                item.fileName.endsWith(".apk", ignoreCase = true) &&
                    (item.mimeType.isBlank() || item.mimeType.equals("application/octet-stream", ignoreCase = true)) ->
                    "application/vnd.android.package-archive"
                item.mimeType.isNotBlank() && !item.mimeType.equals("application/octet-stream", ignoreCase = true) ->
                    item.mimeType
                else -> resolveFinalMimeType(item.fileName, item.mimeType).ifBlank { "*/*" }
            }
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, resolvedMime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            activityContext.startActivity(Intent.createChooser(intent, "Open ${item.fileName}"))
            true
        }.getOrDefault(false)
    }

    fun shareDownloadedFile(activityContext: Context, item: DownloadEntity): Boolean {
        val uri = resolveShareableUri(activityContext, item.localPath) ?: return false
        return runCatching {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = resolveFinalMimeType(item.fileName, item.mimeType).ifBlank { "*/*" }
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            activityContext.startActivity(Intent.createChooser(intent, "Share ${item.fileName}"))
            true
        }.getOrDefault(false)
    }

    companion object {
        fun isContentUri(path: String): Boolean =
            path.startsWith("content://", ignoreCase = true)

        fun doesDownloadExist(context: Context, localPath: String): Boolean {
            if (localPath.isBlank()) return false
            if (isContentUri(localPath)) {
                return runCatching {
                    context.contentResolver.openAssetFileDescriptor(Uri.parse(localPath), "r")?.use {
                        true
                    } ?: false
                }.getOrDefault(false)
            }
            return runCatching { File(localPath).exists() }.getOrDefault(false)
        }

        fun resolveFinalMimeType(fileName: String, rawMimeType: String?): String {
            val cleaned = rawMimeType?.substringBefore(';')?.trim()?.lowercase().orEmpty()
            if (cleaned.isNotBlank() && cleaned != "application/octet-stream" && cleaned != "binary/octet-stream") {
                return cleaned
            }
            val ext = fileName.substringAfterLast('.', "").lowercase()
            if (ext.isBlank()) return cleaned.ifBlank { "application/octet-stream" }
            val mapped = runCatching {
                MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
            }.getOrNull()
            if (!mapped.isNullOrBlank()) return mapped
            return when (ext) {
                "jpg", "jpeg" -> "image/jpeg"
                "png" -> "image/png"
                "webp" -> "image/webp"
                "gif" -> "image/gif"
                "bmp" -> "image/bmp"
                "heic" -> "image/heic"
                "heif" -> "image/heif"
                "avif" -> "image/avif"
                "mp4", "m4v" -> "video/mp4"
                "webm" -> "video/webm"
                "mkv" -> "video/x-matroska"
                "mov" -> "video/quicktime"
                "avi" -> "video/x-msvideo"
                "3gp" -> "video/3gpp"
                "mp3" -> "audio/mpeg"
                "m4a" -> "audio/mp4"
                "wav" -> "audio/wav"
                "ogg" -> "audio/ogg"
                "flac" -> "audio/flac"
                "pdf" -> "application/pdf"
                "apk" -> "application/vnd.android.package-archive"
                "zip" -> "application/zip"
                else -> cleaned.ifBlank { "application/octet-stream" }
            }
        }
    }
}
