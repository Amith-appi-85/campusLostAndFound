package com.campus.lostandfound.utils

import android.content.Context
import android.content.SharedPreferences

/**
 * SharedPreferences helper class for managing user session,
 * storing user data, and caching item data locally.
 *
 * MANDATORY SharedPreferences implementation covering:
 * - User signup/login (store email)
 * - Session management (auto-login if already logged in)
 * - Store posted items (simple string/JSON format)
 */
class PrefsManager(context: Context) {

    companion object {
        private const val PREF_NAME = "campus_lost_found_prefs"
        private const val KEY_IS_LOGGED_IN = "is_logged_in"
        private const val KEY_USER_EMAIL = "user_email"
        private const val KEY_USER_NAME = "user_name"
        private const val KEY_USER_PHONE = "user_phone"
        private const val KEY_SIGNUP_DATE = "signup_date"
        private const val KEY_ITEMS_POSTED_COUNT = "items_posted_count"
        private const val KEY_FCM_TOKEN = "fcm_token"
    }

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    // ==================== SESSION MANAGEMENT ====================

    /**
     * Check if user is currently logged in.
     * Used for auto-login on splash screen.
     */
    fun isLoggedIn(): Boolean {
        return prefs.getBoolean(KEY_IS_LOGGED_IN, false)
    }

    /**
     * Set login status after successful authentication.
     */
    fun setLoggedIn(loggedIn: Boolean) {
        prefs.edit().putBoolean(KEY_IS_LOGGED_IN, loggedIn).apply()
    }

    // ==================== USER DATA STORAGE ====================

    /**
     * Save user details after signup.
     * Stores email, name, phone, and signup date.
     * Note: Password is NOT stored for security reasons — Firebase handles auth.
     */
    fun saveUserDetails(name: String, email: String, phone: String) {
        prefs.edit().apply {
            putString(KEY_USER_NAME, name)
            putString(KEY_USER_EMAIL, email)
            putString(KEY_USER_PHONE, phone)
            putString(KEY_SIGNUP_DATE, java.text.SimpleDateFormat(
                "MMM yyyy", java.util.Locale.getDefault()
            ).format(java.util.Date()))
            apply()
        }
    }

    /**
     * Save only email (used during login when full details aren't available).
     */
    fun saveEmail(email: String) {
        prefs.edit().putString(KEY_USER_EMAIL, email).apply()
    }

    /**
     * Save user name fetched from Firestore.
     */
    fun saveName(name: String) {
        prefs.edit().putString(KEY_USER_NAME, name).apply()
    }

    /**
     * Save user phone fetched from Firestore.
     */
    fun savePhone(phone: String) {
        prefs.edit().putString(KEY_USER_PHONE, phone).apply()
    }

    fun getUserEmail(): String = prefs.getString(KEY_USER_EMAIL, "") ?: ""
    fun getUserName(): String = prefs.getString(KEY_USER_NAME, "") ?: ""
    fun getUserPhone(): String = prefs.getString(KEY_USER_PHONE, "") ?: ""
    fun getSignupDate(): String = prefs.getString(KEY_SIGNUP_DATE, "N/A") ?: "N/A"

    // ==================== ITEMS TRACKING ====================

    /**
     * Increment the count of items posted by the user.
     */
    fun incrementItemsPosted() {
        val current = getItemsPostedCount()
        prefs.edit().putInt(KEY_ITEMS_POSTED_COUNT, current + 1).apply()
    }

    /**
     * Get total number of items posted by this user.
     */
    fun getItemsPostedCount(): Int = prefs.getInt(KEY_ITEMS_POSTED_COUNT, 0)

    // ==================== FCM TOKEN ====================

    /**
     * Save FCM device token for push notifications.
     */
    fun saveFcmToken(token: String) {
        prefs.edit().putString(KEY_FCM_TOKEN, token).apply()
    }

    /**
     * Get saved FCM token.
     */
    fun getFcmToken(): String = prefs.getString(KEY_FCM_TOKEN, "") ?: ""

    // ==================== LOGOUT ====================

    /**
     * Clear all stored data on logout.
     */
    fun clearAll() {
        prefs.edit().clear().apply()
    }
}
