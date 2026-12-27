package com.fevro.browser.autofill

import android.app.Activity
import android.app.KeyguardManager
import android.content.Intent
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.service.autofill.Dataset
import android.service.autofill.FillResponse
import android.service.autofill.SaveInfo
import android.view.autofill.AutofillId
import android.view.autofill.AutofillManager
import android.view.autofill.AutofillValue
import android.widget.RemoteViews
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import com.fevro.browser.R
import com.fevro.browser.data.EncryptedPasswordStore

/**
 * Translucent, non-exported authentication gate invoked by [FevroAutofillService] when the user
 * opts into requiring device lock / biometrics before autofilling logins in third-party apps.
 *
 * Security notes:
 * - No usernames or passwords are ever passed inside the launching Intent/PendingIntent.
 * - Credentials are read from [EncryptedPasswordStore] strictly after authentication succeeds.
 * - Fails closed (RESULT_CANCELED) on cancel, failure, invalid domain, or unavailable vault.
 */
@RequiresApi(Build.VERSION_CODES.O)
class AutofillAuthActivity : Activity() {

    private var cancellationSignal: CancellationSignal? = null
    private var resolved = false

    companion object {
        const val EXTRA_DOMAIN = "extra_autofill_domain"
        const val EXTRA_USERNAME_ID = "extra_autofill_username_id"
        const val EXTRA_PASSWORD_ID = "extra_autofill_password_id"
        const val EXTRA_ALLOW_SAVE = "extra_autofill_allow_save"
        private const val REQUEST_CONFIRM_CREDENTIAL = 7402
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val rawDomain = intent?.getStringExtra(EXTRA_DOMAIN)
        val cleanDomain = AutofillStructureParser.validateAutofillDomain(rawDomain)
        if (cleanDomain == null || !AutofillPolicyStore.isPasswordManagerEnabled(this)) {
            finishCanceled()
            return
        }

        val keyguardManager = getSystemService(KeyguardManager::class.java)
        val deviceSecure = runCatching { keyguardManager?.isDeviceSecure == true }.getOrDefault(false)
        if (!deviceSecure) {
            deliverAuthenticatedResponse(cleanDomain)
            return
        }

        promptUserAuthentication(cleanDomain, keyguardManager)
    }

    override fun onDestroy() {
        runCatching { cancellationSignal?.cancel() }
        cancellationSignal = null
        super.onDestroy()
    }

    private fun promptUserAuthentication(cleanDomain: String, keyguardManager: KeyguardManager?) {
        val subtitle = "Verify identity to fill login for $cleanDomain"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                val builder = BiometricPrompt.Builder(this)
                    .setTitle("Unlock Fevro Autofill")
                    .setSubtitle(subtitle)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    builder.setAllowedAuthenticators(
                        BiometricManager.Authenticators.BIOMETRIC_STRONG or
                            BiometricManager.Authenticators.DEVICE_CREDENTIAL
                    )
                } else {
                    @Suppress("DEPRECATION")
                    builder.setDeviceCredentialAllowed(true)
                }
                val signal = CancellationSignal()
                cancellationSignal = signal
                builder.build().authenticate(
                    signal,
                    ContextCompat.getMainExecutor(this),
                    object : BiometricPrompt.AuthenticationCallback() {
                        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                            deliverAuthenticatedResponse(cleanDomain)
                        }

                        override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                            finishCanceled()
                        }
                    }
                )
            }.onFailure {
                launchLegacyConfirm(keyguardManager, subtitle)
            }
        } else {
            launchLegacyConfirm(keyguardManager, subtitle)
        }
    }

    @Suppress("DEPRECATION")
    private fun launchLegacyConfirm(keyguardManager: KeyguardManager?, subtitle: String) {
        val confirmIntent = runCatching {
            keyguardManager?.createConfirmDeviceCredentialIntent("Unlock Fevro Autofill", subtitle)
        }.getOrNull()
        if (confirmIntent == null) {
            finishCanceled()
            return
        }
        runCatching {
            startActivityForResult(confirmIntent, REQUEST_CONFIRM_CREDENTIAL)
        }.onFailure {
            finishCanceled()
        }
    }

    @Deprecated("Required for legacy Keyguard confirm fallback on API 26-28")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_CONFIRM_CREDENTIAL && resultCode == RESULT_OK) {
            val cleanDomain = AutofillStructureParser.validateAutofillDomain(intent?.getStringExtra(EXTRA_DOMAIN))
            if (cleanDomain != null) {
                deliverAuthenticatedResponse(cleanDomain)
                return
            }
        }
        finishCanceled()
    }

    @Suppress("DEPRECATION")
    private fun deliverAuthenticatedResponse(cleanDomain: String) {
        if (resolved) return
        resolved = true

        val usernameId: AutofillId? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent?.getParcelableExtra(EXTRA_USERNAME_ID, AutofillId::class.java)
        } else {
            intent?.getParcelableExtra(EXTRA_USERNAME_ID)
        }
        val passwordId: AutofillId? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent?.getParcelableExtra(EXTRA_PASSWORD_ID, AutofillId::class.java)
        } else {
            intent?.getParcelableExtra(EXTRA_PASSWORD_ID)
        }
        val allowSave = intent?.getBooleanExtra(EXTRA_ALLOW_SAVE, false) == true &&
            AutofillPolicyStore.canAutoSave(this)

        val store = EncryptedPasswordStore(applicationContext)
        if (!store.isVaultAvailable) {
            finishCanceled(force = true)
            return
        }

        val response = buildFillResponse(
            packageName = packageName,
            matches = store.findForHost("https://$cleanDomain"),
            usernameId = usernameId,
            passwordId = passwordId,
            allowSave = allowSave
        )
        if (response == null) {
            finishCanceled(force = true)
            return
        }

        val replyIntent = Intent().apply {
            putExtra(AutofillManager.EXTRA_AUTHENTICATION_RESULT, response)
        }
        setResult(RESULT_OK, replyIntent)
        finish()
    }

    private fun finishCanceled(force: Boolean = false) {
        if (resolved && !force) return
        resolved = true
        setResult(RESULT_CANCELED)
        finish()
    }
}

@RequiresApi(Build.VERSION_CODES.O)
internal fun buildFillResponse(
    packageName: String,
    matches: List<com.fevro.browser.data.SavedCredential>,
    usernameId: AutofillId?,
    passwordId: AutofillId?,
    allowSave: Boolean
): FillResponse? {
    val responseBuilder = FillResponse.Builder()
    var addedDatasets = 0

    matches.take(5).forEach { cred ->
        val datasetBuilder = Dataset.Builder()
        val presentation = RemoteViews(packageName, R.layout.item_autofill_suggestion).apply {
            setTextViewText(R.id.autofill_title, cred.username.ifBlank { "Saved login" })
            setTextViewText(R.id.autofill_subtitle, "Fevro • ${cred.host}")
        }
        var hasField = false
        usernameId?.let { id ->
            @Suppress("DEPRECATION")
            datasetBuilder.setValue(id, AutofillValue.forText(cred.username), presentation)
            hasField = true
        }
        passwordId?.let { id ->
            @Suppress("DEPRECATION")
            datasetBuilder.setValue(id, AutofillValue.forText(cred.password), presentation)
            hasField = true
        }
        if (hasField) {
            runCatching {
                responseBuilder.addDataset(datasetBuilder.build())
                addedDatasets++
            }
        }
    }

    if (allowSave && passwordId != null) {
        val saveIds = listOfNotNull(usernameId, passwordId).toTypedArray()
        val saveMask = if (usernameId != null) {
            SaveInfo.SAVE_DATA_TYPE_PASSWORD or SaveInfo.SAVE_DATA_TYPE_USERNAME
        } else {
            SaveInfo.SAVE_DATA_TYPE_PASSWORD
        }
        responseBuilder.setSaveInfo(SaveInfo.Builder(saveMask, saveIds).build())
    }

    return if (addedDatasets > 0 || (allowSave && passwordId != null)) {
        responseBuilder.build()
    } else {
        null
    }
}
