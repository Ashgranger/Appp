package com.fevro.browser.data

import android.content.Context
import android.util.Log
import com.fevro.browser.R
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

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

    private fun resolveFirestoreOrNull(): FirebaseFirestore? {
        cachedDb?.let { return it }
        val ctx = appContext ?: return null
        return runCatching {
            if (FirebaseApp.getApps(ctx).isEmpty()) {
                FirebaseApp.initializeApp(ctx)
            }
            val databaseId = ctx.getString(R.string.firestore_database_id).trim()
            if (databaseId.isEmpty()) return null
            FirebaseFirestore.getInstance(databaseId)
        }.onFailure { err ->
            Log.e(TAG, "Unable to initialize Firestore feedback client", err)
        }.getOrNull()?.also { db ->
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
                IllegalStateException("Feedback service is temporarily unavailable. Please try again later.")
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
            docRef.set(payload).await()
            lastSubmittedAtElapsedMs = android.os.SystemClock.elapsedRealtime()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "$COLLECTION_FEEDBACK/${docRef.id}")
            Result.failure(e)
        }
    }

    companion object {
        private const val TAG = "FirebaseFeedbackRepo"
        const val COLLECTION_FEEDBACK = "feedback"
        const val MAX_MESSAGE_LENGTH = 2000
        private const val MAX_VERSION_LENGTH = 32
        private const val SUBMIT_COOLDOWN_MS = 10_000L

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
