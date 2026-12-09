package com.fevro.browser.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.fevro.browser.engine.ExtractedMediaKind
import com.fevro.browser.engine.ExtractedPageMedia

private enum class PageMediaFilter(val label: String) {
    ALL("All"),
    IMAGES("Images"),
    VIDEO_AUDIO("Video / Audio")
}

@Composable
fun PageMediaScreen(
    items: List<ExtractedPageMedia>,
    isLoading: Boolean,
    pageHost: String,
    onRefresh: () -> Unit,
    onDownload: (ExtractedPageMedia) -> Unit,
    onOpenInNewTab: (String) -> Unit,
    onCopyUrl: (String) -> Unit,
    onClose: () -> Unit
) {
    var filter by remember { mutableStateOf(PageMediaFilter.ALL) }
    val imageCount = remember(items) { items.count { it.kind == ExtractedMediaKind.IMAGE } }
    val avCount = remember(items) { items.count { it.kind != ExtractedMediaKind.IMAGE } }
    val visibleItems = remember(items, filter) {
        when (filter) {
            PageMediaFilter.ALL -> items
            PageMediaFilter.IMAGES -> items.filter { it.kind == ExtractedMediaKind.IMAGE }
            PageMediaFilter.VIDEO_AUDIO -> items.filter { it.kind != ExtractedMediaKind.IMAGE }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Surface(
                color = MaterialTheme.colorScheme.background,
                tonalElevation = 0.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onClose,
                            modifier = Modifier.testTag("page_media_close_button")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Close")
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Page Media",
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold)
                            )
                            if (pageHost.isNotBlank()) {
                                Text(
                                    text = "$pageHost • ${items.size}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        IconButton(
                            onClick = onRefresh,
                            modifier = Modifier.testTag("page_media_refresh_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Rescan page media")
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = filter == PageMediaFilter.ALL,
                            onClick = { filter = PageMediaFilter.ALL },
                            label = { Text("All (${items.size})") },
                            modifier = Modifier.testTag("page_media_filter_all")
                        )
                        FilterChip(
                            selected = filter == PageMediaFilter.IMAGES,
                            onClick = { filter = PageMediaFilter.IMAGES },
                            label = { Text("Images ($imageCount)") },
                            modifier = Modifier.testTag("page_media_filter_images")
                        )
                        FilterChip(
                            selected = filter == PageMediaFilter.VIDEO_AUDIO,
                            onClick = { filter = PageMediaFilter.VIDEO_AUDIO },
                            label = { Text("Media ($avCount)") },
                            modifier = Modifier.testTag("page_media_filter_av")
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
        ) {
            when {
                isLoading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                visibleItems.isEmpty() -> {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Image,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.size(40.dp)
                        )
                        Text(
                            text = "No media found on this page",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                else -> {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 156.dp),
                        contentPadding = PaddingValues(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        itemsIndexed(visibleItems, key = { idx, item -> "${idx}_${item.url}" }) { index, media ->
                            PageMediaCard(
                                media = media,
                                index = index,
                                onDownload = { onDownload(media) },
                                onOpenInNewTab = { onOpenInNewTab(media.url) },
                                onCopyUrl = { onCopyUrl(media.url) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PageMediaCard(
    media: ExtractedPageMedia,
    index: Int,
    onDownload: () -> Unit,
    onOpenInNewTab: () -> Unit,
    onCopyUrl: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("page_media_card_$index")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.25f)
                    .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            ) {
                if (media.kind == ExtractedMediaKind.IMAGE) {
                    AsyncImage(
                        model = media.url,
                        contentDescription = media.label.ifBlank { "Page image" },
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = if (media.kind == ExtractedMediaKind.VIDEO) Icons.Rounded.Videocam else Icons.Rounded.MusicNote,
                        contentDescription = media.kind.label,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(34.dp)
                    )
                }

                val badge = when {
                    media.width > 0 && media.height > 0 -> "${media.width}×${media.height}"
                    else -> media.kind.label
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.86f),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(6.dp)
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            Spacer(Modifier.height(2.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onDownload,
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("page_media_download_$index")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = "Download media",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(19.dp)
                    )
                }
                IconButton(
                    onClick = onOpenInNewTab,
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("page_media_open_$index")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.OpenInNew,
                        contentDescription = "Open in new tab",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = onCopyUrl,
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("page_media_copy_$index")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = "Copy media link",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }
    }
}
