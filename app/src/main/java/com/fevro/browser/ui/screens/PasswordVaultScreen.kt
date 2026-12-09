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
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.text.style.TextAlign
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.fevro.browser.util.ImportExportHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.fevro.browser.data.EncryptedPasswordStore
import com.fevro.browser.data.SavedCredential
import com.fevro.browser.ui.theme.MonoCodeStyle
import com.fevro.browser.ui.theme.ShieldEmerald
import kotlin.math.abs
import kotlin.math.roundToInt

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
    var authFailureMessage by remember { mutableStateOf<String?>(null) }

    val legacyConfirmLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            isUserAuthenticated = true
            authFailureMessage = null
        } else {
            authFailureMessage = "Authentication required to access saved passwords."
        }
    }

    fun triggerVaultAuthPrompt() {
        if (!deviceLockConfigured) {
            isUserAuthenticated = true
            return
        }
        authFailureMessage = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                val builder = BiometricPrompt.Builder(context)
                    .setTitle("Unlock Password Vault")
                    .setSubtitle("Verify your identity to view or copy saved passwords")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    builder.setAllowedAuthenticators(
                        BiometricManager.Authenticators.BIOMETRIC_STRONG or
                            BiometricManager.Authenticators.DEVICE_CREDENTIAL
                    )
                } else {
                    @Suppress("DEPRECATION")
                    builder.setDeviceCredentialAllowed(true)
                }
                val prompt = builder.build()
                prompt.authenticate(
                    CancellationSignal(),
                    ContextCompat.getMainExecutor(context),
                    object : BiometricPrompt.AuthenticationCallback() {
                        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                            isUserAuthenticated = true
                            authFailureMessage = null
                        }

                        override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                            authFailureMessage = errString?.toString()?.takeIf { it.isNotBlank() }
                                ?: "Authentication cancelled."
                        }
                    }
                )
            }.onFailure {
                // Fall back to device credential confirmation activity if BiometricPrompt fails
                @Suppress("DEPRECATION")
                val confirmIntent = keyguardManager?.createConfirmDeviceCredentialIntent(
                    "Unlock Password Vault",
                    "Verify your identity to access saved passwords"
                )
                if (confirmIntent != null) {
                    legacyConfirmLauncher.launch(confirmIntent)
                } else {
                    authFailureMessage = "Unable to launch device authentication."
                }
            }
        } else {
            @Suppress("DEPRECATION")
            val confirmIntent = keyguardManager?.createConfirmDeviceCredentialIntent(
                "Unlock Password Vault",
                "Verify your identity to access saved passwords"
            )
            if (confirmIntent != null) {
                legacyConfirmLauncher.launch(confirmIntent)
            } else {
                authFailureMessage = "Unable to launch device authentication."
            }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, deviceLockConfigured) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && deviceLockConfigured) {
                isUserAuthenticated = false
                authFailureMessage = null
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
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
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Close Password Vault")
                            }
                            Text(
                                text = "Password Vault",
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold)
                            )
                        }
                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        )
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                    tonalElevation = 0.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(72.dp)
                                .clip(CircleShape)
                                .background(ShieldEmerald.copy(alpha = 0.14f))
                                .border(1.dp, ShieldEmerald.copy(alpha = 0.35f), CircleShape)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Fingerprint,
                                contentDescription = null,
                                tint = ShieldEmerald,
                                modifier = Modifier.size(36.dp)
                            )
                        }
                        Text(
                            text = "Vault Locked",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = authFailureMessage
                                ?: "Use biometrics or your device PIN/pattern to unlock your saved credentials.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Button(
                            onClick = { triggerVaultAuthPrompt() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("password_vault_unlock_button")
                        ) {
                            Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Unlock Vault")
                        }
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
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Close Password Vault")
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Password Vault",
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold)
                            )
                            Text(
                                text = "${credentials.size} saved • AES-256 local",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(
                            onClick = { showAddDialog = true },
                            enabled = !isVaultLocked,
                            shape = RoundedCornerShape(50),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            modifier = Modifier
                                .padding(end = 2.dp)
                                .testTag("password_vault_add_button")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add", style = MaterialTheme.typography.labelMedium)
                        }
                        Box {
                            IconButton(
                                onClick = { showVaultOverflowMenu = true },
                                enabled = !isVaultLocked,
                                modifier = Modifier.testTag("password_vault_overflow")
                            ) {
                                Icon(
                                    Icons.Filled.MoreVert,
                                    contentDescription = "Import, export, or clear passwords",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            DropdownMenu(
                                expanded = showVaultOverflowMenu,
                                onDismissRequest = { showVaultOverflowMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Import Passwords (Chrome / Firefox CSV)") },
                                    leadingIcon = { Icon(Icons.Filled.FileUpload, contentDescription = null) },
                                    onClick = {
                                        showVaultOverflowMenu = false
                                        importCsvLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain", "*/*"))
                                    },
                                    modifier = Modifier.testTag("password_vault_import_csv")
                                )
                                DropdownMenuItem(
                                    text = { Text("Export Passwords (CSV)") },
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
                                        text = { Text("Clear All Passwords") },
                                        leadingIcon = { Icon(Icons.Filled.DeleteSweep, contentDescription = null) },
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
                            title = { Text("Export Passwords as CSV?") },
                            text = {
                                Text("Your exported CSV file is Chrome/Firefox compatible and contains readable passwords. Keep it safe and delete it after importing into another browser.")
                            },
                            confirmButton = {
                                Button(
                                    onClick = {
                                        showExportConfirm = false
                                        exportCsvLauncher.launch("fevro-passwords.csv")
                                    },
                                    modifier = Modifier.testTag("password_vault_export_confirm")
                                ) {
                                    Text("Export CSV")
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { showExportConfirm = false }) {
                                    Text("Cancel")
                                }
                            }
                        )
                    }

                    // Clean Pill Search Bar
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .padding(bottom = 10.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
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
                                    .testTag("password_vault_search"),
                                decorationBox = { inner ->
                                    if (searchQuery.isEmpty()) {
                                        Text(
                                            text = "Search sites or usernames...",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    inner()
                                }
                            )
                            if (searchQuery.isNotEmpty()) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Clear search",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clickable { searchQuery = "" }
                                )
                            }
                        }
                    }
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (isVaultLocked) {
                item(key = "vault_error_banner") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("password_vault_error_banner")
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Encrypted Vault Unavailable",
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
                                    Text("Retry Unlock")
                                }
                                if (isVaultCorrupted) {
                                    OutlinedButton(
                                        onClick = { showResetVaultConfirm = true },
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            contentColor = MaterialTheme.colorScheme.error
                                        ),
                                        modifier = Modifier.testTag("password_vault_reset_button")
                                    ) {
                                        Text("Reset Vault")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Local-only AES-256 info strip
            item(key = "vault_security_badge") {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = null,
                            tint = ShieldEmerald,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Stored exclusively on this device with Android EncryptedSharedPreferences (AES-256-GCM). Never synced to the cloud.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (filtered.isEmpty()) {
                item(key = "vault_empty_state") {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                        tonalElevation = 0.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(ShieldEmerald.copy(alpha = 0.12f))
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Key,
                                    contentDescription = null,
                                    tint = ShieldEmerald,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                            Text(
                                text = if (searchQuery.isBlank()) "Your Local Vault is Ready" else "No Matching Logins",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = if (searchQuery.isBlank()) {
                                    "Sign in on any website to save credentials automatically, or add a login manually with the strong password generator."
                                } else {
                                    "Try another site name or username."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            if (searchQuery.isBlank()) {
                                Button(onClick = { showAddDialog = true }) {
                                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Add Login Manually")
                                }
                            }
                        }
                    }
                }
            } else {
                items(filtered, key = { it.id }) { cred ->
                    CredentialCard(
                        credential = cred,
                        onCopyUsername = {
                            clipboard.setText(AnnotatedString(cred.username))
                            onCopiedMessage("Copied username")
                        },
                        onCopyPassword = {
                            copySensitivePasswordToClipboard(context, cred.password)
                            onCopiedMessage("Copied password (clears in 45s)")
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
                        text = "Never Save Sites (${neverSaveHosts.size})",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
                item(key = "never_save_card") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(8.dp)) {
                            neverSaveHosts.sorted().forEachIndexed { idx, host ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = host,
                                        style = MonoCodeStyle,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(onClick = { onRemoveNeverSaveHost(host) }) {
                                        Icon(
                                            Icons.Filled.Delete,
                                            contentDescription = "Allow saving for $host",
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                if (idx < neverSaveHosts.size - 1) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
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
            title = { Text("Reset encrypted vault?") },
            text = {
                Text(
                    "This will permanently erase the unreadable encrypted key store and create a fresh empty vault. Previously saved passwords cannot be recovered."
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
                    Text("Reset Vault")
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
            title = { Text("Delete All Saved Passwords?") },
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
    onCopyUsername: () -> Unit,
    onCopyPassword: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onOpenSite: () -> Unit
) {
    var passwordVisible by remember(credential.id) { mutableStateOf(false) }

    val palette = listOf(
        Color(0xFF2563EB) to Color(0xFF60A5FA),
        Color(0xFF059669) to Color(0xFF34D399),
        Color(0xFF7C3AED) to Color(0xFFA78BFA),
        Color(0xFFD97706) to Color(0xFFFBBF24),
        Color(0xFFE11D48) to Color(0xFFFB7185),
        Color(0xFF0891B2) to Color(0xFF22D3EE)
    )
    val (c1, c2) = palette[abs(credential.host.hashCode()) % palette.size]
    val initial = credential.host.firstOrNull()?.uppercaseChar()?.toString() ?: "K"

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("credential_card_${credential.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(Brush.linearGradient(listOf(c1.copy(alpha = 0.22f), c2.copy(alpha = 0.14f))))
                ) {
                    Text(
                        text = initial,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = c1
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = credential.host,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = credential.username.ifBlank { "(No username)" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onOpenSite, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.Filled.OpenInNew, contentDescription = "Open website", modifier = Modifier.size(19.dp))
                }
                IconButton(onClick = onEdit, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.Filled.Edit, contentDescription = "Edit credential", modifier = Modifier.size(19.dp))
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(38.dp)) {
                    Icon(
                        Icons.Filled.Delete,
                        contentDescription = "Delete credential",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }

            // Password Preview & Quick Copy Strip
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = if (passwordVisible) credential.password else "•".repeat(credential.password.length.coerceIn(8, 16)),
                        style = MonoCodeStyle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { passwordVisible = !passwordVisible },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = if (passwordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                            contentDescription = if (passwordVisible) "Hide password" else "Show password",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    if (credential.username.isNotBlank()) {
                        IconButton(onClick = onCopyUsername, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Filled.Person, contentDescription = "Copy username", modifier = Modifier.size(18.dp))
                        }
                    }
                    IconButton(onClick = onCopyPassword, modifier = Modifier.size(36.dp)) {
                        Icon(
                            Icons.Filled.ContentCopy,
                            contentDescription = "Copy password",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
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
        title = { Text(if (existing == null) "Add Encrypted Login" else "Edit Login") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = host,
                    onValueChange = { host = it },
                    label = { Text("Website (e.g. github.com)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vault_dialog_host")
                )
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("Username or Email") },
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

                // Built-in Strong Password Generator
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
            // On Android 10+, reading primaryClip text while backgrounded returns null and triggers
            // clipboard-access notifications; check the clip description label instead so passwords
            // still clear reliably after 45s without wiping unrelated clips copied by the user.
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
    sensitiveClipboardHandler.postDelayed(clearTask, 45_000L)
}
