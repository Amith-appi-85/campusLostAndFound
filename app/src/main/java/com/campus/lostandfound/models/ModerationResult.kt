package com.campus.lostandfound.models

/**
 * Data class representing the result of AI content moderation.
 * Returned by the `moderateItem` Cloud Function.
 */
data class ModerationResult(
    val approved: Boolean = true,
    val isDuplicate: Boolean = false,
    val isSpam: Boolean = false,
    val confidence: Int = 0,
    val reason: String = ""
) {
    companion object {
        /** Parse from Cloud Function response map */
        fun fromMap(map: Map<String, Any?>): ModerationResult {
            return ModerationResult(
                approved = map["approved"] as? Boolean ?: true,
                isDuplicate = map["isDuplicate"] as? Boolean ?: false,
                isSpam = map["isSpam"] as? Boolean ?: false,
                confidence = (map["confidence"] as? Number)?.toInt() ?: 0,
                reason = map["reason"] as? String ?: ""
            )
        }

        /** Default approved result for fallback */
        fun approved() = ModerationResult(approved = true)
    }
}
