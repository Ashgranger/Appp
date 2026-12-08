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
import java.security.SecureRandom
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
                    "Encrypted vault key could not be verified. Password saving is paused to protect your data. Retry or reset the vault if this persists."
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
        return _credentialsFlow.value.filter { cred ->
            val credHost = normalizeExactHost(cred.originUrl.ifBlank { cred.host })
            credHost.equals(exactHost, ignoreCase = true)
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
        return _credentialsFlow.value.any { cred ->
            val credHost = normalizeExactHost(cred.originUrl.ifBlank { cred.host })
            credHost.equals(exactHost, ignoreCase = true) &&
                cred.username.equals(username.trim(), ignoreCase = true) &&
                cred.password == password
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
        val exactHost = normalizeExactHost(originUrl).ifBlank {
            normalizeExactHost(hostOrUrl)
        }
        if (exactHost.isBlank()) return null
        val cleanUser = username.trim()
        val now = System.currentTimeMillis()
        val current = _credentialsFlow.value.toMutableList()

        val matchIdx = current.indexOfFirst { cred ->
            val credHost = normalizeExactHost(cred.originUrl.ifBlank { cred.host })
            (existingId != null && cred.id == existingId) ||
                (credHost.equals(exactHost, ignoreCase = true) && cred.username.equals(cleanUser, ignoreCase = true))
        }

        val resolvedOriginUrl = originUrl.trim().ifBlank { "https://$exactHost" }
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
                val origin = obj.optString("originUrl")
                val storedHost = obj.optString("host")
                val exactHost = normalizeExactHost(origin).ifBlank { normalizeExactHost(storedHost) }
                list.add(
                    SavedCredential(
                        id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                        host = exactHost.ifBlank { storedHost },
                        originUrl = origin.ifBlank { if (exactHost.isNotBlank()) "https://$exactHost" else "" },
                        username = obj.optString("username"),
                        password = obj.optString("password"),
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
            activePrefs.edit().putString(KEY_CREDENTIALS_JSON, arr.toString()).apply()
            true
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
            activePrefs.edit().putStringSet(KEY_NEVER_SAVE_HOSTS, hosts).apply()
            true
        }.getOrDefault(false)
    }

    companion object {
        private const val TAG = "EncryptedPasswordStore"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val VAULT_PREFS_NAME = "swiftweb_encrypted_passwords"
        private const val KEY_CREDENTIALS_JSON = "credentials_json_v1"
        private const val KEY_NEVER_SAVE_HOSTS = "never_save_hosts_v1"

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
            return String(chars)
        }
    }
}
