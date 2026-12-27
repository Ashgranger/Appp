package com.fevro.browser.data

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.util.Log
import androidx.annotation.VisibleForTesting
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Arrays
import java.util.Locale
import java.util.UUID
import javax.crypto.AEADBadTagException

data class SavedCredential(
    val id: String = UUID.randomUUID().toString(),
    val host: String,
    val originUrl: String,
    val username: String,
    val password: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

/**
 * Local-only encrypted password manager backed by Android's EncryptedSharedPreferences
 * (MasterKey AES-256-GCM with AES-256-SIV key encryption and AES-256-GCM value encryption).
 *
 * Security guarantees:
 * - Credentials never leave the device.
 * - Fails closed when Android Keystore is unavailable or corrupted: NEVER falls back to
 *   plaintext disk SharedPreferences and NEVER silently wipes the vault or master key.
 * - Vault reset only occurs via explicit user confirmation ([resetCorruptedVault]).
 */
class EncryptedPasswordStore private constructor(
    context: Context,
    private val injectedTestPrefs: SharedPreferences?,
    @Suppress("UNUSED_PARAMETER") internalMarker: Unit
) {

    constructor(context: Context) : this(context, null, Unit)

    @VisibleForTesting
    internal constructor(context: Context, testPrefs: SharedPreferences) :
        this(context, testPrefs, Unit)

    private val appContext: Context = context.applicationContext

    @Volatile
    private var prefs: SharedPreferences? = null

    private val _vaultErrorFlow = MutableStateFlow<String?>(null)
    val vaultErrorFlow: StateFlow<String?> = _vaultErrorFlow.asStateFlow()

    private val _isVaultCorruptedFlow = MutableStateFlow(false)
    val isVaultCorruptedFlow: StateFlow<Boolean> = _isVaultCorruptedFlow.asStateFlow()

    private val _credentialsFlow = MutableStateFlow<List<SavedCredential>>(emptyList())
    val credentialsFlow: StateFlow<List<SavedCredential>> = _credentialsFlow.asStateFlow()

    private val _neverSaveHostsFlow = MutableStateFlow<Set<String>>(emptySet())
    val neverSaveHostsFlow: StateFlow<Set<String>> = _neverSaveHostsFlow.asStateFlow()

    val isVaultAvailable: Boolean
        get() = prefs != null

    init {
        retryUnlock()
    }

    /**
     * Attempts to unlock the encrypted vault without deleting any persisted data.
     * Safe to invoke after transient Android Keystore errors or Direct Boot unlock.
     */
    @Synchronized
    fun retryUnlock(): Boolean {
        val result = runCatching {
            injectedTestPrefs ?: buildEncryptedPrefs(appContext)
        }
        return result.fold(
            onSuccess = { opened ->
                prefs = opened
                _vaultErrorFlow.value = null
                _isVaultCorruptedFlow.value = false
                _credentialsFlow.value = loadCredentials(opened)
                _neverSaveHostsFlow.value = loadNeverSaveHosts(opened)
                true
            },
            onFailure = { err ->
                Log.e(TAG, "Encrypted password vault unavailable; failing closed without wiping data", err)
                prefs = null
                val corrupted = isLikelyCorruptionError(err)
                _isVaultCorruptedFlow.value = corrupted
                _vaultErrorFlow.value = if (corrupted) {
                    "Password Manager key could not be verified. Password saving is paused to protect your data. Retry or reset if this persists."
                } else {
                    "Device secure storage is temporarily unavailable. Password saving is paused until Android Keystore unlocks."
                }
                _credentialsFlow.value = emptyList()
                _neverSaveHostsFlow.value = emptySet()
                false
            }
        )
    }

    /**
     * Explicitly resets a corrupted vault after user confirmation.
     * Clears the unreadable encrypted prefs file and recreates a fresh Keystore-backed vault.
     */
    @Synchronized
    fun resetCorruptedVault(): Boolean {
        if (injectedTestPrefs != null) {
            injectedTestPrefs.edit().clear().apply()
            return retryUnlock()
        }
        runCatching { appContext.deleteSharedPreferences(VAULT_PREFS_NAME) }
        runCatching {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE)
            keyStore.load(null)
            if (keyStore.containsAlias(MasterKey.DEFAULT_MASTER_KEY_ALIAS)) {
                keyStore.deleteEntry(MasterKey.DEFAULT_MASTER_KEY_ALIAS)
            }
        }
        return retryUnlock()
    }

    fun findForHost(hostOrUrl: String): List<SavedCredential> {
        if (prefs == null) return emptyList()
        val exactHost = normalizeExactHost(hostOrUrl)
        if (exactHost.isBlank()) return emptyList()
        val isExplicitHttp = hostOrUrl.trim().startsWith("http://", ignoreCase = true)
        if (isExplicitHttp) return emptyList()
        return _credentialsFlow.value.filter { cred ->
            val savedOrigin = cred.originUrl.ifBlank { cred.host }
            if (hostOrUrl.contains("://")) {
                isEquivalentOriginForAutofill(savedOrigin, hostOrUrl)
            } else {
                isEquivalentHostPair(normalizeExactHost(savedOrigin), exactHost)
            }
        }
    }

    fun isHostNeverSave(hostOrUrl: String): Boolean {
        if (prefs == null) return false
        val exactHost = normalizeExactHost(hostOrUrl)
        return exactHost.isNotBlank() && exactHost in _neverSaveHostsFlow.value
    }

    fun hasExactCredential(hostOrUrl: String, username: String, password: String): Boolean {
        if (prefs == null) return false
        val exactHost = normalizeExactHost(hostOrUrl)
        val candidateBytes = password.toByteArray(Charsets.UTF_8)
        return _credentialsFlow.value.any { cred ->
            val credHost = normalizeExactHost(cred.originUrl.ifBlank { cred.host })
            credHost.equals(exactHost, ignoreCase = true) &&
                cred.username.equals(username.trim(), ignoreCase = true) &&
                MessageDigest.isEqual(cred.password.toByteArray(Charsets.UTF_8), candidateBytes)
        }
    }

    fun hasUsernameForHost(hostOrUrl: String, username: String): Boolean {
        if (prefs == null) return false
        val exactHost = normalizeExactHost(hostOrUrl)
        return _credentialsFlow.value.any { cred ->
            val credHost = normalizeExactHost(cred.originUrl.ifBlank { cred.host })
            credHost.equals(exactHost, ignoreCase = true) &&
                cred.username.equals(username.trim(), ignoreCase = true)
        }
    }

    @Synchronized
    fun upsertCredential(
        hostOrUrl: String,
        originUrl: String,
        username: String,
        password: String,
        existingId: String? = null
    ): SavedCredential? {
        val activePrefs = prefs ?: return null
        if (password.isEmpty() || password.length > MAX_PASSWORD_LENGTH) return null
        val trimmedOrigin = originUrl.trim()
        if (trimmedOrigin.isNotEmpty() && !isSafeOriginUrl(trimmedOrigin)) return null
        val exactHost = normalizeExactHost(trimmedOrigin).ifBlank {
            normalizeExactHost(hostOrUrl)
        }
        if (exactHost.isBlank()) return null
        val cleanUser = username.trim().take(MAX_USERNAME_LENGTH)
        val now = System.currentTimeMillis()
        val current = _credentialsFlow.value.toMutableList()

        val matchIdx = current.indexOfFirst { cred ->
            val credHost = normalizeExactHost(cred.originUrl.ifBlank { cred.host })
            (existingId != null && cred.id == existingId) ||
                (credHost.equals(exactHost, ignoreCase = true) && cred.username.equals(cleanUser, ignoreCase = true))
        }

        val resolvedOriginUrl = trimmedOrigin.ifBlank { "https://$exactHost" }
        val saved = if (matchIdx >= 0) {
            val prev = current[matchIdx]
            prev.copy(
                host = exactHost,
                originUrl = resolvedOriginUrl.ifBlank { prev.originUrl },
                username = cleanUser,
                password = password,
                updatedAt = now
            ).also { current[matchIdx] = it }
        } else {
            SavedCredential(
                host = exactHost,
                originUrl = resolvedOriginUrl,
                username = cleanUser,
                password = password,
                createdAt = now,
                updatedAt = now
            ).also { current.add(0, it) }
        }

        val sorted = current.sortedByDescending { it.updatedAt }
        if (!persistCredentials(activePrefs, sorted)) {
            return null
        }
        _credentialsFlow.value = sorted
        return saved
    }

    @Synchronized
    fun deleteCredential(id: String): Boolean {
        val activePrefs = prefs ?: return false
        val updated = _credentialsFlow.value.filterNot { it.id == id }
        if (!persistCredentials(activePrefs, updated)) return false
        _credentialsFlow.value = updated
        return true
    }

    @Synchronized
    fun clearAllCredentials(): Boolean {
        val activePrefs = prefs ?: return false
        if (!persistCredentials(activePrefs, emptyList())) return false
        _credentialsFlow.value = emptyList()
        return true
    }

    @Synchronized
    fun addNeverSaveHost(hostOrUrl: String): Boolean {
        val activePrefs = prefs ?: return false
        val exactHost = normalizeExactHost(hostOrUrl)
        if (exactHost.isBlank()) return false
        val updated = _neverSaveHostsFlow.value + exactHost
        if (!persistNeverSaveHosts(activePrefs, updated)) return false
        _neverSaveHostsFlow.value = updated
        return true
    }

    @Synchronized
    fun removeNeverSaveHost(host: String): Boolean {
        val activePrefs = prefs ?: return false
        val exactHost = normalizeExactHost(host)
        val updated = _neverSaveHostsFlow.value - exactHost
        if (!persistNeverSaveHosts(activePrefs, updated)) return false
        _neverSaveHostsFlow.value = updated
        return true
    }

    private fun loadCredentials(activePrefs: SharedPreferences): List<SavedCredential> {
        val raw = runCatching { activePrefs.getString(KEY_CREDENTIALS_JSON, null) }.getOrNull() ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val list = ArrayList<SavedCredential>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val origin = obj.optString("originUrl").trim()
                if (origin.isNotEmpty() && !isSafeOriginUrl(origin)) continue
                val storedHost = obj.optString("host")
                val exactHost = normalizeExactHost(origin).ifBlank { normalizeExactHost(storedHost) }
                val storedPassword = obj.optString("password")
                if (exactHost.isBlank() || storedPassword.isEmpty() || storedPassword.length > MAX_PASSWORD_LENGTH) continue
                list.add(
                    SavedCredential(
                        id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                        host = exactHost,
                        originUrl = origin.ifBlank { "https://$exactHost" },
                        username = obj.optString("username").take(MAX_USERNAME_LENGTH),
                        password = storedPassword,
                        createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                        updatedAt = obj.optLong("updatedAt", System.currentTimeMillis())
                    )
                )
            }
            list.sortedByDescending { it.updatedAt }
        }.getOrDefault(emptyList())
    }

    private fun persistCredentials(activePrefs: SharedPreferences, list: List<SavedCredential>): Boolean {
        val arr = JSONArray()
        for (cred in list) {
            arr.put(
                JSONObject().apply {
                    put("id", cred.id)
                    put("host", cred.host)
                    put("originUrl", cred.originUrl)
                    put("username", cred.username)
                    put("password", cred.password)
                    put("createdAt", cred.createdAt)
                    put("updatedAt", cred.updatedAt)
                }
            )
        }
        return runCatching {
            activePrefs.edit().putString(KEY_CREDENTIALS_JSON, arr.toString()).commit()
        }.getOrDefault(false)
    }

    private fun loadNeverSaveHosts(activePrefs: SharedPreferences): Set<String> {
        return runCatching {
            activePrefs.getStringSet(KEY_NEVER_SAVE_HOSTS, emptySet())
                ?.mapNotNull { normalizeExactHost(it).takeIf(String::isNotBlank) }
                ?.toSet()
                ?: emptySet()
        }.getOrDefault(emptySet())
    }

    private fun persistNeverSaveHosts(activePrefs: SharedPreferences, hosts: Set<String>): Boolean {
        return runCatching {
            activePrefs.edit().putStringSet(KEY_NEVER_SAVE_HOSTS, hosts).commit()
        }.getOrDefault(false)
    }

    companion object {
        private const val TAG = "EncryptedPasswordStore"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val VAULT_PREFS_NAME = "swiftweb_encrypted_passwords"
        private const val KEY_CREDENTIALS_JSON = "credentials_json_v1"
        private const val KEY_NEVER_SAVE_HOSTS = "never_save_hosts_v1"
        const val MAX_PASSWORD_LENGTH = 1024
        const val MAX_USERNAME_LENGTH = 320

        /**
         * Accepts only http/https origins with a non-blank host so dangerous schemes
         * (javascript:, file:, data:, content:, about:) can never be stored in the vault.
         */
        fun isSafeOriginUrl(url: String): Boolean {
            val trimmed = url.trim()
            if (trimmed.isEmpty()) return false
            val parsed = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return false
            val scheme = parsed.scheme?.lowercase(Locale.ROOT) ?: return false
            if (scheme != "http" && scheme != "https") return false
            val host = parsed.host?.trim().orEmpty()
            return host.isNotBlank()
        }

        /**
         * Simple local password strength score (0 = very weak, 4 = strong).
         */
        fun passwordStrengthScore(password: String): Int {
            if (password.length < 6) return 0
            var score = 0
            if (password.length >= 8) score++
            if (password.length >= 12) score++
            val classes = listOf(
                password.any { it.isLowerCase() },
                password.any { it.isUpperCase() },
                password.any { it.isDigit() },
                password.any { !it.isLetterOrDigit() }
            ).count { it }
            if (classes >= 3) score++
            if (classes == 4 && password.length >= 14) score++
            return score.coerceIn(0, 4)
        }

        fun isWeakPassword(password: String): Boolean = passwordStrengthScore(password) <= 1

        /**
         * Strips at most one leading `www.` label so `example.com` and `www.example.com`
         * can be treated as equivalent while never collapsing arbitrary subdomains.
         */
        fun stripSingleLeadingWww(host: String): String {
            val normalized = host.lowercase(Locale.ROOT).trim().trimEnd('.')
            return if (normalized.startsWith("www.") && normalized.count { it == '.' } >= 2) {
                normalized.removePrefix("www.")
            } else {
                normalized
            }
        }

        fun isEquivalentHostPair(hostA: String, hostB: String): Boolean {
            val a = normalizeExactHost(hostA)
            val b = normalizeExactHost(hostB)
            if (a.isBlank() || b.isBlank()) return false
            if (a.equals(b, ignoreCase = true)) return true
            return stripSingleLeadingWww(a).equals(stripSingleLeadingWww(b), ignoreCase = true)
        }

        /**
         * Strict autofill origin matcher:
         * - Active URL must be HTTPS with a non-blank host.
         * - If saved origin specifies a scheme, it must also be HTTPS (blocks HTTP downgrade).
         * - Non-default ports must match exactly (if explicitly provided).
         * - Hosts must match exactly OR differ only by a single leading `www.`.
         */
        fun isEquivalentOriginForAutofill(savedUrlOrHost: String, activeUrl: String): Boolean {
            val activeTrimmed = activeUrl.trim()
            val savedTrimmed = savedUrlOrHost.trim()
            if (activeTrimmed.isEmpty() || savedTrimmed.isEmpty()) return false
            val activeUri = runCatching { Uri.parse(activeTrimmed) }.getOrNull() ?: return false
            if (!"https".equals(activeUri.scheme, ignoreCase = true)) return false
            val activeHost = activeUri.host?.lowercase(Locale.ROOT)?.trim()?.trimEnd('.').orEmpty()
            if (activeHost.isBlank()) return false
            val activePort = activeUri.port.let { if (it == 443) -1 else it }

            val hasSavedScheme = savedTrimmed.contains("://")
            val savedUri = runCatching {
                Uri.parse(if (hasSavedScheme) savedTrimmed else "https://$savedTrimmed")
            }.getOrNull() ?: return false
            if (hasSavedScheme && !"https".equals(savedUri.scheme, ignoreCase = true)) return false
            val savedHost = savedUri.host?.lowercase(Locale.ROOT)?.trim()?.trimEnd('.').orEmpty()
            if (savedHost.isBlank()) return false
            val savedPort = savedUri.port.let { if (it == 443) -1 else it }
            if (activePort != savedPort) return false

            return isEquivalentHostPair(savedHost, activeHost)
        }

        /**
         * Extracts the exact lowercase hostname (preserving `www.` and subdomains) so
         * credential lookup and strict HTTPS origin autofill matching are always 1:1 consistent.
         */
        fun normalizeExactHost(hostOrUrl: String): String {
            val trimmed = hostOrUrl.trim()
            if (trimmed.isEmpty()) return ""
            val withScheme = if (trimmed.contains("://")) trimmed else "https://$trimmed"
            val parsedHost = runCatching { Uri.parse(withScheme).host }.getOrNull()
            val candidate = parsedHost
                ?.takeIf { it.isNotBlank() }
                ?: trimmed
                    .substringAfter("://", trimmed)
                    .substringBefore('/')
                    .substringBefore('?')
                    .substringBefore('#')
                    .substringBefore(':')
            return candidate.lowercase(Locale.ROOT).trim().trimEnd('.')
        }

        private fun buildEncryptedPrefs(context: Context): SharedPreferences {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            return EncryptedSharedPreferences.create(
                context,
                VAULT_PREFS_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        }

        private fun isLikelyCorruptionError(error: Throwable): Boolean {
            var current: Throwable? = error
            var depth = 0
            while (current != null && depth < 12) {
                if (current is AEADBadTagException) return true
                val className = current.javaClass.name
                if (className.contains("InvalidProtocolBufferException", ignoreCase = true) ||
                    className.contains("BadPaddingException", ignoreCase = true) ||
                    (current is GeneralSecurityException && current.message?.contains("decryption failed", ignoreCase = true) == true)
                ) {
                    return true
                }
                current = current.cause
                depth++
            }
            return false
        }

        fun generateStrongPassword(
            length: Int = 18,
            includeUppercase: Boolean = true,
            includeDigits: Boolean = true,
            includeSymbols: Boolean = true
        ): String {
            val clampedLen = length.coerceIn(8, 40)
            val lower = "abcdefghijkmnopqrstuvwxyz"
            val upper = "ABCDEFGHJKLMNPQRSTUVWXYZ"
            val digits = "23456789"
            val symbols = "!@#\$%^&*-_+=?"

            val random = SecureRandom()
            val required = mutableListOf(lower[random.nextInt(lower.length)])
            val pool = StringBuilder(lower)

            if (includeUppercase) {
                pool.append(upper)
                required.add(upper[random.nextInt(upper.length)])
            }
            if (includeDigits) {
                pool.append(digits)
                required.add(digits[random.nextInt(digits.length)])
            }
            if (includeSymbols) {
                pool.append(symbols)
                required.add(symbols[random.nextInt(symbols.length)])
            }

            val chars = CharArray(clampedLen)
            for (i in required.indices) {
                chars[i] = required[i]
            }
            val poolStr = pool.toString()
            for (i in required.size until clampedLen) {
                chars[i] = poolStr[random.nextInt(poolStr.length)]
            }
            // Fisher-Yates shuffle with SecureRandom
            for (i in chars.lastIndex downTo 1) {
                val j = random.nextInt(i + 1)
                val tmp = chars[i]
                chars[i] = chars[j]
                chars[j] = tmp
            }
            val result = String(chars)
            Arrays.fill(chars, '\u0000')
            return result
        }
    }
}
