package com.campus.lostandfound.ai

import com.campus.lostandfound.models.ModerationResult
import com.google.firebase.functions.FirebaseFunctions
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlin.coroutines.resume

/**
 * Utility class for AI content moderation via Firebase Cloud Functions.
 * Calls the `moderateItem` HTTPS callable function which uses Gemini API
 * on the backend to detect spam, profanity, and duplicate submissions.
 */
object ContentModerator {

    private val functions = FirebaseFunctions.getInstance()
    private const val TIMEOUT_MS = 35_000L

    /**
     * Moderate an item submission before saving to Firestore.
     * Uses a Firestore Queue to bypass Google Cloud HTTP IAM restrictions.
     *
     * @param name Item name/title
     * @param description Item description
     * @param location Item location
     * @param userEmail Current user's email for duplicate checking
     * @return ModerationResult with approval status and reason
     */
    suspend fun moderateItem(
        name: String,
        description: String,
        location: String,
        userEmail: String
    ): ModerationResult = kotlinx.coroutines.suspendCancellableCoroutine { continuation ->
        val firestore = com.google.firebase.firestore.FirebaseFirestore.getInstance()
        val queueRef = firestore.collection("moderation_requests").document()

        val data = hashMapOf(
            "name" to name,
            "description" to description,
            "location" to location,
            "userEmail" to userEmail,
            "timestamp" to System.currentTimeMillis()
        )

        var listener: com.google.firebase.firestore.ListenerRegistration? = null
        var isResumed = false

        // Timeout fallback
        val timeoutJob = GlobalScope.launch(Dispatchers.Main) {
            delay(TIMEOUT_MS)
            if (!isResumed) {
                isResumed = true
                listener?.remove()
                continuation.resume(ModerationResult.approved())
            }
        }

        // Listen for the result field added by the Cloud Function
        listener = queueRef.addSnapshotListener { snapshot, error ->
            if (error != null || snapshot == null) {
                if (!isResumed) {
                    isResumed = true
                    timeoutJob.cancel()
                    listener?.remove()
                    continuation.resume(ModerationResult.approved())
                }
                return@addSnapshotListener
            }

            if (snapshot.contains("result")) {
                val resultMap = snapshot.get("result") as? Map<*, *>
                if (resultMap != null) {
                    val approved = resultMap["approved"] as? Boolean ?: true
                    val isDuplicate = resultMap["isDuplicate"] as? Boolean ?: false
                    val isSpam = resultMap["isSpam"] as? Boolean ?: false
                    val confidence = (resultMap["confidence"] as? Number)?.toInt() ?: 0
                    val reason = resultMap["reason"] as? String ?: ""

                    val moderationResult = ModerationResult(
                        approved = approved,
                        isDuplicate = isDuplicate,
                        isSpam = isSpam,
                        confidence = confidence,
                        reason = reason
                    )
                    
                    if (!isResumed) {
                        isResumed = true
                        timeoutJob.cancel()
                        listener?.remove()
                        
                        // Cleanup request
                        queueRef.delete()
                        
                        continuation.resume(moderationResult)
                    }
                }
            }
        }

        // Write the request to trigger the cloud function
        queueRef.set(data).addOnFailureListener {
            if (!isResumed) {
                isResumed = true
                timeoutJob.cancel()
                listener?.remove()
                continuation.resume(ModerationResult.approved())
            }
        }

        continuation.invokeOnCancellation {
            timeoutJob.cancel()
            listener?.remove()
        }
    }
}
