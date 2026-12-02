package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.example.data.DownloadEntity
import com.example.data.DownloadStatus
import com.example.localization.LocalAppStrings
import com.example.ui.theme.DangerCrimson
import com.example.ui.theme.MonoCodeStyle
import com.example.ui.theme.ShieldEmerald
import com.example.ui.theme.WarningAmber
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class DownloadFilter(val label: String) {
    ALL("All"),
    ACTIVE("Active"),
    IMAGES("Images"),
    VIDEOS("Videos"),
    AUDIO("Audio"),
    DOCS("Documents"),
    APPS("Apps"),
    ARCHIVES("Archives"),
    FAILED("Failed")
}

private enum class DownloadSortOption(val label: String) {
    NEWEST("Newest First"),
    OLDEST("Oldest First"),
    LARGEST("Largest First"),
    SMALLEST("Smallest First"),
    NAME_ASC("Name (A–Z)")
}

internal fun isApkDownload(fileName: String, mimeType: String): Boolean {
    val name = fileName.lowercase()
    val mime = mimeType.lowercase()
    return name.endsWith(".apk") ||
        name.endsWith(".apks") ||
        name.endsWith(".xapk") ||
        name.endsWith(".aab") ||
        mime.contains("android.package-archive")
}

private fun isImageDownload(fileName: String, mimeType: String): Boolean {
    val name = fileName.lowercase()
    val mime = mimeType.lowercase()
    return mime.startsWith("image/") ||
        name.endsWith(".png") || name.endsWith(".jpg") || name.endsWith(".jpeg") ||
        name.endsWith(".webp") || name.endsWith(".gif") || name.endsWith(".heic") || name.endsWith(".svg")
}

private fun isVideoDownload(fileName: String, mimeType: String): Boolean {
    val name = fileName.lowercase()
    val mime = mimeType.lowercase()
    return mime.startsWith("video/") ||
        name.endsWith(".mp4") || name.endsWith(".mkv") || name.endsWith(".webm") ||
        name.endsWith(".mov") || name.endsWith(".avi")
}

private fun isAudioDownload(fileName: String, mimeType: String): Boolean {
    val name = fileName.lowercase()
    val mime = mimeType.lowercase()
    return mime.startsWith("audio/") ||
        name.endsWith(".mp3") || name.endsWith(".wav") || name.endsWith(".flac") ||
        name.endsWith(".m4a") || name.endsWith(".ogg") || name.endsWith(".aac")
}

private fun isDocumentDownload(fileName: String, mimeType: String): Boolean {
    val name = fileName.lowercase()
    val mime = mimeType.lowercase()
    return mime.contains("pdf") || mime.startsWith("text/") || mime.contains("document") ||
        mime.contains("spreadsheet") || mime.contains("presentation") ||
        name.endsWith(".pdf") || name.endsWith(".txt") || name.endsWith(".doc") || name.endsWith(".docx") ||
        name.endsWith(".xls") || name.endsWith(".xlsx") || name.endsWith(".ppt") || name.endsWith(".pptx") ||
        name.endsWith(".csv") || name.endsWith(".epub") || name.endsWith(".md")
}

private fun isArchiveDownload(fileName: String, mimeType: String): Boolean {
    val name = fileName.lowercase()
    val mime = mimeType.lowercase()
    return mime.contains("zip") || mime.contains("rar") || mime.contains("tar") || mime.contains("7z") ||
        mime.contains("gzip") || name.endsWith(".zip") || name.endsWith(".rar") ||
        name.endsWith(".7z") || name.endsWith(".tar") || name.endsWith(".gz")
}

private data class FileCategoryVisual(
    val icon: ImageVector,
    val tint: Color,
    val badge: String?
)

@Composable
private fun fileVisualFor(mimeType: String, fileName: String): FileCategoryVisual {
    val ext = fileName.substringAfterLast('.', "").uppercase().take(5).ifBlank { null }
    return when {
        isApkDownload(fileName, mimeType) -> FileCategoryVisual(Icons.Rounded.Android, ShieldEmerald, "APK")
        isImageDownload(fileName, mimeType) -> FileCategoryVisual(Icons.Rounded.Image, Color(0xFF38BDF8), ext ?: "IMG")
        isVideoDownload(fileName, mimeType) -> FileCategoryVisual(Icons.Rounded.VideoFile, Color(0xFF60A5FA), ext ?: "VID")
        isAudioDownload(fileName, mimeType) -> FileCategoryVisual(Icons.Rounded.AudioFile, Color(0xFFA78BFA), ext ?: "AUD")
        isDocumentDownload(fileName, mimeType) -> FileCategoryVisual(Icons.Rounded.Description, Color(0xFFF472B6), ext ?: "DOC")
        isArchiveDownload(fileName, mimeType) -> FileCategoryVisual(Icons.Rounded.FolderZip, WarningAmber, ext ?: "ZIP")
        else -> FileCategoryVisual(Icons.Rounded.InsertDriveFile, MaterialTheme.colorScheme.primary, ext)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsScreen(
    downloads: List<DownloadEntity>,
    speedsById: Map<Long, Long>,
    wifiOnlyEnabled: Boolean,
    onStartManualDownload: (String) -> Unit,
    onPauseDownload: (Long) -> Unit,
    onPauseAllDownloads: () -> Unit,
    onResumeDownload: (Long) -> Unit,
    onResumeAllDownloads: () -> Unit,
    onCancelDownload: (Long) -> Unit,
    onDeleteDownload: (id: Long, deleteLocalFile: Boolean) -> Unit,
    onClearCompletedDownloads: () -> Unit,
    onClearFailedDownloads: () -> Unit,
    onOpenFile: (DownloadEntity) -> Unit,
    onShareFile: (DownloadEntity) -> Unit,
    onOpenSourceUrl: (String) -> Unit,
    onOpenDownloadSettings: () -> Unit,
    onShowMessage: (String) -> Unit,
    onClose: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val strings = LocalAppStrings.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf(DownloadFilter.ALL) }
    var sortOption by remember { mutableStateOf(DownloadSortOption.NEWEST) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showNewDownloadDialog by remember { mutableStateOf(false) }
    var inspectedDownload by remember { mutableStateOf<DownloadEntity?>(null) }

    val liveDownloadingCount = remember(downloads) { downloads.count { it.downloadStatus == DownloadStatus.DOWNLOADING } }
    val queuedCount = remember(downloads) { downloads.count { it.downloadStatus == DownloadStatus.QUEUED } }
    val pausedCount = remember(downloads) { downloads.count { it.downloadStatus == DownloadStatus.PAUSED } }
    val completedCount = remember(downloads) { downloads.count { it.downloadStatus == DownloadStatus.COMPLETED } }
    val failedCount = remember(downloads) {
        downloads.count { it.downloadStatus == DownloadStatus.FAILED || it.downloadStatus == DownloadStatus.CANCELLED }
    }
    val activeCount = liveDownloadingCount + queuedCount + pausedCount

    val totalSpeedBytesPerSec = remember(downloads, speedsById) {
        downloads
            .filter { it.downloadStatus == DownloadStatus.DOWNLOADING }
            .sumOf { speedsById[it.id] ?: 0L }
    }

    val storageBreakdown = remember(downloads) {
        val completed = downloads.filter { it.downloadStatus == DownloadStatus.COMPLETED }
        fun sizeOf(d: DownloadEntity) = d.bytesDownloaded.coerceAtLeast(d.totalBytes.coerceAtLeast(0L))
        var mediaBytes = 0L
        var docsBytes = 0L
        var appsBytes = 0L
        var otherBytes = 0L
        completed.forEach { d ->
            val sz = sizeOf(d)
            when {
                isImageDownload(d.fileName, d.mimeType) || isVideoDownload(d.fileName, d.mimeType) || isAudioDownload(d.fileName, d.mimeType) ->
                    mediaBytes += sz
                isDocumentDownload(d.fileName, d.mimeType) -> docsBytes += sz
                isApkDownload(d.fileName, d.mimeType) -> appsBytes += sz
                else -> otherBytes += sz
            }
        }
        StorageBreakdown(
            totalBytes = mediaBytes + docsBytes + appsBytes + otherBytes,
            mediaBytes = mediaBytes,
            docsBytes = docsBytes,
            appsBytes = appsBytes,
            otherBytes = otherBytes
        )
    }

    val filterCounts = remember(downloads) {
        mapOf(
            DownloadFilter.ALL to downloads.size,
            DownloadFilter.ACTIVE to downloads.count {
                it.downloadStatus == DownloadStatus.DOWNLOADING ||
                    it.downloadStatus == DownloadStatus.QUEUED ||
                    it.downloadStatus == DownloadStatus.PAUSED
            },
            DownloadFilter.IMAGES to downloads.count { isImageDownload(it.fileName, it.mimeType) },
            DownloadFilter.VIDEOS to downloads.count { isVideoDownload(it.fileName, it.mimeType) },
            DownloadFilter.AUDIO to downloads.count { isAudioDownload(it.fileName, it.mimeType) },
            DownloadFilter.DOCS to downloads.count { isDocumentDownload(it.fileName, it.mimeType) },
            DownloadFilter.APPS to downloads.count { isApkDownload(it.fileName, it.mimeType) },
            DownloadFilter.ARCHIVES to downloads.count { isArchiveDownload(it.fileName, it.mimeType) },
            DownloadFilter.FAILED to downloads.count {
                it.downloadStatus == DownloadStatus.FAILED || it.downloadStatus == DownloadStatus.CANCELLED
            }
        )
    }

    val filteredAndSorted = remember(downloads, searchQuery, selectedFilter, sortOption) {
        val byQuery = if (searchQuery.isBlank()) downloads
        else downloads.filter {
            it.fileName.contains(searchQuery, ignoreCase = true) ||
                it.url.contains(searchQuery, ignoreCase = true) ||
                it.mimeType.contains(searchQuery, ignoreCase = true)
        }
        val byCategory = when (selectedFilter) {
            DownloadFilter.ALL -> byQuery
            DownloadFilter.ACTIVE -> byQuery.filter {
                it.downloadStatus == DownloadStatus.DOWNLOADING ||
                    it.downloadStatus == DownloadStatus.QUEUED ||
                    it.downloadStatus == DownloadStatus.PAUSED
            }
            DownloadFilter.IMAGES -> byQuery.filter { isImageDownload(it.fileName, it.mimeType) }
            DownloadFilter.VIDEOS -> byQuery.filter { isVideoDownload(it.fileName, it.mimeType) }
            DownloadFilter.AUDIO -> byQuery.filter { isAudioDownload(it.fileName, it.mimeType) }
            DownloadFilter.DOCS -> byQuery.filter { isDocumentDownload(it.fileName, it.mimeType) }
            DownloadFilter.APPS -> byQuery.filter { isApkDownload(it.fileName, it.mimeType) }
            DownloadFilter.ARCHIVES -> byQuery.filter { isArchiveDownload(it.fileName, it.mimeType) }
            DownloadFilter.FAILED -> byQuery.filter {
                it.downloadStatus == DownloadStatus.FAILED || it.downloadStatus == DownloadStatus.CANCELLED
            }
        }
        fun effectiveSize(d: DownloadEntity) = d.bytesDownloaded.coerceAtLeast(d.totalBytes.coerceAtLeast(0L))
        when (sortOption) {
            DownloadSortOption.NEWEST -> byCategory.sortedByDescending { it.timestamp }
            DownloadSortOption.OLDEST -> byCategory.sortedBy { it.timestamp }
            DownloadSortOption.LARGEST -> byCategory.sortedByDescending(::effectiveSize)
            DownloadSortOption.SMALLEST -> byCategory.sortedBy(::effectiveSize)
            DownloadSortOption.NAME_ASC -> byCategory.sortedBy { it.fileName.lowercase() }
        }
    }

    val activeTransfers = remember(filteredAndSorted) {
        filteredAndSorted.filter { it.downloadStatus != DownloadStatus.COMPLETED }
    }
    val completedFiles = remember(filteredAndSorted) {
        filteredAndSorted.filter { it.downloadStatus == DownloadStatus.COMPLETED }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Surface(
                color = MaterialTheme.colorScheme.background,
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onClose,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("downloads_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Close downloads"
                            )
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 4.dp)
                        ) {
                            Text(
                                text = strings.downloads,
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = when {
                                    liveDownloadingCount > 0 && totalSpeedBytesPerSec > 0L ->
                                        "$liveDownloadingCount downloading • ${formatBytes(totalSpeedBytesPerSec)}/s"
                                    activeCount > 0 ->
                                        "$activeCount active • $completedCount saved"
                                    storageBreakdown.totalBytes > 0L ->
                                        "$completedCount saved ${if (completedCount == 1) "file" else "files"} • ${formatBytes(storageBreakdown.totalBytes)}"
                                    else -> "Dedicated Download Manager"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (liveDownloadingCount > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        FilledTonalIconButton(
                            onClick = { showNewDownloadDialog = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("downloads_top_add_url")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Download from URL")
                        }

                        Box {
                            IconButton(
                                onClick = { showSortMenu = true },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("downloads_sort_button")
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = "Sort downloads")
                            }
                            DropdownMenu(
                                expanded = showSortMenu,
                                onDismissRequest = { showSortMenu = false }
                            ) {
                                DownloadSortOption.entries.forEach { opt ->
                                    DropdownMenuItem(
                                        text = { Text(opt.label) },
                                        trailingIcon = if (sortOption == opt) {
                                            { Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                                        } else null,
                                        onClick = {
                                            sortOption = opt
                                            showSortMenu = false
                                        }
                                    )
                                }
                            }
                        }

                        Box {
                            IconButton(
                                onClick = { showOverflowMenu = true },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("downloads_overflow_button")
                            ) {
                                Icon(Icons.Rounded.MoreVert, contentDescription = "More download options")
                            }
                            DropdownMenu(
                                expanded = showOverflowMenu,
                                onDismissRequest = { showOverflowMenu = false }
                            ) {
                                if (liveDownloadingCount + queuedCount > 0) {
                                    DropdownMenuItem(
                                        text = { Text("Pause All Active") },
                                        leadingIcon = { Icon(Icons.Rounded.PauseCircle, contentDescription = null) },
                                        onClick = {
                                            showOverflowMenu = false
                                            onPauseAllDownloads()
                                        }
                                    )
                                }
                                if (pausedCount + failedCount > 0) {
                                    DropdownMenuItem(
                                        text = { Text("Resume / Retry All") },
                                        leadingIcon = { Icon(Icons.Rounded.PlayCircle, contentDescription = null) },
                                        onClick = {
                                            showOverflowMenu = false
                                            onResumeAllDownloads()
                                        }
                                    )
                                }
                                if (completedCount > 0) {
                                    DropdownMenuItem(
                                        text = { Text("Clear Completed List") },
                                        leadingIcon = { Icon(Icons.Rounded.DeleteSweep, contentDescription = null) },
                                        onClick = {
                                            showOverflowMenu = false
                                            onClearCompletedDownloads()
                                        }
                                    )
                                }
                                if (failedCount > 0) {
                                    DropdownMenuItem(
                                        text = { Text("Clear Failed & Cancelled") },
                                        leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null) },
                                        onClick = {
                                            showOverflowMenu = false
                                            onClearFailedDownloads()
                                        }
                                    )
                                }
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text("Download Settings") },
                                    leadingIcon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        onOpenDownloadSettings()
                                    }
                                )
                            }
                        }
                    }

                    // Dedicated Search Capsule
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .height(48.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                if (searchQuery.isEmpty()) {
                                    Text(
                                        text = strings.searchDownloadsHint,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                BasicTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                                        color = MaterialTheme.colorScheme.onSurface
                                    ),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("downloads_search_input")
                                )
                            }
                            if (searchQuery.isNotEmpty()) {
                                IconButton(
                                    onClick = { searchQuery = "" },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Clear search",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 760.dp)
            ) {
                // Storage & Telemetry Hero Card
                DownloadsDashboardCard(
                    liveDownloadingCount = liveDownloadingCount,
                    queuedCount = queuedCount,
                    pausedCount = pausedCount,
                    doneCount = completedCount,
                    totalSpeedBytesPerSec = totalSpeedBytesPerSec,
                    breakdown = storageBreakdown,
                    wifiOnlyEnabled = wifiOnlyEnabled,
                    onAddUrlClick = { showNewDownloadDialog = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                )

                // Category Filter Pill Strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DownloadFilter.entries.forEach { filter ->
                        val count = filterCounts[filter] ?: 0
                        val isSelected = selectedFilter == filter
                        val localizedLabel = when (filter) {
                            DownloadFilter.ALL -> strings.filterAll
                            DownloadFilter.ACTIVE -> strings.filterActive
                            DownloadFilter.IMAGES -> strings.filterImages
                            DownloadFilter.VIDEOS -> strings.filterVideos
                            DownloadFilter.AUDIO -> strings.filterAudio
                            DownloadFilter.DOCS -> strings.filterDocuments
                            DownloadFilter.APPS -> strings.filterApps
                            DownloadFilter.ARCHIVES -> strings.filterArchives
                            DownloadFilter.FAILED -> strings.filterFailed
                        }
                        val chipIcon = when (filter) {
                            DownloadFilter.ALL -> null
                            DownloadFilter.ACTIVE -> Icons.Rounded.Bolt
                            DownloadFilter.IMAGES -> Icons.Rounded.Image
                            DownloadFilter.VIDEOS -> Icons.Rounded.VideoFile
                            DownloadFilter.AUDIO -> Icons.Rounded.AudioFile
                            DownloadFilter.DOCS -> Icons.Rounded.Description
                            DownloadFilter.APPS -> Icons.Rounded.Android
                            DownloadFilter.ARCHIVES -> Icons.Rounded.FolderZip
                            DownloadFilter.FAILED -> Icons.Rounded.ErrorOutline
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                            ),
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable { selectedFilter = filter }
                                .testTag("downloads_filter_${filter.name.lowercase()}")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp)
                            ) {
                                if (chipIcon != null) {
                                    Icon(
                                        imageVector = chipIcon,
                                        contentDescription = null,
                                        tint = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                                Text(
                                    text = if (count > 0 && filter != DownloadFilter.ALL) "$localizedLabel ($count)" else localizedLabel,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                if (filteredAndSorted.isEmpty()) {
                    EmptyLibraryState(
                        icon = Icons.Rounded.CloudDownload,
                        title = if (downloads.isEmpty()) "No Downloads Yet" else "No Matching Files",
                        subtitle = if (downloads.isEmpty()) {
                            "Download links while browsing, long-press images, or tap + to paste a direct file URL."
                        } else {
                            "Try another category chip or clear your search query."
                        },
                        accentColor = ShieldEmerald,
                        ctaLabel = strings.downloadUrl,
                        onCtaClick = { showNewDownloadDialog = true }
                    )
                } else {
                    val dateFmt = remember { SimpleDateFormat("MMM d • h:mm a", Locale.getDefault()) }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (activeTransfers.isNotEmpty()) {
                            item(key = "section_active") {
                                DownloadSectionHeader(
                                    title = "Active & Incomplete Transfers",
                                    count = activeTransfers.size,
                                    accentColor = MaterialTheme.colorScheme.primary
                                )
                            }
                            items(activeTransfers, key = { "active_${it.id}" }) { item ->
                                ActiveDownloadCard(
                                    item = item,
                                    speedBytesPerSec = speedsById[item.id] ?: 0L,
                                    onPause = { onPauseDownload(item.id) },
                                    onResume = { onResumeDownload(item.id) },
                                    onCancel = { onCancelDownload(item.id) },
                                    onInspect = { inspectedDownload = item },
                                    onDelete = { onDeleteDownload(item.id, true) }
                                )
                            }
                        }

                        if (completedFiles.isNotEmpty()) {
                            item(key = "section_completed") {
                                DownloadSectionHeader(
                                    title = "Saved Files",
                                    count = completedFiles.size,
                                    accentColor = ShieldEmerald,
                                    modifier = Modifier.padding(top = if (activeTransfers.isNotEmpty()) 6.dp else 0.dp)
                                )
                            }
                            items(completedFiles, key = { "done_${it.id}" }) { item ->
                                CompletedDownloadCard(
                                    item = item,
                                    formattedTime = dateFmt.format(Date(item.timestamp)),
                                    onOpen = { onOpenFile(item) },
                                    onShare = { onShareFile(item) },
                                    onInspect = { inspectedDownload = item },
                                    onDelete = { onDeleteDownload(item.id, true) }
                                )
                            }
                        }
                        item { Spacer(Modifier.height(12.dp)) }
                    }
                }
            }
        }
    }

    // Manual Download URL Dialog
    if (showNewDownloadDialog) {
        var urlInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewDownloadDialog = false },
            title = { Text(strings.downloadUrl, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Paste a direct HTTPS or HTTP file link. Pause, resume, and concurrent queueing are handled automatically.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it },
                        label = { Text("Direct File URL") },
                        placeholder = { Text("https://example.com/archive.zip") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("manual_download_url_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onStartManualDownload(urlInput)
                        showNewDownloadDialog = false
                    },
                    enabled = urlInput.isNotBlank(),
                    modifier = Modifier.testTag("manual_download_start_button")
                ) {
                    Text(strings.download)
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewDownloadDialog = false }) { Text(strings.cancel) }
            }
        )
    }

    // File Details & Granular Delete Sheet
    inspectedDownload?.let { item ->
        val fileExists = remember(item.localPath, item.status) {
            item.localPath.isNotBlank() && File(item.localPath).exists()
        }
        val dateFull = remember(item.timestamp) {
            SimpleDateFormat("MMM d, yyyy • h:mm a", Locale.getDefault()).format(Date(item.timestamp))
        }
        val sizeStr = formatBytes(item.bytesDownloaded.coerceAtLeast(item.totalBytes.coerceAtLeast(0L)))

        ModalBottomSheet(
            onDismissRequest = { inspectedDownload = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 26.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = item.fileName,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DetailMetaRow("Status", item.downloadStatus.name.lowercase().replaceFirstChar { it.uppercase() })
                        DetailMetaRow("Size", sizeStr)
                        DetailMetaRow("Type", item.mimeType.ifBlank { "application/octet-stream" })
                        DetailMetaRow("Saved", dateFull)
                        DetailMetaRow("File on Disk", if (fileExists) "Available" else "Not found on storage")
                        DetailMetaRow("Source URL", item.url)
                    }
                }

                if (item.downloadStatus == DownloadStatus.COMPLETED && fileExists) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                inspectedDownload = null
                                onOpenFile(item)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("download_detail_open")
                        ) {
                            Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isApkDownload(item.fileName, item.mimeType)) "Install / Open" else "Open File")
                        }
                        FilledTonalButton(
                            onClick = {
                                inspectedDownload = null
                                onShareFile(item)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("download_detail_share")
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(strings.share)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(item.url))
                            onShowMessage("Download URL copied")
                            inspectedDownload = null
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Copy URL")
                    }
                    OutlinedButton(
                        onClick = {
                            inspectedDownload = null
                            onOpenSourceUrl(item.url)
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Language, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Open Source")
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val id = item.id
                            inspectedDownload = null
                            onDeleteDownload(id, false)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("download_detail_remove_entry")
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Remove Entry")
                    }
                    Button(
                        onClick = {
                            val id = item.id
                            inspectedDownload = null
                            onDeleteDownload(id, true)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("download_detail_delete_file")
                    ) {
                        Icon(Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Delete File")
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailMetaRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(96.dp)
        )
        Text(
            text = value,
            style = MonoCodeStyle,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

private data class StorageBreakdown(
    val totalBytes: Long,
    val mediaBytes: Long,
    val docsBytes: Long,
    val appsBytes: Long,
    val otherBytes: Long
)

@Composable
private fun DownloadsDashboardCard(
    liveDownloadingCount: Int,
    queuedCount: Int,
    pausedCount: Int,
    doneCount: Int,
    totalSpeedBytesPerSec: Long,
    breakdown: StorageBreakdown,
    wifiOnlyEnabled: Boolean,
    onAddUrlClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accentGlow = if (liveDownloadingCount > 0) MaterialTheme.colorScheme.primary else ShieldEmerald

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (liveDownloadingCount > 0) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
            }
        ),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(accentGlow.copy(alpha = 0.16f), Color.Transparent),
                            center = Offset(size.width * 0.12f, size.height * 0.18f),
                            radius = size.maxDimension * 0.58f
                        )
                    )
                }
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(accentGlow.copy(alpha = 0.16f))
                    ) {
                        Icon(
                            imageVector = if (liveDownloadingCount > 0) Icons.Rounded.Download else Icons.Rounded.Storage,
                            contentDescription = null,
                            tint = accentGlow,
                            modifier = Modifier.size(23.dp)
                        )
                    }
                    Column {
                        Text(
                            text = when {
                                liveDownloadingCount > 0 && totalSpeedBytesPerSec > 0L ->
                                    "${formatBytes(totalSpeedBytesPerSec)}/s"
                                liveDownloadingCount > 0 ->
                                    "$liveDownloadingCount Active ${if (liveDownloadingCount == 1) "Transfer" else "Transfers"}"
                                breakdown.totalBytes > 0L ->
                                    formatBytes(breakdown.totalBytes)
                                else -> "Download Vault"
                            },
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = buildString {
                                when {
                                    liveDownloadingCount > 0 -> {
                                        append("$liveDownloadingCount downloading")
                                        if (queuedCount > 0) append(" • $queuedCount queued")
                                        if (pausedCount > 0) append(" • $pausedCount paused")
                                    }
                                    pausedCount > 0 -> append("$pausedCount paused • Tap resume to continue")
                                    doneCount > 0 -> append("$doneCount saved ${if (doneCount == 1) "file" else "files"}")
                                    else -> append("Resumable downloads • Queueing ready")
                                }
                                if (wifiOnlyEnabled) append(" • Wi-Fi only")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(Modifier.width(8.dp))

                Button(
                    onClick = onAddUrlClick,
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("downloads_add_url_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("URL", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold))
                }
            }

            // Segmented Storage Breakdown Bar when saved files exist
            if (breakdown.totalBytes > 0L) {
                val total = breakdown.totalBytes.toFloat().coerceAtLeast(1f)
                val mediaFrac = (breakdown.mediaBytes / total).coerceIn(0f, 1f)
                val docsFrac = (breakdown.docsBytes / total).coerceIn(0f, 1f)
                val appsFrac = (breakdown.appsBytes / total).coerceIn(0f, 1f)
                val otherFrac = (breakdown.otherBytes / total).coerceIn(0f, 1f)

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        if (mediaFrac > 0.01f) {
                            Box(
                                modifier = Modifier
                                    .weight(mediaFrac)
                                    .fillMaxHeight()
                                    .background(Color(0xFF38BDF8))
                            )
                        }
                        if (docsFrac > 0.01f) {
                            Box(
                                modifier = Modifier
                                    .weight(docsFrac)
                                    .fillMaxHeight()
                                    .background(Color(0xFFF472B6))
                            )
                        }
                        if (appsFrac > 0.01f) {
                            Box(
                                modifier = Modifier
                                    .weight(appsFrac)
                                    .fillMaxHeight()
                                    .background(ShieldEmerald)
                            )
                        }
                        if (otherFrac > 0.01f) {
                            Box(
                                modifier = Modifier
                                    .weight(otherFrac)
                                    .fillMaxHeight()
                                    .background(WarningAmber)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (breakdown.mediaBytes > 0L) {
                            LegendDot("Media ${formatBytes(breakdown.mediaBytes)}", Color(0xFF38BDF8))
                        }
                        if (breakdown.docsBytes > 0L) {
                            LegendDot("Docs ${formatBytes(breakdown.docsBytes)}", Color(0xFFF472B6))
                        }
                        if (breakdown.appsBytes > 0L) {
                            LegendDot("Apps ${formatBytes(breakdown.appsBytes)}", ShieldEmerald)
                        }
                        if (breakdown.otherBytes > 0L) {
                            LegendDot("Other ${formatBytes(breakdown.otherBytes)}", WarningAmber)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

@Composable
private fun DownloadSectionHeader(
    title: String,
    count: Int,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(accentColor)
        )
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = accentColor
        )
        Surface(
            shape = RoundedCornerShape(50),
            color = accentColor.copy(alpha = 0.14f)
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = accentColor,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
private fun ActiveDownloadCard(
    item: DownloadEntity,
    speedBytesPerSec: Long,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    onInspect: () -> Unit,
    onDelete: () -> Unit
) {
    val status = item.downloadStatus
    val animatedProgress by animateFloatAsState(
        targetValue = item.progressFraction,
        label = "dl_progress_${item.id}"
    )
    val visual = fileVisualFor(item.mimeType, item.fileName)
    val host = remember(item.url) { extractCleanHost(item.url).ifBlank { item.url } }

    val (statusLabel, statusColor) = when (status) {
        DownloadStatus.QUEUED -> (item.errorMessage.ifBlank { "Queued" }) to MaterialTheme.colorScheme.secondary
        DownloadStatus.DOWNLOADING -> "Downloading" to MaterialTheme.colorScheme.primary
        DownloadStatus.PAUSED -> (item.errorMessage.ifBlank { "Paused" }) to WarningAmber
        DownloadStatus.FAILED -> (item.errorMessage.ifBlank { "Failed" }) to DangerCrimson
        DownloadStatus.CANCELLED -> "Cancelled" to MaterialTheme.colorScheme.onSurfaceVariant
        DownloadStatus.COMPLETED -> "Completed" to ShieldEmerald
    }

    val etaText = remember(status, item.totalBytes, item.bytesDownloaded, speedBytesPerSec) {
        if (status == DownloadStatus.DOWNLOADING && item.totalBytes > item.bytesDownloaded && speedBytesPerSec > 0L) {
            val remainingSec = ((item.totalBytes - item.bytesDownloaded) / speedBytesPerSec).coerceAtLeast(1L)
            formatEta(remainingSec)
        } else null
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (status == DownloadStatus.DOWNLOADING) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.50f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onInspect)
            .testTag("active_download_card_${item.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val iconTint = if (status == DownloadStatus.FAILED) DangerCrimson else visual.tint
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(iconTint.copy(alpha = 0.15f))
                ) {
                    Icon(
                        imageVector = when (status) {
                            DownloadStatus.FAILED -> Icons.Rounded.ErrorOutline
                            DownloadStatus.QUEUED -> Icons.Rounded.Schedule
                            else -> visual.icon
                        },
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(23.dp)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = item.fileName,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isApkDownload(item.fileName, item.mimeType)) {
                            ApkBadgePill()
                        }
                    }
                    Text(
                        text = host,
                        style = MonoCodeStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                when (status) {
                    DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED -> {
                        FilledTonalIconButton(
                            onClick = onPause,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("download_pause_${item.id}")
                        ) {
                            Icon(Icons.Rounded.Pause, contentDescription = "Pause download")
                        }
                    }
                    DownloadStatus.PAUSED -> {
                        FilledTonalIconButton(
                            onClick = onResume,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("download_resume_${item.id}")
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = "Resume download")
                        }
                    }
                    DownloadStatus.FAILED, DownloadStatus.CANCELLED -> {
                        FilledTonalIconButton(
                            onClick = onResume,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("download_retry_${item.id}")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Retry download")
                        }
                    }
                    DownloadStatus.COMPLETED -> Unit
                }

                if (status == DownloadStatus.DOWNLOADING || status == DownloadStatus.QUEUED || status == DownloadStatus.PAUSED) {
                    IconButton(
                        onClick = onCancel,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("download_cancel_${item.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Cancel,
                            contentDescription = "Cancel download",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                } else {
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("download_delete_${item.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Remove download",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (status == DownloadStatus.DOWNLOADING || status == DownloadStatus.PAUSED || status == DownloadStatus.QUEUED) {
                if (item.totalBytes > 0L) {
                    LinearProgressIndicator(
                        progress = { animatedProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(50)),
                        color = statusColor,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        strokeCap = StrokeCap.Round
                    )
                } else if (status == DownloadStatus.DOWNLOADING || status == DownloadStatus.QUEUED) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(50)),
                        color = statusColor,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        strokeCap = StrokeCap.Round
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = statusColor.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = statusLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = statusColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                        )
                    }

                    if (status == DownloadStatus.DOWNLOADING && speedBytesPerSec > 0L) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                        ) {
                            Text(
                                text = buildString {
                                    append("${formatBytes(speedBytesPerSec)}/s")
                                    if (etaText != null) append(" • $etaText")
                                },
                                style = MonoCodeStyle,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }

                val sizeText = if (item.totalBytes > 0L) {
                    val pct = (item.progressFraction * 100f).toInt()
                    "${formatBytes(item.bytesDownloaded)} / ${formatBytes(item.totalBytes)} ($pct%)"
                } else if (item.bytesDownloaded > 0L) {
                    formatBytes(item.bytesDownloaded)
                } else {
                    ""
                }

                if (sizeText.isNotEmpty()) {
                    Text(
                        text = sizeText,
                        style = MonoCodeStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun CompletedDownloadCard(
    item: DownloadEntity,
    formattedTime: String,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onInspect: () -> Unit,
    onDelete: () -> Unit
) {
    val visual = fileVisualFor(item.mimeType, item.fileName)
    val host = remember(item.url) { extractCleanHost(item.url) }
    val sizeFormatted = remember(item.bytesDownloaded, item.totalBytes) {
        formatBytes(item.bytesDownloaded.coerceAtLeast(item.totalBytes.coerceAtLeast(0L)))
    }
    val localFile = remember(item.localPath) {
        if (item.localPath.isNotBlank()) File(item.localPath) else null
    }
    val fileExists = remember(localFile) { localFile?.exists() == true }
    val showImageThumb = fileExists && isImageDownload(item.fileName, item.mimeType)

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onOpen)
            .testTag("completed_download_card_${item.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 10.dp, top = 12.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(visual.tint.copy(alpha = 0.15f))
                ) {
                    if (showImageThumb && localFile != null) {
                        SubcomposeAsyncImage(
                            model = localFile,
                            contentDescription = item.fileName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                            error = {
                                Icon(
                                    imageVector = visual.icon,
                                    contentDescription = null,
                                    tint = visual.tint,
                                    modifier = Modifier.size(23.dp)
                                )
                            }
                        )
                    } else {
                        Icon(
                            imageVector = visual.icon,
                            contentDescription = null,
                            tint = visual.tint,
                            modifier = Modifier.size(23.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = item.fileName,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isApkDownload(item.fileName, item.mimeType)) {
                            ApkBadgePill()
                        } else if (visual.badge != null) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = visual.tint.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = visual.badge,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = visual.tint,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (fileExists) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = if (fileExists) ShieldEmerald else WarningAmber,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = buildString {
                                append(sizeFormatted)
                                append(" • ")
                                append(formattedTime)
                                if (host.isNotBlank()) {
                                    append(" • ")
                                    append(host)
                                }
                                if (!fileExists) append(" • Missing")
                            },
                            style = MonoCodeStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                FilledTonalButton(
                    onClick = onOpen,
                    enabled = fileExists,
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("download_open_${item.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isApkDownload(item.fileName, item.mimeType)) "Install / Open" else "Open",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(
                        onClick = onInspect,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("download_info_${item.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = "File details",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    FilledTonalIconButton(
                        onClick = onShare,
                        enabled = fileExists,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            contentColor = MaterialTheme.colorScheme.onSurface
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("download_share_${item.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = "Share downloaded file",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("download_delete_${item.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete downloaded file",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ApkBadgePill() {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = ShieldEmerald.copy(alpha = 0.16f)
    ) {
        Text(
            text = "APK",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = ShieldEmerald,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
        )
    }
}

private fun formatEta(seconds: Long): String {
    return when {
        seconds < 60L -> "${seconds}s left"
        seconds < 3600L -> "${seconds / 60L}m ${seconds % 60L}s left"
        else -> "${seconds / 3600L}h ${(seconds % 3600L) / 60L}m left"
    }
}

internal fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = bytes / 1024.0
    if (kb < 1.0) return "$bytes B"
    val mb = kb / 1024.0
    if (mb < 1.0) return String.format(Locale.US, "%.1f KB", kb)
    val gb = mb / 1024.0
    if (gb < 1.0) return String.format(Locale.US, "%.2f MB", mb)
    return String.format(Locale.US, "%.2f GB", gb)
}
