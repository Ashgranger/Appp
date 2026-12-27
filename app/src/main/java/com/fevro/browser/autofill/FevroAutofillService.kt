package com.fevro.browser.autofill

import android.app.KeyguardManager
import android.app.PendingIntent
import android.app.assist.AssistStructure
import android.content.Context
import android.content.Intent
import android.os.Build
import java.util.concurrent.atomic.AtomicInteger
import android.os.CancellationSignal
import android.service.autofill.AutofillService
import android.service.autofill.Dataset
import android.service.autofill.FillCallback
import android.service.autofill.FillRequest
import android.service.autofill.FillResponse
import android.service.autofill.SaveCallback
import android.service.autofill.SaveInfo
import android.service.autofill.SaveRequest
import android.text.InputType
import android.view.View
import android.view.autofill.AutofillId
import android.view.autofill.AutofillValue
import android.widget.RemoteViews
import androidx.annotation.RequiresApi
import com.fevro.browser.R
import com.fevro.browser.data.EncryptedPasswordStore
import java.util.Locale

/**
 * Lightweight SharedPreferences mirror so [FevroAutofillService] can immediately respect
 * user toggles for Password Manager and Auto-Save without waiting on DataStore coroutines.
 */
object AutofillPolicyStore {
    private const val PREFS_NAME = "fevro_autofill_policy"
    private const val KEY_PASSWORD_MANAGER_ENABLED = "password_manager_enabled"
    private const val KEY_AUTO_SAVE_ENABLED = "auto_prompt_save_passwords"
    private const val KEY_AUTOFILL_REQUIRE_AUTH = "autofill_require_auth"

    fun sync(context: Context, passwordManagerEnabled: Boolean, autoPromptSavePasswords: Boolean) {
        runCatching {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_PASSWORD_MANAGER_ENABLED, passwordManagerEnabled)
                .putBoolean(KEY_AUTO_SAVE_ENABLED, autoPromptSavePasswords)
                .apply()
        }
    }

    fun isPasswordManagerEnabled(context: Context): Boolean = runCatching {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_PASSWORD_MANAGER_ENABLED, true)
    }.getOrDefault(false)

    fun canAutoSave(context: Context): Boolean = runCatching {
        val prefs = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.getBoolean(KEY_PASSWORD_MANAGER_ENABLED, true) &&
            prefs.getBoolean(KEY_AUTO_SAVE_ENABLED, true)
    }.getOrDefault(false)

    fun isRequireAuthEnabled(context: Context): Boolean = runCatching {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_AUTOFILL_REQUIRE_AUTH, false)
    }.getOrDefault(false)

    fun setRequireAuthEnabled(context: Context, enabled: Boolean) {
        runCatching {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_AUTOFILL_REQUIRE_AUTH, enabled)
                .apply()
        }
    }
}

/**
 * Pure parser for Android [AssistStructure] nodes so domain/field detection can be tested
 * reliably on JVM without emulators.
 */
object AutofillStructureParser {

    private val HOSTNAME_LABEL_REGEX = Regex("^[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?$")

    /**
     * Validates and normalizes a raw domain string from [AssistStructure.ViewNode.getWebDomain].
     * Rejects ports, userinfo (`@`), paths, queries, fragments, whitespace, and malformed labels.
     */
    fun validateAutofillDomain(rawDomain: String?): String? {
        val candidate = rawDomain?.trim()?.lowercase(Locale.US)?.trimEnd('.') ?: return null
        if (candidate.isEmpty() || candidate.length > 253) return null
        if (candidate.any { it.isWhitespace() || it == '@' || it == '/' || it == '\\' || it == '?' || it == '#' || it == ':' }) {
            return null
        }
        val labels = candidate.split('.')
        if (labels.size < 2) return null
        if (labels.any { !HOSTNAME_LABEL_REGEX.matches(it) }) return null
        return candidate
    }

    data class ParsedForm(
        val webDomain: String?,
        val webScheme: String?,
        val usernameId: AutofillId?,
        val passwordId: AutofillId?
    ) {
        val normalizedDomain: String?
            get() = validateAutofillDomain(webDomain)

        val hasSecureWebDomain: Boolean
            get() {
                if (normalizedDomain == null) return false
                val scheme = webScheme?.trim()?.lowercase(Locale.US).orEmpty()
                // Fail closed: require an explicit verified HTTPS scheme before serving or saving logins.
                return scheme == "https"
            }

        val hasLoginFields: Boolean
            get() = passwordId != null || usernameId != null
    }

    fun isLikelyPasswordField(hints: Array<String>?, inputType: Int, hintText: String?): Boolean {
        if (hints != null && hints.any { it.equals(View.AUTOFILL_HINT_PASSWORD, ignoreCase = true) }) {
            return true
        }
        val variation = inputType and InputType.TYPE_MASK_VARIATION
        val cls = inputType and InputType.TYPE_MASK_CLASS
        if (cls == InputType.TYPE_CLASS_TEXT && (
                variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                    variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
                    variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                )
        ) {
            return true
        }
        val lower = hintText?.lowercase(Locale.US).orEmpty()
        return lower.contains("password") || lower.contains("passcode")
    }

    fun isLikelyUsernameField(hints: Array<String>?, inputType: Int, hintText: String?): Boolean {
        if (hints != null && hints.any {
                it.equals(View.AUTOFILL_HINT_USERNAME, ignoreCase = true) ||
                    it.equals(View.AUTOFILL_HINT_EMAIL_ADDRESS, ignoreCase = true)
            }
        ) {
            return true
        }
        val variation = inputType and InputType.TYPE_MASK_VARIATION
        val cls = inputType and InputType.TYPE_MASK_CLASS
        if (cls == InputType.TYPE_CLASS_TEXT && (
                variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
                    variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS
                )
        ) {
            return true
        }
        val lower = hintText?.lowercase(Locale.US).orEmpty()
        return lower.contains("email") || lower.contains("username") || lower.contains("user name") || lower.contains("login")
    }

    @RequiresApi(Build.VERSION_CODES.O)
    fun parse(structure: AssistStructure): ParsedForm {
        var webDomain: String? = null
        var webScheme: String? = null
        var usernameId: AutofillId? = null
        var passwordId: AutofillId? = null

        fun walk(node: AssistStructure.ViewNode) {
            if (!node.webDomain.isNullOrBlank()) {
                webDomain = node.webDomain
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    webScheme = node.webScheme ?: webScheme
                }
            }
            val autofillId = node.autofillId
            if (autofillId != null && node.visibility == View.VISIBLE) {
                val hints = node.autofillHints
                val inputType = node.inputType
                val hintText = node.hint
                if (passwordId == null && isLikelyPasswordField(hints, inputType, hintText)) {
                    passwordId = autofillId
                } else if (usernameId == null && isLikelyUsernameField(hints, inputType, hintText)) {
                    usernameId = autofillId
                }
            }
            for (i in 0 until node.childCount) {
                walk(node.getChildAt(i))
            }
        }

        for (i in 0 until structure.windowNodeCount) {
            walk(structure.getWindowNodeAt(i).rootViewNode)
        }
        return ParsedForm(
            webDomain = webDomain,
            webScheme = webScheme,
            usernameId = usernameId,
            passwordId = passwordId
        )
    }
}

/**
 * Privacy-hardened system-wide Android AutofillService backed by Fevro's local
 * [EncryptedPasswordStore].
 *
 * Security rules:
 * - Only serves and saves credentials for validated HTTPS web domains (fails closed on missing/HTTP scheme).
 * - Immediately respects the user's Password Manager and Auto-Save preferences via [AutofillPolicyStore].
 * - Fails closed if Keystore / vault is unavailable and bounds saved credential lengths.
 * - Never exposes passwords in presentation chips and never logs credentials.
 */
@RequiresApi(Build.VERSION_CODES.O)
class FevroAutofillService : AutofillService() {

    private val authRequestCounter = AtomicInteger(1)

    @Volatile
    private var cachedStore: EncryptedPasswordStore? = null

    private fun getStore(): EncryptedPasswordStore {
        return cachedStore ?: synchronized(this) {
            cachedStore ?: EncryptedPasswordStore(applicationContext).also { cachedStore = it }
        }
    }

    override fun onDestroy() {
        cachedStore = null
        super.onDestroy()
    }

    override fun onFillRequest(
        request: FillRequest,
        cancellationSignal: CancellationSignal,
        callback: FillCallback
    ) {
        if (cancellationSignal.isCanceled || !AutofillPolicyStore.isPasswordManagerEnabled(applicationContext)) {
            callback.onSuccess(null)
            return
        }
        val latestStructure = request.fillContexts.lastOrNull()?.structure ?: run {
            callback.onSuccess(null)
            return
        }
        val parsed = runCatching { AutofillStructureParser.parse(latestStructure) }.getOrNull() ?: run {
            callback.onSuccess(null)
            return
        }
        val cleanDomain = parsed.normalizedDomain
        if (cleanDomain == null || !parsed.hasSecureWebDomain || !parsed.hasLoginFields) {
            callback.onSuccess(null)
            return
        }
        val store = getStore()
        if (!store.isVaultAvailable) {
            callback.onSuccess(null)
            return
        }

        val matches = store.findForHost("https://$cleanDomain")
        val pId = parsed.passwordId
        val allowSave = pId != null && AutofillPolicyStore.canAutoSave(applicationContext)

        val keyguardManager = getSystemService(KeyguardManager::class.java)
        val deviceSecure = runCatching { keyguardManager?.isDeviceSecure == true }.getOrDefault(false)
        val requireAuth = AutofillPolicyStore.isRequireAuthEnabled(applicationContext) &&
            deviceSecure &&
            matches.isNotEmpty()

        if (requireAuth) {
            val authIds = listOfNotNull(parsed.usernameId, parsed.passwordId).toTypedArray()
            if (authIds.isEmpty()) {
                callback.onSuccess(null)
                return
            }
            val authIntent = Intent(this, AutofillAuthActivity::class.java).apply {
                putExtra(AutofillAuthActivity.EXTRA_DOMAIN, cleanDomain)
                parsed.usernameId?.let { putExtra(AutofillAuthActivity.EXTRA_USERNAME_ID, it) }
                parsed.passwordId?.let { putExtra(AutofillAuthActivity.EXTRA_PASSWORD_ID, it) }
                putExtra(AutofillAuthActivity.EXTRA_ALLOW_SAVE, allowSave)
            }
            val pendingIntent = PendingIntent.getActivity(
                this,
                authRequestCounter.incrementAndGet() and 0x7FFF,
                authIntent,
                PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_IMMUTABLE
            )
            val unlockPresentation = RemoteViews(packageName, R.layout.item_autofill_suggestion).apply {
                setTextViewText(R.id.autofill_title, "Unlock Fevro Autofill")
                setTextViewText(R.id.autofill_subtitle, "Verify identity for $cleanDomain")
            }
            val responseBuilder = FillResponse.Builder()
                .setAuthentication(authIds, pendingIntent.intentSender, unlockPresentation)
            if (allowSave && pId != null) {
                val saveIds = listOfNotNull(parsed.usernameId, pId).toTypedArray()
                val saveMask = if (parsed.usernameId != null) {
                    SaveInfo.SAVE_DATA_TYPE_PASSWORD or SaveInfo.SAVE_DATA_TYPE_USERNAME
                } else {
                    SaveInfo.SAVE_DATA_TYPE_PASSWORD
                }
                responseBuilder.setSaveInfo(SaveInfo.Builder(saveMask, saveIds).build())
            }
            callback.onSuccess(responseBuilder.build())
            return
        }

        val response = buildFillResponse(
            packageName = packageName,
            matches = matches,
            usernameId = parsed.usernameId,
            passwordId = pId,
            allowSave = allowSave
        )
        callback.onSuccess(response)
    }

    override fun onSaveRequest(request: SaveRequest, callback: SaveCallback) {
        if (!AutofillPolicyStore.canAutoSave(applicationContext)) {
            callback.onSuccess()
            return
        }
        val latestStructure = request.fillContexts.lastOrNull()?.structure ?: run {
            callback.onSuccess()
            return
        }
        val parsed = runCatching { AutofillStructureParser.parse(latestStructure) }.getOrNull() ?: run {
            callback.onSuccess()
            return
        }
        val cleanDomain = parsed.normalizedDomain
        if (cleanDomain == null || !parsed.hasSecureWebDomain || parsed.passwordId == null) {
            callback.onSuccess()
            return
        }

        var username = ""
        var password = ""
        fun extractValues(node: AssistStructure.ViewNode) {
            val id = node.autofillId
            val value = node.autofillValue
            if (id != null && value != null && value.isText) {
                val text = value.textValue?.toString().orEmpty()
                if (id == parsed.usernameId && username.isEmpty()) username = text
                if (id == parsed.passwordId && password.isEmpty()) password = text
            }
            for (i in 0 until node.childCount) {
                extractValues(node.getChildAt(i))
            }
        }
        for (i in 0 until latestStructure.windowNodeCount) {
            extractValues(latestStructure.getWindowNodeAt(i).rootViewNode)
        }

        if (password.isNotEmpty() &&
            password.length <= EncryptedPasswordStore.MAX_PASSWORD_LENGTH &&
            username.length <= EncryptedPasswordStore.MAX_USERNAME_LENGTH
        ) {
            val store = getStore()
            if (store.isVaultAvailable && !store.isHostNeverSave(cleanDomain)) {
                store.upsertCredential(
                    hostOrUrl = cleanDomain,
                    originUrl = "https://$cleanDomain",
                    username = username,
                    password = password
                )
            }
        }
        callback.onSuccess()
    }
}
