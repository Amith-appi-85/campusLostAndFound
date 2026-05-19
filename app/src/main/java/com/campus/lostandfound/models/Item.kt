package com.campus.lostandfound.models

/**
 * Data class representing a Lost or Found item.
 * Used for both Firestore storage and local display.
 *
 * status: "lost" (active lost item), "claimed" (someone found it), "found" (resolved)
 */
data class Item(
    var id: String = "",
    var name: String = "",
    var description: String = "",
    var location: String = "",
    var date: String = "",
    var contact: String = "",
    var type: String = "",        // "Lost" or "Found"
    var postedBy: String = "",    // User's name
    var postedByEmail: String = "", // User's email
    var timestamp: Long = 0L,     // For sorting
    var imageUrl: String? = null, // Optional image uploaded to Firebase Storage
    var status: String = "lost",  // "lost", "claimed", "found"
    var finderPhone: String? = null,    // Phone number of the person who found the item
    var finderLocation: String? = null, // Location where the item was found
    var finderName: String? = null      // Name of the person who found the item
)
