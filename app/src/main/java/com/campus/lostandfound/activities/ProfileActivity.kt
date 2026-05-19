package com.campus.lostandfound.activities

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.campus.lostandfound.R
import com.campus.lostandfound.databinding.ActivityProfileBinding
import com.campus.lostandfound.utils.PrefsManager
import com.google.firebase.auth.FirebaseAuth

/**
 * Profile Screen Activity
 * - Displays user data stored in SharedPreferences:
 *   name, email, phone, signup date, items posted count
 * - Shows avatar with user's first letter
 * - Logout functionality with confirmation dialog
 * - Clears SharedPreferences and Firebase session on logout
 */
class ProfileActivity : AppCompatActivity() {

    private lateinit var binding: ActivityProfileBinding
    private lateinit var prefsManager: PrefsManager
    private lateinit var auth: FirebaseAuth

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityProfileBinding.inflate(layoutInflater)
        setContentView(binding.root)

        prefsManager = PrefsManager(this)
        auth = FirebaseAuth.getInstance()

        loadUserProfile()
        setupClickListeners()
    }

    /**
     * Load and display user profile data from SharedPreferences.
     * Shows: name, email, phone, avatar letter, items count, signup date.
     */
    private fun loadUserProfile() {
        val name = prefsManager.getUserName()
        val email = prefsManager.getUserEmail()
        val phone = prefsManager.getUserPhone()
        val signupDate = prefsManager.getSignupDate()
        val itemsCount = prefsManager.getItemsPostedCount()

        // Set user name and email
        binding.tvUserName.text = if (name.isNotEmpty()) name else "User"
        binding.tvUserEmail.text = email

        // Set avatar letter (first character of name)
        binding.tvAvatarLetter.text = if (name.isNotEmpty()) {
            name[0].uppercase()
        } else {
            "U"
        }

        // Set phone number
        binding.tvUserPhone.text = if (phone.isNotEmpty()) phone else "Not provided"

        // Set detail email
        binding.tvDetailEmail.text = email

        // Set stats
        binding.tvItemsCount.text = itemsCount.toString()
        binding.tvMemberSince.text = signupDate
    }

    private fun setupClickListeners() {
        // Back button
        binding.btnBack.setOnClickListener {
            finish()
        }

        // Logout button with confirmation dialog
        binding.btnLogout.setOnClickListener {
            showLogoutDialog()
        }
    }

    /**
     * Show logout confirmation dialog.
     * On confirm: sign out from Firebase, clear SharedPreferences, navigate to Login.
     */
    private fun showLogoutDialog() {
        if (isFinishing || isDestroyed) return

        AlertDialog.Builder(this)
            .setTitle("Logout")
            .setMessage(getString(R.string.logout_confirm))
            .setPositiveButton(getString(R.string.yes)) { _, _ ->
                performLogout()
            }
            .setNegativeButton(getString(R.string.no)) { dialog, _ ->
                dialog.dismiss()
            }
            .setCancelable(true)
            .show()
    }

    /**
     * Perform logout:
     * 1. Sign out from Firebase Auth
     * 2. Clear all SharedPreferences data
     * 3. Navigate to Login screen with cleared back stack
     */
    private fun performLogout() {
        // Sign out from Firebase
        auth.signOut()

        // Clear SharedPreferences session data
        prefsManager.clearAll()

        // Navigate to Login and clear entire back stack
        val intent = Intent(this, LoginActivity::class.java)
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        startActivity(intent)
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(R.anim.fade_in, 0)
    }
}
