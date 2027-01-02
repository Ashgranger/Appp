package com.fevro.browser.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.speech.RecognizerIntent
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GppBad
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fevro.browser.data.DarkWebpageMode
import com.fevro.browser.data.DownloadStatus
import com.fevro.browser.data.ThemeMode
import com.fevro.browser.data.ImageLoadingPolicy
import com.fevro.browser.data.OmniboxPosition
import com.fevro.browser.data.SitePermissionEntity
import com.fevro.browser.data.StartPageWallpaper
import com.fevro.browser.data.ToolbarShortcutAction
import com.fevro.browser.engine.SwiftShieldEngine
import com.fevro.browser.localization.LocalAppStrings
import com.fevro.browser.ui.components.AutoScrollFloatingBar
import com.fevro.browser.ui.components.BrowserOmniboxBar
import com.fevro.browser.ui.components.ElementZapperBar
import com.fevro.browser.ui.components.EyeCareWarmthOverlay
import com.fevro.browser.ui.components.FirstLaunchPrivacyDialog
import com.fevro.browser.ui.components.IncognitoLockVeil
import com.fevro.browser.ui.components.NetworkStatusBanner
import com.fevro.browser.ui.components.OmniboxSearchOverlay
import com.fevro.browser.ui.components.PrivacyPolicyConfig
import com.fevro.browser.ui.components.PrivacyPolicyFullDialog
import com.fevro.browser.ui.components.QrShareDialog
import com.fevro.browser.ui.components.SplitScreenViewport
import com.fevro.browser.ui.components.TabGroupStripBar
import com.fevro.browser.ui.components.WebViewViewportWithRefreshAndProgress
import com.fevro.browser.ui.screens.AdBlockerScreen
import com.fevro.browser.ui.screens.CommandPaletteOverlay
import com.fevro.browser.ui.screens.CrashRecoveryDialog
import com.fevro.browser.ui.screens.CrashReportsScreen
import com.fevro.browser.ui.screens.CustomizationScreen
import com.fevro.browser.ui.screens.DevToolsOverlay
import com.fevro.browser.ui.screens.DownloadsScreen
import com.fevro.browser.ui.screens.EngineDiagnosticsInfo
import com.fevro.browser.ui.screens.LibraryAndDownloadsScreen
import com.fevro.browser.ui.screens.NewsFeedManagerScreen
import com.fevro.browser.ui.screens.OfflineBrowsingScreen
import com.fevro.browser.ui.screens.OnboardingScreen
import com.fevro.browser.ui.screens.PageMediaScreen
import com.fevro.browser.ui.screens.PasswordVaultScreen
import com.fevro.browser.ui.screens.QrScannerScreen
import com.fevro.browser.ui.screens.SiteNotesScreen
import com.fevro.browser.ui.screens.ReaderViewOverlay
import com.fevro.browser.ui.screens.ReadingListScreen
import com.fevro.browser.ui.screens.SettingsAndFiltersScreen
import com.fevro.browser.ui.screens.SiteTrackerInspectorScreen
import com.fevro.browser.ui.screens.StartPageView
import com.fevro.browser.ui.screens.StartPageWallpaperBackdrop
import com.fevro.browser.ui.screens.TabSwitcherScreen
import com.fevro.browser.ui.screens.UserScriptsScreen
import com.fevro.browser.ui.screens.ViewSourceOverlay
import com.fevro.browser.ui.sheets.AutofillFloatingBar
import com.fevro.browser.ui.sheets.BrowserToolsSheet
import com.fevro.browser.ui.sheets.FeedbackBottomSheet
import com.fevro.browser.ui.sheets.LinkContextMenuSheet
import com.fevro.browser.ui.sheets.SavePasswordPromptSheet
import com.fevro.browser.ui.sheets.SitePermissionPromptDialog
import com.fevro.browser.ui.sheets.SitePermissionsSheet
import com.fevro.browser.ui.sheets.SwiftShieldPanelSheet
import com.fevro.browser.ui.sheets.TabHistoryBottomSheet
import com.fevro.browser.ui.sheets.WebInteractionDialogHost
import com.fevro.browser.ui.theme.LocalIsDarkTheme
import com.fevro.browser.ui.theme.MonoCodeStyle
import com.fevro.browser.util.DefaultBrowserHelper
import com.fevro.browser.viewmodel.ActiveBottomSheet
import com.fevro.browser.viewmodel.ActiveOverlay
import com.fevro.browser.viewmodel.BrowserViewModel
import com.fevro.browser.viewmodel.CustomizationSection
import com.fevro.browser.viewmodel.LibraryTab
import com.fevro.browser.viewmodel.PendingFileChooserRequest
import com.fevro.browser.viewmodel.SettingsSection
import com.fevro.browser.viewmodel.SitePermissionKind
import com.fevro.browser.viewmodel.TabSession
import java.io.File
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserRootScreen(
    viewModel: BrowserViewModel,
    isInPictureInPictureMode: Boolean = false,
    onEnterPictureInPicture: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val fullscreenPair by viewModel.fullscreenCustomView.collectAsStateWithLifecycle()
    val activeTab = state.activeTab ?: return
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val clipboard = LocalClipboardManager.current
    val snackbarHostState = remember { SnackbarHostState() }
    var pendingRememberSitePermission by remember { mutableStateOf(false) }
    var showPrivacyPolicyDialog by remember { mutableStateOf(false) }

    DisposableEffect(context, viewModel) {
        val activity = context.findActivity()
        if (activity != null) {
            viewModel.attachActivity(activity)
        }
        onDispose {
            if (activity != null) {
                viewModel.detachActivity(activity)
            }
        }
    }

    val runtimePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grantResults ->
        val granted = grantResults.values.isNotEmpty() && grantResults.values.any { it }
        viewModel.resolvePendingSitePermission(
            allow = granted,
            rememberChoice = pendingRememberSitePermission
        )
    }

    val defaultBrowserLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.onDefaultBrowserRequestResult()
    }

    // Native Android Voice Search via RecognizerIntent (zero runtime mic permission required)
    var pendingVoiceSearchEngineId by remember { mutableStateOf<String?>(null) }
    val voiceSearchLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val engineId = pendingVoiceSearchEngineId
        pendingVoiceSearchEngineId = null
        if (result.resultCode == Activity.RESULT_OK) {
            val spokenText = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
            if (!spokenText.isNullOrBlank()) {
                viewModel.submitOmnibox(spokenText, engineId)
            }
        }
    }

    fun launchVoiceSearch(engineId: String? = null) {
        viewModel.recordOptionUsed("voice_search", "search_bar")
        pendingVoiceSearchEngineId = engineId
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_WEB_SEARCH)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to search")
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            val langTag = state.preferences.appLanguageTag
            if (langTag.isNotBlank() && langTag != "system") {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, langTag)
            }
        }
        val launched = runCatching { voiceSearchLauncher.launch(intent) }.isSuccess
        if (!launched) {
            pendingVoiceSearchEngineId = null
            viewModel.showMessage("Voice search isn't available on this device")
        }
    }

    LaunchedEffect(state.pendingVoiceSearchNonce) {
        if (state.pendingVoiceSearchNonce > 0L) {
            launchVoiceSearch()
        }
    }

    // Zero-permission Android Photo Picker, SAF File Chooser, & live Camera Capture for web <input type="file">
    var activeFileRequestId by remember { mutableStateOf<String?>(null) }
    var pendingCameraCaptureUri by remember { mutableStateOf<Uri?>(null) }
    var pendingCameraCaptureRequest by remember { mutableStateOf<PendingFileChooserRequest?>(null) }

    val singleVisualMediaLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val reqId = activeFileRequestId ?: state.pendingFileChooser?.id
        activeFileRequestId = null
        if (reqId != null) {
            viewModel.resolveFileChooser(reqId, uri?.let { arrayOf(it) })
        }
    }

    val multiVisualMediaLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        val reqId = activeFileRequestId ?: state.pendingFileChooser?.id
        activeFileRequestId = null
        if (reqId != null) {
            viewModel.resolveFileChooser(reqId, uris.takeIf { it.isNotEmpty() }?.toTypedArray())
        }
    }

    val singleDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val reqId = activeFileRequestId ?: state.pendingFileChooser?.id
        activeFileRequestId = null
        if (reqId != null) {
            viewModel.resolveFileChooser(reqId, uri?.let { arrayOf(it) })
        }
    }

    val multiDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        val reqId = activeFileRequestId ?: state.pendingFileChooser?.id
        activeFileRequestId = null
        if (reqId != null) {
            viewModel.resolveFileChooser(reqId, uris.takeIf { it.isNotEmpty() }?.toTypedArray())
        }
    }

    fun launchStandardFilePicker(request: PendingFileChooserRequest) {
        val normalizedTypes = request.acceptTypes
            .flatMap { it.split(",") }
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }

        val wantsImage = normalizedTypes.any { it.startsWith("image/") || it in setOf(".jpg", ".jpeg", ".png", ".webp", ".gif", ".heic") }
        val wantsVideo = normalizedTypes.any { it.startsWith("video/") || it in setOf(".mp4", ".mov", ".webm", ".mkv") }
        val hasNonMediaType = normalizedTypes.isEmpty() || normalizedTypes.any { t ->
            t == "*/*" || (!t.startsWith("image/") && !t.startsWith("video/") &&
                t !in setOf(".jpg", ".jpeg", ".png", ".webp", ".gif", ".heic", ".mp4", ".mov", ".webm", ".mkv"))
        }

        val launched = runCatching {
            if (!hasNonMediaType && (wantsImage || wantsVideo)) {
                val mediaType = when {
                    wantsImage && wantsVideo -> ActivityResultContracts.PickVisualMedia.ImageAndVideo
                    wantsVideo -> ActivityResultContracts.PickVisualMedia.VideoOnly
                    else -> ActivityResultContracts.PickVisualMedia.ImageOnly
                }
                val pickReq = PickVisualMediaRequest(mediaType)
                if (request.allowMultiple) {
                    multiVisualMediaLauncher.launch(pickReq)
                } else {
                    singleVisualMediaLauncher.launch(pickReq)
                }
            } else {
                val mimeTypes = normalizedTypes
                    .mapNotNull { token ->
                        when {
                            token.contains("/") -> token
                            token.startsWith(".") -> android.webkit.MimeTypeMap.getSingleton()
                                .getMimeTypeFromExtension(token.removePrefix("."))
                            else -> null
                        }
                    }
                    .distinct()
                    .ifEmpty { listOf("*/*") }
                    .toTypedArray()
                if (request.allowMultiple) {
                    multiDocumentLauncher.launch(mimeTypes)
                } else {
                    singleDocumentLauncher.launch(mimeTypes)
                }
            }
        }.isSuccess

        if (!launched) {
            activeFileRequestId = null
            viewModel.resolveFileChooser(request.id, null)
            viewModel.showMessage("No file picker available on this device")
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val reqId = activeFileRequestId ?: state.pendingFileChooser?.id
        val capturedUri = pendingCameraCaptureUri
        activeFileRequestId = null
        pendingCameraCaptureUri = null
        pendingCameraCaptureRequest = null
        if (reqId != null) {
            viewModel.resolveFileChooser(
                reqId,
                if (success && capturedUri != null) arrayOf(capturedUri) else null
            )
        }
    }

    fun launchCameraCapture(request: PendingFileChooserRequest): Boolean {
        return runCatching {
            val dir = File(context.cacheDir, "camera_captures").apply { mkdirs() }
            val imageFile = File(dir, "capture_${System.currentTimeMillis()}.jpg")
            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                imageFile
            )
            pendingCameraCaptureUri = contentUri
            takePictureLauncher.launch(contentUri)
        }.isSuccess
    }

    val cameraCapturePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val pendingReq = pendingCameraCaptureRequest
        pendingCameraCaptureRequest = null
        if (pendingReq != null) {
            if (granted) {
                if (!launchCameraCapture(pendingReq)) {
                    launchStandardFilePicker(pendingReq)
                }
            } else {
                // Gracefully degrade to the zero-permission Photo Picker / file chooser
                launchStandardFilePicker(pendingReq)
            }
        }
    }

    LaunchedEffect(state.pendingFileChooser?.id) {
        val request = state.pendingFileChooser ?: return@LaunchedEffect
        activeFileRequestId = request.id
        val normalizedTypes = request.acceptTypes
            .flatMap { it.split(",") }
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }

        val wantsVideoOnly = normalizedTypes.isNotEmpty() &&
            normalizedTypes.all { it.startsWith("video/") || it in setOf(".mp4", ".mov", ".webm", ".mkv") }
        val wantsImageOrAny = normalizedTypes.isEmpty() ||
            normalizedTypes.any { it == "*/*" || it.startsWith("image/") || it in setOf(".jpg", ".jpeg", ".png", ".webp", ".gif", ".heic") }

        if (request.isCaptureEnabled && wantsImageOrAny && !wantsVideoOnly) {
            val hasCamera = context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)
            if (hasCamera) {
                val cameraGranted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.CAMERA
                ) == PackageManager.PERMISSION_GRANTED
                if (cameraGranted) {
                    if (launchCameraCapture(request)) return@LaunchedEffect
                } else {
                    pendingCameraCaptureRequest = request
                    cameraCapturePermissionLauncher.launch(Manifest.permission.CAMERA)
                    return@LaunchedEffect
                }
            }
        }

        launchStandardFilePicker(request)
    }

    // Request POST_NOTIFICATIONS once on Android 13+ before first download, media session, or TTS playback; degrade cleanly if denied
    var askedNotificationPermission by remember { mutableStateOf(false) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { }

    val hasActiveDownload = remember(state.downloads) {
        state.downloads.any {
            it.downloadStatus == DownloadStatus.DOWNLOADING || it.downloadStatus == DownloadStatus.QUEUED
        }
    }
    val hasDownloadIntent = hasActiveDownload || state.pendingDownloadConfirmation != null

    LaunchedEffect(state.readerTtsState.isSpeaking, hasDownloadIntent) {
        if ((state.readerTtsState.isSpeaking || hasDownloadIntent) &&
            !askedNotificationPermission &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        ) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                askedNotificationPermission = true
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    fun requestSetDefaultBrowser() {
        val intent = DefaultBrowserHelper.createRequestDefaultBrowserIntent(context)
        val launched = runCatching {
            defaultBrowserLauncher.launch(intent)
        }.isSuccess
        if (!launched) {
            runCatching {
                defaultBrowserLauncher.launch(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
            }.onFailure {
                viewModel.showMessage("Open system Settings > Default apps to set Fevro as default")
            }
        }
    }

    val currentScreenName = when (state.activeOverlay) {
        ActiveOverlay.NONE -> if (activeTab.isStartPage) "start_page" else "web_browser"
        ActiveOverlay.OMNIBOX_SEARCH -> "omnibox_search"
        ActiveOverlay.TAB_SWITCHER -> "tab_switcher"
        ActiveOverlay.READER_VIEW -> "reader_view"
        ActiveOverlay.READING_LIST -> "reading_list"
        ActiveOverlay.VIEW_SOURCE -> "view_source"
        ActiveOverlay.DEV_TOOLS -> "dev_tools"
        ActiveOverlay.LIBRARY -> "library"
        ActiveOverlay.DOWNLOADS -> "downloads"
        ActiveOverlay.PASSWORDS -> "password_manager"
        ActiveOverlay.CUSTOMIZATION -> "customization"
        ActiveOverlay.SETTINGS -> "settings"
        ActiveOverlay.AD_BLOCKER -> "ad_blocker"
        ActiveOverlay.SITE_TRACKER_INSPECTOR -> "site_tracker_inspector"
        ActiveOverlay.CRASH_REPORTS -> "crash_reports"
        ActiveOverlay.NEWS_FEED_MANAGER -> "news_feed_manager"
        ActiveOverlay.USERSCRIPTS -> "userscripts"
        ActiveOverlay.PAGE_MEDIA -> "page_media"
        ActiveOverlay.COMMAND_PALETTE -> "command_palette"
        ActiveOverlay.SITE_NOTES -> "site_notes"
        ActiveOverlay.QR_SCANNER -> "qr_scanner"
        ActiveOverlay.PDF_VIEWER -> "pdf_viewer"
    }
    LaunchedEffect(currentScreenName) {
        viewModel.recordScreenView(currentScreenName)
    }

    // Snackbar with optional Undo closed tabs or Undo dismissed Most Visited action
    LaunchedEffect(state.snackbarMessage, state.canUndoClosedTabs, state.canUndoDismissedMostVisited) {
        val msg = state.snackbarMessage ?: return@LaunchedEffect
        val hasUndo = state.canUndoClosedTabs || state.canUndoDismissedMostVisited
        val result = snackbarHostState.showSnackbar(
            message = msg,
            actionLabel = if (hasUndo) "Undo" else null,
            duration = SnackbarDuration.Short
        )
        if (result == SnackbarResult.ActionPerformed) {
            when {
                state.canUndoClosedTabs -> viewModel.undoCloseTabs()
                state.canUndoDismissedMostVisited -> viewModel.undoDismissMostVisited()
                else -> viewModel.clearSnackbar()
            }
        } else {
            viewModel.clearSnackbar()
        }
    }

    // Predictive Back Handler hierarchy: Fullscreen -> Sheets -> Overlays -> Zapper -> Find -> WebView Back / Return to Parent Tab
    val shouldInterceptBack = fullscreenPair != null ||
        state.activeSheet != ActiveBottomSheet.NONE ||
        state.activeOverlay != ActiveOverlay.NONE ||
        state.elementZapper.isActive ||
        state.autoScroll.isActive ||
        state.findInPage.isActive ||
        !activeTab.isStartPage ||
        state.activeParentTab != null

    BackHandler(enabled = shouldInterceptBack) {
        when {
            fullscreenPair != null -> viewModel.dismissFullscreenVideo()
            state.activeSheet != ActiveBottomSheet.NONE -> viewModel.setBottomSheet(ActiveBottomSheet.NONE)
            state.activeOverlay != ActiveOverlay.NONE -> viewModel.setOverlay(ActiveOverlay.NONE)
            state.elementZapper.isActive -> viewModel.exitElementZapper()
            state.autoScroll.isActive -> viewModel.stopAutoScroll()
            state.findInPage.isActive -> viewModel.closeFindInPage()
            else -> viewModel.goBack()
        }
    }

    val isBottomBar = state.preferences.omniboxPosition == OmniboxPosition.BOTTOM
    val isSiteProtected = viewModel.shieldEngine.isSiteProtected(
        if (activeTab.isStartPage) null else activeTab.displayHost
    )
    val visibleTabCount = if (activeTab.isIncognito) {
        state.incognitoTabs.size
    } else {
        state.normalTabs.count { it.workspaceId == state.activeWorkspaceId }
    }

    // Smooth directional slide + fade for tab switching (skipped between Start Page tabs to prevent shaking)
    val tabTransitionProgress = remember { Animatable(1f) }
    var lastRenderedTabId by remember { mutableStateOf(activeTab.id) }
    var lastRenderedWasStartPage by remember { mutableStateOf(activeTab.isStartPage) }
    var activeTransitionDir by remember { mutableStateOf(0) }
    LaunchedEffect(activeTab.id) {
        if (lastRenderedTabId != activeTab.id) {
            val isStartToStart = lastRenderedWasStartPage && activeTab.isStartPage
            lastRenderedTabId = activeTab.id
            lastRenderedWasStartPage = activeTab.isStartPage
            if (isStartToStart) {
                activeTransitionDir = 0
                tabTransitionProgress.snapTo(1f)
            } else {
                activeTransitionDir = state.tabTransitionDirection
                tabTransitionProgress.snapTo(0f)
                tabTransitionProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing)
                )
            }
        } else {
            lastRenderedWasStartPage = activeTab.isStartPage
        }
    }

    fun shareUrl(url: String, title: String = "") {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, url)
            if (title.isNotBlank()) putExtra(Intent.EXTRA_SUBJECT, title)
        }
        runCatching {
            context.startActivity(Intent.createChooser(sendIntent, "Share via"))
        }
    }

    // Handle quick "Share" action triggered from WebView text selection floating toolbar
    LaunchedEffect(state.pendingShareText) {
        val shared = state.pendingShareText ?: return@LaunchedEffect
        shareUrl(shared)
        viewModel.consumePendingShareText()
    }

    val isDarkTheme = LocalIsDarkTheme.current
    val hasStartPageWallpaper = activeTab.isStartPage &&
        !activeTab.isIncognito &&
        state.preferences.startPageWallpaper != StartPageWallpaper.NONE

    val activeGroupTabs = remember(
        state.tabs,
        state.activeTabGroup?.id,
        activeTab.isIncognito,
        state.activeWorkspaceId
    ) {
        val groupId = state.activeTabGroup?.id ?: return@remember emptyList()
        state.tabs
            .filter {
                !it.isArchived &&
                    it.groupId == groupId &&
                    it.isIncognito == activeTab.isIncognito &&
                    (activeTab.isIncognito || it.workspaceId == state.activeWorkspaceId)
            }
            .sortedWith(compareByDescending<TabSession> { it.isPinned }.thenBy { it.orderIndex })
    }

    val omniboxBarContent: @Composable () -> Unit = {
        val showGroupStrip = state.isChromeVisible &&
            !state.findInPage.isActive &&
            !isInPictureInPictureMode &&
            state.activeOverlay == ActiveOverlay.NONE &&
            state.activeTabGroup != null &&
            activeGroupTabs.isNotEmpty()
        Column(modifier = Modifier.fillMaxWidth()) {
            if (isBottomBar) {
                TabGroupStripBar(
                    group = state.activeTabGroup,
                    groupTabs = activeGroupTabs,
                    activeTabId = activeTab.id,
                    visible = showGroupStrip,
                    showTopDivider = true,
                    onSelectTab = { viewModel.selectTab(it) },
                    onCloseTab = { viewModel.closeTab(it) },
                    onAddTabInGroup = {
                        viewModel.createNewTab(
                            isIncognito = activeTab.isIncognito,
                            groupId = state.activeTabGroup?.id
                        )
                    },
                    onOpenGroupInSwitcher = {
                        viewModel.openTabSwitcher(filterGroupId = state.activeTabGroup?.id)
                    }
                )
            }
            BrowserOmniboxBar(
                tab = activeTab,
                activeTabGroup = state.activeTabGroup,
                tabCount = visibleTabCount,
                position = state.preferences.omniboxPosition,
                isSiteProtected = isSiteProtected,
                visible = state.isChromeVisible,
                findInPage = state.findInPage,
                onOmniboxClick = { viewModel.openOmnibox() },
                onSiteInfoClick = { viewModel.openSitePermissionsSheet() },
                onShieldClick = { viewModel.setBottomSheet(ActiveBottomSheet.SHIELD_PANEL) },
                onReaderClick = { viewModel.openReaderView() },
                onBackClick = { viewModel.goBack() },
                onBackLongClick = { viewModel.openTabHistorySheet() },
                onForwardClick = { viewModel.goForward() },
                onVoiceSearch = { launchVoiceSearch() },
                onReloadOrStopClick = { viewModel.reloadOrStop() },
                onHomeClick = { viewModel.goHome() },
                onTabSwitcherClick = { viewModel.openTabSwitcher() },
                onTabSwitcherLongClick = { viewModel.createNewTab(isIncognito = activeTab.isIncognito) },
                onMenuClick = { viewModel.setBottomSheet(ActiveBottomSheet.TOOLS_MENU) },
                onFindQueryChange = { viewModel.updateFindInPageQuery(it) },
                onFindNext = { viewModel.findNextMatch(it) },
                onCloseFind = { viewModel.closeFindInPage() },
                onSwitchMode = { incognito -> viewModel.switchBrowsingMode(incognito) },
                onSwipeSwitchTab = { dir -> viewModel.swipeSwitchTab(dir) },
                swipeTabsEnabled = state.preferences.swipeTabsEnabled,
                swipeUpUrlBarForTabs = state.preferences.swipeUpUrlBarForTabs,
                quickAction1 = state.preferences.toolbarQuickAction1,
                quickAction2 = state.preferences.toolbarQuickAction2,
                onQuickActionClick = { action ->
                    if (action != ToolbarShortcutAction.NONE && action != ToolbarShortcutAction.INCOGNITO) {
                        viewModel.recordOptionUsed(action.name.lowercase(), "toolbar")
                    }
                    when (action) {
                        ToolbarShortcutAction.BOOKMARKS -> viewModel.openLibrary(LibraryTab.BOOKMARKS)
                        ToolbarShortcutAction.HISTORY -> viewModel.openLibrary(LibraryTab.HISTORY)
                        ToolbarShortcutAction.DOWNLOADS -> viewModel.openDownloads()
                        ToolbarShortcutAction.READING_LIST -> viewModel.openReadingList()
                        ToolbarShortcutAction.NEW_TAB -> viewModel.createNewTab(isIncognito = activeTab.isIncognito)
                        ToolbarShortcutAction.READER_MODE -> viewModel.openReaderView()
                        ToolbarShortcutAction.SHARE -> {
                            if (activeTab.url.isNotBlank()) shareUrl(activeTab.url, activeTab.title)
                        }
                        ToolbarShortcutAction.TRANSLATE -> viewModel.translateActivePage()
                        ToolbarShortcutAction.BURN_SESSION -> viewModel.burnSessionData()
                        ToolbarShortcutAction.HOME -> viewModel.goHome()
                        ToolbarShortcutAction.BOOKMARK -> viewModel.toggleBookmarkActiveTab(pinToSpeedDial = false)
                        ToolbarShortcutAction.FIND_IN_PAGE -> viewModel.openFindInPage()
                        ToolbarShortcutAction.INCOGNITO -> viewModel.createNewTab(isIncognito = true)
                        ToolbarShortcutAction.EYE_CARE -> viewModel.toggleEyeCareFilter()
                        ToolbarShortcutAction.DEV_TOOLS -> viewModel.openDevTools()
                        ToolbarShortcutAction.QR_SHARE -> viewModel.openQrShareForActiveTab()
                        ToolbarShortcutAction.SCREENSHOT -> viewModel.captureAndShareActivePageSnapshot(context)
                        ToolbarShortcutAction.ELEMENT_ZAPPER -> viewModel.startElementZapperForActiveTab()
                        ToolbarShortcutAction.PAGE_MEDIA -> viewModel.openPageMediaExtractor()
                        ToolbarShortcutAction.SAVE_ARCHIVE -> viewModel.saveActivePageWebArchive()
                        ToolbarShortcutAction.COMMAND_PALETTE -> viewModel.openCommandPalette()
                        ToolbarShortcutAction.SPLIT_SCREEN -> viewModel.toggleSplitScreen()
                        ToolbarShortcutAction.SITE_NOTES -> viewModel.openSiteNotes()
                        ToolbarShortcutAction.AUTO_SCROLL -> viewModel.toggleAutoScroll()
                        ToolbarShortcutAction.NONE -> Unit
                    }
                },
                activeSearchEngine = state.activeSearchEngine,
                searchEngines = state.searchEngines,
                onSelectSearchEngine = { engineId ->
                    val name = (state.searchEngines + com.fevro.browser.viewmodel.QuickSwitchSearchEngines.FALLBACK_ENGINES)
                        .firstOrNull { it.id == engineId }?.name ?: engineId
                    viewModel.selectDefaultSearchEngine(engineId)
                    viewModel.showMessage("Search engine: $name")
                },
                isTransparentBackground = hasStartPageWallpaper && !state.findInPage.isActive
            )
            if (!isBottomBar) {
                TabGroupStripBar(
                    group = state.activeTabGroup,
                    groupTabs = activeGroupTabs,
                    activeTabId = activeTab.id,
                    visible = showGroupStrip,
                    showTopDivider = false,
                    onSelectTab = { viewModel.selectTab(it) },
                    onCloseTab = { viewModel.closeTab(it) },
                    onAddTabInGroup = {
                        viewModel.createNewTab(
                            isIncognito = activeTab.isIncognito,
                            groupId = state.activeTabGroup?.id
                        )
                    },
                    onOpenGroupInSwitcher = {
                        viewModel.openTabSwitcher(filterGroupId = state.activeTabGroup?.id)
                    }
                )
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (hasStartPageWallpaper) {
            StartPageWallpaperBackdrop(
                wallpaper = state.preferences.startPageWallpaper,
                customUri = state.preferences.customWallpaperUri,
                dimAlpha = (state.preferences.wallpaperDimAmount / 100f).coerceIn(0f, 0.85f),
                blurRadiusDp = state.preferences.wallpaperBlurAmount,
                isDarkTheme = isDarkTheme,
                modifier = Modifier.fillMaxSize()
            )
        }
        Scaffold(
            containerColor = if (hasStartPageWallpaper) Color.Transparent else MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = {
                if (!isInPictureInPictureMode) {
                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier.navigationBarsPadding()
                    )
                }
            },
            topBar = {
                if (!isInPictureInPictureMode) {
                    if (!isBottomBar) {
                        omniboxBarContent()
                    } else {
                        val isStaticTopScreen = activeTab.hasError || state.splitScreen.isActive
                        val showTopStatusStrip = state.activeOverlay == ActiveOverlay.NONE &&
                            (isStaticTopScreen || state.isViewportAtTop)
                        val topStripColor = when {
                            activeTab.isIncognito -> MaterialTheme.colorScheme.background
                            state.preferences.themeMode == ThemeMode.AMOLED -> MaterialTheme.colorScheme.background
                            isDarkTheme -> MaterialTheme.colorScheme.background
                            else -> MaterialTheme.colorScheme.surface
                        }
                        AnimatedVisibility(
                            visible = showTopStatusStrip,
                            enter = expandVertically(tween(180, easing = FastOutSlowInEasing)) + fadeIn(tween(140)),
                            exit = shrinkVertically(tween(160, easing = FastOutSlowInEasing)) + fadeOut(tween(110))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .windowInsetsTopHeight(WindowInsets.statusBars)
                                    .background(topStripColor)
                                    .testTag("theme_top_status_strip")
                            ) {
                                if (!isDarkTheme && !activeTab.isStartPage) {
                                    HorizontalDivider(
                                        thickness = 0.5.dp,
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f),
                                        modifier = Modifier.align(Alignment.BottomCenter)
                                    )
                                }
                            }
                        }
                    }
                }
            },
            bottomBar = {
                if (isBottomBar && !isInPictureInPictureMode) omniboxBarContent()
            }
        ) { innerPadding ->
            val topStripActive = !isInPictureInPictureMode &&
                isBottomBar &&
                state.activeOverlay == ActiveOverlay.NONE &&
                (activeTab.hasError || state.splitScreen.isActive || state.isViewportAtTop)
            val topSafeInset = !isInPictureInPictureMode &&
                !topStripActive &&
                (isBottomBar || (!state.isChromeVisible && !state.findInPage.isActive))
            val bottomSafeInset = !isInPictureInPictureMode && !isBottomBar && activeTab.isStartPage
            val showAutofillBar = !isInPictureInPictureMode &&
                state.activeOverlay == ActiveOverlay.NONE &&
                !activeTab.isStartPage &&
                !activeTab.isIncognito &&
                !activeTab.hasError &&
                state.preferences.passwordManagerEnabled &&
                state.autofillMatchesForActiveTab.isNotEmpty() &&
                state.autofillBannerDismissedForHost != activeTab.displayHost

            LaunchedEffect(activeTab.id, showAutofillBar, state.autofillMatchesForActiveTab) {
                if (showAutofillBar) {
                    delay(4_500L)
                    viewModel.dismissAutofillBanner()
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .then(if (topSafeInset && activeTab.hasError) Modifier.statusBarsPadding() else Modifier)
                    .then(if (bottomSafeInset) Modifier.navigationBarsPadding() else Modifier)
            ) {
                val slidePx = with(LocalDensity.current) { 28.dp.toPx() }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val p = tabTransitionProgress.value
                            if (p < 0.999f) {
                                alpha = 0.65f + 0.35f * p
                                translationX = activeTransitionDir * (1f - p) * slidePx
                            }
                        }
                ) {
                    val splitPrimary = if (state.splitScreen.isActive) {
                        state.tabs.firstOrNull { it.id == state.splitScreen.primaryTabId }
                    } else null
                    val splitSecondary = if (state.splitScreen.isActive) {
                        state.tabs.firstOrNull { it.id == state.splitScreen.secondaryTabId }
                    } else null

                    when {
                        state.splitScreen.isActive && splitPrimary != null && splitSecondary != null && !isInPictureInPictureMode -> {
                            SplitScreenViewport(
                                primaryTab = splitPrimary,
                                secondaryTab = splitSecondary,
                                activeTabId = state.activeTabId,
                                splitRatio = state.splitScreen.splitRatio,
                                availableTabs = state.tabs,
                                getWebView = { tab -> viewModel.getWebViewForTab(tab) },
                                onSplitRatioChange = { viewModel.updateSplitRatio(it) },
                                onFocusTab = { viewModel.focusSplitPaneTab(it) },
                                onSwapPanes = { viewModel.swapSplitPanes() },
                                onPickSecondaryTab = { viewModel.pickSecondarySplitTab(it) },
                                onOpenNewSecondaryTab = { viewModel.openNewSecondarySplitTab() },
                                onNavigateTabBack = { viewModel.goBackInTab(it) },
                                onReloadTab = { viewModel.reloadTab(it) },
                                onOpenOmniboxForTab = { tabId ->
                                    viewModel.focusSplitPaneTab(tabId)
                                    viewModel.openOmnibox()
                                },
                                onCloseSplit = { viewModel.exitSplitScreen() },
                                modifier = Modifier
                                    .fillMaxSize()
                                    .then(if (topSafeInset) Modifier.statusBarsPadding() else Modifier)
                            )
                        }
                        activeTab.isStartPage -> {
                            StartPageView(
                                isIncognito = activeTab.isIncognito,
                                preferences = state.preferences,
                                activeSearchEngineName = state.activeSearchEngine.name,
                                activeSearchEngine = state.activeSearchEngine,
                                searchEngines = state.searchEngines,
                                onSelectSearchEngine = { engineId ->
                                    val name = (state.searchEngines + com.fevro.browser.viewmodel.QuickSwitchSearchEngines.FALLBACK_ENGINES)
                                        .firstOrNull { it.id == engineId }?.name ?: engineId
                                    viewModel.selectDefaultSearchEngine(engineId)
                                    viewModel.showMessage("Search engine: $name")
                                },
                                mostVisitedSites = state.mostVisitedSites,
                                speedDials = state.speedDials,
                                selectedNewsCategory = state.selectedNewsCategory,
                                enabledNewsCategories = state.enabledNewsCategories,
                                newsArticles = state.newsArticles,
                                isLoadingNews = state.isLoadingNews,
                                newsError = state.newsError,
                                onOpenOmnibox = { viewModel.openOmnibox() },
                                onOpenQrScanner = { viewModel.setOverlay(ActiveOverlay.QR_SCANNER) },
                                onVoiceSearch = { launchVoiceSearch() },
                                onNavigateUrl = { viewModel.navigateActiveTab(it) },
                                onOpenInNewTab = { url, incognito ->
                                    val openInBg = state.preferences.openLinksInBackground
                                    viewModel.createNewTab(
                                        url = url,
                                        isIncognito = incognito,
                                        switchToTab = !openInBg,
                                        parentTabId = activeTab.id
                                    )
                                    if (openInBg) {
                                        viewModel.showMessage("Opened in background tab")
                                    }
                                },
                                onSwitchMode = { incognito -> viewModel.switchBrowsingMode(incognito) },
                                onBurnSession = { viewModel.burnSessionData() },
                                onPinMostVisited = { viewModel.pinMostVisitedSite(it) },
                                onDismissMostVisited = { viewModel.dismissMostVisitedHost(it) },
                                onRestoreDismissedMostVisited = { viewModel.restoreAllDismissedMostVisited() },
                                onAddSpeedDial = { title, url ->
                                    viewModel.saveCustomBookmark(title, url, "Speed Dial", isSpeedDial = true)
                                },
                                onUpdateSpeedDial = { bookmark, title, url ->
                                    viewModel.updateSpeedDial(bookmark, title, url)
                                },
                                onDeleteSpeedDial = { viewModel.deleteBookmark(it) },
                                onSelectNewsCategory = { viewModel.selectNewsCategory(it) },
                                onRefreshNews = { viewModel.refreshNewsFeed(forceRefresh = true) },
                                onToggleShowNews = { show ->
                                    viewModel.updatePreferences { it.copy(startPageShowNews = show) }
                                    if (!show) {
                                        viewModel.showMessage("News feed turned off (re-enable in Customization)")
                                    }
                                },
                                onOpenNewsFeedManager = { viewModel.openNewsFeedManager() },
                                onMuteNewsSource = { viewModel.muteNewsSource(it) },
                                isDefaultBrowser = state.isDefaultBrowser,
                                showDelayedDefaultBrowserPrompt = state.shouldShowDelayedDefaultBrowserPrompt,
                                onRequestSetDefaultBrowser = { requestSetDefaultBrowser() },
                                onDismissDefaultBrowserPrompt = { viewModel.dismissDefaultBrowserPrompt() },
                                onAutoDismissDefaultBrowserPrompt = { viewModel.autoDismissDefaultBrowserBannerForSession() },
                                onDefaultBrowserPromptShown = { viewModel.recordDefaultBrowserBannerShown() },
                                consumedClipboardUrls = state.consumedClipboardUrls,
                                onConsumeClipboardUrl = { viewModel.markClipboardUrlConsumed(it) },
                                onOpenCustomization = { viewModel.openCustomization(CustomizationSection.START_PAGE) },
                                onOpenSettings = { viewModel.openSettings(SettingsSection.GENERAL) },
                                isOnline = state.isOnline,
                                onOpenNetworkSettings = { openDeviceNetworkSettings(context) },
                                applyTopStatusBarPadding = false,
                                showTopModeBar = isBottomBar,
                                renderWallpaperBackdrop = false,
                                onScrollPositionChanged = { idx, offset ->
                                    viewModel.onStartPageScrollChanged(idx, offset)
                                }
                            )
                        }
                        activeTab.hasError && activeTab.isSafeBrowsingWarning -> {
                            SafeBrowsingWarningScreen(
                                threatBadge = activeTab.safeBrowsingThreatBadge.ifBlank { "Crypto & Scam Shield" },
                                title = activeTab.securityBlockTitle.ifBlank { "This contract or site is flagged" },
                                description = activeTab.errorDescription,
                                targetUrl = activeTab.safeBrowsingUrl.ifBlank { activeTab.url },
                                isCryptoOrScam = activeTab.isCryptoOrScamWarning,
                                flaggedReason = activeTab.safeBrowsingFlaggedReason,
                                onBackToSafety = { viewModel.safeBrowsingBackToSafety() },
                                onProceedAnyway = { viewModel.safeBrowsingProceedAnyway() }
                            )
                        }
                        activeTab.hasError && activeTab.isOfflineError && !activeTab.isSecurityBlocked -> {
                            OfflineBrowsingScreen(
                                url = activeTab.url,
                                displayHost = activeTab.displayHost,
                                isOnline = state.isOnline,
                                transportLabel = state.networkTransportLabel,
                                readingList = state.readingList,
                                onRetry = { viewModel.retryOfflineActiveTab() },
                                onOpenNetworkSettings = { openDeviceNetworkSettings(context) },
                                onGoHome = { viewModel.goHome() },
                                onOpenReadingList = { viewModel.openReadingList() },
                                onOpenOfflineArticle = { viewModel.openOfflineReadingListItem(it) },
                                onGameActiveChanged = { viewModel.setPlayingOfflineGame(it) },
                                modifier = Modifier.then(if (topSafeInset) Modifier.statusBarsPadding() else Modifier)
                            )
                        }
                        activeTab.hasError -> {
                            WebErrorCard(
                                url = activeTab.url,
                                description = activeTab.errorDescription,
                                isSecurityBlocked = activeTab.isSecurityBlocked,
                                securityTitle = activeTab.securityBlockTitle,
                                canFallbackToHttp = activeTab.canFallbackToHttp,
                                onOpenOverHttp = { viewModel.openActiveTabOverHttpFallback() },
                                onRetry = { viewModel.reloadOrStop() },
                                onGoHome = { viewModel.goHome() }
                            )
                        }
                        else -> {
                            val activeWebView = viewModel.getWebViewForTab(activeTab)
                            val isInteractiveWorkspace = remember(activeTab.displayHost, activeTab.url) {
                                com.fevro.browser.engine.HeavyWebAppEngine.isInteractiveWorkspaceOrChartApp(
                                    host = activeTab.displayHost,
                                    url = activeTab.url
                                )
                            }
                            WebViewViewportWithRefreshAndProgress(
                                webView = activeWebView,
                                isLoading = activeTab.isLoading,
                                loadProgress = activeTab.progress,
                                pullToRefreshEnabled = state.preferences.pullToRefreshEnabled && !isInteractiveWorkspace,
                                onRefresh = { viewModel.reloadActiveTab() },
                                swipeNavigateEnabled = state.preferences.swipeNavigateEnabled && !isInteractiveWorkspace,
                                onSwipeBack = { viewModel.goBack() },
                                onSwipeForward = { viewModel.goForward() },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }

                // Floating Graceful Connectivity Pill while browsing live pages or Start Page
                val isShowingFullOfflinePage = activeTab.hasError && activeTab.isOfflineError && !activeTab.isSecurityBlocked
                val showOfflineBanner = !isInPictureInPictureMode &&
                    state.activeOverlay == ActiveOverlay.NONE &&
                    !isShowingFullOfflinePage &&
                    !state.isOnline &&
                    !state.offlineBannerDismissed
                val showNetworkPill = showOfflineBanner || (
                    !isInPictureInPictureMode &&
                        state.activeOverlay == ActiveOverlay.NONE &&
                        !isShowingFullOfflinePage &&
                        state.showReconnectedBanner
                    )

                // Auto-dismiss the floating "No internet" banner after 4 seconds so it never blocks browsing
                LaunchedEffect(showOfflineBanner) {
                    if (showOfflineBanner) {
                        kotlinx.coroutines.delay(4_000L)
                        viewModel.dismissOfflineBanner()
                    }
                }

                NetworkStatusBanner(
                    visible = showNetworkPill,
                    isOnline = state.isOnline,
                    transportLabel = state.networkTransportLabel,
                    savedReadingCount = state.readingList.size,
                    slideFromTop = true,
                    onOpenNetworkSettings = { openDeviceNetworkSettings(context) },
                    onOpenReadingList = { viewModel.openReadingList() },
                    onDismiss = { viewModel.dismissOfflineBanner() },
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .then(if (topSafeInset && !activeTab.hasError) Modifier.statusBarsPadding() else Modifier)
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                )

                // Floating PiP + Background Audio Quick Pill when video or media is playing
                // Auto-dismisses after 4 seconds so it never lingers over videos.
                val showMediaQuickPill = !isInPictureInPictureMode &&
                    state.activeOverlay == ActiveOverlay.NONE &&
                    !activeTab.isStartPage &&
                    !activeTab.hasError &&
                    state.activeMediaTabId == activeTab.id &&
                    (state.isWebMediaPlaying || state.isWebVideoPlaying) &&
                    state.dismissedMediaPillTabId != activeTab.id &&
                    !showAutofillBar

                LaunchedEffect(showMediaQuickPill, activeTab.id) {
                    if (showMediaQuickPill) {
                        kotlinx.coroutines.delay(4_000L)
                        viewModel.dismissMediaPillForActiveTab()
                    }
                }

                AnimatedVisibility(
                    visible = showMediaQuickPill,
                    enter = slideInVertically(tween(180, easing = FastOutSlowInEasing)) { it / 2 } + fadeIn(tween(160)),
                    exit = slideOutVertically(tween(140)) { it / 2 } + fadeOut(tween(120)),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .then(if (!isBottomBar) Modifier.navigationBarsPadding() else Modifier)
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        shadowElevation = 6.dp,
                        modifier = Modifier.testTag("media_quick_control_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (state.isWebVideoPlaying) {
                                Surface(
                                    onClick = onEnterPictureInPicture,
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier.testTag("media_pill_pip_button")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.PictureInPictureAlt,
                                            contentDescription = "Enter Picture-in-Picture",
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = "PiP",
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                }
                            }
                            Surface(
                                onClick = { viewModel.toggleBackgroundAudio() },
                                shape = RoundedCornerShape(50),
                                color = if (state.preferences.backgroundAudioEnabled) {
                                    MaterialTheme.colorScheme.secondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                },
                                modifier = Modifier.testTag("media_pill_bg_audio_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Headphones,
                                        contentDescription = "Toggle background audio",
                                        tint = if (state.preferences.backgroundAudioEnabled) {
                                            MaterialTheme.colorScheme.onSecondaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = if (state.preferences.backgroundAudioEnabled) "Bg On" else "Bg Off",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (state.preferences.backgroundAudioEnabled) {
                                            MaterialTheme.colorScheme.onSecondaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                            }
                            IconButton(
                                onClick = { viewModel.seekActiveWebMedia(-10) },
                                modifier = Modifier
                                    .size(30.dp)
                                    .testTag("media_pill_rewind_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Replay10,
                                    contentDescription = "Rewind 10 seconds",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Surface(
                                onClick = { viewModel.cycleActiveMediaPlaybackRate() },
                                shape = RoundedCornerShape(50),
                                color = if (activeTab.mediaPlaybackRate != 1.0f) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                },
                                modifier = Modifier.testTag("media_pill_speed_button")
                            ) {
                                Text(
                                    text = com.fevro.browser.engine.ElementZapperScripts.formatSpeedLabel(activeTab.mediaPlaybackRate),
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = if (activeTab.mediaPlaybackRate != 1.0f) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                )
                            }
                            IconButton(
                                onClick = { viewModel.seekActiveWebMedia(10) },
                                modifier = Modifier
                                    .size(30.dp)
                                    .testTag("media_pill_forward_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Forward10,
                                    contentDescription = "Forward 10 seconds",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = { viewModel.dismissMediaPillForActiveTab() },
                                modifier = Modifier
                                    .size(30.dp)
                                    .testTag("media_pill_dismiss_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Hide media controls",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                // Floating Password Auto-Fill Pill when saved logins match the current HTTPS site
                AutofillFloatingBar(
                    visible = showAutofillBar,
                    matches = state.autofillMatchesForActiveTab,
                    onAutofill = { cred -> viewModel.autofillActiveTab(cred) },
                    onDismiss = { viewModel.dismissAutofillBanner() },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .then(if (!isBottomBar) Modifier.navigationBarsPadding() else Modifier)
                        .padding(bottom = 8.dp)
                )

                // Optional floating Quick-Scroll Top/Bottom edge buttons
                AnimatedVisibility(
                    visible = state.preferences.quickScrollButtonsEnabled &&
                        !isInPictureInPictureMode &&
                        !activeTab.isStartPage &&
                        !activeTab.hasError &&
                        state.activeOverlay == ActiveOverlay.NONE,
                    enter = fadeIn(tween(150)),
                    exit = fadeOut(tween(120)),
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.84f),
                        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
                        shadowElevation = 3.dp
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.padding(vertical = 4.dp, horizontal = 2.dp)
                        ) {
                            IconButton(
                                onClick = { viewModel.scrollActivePageToEdge(toBottom = false) },
                                modifier = Modifier
                                    .size(40.dp)
                                    .testTag("quick_scroll_top_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowUp,
                                    contentDescription = "Scroll to top",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            IconButton(
                                onClick = { viewModel.scrollActivePageToEdge(toBottom = true) },
                                modifier = Modifier
                                    .size(40.dp)
                                    .testTag("quick_scroll_bottom_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = "Scroll to bottom",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }

                // Interactive Element Zapper floating bar
                AnimatedVisibility(
                    visible = state.elementZapper.isActive &&
                        state.elementZapper.tabId == activeTab.id &&
                        !isInPictureInPictureMode &&
                        state.activeOverlay == ActiveOverlay.NONE,
                    enter = fadeIn(tween(140)),
                    exit = fadeOut(tween(110)),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .then(if (!isBottomBar) Modifier.navigationBarsPadding() else Modifier)
                        .padding(horizontal = 12.dp, vertical = 12.dp)
                ) {
                    ElementZapperBar(
                        selectedSelector = state.elementZapper.selectedSelector,
                        matchCount = state.elementZapper.matchCount,
                        hiddenCount = state.elementZapper.hiddenCount,
                        onSelectParent = { viewModel.zapperSelectParent() },
                        onHideOnce = { viewModel.zapperHideSelected() },
                        onBlockPermanently = { viewModel.zapperBlockSelectedPermanently() },
                        onUndo = { viewModel.zapperUndoHide() },
                        onDone = { viewModel.exitElementZapper() }
                    )
                }

                // Hands-Free Auto-Scroll floating pill
                AnimatedVisibility(
                    visible = state.autoScroll.isActive &&
                        state.autoScroll.tabId == activeTab.id &&
                        !state.elementZapper.isActive &&
                        !isInPictureInPictureMode &&
                        state.activeOverlay == ActiveOverlay.NONE,
                    enter = fadeIn(tween(140)),
                    exit = fadeOut(tween(110)),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .then(if (!isBottomBar) Modifier.navigationBarsPadding() else Modifier)
                        .padding(horizontal = 12.dp, vertical = 14.dp)
                ) {
                    AutoScrollFloatingBar(
                        state = state.autoScroll,
                        onTogglePause = { viewModel.toggleAutoScrollPause() },
                        onSlower = { viewModel.autoScrollSlower() },
                        onFaster = { viewModel.autoScrollFaster() },
                        onToggleDirection = { viewModel.toggleAutoScrollDirection() },
                        onStop = { viewModel.stopAutoScroll() }
                    )
                }

                // Incognito Biometric Lock veil over live private tab
                if (activeTab.isIncognito && state.isIncognitoLocked && state.activeOverlay == ActiveOverlay.NONE) {
                    IncognitoLockVeil(
                        privateTabCount = state.tabs.count { it.isIncognito && !it.isArchived },
                        onUnlocked = { viewModel.unlockIncognitoSession() },
                        onClosePrivateTabs = { viewModel.closeAllIncognitoTabsFromLock() },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        // Smooth, consistent transition for full-screen overlays
        AnimatedContent(
            targetState = state.activeOverlay,
            transitionSpec = {
                (fadeIn(tween(180, easing = FastOutSlowInEasing)) +
                    slideInVertically(tween(180, easing = FastOutSlowInEasing)) { it / 24 })
                    .togetherWith(fadeOut(tween(130, easing = FastOutSlowInEasing)))
            },
            label = "overlay_transition"
        ) { overlay ->
            when (overlay) {
            ActiveOverlay.OMNIBOX_SEARCH -> {
                OmniboxSearchOverlay(
                    query = state.omniboxQuery,
                    suggestions = state.omniboxSuggestions,
                    inlineCompletion = state.omniboxInlineCompletion,
                    isLoadingRemoteSuggestions = state.isLoadingRemoteSuggestions,
                    liveSuggestionsEnabled = state.preferences.searchSuggestionsEnabled,
                    searchBangsEnabled = state.preferences.searchBangsEnabled,
                    instantAnswer = state.omniboxInstantAnswer,
                    matchingOpenTabs = state.matchingOpenTabs,
                    searchEngines = state.searchEngines,
                    activeSearchEngine = state.activeSearchEngine,
                    isBottomBar = isBottomBar,
                    isIncognito = activeTab.isIncognito,
                    mostSearchedQueries = state.mostSearchedQueries,
                    consumedClipboardUrls = state.consumedClipboardUrls,
                    onConsumeClipboardUrl = { viewModel.markClipboardUrlConsumed(it) },
                    currentPageTitle = if (!activeTab.isStartPage) activeTab.title else "",
                    currentPageUrl = if (!activeTab.isStartPage && activeTab.url.startsWith("http", ignoreCase = true)) activeTab.url else "",
                    onCopyCurrentUrl = { urlToCopy ->
                        clipboard.setText(AnnotatedString(urlToCopy))
                        viewModel.markClipboardUrlConsumed(urlToCopy)
                        viewModel.recordOptionUsed("copy_url", "omnibox")
                        viewModel.showMessage("Link copied")
                    },
                    onShareCurrentUrl = { urlToShare ->
                        viewModel.recordOptionUsed("share_url", "omnibox")
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, urlToShare)
                            if (activeTab.title.isNotBlank()) {
                                putExtra(Intent.EXTRA_SUBJECT, activeTab.title)
                            }
                        }
                        runCatching {
                            context.startActivity(Intent.createChooser(shareIntent, "Share link"))
                        }
                    },
                    onQueryChange = { text, engineId -> viewModel.onOmniboxQueryChange(text, engineId) },
                    onSubmit = { text, engineId -> viewModel.submitOmnibox(text, engineId) },
                    onSuggestionClick = { viewModel.navigateActiveTab(it) },
                    onSwitchToOpenTab = { viewModel.selectTab(it) },
                    onCopyInstantAnswer = { ans -> viewModel.showMessage("Copied $ans") },
                    onDeleteMostSearched = { viewModel.deleteMostSearchedQuery(it) },
                    onClearMostSearched = { viewModel.clearMostSearchedQueries() },
                    onVoiceSearch = { engineId -> launchVoiceSearch(engineId) },
                    onSelectSearchEngine = { engineId ->
                        viewModel.selectDefaultSearchEngine(engineId)
                    },
                    onDismiss = { viewModel.setOverlay(ActiveOverlay.NONE) }
                )
            }
            ActiveOverlay.TAB_SWITCHER -> {
                TabSwitcherScreen(
                    tabs = state.tabs,
                    archivedTabs = state.archivedTabs,
                    tabGroups = state.tabGroups,
                    activeTabId = state.activeTabId,
                    isIncognitoSegment = state.tabSwitcherIncognitoSegment,
                    searchQuery = state.tabSearchQuery,
                    canUndoClosedTabs = state.canUndoClosedTabs,
                    activeGroupFilterId = state.activeTabGroupFilterId,
                    layoutMode = state.effectiveTabLayout,
                    isMultiSelectMode = state.isTabMultiSelectMode,
                    selectedTabIds = state.selectedTabIds,
                    confirmCloseAllTabs = state.preferences.confirmCloseAllTabs,
                    onSegmentChange = { viewModel.setTabSwitcherSegment(it) },
                    onSearchQueryChange = { viewModel.setTabSearchQuery(it) },
                    onUndoCloseTab = { viewModel.undoCloseTabs() },
                    onFilterGroupChange = { viewModel.setTabGroupFilter(it) },
                    onToggleLayoutMode = { viewModel.toggleTabLayoutMode() },
                    onSelectTab = { viewModel.selectTab(it) },
                    onCloseTab = { viewModel.closeTab(it) },
                    onCreateNewTab = { incognito, groupId ->
                        viewModel.createNewTab(isIncognito = incognito, groupId = groupId)
                    },
                    onReorderTab = { fromId, toId -> viewModel.reorderTab(fromId, toId) },
                    onToggleMultiSelect = { viewModel.setTabMultiSelectMode(it) },
                    onToggleTabSelected = { viewModel.toggleTabSelected(it) },
                    onSelectAll = { viewModel.selectAllTabsInCurrentSegment() },
                    onCloseSelected = { viewModel.closeSelectedTabs() },
                    onCloseOthers = { viewModel.closeOtherTabsInSegment() },
                    onCloseAll = { viewModel.closeAllTabsInSegment() },
                    onCloseDuplicates = { incognito -> viewModel.closeDuplicateTabs(incognito) },
                    onRestoreArchivedTab = { viewModel.restoreArchivedTab(it) },
                    onRestoreAllArchivedTabs = { viewModel.restoreAllArchivedTabs() },
                    onCloseArchivedTab = { viewModel.closeArchivedTab(it) },
                    onCloseAllArchivedTabs = { viewModel.closeAllArchivedTabs() },
                    onCreateGroup = { name, color, ids, incognito ->
                        viewModel.createTabGroup(name, color, ids, incognito)
                    },
                    onAutoGroupBySite = { incognito -> viewModel.autoGroupTabsBySite(incognito) },
                    onAssignTabToGroup = { tabId, groupId -> viewModel.assignTabToGroup(tabId, groupId) },
                    onRenameRecolorGroup = { id, name, color -> viewModel.renameAndRecolorGroup(id, name, color) },
                    onToggleGroupCollapsed = { viewModel.toggleGroupCollapsed(it) },
                    onSetAllGroupsCollapsed = { incognito, collapsed ->
                        viewModel.setAllGroupsCollapsed(incognito, collapsed)
                    },
                    onUngroupCategory = { viewModel.ungroupCategory(it) },
                    onCloseGroup = { viewModel.closeTabGroup(it) },
                    onTogglePinTab = { viewModel.togglePinTab(it) },
                    onDuplicateTab = { viewModel.duplicateTab(it) },
                    onToggleMuteTab = { viewModel.toggleMuteTab(it) },
                    workspaces = state.workspaces,
                    activeWorkspaceId = state.activeWorkspaceId,
                    onSelectWorkspace = { viewModel.selectWorkspace(it, stayInTabSwitcher = true) },
                    onCreateWorkspace = { name, color, icon, autoSuspend, homeUrl ->
                        viewModel.createWorkspace(
                            name = name,
                            color = color,
                            icon = icon,
                            autoSuspendOnSwitch = autoSuspend,
                            defaultHomeUrl = homeUrl,
                            stayInTabSwitcher = true
                        )
                    },
                    onUpdateWorkspace = { id, name, color, icon, autoSuspend, homeUrl ->
                        viewModel.updateWorkspace(
                            workspaceId = id,
                            name = name,
                            color = color,
                            icon = icon,
                            autoSuspendOnSwitch = autoSuspend,
                            defaultHomeUrl = homeUrl
                        )
                    },
                    onDeleteWorkspace = { viewModel.deleteWorkspace(it) },
                    onMoveTabToWorkspace = { tabId, wsId -> viewModel.moveTabToWorkspace(tabId, wsId) },
                    onMoveTabsToWorkspace = { tabIds, wsId -> viewModel.moveTabsToWorkspace(tabIds, wsId) },
                    onMoveGroupToWorkspace = { groupId, wsId -> viewModel.moveGroupToWorkspace(groupId, wsId) },
                    activeWebViewPoolCount = state.activeWebViewPoolCount,
                    memorySaverEnabled = state.preferences.memorySaverEnabled,
                    tabSleepTimeout = state.preferences.tabSleepTimeout,
                    onMemorySaverConfigChange = { enabled, timeout ->
                        viewModel.setMemorySaverConfig(enabled, timeout)
                    },
                    onHibernateIdleTabs = { viewModel.hibernateBackgroundTabsNow() },
                    onSuspendOtherWorkspaces = { viewModel.suspendInactiveWorkspaces() },
                    onSuspendTab = { viewModel.suspendTab(it) },
                    onSuspendTabs = { viewModel.suspendTabs(it) },
                    onSuspendGroupTabs = { viewModel.suspendGroupTabs(it) },
                    onWakeTab = { viewModel.wakeTab(it) },
                    onWakeAllSuspendedTabs = { viewModel.wakeAllSuspendedTabs(it) },
                    isIncognitoLocked = state.isIncognitoLocked,
                    onUnlockIncognito = { viewModel.unlockIncognitoSession() },
                    onCloseAllIncognitoFromLock = { viewModel.closeAllIncognitoTabsFromLock() },
                    onDismiss = { viewModel.setOverlay(ActiveOverlay.NONE) }
                )
            }
            ActiveOverlay.READER_VIEW -> {
                val isArticleSavedOffline = state.readerArticle?.url?.let { artUrl ->
                    state.readingList.any { it.url == artUrl }
                } ?: false
                ReaderViewOverlay(
                    article = state.readerArticle,
                    isLoading = state.isExtractingReader,
                    isFromOfflineReadingList = state.activeReaderFromOffline,
                    isSavedInReadingList = isArticleSavedOffline,
                    ttsState = state.readerTtsState,
                    fontSizeSp = state.preferences.readerFontSizeSp,
                    paperTheme = state.preferences.readerPaperTheme,
                    fontChoice = state.preferences.readerFontChoice,
                    lineSpacing = state.preferences.readerLineSpacing,
                    bionicReadingEnabled = state.preferences.readerBionicReadingEnabled,
                    keepScreenOn = state.preferences.keepScreenOnInReader,
                    eyeCareFilterEnabled = state.preferences.eyeCareFilterEnabled,
                    onFontSizeChange = { size -> viewModel.updatePreferences { it.copy(readerFontSizeSp = size) } },
                    onPaperThemeChange = { theme -> viewModel.updatePreferences { it.copy(readerPaperTheme = theme) } },
                    onFontChoiceChange = { choice -> viewModel.updatePreferences { it.copy(readerFontChoice = choice) } },
                    onLineSpacingChange = { spacing -> viewModel.updatePreferences { it.copy(readerLineSpacing = spacing) } },
                    onBionicReadingChange = { enabled -> viewModel.updatePreferences { it.copy(readerBionicReadingEnabled = enabled) } },
                    onKeepScreenOnChange = { enabled -> viewModel.updatePreferences { it.copy(keepScreenOnInReader = enabled) } },
                    onEyeCareToggle = { viewModel.toggleEyeCareFilter() },
                    onSaveToReadingList = { viewModel.saveCurrentReaderArticleToReadingList() },
                    onToggleTtsBar = { viewModel.toggleReaderTtsBar() },
                    onTtsTogglePlayPause = { viewModel.ttsTogglePlayPause() },
                    onTtsSkipPrevious = { viewModel.ttsSkipPrevious() },
                    onTtsSkipNext = { viewModel.ttsSkipNext() },
                    onTtsCycleSpeed = { viewModel.ttsCycleSpeed() },
                    onTtsStop = { viewModel.ttsStop() },
                    onShareArticle = { title, url -> shareUrl(url, title) },
                    onCopiedArticle = { viewModel.showMessage("Copied clean article text") },
                    onClose = { viewModel.setOverlay(ActiveOverlay.NONE) }
                )
            }
            ActiveOverlay.READING_LIST -> {
                ReadingListScreen(
                    items = state.readingList,
                    webArchives = state.webArchives,
                    canSaveActivePage = !activeTab.isStartPage && !activeTab.hasError,
                    onSaveActivePage = { viewModel.saveActivePageToReadingList() },
                    onSaveWebArchive = { viewModel.saveActivePageWebArchive() },
                    onOpenOffline = { viewModel.openOfflineReadingListItem(it) },
                    onOpenWebArchive = { viewModel.openWebArchive(it) },
                    onShareWebArchive = { viewModel.shareWebArchive(context, it) },
                    onDeleteWebArchive = { viewModel.deleteWebArchive(it) },
                    onOpenLiveUrl = { url -> viewModel.navigateActiveTab(url) },
                    onToggleRead = { viewModel.toggleReadingListRead(it) },
                    onDeleteItem = { viewModel.deleteReadingListItem(it) },
                    onClearReadItems = { viewModel.clearReadReadingListItems() },
                    onClose = { viewModel.setOverlay(ActiveOverlay.NONE) }
                )
            }
            ActiveOverlay.VIEW_SOURCE -> {
                ViewSourceOverlay(
                    url = activeTab.url,
                    sourceCode = state.pageSourceCode,
                    isLoading = state.isExtractingSource,
                    onClose = { viewModel.setOverlay(ActiveOverlay.NONE) },
                    onCopied = { viewModel.showMessage("Copied HTML source") }
                )
            }
            ActiveOverlay.DEV_TOOLS -> {
                DevToolsOverlay(
                    url = activeTab.url,
                    consoleEntries = state.activeTabConsoleEntries,
                    networkEntries = state.activeTabNetworkEntries,
                    diagnostics = state.devPageDiagnostics,
                    isLoadingDiagnostics = state.isLoadingDevDiagnostics,
                    onEvaluateJs = { viewModel.evaluateDevToolsJs(it) },
                    onClearConsole = { viewModel.clearDevConsoleForActiveTab() },
                    onClearNetwork = { viewModel.clearDevNetworkForActiveTab() },
                    onBlockNetworkHost = { viewModel.blockNetworkHostFromDevTools(it) },
                    onSetLocalStorageItem = { k, v -> viewModel.setDevLocalStorageItem(k, v) },
                    onRemoveStorageItem = { area, k -> viewModel.removeDevStorageItem(area, k) },
                    onClearOriginWebStorage = { viewModel.clearDevOriginWebStorage() },
                    onRefreshDiagnostics = { viewModel.refreshDevPageDiagnostics() },
                    onOpenViewSource = { viewModel.openViewSource() },
                    onCopiedMessage = { viewModel.showMessage(it) },
                    onClose = { viewModel.setOverlay(ActiveOverlay.NONE) }
                )
            }
            ActiveOverlay.LIBRARY -> {
                LibraryAndDownloadsScreen(
                    activeTab = state.activeLibraryTab,
                    bookmarks = state.bookmarks,
                    history = state.history,
                    onTabChange = { viewModel.setLibraryTab(it) },
                    onOpenUrl = { viewModel.navigateActiveTab(it) },
                    onAddBookmark = { title, url, folder, dial ->
                        viewModel.saveCustomBookmark(title, url, folder, dial)
                    },
                    onToggleSpeedDial = { viewModel.toggleSpeedDialPin(it) },
                    onDeleteBookmark = { viewModel.deleteBookmark(it) },
                    onDeleteHistoryItem = { viewModel.deleteHistoryItem(it) },
                    onClearBrowsingData = { h, c, ck, since -> viewModel.clearBrowsingData(h, c, ck, since) },
                    onImportBookmarksHtml = { viewModel.importBookmarksFromHtml(it) },
                    onExportBookmarksHtml = { viewModel.exportBookmarksToHtml() },
                    onShowMessage = { viewModel.showMessage(it) },
                    onClose = { viewModel.setOverlay(ActiveOverlay.NONE) }
                )
            }
            ActiveOverlay.DOWNLOADS -> {
                DownloadsScreen(
                    downloads = state.downloads,
                    speedsById = state.downloadSpeedsById,
                    wifiOnlyEnabled = state.preferences.downloadWifiOnly,
                    onStartManualDownload = { url -> viewModel.startManualDownload(url) },
                    onPauseDownload = { viewModel.pauseDownload(it) },
                    onPauseAllDownloads = { viewModel.pauseAllDownloads() },
                    onResumeDownload = { viewModel.resumeDownload(it) },
                    onResumeAllDownloads = { viewModel.resumeAllDownloads() },
                    onCancelDownload = { viewModel.cancelDownload(it) },
                    onDeleteDownload = { id, deleteLocalFile ->
                        viewModel.deleteDownloadRecord(id, deleteLocalFile)
                    },
                    onClearCompletedDownloads = { viewModel.clearCompletedDownloads() },
                    onClearFailedDownloads = { viewModel.clearFailedDownloads() },
                    onOpenFile = { viewModel.openDownloadedFile(context, it) },
                    onShareFile = { viewModel.shareDownloadedFile(context, it) },
                    onOpenSourceUrl = { viewModel.navigateActiveTab(it) },
                    onToggleWifiOnly = { enabled ->
                        viewModel.updatePreferences { it.copy(downloadWifiOnly = enabled) }
                    },
                    onOpenDownloadSettings = { viewModel.openSettings(SettingsSection.DOWNLOADS) },
                    onShowMessage = { viewModel.showMessage(it) },
                    onClose = { viewModel.setOverlay(ActiveOverlay.NONE) }
                )
            }
            ActiveOverlay.PASSWORDS -> {
                PasswordVaultScreen(
                    credentials = state.savedCredentials,
                    neverSaveHosts = state.neverSavePasswordHosts,
                    vaultError = state.passwordVaultError,
                    isVaultCorrupted = state.isPasswordVaultCorrupted,
                    onRetryUnlock = { viewModel.retryUnlockPasswordVault() },
                    onResetVault = { viewModel.resetCorruptedPasswordVault() },
                    onSaveCredential = { host, user, pass, existingId ->
                        viewModel.saveManualCredential(host, user, pass, existingId)
                    },
                    onDeleteCredential = { viewModel.deleteCredential(it) },
                    onRemoveNeverSaveHost = { viewModel.removeNeverSavePasswordHost(it) },
                    onClearAll = { viewModel.clearAllSavedCredentials() },
                    onImportPasswordsCsv = { viewModel.importPasswordsFromCsv(it) },
                    onExportPasswordsCsv = { viewModel.exportPasswordsToCsv() },
                    onOpenUrl = { url -> viewModel.navigateActiveTab(url) },
                    onCopiedMessage = { msg -> viewModel.showMessage(msg) },
                    onClose = { viewModel.setOverlay(ActiveOverlay.NONE) }
                )
            }
            ActiveOverlay.CUSTOMIZATION -> {
                CustomizationScreen(
                    section = state.activeCustomizationSection,
                    preferences = state.preferences,
                    speedDials = state.speedDials,
                    onSectionChange = { viewModel.setCustomizationSection(it) },
                    onUpdatePreferences = { viewModel.updatePreferences(it) },
                    onAddSpeedDial = { title, url ->
                        viewModel.saveCustomBookmark(title, url, "Speed Dial", isSpeedDial = true)
                    },
                    onUpdateSpeedDial = { bookmark, title, url ->
                        viewModel.updateSpeedDial(bookmark, title, url)
                    },
                    onDeleteSpeedDial = { viewModel.deleteBookmark(it) },
                    onRestoreDismissedMostVisited = { viewModel.restoreAllDismissedMostVisited() },
                    onOpenNewsFeedManager = { viewModel.openNewsFeedManager() },
                    onOpenSettings = { viewModel.openSettings(SettingsSection.GENERAL) },
                    onClose = { viewModel.setOverlay(ActiveOverlay.NONE) }
                )
            }
            ActiveOverlay.SETTINGS -> {
                SettingsAndFiltersScreen(
                    section = state.activeSettingsSection,
                    preferences = state.preferences,
                    searchEngines = state.searchEngines,
                    filterSubscriptions = state.filterSubscriptions,
                    userCustomRules = state.userCustomFilterRules,
                    allowlistedHosts = state.allowlistedHosts,
                    isUpdatingFilters = state.isUpdatingFilterLists,
                    isDefaultBrowser = state.isDefaultBrowser,
                    diagnostics = EngineDiagnosticsInfo(
                        openTabsCount = state.tabs.size,
                        activeFilterRules = state.activeRuleCount,
                        sitePermissionOverridesCount = state.sitePermissionsByHost.size,
                        downloadsCount = state.downloads.size,
                        readingListCount = state.readingList.size,
                        savedPasswordsCount = state.savedCredentials.size,
                        lifetimeTrackersBlocked = state.preferences.totalTrackersBlocked,
                        crashReportsCount = state.crashReports.size,
                        pendingCrashReportsCount = state.crashReports.count { !it.uploaded }
                    ),
                    onSectionChange = { viewModel.setSettingsSection(it) },
                    onUpdatePreferences = { viewModel.updatePreferences(it) },
                    onApplyPrivacyLevel = { viewModel.applyPrivacyLevel(it) },
                    onSelectAppLanguage = { viewModel.setAppLanguage(it) },
                    onRequestSetDefaultBrowser = { requestSetDefaultBrowser() },
                    onSelectSearchEngine = { viewModel.selectDefaultSearchEngine(it) },
                    onAddCustomSearchEngine = { name, tpl -> viewModel.addCustomSearchEngine(name, tpl) },
                    onDeleteCustomSearchEngine = { viewModel.deleteCustomSearchEngine(it) },
                    onToggleFilterSubscription = { id, enabled -> viewModel.toggleFilterSubscription(id, enabled) },
                    onAddCustomFilterSubscription = { name, url -> viewModel.addCustomFilterSubscription(name, url) },
                    onDeleteCustomFilterSubscription = { viewModel.deleteCustomFilterSubscription(it) },
                    onUpdateFilterListsNow = { viewModel.updateFilterListsNow(silent = false) },
                    onAddCustomBlockedDomain = { viewModel.addCustomBlockedDomain(it) },
                    onRemoveCustomBlockedDomain = { viewModel.removeCustomBlockedDomain(it) },
                    activePageHost = if (!activeTab.isStartPage) {
                        SwiftShieldEngine.normalizeHost(activeTab.url).ifBlank { activeTab.displayHost }
                    } else null,
                    onAddAllowlistedHost = { viewModel.addAllowlistedHost(it) },
                    onRemoveAllowlistedHost = { viewModel.removeAllowlistedHost(it) },
                    onClearAllAllowlistedHosts = { viewModel.clearAllAllowlistedHosts() },
                    onOpenCustomization = { viewModel.openCustomization() },
                    onOpenStartPageCustomization = { viewModel.openCustomization(CustomizationSection.START_PAGE) },
                    onOpenDownloads = { viewModel.openDownloads() },
                    onOpenPasswordVault = { viewModel.openPasswordVault() },
                    onOpenFeedback = { viewModel.openFeedbackSheet() },
                    onOpenAdBlocker = { viewModel.openAdBlocker() },
                    onOpenCrashReports = { viewModel.openCrashReports() },
                    onOpenUserScripts = { viewModel.openUserScripts() },
                    activeUserScriptsCount = state.userScriptRules.count { it.enabled },
                    onReplayOnboarding = { viewModel.replayOnboarding() },
                    onOpenPrivacyPolicy = { showPrivacyPolicyDialog = true },
                    onClearCacheOnly = { viewModel.clearCacheOnly() },
                    onClearAllBrowsingData = { viewModel.clearBrowsingData(true, true, true, 0L, source = "settings_clear") },
                    onBurnSession = { viewModel.burnSessionData(source = "settings_burn") },
                    onResetAllSitePermissions = { viewModel.resetAllSitePermissions() },
                    onResetAllSettings = { viewModel.resetAllSettingsToDefaults() },
                    onExportSettingsBackup = { viewModel.exportSettingsBackupJson() },
                    onImportSettingsBackup = { viewModel.importSettingsBackupJson(it) },
                    onShowMessage = { viewModel.showMessage(it) },
                    onClose = { viewModel.setOverlay(ActiveOverlay.NONE) }
                )
            }
            ActiveOverlay.SITE_TRACKER_INSPECTOR -> {
                SiteTrackerInspectorScreen(
                    tab = activeTab,
                    isSiteProtected = isSiteProtected,
                    siteTrackerStats = state.siteTrackerStats,
                    siteTrackerExceptions = state.siteTrackerExceptions,
                    onToggleSiteProtection = { viewModel.toggleProtectionForCurrentSite() },
                    onSetSiteTrackerException = { siteHost, trackerHost, allowTracker ->
                        viewModel.setSiteTrackerException(siteHost, trackerHost, allowTracker)
                    },
                    onRemoveSiteTrackerException = { siteHost, trackerHost ->
                        viewModel.removeSiteTrackerException(siteHost, trackerHost)
                    },
                    onReloadActiveTab = { viewModel.reloadActiveTab() },
                    onOpenSiteUrl = { url -> viewModel.navigateActiveTab(url) },
                    onDeleteSiteStats = { viewModel.deleteSiteTrackerStats(it) },
                    onClearAllSiteStats = { viewModel.clearAllSiteTrackerStats() },
                    onClearAllSiteExceptions = { viewModel.clearAllSiteTrackerExceptions() },
                    onClose = { viewModel.setOverlay(ActiveOverlay.NONE) }
                )
            }
            ActiveOverlay.CRASH_REPORTS -> {
                CrashReportsScreen(
                    reports = state.crashReports,
                    sendingReportIds = state.sendingCrashReportIds,
                    preferences = state.preferences,
                    onToggleCrashReporting = { enabled ->
                        viewModel.updatePreferences { it.copy(crashReportingEnabled = enabled) }
                    },
                    onToggleAutoSend = { enabled ->
                        viewModel.updatePreferences { it.copy(autoSendCrashReports = enabled) }
                    },
                    onCreateDiagnosticSnapshot = { viewModel.createDiagnosticReport() },
                    onSendReport = { id, note -> viewModel.sendCrashReport(id, note) },
                    onSendAllPending = { viewModel.sendAllPendingCrashReports() },
                    onCopyReport = { report ->
                        clipboard.setText(AnnotatedString(viewModel.formatCrashReportText(report)))
                        viewModel.showMessage("Crash report copied to clipboard")
                    },
                    onShareReport = { report ->
                        val exportedFile = viewModel.writeShareableCrashReportFile(report)
                        val launchedFileShare = if (exportedFile != null) {
                            runCatching {
                                val uri = FileProvider.getUriForFile(
                                    context,
                                    "${context.packageName}.fileprovider",
                                    exportedFile
                                )
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "Fevro Crash Report (${report.kind.label})")
                                    putExtra(Intent.EXTRA_TEXT, viewModel.formatCrashReportText(report).take(2500))
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(intent, "Share Crash Report"))
                                true
                            }.getOrDefault(false)
                        } else {
                            false
                        }
                        if (!launchedFileShare) {
                            shareUrl(
                                url = viewModel.formatCrashReportText(report),
                                title = "Fevro Crash Report (${report.kind.label})"
                            )
                        }
                    },
                    onDeleteReport = { viewModel.deleteCrashReport(it) },
                    onClearAllReports = { viewModel.clearAllCrashReports() },
                    onClose = { viewModel.setOverlay(ActiveOverlay.NONE) }
                )
            }
            ActiveOverlay.AD_BLOCKER -> {
                val activeHost = if (!activeTab.isStartPage) {
                    SwiftShieldEngine.normalizeHost(activeTab.url).ifBlank { activeTab.displayHost }
                } else null
                AdBlockerScreen(
                    preferences = state.preferences,
                    activePageHost = activeHost,
                    isCurrentSiteProtected = isSiteProtected,
                    currentPageBlockedCount = activeTab.blockedCount,
                    activeRuleCount = state.activeRuleCount,
                    filterSubscriptions = state.filterSubscriptions,
                    userCustomRules = state.userCustomFilterRules,
                    allowlistedHosts = state.allowlistedHosts,
                    isUpdatingFilters = state.isUpdatingFilterLists,
                    onUpdatePreferences = { viewModel.updatePreferences(it) },
                    onApplyPrivacyLevel = { viewModel.applyPrivacyLevel(it) },
                    onToggleCurrentSiteProtection = { viewModel.toggleProtectionForCurrentSite() },
                    onOpenTrackerInspector = { viewModel.openSiteTrackerInspector() },
                    onToggleFilterSubscription = { id, enabled -> viewModel.toggleFilterSubscription(id, enabled) },
                    onAddCustomFilterSubscription = { name, url -> viewModel.addCustomFilterSubscription(name, url) },
                    onDeleteCustomFilterSubscription = { viewModel.deleteCustomFilterSubscription(it) },
                    onUpdateFilterListsNow = { viewModel.updateFilterListsNow(silent = false) },
                    onAddCustomBlockedDomain = { viewModel.addCustomBlockedDomain(it) },
                    onRemoveCustomBlockedDomain = { viewModel.removeCustomBlockedDomain(it) },
                    onAddAllowlistedHost = { viewModel.addAllowlistedHost(it) },
                    onRemoveAllowlistedHost = { viewModel.removeAllowlistedHost(it) },
                    onClearAllAllowlistedHosts = { viewModel.clearAllAllowlistedHosts() },
                    onClose = { viewModel.setOverlay(ActiveOverlay.NONE) }
                )
            }
            ActiveOverlay.NEWS_FEED_MANAGER -> {
                NewsFeedManagerScreen(
                    preferences = state.preferences,
                    sources = state.newsFeedSources,
                    isLoadingNews = state.isLoadingNews,
                    isProbingFeed = state.isProbingNewsFeed,
                    probeError = state.newsFeedProbeError,
                    onToggleShowNews = { show ->
                        viewModel.updatePreferences { it.copy(startPageShowNews = show) }
                    },
                    onToggleSource = { id, enabled -> viewModel.toggleNewsFeedSource(id, enabled) },
                    onAddCustomFeed = { url, title, category, onAdded ->
                        viewModel.addCustomNewsFeed(url, title, category, onAdded)
                    },
                    onClearProbeError = { viewModel.clearNewsFeedProbeError() },
                    onDeleteCustomFeed = { viewModel.deleteCustomNewsFeed(it) },
                    onToggleCategoryEnabled = { cat, enabled -> viewModel.toggleNewsCategoryEnabled(cat, enabled) },
                    onSelectCardStyle = { style ->
                        viewModel.updatePreferences { it.copy(newsCardStyle = style) }
                    },
                    onToggleShowThumbnails = { show ->
                        viewModel.updatePreferences { it.copy(newsShowThumbnails = show) }
                    },
                    onMuteSource = { viewModel.muteNewsSource(it) },
                    onUnmuteSource = { viewModel.unmuteNewsSource(it) },
                    onAddMutedKeyword = { viewModel.addMutedNewsKeyword(it) },
                    onRemoveMutedKeyword = { viewModel.removeMutedNewsKeyword(it) },
                    onRefreshNow = { viewModel.refreshNewsFeed(forceRefresh = true) },
                    onResetDefaults = { viewModel.resetNewsFeedManagerToDefaults() },
                    onClose = { viewModel.setOverlay(ActiveOverlay.NONE) }
                )
            }
            ActiveOverlay.PDF_VIEWER -> {
                val payload = state.activePdfViewer
                if (payload != null) {
                    com.fevro.browser.ui.screens.InAppPdfViewerScreen(
                        uriString = payload.uriString,
                        title = payload.title,
                        onShowMessage = { viewModel.showMessage(it) },
                        onClose = { viewModel.closePdfViewer() }
                    )
                } else {
                    viewModel.closePdfViewer()
                }
            }
            ActiveOverlay.USERSCRIPTS -> {
                UserScriptsScreen(
                    rules = state.userScriptRules,
                    activeHost = if (!activeTab.isStartPage) {
                        SwiftShieldEngine.normalizeHost(activeTab.url).ifBlank { activeTab.displayHost }
                    } else null,
                    onToggleRule = { viewModel.toggleUserScriptRule(it) },
                    onSaveRule = { id, name, host, type, code ->
                        viewModel.saveUserScriptRule(id, name, host, type, code)
                    },
                    onDeleteRule = { viewModel.deleteUserScriptRule(it) },
                    onClose = { viewModel.setOverlay(ActiveOverlay.NONE) }
                )
            }
            ActiveOverlay.PAGE_MEDIA -> {
                PageMediaScreen(
                    items = state.extractedPageMedia,
                    isLoading = state.isExtractingPageMedia,
                    pageHost = activeTab.displayHost,
                    onRefresh = { viewModel.refreshPageMediaExtractor() },
                    onDownload = { viewModel.downloadExtractedMedia(it) },
                    onOpenInNewTab = { url ->
                        viewModel.setOverlay(ActiveOverlay.NONE)
                        viewModel.createNewTab(url = url, isIncognito = activeTab.isIncognito, switchToTab = true)
                    },
                    onCopyUrl = { url ->
                        clipboard.setText(AnnotatedString(url))
                        viewModel.markClipboardUrlConsumed(url)
                        viewModel.showMessage("Link copied")
                    },
                    onClose = { viewModel.setOverlay(ActiveOverlay.NONE) }
                )
            }
            ActiveOverlay.COMMAND_PALETTE -> {
                CommandPaletteOverlay(
                    tabs = state.tabs,
                    activeTabId = state.activeTabId,
                    isLivePage = !activeTab.isStartPage && !activeTab.hasError,
                    isSplitScreenActive = state.splitScreen.isActive,
                    bookmarks = state.bookmarks,
                    siteNotes = state.siteNotes,
                    onSelectItem = { item ->
                        viewModel.executeCommandPaletteItem(
                            item = item,
                            activityContext = context,
                            onCopyText = { txt -> clipboard.setText(AnnotatedString(txt)) }
                        )
                    },
                    onClose = { viewModel.setOverlay(ActiveOverlay.NONE) }
                )
            }
            ActiveOverlay.SITE_NOTES -> {
                SiteNotesScreen(
                    initialHost = state.activeSiteNotesHost,
                    activePageHost = if (!activeTab.isStartPage) activeTab.displayHost else null,
                    isLivePage = !activeTab.isStartPage && !activeTab.hasError,
                    notes = state.siteNotes,
                    onSaveBody = { host, body -> viewModel.saveSiteNoteBody(host, body) },
                    onClipPageSelection = { viewModel.clipActivePageSelectionToNotes() },
                    onHighlightOnPage = { quote -> viewModel.highlightQuoteOnActivePage(quote) },
                    onDeleteHighlight = { host, clipId -> viewModel.deleteSiteNoteHighlight(host, clipId) },
                    onDeleteNote = { host -> viewModel.deleteSiteNote(host) },
                    onShareText = { text -> shareUrl(text, "Site Notes") },
                    onCopiedMessage = { viewModel.showMessage(it) },
                    onClose = { viewModel.setOverlay(ActiveOverlay.NONE) }
                )
            }
            ActiveOverlay.QR_SCANNER -> {
                QrScannerScreen(
                    onOpenUrl = { url -> viewModel.navigateActiveTab(url) },
                    onSearchText = { text -> viewModel.navigateActiveTab(text) },
                    onCopyText = { text -> clipboard.setText(AnnotatedString(text)) },
                    onShowMessage = { msg -> viewModel.showMessage(msg) },
                    onClose = { viewModel.setOverlay(ActiveOverlay.NONE) }
                )
            }
            ActiveOverlay.NONE -> Unit
            }
        }

        // Bottom Sheets
        when (state.activeSheet) {
            ActiveBottomSheet.TOOLS_MENU -> {
                val isBookmarked = state.bookmarks.any { it.url == activeTab.url }
                val isSavedInReadingList = !activeTab.isStartPage && state.readingList.any { it.url == activeTab.url }
                val activeDownloadCount = state.downloads.count {
                    it.downloadStatus == DownloadStatus.DOWNLOADING || it.downloadStatus == DownloadStatus.QUEUED
                }
                BrowserToolsSheet(
                    tab = activeTab,
                    activeTabGroup = state.activeTabGroup,
                    tabGroups = state.tabGroups.filter {
                        it.isIncognito == activeTab.isIncognito &&
                            (activeTab.isIncognito || it.workspaceId == activeTab.workspaceId)
                    },
                    isBookmarked = isBookmarked,
                    isSavedInReadingList = isSavedInReadingList,
                    unreadReadingListCount = state.unreadReadingListCount,
                    activeDownloadCount = activeDownloadCount,
                    savedPasswordCount = state.savedCredentials.size,
                    preferences = state.preferences,
                    onDismiss = { viewModel.setBottomSheet(ActiveBottomSheet.NONE) },
                    onGoHome = {
                        viewModel.recordOptionUsed("go_home", "menu")
                        viewModel.goHome()
                    },
                    onGoForward = {
                        viewModel.recordOptionUsed("go_forward", "menu")
                        viewModel.goForward()
                    },
                    onNewTab = {
                        viewModel.recordOptionUsed("new_tab", "menu")
                        viewModel.createNewTab(isIncognito = false)
                    },
                    onNewIncognitoTab = { viewModel.createNewTab(isIncognito = true) },
                    onToggleBookmark = {
                        viewModel.recordOptionUsed(if (isBookmarked) "bookmark_remove" else "bookmark_add", "menu")
                        viewModel.toggleBookmarkActiveTab(pinToSpeedDial = false)
                    },
                    onPinToSpeedDial = {
                        viewModel.recordOptionUsed("pin_to_speed_dial", "menu")
                        viewModel.toggleBookmarkActiveTab(pinToSpeedDial = true)
                    },
                    onToggleDesktopMode = {
                        viewModel.recordOptionUsed(if (activeTab.isDesktopMode) "desktop_mode_off" else "desktop_mode_on", "menu")
                        viewModel.toggleDesktopModeForActiveTab()
                    },
                    onOpenReaderView = {
                        viewModel.recordOptionUsed("reader_view", "menu")
                        viewModel.openReaderView()
                    },
                    onOpenReadingList = {
                        viewModel.recordOptionUsed("reading_list", "menu")
                        viewModel.openReadingList()
                    },
                    onSaveToReadingList = {
                        viewModel.recordOptionUsed("reading_list_save", "menu")
                        viewModel.saveActivePageToReadingList()
                    },
                    onOpenSitePermissions = {
                        viewModel.recordOptionUsed("site_permissions", "advanced_tools")
                        viewModel.openSitePermissionsSheet()
                    },
                    onOpenFindInPage = {
                        viewModel.recordOptionUsed("find_in_page", "menu")
                        viewModel.openFindInPage()
                    },
                    onToggleAdBlocker = {
                        val currentlyEnabled = state.preferences.shieldEnabledGlobally && state.preferences.blockAds
                        val enable = !currentlyEnabled
                        viewModel.recordOptionUsed(if (enable) "ad_blocker_on" else "ad_blocker_off", "menu")
                        viewModel.updatePreferences { prefs ->
                            prefs.copy(
                                blockAds = enable,
                                shieldEnabledGlobally = if (enable) true else prefs.shieldEnabledGlobally
                            )
                        }
                        viewModel.showMessage(if (enable) "Ad Blocker enabled" else "Ad Blocker paused")
                    },
                    onZoomChange = {
                        viewModel.recordOptionUsed("zoom_change", "menu")
                        viewModel.setZoomForActiveTab(it)
                    },
                    onTranslatePage = {
                        viewModel.recordOptionUsed("translate_page", "menu")
                        viewModel.translateActivePage()
                    },
                    onAssignTabToGroup = { groupId ->
                        viewModel.recordOptionUsed("tab_category_assign", "advanced_tools")
                        viewModel.assignTabToGroup(activeTab.id, groupId)
                    },
                    onCreateGroupForActiveTab = { name, color ->
                        viewModel.recordOptionUsed("tab_category_create", "advanced_tools")
                        viewModel.createTabGroup(name, color, setOf(activeTab.id), activeTab.isIncognito)
                    },
                    onBurnSession = {
                        viewModel.recordOptionUsed("burn_session", "menu")
                        viewModel.burnSessionData()
                    },
                    onShare = {
                        viewModel.recordOptionUsed("share_page", "menu")
                        shareUrl(activeTab.url, activeTab.title)
                    },
                    onCopyUrl = {
                        viewModel.recordOptionUsed("copy_link", "advanced_tools")
                        clipboard.setText(AnnotatedString(activeTab.url))
                        viewModel.markClipboardUrlConsumed(activeTab.url)
                        viewModel.showMessage("Link copied to clipboard")
                    },
                    onPrintPage = {
                        viewModel.recordOptionUsed("print_pdf", "advanced_tools")
                        viewModel.printActivePage(context)
                    },
                    onAddToHomeScreen = {
                        viewModel.recordOptionUsed("add_to_home_screen", "advanced_tools")
                        viewModel.pinActiveSiteToHomeScreen(context)
                    },
                    onViewSource = {
                        viewModel.recordOptionUsed("view_source", "advanced_tools")
                        viewModel.openViewSource()
                    },
                    onOpenDevTools = {
                        viewModel.recordOptionUsed("dev_tools", "menu")
                        viewModel.openDevTools()
                    },
                    onToggleEyeCareFilter = {
                        viewModel.recordOptionUsed(
                            if (state.preferences.eyeCareFilterEnabled) "eye_care_off" else "eye_care_on",
                            "advanced_tools"
                        )
                        viewModel.toggleEyeCareFilter()
                    },
                    onDuplicateTab = {
                        viewModel.recordOptionUsed("duplicate_tab", "advanced_tools")
                        viewModel.duplicateTab(activeTab.id)
                    },
                    onTogglePinTab = {
                        viewModel.recordOptionUsed(if (activeTab.isPinned) "pin_tab_off" else "pin_tab_on", "advanced_tools")
                        viewModel.togglePinTab(activeTab.id)
                    },
                    onSetAutoRefreshInterval = {
                        viewModel.recordOptionUsed(if (it > 0) "auto_refresh_on" else "auto_refresh_off", "advanced_tools")
                        viewModel.setAutoRefreshForActiveTab(it)
                    },
                    onOpenLibrary = {
                        viewModel.recordOptionUsed("library_${it.name.lowercase()}", "menu")
                        viewModel.openLibrary(it)
                    },
                    onOpenDownloads = {
                        viewModel.recordOptionUsed("downloads", "menu")
                        viewModel.openDownloads()
                    },
                    onOpenPasswords = {
                        viewModel.recordOptionUsed("passwords", "menu")
                        viewModel.openPasswordVault()
                    },
                    onOpenFeedback = {
                        viewModel.recordOptionUsed("feedback", "menu")
                        viewModel.openFeedbackSheet()
                    },
                    onOpenCustomization = {
                        viewModel.recordOptionUsed("customization", "menu")
                        viewModel.openCustomization()
                    },
                    onOpenSettings = {
                        viewModel.recordOptionUsed("settings_${it.name.lowercase()}", "menu")
                        viewModel.openSettings(it)
                    },
                    isWebVideoPlaying = state.isWebVideoPlaying && state.activeMediaTabId == activeTab.id,
                    onEnterPictureInPicture = {
                        viewModel.recordOptionUsed("picture_in_picture", "menu")
                        onEnterPictureInPicture()
                    },
                    onToggleBackgroundAudio = {
                        viewModel.recordOptionUsed(
                            if (state.preferences.backgroundAudioEnabled) "background_audio_off" else "background_audio_on",
                            "advanced_tools"
                        )
                        viewModel.toggleBackgroundAudio()
                    },
                    activeUserScriptsCount = state.userScriptRules.count { it.enabled },
                    onOpenUserScripts = {
                        viewModel.recordOptionUsed("user_scripts", "menu")
                        viewModel.openUserScripts()
                    },
                    onOpenQrShare = {
                        viewModel.recordOptionUsed("qr_share", "advanced_tools")
                        viewModel.openQrShareForActiveTab()
                    },
                    onCaptureSnapshot = {
                        viewModel.recordOptionUsed("page_snapshot", "advanced_tools")
                        viewModel.captureAndShareActivePageSnapshot(context)
                    },
                    onToggleMuteTab = {
                        viewModel.recordOptionUsed(if (activeTab.isMuted) "mute_tab_off" else "mute_tab_on", "advanced_tools")
                        viewModel.toggleMuteTab(activeTab.id)
                    },
                    onStartElementZapper = {
                        viewModel.recordOptionUsed("element_zapper", "advanced_tools")
                        viewModel.startElementZapperForActiveTab()
                    },
                    onOpenPageMedia = {
                        viewModel.recordOptionUsed("page_media", "advanced_tools")
                        viewModel.openPageMediaExtractor()
                    },
                    onSaveWebArchive = {
                        viewModel.recordOptionUsed("save_offline", "advanced_tools")
                        viewModel.saveActivePageWebArchive()
                    },
                    isWebMediaPlaying = state.isWebMediaPlaying && state.activeMediaTabId == activeTab.id,
                    onCycleMediaSpeed = {
                        viewModel.recordOptionUsed("media_speed_cycle", "menu")
                        viewModel.cycleActiveMediaPlaybackRate()
                    },
                    isSplitScreenActive = state.splitScreen.isActive,
                    onToggleSplitScreen = {
                        viewModel.recordOptionUsed(if (state.splitScreen.isActive) "split_screen_off" else "split_screen_on", "advanced_tools")
                        viewModel.toggleSplitScreen()
                    },
                    onOpenCommandPalette = {
                        viewModel.recordOptionUsed("command_palette", "menu")
                        viewModel.openCommandPalette()
                    },
                    activeSiteHasNote = state.activeSiteHasNote,
                    onOpenSiteNotes = {
                        viewModel.recordOptionUsed("site_notes", "advanced_tools")
                        viewModel.openSiteNotes()
                    },
                    isAutoScrollActive = state.autoScroll.isActive && state.autoScroll.tabId == activeTab.id,
                    onToggleAutoScroll = {
                        viewModel.recordOptionUsed(
                            if (state.autoScroll.isActive && state.autoScroll.tabId == activeTab.id) "auto_scroll_off" else "auto_scroll_on",
                            "advanced_tools"
                        )
                        viewModel.toggleAutoScroll()
                    },
                    onHibernateIdleTabs = {
                        viewModel.recordOptionUsed("hibernate_idle_tabs", "advanced_tools")
                        viewModel.hibernateBackgroundTabsNow()
                    },
                    workspaces = state.workspaces,
                    activeWorkspaceId = state.activeWorkspaceId,
                    suspendedTabCount = state.tabs.count { !it.isArchived && it.isSleeping },
                    onSelectWorkspace = {
                        viewModel.recordOptionUsed("workspace_switch", "menu")
                        viewModel.selectWorkspace(it, stayInTabSwitcher = false)
                    },
                    onMoveActiveTabToWorkspace = { wsId ->
                        viewModel.recordOptionUsed("workspace_move_tab", "advanced_tools")
                        viewModel.moveTabToWorkspace(activeTab.id, wsId)
                    },
                    onAdvancedToolsExpanded = {
                        viewModel.recordOptionUsed("advanced_tools_open", "menu")
                    }
                )
            }
            ActiveBottomSheet.SHIELD_PANEL -> {
                SwiftShieldPanelSheet(
                    tab = activeTab,
                    preferences = state.preferences,
                    isSiteProtected = isSiteProtected,
                    activeRuleCount = state.activeRuleCount,
                    onDismiss = { viewModel.setBottomSheet(ActiveBottomSheet.NONE) },
                    onToggleSiteProtection = {
                        viewModel.recordOptionUsed(if (isSiteProtected) "site_protection_off" else "site_protection_on", "shield_panel")
                        viewModel.toggleProtectionForCurrentSite()
                    },
                    onToggleBlockAds = { enabled ->
                        viewModel.recordOptionUsed(if (enabled) "block_ads_on" else "block_ads_off", "shield_panel")
                        viewModel.updatePreferences { it.copy(blockAds = enabled) }
                    },
                    onToggleBlockTrackers = { enabled ->
                        viewModel.recordOptionUsed(if (enabled) "block_trackers_on" else "block_trackers_off", "shield_panel")
                        viewModel.updatePreferences { it.copy(blockTrackers = enabled) }
                    },
                    onToggleCosmetic = { enabled ->
                        viewModel.recordOptionUsed(if (enabled) "cosmetic_on" else "cosmetic_off", "shield_panel")
                        viewModel.updatePreferences { it.copy(cosmeticBlockingEnabled = enabled) }
                    },
                    onToggleStripParams = { enabled ->
                        viewModel.recordOptionUsed(if (enabled) "strip_params_on" else "strip_params_off", "shield_panel")
                        viewModel.updatePreferences { it.copy(stripTrackingParamsEnabled = enabled) }
                    },
                    onTogglePopups = { enabled ->
                        viewModel.recordOptionUsed(if (enabled) "block_popups_on" else "block_popups_off", "shield_panel")
                        viewModel.updatePreferences { it.copy(blockPopupsAndRedirects = enabled) }
                    },
                    onToggleAnnoyances = { enabled ->
                        viewModel.recordOptionUsed(if (enabled) "block_annoyances_on" else "block_annoyances_off", "shield_panel")
                        viewModel.updatePreferences { it.copy(blockAnnoyances = enabled) }
                    },
                    onToggleTurboMode = { enabled ->
                        viewModel.recordOptionUsed(if (enabled) "turbo_mode_on" else "turbo_mode_off", "shield_panel")
                        viewModel.updatePreferences { it.copy(turboModeEnabled = enabled) }
                    },
                    onCycleImagePolicy = {
                        val policies = ImageLoadingPolicy.entries
                        val next = policies[(state.preferences.imageLoadingPolicy.ordinal + 1) % policies.size]
                        viewModel.recordOptionUsed("image_policy_${next.name.lowercase()}", "shield_panel")
                        viewModel.updatePreferences { it.copy(imageLoadingPolicy = next) }
                    },
                    onApplyPrivacyLevel = {
                        viewModel.recordOptionUsed("privacy_level_${it.name.lowercase()}", "shield_panel")
                        viewModel.applyPrivacyLevel(it)
                    },
                    onOpenSitePermissions = {
                        viewModel.recordOptionUsed("site_permissions", "shield_panel")
                        viewModel.openSitePermissionsSheet()
                    },
                    onOpenTrackerInspector = {
                        viewModel.recordOptionUsed("tracker_inspector", "shield_panel")
                        viewModel.openSiteTrackerInspector()
                    },
                    onStartElementZapper = {
                        viewModel.recordOptionUsed("element_zapper", "shield_panel")
                        viewModel.startElementZapperForActiveTab()
                    },
                    onReloadSite = {
                        viewModel.recordOptionUsed("reload_site", "shield_panel")
                        viewModel.reloadActiveTab()
                    },
                    onClearSiteData = {
                        viewModel.recordOptionUsed("clear_site_data", "shield_panel")
                        viewModel.clearDataForCurrentSite()
                    },
                    onOpenFilterSettings = {
                        viewModel.recordOptionUsed("filter_settings", "shield_panel")
                        viewModel.openSettings(SettingsSection.SHIELD)
                    },
                    onOpenAdBlocker = {
                        viewModel.recordOptionUsed("ad_blocker", "shield_panel")
                        viewModel.openAdBlocker()
                    }
                )
            }
            ActiveBottomSheet.SITE_PERMISSIONS -> {
                if (!activeTab.isStartPage) {
                    val normalizedHost = SwiftShieldEngine.normalizeHost(activeTab.url)
                        .ifBlank { activeTab.displayHost }
                    val sitePermission = state.sitePermissionsByHost[normalizedHost]
                        ?: SitePermissionEntity(host = normalizedHost)
                    SitePermissionsSheet(
                        tab = activeTab,
                        permission = sitePermission,
                        isShieldActive = isSiteProtected,
                        globalDefaultZoomPercent = state.preferences.defaultTextZoomPercent,
                        onDismiss = { viewModel.setBottomSheet(ActiveBottomSheet.NONE) },
                        onUpdatePermission = { transform, reloadAfter ->
                            viewModel.updateSitePermissionForActiveHost(transform, reloadAfter)
                        },
                        onToggleShield = { viewModel.toggleProtectionForCurrentSite() },
                        onLoadCookies = { viewModel.getCookiesForActiveSite() },
                        onDeleteCookie = { cookieName -> viewModel.deleteCookieForActiveSite(cookieName) },
                        onClearSiteCookies = { viewModel.clearCookiesForActiveSite() },
                        onClearSiteData = { viewModel.clearDataForCurrentSite() },
                        onResetPermissions = { viewModel.resetSitePermissionsForActiveHost() }
                    )
                }
            }
            ActiveBottomSheet.CONTEXT_MENU -> {
                state.contextMenuPayload?.let { payload ->
                    LinkContextMenuSheet(
                        payload = payload,
                        onDismiss = { viewModel.setBottomSheet(ActiveBottomSheet.NONE) },
                        onOpenNewTab = { url ->
                            val openInBg = state.preferences.openLinksInBackground
                            viewModel.createNewTab(
                                url = url,
                                isIncognito = false,
                                switchToTab = !openInBg,
                                parentTabId = activeTab.id
                            )
                            if (openInBg) {
                                viewModel.showMessage("Opened in background tab")
                            }
                        },
                        onOpenIncognito = { url ->
                            val openInBg = state.preferences.openLinksInBackground
                            viewModel.createNewTab(
                                url = url,
                                isIncognito = true,
                                switchToTab = !openInBg,
                                parentTabId = activeTab.id
                            )
                            if (openInBg) {
                                viewModel.showMessage("Opened in private background tab")
                            }
                        },
                        onDownloadUrl = { url, isImage ->
                            viewModel.startManualDownload(url, if (isImage) "image/*" else null)
                        },
                        onCopyUrl = { url ->
                            clipboard.setText(AnnotatedString(url))
                            viewModel.markClipboardUrlConsumed(url)
                            viewModel.showMessage("Address copied")
                        },
                        onShareUrl = { url -> shareUrl(url) }
                    )
                }
            }
            ActiveBottomSheet.TAB_HISTORY -> {
                TabHistoryBottomSheet(
                    entries = state.tabHistoryEntries,
                    onDismiss = { viewModel.setBottomSheet(ActiveBottomSheet.NONE) },
                    onSelectIndex = { viewModel.navigateToTabHistoryIndex(it) }
                )
            }
            ActiveBottomSheet.SAVE_PASSWORD -> {
                state.pendingCredentialPrompt?.let { prompt ->
                    SavePasswordPromptSheet(
                        prompt = prompt,
                        onSave = { username, password -> viewModel.savePendingCredential(username, password) },
                        onNeverForSite = { viewModel.neverSaveForPendingHost() },
                        onDismiss = { viewModel.dismissSavePasswordPrompt() }
                    )
                }
            }
            ActiveBottomSheet.FEEDBACK -> {
                FeedbackBottomSheet(
                    recentFeedbackEntries = state.feedbackEntries,
                    isSubmitting = state.isSubmittingFeedback,
                    errorMessage = state.feedbackErrorMessage,
                    onClearError = { viewModel.clearFeedbackError() },
                    onSubmit = { rating, cat, msg -> viewModel.submitFeedback(rating, cat, msg) },
                    onDismiss = { viewModel.setBottomSheet(ActiveBottomSheet.NONE) }
                )
            }
            ActiveBottomSheet.NONE -> Unit
        }

        // Live Per-Site Hardware Permission Request Dialog (Camera, Microphone, Location)
        state.pendingSitePermissionPrompt?.let { prompt ->
            SitePermissionPromptDialog(
                prompt = prompt,
                onAllow = { rememberChoice ->
                    val requiredAndroidPerms = buildList {
                        prompt.requestedKinds.forEach { kind ->
                            when (kind) {
                                SitePermissionKind.CAMERA -> add(Manifest.permission.CAMERA)
                                SitePermissionKind.MICROPHONE -> add(Manifest.permission.RECORD_AUDIO)
                                SitePermissionKind.LOCATION -> {
                                    add(Manifest.permission.ACCESS_FINE_LOCATION)
                                    add(Manifest.permission.ACCESS_COARSE_LOCATION)
                                }
                            }
                        }
                    }.distinct()
                    val missingPerms = requiredAndroidPerms.filter { perm ->
                        ContextCompat.checkSelfPermission(context, perm) != PackageManager.PERMISSION_GRANTED
                    }
                    if (missingPerms.isEmpty()) {
                        viewModel.resolvePendingSitePermission(allow = true, rememberChoice = rememberChoice)
                    } else {
                        pendingRememberSitePermission = rememberChoice
                        runtimePermissionLauncher.launch(missingPerms.toTypedArray())
                    }
                },
                onBlock = { rememberChoice ->
                    viewModel.resolvePendingSitePermission(allow = false, rememberChoice = rememberChoice)
                }
            )
        }

        // Native JavaScript alert(), confirm(), prompt() & HTTP Auth dialogs
        state.pendingWebDialog?.let { dialog ->
            WebInteractionDialogHost(
                dialog = dialog,
                onJsAlertDismiss = { id -> viewModel.resolveJsAlert(id) },
                onJsConfirmResult = { id, confirmed -> viewModel.resolveJsConfirm(id, confirmed) },
                onJsPromptResult = { id, value -> viewModel.resolveJsPrompt(id, value) },
                onHttpAuthResult = { id, user, pass -> viewModel.resolveHttpAuth(id, user, pass) }
            )
        }

        // External App Link Confirmation Dialog (protects users from unexpected app switches)
        state.pendingExternalAppPrompt?.let { extPrompt ->
            var alwaysAllowExternal by remember(extPrompt.rawUrl) { mutableStateOf(false) }
            AlertDialog(
                onDismissRequest = { viewModel.dismissExternalAppPrompt() },
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.OpenInNew,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                title = { Text("Open in another app?") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "This link wants to leave Fevro and open in ${extPrompt.displayLabel}.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = extPrompt.rawUrl.take(140),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { alwaysAllowExternal = !alwaysAllowExternal }
                                .padding(vertical = 2.dp)
                        ) {
                            Checkbox(
                                checked = alwaysAllowExternal,
                                onCheckedChange = { alwaysAllowExternal = it }
                            )
                            Text(
                                text = "Always open external app links",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        if (!extPrompt.fallbackUrl.isNullOrBlank()) {
                            TextButton(
                                onClick = { viewModel.openExternalFallbackInternally() },
                                modifier = Modifier
                                    .align(Alignment.Start)
                                    .minimumInteractiveComponentSize()
                                    .testTag("external_link_stay_in_fevro")
                            ) {
                                Text("Stay in Fevro")
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { viewModel.confirmOpenExternalApp(alwaysAllowExternal) },
                        modifier = Modifier.testTag("external_link_open_button")
                    ) {
                        Text("Open")
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { viewModel.dismissExternalAppPrompt() },
                        modifier = Modifier.testTag("external_link_cancel_button")
                    ) {
                        Text("Cancel")
                    }
                }
            )
        }

        // Download Confirmation Dialog (when "Ask Before Downloading" is enabled)
        state.pendingDownloadConfirmation?.let { pending ->
            val sourceHost = SwiftShieldEngine.normalizeHost(pending.url)
            val mime = pending.mimeType.orEmpty()
            AlertDialog(
                onDismissRequest = { viewModel.dismissPendingDownload() },
                icon = {
                    Icon(
                        imageVector = Icons.Filled.Download,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                title = { Text(strings.downloadFileQuestion) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = pending.suggestedFileName,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (sourceHost.isNotBlank()) {
                            Text(
                                text = "From: $sourceHost",
                                style = MonoCodeStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (mime.isNotBlank()) {
                            Text(
                                text = "Type: $mime",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { viewModel.confirmPendingDownload() },
                        modifier = Modifier.testTag("confirm_pending_download_button")
                    ) {
                        Text(strings.download)
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { viewModel.dismissPendingDownload() },
                        modifier = Modifier.testTag("cancel_pending_download_button")
                    ) {
                        Text(strings.cancel)
                    }
                }
            )
        }

        // Post-Crash Recovery Prompt (shown cleanly on next launch after an unexpected fatal crash)
        if (!isInPictureInPictureMode && state.activeOverlay != ActiveOverlay.CRASH_REPORTS) {
            state.pendingCrashRecoveryReport?.let { crashReport ->
                CrashRecoveryDialog(
                    report = crashReport,
                    onSendReport = { note, enableAutoSend ->
                        viewModel.resolveCrashRecoveryPrompt(
                            sendReport = true,
                            userNote = note,
                            enableAutoSend = enableAutoSend
                        )
                    },
                    onViewDetails = {
                        viewModel.resolveCrashRecoveryPrompt(sendReport = false, openDetails = true)
                    },
                    onDismiss = {
                        viewModel.resolveCrashRecoveryPrompt(sendReport = false)
                    }
                )
            }
        }

        // QR Code Share Dialog
        state.qrSharePayload?.let { (qrUrl, qrTitle) ->
            QrShareDialog(
                url = qrUrl,
                title = qrTitle,
                onCopied = {
                    viewModel.markClipboardUrlConsumed(qrUrl)
                    viewModel.showMessage("Link copied")
                },
                onShowMessage = { viewModel.showMessage(it) },
                onDismiss = { viewModel.dismissQrShare() }
            )
        }

        // Fullscreen Video Overlay
        fullscreenPair?.let { (customView, _) ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
            ) {
                AndroidView(
                    factory = { ctx ->
                        FrameLayout(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        }
                    },
                    update = { container ->
                        if (container.childCount != 1 || container.getChildAt(0) !== customView) {
                            container.removeAllViews()
                            (customView.parent as? ViewGroup)?.removeView(customView)
                            container.addView(
                                customView,
                                FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                            )
                        }
                        if (isInPictureInPictureMode || !isInPictureInPictureMode) {
                            customView.requestLayout()
                            container.requestLayout()
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // First-Launch Privacy Policy Consent Prompt (required for Huawei AppGallery Rule 7.5)
        val requiresConsentPopup = com.fevro.browser.BuildConfig.APPGALLERY_EDITION ||
            com.fevro.browser.BuildConfig.CHINA_MAINLAND_EDITION
        if (requiresConsentPopup &&
            state.hasLoadedPreferences &&
            !state.preferences.hasAcceptedPrivacyPolicy &&
            !isInPictureInPictureMode
        ) {
            FirstLaunchPrivacyDialog(
                onAgree = { viewModel.acceptPrivacyPolicy() },
                onDisagreeAndExit = { (context as? Activity)?.finishAffinity() },
                onOpenOnlinePolicy = { url ->
                    viewModel.completeOnboarding()
                    viewModel.navigateActiveTab(url)
                }
            )
        }

        // First-Run 3-Step Onboarding (Welcome, Search engine, One-handed layout)
        AnimatedVisibility(
            visible = state.hasLoadedPreferences &&
                (!requiresConsentPopup || state.preferences.hasAcceptedPrivacyPolicy) &&
                !state.preferences.hasCompletedOnboarding &&
                !isInPictureInPictureMode,
            enter = fadeIn(tween(200)),
            exit = fadeOut(tween(200, easing = FastOutSlowInEasing))
        ) {
            OnboardingScreen(
                isDefaultBrowser = state.isDefaultBrowser,
                searchEngines = state.searchEngines,
                selectedEngineId = state.preferences.defaultSearchEngineId,
                selectedOmniboxPosition = state.preferences.omniboxPosition,
                onRequestSetDefaultBrowser = { requestSetDefaultBrowser() },
                onSelectSearchEngine = { viewModel.selectDefaultSearchEngine(it) },
                onSelectOmniboxPosition = { pos ->
                    viewModel.updatePreferences { it.copy(omniboxPosition = pos) }
                },
                onSkip = { viewModel.skipOnboarding() },
                onFinish = { viewModel.completeOnboarding() }
            )
        }

        if (showPrivacyPolicyDialog) {
            PrivacyPolicyFullDialog(
                onDismiss = { showPrivacyPolicyDialog = false },
                onOpenOnlinePolicy = {
                    showPrivacyPolicyDialog = false
                    viewModel.setOverlay(ActiveOverlay.NONE)
                    viewModel.navigateActiveTab(PrivacyPolicyConfig.PRIVACY_POLICY_URL)
                }
            )
        }

        // Global non-touch-intercepting Eye-Care Night Warmth blue-light overlay
        EyeCareWarmthOverlay(
            enabled = state.preferences.eyeCareFilterEnabled,
            warmthPercent = state.preferences.eyeCareWarmthPercent
        )
    }
}

@Composable
private fun WebErrorCard(
    url: String,
    description: String,
    isSecurityBlocked: Boolean = false,
    securityTitle: String = "",
    canFallbackToHttp: Boolean = false,
    onOpenOverHttp: () -> Unit = {},
    onRetry: () -> Unit,
    onGoHome: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(
                width = 1.dp,
                color = if (isSecurityBlocked) {
                    MaterialTheme.colorScheme.error.copy(alpha = 0.55f)
                } else {
                    MaterialTheme.colorScheme.outlineVariant
                }
            ),
            tonalElevation = 2.dp,
            shadowElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(26.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.error.copy(alpha = 0.14f))
                        .border(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f), CircleShape)
                ) {
                    Icon(
                        imageVector = if (isSecurityBlocked) Icons.Filled.GppBad else Icons.Filled.CloudOff,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(34.dp)
                    )
                }
                Text(
                    text = if (isSecurityBlocked && securityTitle.isNotBlank()) securityTitle else "Page Could Not Load",
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = url,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 2
                )
                Spacer(Modifier.height(6.dp))
                val strings = LocalAppStrings.current
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (isSecurityBlocked) {
                        Button(
                            onClick = onGoHome,
                            modifier = Modifier.testTag("security_back_to_safety_button")
                        ) {
                            Icon(Icons.Filled.Home, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(strings.backToSafety)
                        }
                    } else {
                        OutlinedButton(onClick = onGoHome) {
                            Icon(Icons.Filled.Home, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(strings.startPage)
                        }
                        Button(onClick = onRetry, modifier = Modifier.testTag("error_retry_button")) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(strings.retry)
                        }
                    }
                }
                if (!isSecurityBlocked && canFallbackToHttp) {
                    OutlinedButton(
                        onClick = onOpenOverHttp,
                        modifier = Modifier.testTag("error_open_over_http_button")
                    ) {
                        Text("Open over HTTP (Not secure)")
                    }
                }
            }
        }
    }
}

@Composable
private fun SafeBrowsingWarningScreen(
    threatBadge: String,
    title: String,
    description: String,
    targetUrl: String,
    isCryptoOrScam: Boolean = false,
    flaggedReason: String = "",
    onBackToSafety: () -> Unit,
    onProceedAnyway: () -> Unit
) {
    var showAdvanced by remember(targetUrl) { mutableStateOf(false) }
    val dangerRed = Color(0xFFDC2626)
    val accentColor = if (isCryptoOrScam) Color(0xFFF59E0B) else dangerRed

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF1A070A))
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = Color(0xFF280C11),
            border = BorderStroke(1.5.dp, dangerRed.copy(alpha = 0.72f)),
            shadowElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .testTag("safe_browsing_warning_card")
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(76.dp)
                        .clip(CircleShape)
                        .background(dangerRed.copy(alpha = 0.2f))
                        .border(1.5.dp, accentColor.copy(alpha = 0.65f), CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Filled.GppBad,
                        contentDescription = "Crypto and scam shield warning",
                        tint = if (isCryptoOrScam) Color(0xFFFDE68A) else Color(0xFFFCA5A5),
                        modifier = Modifier.size(38.dp)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(50),
                    color = accentColor.copy(alpha = 0.22f),
                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.55f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Warning,
                            contentDescription = null,
                            tint = if (isCryptoOrScam) Color(0xFFFDE68A) else Color(0xFFFCA5A5),
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = threatBadge.uppercase(),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color(0xFFFFFBEB)
                        )
                    }
                }

                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                    textAlign = TextAlign.Center
                )

                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFFECACA),
                    textAlign = TextAlign.Center
                )

                if (flaggedReason.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = dangerRed.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.42f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Shield,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = flaggedReason,
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFFFEF3C7)
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.Black.copy(alpha = 0.35f),
                    border = BorderStroke(1.dp, dangerRed.copy(alpha = 0.3f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = targetUrl,
                        style = MonoCodeStyle,
                        color = Color(0xFFFCA5A5),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }

                val strings = LocalAppStrings.current
                Button(
                    onClick = onBackToSafety,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = Color(0xFF7F1D1D)
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("safe_browsing_back_to_safety")
                ) {
                    Icon(Icons.Filled.Shield, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(strings.backToSafety, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                }

                TextButton(
                    onClick = { showAdvanced = !showAdvanced },
                    modifier = Modifier.testTag("safe_browsing_advanced_toggle")
                ) {
                    Text(
                        text = if (showAdvanced) "Hide Advanced" else "Advanced",
                        color = Color(0xFFFECACA)
                    )
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        imageVector = if (showAdvanced) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = null,
                        tint = Color(0xFFFECACA),
                        modifier = Modifier.size(18.dp)
                    )
                }

                AnimatedVisibility(visible = showAdvanced) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Fevro's on-device threat guard (and system WebView Safe Browsing where available) flagged signs of phishing, wallet-draining, malware, or spoofing on this address. Continuing may put your wallet, passwords, or personal data at risk.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFFCA5A5),
                            textAlign = TextAlign.Center
                        )
                        OutlinedButton(
                            onClick = onProceedAnyway,
                            border = BorderStroke(1.dp, Color(0xFFFCA5A5).copy(alpha = 0.6f)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("safe_browsing_proceed_anyway")
                        ) {
                            Text(
                                text = "Proceed to site anyway (unsafe)",
                                color = Color(0xFFFEE2E2),
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun openDeviceNetworkSettings(context: android.content.Context) {
    val candidates = buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            add(Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY))
        }
        add(Intent(Settings.ACTION_WIRELESS_SETTINGS))
        add(Intent(Settings.ACTION_WIFI_SETTINGS))
    }
    for (intent in candidates) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val launched = runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
        if (launched) return
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
