package com.fevro.browser.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Feedback
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fevro.browser.R
import com.fevro.browser.data.BrowserPreferencesState
import com.fevro.browser.data.DarkWebpageMode
import com.fevro.browser.data.FilterRuleEntity
import com.fevro.browser.data.FilterSubscriptionEntity
import com.fevro.browser.data.FilterUpdateCadence
import com.fevro.browser.data.ImageLoadingPolicy
import com.fevro.browser.data.ShieldAllowlistEntity
import com.fevro.browser.data.StartupBehavior
import com.fevro.browser.data.TabOpenPosition
import com.fevro.browser.data.ThemeMode
import com.fevro.browser.data.UserAgentProfile
import com.fevro.browser.data.WebCacheMode
import com.fevro.browser.engine.SwiftShieldEngine
import com.fevro.browser.localization.AppLanguage
import com.fevro.browser.localization.LocalAppStrings
import com.fevro.browser.ui.theme.MonoCodeStyle
import com.fevro.browser.ui.theme.ShieldEmerald
import com.fevro.browser.util.ImportExportHelper
import com.fevro.browser.util.SettingsBackupHelper
import com.fevro.browser.viewmodel.SearchEngine
import com.fevro.browser.viewmodel.SettingsSection
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsAndFiltersScreen(
    section: SettingsSection,
    preferences: BrowserPreferencesState,
    searchEngines: List<SearchEngine>,
    filterSubscriptions: List<FilterSubscriptionEntity>,
    userCustomRules: List<FilterRuleEntity>,
    allowlistedHosts: List<ShieldAllowlistEntity>,
    isUpdatingFilters: Boolean,
    isDefaultBrowser: Boolean,
    diagnostics: EngineDiagnosticsInfo,
    onSectionChange: (SettingsSection) -> Unit,
    onUpdatePreferences: ((BrowserPreferencesState) -> BrowserPreferencesState) -> Unit,
    onApplyPrivacyLevel: (com.fevro.browser.data.PrivacyLevel) -> Unit = {},
    onSelectAppLanguage: (AppLanguage) -> Unit,
    onRequestSetDefaultBrowser: () -> Unit,
    onSelectSearchEngine: (String) -> Unit,
    onAddCustomSearchEngine: (name: String, templateUrl: String) -> Unit,
    onDeleteCustomSearchEngine: (String) -> Unit,
    onToggleFilterSubscription: (String, Boolean) -> Unit,
    onAddCustomFilterSubscription: (name: String, url: String) -> Unit,
    onDeleteCustomFilterSubscription: (String) -> Unit,
    onUpdateFilterListsNow: () -> Unit,
    onAddCustomBlockedDomain: (String) -> Unit,
    onRemoveCustomBlockedDomain: (String) -> Unit,
    activePageHost: String? = null,
    onAddAllowlistedHost: (String) -> Unit = {},
    onRemoveAllowlistedHost: (String) -> Unit,
    onClearAllAllowlistedHosts: () -> Unit = {},
    onOpenCustomization: () -> Unit,
    onOpenStartPageCustomization: () -> Unit = onOpenCustomization,
    onOpenDownloads: () -> Unit,
    onOpenPasswordVault: () -> Unit = {},
    onOpenFeedback: () -> Unit,
    onOpenAdBlocker: () -> Unit = {},
    onOpenUserScripts: () -> Unit = {},
    activeUserScriptsCount: Int = 0,
    onOpenCrashReports: () -> Unit = {},
    onReplayOnboarding: () -> Unit = {},
    onOpenPrivacyPolicy: () -> Unit = {},
    onClearCacheOnly: () -> Unit,
    onClearAllBrowsingData: () -> Unit,
    onBurnSession: () -> Unit = {},
    onResetAllSitePermissions: () -> Unit,
    onResetAllSettings: () -> Unit,
    onExportSettingsBackup: () -> String = { "" },
    onImportSettingsBackup: (String) -> Unit = {},
    onShowMessage: (String) -> Unit = {},
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val strings = LocalAppStrings.current
    val selectedLanguage = remember(preferences.appLanguageTag) {
        AppLanguage.fromTag(preferences.appLanguageTag)
    }

    val exportSettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                val payload = onExportSettingsBackup()
                val written = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(payload.toByteArray(Charsets.UTF_8))
                            true
                        } ?: false
                    }.getOrDefault(false)
                }
                onShowMessage(
                    if (written) "Settings backup exported" else "Could not write settings backup file"
                )
            }
        }
    }

    val importSettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                val content = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.use { stream ->
                            ImportExportHelper.readUtf8Bounded(stream, SettingsBackupHelper.MAX_BACKUP_BYTES)
                        }
                    }.getOrNull()
                }
                if (content == null) {
                    onShowMessage("Could not read backup file (max 512 KB)")
                } else {
                    onImportSettingsBackup(content)
                }
            }
        }
    }

    var showLanguageDialog by remember { mutableStateOf(false) }
    var showAddEngineDialog by remember { mutableStateOf(false) }
    var showAddFilterSubDialog by remember { mutableStateOf(false) }
    var showAddBlockRuleDialog by remember { mutableStateOf(false) }
    var showAddWhitelistDialog by remember { mutableStateOf(false) }
    var showClearAllDataConfirm by remember { mutableStateOf(false) }
    var showBurnSessionConfirm by remember { mutableStateOf(false) }
    var showResetSitePermsConfirm by remember { mutableStateOf(false) }
    var showResetAllSettingsConfirm by remember { mutableStateOf(false) }
    var isSearchActive by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    val searchFocusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    BackHandler(enabled = isSearchActive) {
        isSearchActive = false
        searchQuery = ""
        keyboardController?.hide()
    }

    LaunchedEffect(isSearchActive) {
        if (isSearchActive) {
            runCatching { searchFocusRequester.requestFocus() }
        }
    }

    val searchResults = remember(
        searchQuery,
        strings,
        selectedLanguage,
        preferences,
        searchEngines,
        allowlistedHosts.size,
        activeUserScriptsCount,
        isDefaultBrowser,
        diagnostics
    ) {
        if (searchQuery.isBlank()) {
            emptyList()
        } else {
            buildSearchableSettings(
                query = searchQuery,
                strings = strings,
                selectedLanguage = selectedLanguage,
                preferences = preferences,
                searchEngines = searchEngines,
                isDefaultBrowser = isDefaultBrowser,
                diagnostics = diagnostics,
                onUpdatePreferences = onUpdatePreferences,
                onOpenLanguageDialog = { showLanguageDialog = true },
                onOpenCustomization = onOpenCustomization,
                onOpenStartPageCustomization = onOpenStartPageCustomization,
                onRequestSetDefaultBrowser = onRequestSetDefaultBrowser,
                onOpenAddSearchEngineDialog = { showAddEngineDialog = true },
                onOpenFeedback = onOpenFeedback,
                onOpenAdBlocker = onOpenAdBlocker,
                onOpenUserScripts = onOpenUserScripts,
                activeUserScriptsCount = activeUserScriptsCount,
                onOpenCrashReports = onOpenCrashReports,
                onReplayOnboarding = onReplayOnboarding,
                onClearCacheOnly = onClearCacheOnly,
                onUpdateFilterListsNow = onUpdateFilterListsNow,
                onOpenAddFilterSubDialog = { showAddFilterSubDialog = true },
                onOpenAddBlockRuleDialog = { showAddBlockRuleDialog = true },
                allowlistedHostsCount = allowlistedHosts.size,
                onOpenAddWhitelistDialog = { showAddWhitelistDialog = true },
                onRequestClearAllData = { showClearAllDataConfirm = true },
                onOpenDownloads = onOpenDownloads,
                onOpenPasswordVault = onOpenPasswordVault,
                onRequestResetSitePermissions = { showResetSitePermsConfirm = true },
                onRequestResetAllSettings = { showResetAllSettingsConfirm = true },
                onExportSettingsBackup = { exportSettingsLauncher.launch("fevro-settings-backup.json") },
                onImportSettingsBackup = { importSettingsLauncher.launch(arrayOf("application/json", "text/plain")) },
                onJumpToSection = { targetSection ->
                    onSectionChange(targetSection)
                    isSearchActive = false
                    searchQuery = ""
                    keyboardController?.hide()
                }
            )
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
                    if (isSearchActive) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    isSearchActive = false
                                    searchQuery = ""
                                    keyboardController?.hide()
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("settings_search_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Exit settings search"
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Search,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Box(
                                        modifier = Modifier.weight(1f),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        if (searchQuery.isEmpty()) {
                                            Text(
                                                text = "Search settings…",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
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
                                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                            keyboardActions = KeyboardActions(
                                                onSearch = { keyboardController?.hide() }
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .focusRequester(searchFocusRequester)
                                                .testTag("settings_search_input")
                                        )
                                    }
                                    if (searchQuery.isNotEmpty()) {
                                        IconButton(
                                            onClick = { searchQuery = "" },
                                            modifier = Modifier
                                                .size(32.dp)
                                                .testTag("settings_search_clear_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Close,
                                                contentDescription = "Clear search",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            IconButton(
                                onClick = onClose,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("settings_close_button")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Close settings")
                            }
                            Text(
                                text = strings.settings,
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { isSearchActive = true },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("settings_search_button")
                            ) {
                                Icon(
                                    Icons.Filled.Search,
                                    contentDescription = "Search settings",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = onOpenCustomization,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("settings_jump_customization")
                            ) {
                                Icon(
                                    Icons.Filled.Palette,
                                    contentDescription = strings.customization,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    if (!isSearchActive || searchQuery.isBlank()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SettingsSection.entries.forEach { sec ->
                                val selected = section == sec
                                val tabIcon = when (sec) {
                                    SettingsSection.GENERAL -> Icons.Filled.Settings
                                    SettingsSection.ENGINE -> Icons.Filled.Speed
                                    SettingsSection.SHIELD -> Icons.Filled.Shield
                                    SettingsSection.DOWNLOADS -> Icons.Filled.Download
                                    SettingsSection.ADVANCED -> Icons.Filled.Tune
                                }
                                Surface(
                                    onClick = { onSectionChange(sec) },
                                    shape = RoundedCornerShape(50),
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                    },
                                    border = if (selected) null else BorderStroke(
                                        0.75.dp,
                                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                                    ),
                                    modifier = Modifier.testTag("settings_tab_${sec.name.lowercase()}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = tabIcon,
                                            contentDescription = null,
                                            tint = if (selected) {
                                                MaterialTheme.colorScheme.onPrimary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = strings.settingsTabLabel(sec),
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                            ),
                                            color = if (selected) {
                                                MaterialTheme.colorScheme.onPrimary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            maxLines = 1
                                        )
                                    }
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
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 760.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (isSearchActive && searchQuery.isNotBlank()) {
                    settingsSearchResultsList(
                        query = searchQuery.trim(),
                        results = searchResults,
                        strings = strings,
                        onClearSearch = { searchQuery = "" }
                    )
                } else when (section) {
                    SettingsSection.GENERAL -> {
                        // App Language Picker Card
                        item { SettingsSectionTitle(strings.appLanguageTitle) }
                        item {
                            Surface(
                                onClick = { showLanguageDialog = true },
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface,
                                tonalElevation = 0.dp,
                                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("settings_language_card")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Language,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (selectedLanguage == AppLanguage.SYSTEM) {
                                                strings.systemDefaultLabel
                                            } else {
                                                selectedLanguage.nativeName
                                            },
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                                        )
                                        Text(
                                            text = strings.appLanguageSubtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = MaterialTheme.colorScheme.primaryContainer
                                    ) {
                                        Text(
                                            text = if (selectedLanguage == AppLanguage.SYSTEM) {
                                                "AUTO"
                                            } else {
                                                selectedLanguage.tag.uppercase()
                                            },
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Filled.ChevronRight,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        // Unified Appearance Card (merges Theme Mode, Dark Web Pages, Force Dark & Wallpaper)
                        item { SettingsSectionTitle("Appearance") }
                        item {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surface,
                                tonalElevation = 1.dp,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.72f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("settings_unified_appearance_card")
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    // App Theme Mode (Dark / AMOLED / System / Light)
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "App Theme",
                                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                                            )
                                            Text(
                                                text = preferences.themeMode.label,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            listOf(
                                                ThemeMode.SYSTEM to "System",
                                                ThemeMode.LIGHT to "Light",
                                                ThemeMode.DARK to "Dark",
                                                ThemeMode.AMOLED to "AMOLED"
                                            ).forEach { (mode, label) ->
                                                val selected = preferences.themeMode == mode
                                                Surface(
                                                    onClick = { onUpdatePreferences { it.copy(themeMode = mode) } },
                                                    shape = RoundedCornerShape(12.dp),
                                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .testTag("settings_theme_${mode.name.lowercase()}")
                                                ) {
                                                    Text(
                                                        text = label,
                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                                        ),
                                                        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                                        modifier = Modifier.padding(vertical = 9.dp, horizontal = 4.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                                    // Dark Web Pages (Off / Auto / Force Dark)
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(
                                            text = "Web Page Dark Mode",
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            DarkWebpageMode.entries.forEach { mode ->
                                                val selected = preferences.darkWebpageMode == mode
                                                val label = when (mode) {
                                                    DarkWebpageMode.OFF -> "Off"
                                                    DarkWebpageMode.AUTO -> "Auto"
                                                    DarkWebpageMode.ALWAYS -> "Force Dark"
                                                }
                                                Surface(
                                                    onClick = {
                                                        onUpdatePreferences {
                                                            it.copy(
                                                                darkWebpageMode = mode,
                                                                forceDarkWebPages = mode == DarkWebpageMode.ALWAYS
                                                            )
                                                        }
                                                    },
                                                    shape = RoundedCornerShape(12.dp),
                                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .testTag("settings_dark_web_${mode.name.lowercase()}")
                                                ) {
                                                    Text(
                                                        text = label,
                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                                        ),
                                                        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                                        modifier = Modifier.padding(vertical = 9.dp, horizontal = 4.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                                    // Wallpaper, Accents & Toolbar Shortcuts entry
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable(onClick = onOpenCustomization)
                                            .padding(vertical = 4.dp)
                                            .testTag("settings_wallpaper_shortcut"),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Palette,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Accents, Wallpaper & Toolbar Shortcuts",
                                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                                            )
                                            Text(
                                                text = "${preferences.accentPreset.displayName} • ${preferences.startPageWallpaper.label} wallpaper",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Icon(
                                            imageVector = Icons.Filled.ChevronRight,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                                    // Start Page Wallpaper & Quick Shortcuts entry
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable(onClick = onOpenStartPageCustomization)
                                            .padding(vertical = 4.dp)
                                            .testTag("settings_start_page_customization_shortcut"),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Tune,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Start Page Wallpaper & Shortcuts",
                                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                                            )
                                            Text(
                                                text = "${preferences.startPageWallpaper.label} wallpaper • ${preferences.speedDialColumns} columns • ${preferences.shortcutTileShape.label}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Icon(
                                            imageVector = Icons.Filled.ChevronRight,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        // Default Browser Setting Card
                        item { SettingsSectionTitle(strings.defaultBrowserSection) }
                        item {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = if (isDefaultBrowser) {
                                    ShieldEmerald.copy(alpha = 0.10f)
                                } else {
                                    MaterialTheme.colorScheme.surface
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (isDefaultBrowser) {
                                        ShieldEmerald.copy(alpha = 0.45f)
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant
                                    }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("settings_default_browser_card")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isDefaultBrowser) Icons.Filled.Check else Icons.Filled.Public,
                                        contentDescription = null,
                                        tint = if (isDefaultBrowser) ShieldEmerald else MaterialTheme.colorScheme.primary
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (isDefaultBrowser) {
                                                strings.isDefaultBrowserTitle
                                            } else {
                                                strings.setDefaultBrowserTitle
                                            },
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                                        )
                                        Text(
                                            text = if (isDefaultBrowser) {
                                                strings.isDefaultBrowserSubtitle
                                            } else {
                                                strings.setDefaultBrowserSubtitle
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (isDefaultBrowser) {
                                        OutlinedButton(
                                            onClick = onRequestSetDefaultBrowser,
                                            modifier = Modifier.testTag("settings_change_default_browser_button")
                                        ) {
                                            Text(strings.manage)
                                        }
                                    } else {
                                        Button(
                                            onClick = onRequestSetDefaultBrowser,
                                            modifier = Modifier.testTag("settings_set_default_browser_button")
                                        ) {
                                            Text(strings.setDefaultAction)
                                        }
                                    }
                                }
                            }
                        }

                        // Search Engines
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                SettingsSectionTitle(strings.searchEngineSection)
                                TextButton(
                                    onClick = { showAddEngineDialog = true },
                                    modifier = Modifier.testTag("add_custom_search_engine_button")
                                ) {
                                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Text(strings.addCustom)
                                }
                            }
                        }
                        item {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(8.dp)) {
                                    searchEngines.forEach { engine ->
                                        val isSelected = preferences.defaultSearchEngineId == engine.id
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .clickable { onSelectSearchEngine(engine.id) }
                                                .padding(horizontal = 10.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    engine.name,
                                                    style = MaterialTheme.typography.titleSmall.copy(
                                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                                    ),
                                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                                )
                                                Text(
                                                    engine.searchUrlTemplate,
                                                    style = MonoCodeStyle,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            if (isSelected) {
                                                Icon(Icons.Filled.Check, contentDescription = "Selected", tint = ShieldEmerald)
                                            }
                                            if (engine.isCustom) {
                                                IconButton(onClick = { onDeleteCustomSearchEngine(engine.id) }) {
                                                    Icon(Icons.Filled.Delete, contentDescription = "Delete custom search engine")
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        item {
                            SettingSwitchRow(
                                title = strings.liveSearchSuggestions,
                                checked = preferences.searchSuggestionsEnabled,
                                onCheckedChange = { v -> onUpdatePreferences { it.copy(searchSuggestionsEnabled = v) } },
                                tag = "setting_live_search_suggestions"
                            )
                        }
                        item {
                            SettingSwitchRow(
                                title = "Omnibox Search Bangs (!g, !gh, !w, !yt, !rd)",
                                checked = preferences.searchBangsEnabled,
                                onCheckedChange = { v -> onUpdatePreferences { it.copy(searchBangsEnabled = v) } },
                                tag = "setting_search_bangs"
                            )
                        }

                        // Browsing Defaults
                        item { SettingsSectionTitle(strings.browsingDefaultsSection) }
                        item {
                            SettingSwitchRow(
                                title = strings.requestDesktopByDefault,
                                checked = preferences.defaultDesktopMode,
                                onCheckedChange = { v -> onUpdatePreferences { it.copy(defaultDesktopMode = v) } },
                                tag = "setting_default_desktop"
                            )
                        }
                        item {
                            SettingSwitchRow(
                                title = "Eye-Care Night Warmth Filter",
                                subtitle = "${preferences.eyeCareWarmthPercent}%",
                                checked = preferences.eyeCareFilterEnabled,
                                onCheckedChange = { v -> onUpdatePreferences { it.copy(eyeCareFilterEnabled = v) } },
                                tag = "setting_eye_care_filter"
                            )
                        }
                        item {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(strings.defaultPageTextZoom, style = MaterialTheme.typography.titleSmall)
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text("${preferences.defaultTextZoomPercent}%", style = MonoCodeStyle)
                                            TextButton(
                                                onClick = { onUpdatePreferences { it.copy(defaultTextZoomPercent = 100) } },
                                                enabled = preferences.defaultTextZoomPercent != 100,
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                                modifier = Modifier.testTag("settings_zoom_reset_button")
                                            ) {
                                                Text(strings.reset, style = MaterialTheme.typography.labelMedium)
                                            }
                                        }
                                    }
                                    Slider(
                                        value = preferences.defaultTextZoomPercent.toFloat(),
                                        onValueChange = { v ->
                                            onUpdatePreferences { it.copy(defaultTextZoomPercent = (v / 5f).roundToInt() * 5) }
                                        },
                                        valueRange = 50f..200f,
                                        colors = SliderDefaults.colors(
                                            thumbColor = MaterialTheme.colorScheme.primary,
                                            activeTrackColor = MaterialTheme.colorScheme.primary,
                                            inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                                            activeTickColor = Color.Transparent,
                                            inactiveTickColor = Color.Transparent
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("settings_zoom_slider")
                                    )
                                }
                            }
                        }

                        // Startup & Tabs Basics
                        item { SettingsSectionTitle("On Startup") }
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                StartupBehavior.entries.forEach { behavior ->
                                    SelectableOptionCard(
                                        title = behavior.label,
                                        selected = preferences.startupBehavior == behavior,
                                        onClick = { onUpdatePreferences { it.copy(startupBehavior = behavior) } },
                                        tag = "setting_startup_${behavior.name.lowercase()}"
                                    )
                                }
                            }
                        }
                        item { SettingsSectionTitle("Tabs & Autofill") }
                        item {
                            SettingSwitchRow(
                                title = "Open New Links in Background",
                                checked = preferences.openLinksInBackground,
                                onCheckedChange = { v -> onUpdatePreferences { it.copy(openLinksInBackground = v) } },
                                tag = "setting_open_links_background"
                            )
                        }
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "New Tab Placement",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                )
                                TabOpenPosition.entries.forEach { pos ->
                                    SelectableOptionCard(
                                        title = pos.label,
                                        selected = preferences.tabOpenPosition == pos,
                                        onClick = { onUpdatePreferences { it.copy(tabOpenPosition = pos) } },
                                        tag = "setting_tab_pos_${pos.name.lowercase()}"
                                    )
                                }
                            }
                        }
                        item {
                            SettingSwitchRow(
                                title = "Confirm Before Closing All Tabs",
                                checked = preferences.confirmCloseAllTabs,
                                onCheckedChange = { v -> onUpdatePreferences { it.copy(confirmCloseAllTabs = v) } },
                                tag = "setting_confirm_close_all_tabs"
                            )
                        }
                        item {
                            SettingSwitchRow(
                                title = "Form Autofill",
                                checked = preferences.saveFormAutofill,
                                onCheckedChange = { v -> onUpdatePreferences { it.copy(saveFormAutofill = v) } },
                                tag = "setting_form_autofill"
                            )
                        }

                        // Password Manager
                        item { SettingsSectionTitle("Password Manager") }
                        item {
                            SettingSwitchRow(
                                title = "Enable Password Manager & Auto-Fill",
                                checked = preferences.passwordManagerEnabled,
                                onCheckedChange = { v -> onUpdatePreferences { it.copy(passwordManagerEnabled = v) } },
                                tag = "setting_password_manager_enabled"
                            )
                        }
                        item {
                            SettingSwitchRow(
                                title = "Offer to Save Passwords",
                                checked = preferences.autoPromptSavePasswords,
                                onCheckedChange = { v -> onUpdatePreferences { it.copy(autoPromptSavePasswords = v) } },
                                tag = "setting_auto_prompt_passwords"
                            )
                        }
                        item {
                            Button(
                                onClick = onOpenPasswordVault,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("settings_open_password_vault")
                            ) {
                                Icon(Icons.Filled.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Open Password Manager (${diagnostics.savedPasswordsCount} saved)")
                            }
                        }

                        // Cross-link to Ad Blocker Manager + Customization + Feedback
                        item {
                            Surface(
                                onClick = onOpenAdBlocker,
                                shape = RoundedCornerShape(16.dp),
                                color = ShieldEmerald.copy(alpha = 0.08f),
                                border = BorderStroke(1.dp, ShieldEmerald.copy(alpha = 0.35f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("settings_open_ad_blocker_card")
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Shield,
                                        contentDescription = null,
                                        tint = ShieldEmerald
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Ad Blocker Manager",
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = if (preferences.shieldEnabledGlobally) {
                                                "Active • ${diagnostics.activeFilterRules} rules • ${preferences.totalTrackersBlocked} blocked"
                                            } else {
                                                "Paused • Tap to manage filters & allowlist"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        item {
                            Surface(
                                onClick = onOpenCustomization,
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("settings_open_customization_card")
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(Icons.Filled.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Text(
                                        text = strings.customization,
                                        style = MaterialTheme.typography.titleSmall,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                        item {
                            OutlinedButton(
                                onClick = onOpenFeedback,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("settings_feedback_button")
                            ) {
                                Icon(Icons.Filled.Feedback, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Send Quick Feedback")
                            }
                        }
                        item {
                            OutlinedButton(
                                onClick = onOpenCrashReports,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("settings_crash_reports_button")
                            ) {
                                Text(
                                    if (diagnostics.pendingCrashReportsCount > 0) {
                                        "Crash Reports (${diagnostics.pendingCrashReportsCount} pending)"
                                    } else {
                                        "Crash Reports & Diagnostics"
                                    }
                                )
                            }
                        }
                    }

                    SettingsSection.ENGINE -> {
                        item { SettingsSectionTitle("Rendering Engine Optimization") }
                        item {
                            SettingSwitchRow(
                                title = "Turbo Speed Mode",
                                checked = preferences.turboModeEnabled,
                                onCheckedChange = { v -> onUpdatePreferences { it.copy(turboModeEnabled = v) } },
                                tag = "setting_turbo_mode"
                            )
                        }
                        item {
                            SettingSwitchRow(
                                title = "CSS & Layout Acceleration",
                                checked = preferences.cssPerfOptimizationEnabled,
                                onCheckedChange = { v -> onUpdatePreferences { it.copy(cssPerfOptimizationEnabled = v) } },
                                tag = "setting_css_perf"
                            )
                        }
                        item {
                            SettingSwitchRow(
                                title = "Block Automatic Media Playback",
                                checked = preferences.requireUserGestureForMedia,
                                onCheckedChange = { v -> onUpdatePreferences { it.copy(requireUserGestureForMedia = v) } },
                                tag = "setting_block_autoplay"
                            )
                        }
                        item { SettingsSectionTitle("Memory Saver") }
                        item {
                            SettingSwitchRow(
                                title = "Auto-Sleep Idle Tabs",
                                checked = preferences.memorySaverEnabled,
                                onCheckedChange = { v -> onUpdatePreferences { it.copy(memorySaverEnabled = v) } },
                                tag = "setting_memory_saver"
                            )
                        }
                        if (preferences.memorySaverEnabled) {
                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    com.fevro.browser.data.TabSleepTimeout.entries.forEach { timeout ->
                                        val selected = preferences.tabSleepTimeout == timeout
                                        FilterChip(
                                            selected = selected,
                                            onClick = { onUpdatePreferences { it.copy(tabSleepTimeout = timeout) } },
                                            label = { Text(timeout.label) },
                                            modifier = Modifier.testTag("setting_sleep_${timeout.name.lowercase()}")
                                        )
                                    }
                                }
                            }
                        }

                        item { SettingsSectionTitle("Image Loading Policy") }
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                ImageLoadingPolicy.entries.forEach { policy ->
                                    SelectableOptionCard(
                                        title = policy.label,
                                        selected = preferences.imageLoadingPolicy == policy,
                                        onClick = { onUpdatePreferences { it.copy(imageLoadingPolicy = policy) } },
                                        tag = "setting_img_${policy.name.lowercase()}"
                                    )
                                }
                            }
                        }

                        item { SettingsSectionTitle("HTTP & WebView Cache Policy") }
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                WebCacheMode.entries.forEach { mode ->
                                    SelectableOptionCard(
                                        title = mode.label,
                                        selected = preferences.webCacheMode == mode,
                                        onClick = { onUpdatePreferences { it.copy(webCacheMode = mode) } },
                                        tag = "setting_cache_${mode.name.lowercase()}"
                                    )
                                }
                            }
                        }
                        item {
                            var cacheSizeRefreshKey by remember { mutableIntStateOf(0) }
                            var cacheSizeLabel by remember { mutableStateOf<String?>(null) }
                            LaunchedEffect(cacheSizeRefreshKey) {
                                cacheSizeLabel = withContext(Dispatchers.IO) {
                                    runCatching {
                                        var total = 0L
                                        val dirs = listOfNotNull(
                                            context.cacheDir,
                                            java.io.File(context.applicationInfo.dataDir, "app_webview/Default/Cache"),
                                            java.io.File(context.applicationInfo.dataDir, "app_webview/Default/Code Cache")
                                        )
                                        dirs.forEach { dir ->
                                            if (dir.exists()) {
                                                dir.walkTopDown().maxDepth(5).forEach { file ->
                                                    if (file.isFile) total += file.length()
                                                }
                                            }
                                        }
                                        android.text.format.Formatter.formatShortFileSize(context, total)
                                    }.getOrNull()
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    onClearCacheOnly()
                                    cacheSizeRefreshKey++
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("settings_clear_cache_only")
                            ) {
                                Icon(Icons.Filled.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = cacheSizeLabel?.let { "Clear Web Cache ($it • Keep Logins)" }
                                        ?: "Clear Web Cache Only (Keep Logins)"
                                )
                            }
                        }

                        item { SettingsSectionTitle("User-Agent Profile") }
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                UserAgentProfile.entries.forEach { profile ->
                                    SelectableOptionCard(
                                        title = profile.label,
                                        selected = preferences.userAgentProfile == profile,
                                        onClick = { onUpdatePreferences { it.copy(userAgentProfile = profile) } },
                                        tag = "setting_ua_${profile.name.lowercase()}"
                                    )
                                }
                                if (preferences.userAgentProfile == UserAgentProfile.CUSTOM) {
                                    var customUaDraft by remember(preferences.customUserAgent) {
                                        mutableStateOf(preferences.customUserAgent)
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(14.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            OutlinedTextField(
                                                value = customUaDraft,
                                                onValueChange = { customUaDraft = it.take(512) },
                                                label = { Text("Custom User-Agent String") },
                                                placeholder = { Text("Mozilla/5.0 ...") },
                                                singleLine = false,
                                                maxLines = 3,
                                                textStyle = MonoCodeStyle,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("setting_custom_ua_input")
                                            )
                                            Button(
                                                onClick = {
                                                    val cleaned = customUaDraft.replace("\r", "").replace("\n", " ").trim()
                                                    onUpdatePreferences { it.copy(customUserAgent = cleaned) }
                                                    onShowMessage("Custom User-Agent saved")
                                                },
                                                modifier = Modifier
                                                    .align(Alignment.End)
                                                    .testTag("setting_custom_ua_save")
                                            ) {
                                                Text("Save User-Agent")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    SettingsSection.SHIELD -> {
                        // Dedicated Ad Blocker Manager entry
                        item {
                            Surface(
                                onClick = onOpenAdBlocker,
                                shape = RoundedCornerShape(18.dp),
                                color = ShieldEmerald.copy(alpha = 0.10f),
                                border = BorderStroke(1.dp, ShieldEmerald.copy(alpha = 0.40f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("settings_shield_open_ad_blocker")
                            ) {
                                Row(
                                    modifier = Modifier.padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(ShieldEmerald.copy(alpha = 0.16f))
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Shield,
                                            contentDescription = null,
                                            tint = ShieldEmerald,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Ad Blocker Manager",
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = if (preferences.shieldEnabledGlobally) {
                                                "${preferences.totalTrackersBlocked} blocked • ${diagnostics.activeFilterRules} rules"
                                            } else {
                                                "Protection paused • Manage rules & sites"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = ShieldEmerald
                                    )
                                }
                            }
                        }

                        // One-Tap Privacy Levels (Standard / Strict / Paranoid)
                        item { SettingsSectionTitle("One-Tap Privacy Level") }
                        item {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surface,
                                tonalElevation = 1.dp,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.72f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("settings_privacy_level_card")
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Protection Preset",
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            modifier = Modifier.weight(1f)
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = ShieldEmerald.copy(alpha = 0.14f)
                                        ) {
                                            Text(
                                                text = preferences.privacyLevel.tagline,
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                color = ShieldEmerald,
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        com.fevro.browser.data.PrivacyLevel.entries.forEach { level ->
                                            val selected = preferences.privacyLevel == level
                                            Surface(
                                                onClick = { onApplyPrivacyLevel(level) },
                                                shape = RoundedCornerShape(14.dp),
                                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("settings_privacy_level_${level.name.lowercase()}")
                                            ) {
                                                Text(
                                                    text = level.label,
                                                    style = MaterialTheme.typography.labelMedium.copy(
                                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                                    ),
                                                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                                    modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        item { SettingsSectionTitle("Fevro Shield") }
                        item {
                            SettingSwitchRow(
                                title = "Enable Fevro Shield Globally",
                                subtitle = "${diagnostics.activeFilterRules} rules",
                                checked = preferences.shieldEnabledGlobally,
                                onCheckedChange = { v -> onUpdatePreferences { it.copy(shieldEnabledGlobally = v) } },
                                tag = "setting_shield_global"
                            )
                        }
                        item {
                            SettingSwitchRow(
                                title = "Cosmetic Ad Hiding & Slot Collapse",
                                checked = preferences.cosmeticBlockingEnabled,
                                onCheckedChange = { v -> onUpdatePreferences { it.copy(cosmeticBlockingEnabled = v) } },
                                tag = "setting_cosmetic_blocking"
                            )
                        }
                        item {
                            SettingSwitchRow(
                                title = "Strip URL Tracking Parameters",
                                checked = preferences.stripTrackingParamsEnabled,
                                onCheckedChange = { v -> onUpdatePreferences { it.copy(stripTrackingParamsEnabled = v) } },
                                tag = "setting_strip_tracking_params"
                            )
                        }
                        item {
                            SettingSwitchRow(
                                title = "Block Popups & Ad Redirects",
                                checked = preferences.blockPopupsAndRedirects,
                                onCheckedChange = { v -> onUpdatePreferences { it.copy(blockPopupsAndRedirects = v) } },
                                tag = "setting_block_popups"
                            )
                        }
                        item {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text("Blocking Categories", style = MaterialTheme.typography.titleSmall)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        FilterChip(
                                            selected = preferences.blockAds,
                                            onClick = { onUpdatePreferences { it.copy(blockAds = !it.blockAds) } },
                                            label = { Text("Ads") }
                                        )
                                        FilterChip(
                                            selected = preferences.blockTrackers,
                                            onClick = { onUpdatePreferences { it.copy(blockTrackers = !it.blockTrackers) } },
                                            label = { Text("Trackers") }
                                        )
                                        FilterChip(
                                            selected = preferences.blockSocial,
                                            onClick = { onUpdatePreferences { it.copy(blockSocial = !it.blockSocial) } },
                                            label = { Text("Social") }
                                        )
                                        FilterChip(
                                            selected = preferences.blockAnnoyances,
                                            onClick = { onUpdatePreferences { it.copy(blockAnnoyances = !it.blockAnnoyances) } },
                                            label = { Text("Banners") }
                                        )
                                    }
                                }
                            }
                        }

                        // Whitelisted Sites (Trusted Domains where Ad Blocking is Disabled)
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                SettingsSectionTitle("Whitelisted Sites (${allowlistedHosts.size})")
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (allowlistedHosts.size > 1) {
                                        TextButton(
                                            onClick = onClearAllAllowlistedHosts,
                                            modifier = Modifier.testTag("settings_clear_whitelist_button")
                                        ) {
                                            Text(
                                                text = "Clear All",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    TextButton(
                                        onClick = { showAddWhitelistDialog = true },
                                        modifier = Modifier.testTag("settings_add_whitelist_button")
                                    ) {
                                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Add Site")
                                    }
                                }
                            }
                        }
                        item {
                            val normalizedActiveHost = remember(activePageHost) {
                                activePageHost?.let { SwiftShieldEngine.normalizeHost(it) }
                                    ?.takeIf { SwiftShieldEngine.isValidDomain(it) }
                            }
                            val isActiveAlreadyWhitelisted = remember(normalizedActiveHost, allowlistedHosts) {
                                normalizedActiveHost != null && allowlistedHosts.any { entry ->
                                    normalizedActiveHost == entry.host || normalizedActiveHost.endsWith(".${entry.host}")
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface,
                                tonalElevation = 0.dp,
                                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("settings_whitelisted_sites_card")
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = "Ad blocking is disabled on these trusted domains and their subdomains.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )

                                    if (normalizedActiveHost != null && !isActiveAlreadyWhitelisted) {
                                        Surface(
                                            onClick = { onAddAllowlistedHost(normalizedActiveHost) },
                                            shape = RoundedCornerShape(12.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("whitelist_add_current_site")
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Add,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Text(
                                                    text = "Whitelist current site: $normalizedActiveHost",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                        }
                                    }

                                    if (allowlistedHosts.isEmpty()) {
                                        Text(
                                            text = "No whitelisted sites yet. Tap Add Site to trust a domain.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                            modifier = Modifier
                                                .padding(vertical = 4.dp)
                                                .testTag("settings_whitelisted_sites_empty")
                                        )
                                    } else {
                                        Column {
                                            allowlistedHosts.forEachIndexed { idx, entry ->
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(vertical = 4.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Public,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = entry.host,
                                                            style = MonoCodeStyle,
                                                            color = MaterialTheme.colorScheme.onSurface,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Text(
                                                            text = "Ads allowed",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                    IconButton(
                                                        onClick = { onRemoveAllowlistedHost(entry.host) },
                                                        modifier = Modifier
                                                            .minimumInteractiveComponentSize()
                                                            .testTag("whitelist_remove_${entry.host}")
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Filled.Delete,
                                                            contentDescription = "Remove ${entry.host} from Whitelisted Sites",
                                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            modifier = Modifier.size(19.dp)
                                                        )
                                                    }
                                                }
                                                if (idx < allowlistedHosts.lastIndex) {
                                                    HorizontalDivider(
                                                        thickness = 0.5.dp,
                                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Filter List Subscriptions
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                SettingsSectionTitle("Filter Subscriptions")
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedButton(
                                        onClick = { showAddFilterSubDialog = true },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Add URL", style = MaterialTheme.typography.labelMedium)
                                    }
                                    Button(
                                        onClick = onUpdateFilterListsNow,
                                        enabled = !isUpdatingFilters,
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                        modifier = Modifier.testTag("update_filters_now_button")
                                    ) {
                                        if (isUpdatingFilters) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(15.dp),
                                                strokeWidth = 2.dp,
                                                color = MaterialTheme.colorScheme.onPrimary
                                            )
                                        } else {
                                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                        }
                                        Spacer(Modifier.width(4.dp))
                                        Text("Update", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                        }
                        item {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                val dateFmt = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    filterSubscriptions.forEachIndexed { idx, sub ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    sub.name,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "${sub.ruleCount} rules • Updated ${if (sub.lastUpdatedAt > 0) dateFmt.format(Date(sub.lastUpdatedAt)) else "Pending"}",
                                                    style = MonoCodeStyle,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            if (!sub.isBuiltIn) {
                                                IconButton(onClick = { onDeleteCustomFilterSubscription(sub.id) }) {
                                                    Icon(Icons.Filled.Delete, contentDescription = "Delete custom filter list")
                                                }
                                            }
                                            Switch(
                                                checked = sub.isEnabled,
                                                onCheckedChange = { onToggleFilterSubscription(sub.id, it) }
                                            )
                                        }
                                        if (idx < filterSubscriptions.lastIndex) {
                                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                        }
                                    }
                                }
                            }
                        }
                        item {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text("Automatic List Update Cadence", style = MaterialTheme.typography.titleSmall)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        FilterUpdateCadence.entries.forEach { cadence ->
                                            FilterChip(
                                                selected = preferences.filterUpdateCadence == cadence,
                                                onClick = { onUpdatePreferences { it.copy(filterUpdateCadence = cadence) } },
                                                label = { Text(cadence.label) }
                                            )
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("Auto-update on Wi-Fi only", style = MaterialTheme.typography.bodyMedium)
                                        Switch(
                                            checked = preferences.filterUpdateWifiOnly,
                                            onCheckedChange = { v -> onUpdatePreferences { it.copy(filterUpdateWifiOnly = v) } }
                                        )
                                    }
                                }
                            }
                        }

                        // Custom User Block Rules & Allowlist
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                SettingsSectionTitle("Custom Block Rules (${userCustomRules.size})")
                                TextButton(onClick = { showAddBlockRuleDialog = true }) {
                                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Text("Add Domain")
                                }
                            }
                        }
                        if (userCustomRules.isNotEmpty()) {
                            item {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        userCustomRules.forEach { rule ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(rule.domain, style = MonoCodeStyle, modifier = Modifier.weight(1f))
                                                IconButton(onClick = { onRemoveCustomBlockedDomain(rule.domain) }) {
                                                    Icon(Icons.Filled.Delete, contentDescription = "Remove rule")
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Secure DNS (DNS-over-HTTPS)
                        item { SettingsSectionTitle("Secure DNS (DNS-over-HTTPS)") }
                        item {
                            SecureDnsSettingsSection(
                                preferences = preferences,
                                onUpdatePreferences = onUpdatePreferences
                            )
                        }

                        // Privacy & Network Hardening
                        item { SettingsSectionTitle("Privacy & Network Headers") }
                        item {
                            SettingSwitchRow(
                                title = "Safe Browsing Warnings",
                                checked = preferences.safeBrowsingWarningsEnabled,
                                onCheckedChange = { v -> onUpdatePreferences { it.copy(safeBrowsingWarningsEnabled = v) } },
                                tag = "setting_safe_browsing_warnings"
                            )
                        }
                        item {
                            SettingSwitchRow(
                                title = "HTTPS-Only Mode",
                                checked = preferences.httpsOnlyMode,
                                onCheckedChange = { v -> onUpdatePreferences { it.copy(httpsOnlyMode = v) } },
                                tag = "setting_https_only"
                            )
                        }
                        item {
                            SettingSwitchRow(
                                title = "Block Third-Party Cookies",
                                checked = preferences.blockThirdPartyCookies,
                                onCheckedChange = { v -> onUpdatePreferences { it.copy(blockThirdPartyCookies = v) } },
                                tag = "setting_block_3p_cookies"
                            )
                        }
                        item {
                            SettingSwitchRow(
                                title = "Send Do Not Track (DNT: 1)",
                                checked = preferences.sendDoNotTrack,
                                onCheckedChange = { v -> onUpdatePreferences { it.copy(sendDoNotTrack = v) } },
                                tag = "setting_send_dnt"
                            )
                        }
                        item {
                            SettingSwitchRow(
                                title = "Send Global Privacy Control (Sec-GPC: 1)",
                                checked = preferences.sendGlobalPrivacyControl,
                                onCheckedChange = { v -> onUpdatePreferences { it.copy(sendGlobalPrivacyControl = v) } },
                                tag = "setting_send_gpc"
                            )
                        }
                        item {
                            SettingSwitchRow(
                                title = "WebRTC IP Leak Protection",
                                checked = preferences.enableWebRtcProtection,
                                onCheckedChange = { v -> onUpdatePreferences { it.copy(enableWebRtcProtection = v) } },
                                tag = "setting_webrtc_protection"
                            )
                        }
                        item {
                            SettingSwitchRow(
                                title = "Anti-Fingerprinting Protection",
                                checked = preferences.enableAntiFingerprinting,
                                onCheckedChange = { v -> onUpdatePreferences { it.copy(enableAntiFingerprinting = v) } },
                                tag = "setting_anti_fingerprinting"
                            )
                        }
                        item {
                            SettingSwitchRow(
                                title = "Block Incognito Screenshots",
                                checked = preferences.blockIncognitoScreenshots,
                                onCheckedChange = { v -> onUpdatePreferences { it.copy(blockIncognitoScreenshots = v) } },
                                tag = "setting_block_incognito_screenshots"
                            )
                        }
                        item {
                            SettingSwitchRow(
                                title = "Lock Private Tabs",
                                checked = preferences.lockIncognitoTabs,
                                onCheckedChange = { v -> onUpdatePreferences { it.copy(lockIncognitoTabs = v) } },
                                tag = "setting_lock_incognito_tabs"
                            )
                        }
                        item { SettingsSectionTitle("Automatic Cleanup on Exit") }
                        item {
                            SettingSwitchRow(
                                title = "Clear History on Exit",
                                checked = preferences.clearHistoryOnExit,
                                onCheckedChange = { v -> onUpdatePreferences { it.copy(clearHistoryOnExit = v) } }
                            )
                        }
                        item {
                            SettingSwitchRow(
                                title = "Clear Cache on Exit",
                                checked = preferences.clearCacheOnExit,
                                onCheckedChange = { v -> onUpdatePreferences { it.copy(clearCacheOnExit = v) } }
                            )
                        }
                        item {
                            SettingSwitchRow(
                                title = "Clear Cookies & Site Storage on Exit",
                                checked = preferences.clearCookiesOnExit,
                                onCheckedChange = { v -> onUpdatePreferences { it.copy(clearCookiesOnExit = v) } },
                                tag = "setting_clear_cookies_exit"
                            )
                        }
                        item {
                            OutlinedButton(
                                onClick = { showClearAllDataConfirm = true },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("settings_clear_all_data")
                            ) {
                                Icon(Icons.Filled.DeleteSweep, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                                Spacer(Modifier.width(8.dp))
                                Text("Clear All History, Cache & Cookies", color = MaterialTheme.colorScheme.error)
                            }
                        }
                        item {
                            OutlinedButton(
                                onClick = { showBurnSessionConfirm = true },
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("settings_burn_all_data")
                            ) {
                                Icon(Icons.Filled.LocalFireDepartment, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                                Spacer(Modifier.width(8.dp))
                                Text(strings.burnAllTabsAndData, color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }

                    SettingsSection.DOWNLOADS -> {
                        item { SettingsSectionTitle("Download Manager") }
                        item {
                            Button(
                                onClick = onOpenDownloads,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("settings_open_downloads_manager")
                            ) {
                                Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Open Downloads Manager (${diagnostics.downloadsCount} files)")
                            }
                        }

                        item { SettingsSectionTitle("Transfer Rules & Queueing") }
                        item {
                            SettingSwitchRow(
                                title = "Download on Wi-Fi Only",
                                checked = preferences.downloadWifiOnly,
                                onCheckedChange = { v -> onUpdatePreferences { it.copy(downloadWifiOnly = v) } },
                                tag = "setting_download_wifi_only"
                            )
                        }
                        item {
                            SettingSwitchRow(
                                title = "Ask Before Downloading",
                                checked = preferences.askBeforeDownloading,
                                onCheckedChange = { v -> onUpdatePreferences { it.copy(askBeforeDownloading = v) } },
                                tag = "setting_ask_before_downloading"
                            )
                        }
                        item {
                            SettingSwitchRow(
                                title = "Auto-Retry Failed Transfers",
                                checked = preferences.autoRetryDownloads,
                                onCheckedChange = { v -> onUpdatePreferences { it.copy(autoRetryDownloads = v) } },
                                tag = "setting_auto_retry_downloads"
                            )
                        }
                        item {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "Max Concurrent Downloads: ${preferences.maxConcurrentDownloads}",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        (1..5).forEach { count ->
                                            FilterChip(
                                                selected = preferences.maxConcurrentDownloads == count,
                                                onClick = { onUpdatePreferences { it.copy(maxConcurrentDownloads = count) } },
                                                label = { Text("$count") },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("setting_max_concurrent_$count")
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        item { SettingsSectionTitle("Smart Auto-Naming & Duplicates") }
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                com.fevro.browser.data.DownloadDuplicatePolicy.entries.forEach { policy ->
                                    SelectableOptionCard(
                                        title = policy.label,
                                        selected = preferences.downloadDuplicatePolicy == policy,
                                        onClick = { onUpdatePreferences { it.copy(downloadDuplicatePolicy = policy) } },
                                        tag = "setting_download_dup_${policy.name.lowercase()}"
                                    )
                                }
                            }
                        }
                    }

                    SettingsSection.ADVANCED -> {
                        advancedSettingsSection(
                            preferences = preferences,
                            diagnostics = diagnostics,
                            onUpdatePreferences = onUpdatePreferences,
                            onOpenUserScripts = onOpenUserScripts,
                            activeUserScriptsCount = activeUserScriptsCount,
                            onOpenCrashReports = onOpenCrashReports,
                            onReplayOnboarding = onReplayOnboarding,
                            onOpenPrivacyPolicy = onOpenPrivacyPolicy,
                            onExportSettingsBackup = {
                                exportSettingsLauncher.launch("fevro-settings-backup.json")
                            },
                            onImportSettingsBackup = {
                                importSettingsLauncher.launch(arrayOf("application/json", "text/plain"))
                            },
                            onRequestResetSitePermissions = { showResetSitePermsConfirm = true },
                            onRequestResetAllSettings = { showResetAllSettingsConfirm = true }
                        )
                    }
                }
                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }

    if (showAddEngineDialog) {
        var name by remember { mutableStateOf("") }
        var template by remember { mutableStateOf("https://kagi.com/search?q={query}") }
        AlertDialog(
            onDismissRequest = { showAddEngineDialog = false },
            title = { Text("Add Custom Search Engine") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Engine Name") }, singleLine = true)
                    OutlinedTextField(
                        value = template,
                        onValueChange = { template = it },
                        label = { Text("Search URL (use {query})") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAddCustomSearchEngine(name, template)
                        showAddEngineDialog = false
                    },
                    enabled = name.isNotBlank() && template.isNotBlank()
                ) { Text("Add Engine") }
            },
            dismissButton = { TextButton(onClick = { showAddEngineDialog = false }) { Text("Cancel") } }
        )
    }

    if (showAddFilterSubDialog) {
        var name by remember { mutableStateOf("") }
        var url by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddFilterSubDialog = false },
            title = { Text("Add Filter List URL") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("List Name") }, singleLine = true)
                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it },
                        label = { Text("Hosts / EasyList URL") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAddCustomFilterSubscription(name, url)
                        showAddFilterSubDialog = false
                    },
                    enabled = url.isNotBlank()
                ) { Text("Subscribe") }
            },
            dismissButton = { TextButton(onClick = { showAddFilterSubDialog = false }) { Text("Cancel") } }
        )
    }

    if (showAddBlockRuleDialog) {
        var domain by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddBlockRuleDialog = false },
            title = { Text("Add Custom Blocked Domain") },
            text = {
                OutlinedTextField(
                    value = domain,
                    onValueChange = { domain = it },
                    label = { Text("Domain (e.g. tracker.example.com)") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAddCustomBlockedDomain(domain)
                        showAddBlockRuleDialog = false
                    },
                    enabled = domain.contains('.')
                ) { Text("Block Domain") }
            },
            dismissButton = { TextButton(onClick = { showAddBlockRuleDialog = false }) { Text("Cancel") } }
        )
    }

    if (showAddWhitelistDialog) {
        var domain by remember { mutableStateOf("") }
        val normalizedPreview = remember(domain) { SwiftShieldEngine.normalizeHost(domain) }
        val isDomainValid = remember(domain) { SwiftShieldEngine.isValidDomain(domain) }
        AlertDialog(
            onDismissRequest = { showAddWhitelistDialog = false },
            title = { Text("Add Whitelisted Site") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Enter a trusted domain to disable ad blocking for it and its subdomains.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = domain,
                        onValueChange = { domain = it },
                        label = { Text("Domain (e.g. example.com)") },
                        singleLine = true,
                        isError = domain.isNotBlank() && !isDomainValid,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("whitelist_domain_input")
                    )
                    if (isDomainValid && normalizedPreview != domain.trim().lowercase()) {
                        Text(
                            text = "Will whitelist: $normalizedPreview",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAddAllowlistedHost(domain)
                        showAddWhitelistDialog = false
                    },
                    enabled = isDomainValid,
                    modifier = Modifier.testTag("whitelist_dialog_confirm")
                ) { Text("Add Site") }
            },
            dismissButton = {
                TextButton(onClick = { showAddWhitelistDialog = false }) { Text(strings.cancel) }
            }
        )
    }

    if (showClearAllDataConfirm) {
        AlertDialog(
            onDismissRequest = { showClearAllDataConfirm = false },
            title = { Text("Clear All Browsing Data?") },
            text = { Text("This permanently deletes local browsing history, web cache, and site cookies.") },
            confirmButton = {
                Button(
                    onClick = {
                        showClearAllDataConfirm = false
                        onClearAllBrowsingData()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Clear Now") }
            },
            dismissButton = { TextButton(onClick = { showClearAllDataConfirm = false }) { Text("Cancel") } }
        )
    }

    if (showBurnSessionConfirm) {
        AlertDialog(
            onDismissRequest = { showBurnSessionConfirm = false },
            icon = {
                Icon(
                    imageVector = Icons.Filled.LocalFireDepartment,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(32.dp)
                )
            },
            title = { Text(strings.burnDialogTitle) },
            text = { Text(strings.burnDialogMessage) },
            confirmButton = {
                Button(
                    onClick = {
                        showBurnSessionConfirm = false
                        onBurnSession()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("settings_burn_confirm_button")
                ) { Text(strings.burnNow) }
            },
            dismissButton = {
                TextButton(onClick = { showBurnSessionConfirm = false }) { Text(strings.cancel) }
            }
        )
    }

    if (showResetSitePermsConfirm) {
        AlertDialog(
            onDismissRequest = { showResetSitePermsConfirm = false },
            title = { Text("Reset All Site Permissions?") },
            text = { Text("Clears all per-site Camera, Microphone, Location, JavaScript, Cookie, and Autoplay overrides.") },
            confirmButton = {
                Button(
                    onClick = {
                        showResetSitePermsConfirm = false
                        onResetAllSitePermissions()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Reset Permissions") }
            },
            dismissButton = { TextButton(onClick = { showResetSitePermsConfirm = false }) { Text("Cancel") } }
        )
    }

    if (showResetAllSettingsConfirm) {
        AlertDialog(
            onDismissRequest = { showResetAllSettingsConfirm = false },
            title = { Text("Reset All Settings?") },
            text = { Text("Restores all browser settings and customization preferences to their defaults. Your bookmarks, passwords, reading list, and downloads are kept.") },
            confirmButton = {
                Button(
                    onClick = {
                        showResetAllSettingsConfirm = false
                        onResetAllSettings()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Reset Defaults") }
            },
            dismissButton = { TextButton(onClick = { showResetAllSettingsConfirm = false }) { Text(strings.cancel) } }
        )
    }

    if (showLanguageDialog) {
        AlertDialog(
            onDismissRequest = { showLanguageDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Filled.Language,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = { Text(strings.chooseLanguageTitle) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AppLanguage.entries.forEach { lang ->
                        val isSelected = selectedLanguage == lang
                        Surface(
                            onClick = {
                                onSelectAppLanguage(lang)
                                showLanguageDialog = false
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                            },
                            border = if (isSelected) {
                                BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary)
                            } else {
                                BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("language_option_${lang.tag}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (lang == AppLanguage.SYSTEM) strings.systemDefaultLabel else lang.nativeName,
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = lang.englishName,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (lang.isRtl) {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = MaterialTheme.colorScheme.secondaryContainer
                                    ) {
                                        Text(
                                            text = "RTL",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = "Selected",
                                        tint = ShieldEmerald,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showLanguageDialog = false },
                    modifier = Modifier.testTag("language_dialog_close")
                ) {
                    Text(strings.close)
                }
            }
        )
    }
}
