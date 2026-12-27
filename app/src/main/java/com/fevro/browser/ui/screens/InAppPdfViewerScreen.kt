package com.fevro.browser.ui.screens

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.LruCache
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Lightweight, zero-permission in-app PDF viewer built on Android's native [PdfRenderer].
 * Renders pages off the main thread with an LRU bitmap cache so users can read downloaded
 * PDFs immediately inside Fevro without leaving the app.
 */
@Composable
fun InAppPdfViewerScreen(
    uriString: String,
    title: String,
    onShowMessage: (String) -> Unit,
    onClose: () -> Unit
) {
    BackHandler(onBack = onClose)

    val context = LocalContext.current
    val parsedUri = remember(uriString) { runCatching { Uri.parse(uriString) }.getOrNull() }

    var renderer by remember(uriString) { mutableStateOf<PdfRenderer?>(null) }
    var fileDescriptor by remember(uriString) { mutableStateOf<ParcelFileDescriptor?>(null) }
    var pageCount by remember(uriString) { mutableIntStateOf(0) }
    var loadError by remember(uriString) { mutableStateOf<String?>(null) }
    var isLoading by remember(uriString) { mutableStateOf(true) }
    val renderMutex = remember(uriString) { Mutex() }

    val isLowRamDevice = remember(context) { com.fevro.browser.engine.LowRamPolicy.isLowRam(context) }
    val pageCache = remember(uriString, isLowRamDevice) {
        val cacheKb = com.fevro.browser.engine.LowRamPolicy.pdfCacheKb(context)
        object : LruCache<Int, Bitmap>(cacheKb) {
            override fun sizeOf(key: Int, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
        }
    }

    // Pinch/double-tap zoom state
    var zoomScale by remember(uriString) { mutableFloatStateOf(1f) }
    var panOffset by remember(uriString) { mutableStateOf(Offset.Zero) }
    var viewportSize by remember(uriString) { mutableStateOf(IntSize.Zero) }

    val listState = rememberLazyListState()
    val currentPageIndex by remember {
        derivedStateOf { (listState.firstVisibleItemIndex + 1).coerceAtLeast(1) }
    }

    LaunchedEffect(uriString) {
        isLoading = true
        loadError = null
        pageCount = 0
        val result = withContext(Dispatchers.IO) {
            runCatching {
                val uri = parsedUri ?: error("Invalid document link")
                val pfd = context.contentResolver.openFileDescriptor(uri, "r")
                    ?: error("Could not open PDF file")
                val pdf = try {
                    PdfRenderer(pfd)
                } catch (e: SecurityException) {
                    runCatching { pfd.close() }
                    throw IllegalStateException("This PDF is password-protected.")
                } catch (e: Exception) {
                    runCatching { pfd.close() }
                    throw e
                }
                Pair(pfd, pdf)
            }
        }
        result.fold(
            onSuccess = { (pfd, pdf) ->
                fileDescriptor = pfd
                renderer = pdf
                pageCount = pdf.pageCount
                isLoading = false
            },
            onFailure = { err ->
                loadError = err.message?.takeIf { it.isNotBlank() } ?: "Unable to open this PDF."
                isLoading = false
            }
        )
    }

    DisposableEffect(uriString) {
        onDispose {
            runCatching { renderer?.close() }
            runCatching { fileDescriptor?.close() }
            renderer = null
            fileDescriptor = null
            pageCache.evictAll()
        }
    }

    fun openExternally() {
        val uri = parsedUri ?: return
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/pdf")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Open $title"))
        }.onFailure {
            onShowMessage("No external PDF app found")
        }
    }

    fun sharePdf() {
        val uri = parsedUri ?: return
        runCatching {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Share $title"))
        }.onFailure {
            onShowMessage("Unable to share PDF")
        }
    }

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier
            .fillMaxSize()
            .testTag("in_app_pdf_viewer_screen")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("pdf_viewer_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Close PDF viewer"
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title.ifBlank { "PDF Document" },
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (pageCount > 0) {
                        Text(
                            text = "Page $currentPageIndex of $pageCount",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(
                    onClick = { sharePdf() },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("pdf_viewer_share_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = "Share PDF"
                    )
                }
                IconButton(
                    onClick = { openExternally() },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("pdf_viewer_open_external_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.OpenInNew,
                        contentDescription = "Open in another app"
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

            when {
                isLoading -> {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        CircularProgressIndicator()
                    }
                }
                loadError != null -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(40.dp)
                        )
                        Text(
                            text = loadError ?: "Unable to open this PDF.",
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(onClick = { openExternally() }) {
                            Text("Open in Another App")
                        }
                    }
                }
                pageCount > 0 && renderer != null -> {
                    val activeRenderer = renderer!!
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                            .onSizeChanged { viewportSize = it }
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onDoubleTap = {
                                        if (zoomScale > 1.1f) {
                                            zoomScale = 1f
                                            panOffset = Offset.Zero
                                        } else {
                                            zoomScale = 2f
                                        }
                                    }
                                )
                            }
                            .pointerInput(viewportSize) {
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false)
                                    do {
                                        val event = awaitPointerEvent()
                                        val activePointers = event.changes.count { it.pressed }
                                        val isPinching = activePointers >= 2
                                        val isZoomed = zoomScale > 1.02f
                                        if (!isPinching && !isZoomed) {
                                            // Leave single-finger vertical scrolls entirely to LazyColumn at 1x zoom.
                                            continue
                                        }
                                        val zoomChange = if (isPinching) event.calculateZoom() else 1f
                                        val panChange = event.calculatePan()
                                        val nextZoom = (zoomScale * zoomChange).coerceIn(1f, 4f)
                                        zoomScale = nextZoom
                                        if (nextZoom > 1.02f) {
                                            val maxPanX = (viewportSize.width * (nextZoom - 1f)) / 2f
                                            val maxPanY = (viewportSize.height * (nextZoom - 1f)) / 2f
                                            panOffset = Offset(
                                                x = (panOffset.x + panChange.x).coerceIn(-maxPanX, maxPanX),
                                                y = (panOffset.y + panChange.y).coerceIn(-maxPanY, maxPanY)
                                            )
                                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                                        } else {
                                            panOffset = Offset.Zero
                                        }
                                    } while (event.changes.any { it.pressed })
                                }
                            }
                    ) {
                        LazyColumn(
                            state = listState,
                            userScrollEnabled = zoomScale <= 1.05f,
                            contentPadding = PaddingValues(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer(
                                    scaleX = zoomScale,
                                    scaleY = zoomScale,
                                    translationX = panOffset.x,
                                    translationY = panOffset.y
                                )
                        ) {
                            items(count = pageCount, key = { it }) { index ->
                                PdfPageCard(
                                    pageIndex = index,
                                    renderer = activeRenderer,
                                    renderMutex = renderMutex,
                                    cache = pageCache,
                                    maxRenderWidth = if (isLowRamDevice) 960 else 1280
                                )
                            }
                        }

                        // Compact floating page pill
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.85f),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 16.dp)
                        ) {
                            Text(
                                text = "$currentPageIndex / $pageCount",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.inverseOnSurface,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PdfPageCard(
    pageIndex: Int,
    renderer: PdfRenderer,
    renderMutex: Mutex,
    cache: LruCache<Int, Bitmap>,
    maxRenderWidth: Int
) {
    var bitmap by remember(renderer, pageIndex) { mutableStateOf(cache.get(pageIndex)) }
    var aspectRatio by remember(renderer, pageIndex) { mutableFloatStateOf(0.77f) }

    LaunchedEffect(renderer, pageIndex, maxRenderWidth) {
        if (bitmap != null && !bitmap!!.isRecycled) return@LaunchedEffect
        val rendered = withContext(Dispatchers.IO) {
            renderMutex.withLock {
                cache.get(pageIndex)?.takeIf { !it.isRecycled }?.let { cached ->
                    return@withLock cached to (cached.width.toFloat() / cached.height.coerceAtLeast(1))
                }
                runCatching {
                    renderer.openPage(pageIndex).use { page ->
                        val scale = (maxRenderWidth.toFloat() / page.width.coerceAtLeast(1)).coerceIn(1f, 2.5f)
                        val targetW = (page.width * scale).toInt().coerceIn(320, maxRenderWidth.coerceAtLeast(960))
                        val targetH = (page.height * scale).toInt().coerceIn(320, 2400)
                        val out = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                        out.eraseColor(android.graphics.Color.WHITE)
                        page.render(out, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        cache.put(pageIndex, out)
                        out to (page.width.toFloat() / page.height.coerceAtLeast(1))
                    }
                }.getOrNull()
            }
        }
        if (rendered != null) {
            bitmap = rendered.first
            aspectRatio = rendered.second.coerceIn(0.4f, 2.5f)
        }
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color.White,
        shadowElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(aspectRatio)
    ) {
        val pageBmp = bitmap
        if (pageBmp != null && !pageBmp.isRecycled) {
            Image(
                bitmap = pageBmp.asImageBitmap(),
                contentDescription = "PDF page ${pageIndex + 1}",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
            }
        }
    }
}
