package com.fevro.browser.ui.screens

import android.app.Activity
import android.app.KeyguardManager
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import android.os.PersistableBundle
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.fevro.browser.autofill.AutofillPolicyStore
import com.fevro.browser.data.EncryptedPasswordStore
import com.fevro.browser.data.SavedCredential
import com.fevro.browser.ui.theme.MonoCodeStyle
import com.fevro.browser.ui.theme.ShieldEmerald
import com.fevro.browser.util.ImportExportHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Controls the Password Vault auto-lock grace window so users switching apps briefly
 * (for example, to copy a 2FA code) are not forced to re-authenticate immediately.
 */
object VaultLockPolicy {
    const val GRACE_WINDOW_MS = 30_000L

    fun shouldRelockOnResume(
        backgroundedElapsedMs: Long?,
        nowElapsedMs: Long,
        graceWindowMs: Long = GRACE_WINDOW_MS
    ): Boolean {
        if (backgroundedElapsedMs == null) return false
        val elapsed = nowElapsedMs - backgroundedElapsedMs
        return elapsed < 0L || elapsed >= graceWindowMs
    }
}

@Composable
fun PasswordVaultScreen(
    credentials: List<SavedCredential>,
    neverSaveHosts: Set<String>,
    vaultError: String? = null,
    isVaultCorrupted: Boolean = false,
    onRetryUnlock: () -> Unit = {},
    onResetVault: () -> Unit = {},
    onSaveCredential: (host: String, username: String, password: String, existingId: String?) -> Unit,
    onDeleteCredential: (String) -> Unit,
    onRemoveNeverSaveHost: (String) -> Unit,
    onClearAll: () -> Unit,
    onImportPasswordsCsv: (String) -> Unit = {},
    onExportPasswordsCsv: () -> String = { "" },
    onOpenUrl: (String) -> Unit,
    onCopiedMessage: (String) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val keyguardManager = remember(context) {
        context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
    }
    val deviceLockConfigured = remember(keyguardManager) {
        runCatching { keyguardManager?.isDeviceSecure == true }.getOrDefault(false)
    }
    var isUserAuthenticated by remember(deviceLockConfigured) { mutableStateOf(!deviceLockConfigured) }
    var lastBackgroundedElapsedMs by remember { mutableStateOf<Long?>(null) }
    var authFailureMessage by remember { mutableStateOf<String?>(null) }
    var pendingCsvExportAfterAuth by remember { mutableStateOf(false) }
    var activeAuthCancellation by remember { mutableStateOf<CancellationSignal?>(null) }
    var onExportReauthSuccess by remember { mutableStateOf<(() -> Unit)?>(null) }

    val legacyConfirmLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            isUserAuthenticated = true
            authFailureMessage = null
            if (pendingCsvExportAfterAuth) {
                pendingCsvExportAfterAuth = false
                onExportReauthSuccess?.invoke()
                onExportReauthSuccess = null
            }
        } else {
            pendingCsvExportAfterAuth = false
            onExportReauthSuccess = null
            authFailureMessage = "Authentication required to access saved passwords."
        }
    }

    fun cancelActiveAuthPrompt() {
        runCatching { activeAuthCancellation?.cancel() }
        activeAuthCancellation = null
    }

    fun triggerVaultAuthPrompt(forCsvExport: Boolean = false, onExportAuthorized: (() -> Unit)? = null) {
        if (!deviceLockConfigured) {
            isUserAuthenticated = true
            if (forCsvExport) {
                onExportAuthorized?.invoke()
            }
            return
        }
        cancelActiveAuthPrompt()
        pendingCsvExportAfterAuth = forCsvExport
        onExportReauthSuccess = onExportAuthorized
        authFailureMessage = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                val builder = BiometricPrompt.Builder(context)
                    .setTitle(if (forCsvExport) "Confirm Export" else "Unlock Password Manager")
                    .setSubtitle(
                        if (forCsvExport) "Verify your identity before exporting passwords"
                        else "Verify your identity to view or copy saved passwords"
                    )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    builder.setAllowedAuthenticators(
                        BiometricManager.Authenticators.BIOMETRIC_STRONG or
                            BiometricManager.Authenticators.DEVICE_CREDENTIAL
                    )
                } else {
                    @Suppress("DEPRECATION")
                    builder.setDeviceCredentialAllowed(true)
                }
                val cancellation = CancellationSignal()
                activeAuthCancellation = cancellation
                val prompt = builder.build()
                prompt.authenticate(
                    cancellation,
                    ContextCompat.getMainExecutor(context),
                    object : BiometricPrompt.AuthenticationCallback() {
                        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                            if (activeAuthCancellation === cancellation) activeAuthCancellation = null
                            isUserAuthenticated = true
                            authFailureMessage = null
                            if (pendingCsvExportAfterAuth) {
                                pendingCsvExportAfterAuth = false
                                onExportReauthSuccess?.invoke()
                                onExportReauthSuccess = null
                            }
                        }

                        override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                            if (activeAuthCancellation === cancellation) activeAuthCancellation = null
                            pendingCsvExportAfterAuth = false
                            onExportReauthSuccess = null
                            authFailureMessage = errString?.toString()?.takeIf { it.isNotBlank() }
                                ?: "Authentication cancelled."
                        }
                    }
                )
            }.onFailure {
                activeAuthCancellation = null
                @Suppress("DEPRECATION")
                val confirmIntent = keyguardManager?.createConfirmDeviceCredentialIntent(
                    if (forCsvExport) "Confirm Export" else "Unlock Password Manager",
                    if (forCsvExport) "Verify your identity before exporting passwords"
                    else "Verify your identity to access saved passwords"
                )
                if (confirmIntent != null) {
                    legacyConfirmLauncher.launch(confirmIntent)
                } else {
                    pendingCsvExportAfterAuth = false
                    onExportReauthSuccess = null
                    authFailureMessage = "Unable to launch device authentication."
                }
            }
        } else {
            @Suppress("DEPRECATION")
            val confirmIntent = keyguardManager?.createConfirmDeviceCredentialIntent(
                if (forCsvExport) "Confirm Export" else "Unlock Password Manager",
                if (forCsvExport) "Verify your identity before exporting passwords"
                else "Verify your identity to access saved passwords"
            )
            if (confirmIntent != null) {
                legacyConfirmLauncher.launch(confirmIntent)
            } else {
                pendingCsvExportAfterAuth = false
                onExportReauthSuccess = null
                authFailureMessage = "Unable to launch device authentication."
            }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, deviceLockConfigured) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    if (deviceLockConfigured) {
                        cancelActiveAuthPrompt()
                        pendingCsvExportAfterAuth = false
                        onExportReauthSuccess = null
                        if (isUserAuthenticated && lastBackgroundedElapsedMs == null) {
                            lastBackgroundedElapsedMs = SystemClock.elapsedRealtime()
                        }
                    }
                }
                Lifecycle.Event.ON_RESUME -> {
                    if (deviceLockConfigured && isUserAuthenticated && lastBackgroundedElapsedMs != null) {
                        val shouldRelock = VaultLockPolicy.shouldRelockOnResume(
                            backgroundedElapsedMs = lastBackgroundedElapsedMs,
                            nowElapsedMs = SystemClock.elapsedRealtime()
                        )
                        lastBackgroundedElapsedMs = null
                        if (shouldRelock) {
                            isUserAuthenticated = false
                            authFailureMessage = null
                            triggerVaultAuthPrompt()
                        }
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            cancelActiveAuthPrompt()
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(deviceLockConfigured) {
        if (deviceLockConfigured && !isUserAuthenticated) {
            triggerVaultAuthPrompt()
        }
    }

    if (!isUserAuthenticated) {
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
                                modifier = Modifier.testTag("password_vault_locked_close")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Close Password Manager")
                            }
                            Text(
                                text = "Password Manager",
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold)
                            )
                        }
                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                        )
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(ShieldEmerald.copy(alpha = 0.12f))
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Fingerprint,
                            contentDescription = null,
                            tint = ShieldEmerald,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                    Text(
                        text = "Password Manager locked",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = authFailureMessage ?: "Verify your identity to continue.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(4.dp))
                    Button(
                        onClick = { triggerVaultAuthPrompt() },
                        shape = RoundedCornerShape(50),
                        contentPadding = PaddingValues(horizontal = 28.dp, vertical = 14.dp),
                        modifier = Modifier
                            .height(50.dp)
                            .testTag("password_vault_unlock_button")
                    ) {
                        Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Unlock")
                    }
                }
            }
        }
        return
    }

    val coroutineScope = rememberCoroutineScope()
    var searchQuery by remember { mutableStateOf("") }
    var editingCredential by remember { mutableStateOf<SavedCredential?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var showResetVaultConfirm by remember { mutableStateOf(false) }
    var showVaultOverflowMenu by remember { mutableStateOf(false) }
    var showExportConfirm by remember { mutableStateOf(false) }
    val isVaultLocked = !vaultError.isNullOrBlank()

    val importCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                val csv = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.use { stream ->
                            ImportExportHelper.readUtf8Bounded(stream)
                        }
                    }.getOrNull()
                }
                if (csv != null) {
                    onImportPasswordsCsv(csv)
                } else {
                    onCopiedMessage("Could not read CSV file (or file exceeds 5 MB limit)")
                }
            }
        }
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                val content = onExportPasswordsCsv()
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(content.toByteArray(Charsets.UTF_8))
                        }
                        true
                    }.getOrDefault(false)
                }
                onCopiedMessage(if (ok) "Exported ${credentials.size} passwords to CSV" else "Could not export passwords")
            }
        }
    }

    val filtered = remember(credentials, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) credentials
        else credentials.filter {
            it.host.contains(q, ignoreCase = true) ||
                it.username.contains(q, ignoreCase = true) ||
                it.originUrl.contains(q, ignoreCase = true)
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
                            modifier = Modifier.testTag("password_vault_close")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Close Password Manager")
                        }
                        Text(
                            text = "Password Manager",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { showAddDialog = true },
                            enabled = !isVaultLocked,
                            modifier = Modifier.testTag("password_vault_add_button")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = "Add password")
                        }
                        Box {
                            IconButton(
                                onClick = { showVaultOverflowMenu = true },
                                enabled = !isVaultLocked,
                                modifier = Modifier.testTag("password_vault_overflow")
                            ) {
                                Icon(
                                    Icons.Filled.MoreVert,
                                    contentDescription = "More options",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            DropdownMenu(
                                expanded = showVaultOverflowMenu,
                                onDismissRequest = { showVaultOverflowMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Import CSV") },
                                    leadingIcon = { Icon(Icons.Filled.FileUpload, contentDescription = null) },
                                    onClick = {
                                        showVaultOverflowMenu = false
                                        importCsvLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain", "*/*"))
                                    },
                                    modifier = Modifier.testTag("password_vault_import_csv")
                                )
                                DropdownMenuItem(
                                    text = { Text("Export CSV") },
                                    leadingIcon = { Icon(Icons.Filled.FileDownload, contentDescription = null) },
                                    enabled = credentials.isNotEmpty(),
                                    onClick = {
                                        showVaultOverflowMenu = false
                                        showExportConfirm = true
                                    },
                                    modifier = Modifier.testTag("password_vault_export_csv")
                                )
                                if (credentials.isNotEmpty()) {
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        text = { Text("Clear all", color = MaterialTheme.colorScheme.error) },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Filled.DeleteSweep,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.error
                                            )
                                        },
                                        onClick = {
                                            showVaultOverflowMenu = false
                                            showClearConfirm = true
                                        },
                                        modifier = Modifier.testTag("password_vault_clear_all")
                                    )
                                }
                            }
                        }
                    }

                    if (showExportConfirm) {
                        AlertDialog(
                            onDismissRequest = { showExportConfirm = false },
                            title = { Text("Export passwords?") },
                            text = {
                                Text(
                                    if (deviceLockConfigured) {
                                        "The exported CSV file contains readable passwords. You'll be asked to confirm your identity first. Keep the file safe and delete it after importing."
                                    } else {
                                        "The exported CSV file contains readable passwords. Keep it safe and delete it after importing."
                                    }
                                )
                            },
                            confirmButton = {
                                Button(
                                    onClick = {
                                        showExportConfirm = false
                                        triggerVaultAuthPrompt(forCsvExport = true) {
                                            exportCsvLauncher.launch("fevro-passwords.csv")
                                        }
                                    },
                                    modifier = Modifier.testTag("password_vault_export_confirm")
                                ) {
                                    Text("Export")
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { showExportConfirm = false }) {
                                    Text("Cancel")
                                }
                            }
                        )
                    }

                    // Android System-Wide Autofill Provider Card (API 26+)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !isVaultLocked) {
                        val autofillManager = remember(context) {
                            context.getSystemService(android.view.autofill.AutofillManager::class.java)
                        }
                        var isSystemAutofillEnabled by remember {
                            mutableStateOf(runCatching { autofillManager?.hasEnabledAutofillServices() == true }.getOrDefault(false))
                        }
                        DisposableEffect(lifecycleOwner, autofillManager) {
                            val obs = LifecycleEventObserver { _, event ->
                                if (event == Lifecycle.Event.ON_RESUME) {
                                    isSystemAutofillEnabled = runCatching {
                                        autofillManager?.hasEnabledAutofillServices() == true
                                    }.getOrDefault(false)
                                }
                            }
                            lifecycleOwner.lifecycle.addObserver(obs)
                            onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
                        }
                        var requireAutofillAuth by remember {
                            mutableStateOf(AutofillPolicyStore.isRequireAuthEnabled(context))
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .padding(bottom = 10.dp)
                                .testTag("password_vault_system_autofill_card")
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Key,
                                        contentDescription = null,
                                        tint = if (isSystemAutofillEnabled) ShieldEmerald else MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (isSystemAutofillEnabled) "System Autofill Active" else "Use Fevro in Other Apps",
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (isSystemAutofillEnabled) "Fills saved HTTPS logins across Android" else "Enable Fevro as your Android autofill service",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    TextButton(
                                        onClick = {
                                            runCatching {
                                                val intent = android.content.Intent(
                                                    android.provider.Settings.ACTION_REQUEST_SET_AUTOFILL_SERVICE
                                                ).apply {
                                                    data = android.net.Uri.parse("package:${context.packageName}")
                                                }
                                                context.startActivity(intent)
                                            }.onFailure {
                                                onCopiedMessage("Open Android Settings → Autofill service to enable Fevro")
                                            }
                                        },
                                        modifier = Modifier.testTag("password_vault_enable_system_autofill_button")
                                    ) {
                                        Text(if (isSystemAutofillEnabled) "Manage" else "Enable")
                                    }
                                }
                                if (isSystemAutofillEnabled && deviceLockConfigured) {
                                    HorizontalDivider(
                                        thickness = 0.5.dp,
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                        modifier = Modifier.padding(horizontal = 12.dp)
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                val next = !requireAutofillAuth
                                                requireAutofillAuth = next
                                                AutofillPolicyStore.setRequireAuthEnabled(context, next)
                                            }
                                            .padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Fingerprint,
                                            contentDescription = null,
                                            tint = if (requireAutofillAuth) ShieldEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Require device lock for autofill",
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium)
                                            )
                                            Text(
                                                text = "Ask for fingerprint or PIN before filling logins in other apps",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Switch(
                                            checked = requireAutofillAuth,
                                            onCheckedChange = { checked ->
                                                requireAutofillAuth = checked
                                                AutofillPolicyStore.setRequireAuthEnabled(context, checked)
                                            },
                                            modifier = Modifier.testTag("password_vault_autofill_require_auth_switch")
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Show search only when there are enough entries to search or a query is active
                    if (credentials.size > 3 || searchQuery.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .padding(bottom = 10.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Search,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                BasicTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                                        color = MaterialTheme.colorScheme.onSurface
                                    ),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(vertical = 8.dp)
                                        .testTag("password_vault_search"),
                                    decorationBox = { inner ->
                                        if (searchQuery.isEmpty()) {
                                            Text(
                                                text = "Search passwords",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        inner()
                                    }
                                )
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = "Clear search",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                } else {
                                    Spacer(Modifier.width(10.dp))
                                }
                            }
                        }
                    }
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                    )
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (isVaultLocked) {
                item(key = "vault_error_banner") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("password_vault_error_banner")
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Password Manager unavailable",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Text(
                                text = vaultError.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = onRetryUnlock,
                                    modifier = Modifier.testTag("password_vault_retry_unlock")
                                ) {
                                    Text("Retry")
                                }
                                if (isVaultCorrupted) {
                                    OutlinedButton(
                                        onClick = { showResetVaultConfirm = true },
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            contentColor = MaterialTheme.colorScheme.error
                                        ),
                                        modifier = Modifier.testTag("password_vault_reset_button")
                                    ) {
                                        Text("Reset")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (!deviceLockConfigured && !isVaultLocked) {
                item(key = "vault_device_lock_warning") {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("password_vault_no_device_lock_warning")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Tip: Set a screen lock (PIN, pattern, or biometrics) in Android Settings to require verification before opening saved passwords.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
            }

            if (filtered.isEmpty()) {
                item(key = "vault_empty_state") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 64.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(ShieldEmerald.copy(alpha = 0.12f))
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Key,
                                contentDescription = null,
                                tint = ShieldEmerald,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        Text(
                            text = if (searchQuery.isBlank()) "No saved passwords" else "No matching logins",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = if (searchQuery.isBlank()) {
                                "Saved logins stay encrypted on this device."
                            } else {
                                "Try a different site or username."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        if (searchQuery.isBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Button(
                                onClick = { showAddDialog = true },
                                shape = RoundedCornerShape(50),
                                contentPadding = PaddingValues(horizontal = 22.dp, vertical = 12.dp)
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Add password")
                            }
                        }
                    }
                }
            } else {
                val passwordCounts = credentials.groupingBy { it.password }.eachCount()
                items(filtered, key = { it.id }) { cred ->
                    val isWeak = EncryptedPasswordStore.isWeakPassword(cred.password)
                    val isReused = (passwordCounts[cred.password] ?: 0) > 1
                    CredentialCard(
                        credential = cred,
                        isWeak = isWeak,
                        isReused = isReused,
                        onCopyUsername = {
                            clipboard.setText(AnnotatedString(cred.username))
                            onCopiedMessage("Copied username")
                        },
                        onCopyPassword = {
                            copySensitivePasswordToClipboard(context, cred.password)
                            onCopiedMessage("Copied password (clears in 30s)")
                        },
                        onEdit = { editingCredential = cred },
                        onDelete = { onDeleteCredential(cred.id) },
                        onOpenSite = {
                            onOpenUrl(cred.originUrl.ifBlank { "https://${cred.host}" })
                        }
                    )
                }
            }

            if (neverSaveHosts.isNotEmpty()) {
                item(key = "never_save_header") {
                    Text(
                        text = "Never save",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 12.dp, start = 4.dp)
                    )
                }
                item(key = "never_save_card") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column {
                            neverSaveHosts.sorted().forEachIndexed { idx, host ->
                                if (idx > 0) {
                                    HorizontalDivider(
                                        thickness = 0.5.dp,
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                        modifier = Modifier.padding(horizontal = 14.dp)
                                    )
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = host,
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    IconButton(onClick = { onRemoveNeverSaveHost(host) }) {
                                        Icon(
                                            Icons.Filled.Delete,
                                            contentDescription = "Allow saving for $host",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(20.dp)) }
        }
    }

    if (showResetVaultConfirm) {
        AlertDialog(
            onDismissRequest = { showResetVaultConfirm = false },
            title = { Text("Reset password storage?") },
            text = {
                Text(
                    "This will permanently erase the unreadable encrypted key store and start fresh. Previously saved passwords cannot be recovered."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showResetVaultConfirm = false
                        onResetVault()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("password_vault_confirm_reset")
                ) {
                    Text("Reset")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetVaultConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showAddDialog) {
        AddOrEditCredentialDialog(
            existing = null,
            onDismiss = { showAddDialog = false },
            onSave = { host, user, pass ->
                onSaveCredential(host, user, pass, null)
                showAddDialog = false
            }
        )
    }

    editingCredential?.let { target ->
        AddOrEditCredentialDialog(
            existing = target,
            onDismiss = { editingCredential = null },
            onSave = { host, user, pass ->
                onSaveCredential(host, user, pass, target.id)
                editingCredential = null
            }
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("Delete all saved passwords?") },
            text = { Text("This permanently removes all ${credentials.size} encrypted credentials from this device.") },
            confirmButton = {
                Button(
                    onClick = {
                        showClearConfirm = false
                        onClearAll()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete All")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun CredentialCard(
    credential: SavedCredential,
    isWeak: Boolean = false,
    isReused: Boolean = false,
    onCopyUsername: () -> Unit,
    onCopyPassword: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onOpenSite: () -> Unit
) {
    var expanded by remember(credential.id) { mutableStateOf(false) }
    var passwordVisible by remember(credential.id) { mutableStateOf(false) }
    var showRowMenu by remember(credential.id) { mutableStateOf(false) }

    // Automatically re-mask revealed passwords after 15 seconds to reduce shoulder-surfing risk.
    LaunchedEffect(passwordVisible) {
        if (passwordVisible) {
            delay(15_000L)
            passwordVisible = false
        }
    }

    val palette = listOf(
        Color(0xFF2563EB),
        Color(0xFF059669),
        Color(0xFF7C3AED),
        Color(0xFFD97706),
        Color(0xFFE11D48),
        Color(0xFF0891B2)
    )
    val accent = palette[abs(credential.host.hashCode()) % palette.size]
    val initial = credential.host.firstOrNull()?.uppercaseChar()?.toString() ?: "K"

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable { expanded = !expanded }
            .testTag("credential_card_${credential.id}")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 2.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(accent.copy(alpha = 0.14f))
                ) {
                    Text(
                        text = initial,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = accent
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = credential.host,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isWeak || isReused) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (isWeak) {
                                    MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.75f)
                                } else {
                                    MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.75f)
                                }
                            ) {
                                Text(
                                    text = if (isWeak) "Weak" else "Reused",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (isWeak) {
                                        MaterialTheme.colorScheme.onErrorContainer
                                    } else {
                                        MaterialTheme.colorScheme.onTertiaryContainer
                                    },
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                    if (credential.username.isNotBlank()) {
                        Text(
                            text = credential.username,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(onClick = onCopyPassword) {
                    Icon(
                        Icons.Filled.ContentCopy,
                        contentDescription = "Copy password",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(19.dp)
                    )
                }
                Box {
                    IconButton(onClick = { showRowMenu = true }) {
                        Icon(
                            Icons.Filled.MoreVert,
                            contentDescription = "Login options",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = showRowMenu,
                        onDismissRequest = { showRowMenu = false }
                    ) {
                        if (credential.username.isNotBlank()) {
                            DropdownMenuItem(
                                text = { Text("Copy username") },
                                leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null) },
                                onClick = {
                                    showRowMenu = false
                                    onCopyUsername()
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(if (passwordVisible && expanded) "Hide password" else "Show password") },
                            leadingIcon = {
                                Icon(
                                    if (passwordVisible && expanded) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = null
                                )
                            },
                            onClick = {
                                showRowMenu = false
                                if (!expanded) {
                                    expanded = true
                                    passwordVisible = true
                                } else {
                                    passwordVisible = !passwordVisible
                                }
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Open site") },
                            leadingIcon = { Icon(Icons.Filled.OpenInNew, contentDescription = null) },
                            onClick = {
                                showRowMenu = false
                                onOpenSite()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Edit") },
                            leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                            onClick = {
                                showRowMenu = false
                                onEdit()
                            }
                        )
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                            leadingIcon = {
                                Icon(
                                    Icons.Filled.Delete,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error
                                )
                            },
                            onClick = {
                                showRowMenu = false
                                onDelete()
                            }
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column {
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                        modifier = Modifier.padding(horizontal = 14.dp)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (passwordVisible) credential.password else "•".repeat(credential.password.length.coerceIn(8, 16)),
                            style = MonoCodeStyle,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            Icon(
                                imageVector = if (passwordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = if (passwordVisible) "Hide password" else "Show password",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        if (credential.username.isNotBlank()) {
                            IconButton(onClick = onCopyUsername) {
                                Icon(
                                    Icons.Filled.Person,
                                    contentDescription = "Copy username",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                        IconButton(onClick = onEdit) {
                            Icon(
                                Icons.Filled.Edit,
                                contentDescription = "Edit login",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddOrEditCredentialDialog(
    existing: SavedCredential?,
    onDismiss: () -> Unit,
    onSave: (host: String, username: String, password: String) -> Unit
) {
    var host by remember { mutableStateOf(existing?.host.orEmpty()) }
    var username by remember { mutableStateOf(existing?.username.orEmpty()) }
    var password by remember { mutableStateOf(existing?.password.orEmpty()) }
    var showPassword by remember { mutableStateOf(existing == null) }
    var genLength by remember { mutableFloatStateOf(18f) }
    var useUpper by remember { mutableStateOf(true) }
    var useDigits by remember { mutableStateOf(true) }
    var useSymbols by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add password" else "Edit password") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = host,
                    onValueChange = { host = it },
                    label = { Text("Website") },
                    placeholder = { Text("example.com") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vault_dialog_host")
                )
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("Username") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vault_dialog_username")
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password") },
                    singleLine = true,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = "Toggle password visibility"
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vault_dialog_password")
                )

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Generator (${genLength.roundToInt()} chars)",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                            )
                            TextButton(
                                onClick = {
                                    password = EncryptedPasswordStore.generateStrongPassword(
                                        length = genLength.roundToInt(),
                                        includeUppercase = useUpper,
                                        includeDigits = useDigits,
                                        includeSymbols = useSymbols
                                    )
                                    showPassword = true
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier.testTag("vault_generate_password_button")
                            ) {
                                Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Generate")
                            }
                        }
                        Slider(
                            value = genLength,
                            onValueChange = { genLength = it },
                            valueRange = 12f..32f,
                            steps = 19
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = useUpper,
                                onClick = { useUpper = !useUpper },
                                label = { Text("A-Z", style = MaterialTheme.typography.labelSmall) }
                            )
                            FilterChip(
                                selected = useDigits,
                                onClick = { useDigits = !useDigits },
                                label = { Text("0-9", style = MaterialTheme.typography.labelSmall) }
                            )
                            FilterChip(
                                selected = useSymbols,
                                onClick = { useSymbols = !useSymbols },
                                label = { Text("!@#", style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(host, username, password) },
                enabled = host.isNotBlank() && password.isNotBlank(),
                modifier = Modifier.testTag("vault_dialog_save")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

private const val SENSITIVE_PASSWORD_CLIP_LABEL = "Fevro Sensitive Password"
private val sensitiveClipboardHandler = Handler(Looper.getMainLooper())
private var pendingClipboardClearRunnable: Runnable? = null

private fun copySensitivePasswordToClipboard(context: Context, password: String) {
    val appCtx = context.applicationContext
    val cm = appCtx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    val clip = ClipData.newPlainText(SENSITIVE_PASSWORD_CLIP_LABEL, password).apply {
        val extras = PersistableBundle().apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
            } else {
                putBoolean("android.content.extra.IS_SENSITIVE", true)
            }
        }
        description.extras = extras
    }
    cm.setPrimaryClip(clip)

    pendingClipboardClearRunnable?.let { sensitiveClipboardHandler.removeCallbacks(it) }
    val clearTask = Runnable {
        runCatching {
            val desc = cm.primaryClipDescription
            val isStillOurPasswordClip = desc == null || desc.label?.toString() == SENSITIVE_PASSWORD_CLIP_LABEL
            if (isStillOurPasswordClip) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    cm.clearPrimaryClip()
                } else {
                    cm.setPrimaryClip(ClipData.newPlainText("", ""))
                }
            }
        }
    }
    pendingClipboardClearRunnable = clearTask
    sensitiveClipboardHandler.postDelayed(clearTask, 30_000L)
}
