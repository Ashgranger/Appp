package com.fevro.browser.data

import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.fevro.browser.R
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Submits privacy-sanitized crash and diagnostic reports to the write-only
 * Firestore `/crashReports/{reportId}` drop-box using the named AI Studio database.
 */
class FirebaseCrashReportRepository private constructor(
    private val appContext: Context?,
    private val explicitDb: FirebaseFirestore?
) {
    constructor(db: FirebaseFirestore) : this(appContext = null, explicitDb = db)

    constructor(context: Context) : this(
        appContext = context.applicationContext,
        explicitDb = null
    )

    @Volatile
    private var cachedDb: FirebaseFirestore? = explicitDb

    @Volatile
    private var lastSubmittedAtElapsedMs: Long = 0L

    @Volatile
    private var lastInitError: String? = null

    internal fun resolveFirestoreOrNull(): FirebaseFirestore? {
        cachedDb?.let { return it }
        val ctx = appContext ?: run {
            lastInitError = "Missing application context."
            return null
        }
        return runCatching {
            val databaseId = ctx.getString(R.string.firestore_database_id).trim()
            if (databaseId.isEmpty()) {
                lastInitError = "Missing Firestore database configuration."
                return null
            }
            val app = FirebaseApp.getApps(ctx).firstOrNull { it.name == FirebaseApp.DEFAULT_APP_NAME }
                ?: FirebaseApp.initializeApp(ctx)
                ?: FirebaseApp.getApps(ctx).firstOrNull()
                ?: run {
                    lastInitError = "Firebase configuration is missing from this build."
                    return null
                }
            FirebaseFirestore.getInstance(app, databaseId)
        }.onFailure { err ->
            lastInitError = err.localizedMessage ?: err.javaClass.simpleName
            Log.e(TAG, "Unable to initialize Firestore crash report client", err)
        }.getOrNull()?.also { db ->
            lastInitError = null
            cachedDb = db
        }
    }

    suspend fun submitCrashReport(
        report: CrashReport,
        userNoteOverride: String? = null,
        bypassCooldown: Boolean = false
    ): Result<String> {
        val nowElapsed = SystemClock.elapsedRealtime()
        val prevElapsed = lastSubmittedAtElapsedMs
        if (!bypassCooldown && prevElapsed > 0L && nowElapsed - prevElapsed < SUBMIT_COOLDOWN_MS) {
            return Result.failure(
                IllegalStateException("Please wait a moment before sending another crash report.")
            )
        }

        val db = resolveFirestoreOrNull()
            ?: return Result.failure(
                IllegalStateException(
                    "Crash report service is temporarily unavailable. You can still copy or share the report." +
                        (lastInitError?.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: "")
                )
            )

        val safeDocId = report.id
            .replace(Regex("[^a-zA-Z0-9_-]"), "_")
            .take(128)
            .ifBlank { CrashReportSanitizer.generateReportId() }

        val safeKind = report.kind.name
        val safeExceptionClass = CrashReportSanitizer.sanitizeText(
            report.exceptionClass,
            CrashReportSanitizer.MAX_EXCEPTION_CLASS_LEN
        ).ifBlank { "UnknownException" }
        val safeMessage = CrashReportSanitizer.sanitizeText(
            report.message,
            CrashReportSanitizer.MAX_MESSAGE_LEN
        )
        val safeStackTrace = CrashReportSanitizer.sanitizeText(
            report.stackTrace,
            CrashReportSanitizer.MAX_STACK_TRACE_LEN
        ).ifBlank { safeExceptionClass }
        val safeThreadName = report.threadName.trim().ifBlank { "main" }
            .take(CrashReportSanitizer.MAX_THREAD_NAME_LEN)
        val safeScreenContext = CrashReportSanitizer.sanitizeScreenContext(report.screenContext)
        val safeAppVersion = report.appVersion.trim().ifBlank { "1.0" }.take(32)
        val safeAppVersionCode = report.appVersionCode.coerceIn(1, 1_000_000)
        val safeAndroidVersion = report.androidVersion.trim().ifBlank { "Android" }.take(64)
        val safeDeviceModel = report.deviceModel.trim().ifBlank { "Android Device" }.take(96)
        val safeUserNote = CrashReportSanitizer.sanitizeText(
            userNoteOverride ?: report.userNote,
            CrashReportSanitizer.MAX_USER_NOTE_LEN
        )

        val docRef = db.collection(COLLECTION_CRASH_REPORTS).document(safeDocId)
        val payload = mapOf(
            "kind" to safeKind,
            "exceptionClass" to safeExceptionClass,
            "message" to safeMessage,
            "stackTrace" to safeStackTrace,
            "threadName" to safeThreadName,
            "screenContext" to safeScreenContext,
            "appVersion" to safeAppVersion,
            "appVersionCode" to safeAppVersionCode,
            "androidVersion" to safeAndroidVersion,
            "deviceModel" to safeDeviceModel,
            "userNote" to safeUserNote,
            "createdAt" to FieldValue.serverTimestamp()
        )

        return try {
            val completed = withTimeoutOrNull(SUBMIT_TIMEOUT_MS) {
                docRef.set(payload).await()
                true
            } ?: false
            if (!completed) {
                return Result.failure(
                    IllegalStateException("Sending crash report timed out. You can still copy or share it locally.")
                )
            }
            lastSubmittedAtElapsedMs = SystemClock.elapsedRealtime()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "$COLLECTION_CRASH_REPORTS/$safeDocId")
            val message = when ((e as? FirebaseFirestoreException)?.code) {
                FirebaseFirestoreException.Code.UNAVAILABLE ->
                    "Unable to reach the crash report server. You can still copy or share it locally."
                FirebaseFirestoreException.Code.DEADLINE_EXCEEDED ->
                    "Sending crash report timed out. You can still copy or share it locally."
                else -> e.localizedMessage ?: "Could not send crash report. You can still copy or share it locally."
            }
            Result.failure(IllegalStateException(message, e))
        }
    }

    companion object {
        private const val TAG = "FirebaseCrashReportRepo"
        const val COLLECTION_CRASH_REPORTS = "crashReports"
        private const val SUBMIT_COOLDOWN_MS = 2_000L
        private const val SUBMIT_TIMEOUT_MS = 15_000L
    }
}
