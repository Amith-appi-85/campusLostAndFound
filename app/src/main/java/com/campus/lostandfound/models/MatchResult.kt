package com.campus.lostandfound.models

/**
 * Data class representing an AI-generated match between a Found item and a Lost item.
 * Stored in Firestore `matches` collection, populated by Cloud Functions.
 */
data class MatchResult(
    val id: String = "",
    val foundItemId: String = "",
    val lostItemId: String = "",
    val confidence: Int = 0,
    val reason: String = "",
    val foundItemName: String = "",
    val lostItemName: String = "",
    val lostItemOwnerEmail: String = "",
    val timestamp: Long = 0L,
    val dismissed: Boolean = false
)
