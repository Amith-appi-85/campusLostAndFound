package com.campus.lostandfound.ai

import com.campus.lostandfound.models.MatchResult
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.tasks.await

/**
 * Utility class for querying and managing AI-generated item matches.
 * Reads from the Firestore `matches` collection populated by Cloud Functions.
 */
object MatchService {

    private val db = FirebaseFirestore.getInstance()

    /**
     * Get all non-dismissed matches for a specific lost item.
     * Used to show "Possible Matches" on Lost items owned by the current user.
     *
     * @param lostItemId The ID of the lost item
     * @return List of matches sorted by confidence descending
     */
    suspend fun getMatchesForLostItem(lostItemId: String): List<MatchResult> {
        return try {
            val snapshot = db.collection("matches")
                .whereEqualTo("lostItemId", lostItemId)
                .whereEqualTo("dismissed", false)
                .orderBy("confidence", Query.Direction.DESCENDING)
                .limit(5)
                .get()
                .await()

            snapshot.documents.map { doc ->
                MatchResult(
                    id = doc.id,
                    foundItemId = doc.getString("foundItemId") ?: "",
                    lostItemId = doc.getString("lostItemId") ?: "",
                    confidence = (doc.getLong("confidence") ?: 0).toInt(),
                    reason = doc.getString("reason") ?: "",
                    foundItemName = doc.getString("foundItemName") ?: "",
                    lostItemName = doc.getString("lostItemName") ?: "",
                    lostItemOwnerEmail = doc.getString("lostItemOwnerEmail") ?: "",
                    timestamp = doc.getLong("timestamp") ?: 0L,
                    dismissed = doc.getBoolean("dismissed") ?: false
                )
            }
        } catch (e: Exception) {
            e.printStackTrace()
            emptyList()
        }
    }

    /**
     * Get match count for a lost item (used for badge display).
     * Lighter than fetching full match data.
     *
     * @param lostItemId The ID of the lost item
     * @return Number of non-dismissed matches
     */
    suspend fun getMatchCount(lostItemId: String): Int {
        return try {
            val snapshot = db.collection("matches")
                .whereEqualTo("lostItemId", lostItemId)
                .whereEqualTo("dismissed", false)
                .get()
                .await()
            snapshot.size()
        } catch (e: Exception) {
            0
        }
    }

    /**
     * Dismiss a match (user doesn't think it's relevant).
     *
     * @param matchId The match document ID to dismiss
     */
    suspend fun dismissMatch(matchId: String) {
        try {
            db.collection("matches")
                .document(matchId)
                .update("dismissed", true)
                .await()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}
