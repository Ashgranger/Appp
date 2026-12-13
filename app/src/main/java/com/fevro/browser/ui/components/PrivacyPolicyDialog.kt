package com.fevro.browser.ui.components

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.fevro.browser.BuildConfig
import java.util.Locale

object PrivacyPolicyConfig {
    const val PRIVACY_POLICY_URL = "https://ashgranger.github.io/Pry/"
    const val DEVELOPER_NAME = "ashgranger"
    const val APP_NAME_EN = "Fevro Browser"
    const val APP_NAME_ZH = "Fevro 浏览器"

    fun shouldDefaultToChinese(
        chinaMainlandEdition: Boolean = com.fevro.browser.data.RegionDetector.isChinaMainland,
        locale: Locale = Locale.getDefault()
    ): Boolean {
        return chinaMainlandEdition || locale.language.equals("zh", ignoreCase = true)
    }

    fun isAnalyticsActiveForRegion(): Boolean {
        return BuildConfig.FIREBASE_ANALYTICS_ENABLED && !com.fevro.browser.data.RegionDetector.isChinaMainland
    }
}

/**
 * Lightweight synchronous consent store so Application.onCreate() and ViewModel startup
 * can strictly defer SDK initialization/collection until the user accepts the Privacy Policy.
 */
object PrivacyConsentStore {
    private const val PREFS_NAME = "fevro_privacy_consent_v1"
    private const val KEY_ACCEPTED = "privacy_policy_accepted"

    fun isAccepted(context: Context): Boolean {
        return context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_ACCEPTED, false)
    }

    fun markAccepted(context: Context) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ACCEPTED, true)
            .apply()
    }

    fun reset(context: Context) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ACCEPTED, false)
            .apply()
    }
}

@Composable
fun FirstLaunchPrivacyDialog(
    onAgree: () -> Unit,
    onDisagreeAndExit: () -> Unit,
    onOpenOnlinePolicy: (String) -> Unit
) {
    var showChinese by rememberSaveable {
        mutableStateOf(PrivacyPolicyConfig.shouldDefaultToChinese())
    }
    var showFullPolicy by rememberSaveable { mutableStateOf(false) }

    Dialog(
        onDismissRequest = { /* Mandatory consent choice on first launch */ },
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp,
                shadowElevation = 16.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .testTag("privacy_consent_dialog")
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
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
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.VerifiedUser,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = if (showChinese) "隐私政策提示" else "Privacy Policy",
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (showChinese) {
                                        "${PrivacyPolicyConfig.APP_NAME_ZH} · 开发者：${PrivacyPolicyConfig.DEVELOPER_NAME}"
                                    } else {
                                        "${PrivacyPolicyConfig.APP_NAME_EN} · Developer: ${PrivacyPolicyConfig.DEVELOPER_NAME}"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        PrivacyLanguageToggle(
                            showChinese = showChinese,
                            onSelectChinese = { showChinese = it }
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (showChinese) {
                            Text(
                                text = "欢迎使用 ${PrivacyPolicyConfig.APP_NAME_ZH}（${PrivacyPolicyConfig.APP_NAME_EN}），本应用由开发者 ${PrivacyPolicyConfig.DEVELOPER_NAME} 提供。我们非常重视您的个人信息与隐私保护。在您开始使用前，请仔细阅读并充分理解完整《隐私政策》。",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            PrivacyBulletItem(
                                title = "本地优先存储",
                                body = "您的浏览历史、书签、下载记录、阅读列表及加密密码库均仅存储在您的设备本地，您可随时在设置中一键清除。"
                            )
                            PrivacyBulletItem(
                                title = "按需申请系统权限",
                                body = "相机、麦克风、位置信息及通知等权限仅在您主动访问需要相应功能的网页或触发下载/语音搜索时向您申请，拒绝授权不影响基础网页浏览。"
                            )
                            PrivacyBulletItem(
                                title = "数据收集说明",
                                body = if (PrivacyPolicyConfig.isAnalyticsActiveForRegion()) {
                                    "本应用不收集您的浏览网址、搜索关键词或账号密码。在您点击“同意并继续”后，应用仅统计匿名启动次数和功能使用概览以改进稳定性；无痕模式下不记录任何使用统计。"
                                } else {
                                    "本版本不集成或启用任何第三方统计分析 SDK，不会向第三方上报您的设备标识符、浏览网址或搜索记录。"
                                }
                            )
                        } else {
                            Text(
                                text = "Welcome to ${PrivacyPolicyConfig.APP_NAME_EN}, developed by ${PrivacyPolicyConfig.DEVELOPER_NAME}. Your privacy matters to us. Please read and review our full Privacy Policy before using the browser.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            PrivacyBulletItem(
                                title = "Local-First Browsing Data",
                                body = "Your bookmarks, history, downloads, reading list, and encrypted password vault are stored locally on your device and can be cleared anytime in Settings."
                            )
                            PrivacyBulletItem(
                                title = "Permissions Only When Needed",
                                body = "Camera, microphone, location, and notification permissions are requested only when you actively use a website or feature that needs them."
                            )
                            PrivacyBulletItem(
                                title = "Transparent Telemetry",
                                body = if (PrivacyPolicyConfig.isAnalyticsActiveForRegion()) {
                                    "We never collect your visited URLs, search terms, or credentials. After you tap Agree & Continue, anonymized app usage events help improve stability and are always excluded in Incognito mode."
                                } else {
                                    "This edition disables all third-party analytics SDKs and does not transmit analytics or usage telemetry."
                                }
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { showFullPolicy = true }
                                .testTag("privacy_open_full_policy")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Description,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (showChinese) "查看完整《隐私政策》（中文 / English）" else "Read Full Privacy Policy (EN / 中文)",
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            textDecoration = TextDecoration.Underline
                                        ),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = PrivacyPolicyConfig.PRIVACY_POLICY_URL,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onDisagreeAndExit,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("privacy_disagree_button")
                        ) {
                            Text(
                                text = if (showChinese) "不同意并退出" else "Disagree & Exit",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Button(
                            onClick = onAgree,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("privacy_agree_button")
                        ) {
                            Text(
                                text = if (showChinese) "同意并继续" else "Agree & Continue",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }

    if (showFullPolicy) {
        PrivacyPolicyFullDialog(
            initialChinese = showChinese,
            onDismiss = { showFullPolicy = false },
            onOpenOnlinePolicy = {
                showFullPolicy = false
                onAgree()
                onOpenOnlinePolicy(PrivacyPolicyConfig.PRIVACY_POLICY_URL)
            }
        )
    }
}

@Composable
fun PrivacyPolicyFullDialog(
    initialChinese: Boolean = PrivacyPolicyConfig.shouldDefaultToChinese(),
    onDismiss: () -> Unit,
    onOpenOnlinePolicy: (() -> Unit)? = null
) {
    var showChinese by rememberSaveable { mutableStateOf(initialChinese) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp,
                shadowElevation = 16.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .heightIn(max = 680.dp)
                    .testTag("privacy_policy_full_dialog")
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 18.dp, end = 8.dp, top = 14.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PrivacyTip,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = if (showChinese) "隐私政策" else "Privacy Policy",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            modifier = Modifier.weight(1f)
                        )
                        PrivacyLanguageToggle(
                            showChinese = showChinese,
                            onSelectChinese = { showChinese = it }
                        )
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("privacy_full_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = if (showChinese) "关闭" else "Close"
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))

                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (showChinese) {
                            ChinesePrivacyPolicyBody()
                        } else {
                            EnglishPrivacyPolicyBody()
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (onOpenOnlinePolicy != null) {
                            TextButton(
                                onClick = onOpenOnlinePolicy,
                                modifier = Modifier.testTag("privacy_open_web_url")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(if (showChinese) "在线查看" else "Open Web Page")
                            }
                        } else {
                            Spacer(Modifier.width(1.dp))
                        }
                        Button(
                            onClick = onDismiss,
                            modifier = Modifier.heightIn(min = 44.dp)
                        ) {
                            Text(if (showChinese) "我已阅读" else "Close")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PrivacyLanguageToggle(
    showChinese: Boolean,
    onSelectChinese: (Boolean) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LanguageChip(
                label = "中文",
                selected = showChinese,
                tag = "privacy_lang_zh",
                onClick = { onSelectChinese(true) }
            )
            LanguageChip(
                label = "EN",
                selected = !showChinese,
                tag = "privacy_lang_en",
                onClick = { onSelectChinese(false) }
            )
        }
    }
}

@Composable
private fun LanguageChip(
    label: String,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun PrivacyBulletItem(title: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = "• $title",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun PolicySection(heading: String, content: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = heading,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = content,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ChinesePrivacyPolicyBody() {
    PolicySection(
        heading = "应用与开发者信息",
        content = "应用名称：${PrivacyPolicyConfig.APP_NAME_ZH}（${PrivacyPolicyConfig.APP_NAME_EN}）\n" +
            "开发者名称：${PrivacyPolicyConfig.DEVELOPER_NAME}\n" +
            "在线隐私政策地址：${PrivacyPolicyConfig.PRIVACY_POLICY_URL}\n" +
            "更新日期：2026年12月"
    )
    PolicySection(
        heading = "一、我们如何收集和使用您的信息",
        content = "1. 网页浏览数据：您的标签页、浏览历史、书签、快捷导航、下载记录、网站笔记、阅读列表及密码库数据均保存在您的设备本地，开发者不会上传或出售您的浏览内容。\n" +
            "2. 网络请求：当您输入网址或发起搜索时，浏览器会直接与您所访问的目标网站或您选择的搜索引擎通信。请参考相应网站或搜索引擎的隐私政策。\n" +
            "3. 无痕浏览模式：在无痕标签页中，应用不会保存浏览历史、Cookie 或表单记录。\n" +
            "4. 统计与诊断：" + if (PrivacyPolicyConfig.isAnalyticsActiveForRegion()) {
                "在获得您明确同意后，国际版可能通过 Firebase Analytics 收集匿名应用启动和功能使用计数以改善性能，绝不收集网址、搜索词、文件名或账号密码。"
            } else {
                "中国大陆版不启用任何第三方分析或广告 SDK，不会向境外统计服务器发送使用分析数据。"
            }
    )
    PolicySection(
        heading = "二、系统权限使用说明",
        content = "• 网络权限：用于正常加载网页、搜索与文件下载。\n" +
            "• 相机与麦克风权限：仅在您主动扫描二维码、使用语音搜索或授权网页调用音视频功能时请求。\n" +
            "• 位置权限：仅在您主动访问需要定位的网页并明确同意网站授权时使用。\n" +
            "• 通知与前台服务权限：用于在您下载文件或后台播放网页媒体时显示进度与控制条。\n" +
            "• 生物识别权限：仅在您主动开启无痕锁或本地密码库解锁保护时使用。"
    )
    PolicySection(
        heading = "三、信息存储与您的权利",
        content = "您的所有个人浏览记录与设置均存储在您的设备本地存储空间中。您可以随时在“设置 > 隐私”中清除浏览历史、缓存、Cookie、站点权限或重置所有浏览器设置，也可以随时卸载本应用以删除本地数据。"
    )
    PolicySection(
        heading = "四、未成年人保护",
        content = "本应用面向普通互联网用户。如您为未满 18 周岁的未成年人，请在监护人指导下阅读本隐私政策并使用本应用。"
    )
    PolicySection(
        heading = "五、联系我们",
        content = "如您对本隐私政策或个人信息保护有任何疑问或建议，请通过在线隐私政策页面联系开发者 ${PrivacyPolicyConfig.DEVELOPER_NAME}：\n${PrivacyPolicyConfig.PRIVACY_POLICY_URL}"
    )
}

@Composable
private fun EnglishPrivacyPolicyBody() {
    PolicySection(
        heading = "App & Developer Information",
        content = "App Name: ${PrivacyPolicyConfig.APP_NAME_EN}\n" +
            "Developer Name: ${PrivacyPolicyConfig.DEVELOPER_NAME}\n" +
            "Online Privacy Policy: ${PrivacyPolicyConfig.PRIVACY_POLICY_URL}\n" +
            "Last Updated: December 2026"
    )
    PolicySection(
        heading = "1. Information We Handle",
        content = "• Local Browsing Data: Bookmarks, browsing history, downloads, reading list items, site notes, and encrypted passwords are stored locally on your device. Developer ${PrivacyPolicyConfig.DEVELOPER_NAME} does not collect, sell, or upload your browsing history or credentials.\n" +
            "• Web & Search Requests: When you visit websites or run searches, requests are sent directly to the target website or your chosen search engine.\n" +
            "• Incognito Mode: Incognito tabs do not save browsing history, cookies, or search records.\n" +
            "• Usage Analytics: " + if (PrivacyPolicyConfig.isAnalyticsActiveForRegion()) {
                "Only after you accept this Privacy Policy, anonymized session and feature counts may be logged via Firebase Analytics to improve stability. Visited URLs, search queries, filenames, and Incognito activity are strictly excluded."
            } else {
                "This edition disables all third-party analytics SDKs and does not transmit telemetry."
            }
    )
    PolicySection(
        heading = "2. Device Permissions",
        content = "• Network Access: Required to load webpages and download files.\n" +
            "• Camera & Microphone: Requested only when you scan a QR code, use voice search, or grant a webpage media access.\n" +
            "• Location: Requested only when you explicitly grant a webpage access to your location.\n" +
            "• Notifications & Foreground Services: Used only to show active download progress or background media playback controls.\n" +
            "• Biometrics: Used locally only when you enable vault or Incognito tab lock."
    )
    PolicySection(
        heading = "3. Data Storage & Your Controls",
        content = "All browsing data remains under your control on your device. You can delete history, cache, cookies, saved credentials, or reset all settings at any time inside Settings > Privacy."
    )
    PolicySection(
        heading = "4. Children's Privacy",
        content = "${PrivacyPolicyConfig.APP_NAME_EN} does not knowingly collect personal information from children. Minors should review this policy with a parent or guardian."
    )
    PolicySection(
        heading = "5. Contact",
        content = "If you have questions regarding this Privacy Policy or personal data protection, please reach developer ${PrivacyPolicyConfig.DEVELOPER_NAME} via:\n${PrivacyPolicyConfig.PRIVACY_POLICY_URL}"
    )
}
