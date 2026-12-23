package com.fevro.browser.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.fevro.browser.ui.theme.MonoCodeStyle
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.EnumMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

internal data class ScannedQrPayload(
    val rawText: String,
    val normalizedUrl: String? = null,
    val isBlockedScheme: Boolean = false
) {
    val isSafeUrl: Boolean
        get() = normalizedUrl != null && !isBlockedScheme
}

private val BLOCKED_QR_SCHEMES = listOf(
    "javascript:",
    "vbscript:",
    "file:",
    "content:",
    "intent:",
    "data:",
    "blob:",
    "about:"
)

private val BARE_DOMAIN_REGEX = Regex(
    "^(?:[a-zA-Z0-9-]+\\.)+[a-zA-Z]{2,}(?::\\d{1,5})?(?:/\\S*)?$"
)

internal fun parseScannedQrPayload(raw: String): ScannedQrPayload {
    val trimmed = raw.trim()
    val lower = trimmed.lowercase()
    if (trimmed.isEmpty()) return ScannedQrPayload(rawText = "")

    if (BLOCKED_QR_SCHEMES.any { lower.startsWith(it) }) {
        return ScannedQrPayload(rawText = trimmed, normalizedUrl = null, isBlockedScheme = true)
    }

    if (lower.startsWith("https://") || lower.startsWith("http://")) {
        val hasWhitespace = trimmed.any { it.isWhitespace() }
        return if (!hasWhitespace) {
            ScannedQrPayload(rawText = trimmed, normalizedUrl = trimmed)
        } else {
            ScannedQrPayload(rawText = trimmed)
        }
    }

    if (!trimmed.contains("://") && !trimmed.any { it.isWhitespace() } && BARE_DOMAIN_REGEX.matches(trimmed)) {
        return ScannedQrPayload(rawText = trimmed, normalizedUrl = "https://$trimmed")
    }

    return ScannedQrPayload(rawText = trimmed)
}

@Composable
fun QrScannerScreen(
    onOpenUrl: (String) -> Unit,
    onSearchText: (String) -> Unit,
    onCopyText: (String) -> Unit,
    onShowMessage: (String) -> Unit,
    onClose: () -> Unit
) {
    BackHandler(onBack = onClose)

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionRequested by remember { mutableStateOf(false) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var torchEnabled by remember { mutableStateOf(false) }
    var hasFlashUnit by remember { mutableStateOf(false) }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var scannedPayload by remember { mutableStateOf<ScannedQrPayload?>(null) }
    val scanLock = remember { AtomicBoolean(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        permissionRequested = true
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission && !permissionRequested) {
            permissionRequested = true
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            coroutineScope.launch {
                val decoded = withContext(Dispatchers.IO) {
                    decodeQrFromImageUri(context, uri)
                }
                if (!decoded.isNullOrBlank()) {
                    scanLock.set(true)
                    scannedPayload = parseScannedQrPayload(decoded)
                } else {
                    onShowMessage("No QR code found in the selected photo")
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { boundCamera?.cameraControl?.enableTorch(false) }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF06080D))
            .testTag("qr_scanner_screen")
    ) {
        if (hasCameraPermission && cameraError == null) {
            CameraQrPreview(
                onCameraReady = { cam ->
                    boundCamera = cam
                    hasFlashUnit = cam.cameraInfo.hasFlashUnit()
                },
                onCameraError = { err -> cameraError = err },
                onQrDetected = { raw ->
                    if (scanLock.compareAndSet(false, true)) {
                        scannedPayload = parseScannedQrPayload(raw)
                    }
                },
                lifecycleOwner = lifecycleOwner,
                modifier = Modifier.fillMaxSize()
            )
            QrViewfinderOverlay(
                isScanning = scannedPayload == null,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            // Permission denied or camera unavailable fallback UI
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                    modifier = Modifier.size(72.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.QrCodeScanner,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }
                Spacer(Modifier.height(20.dp))
                Text(
                    text = if (cameraError != null) "Camera unavailable" else "Camera permission needed",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = cameraError
                        ?: "Allow camera access to scan QR codes directly, or pick a saved screenshot or photo.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.72f),
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(24.dp))
                if (cameraError == null) {
                    Button(
                        onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 280.dp)
                            .testTag("qr_request_permission_button")
                    ) {
                        Text("Grant Camera Access")
                    }
                    Spacer(Modifier.height(10.dp))
                    TextButton(
                        onClick = {
                            runCatching {
                                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                    data = Uri.fromParts("package", context.packageName, null)
                                }
                                context.startActivity(intent)
                            }
                        },
                        modifier = Modifier.testTag("qr_open_app_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Open App Settings", color = Color.White.copy(alpha = 0.85f))
                    }
                }
            }
        }

        // Top controls bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.45f),
                border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.16f))
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("qr_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close QR scanner",
                        tint = Color.White
                    )
                }
            }

            Text(
                text = "Scan QR Code",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (hasCameraPermission && hasFlashUnit && cameraError == null) {
                    Surface(
                        shape = CircleShape,
                        color = if (torchEnabled) Color.White else Color.Black.copy(alpha = 0.45f),
                        border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.16f))
                    ) {
                        IconButton(
                            onClick = {
                                val next = !torchEnabled
                                torchEnabled = next
                                runCatching { boundCamera?.cameraControl?.enableTorch(next) }
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("qr_torch_button")
                        ) {
                            Icon(
                                imageVector = if (torchEnabled) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff,
                                contentDescription = if (torchEnabled) "Turn off flashlight" else "Turn on flashlight",
                                tint = if (torchEnabled) Color.Black else Color.White
                            )
                        }
                    }
                } else {
                    Spacer(Modifier.size(48.dp))
                }
            }
        }

        // Bottom caption & gallery picker button
        if (scannedPayload == null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 28.dp)
                    .align(Alignment.BottomCenter),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (hasCameraPermission && cameraError == null) {
                    Text(
                        text = "Point your camera at a QR code to open links or search instantly",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.8f),
                        textAlign = TextAlign.Center
                    )
                }
                Surface(
                    onClick = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    shape = RoundedCornerShape(50),
                    color = Color.White.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("qr_pick_photo_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PhotoLibrary,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(19.dp)
                        )
                        Text(
                            text = "Scan from Photo",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White
                        )
                    }
                }
            }
        }

        // Scanned result sheet card
        scannedPayload?.let { payload ->
            QrResultBottomCard(
                payload = payload,
                onOpenUrl = { url ->
                    onOpenUrl(url)
                    onClose()
                },
                onSearchText = { text ->
                    onSearchText(text)
                    onClose()
                },
                onCopyText = { text ->
                    onCopyText(text)
                    onShowMessage("Copied QR content")
                },
                onScanAgain = {
                    scannedPayload = null
                    scanLock.set(false)
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(16.dp)
            )
        }
    }
}

@Composable
private fun QrResultBottomCard(
    payload: ScannedQrPayload,
    onOpenUrl: (String) -> Unit,
    onSearchText: (String) -> Unit,
    onCopyText: (String) -> Unit,
    onScanAgain: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        shadowElevation = 10.dp,
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 520.dp)
            .testTag("qr_result_card")
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = if (payload.isBlockedScheme) {
                        Icons.Rounded.WarningAmber
                    } else {
                        Icons.Rounded.QrCodeScanner
                    },
                    contentDescription = null,
                    tint = if (payload.isBlockedScheme) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = when {
                        payload.isBlockedScheme -> "Blocked unsafe link"
                        payload.isSafeUrl -> "Website link detected"
                        else -> "QR text scanned"
                    },
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = payload.rawText,
                    style = if (payload.isSafeUrl) MonoCodeStyle else MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(12.dp)
                )
            }

            if (payload.isBlockedScheme) {
                Text(
                    text = "This link uses a restricted scheme and cannot be opened in the browser.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when {
                    payload.isSafeUrl && payload.normalizedUrl != null -> {
                        Button(
                            onClick = { onOpenUrl(payload.normalizedUrl) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("qr_open_url_button")
                        ) {
                            Icon(Icons.Rounded.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Open Link")
                        }
                    }
                    !payload.isBlockedScheme -> {
                        Button(
                            onClick = { onSearchText(payload.rawText) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("qr_search_text_button")
                        ) {
                            Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Search")
                        }
                    }
                }
                OutlinedButton(
                    onClick = { onCopyText(payload.rawText) },
                    modifier = Modifier
                        .then(if (payload.isBlockedScheme) Modifier.weight(1f) else Modifier)
                        .testTag("qr_copy_button")
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Copy")
                }
            }

            TextButton(
                onClick = onScanAgain,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .testTag("qr_scan_again_button")
            ) {
                Text("Scan Another")
            }
        }
    }
}

@Composable
private fun CameraQrPreview(
    lifecycleOwner: androidx.lifecycle.LifecycleOwner,
    onCameraReady: (Camera) -> Unit,
    onCameraError: (String) -> Unit,
    onQrDetected: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }
    val analyzerExecutor = remember { Executors.newSingleThreadExecutor() }
    val qrReader = remember {
        MultiFormatReader().apply {
            val hints = EnumMap<DecodeHintType, Any>(DecodeHintType::class.java).apply {
                put(DecodeHintType.POSSIBLE_FORMATS, listOf(BarcodeFormat.QR_CODE))
                put(DecodeHintType.TRY_HARDER, true)
            }
            setHints(hints)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val providerFuture = ProcessCameraProvider.getInstance(context)
        var boundProvider: ProcessCameraProvider? = null
        val mainExecutor = ContextCompat.getMainExecutor(context)

        providerFuture.addListener({
            runCatching {
                val cameraProvider = providerFuture.get()
                boundProvider = cameraProvider
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                    .also { imgAnalysis ->
                        imgAnalysis.setAnalyzer(analyzerExecutor) { proxy ->
                            decodeQrFromImageProxy(qrReader, proxy)?.let { text ->
                                mainExecutor.execute { onQrDetected(text) }
                            }
                        }
                    }

                cameraProvider.unbindAll()
                val camera = cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    analysis
                )
                onCameraReady(camera)
            }.onFailure {
                onCameraError("Unable to start the rear camera. You can still scan a QR code from a photo.")
            }
        }, mainExecutor)

        onDispose {
            runCatching { boundProvider?.unbindAll() }
            analyzerExecutor.shutdown()
        }
    }

    AndroidView(
        factory = { previewView },
        modifier = modifier
    )
}

@Composable
private fun QrViewfinderOverlay(
    isScanning: Boolean,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "qr_scan_line")
    val lineFraction by transition.animateFloat(
        initialValue = 0.08f,
        targetValue = 0.92f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "qr_scan_line_pos"
    )
    val accentColor = MaterialTheme.colorScheme.primary

    Canvas(
        modifier = modifier.graphicsLayer {
            compositingStrategy = CompositingStrategy.Offscreen
        }
    ) {
        val side = minOf(size.width, size.height) * 0.66f
        val left = (size.width - side) / 2f
        val top = (size.height - side) / 2f - side * 0.06f
        val cornerRad = 24.dp.toPx()

        // Dimmed surround
        drawRect(color = Color.Black.copy(alpha = 0.56f))

        // Cutout window
        drawRoundRect(
            color = Color.Transparent,
            topLeft = Offset(left, top),
            size = Size(side, side),
            cornerRadius = CornerRadius(cornerRad, cornerRad),
            blendMode = BlendMode.Clear
        )

        // Subtle frame outline
        drawRoundRect(
            color = Color.White.copy(alpha = 0.28f),
            topLeft = Offset(left, top),
            size = Size(side, side),
            cornerRadius = CornerRadius(cornerRad, cornerRad),
            style = Stroke(width = 1.dp.toPx())
        )

        // Corner brackets
        val bracketLen = 30.dp.toPx()
        val bracketStroke = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
        val right = left + side
        val bottom = top + side

        val cornersPath = Path().apply {
            // Top-left
            moveTo(left, top + bracketLen)
            lineTo(left, top + cornerRad)
            arcTo(Rect(left, top, left + cornerRad * 2, top + cornerRad * 2), 180f, 90f, false)
            lineTo(left + bracketLen, top)
            // Top-right
            moveTo(right - bracketLen, top)
            lineTo(right - cornerRad, top)
            arcTo(Rect(right - cornerRad * 2, top, right, top + cornerRad * 2), 270f, 90f, false)
            lineTo(right, top + bracketLen)
            // Bottom-right
            moveTo(right, bottom - bracketLen)
            lineTo(right, bottom - cornerRad)
            arcTo(Rect(right - cornerRad * 2, bottom - cornerRad * 2, right, bottom), 0f, 90f, false)
            lineTo(right - bracketLen, bottom)
            // Bottom-left
            moveTo(left + bracketLen, bottom)
            lineTo(left + cornerRad, bottom)
            arcTo(Rect(left, bottom - cornerRad * 2, left + cornerRad * 2, bottom), 90f, 90f, false)
            lineTo(left, bottom - bracketLen)
        }
        drawPath(path = cornersPath, color = Color.White, style = bracketStroke)

        if (isScanning) {
            val scanY = top + side * lineFraction
            val inset = 16.dp.toPx()
            drawLine(
                color = accentColor.copy(alpha = 0.85f),
                start = Offset(left + inset, scanY),
                end = Offset(right - inset, scanY),
                strokeWidth = 2.5.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
    }
}

private fun decodeQrFromImageProxy(reader: MultiFormatReader, imageProxy: ImageProxy): String? {
    return try {
        val plane = imageProxy.planes.firstOrNull() ?: return null
        val width = imageProxy.width
        val height = imageProxy.height
        val rowStride = plane.rowStride
        val pixelStride = plane.pixelStride
        val buffer = plane.buffer.duplicate()
        val yBytes = ByteArray(width * height)

        if (pixelStride == 1 && rowStride == width) {
            val count = minOf(buffer.remaining(), yBytes.size)
            buffer.get(yBytes, 0, count)
        } else {
            val row = ByteArray(rowStride)
            for (y in 0 until height) {
                val rowStart = y * rowStride
                if (rowStart >= buffer.limit()) break
                buffer.position(rowStart)
                val toRead = minOf(rowStride, buffer.remaining())
                buffer.get(row, 0, toRead)
                val dstOffset = y * width
                for (x in 0 until width) {
                    val srcIdx = x * pixelStride
                    if (srcIdx < toRead) {
                        yBytes[dstOffset + x] = row[srcIdx]
                    }
                }
            }
        }

        val source = PlanarYUVLuminanceSource(yBytes, width, height, 0, 0, width, height, false)
        val bitmap = BinaryBitmap(HybridBinarizer(source))
        reader.decodeWithState(bitmap).text
    } catch (_: Throwable) {
        null
    } finally {
        reader.reset()
        imageProxy.close()
    }
}

private fun decodeQrFromImageUri(context: android.content.Context, uri: Uri): String? {
    return runCatching {
        val bitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
            val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
            BitmapFactory.decodeStream(stream, null, opts)
        } ?: return null

        val maxDim = 1280
        val scaled = if (bitmap.width > maxDim || bitmap.height > maxDim) {
            val scale = maxDim.toFloat() / maxOf(bitmap.width, bitmap.height)
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).toInt().coerceAtLeast(1),
                (bitmap.height * scale).toInt().coerceAtLeast(1),
                true
            ).also { bitmap.recycle() }
        } else {
            bitmap
        }

        val width = scaled.width
        val height = scaled.height
        val pixels = IntArray(width * height)
        scaled.getPixels(pixels, 0, width, 0, 0, width, height)
        scaled.recycle()

        val source = RGBLuminanceSource(width, height, pixels)
        val reader = MultiFormatReader().apply {
            setHints(
                EnumMap<DecodeHintType, Any>(DecodeHintType::class.java).apply {
                    put(DecodeHintType.POSSIBLE_FORMATS, listOf(BarcodeFormat.QR_CODE))
                    put(DecodeHintType.TRY_HARDER, true)
                }
            )
        }
        reader.decode(BinaryBitmap(HybridBinarizer(source))).text
    }.getOrNull()
}
