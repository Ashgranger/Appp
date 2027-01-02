package com.fevro.browser.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fevro.browser.data.BrowserPreferencesState
import com.fevro.browser.data.DarkWebpageMode
import com.fevro.browser.data.ThemeMode
import com.fevro.browser.localization.AppLanguage
import com.fevro.browser.localization.AppStrings
import com.fevro.browser.viewmodel.SearchEngine
import com.fevro.browser.viewmodel.SettingsSection

internal sealed interface SettingsSearchResult {
    val id: String
    val title: String
    val subtitle: String
    val section: SettingsSection
    val keywords: String

    data class Toggle(
        override val id: String,
        override val title: String,
        override val subtitle: String,
        override val section: SettingsSection,
        override val keywords: String,
        val checked: Boolean,
        val onCheckedChange: (Boolean) -> Unit
    ) : SettingsSearchResult

    data class Action(
        override val id: String,
        override val title: String,
        override val subtitle: String,
        override val section: SettingsSection,
        override val keywords: String,
        val badgeText: String? = null,
        val onClick: () -> Unit
    ) : SettingsSearchResult
}

internal fun buildSearchableSettings(
    query: String,
    strings: AppStrings,
    selectedLanguage: AppLanguage,
    preferences: BrowserPreferencesState,
    searchEngines: List<SearchEngine>,
    isDefaultBrowser: Boolean,
    diagnostics: EngineDiagnosticsInfo,
    onUpdatePreferences: ((BrowserPreferencesState) -> BrowserPreferencesState) -> Unit,
    onOpenLanguageDialog: () -> Unit,
    onOpenCustomization: () -> Unit,
    onOpenStartPageCustomization: () -> Unit = onOpenCustomization,
    onRequestSetDefaultBrowser: () -> Unit,
    onOpenAddSearchEngineDialog: () -> Unit,
    onOpenFeedback: () -> Unit,
    onOpenAdBlocker: () -> Unit = {},
    onOpenUserScripts: () -> Unit = {},
    activeUserScriptsCount: Int = 0,
    onOpenCrashReports: () -> Unit = {},
    onReplayOnboarding: () -> Unit = {},
    onClearCacheOnly: () -> Unit,
    onUpdateFilterListsNow: () -> Unit,
    onOpenAddFilterSubDialog: () -> Unit,
    onOpenAddBlockRuleDialog: () -> Unit,
    allowlistedHostsCount: Int = 0,
    onOpenAddWhitelistDialog: () -> Unit = {},
    onRequestClearAllData: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenPasswordVault: () -> Unit = {},
    onRequestResetSitePermissions: () -> Unit,
    onRequestResetAllSettings: () -> Unit,
    onExportSettingsBackup: () -> Unit = {},
    onImportSettingsBackup: () -> Unit = {},
    onJumpToSection: (SettingsSection) -> Unit
): List<SettingsSearchResult> {
    val activeEngineName = searchEngines
        .firstOrNull { it.id == preferences.defaultSearchEngineId }
        ?.name ?: "Default"

    val darkWebLabel = when (preferences.darkWebpageMode) {
        DarkWebpageMode.OFF -> "Off"
        DarkWebpageMode.AUTO -> "Auto"
        DarkWebpageMode.ALWAYS -> "Always"
    }

    val allItems = listOf<SettingsSearchResult>(
        // --- GENERAL ---
        SettingsSearchResult.Action(
            id = "app_language",
            title = strings.appLanguageTitle,
            subtitle = "",
            section = SettingsSection.GENERAL,
            keywords = "language locale translation hindi spanish french arabic german japanese chinese rtl",
            badgeText = if (selectedLanguage == AppLanguage.SYSTEM) "AUTO" else selectedLanguage.nativeName,
            onClick = onOpenLanguageDialog
        ),
        SettingsSearchResult.Toggle(
            id = "use_system_theme",
            title = "Use System Theme",
            subtitle = "",
            section = SettingsSection.GENERAL,
            keywords = "theme dark light system amoled night appearance mode",
            checked = preferences.themeMode == ThemeMode.SYSTEM,
            onCheckedChange = { useSystem ->
                onUpdatePreferences { it.copy(themeMode = if (useSystem) ThemeMode.SYSTEM else ThemeMode.DARK) }
            }
        ),
        SettingsSearchResult.Action(
            id = "dark_web_pages",
            title = "Dark Web Pages",
            subtitle = "",
            section = SettingsSection.GENERAL,
            keywords = "dark mode webpage algorithmic darkening night reading theme",
            badgeText = darkWebLabel,
            onClick = { onJumpToSection(SettingsSection.GENERAL) }
        ),
        SettingsSearchResult.Toggle(
            id = "force_dark_mode",
            title = "Force Dark Mode",
            subtitle = "",
            section = SettingsSection.GENERAL,
            keywords = "force dark css override webview setForceDark night mode invert",
            checked = preferences.forceDarkWebPages,
            onCheckedChange = { enabled ->
                onUpdatePreferences {
                    it.copy(
                        forceDarkWebPages = enabled,
                        darkWebpageMode = when {
                            enabled -> DarkWebpageMode.ALWAYS
                            it.darkWebpageMode == DarkWebpageMode.ALWAYS -> DarkWebpageMode.AUTO
                            else -> it.darkWebpageMode
                        }
                    )
                }
            }
        ),
        SettingsSearchResult.Action(
            id = "wallpaper_and_theme",
            title = "Start Page Wallpaper & Theme",
            subtitle = "${preferences.startPageWallpaper.label} • ${preferences.themeMode.label}",
            section = SettingsSection.GENERAL,
            keywords = "wallpaper background theme accent color customization start page omnibox layout blur dim photo",
            onClick = onOpenCustomization
        ),
        SettingsSearchResult.Action(
            id = "start_page_layout",
            title = "Start Page Layout (Modern / Classic)",
            subtitle = preferences.startPageStyle.label,
            section = SettingsSection.GENERAL,
            keywords = "start page layout ui modern classic backup switch theme redesign quick access",
            badgeText = preferences.startPageStyle.label.substringBefore(" "),
            onClick = onOpenStartPageCustomization
        ),
        SettingsSearchResult.Action(
            id = "start_page_wallpaper",
            title = "Start Page Background Wallpaper",
            subtitle = "${preferences.startPageWallpaper.label} • Dim ${preferences.wallpaperDimAmount}% • Blur ${preferences.wallpaperBlurAmount}",
            section = SettingsSection.GENERAL,
            keywords = "wallpaper background photo image preset aurora midnight sunset forest ocean blur dim haze softness start page",
            badgeText = preferences.startPageWallpaper.label,
            onClick = onOpenStartPageCustomization
        ),
        SettingsSearchResult.Toggle(
            id = "start_page_shortcuts",
            title = "Show Quick Shortcut Tiles",
            subtitle = "",
            section = SettingsSection.GENERAL,
            keywords = "shortcuts speed dial tiles grid start page quick links show hide",
            checked = preferences.startPageShowShortcuts,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(startPageShowShortcuts = v) } }
        ),
        SettingsSearchResult.Action(
            id = "shortcut_tile_style",
            title = "Quick Shortcut Tile Shape & Style",
            subtitle = "${preferences.speedDialColumns} columns per row",
            section = SettingsSection.GENERAL,
            keywords = "shortcut tile shape style rounded circle soft card glass minimal columns grid start page",
            badgeText = "${preferences.shortcutTileShape.label} • ${preferences.shortcutTileStyle.label}",
            onClick = onOpenStartPageCustomization
        ),
        SettingsSearchResult.Toggle(
            id = "shortcut_tile_labels",
            title = "Show Shortcut Tile Labels",
            subtitle = "",
            section = SettingsSection.GENERAL,
            keywords = "shortcut tile labels title text names hide show start page",
            checked = preferences.showShortcutLabels,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(showShortcutLabels = v) } }
        ),
        SettingsSearchResult.Action(
            id = "manage_shortcuts",
            title = "Manage Pinned Shortcuts",
            subtitle = "Add, edit, or remove quick shortcut tiles",
            section = SettingsSection.GENERAL,
            keywords = "manage pinned shortcuts speed dial add edit remove delete start page",
            onClick = onOpenStartPageCustomization
        ),
        SettingsSearchResult.Action(
            id = "default_browser",
            title = if (isDefaultBrowser) strings.isDefaultBrowserTitle else strings.setDefaultBrowserTitle,
            subtitle = "",
            section = SettingsSection.GENERAL,
            keywords = "default browser system links open handler",
            badgeText = if (isDefaultBrowser) "Active" else "Set",
            onClick = onRequestSetDefaultBrowser
        ),
        SettingsSearchResult.Action(
            id = "search_engine",
            title = strings.searchEngineSection,
            subtitle = "",
            section = SettingsSection.GENERAL,
            keywords = "search engine google duckduckgo brave bing startpage ecosia yahoo custom",
            badgeText = activeEngineName,
            onClick = { onJumpToSection(SettingsSection.GENERAL) }
        ),
        SettingsSearchResult.Action(
            id = "add_custom_search_engine",
            title = "Add Custom Search Engine",
            subtitle = "",
            section = SettingsSection.GENERAL,
            keywords = "custom search engine url template kagi",
            onClick = onOpenAddSearchEngineDialog
        ),
        SettingsSearchResult.Toggle(
            id = "live_search_suggestions",
            title = strings.liveSearchSuggestions,
            subtitle = "",
            section = SettingsSection.GENERAL,
            keywords = "search suggestions autocomplete omnibox predictions",
            checked = preferences.searchSuggestionsEnabled,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(searchSuggestionsEnabled = v) } }
        ),
        SettingsSearchResult.Toggle(
            id = "search_bangs",
            title = "Omnibox Search Bangs (!g, !gh, !w, !yt, !rd)",
            subtitle = "",
            section = SettingsSection.GENERAL,
            keywords = "bangs shortcuts !g !gh !w !yt !rd !ddg !so !mdn omnibox search quick",
            checked = preferences.searchBangsEnabled,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(searchBangsEnabled = v) } }
        ),
        SettingsSearchResult.Toggle(
            id = "quick_scroll_buttons",
            title = "Quick-Scroll Buttons",
            subtitle = "",
            section = SettingsSection.GENERAL,
            keywords = "scroll top bottom edge quick buttons navigation",
            checked = preferences.quickScrollButtonsEnabled,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(quickScrollButtonsEnabled = v) } }
        ),
        SettingsSearchResult.Toggle(
            id = "volume_key_scroll",
            title = "Volume-Key Page Scroll",
            subtitle = "",
            section = SettingsSection.GENERAL,
            keywords = "volume buttons keys hardware page scroll reading navigation",
            checked = preferences.volumeKeyScrollEnabled,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(volumeKeyScrollEnabled = v) } }
        ),
        SettingsSearchResult.Toggle(
            id = "eye_care_warmth",
            title = "Eye-Care Night Warmth Filter",
            subtitle = "${preferences.eyeCareWarmthPercent}%",
            section = SettingsSection.GENERAL,
            keywords = "eye care night shift blue light warmth amber filter reading comfort bedtime",
            checked = preferences.eyeCareFilterEnabled,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(eyeCareFilterEnabled = v) } }
        ),
        SettingsSearchResult.Toggle(
            id = "bionic_reading",
            title = "Bionic Focus Reading",
            subtitle = "",
            section = SettingsSection.GENERAL,
            keywords = "bionic reading reader focus speed bold typography article",
            checked = preferences.readerBionicReadingEnabled,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(readerBionicReadingEnabled = v) } }
        ),
        SettingsSearchResult.Toggle(
            id = "keep_screen_on_reader",
            title = "Keep Screen On in Reader Mode",
            subtitle = "",
            section = SettingsSection.GENERAL,
            keywords = "keep screen on awake sleep dim reader article",
            checked = preferences.keepScreenOnInReader,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(keepScreenOnInReader = v) } }
        ),
        SettingsSearchResult.Action(
            id = "tab_open_position",
            title = "New Tab Placement",
            subtitle = "",
            section = SettingsSection.GENERAL,
            keywords = "tab open position placement next to current end of list order",
            badgeText = preferences.tabOpenPosition.label,
            onClick = { onJumpToSection(SettingsSection.GENERAL) }
        ),
        SettingsSearchResult.Toggle(
            id = "default_desktop_mode",
            title = strings.requestDesktopByDefault,
            subtitle = "",
            section = SettingsSection.GENERAL,
            keywords = "desktop site mode viewport pc web",
            checked = preferences.defaultDesktopMode,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(defaultDesktopMode = v) } }
        ),
        SettingsSearchResult.Action(
            id = "default_text_zoom",
            title = strings.defaultPageTextZoom,
            subtitle = "",
            section = SettingsSection.GENERAL,
            keywords = "zoom text font size scale accessibility reading",
            badgeText = "${preferences.defaultTextZoomPercent}%",
            onClick = { onJumpToSection(SettingsSection.GENERAL) }
        ),
        SettingsSearchResult.Action(
            id = "startup_behavior",
            title = "On Startup",
            subtitle = "",
            section = SettingsSection.GENERAL,
            keywords = "startup open launch restore tabs start page continue",
            badgeText = preferences.startupBehavior.label,
            onClick = { onJumpToSection(SettingsSection.GENERAL) }
        ),
        SettingsSearchResult.Toggle(
            id = "open_links_background",
            title = "Open New Links in Background",
            subtitle = "",
            section = SettingsSection.GENERAL,
            keywords = "tabs links background open new tab",
            checked = preferences.openLinksInBackground,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(openLinksInBackground = v) } }
        ),
        SettingsSearchResult.Toggle(
            id = "confirm_close_all_tabs",
            title = "Confirm Before Closing All Tabs",
            subtitle = "",
            section = SettingsSection.GENERAL,
            keywords = "tabs close all confirmation switcher prompt",
            checked = preferences.confirmCloseAllTabs,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(confirmCloseAllTabs = v) } }
        ),
        SettingsSearchResult.Toggle(
            id = "form_autofill",
            title = "Form Autofill",
            subtitle = "",
            section = SettingsSection.GENERAL,
            keywords = "autofill form input remember address",
            checked = preferences.saveFormAutofill,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(saveFormAutofill = v) } }
        ),
        SettingsSearchResult.Toggle(
            id = "password_manager",
            title = "Enable Password Manager & Auto-Fill",
            subtitle = "",
            section = SettingsSection.GENERAL,
            keywords = "password manager vault login credentials autofill encrypted",
            checked = preferences.passwordManagerEnabled,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(passwordManagerEnabled = v) } }
        ),
        SettingsSearchResult.Toggle(
            id = "offer_save_passwords",
            title = "Offer to Save Passwords",
            subtitle = "",
            section = SettingsSection.GENERAL,
            keywords = "save password prompt ask login credentials password manager",
            checked = preferences.autoPromptSavePasswords,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(autoPromptSavePasswords = v) } }
        ),
        SettingsSearchResult.Action(
            id = "open_password_vault",
            title = "Open Password Manager",
            subtitle = "${diagnostics.savedPasswordsCount} saved",
            section = SettingsSection.GENERAL,
            keywords = "password manager vault login credentials autofill passwords",
            badgeText = if (diagnostics.savedPasswordsCount > 0) "${diagnostics.savedPasswordsCount}" else null,
            onClick = onOpenPasswordVault
        ),
        SettingsSearchResult.Action(
            id = "send_feedback",
            title = "Send Quick Feedback",
            subtitle = "",
            section = SettingsSection.GENERAL,
            keywords = "feedback support report bug contact",
            onClick = onOpenFeedback
        ),

        // --- ENGINE & SPEED ---
        SettingsSearchResult.Toggle(
            id = "turbo_mode",
            title = "Turbo Speed Mode",
            subtitle = "",
            section = SettingsSection.ENGINE,
            keywords = "turbo speed fast performance optimize engine iframe",
            checked = preferences.turboModeEnabled,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(turboModeEnabled = v) } }
        ),
        SettingsSearchResult.Toggle(
            id = "css_perf",
            title = "CSS & Layout Acceleration",
            subtitle = "",
            section = SettingsSection.ENGINE,
            keywords = "css layout acceleration rendering paint scroll speed",
            checked = preferences.cssPerfOptimizationEnabled,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(cssPerfOptimizationEnabled = v) } }
        ),
        SettingsSearchResult.Toggle(
            id = "block_autoplay",
            title = "Block Automatic Media Playback",
            subtitle = "",
            section = SettingsSection.ENGINE,
            keywords = "autoplay video audio media sound mute playback",
            checked = preferences.requireUserGestureForMedia,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(requireUserGestureForMedia = v) } }
        ),
        SettingsSearchResult.Action(
            id = "image_loading_policy",
            title = "Image Loading Policy",
            subtitle = "",
            section = SettingsSection.ENGINE,
            keywords = "images data saver block pictures lazy load bandwidth",
            badgeText = preferences.imageLoadingPolicy.label,
            onClick = { onJumpToSection(SettingsSection.ENGINE) }
        ),
        SettingsSearchResult.Action(
            id = "web_cache_mode",
            title = "HTTP & WebView Cache Policy",
            subtitle = "",
            section = SettingsSection.ENGINE,
            keywords = "cache http offline network storage speed",
            badgeText = preferences.webCacheMode.label,
            onClick = { onJumpToSection(SettingsSection.ENGINE) }
        ),
        SettingsSearchResult.Action(
            id = "clear_cache_only",
            title = "Clear Web Cache Only (Keep Logins)",
            subtitle = "",
            section = SettingsSection.ENGINE,
            keywords = "clear cache clean storage temporary files",
            onClick = onClearCacheOnly
        ),
        SettingsSearchResult.Action(
            id = "user_agent_profile",
            title = "User-Agent Profile",
            subtitle = "",
            section = SettingsSection.ENGINE,
            keywords = "user agent ua spoof chrome desktop windows macos linux safari iphone custom",
            badgeText = preferences.userAgentProfile.label,
            onClick = { onJumpToSection(SettingsSection.ENGINE) }
        ),

        // --- SHIELD & PRIVACY ---
        SettingsSearchResult.Toggle(
            id = "shield_global",
            title = "Enable Fevro Shield Globally",
            subtitle = "${diagnostics.activeFilterRules} rules",
            section = SettingsSection.SHIELD,
            keywords = "adblock ad blocker shield tracker privacy filter",
            checked = preferences.shieldEnabledGlobally,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(shieldEnabledGlobally = v) } }
        ),
        SettingsSearchResult.Toggle(
            id = "cosmetic_blocking",
            title = "Cosmetic Ad Hiding & Slot Collapse",
            subtitle = "",
            section = SettingsSection.SHIELD,
            keywords = "cosmetic ads banners sponsored hide collapse",
            checked = preferences.cosmeticBlockingEnabled,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(cosmeticBlockingEnabled = v) } }
        ),
        SettingsSearchResult.Toggle(
            id = "strip_tracking_params",
            title = "Strip URL Tracking Parameters",
            subtitle = "",
            section = SettingsSection.SHIELD,
            keywords = "utm fbclid gclid tracking url strip clean referral privacy",
            checked = preferences.stripTrackingParamsEnabled,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(stripTrackingParamsEnabled = v) } }
        ),
        SettingsSearchResult.Toggle(
            id = "block_popups",
            title = "Block Popups & Ad Redirects",
            subtitle = "",
            section = SettingsSection.SHIELD,
            keywords = "popup popunder redirect hijack window adblock",
            checked = preferences.blockPopupsAndRedirects,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(blockPopupsAndRedirects = v) } }
        ),
        SettingsSearchResult.Action(
            id = "open_ad_blocker_manager",
            title = "Ad Blocker Manager",
            subtitle = if (preferences.shieldEnabledGlobally) "${diagnostics.activeFilterRules} rules active" else "Paused",
            section = SettingsSection.SHIELD,
            keywords = "ad blocker manager adblock shield filters allowlist rules trackers",
            onClick = onOpenAdBlocker
        ),
        SettingsSearchResult.Toggle(
            id = "block_ads_category",
            title = "Block Ads",
            subtitle = "",
            section = SettingsSection.SHIELD,
            keywords = "ads category adblock shield",
            checked = preferences.blockAds,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(blockAds = v) } }
        ),
        SettingsSearchResult.Toggle(
            id = "block_trackers_category",
            title = "Block Trackers",
            subtitle = "",
            section = SettingsSection.SHIELD,
            keywords = "trackers analytics telemetry shield privacy",
            checked = preferences.blockTrackers,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(blockTrackers = v) } }
        ),
        SettingsSearchResult.Toggle(
            id = "block_social_category",
            title = "Block Social Widgets",
            subtitle = "",
            section = SettingsSection.SHIELD,
            keywords = "social facebook twitter widgets trackers",
            checked = preferences.blockSocial,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(blockSocial = v) } }
        ),
        SettingsSearchResult.Toggle(
            id = "block_annoyances_category",
            title = "Block Cookie Banners & Annoyances",
            subtitle = "",
            section = SettingsSection.SHIELD,
            keywords = "banners annoyances cookie popups consent overlays",
            checked = preferences.blockAnnoyances,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(blockAnnoyances = v) } }
        ),
        SettingsSearchResult.Action(
            id = "filter_subscriptions",
            title = "Update Filter Subscriptions",
            subtitle = "",
            section = SettingsSection.SHIELD,
            keywords = "filter list easylist subscription update rules",
            onClick = onUpdateFilterListsNow
        ),
        SettingsSearchResult.Action(
            id = "add_filter_url",
            title = "Add Custom Filter List URL",
            subtitle = "",
            section = SettingsSection.SHIELD,
            keywords = "filter list url subscribe hosts easylist custom",
            onClick = onOpenAddFilterSubDialog
        ),
        SettingsSearchResult.Action(
            id = "whitelisted_sites",
            title = "Whitelisted Sites",
            subtitle = "",
            section = SettingsSection.SHIELD,
            keywords = "whitelist allowlist trusted sites disable ad blocker exception pause domain",
            badgeText = if (allowlistedHostsCount > 0) "$allowlistedHostsCount sites" else "Manage",
            onClick = { onJumpToSection(SettingsSection.SHIELD) }
        ),
        SettingsSearchResult.Action(
            id = "add_whitelisted_site",
            title = "Add Whitelisted Site",
            subtitle = "",
            section = SettingsSection.SHIELD,
            keywords = "add whitelist allowlist trusted domain disable adblock",
            onClick = onOpenAddWhitelistDialog
        ),
        SettingsSearchResult.Action(
            id = "add_custom_block_domain",
            title = "Add Custom Blocked Domain",
            subtitle = "",
            section = SettingsSection.SHIELD,
            keywords = "block domain custom rule blacklist host",
            onClick = onOpenAddBlockRuleDialog
        ),
        SettingsSearchResult.Action(
            id = "secure_dns",
            title = "Secure DNS (DNS-over-HTTPS)",
            subtitle = "",
            section = SettingsSection.SHIELD,
            keywords = "dns doh cloudflare quad9 adguard nextdns google encrypted private dns",
            badgeText = preferences.secureDnsProvider.label,
            onClick = { onJumpToSection(SettingsSection.SHIELD) }
        ),
        SettingsSearchResult.Toggle(
            id = "safe_browsing",
            title = "Safe Browsing Warnings",
            subtitle = "",
            section = SettingsSection.SHIELD,
            keywords = "safe browsing phishing malware crypto wallet drainer warning security",
            checked = preferences.safeBrowsingWarningsEnabled,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(safeBrowsingWarningsEnabled = v) } }
        ),
        SettingsSearchResult.Toggle(
            id = "swipe_up_url_tabs",
            title = "Swipe Up on URL Bar for Tabs",
            subtitle = "",
            section = SettingsSection.GENERAL,
            keywords = "gesture swipe up url address bar tab switcher navigation",
            checked = preferences.swipeUpUrlBarForTabs,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(swipeUpUrlBarForTabs = v) } }
        ),
        SettingsSearchResult.Action(
            id = "toolbar_quick_actions",
            title = "Toolbar Quick Action Shortcuts",
            subtitle = "${preferences.toolbarQuickAction1.label}, ${preferences.toolbarQuickAction2.label}",
            section = SettingsSection.GENERAL,
            keywords = "toolbar shortcut button quick action reader share translate burn new tab qr screenshot bottom bar",
            onClick = { onOpenCustomization() }
        ),
        SettingsSearchResult.Toggle(
            id = "https_only",
            title = "HTTPS-Only Mode",
            subtitle = "",
            section = SettingsSection.SHIELD,
            keywords = "https http upgrade ssl tls encryption security",
            checked = preferences.httpsOnlyMode,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(httpsOnlyMode = v) } }
        ),
        SettingsSearchResult.Toggle(
            id = "block_third_party_cookies",
            title = "Block Third-Party Cookies",
            subtitle = "",
            section = SettingsSection.SHIELD,
            keywords = "cookies third party cross site tracking privacy",
            checked = preferences.blockThirdPartyCookies,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(blockThirdPartyCookies = v) } }
        ),
        SettingsSearchResult.Toggle(
            id = "send_dnt",
            title = "Send Do Not Track (DNT: 1)",
            subtitle = "",
            section = SettingsSection.SHIELD,
            keywords = "dnt do not track header privacy",
            checked = preferences.sendDoNotTrack,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(sendDoNotTrack = v) } }
        ),
        SettingsSearchResult.Toggle(
            id = "send_gpc",
            title = "Send Global Privacy Control (Sec-GPC: 1)",
            subtitle = "",
            section = SettingsSection.SHIELD,
            keywords = "gpc global privacy control header opt out",
            checked = preferences.sendGlobalPrivacyControl,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(sendGlobalPrivacyControl = v) } }
        ),
        SettingsSearchResult.Toggle(
            id = "webrtc_protection",
            title = "WebRTC IP Leak Protection",
            subtitle = "",
            section = SettingsSection.SHIELD,
            keywords = "webrtc ip leak vpn privacy protection",
            checked = preferences.enableWebRtcProtection,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(enableWebRtcProtection = v) } }
        ),
        SettingsSearchResult.Toggle(
            id = "anti_fingerprinting",
            title = "Anti-Fingerprinting Protection",
            subtitle = "",
            section = SettingsSection.SHIELD,
            keywords = "fingerprint anti fingerprinting privacy canvas hardware",
            checked = preferences.enableAntiFingerprinting,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(enableAntiFingerprinting = v) } }
        ),
        SettingsSearchResult.Toggle(
            id = "block_incognito_screenshots",
            title = "Block Incognito Screenshots",
            subtitle = "",
            section = SettingsSection.SHIELD,
            keywords = "incognito private screenshot screen record flag secure privacy lock",
            checked = preferences.blockIncognitoScreenshots,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(blockIncognitoScreenshots = v) } }
        ),
        SettingsSearchResult.Toggle(
            id = "clear_history_on_exit",
            title = "Clear History on Exit",
            subtitle = "",
            section = SettingsSection.SHIELD,
            keywords = "clear history exit close cleanup auto delete",
            checked = preferences.clearHistoryOnExit,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(clearHistoryOnExit = v) } }
        ),
        SettingsSearchResult.Toggle(
            id = "clear_cache_on_exit",
            title = "Clear Cache on Exit",
            subtitle = "",
            section = SettingsSection.SHIELD,
            keywords = "clear cache exit close cleanup auto delete",
            checked = preferences.clearCacheOnExit,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(clearCacheOnExit = v) } }
        ),
        SettingsSearchResult.Toggle(
            id = "clear_cookies_on_exit",
            title = "Clear Cookies & Site Storage on Exit",
            subtitle = "",
            section = SettingsSection.SHIELD,
            keywords = "clear cookies storage exit close logout cleanup",
            checked = preferences.clearCookiesOnExit,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(clearCookiesOnExit = v) } }
        ),
        SettingsSearchResult.Action(
            id = "clear_all_browsing_data",
            title = "Clear All History, Cache & Cookies",
            subtitle = "",
            section = SettingsSection.SHIELD,
            keywords = "clear data delete history cache cookies wipe reset",
            onClick = onRequestClearAllData
        ),

        // --- DOWNLOADS ---
        SettingsSearchResult.Action(
            id = "open_downloads_manager",
            title = "Open Downloads Manager",
            subtitle = "",
            section = SettingsSection.DOWNLOADS,
            keywords = "downloads manager files pause resume storage",
            badgeText = "${diagnostics.downloadsCount} files",
            onClick = onOpenDownloads
        ),
        SettingsSearchResult.Toggle(
            id = "download_wifi_only",
            title = "Download on Wi-Fi Only",
            subtitle = "",
            section = SettingsSection.DOWNLOADS,
            keywords = "download wifi cellular mobile data pause network",
            checked = preferences.downloadWifiOnly,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(downloadWifiOnly = v) } }
        ),
        SettingsSearchResult.Toggle(
            id = "ask_before_downloading",
            title = "Ask Before Downloading",
            subtitle = "",
            section = SettingsSection.DOWNLOADS,
            keywords = "download confirm ask prompt file",
            checked = preferences.askBeforeDownloading,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(askBeforeDownloading = v) } }
        ),
        SettingsSearchResult.Toggle(
            id = "auto_retry_downloads",
            title = "Auto-Retry Failed Transfers",
            subtitle = "",
            section = SettingsSection.DOWNLOADS,
            keywords = "download retry resume network failed",
            checked = preferences.autoRetryDownloads,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(autoRetryDownloads = v) } }
        ),
        SettingsSearchResult.Action(
            id = "max_concurrent_downloads",
            title = "Max Concurrent Downloads",
            subtitle = "",
            section = SettingsSection.DOWNLOADS,
            keywords = "concurrent parallel simultaneous queue downloads speed",
            badgeText = "${preferences.maxConcurrentDownloads}",
            onClick = { onJumpToSection(SettingsSection.DOWNLOADS) }
        ),

        // --- ADVANCED ---
        SettingsSearchResult.Action(
            id = "userscripts_css",
            title = "Userscripts & Custom CSS",
            subtitle = "",
            section = SettingsSection.ADVANCED,
            keywords = "userscripts custom css javascript inject style rules tampermonkey script",
            badgeText = if (activeUserScriptsCount > 0) "$activeUserScriptsCount active" else null,
            onClick = onOpenUserScripts
        ),
        SettingsSearchResult.Toggle(
            id = "enable_javascript",
            title = "Enable JavaScript",
            subtitle = "",
            section = SettingsSection.ADVANCED,
            keywords = "javascript js scripting web platform security",
            checked = preferences.javaScriptEnabled,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(javaScriptEnabled = v) } }
        ),
        SettingsSearchResult.Toggle(
            id = "dom_storage",
            title = "DOM Storage (LocalStorage & IndexedDB)",
            subtitle = "",
            section = SettingsSection.ADVANCED,
            keywords = "dom localstorage indexeddb storage database web",
            checked = preferences.domStorageEnabled,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(domStorageEnabled = v) } }
        ),
        SettingsSearchResult.Toggle(
            id = "allow_geolocation",
            title = "Allow Geolocation Requests Globally",
            subtitle = "",
            section = SettingsSection.ADVANCED,
            keywords = "location gps geolocation permission privacy",
            checked = preferences.allowGeolocationGlobally,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(allowGeolocationGlobally = v) } }
        ),
        SettingsSearchResult.Toggle(
            id = "pinch_to_zoom",
            title = "Pinch-to-Zoom Web Pages",
            subtitle = "",
            section = SettingsSection.ADVANCED,
            keywords = "pinch zoom gesture touch accessibility",
            checked = preferences.supportPinchZoom,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(supportPinchZoom = v) } }
        ),
        SettingsSearchResult.Toggle(
            id = "force_enable_zoom",
            title = "Force Enable Zoom on All Sites",
            subtitle = "",
            section = SettingsSection.ADVANCED,
            keywords = "force zoom accessibility viewport scalable",
            checked = preferences.forceEnableZoom,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(forceEnableZoom = v) } }
        ),
        SettingsSearchResult.Toggle(
            id = "hardware_acceleration",
            title = "Hardware GPU Acceleration",
            subtitle = "",
            section = SettingsSection.ADVANCED,
            keywords = "hardware gpu acceleration rendering graphics performance",
            checked = preferences.hardwareAcceleration,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(hardwareAcceleration = v) } }
        ),
        SettingsSearchResult.Toggle(
            id = "open_external_apps",
            title = "Open Links in External Apps",
            subtitle = "",
            section = SettingsSection.ADVANCED,
            keywords = "external apps deep links intent mailto maps youtube",
            checked = preferences.openLinksInExternalApps,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(openLinksInExternalApps = v) } }
        ),
        SettingsSearchResult.Action(
            id = "mixed_content_policy",
            title = "Transport & Mixed Content Security",
            subtitle = "",
            section = SettingsSection.ADVANCED,
            keywords = "mixed content http https insecure security transport",
            badgeText = preferences.mixedContentPolicy.label,
            onClick = { onJumpToSection(SettingsSection.ADVANCED) }
        ),
        SettingsSearchResult.Toggle(
            id = "webview_debugging",
            title = "Remote WebView Debugging (USB)",
            subtitle = "",
            section = SettingsSection.ADVANCED,
            keywords = "debug devtools inspect usb adb developer webview",
            checked = preferences.webViewDebuggingEnabled,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(webViewDebuggingEnabled = v) } }
        ),
        SettingsSearchResult.Action(
            id = "crash_reports",
            title = "Crash Reports & Diagnostics",
            subtitle = "",
            section = SettingsSection.ADVANCED,
            keywords = "crash report bug error stacktrace log anr renderer diagnostic freeze",
            badgeText = if (diagnostics.crashReportsCount > 0) "${diagnostics.crashReportsCount}" else null,
            onClick = onOpenCrashReports
        ),
        SettingsSearchResult.Toggle(
            id = "crash_reporting_enabled",
            title = "Capture Crash Reports",
            subtitle = "",
            section = SettingsSection.ADVANCED,
            keywords = "crash report capture error log stability diagnostics",
            checked = preferences.crashReportingEnabled,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(crashReportingEnabled = v) } }
        ),
        SettingsSearchResult.Action(
            id = "reset_site_permissions",
            title = "Reset Per-Site Permission Overrides",
            subtitle = "",
            section = SettingsSection.ADVANCED,
            keywords = "site permissions camera mic microphone location reset overrides",
            badgeText = "${diagnostics.sitePermissionOverridesCount}",
            onClick = onRequestResetSitePermissions
        ),
        SettingsSearchResult.Toggle(
            id = "background_audio_playback",
            title = "Background Media Playback",
            subtitle = "",
            section = SettingsSection.ADVANCED,
            keywords = "background audio video pip picture in picture media music playback",
            checked = preferences.backgroundAudioEnabled,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(backgroundAudioEnabled = v) } }
        ),
        SettingsSearchResult.Action(
            id = "tabs_and_gestures_auto_archive",
            title = "Tabs & Gestures (Auto-Archive & Swipe)",
            subtitle = "${preferences.tabAutoArchivePeriod.label} • ${preferences.omniboxPosition.label}",
            section = SettingsSection.GENERAL,
            keywords = "tabs gestures auto archive inactive duplicates swipe one handed bottom bar",
            badgeText = preferences.tabAutoArchivePeriod.label,
            onClick = onOpenCustomization
        ),
        SettingsSearchResult.Action(
            id = "replay_onboarding",
            title = "Replay Quick Setup Guide",
            subtitle = "",
            section = SettingsSection.ADVANCED,
            keywords = "onboarding setup guide welcome wizard default browser layout",
            onClick = onReplayOnboarding
        ),
        SettingsSearchResult.Action(
            id = "about_version",
            title = "About Fevro Browser",
            subtitle = "",
            section = SettingsSection.ADVANCED,
            keywords = "about version build number info data safety fevro",
            badgeText = "v${com.fevro.browser.BuildConfig.VERSION_NAME}",
            onClick = { onJumpToSection(SettingsSection.ADVANCED) }
        ),
        SettingsSearchResult.Action(
            id = "export_settings_backup",
            title = "Export Settings Backup (JSON)",
            subtitle = "",
            section = SettingsSection.ADVANCED,
            keywords = "export backup json settings save transfer portability",
            onClick = onExportSettingsBackup
        ),
        SettingsSearchResult.Action(
            id = "import_settings_backup",
            title = "Import Settings Backup (JSON)",
            subtitle = "",
            section = SettingsSection.ADVANCED,
            keywords = "import restore backup json settings transfer",
            onClick = onImportSettingsBackup
        ),
        SettingsSearchResult.Action(
            id = "reset_all_settings",
            title = "Reset All Browser Settings to Defaults",
            subtitle = "",
            section = SettingsSection.ADVANCED,
            keywords = "reset default factory restore settings",
            onClick = onRequestResetAllSettings
        )
    )

    val tokens = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (tokens.isEmpty()) return emptyList()

    return allItems.filter { item ->
        val sectionLabel = strings.settingsTabLabel(item.section).lowercase()
        val haystack = "${item.title} ${item.subtitle} ${item.keywords} $sectionLabel".lowercase()
        tokens.all { token -> haystack.contains(token) }
    }
}

internal fun LazyListScope.settingsSearchResultsList(
    query: String,
    results: List<SettingsSearchResult>,
    strings: AppStrings,
    onClearSearch: () -> Unit
) {
    if (results.isEmpty()) {
        item(key = "settings_search_empty") {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_search_empty_state")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.SearchOff,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(36.dp)
                    )
                    Text(
                        text = "No settings match \"$query\"",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Try keywords like dark mode, DNS, Wi-Fi, language, ads, zoom, or password.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    OutlinedButton(
                        onClick = onClearSearch,
                        modifier = Modifier.testTag("settings_search_empty_clear")
                    ) {
                        Text("Clear search")
                    }
                }
            }
        }
        return
    }

    item(key = "settings_search_count") {
        Text(
            text = if (results.size == 1) "1 matching setting" else "${results.size} matching settings",
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
    }

    items(results, key = { it.id }) { result ->
        SettingsSearchResultCard(
            result = result,
            sectionLabel = strings.settingsTabLabel(result.section)
        )
    }
}

@Composable
private fun SettingsSearchResultCard(
    result: SettingsSearchResult,
    sectionLabel: String
) {
    when (result) {
        is SettingsSearchResult.Toggle -> {
            Surface(
                onClick = { result.onCheckedChange(!result.checked) },
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_search_result_${result.id}")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        SearchSectionChip(label = sectionLabel)
                        Text(
                            text = result.title,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (result.subtitle.isNotBlank()) {
                            Text(
                                text = result.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Switch(
                        checked = result.checked,
                        onCheckedChange = result.onCheckedChange,
                        modifier = Modifier.testTag("settings_search_switch_${result.id}")
                    )
                }
            }
        }

        is SettingsSearchResult.Action -> {
            Surface(
                onClick = result.onClick,
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_search_result_${result.id}")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        SearchSectionChip(label = sectionLabel)
                        Text(
                            text = result.title,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (result.subtitle.isNotBlank()) {
                            Text(
                                text = result.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (!result.badgeText.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = result.badgeText,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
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
}

@Composable
private fun SearchSectionChip(label: String) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
        )
    }
}
