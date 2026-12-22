package com.fevro.browser.data

import android.content.Context
import android.util.Log
import com.fevro.browser.R
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

class FirebaseFeedbackRepository private constructor(
    private val appContext: Context?,
    private val explicitDb: FirebaseFirestore?
) {
    constructor(db: FirebaseFirestore) : this(appContext = null, explicitDb = db)

    // Keep construction side-effect free so opening the app never triggers eager Firestore
    // initialization or crashes if FirebaseApp is unavailable in the current environment.
    constructor(context: Context) : this(
        appContext = context.applicationContext,
        explicitDb = null
    )

    @Volatile
    private var cachedDb: FirebaseFirestore? = explicitDb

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
            Log.e(TAG, "Unable to initialize Firestore feedback client", err)
        }.getOrNull()?.also { db ->
            lastInitError = null
            cachedDb = db
        }
    }

    @Volatile
    private var lastSubmittedAtElapsedMs: Long = 0L

    suspend fun submitFeedback(
        rating: Int,
        category: String,
        message: String,
        appVersion: String
    ): Result<String> {
        val safeMessage = message.trim().take(MAX_MESSAGE_LENGTH)
        if (safeMessage.isEmpty()) {
            return Result.failure(
                IllegalArgumentException("Please enter a short message before sending feedback.")
            )
        }

        val nowElapsed = android.os.SystemClock.elapsedRealtime()
        val prevElapsed = lastSubmittedAtElapsedMs
        if (prevElapsed > 0L && nowElapsed - prevElapsed < SUBMIT_COOLDOWN_MS) {
            return Result.failure(
                IllegalStateException("Please wait a few seconds before sending more feedback.")
            )
        }

        val db = resolveFirestoreOrNull()
            ?: return Result.failure(
                IllegalStateException(
                    "Feedback service is temporarily unavailable. Please try again later." +
                        (lastInitError?.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: "")
                )
            )

        val safeRating = rating.coerceIn(1, 5)
        val safeCategory = if (category in ALLOWED_CATEGORIES) category else "General"
        val safeVersion = appVersion.trim().ifBlank { "1.0" }.take(MAX_VERSION_LENGTH)

        val docRef = db.collection(COLLECTION_FEEDBACK).document()
        val payload = mapOf(
            "rating" to safeRating,
            "category" to safeCategory,
            "message" to safeMessage,
            "appVersion" to safeVersion,
            "createdAt" to FieldValue.serverTimestamp()
        )

        return try {
            val completed = withTimeoutOrNull(SUBMIT_TIMEOUT_MS) {
                docRef.set(payload).await()
                true
            } ?: false
            if (!completed) {
                return Result.failure(
                    IllegalStateException("Sending feedback timed out. Check your internet connection and try again.")
                )
            }
            lastSubmittedAtElapsedMs = android.os.SystemClock.elapsedRealtime()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "$COLLECTION_FEEDBACK/${docRef.id}")
            Result.failure(IllegalStateException(toUserMessage(e), e))
        }
    }

    private fun toUserMessage(error: Exception): String {
        val code = (error as? FirebaseFirestoreException)?.code
        return when (code) {
            FirebaseFirestoreException.Code.UNAVAILABLE ->
                "Unable to reach the feedback server right now. Check your internet connection and try again."
            FirebaseFirestoreException.Code.DEADLINE_EXCEEDED ->
                "Sending feedback timed out. Please try again."
            FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                "Feedback could not be accepted right now. Please update Fevro or try again later."
            FirebaseFirestoreException.Code.NOT_FOUND ->
                "Feedback service is not configured for this build."
            else ->
                error.localizedMessage ?: "Could not send feedback. Please try again later."
        }
    }

    companion object {
        private const val TAG = "FirebaseFeedbackRepo"
        const val COLLECTION_FEEDBACK = "feedback"
        const val MAX_MESSAGE_LENGTH = 2000
        private const val MAX_VERSION_LENGTH = 32
        private const val SUBMIT_COOLDOWN_MS = 10_000L
        private const val SUBMIT_TIMEOUT_MS = 15_000L

        val ALLOWED_CATEGORIES = setOf(
            "Speed",
            "Ad Blocker",
            "Passwords",
            "Downloads",
            "UI & Layout",
            "Bug",
            "General"
        )
    }
}
