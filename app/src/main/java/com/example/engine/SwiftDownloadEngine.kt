package com.example.engine

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Environment
import android.webkit.CookieManager
import android.webkit.URLUtil
import androidx.core.content.FileProvider
import com.example.data.BrowserPreferencesState
import com.example.data.DownloadDao
import com.example.data.DownloadEntity
import com.example.data.DownloadStatus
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
    val url: String,
    val localPath: String,
    val userAgent: String?,
    val isIncognito: Boolean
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
    private val pausedByUser = ConcurrentHashMap.newKeySet<Long>()
    private val cancelledByUser = ConcurrentHashMap.newKeySet<Long>()
    private val pendingQueue = ArrayDeque<QueuedTransfer>()
    private val queueLock = Any()

    @Volatile
    private var currentPrefs: BrowserPreferencesState = BrowserPreferencesState()

    private val _liveSpeedById = MutableStateFlow<Map<Long, Long>>(emptyMap())
    val liveSpeedById: StateFlow<Map<Long, Long>> = _liveSpeedById.asStateFlow()

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    fun updatePreferences(prefs: BrowserPreferencesState) {
        currentPrefs = prefs
        pumpQueue()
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

    private fun allocateUniqueFile(desiredName: String): File {
        val baseOnly = File(desiredName).name
        val safeName = baseOnly.replace(Regex("[^a-zA-Z0-9._\\- ]"), "_")
            .trimStart('.')
            .ifBlank { "download.bin" }
        val dir = downloadsDir()
        val canonicalDir = dir.canonicalPath + File.separator
        var candidate = File(dir, safeName)
        if (!candidate.exists()) {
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
            val cleanUrl = url.trim()
            if (!cleanUrl.startsWith("https://", ignoreCase = true) &&
                !cleanUrl.startsWith("http://", ignoreCase = true)
            ) {
                return@launch
            }
            val guessedName = URLUtil.guessFileName(cleanUrl, contentDisposition, mimeType)
            val targetFile = runCatching { allocateUniqueFile(guessedName) }.getOrNull() ?: return@launch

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
                    url = current.url,
                    localPath = current.localPath,
                    userAgent = null,
                    isIncognito = false
                )
            )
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
            runCatching { File(current.localPath).delete() }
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
                runCatching { File(current.localPath).delete() }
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
        val job = scope.launch {
            val file = File(transfer.localPath)
            val existingBytes = if (file.exists()) file.length() else 0L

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

                httpClient.newCall(reqBuilder.build()).execute().use { response ->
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
                    val contentLength = body.contentLength()
                    val totalBytes = if (contentLength > 0L) startOffset + contentLength else -1L

                    var downloaded = startOffset
                    downloadDao.updateProgress(id, downloaded, totalBytes, DownloadStatus.DOWNLOADING.name)

                    val buffer = ByteArray(16 * 1024)
                    var lastEmitTime = System.currentTimeMillis()
                    var bytesSinceLastEmit = 0L

                    body.byteStream().use { input ->
                        FileOutputStream(file, isResumedPartial).use { output ->
                            while (isActive) {
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                downloaded += read
                                bytesSinceLastEmit += read

                                val now = System.currentTimeMillis()
                                val elapsedMs = now - lastEmitTime
                                if (elapsedMs >= 250L) {
                                    val speed = (bytesSinceLastEmit * 1000L) / elapsedMs.coerceAtLeast(1L)
                                    updateSpeed(id, speed)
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

                    val finalTotal = if (totalBytes > 0L) totalBytes else downloaded
                    downloadDao.updateProgress(
                        id = id,
                        bytesDownloaded = downloaded,
                        totalBytes = finalTotal,
                        status = DownloadStatus.COMPLETED.name
                    )
                    clearSpeed(id)
                }
            } catch (ce: CancellationException) {
                val nextStatus = when {
                    cancelledByUser.remove(id) -> DownloadStatus.CANCELLED.name
                    pausedByUser.remove(id) -> DownloadStatus.PAUSED.name
                    else -> DownloadStatus.PAUSED.name
                }
                val currentLen = if (file.exists()) file.length() else existingBytes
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

    fun openDownloadedFile(activityContext: Context, item: DownloadEntity): Boolean {
        val file = File(item.localPath)
        if (!file.exists()) return false
        return runCatching {
            val uri = FileProvider.getUriForFile(
                activityContext,
                "${activityContext.packageName}.fileprovider",
                file
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, item.mimeType.ifBlank { "*/*" })
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            activityContext.startActivity(Intent.createChooser(intent, "Open ${item.fileName}"))
            true
        }.getOrDefault(false)
    }

    fun shareDownloadedFile(activityContext: Context, item: DownloadEntity): Boolean {
        val file = File(item.localPath)
        if (!file.exists()) return false
        return runCatching {
            val uri = FileProvider.getUriForFile(
                activityContext,
                "${activityContext.packageName}.fileprovider",
                file
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = item.mimeType.ifBlank { "*/*" }
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            activityContext.startActivity(Intent.createChooser(intent, "Share ${item.fileName}"))
            true
        }.getOrDefault(false)
    }
}
