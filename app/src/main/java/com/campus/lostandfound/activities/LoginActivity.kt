package com.campus.lostandfound.activities

import android.content.Intent
import android.os.Bundle
import android.util.Patterns
import android.view.View
import android.view.animation.AnimationUtils
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.campus.lostandfound.R
import com.campus.lostandfound.databinding.ActivityLoginBinding
import com.campus.lostandfound.utils.PrefsManager
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

/**
 * Login Screen Activity
 * - Firebase Authentication for email/password login
 * - Input validation (no empty fields, valid email, min password length)
 * - SharedPreferences session management (auto-login support)
 * - Navigation to Signup screen
 */
class LoginActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLoginBinding
    private lateinit var auth: FirebaseAuth
    private lateinit var firestore: FirebaseFirestore
    private lateinit var prefsManager: PrefsManager
    private var isSubmitting = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityLoginBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Initialize Firebase and SharedPreferences
        auth = FirebaseAuth.getInstance()
        firestore = FirebaseFirestore.getInstance()
        prefsManager = PrefsManager(this)

        // Apply slide-up animation to login card
        val slideUp = AnimationUtils.loadAnimation(this, R.anim.slide_up)
        binding.cardLogin.startAnimation(slideUp)

        setupClickListeners()
    }

    private fun setupClickListeners() {
        // Login button click with debounce
        binding.btnLogin.setOnClickListener {
            if (isSubmitting) return@setOnClickListener
            val email = binding.etEmail.text.toString().trim()
            val password = binding.etPassword.text.toString().trim()

            if (validateInput(email, password)) {
                loginUser(email, password)
            }
        }

        // Navigate to Signup screen
        binding.tvSignUp.setOnClickListener {
            startActivity(Intent(this, SignupActivity::class.java))
            @Suppress("DEPRECATION")
            overridePendingTransition(R.anim.slide_up, 0)
        }
    }

    /**
     * Validate login input fields.
     * Shows appropriate error messages via Toast.
     */
    private fun validateInput(email: String, password: String): Boolean {
        if (email.isEmpty() || password.isEmpty()) {
            Toast.makeText(this, getString(R.string.error_empty_fields), Toast.LENGTH_SHORT).show()
            return false
        }
        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            Toast.makeText(this, getString(R.string.error_invalid_email), Toast.LENGTH_SHORT).show()
            return false
        }
        if (password.length < 6) {
            Toast.makeText(this, getString(R.string.error_short_password), Toast.LENGTH_SHORT).show()
            return false
        }
        return true
    }

    /**
     * Authenticate user with Firebase Auth.
     * On success: save session to SharedPreferences and fetch user profile from Firestore.
     */
    private fun loginUser(email: String, password: String) {
        showLoading(true)
        isSubmitting = true

        auth.signInWithEmailAndPassword(email, password)
            .addOnCompleteListener(this) { task ->
                if (isFinishing || isDestroyed) return@addOnCompleteListener

                if (task.isSuccessful) {
                    // Save login session to SharedPreferences
                    prefsManager.setLoggedIn(true)
                    prefsManager.saveEmail(email)

                    // Fetch user profile from Firestore
                    fetchUserProfile(email)
                } else {
                    showLoading(false)
                    isSubmitting = false
                    Toast.makeText(
                        this,
                        getString(R.string.error_login_failed),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
    }

    /**
     * Fetch user name and phone from Firestore after successful login.
     * Stores data in SharedPreferences for offline access.
     */
    private fun fetchUserProfile(email: String) {
        firestore.collection("users")
            .whereEqualTo("email", email)
            .get()
            .addOnSuccessListener { documents ->
                if (isFinishing || isDestroyed) return@addOnSuccessListener

                showLoading(false)
                isSubmitting = false
                if (!documents.isEmpty) {
                    val doc = documents.documents[0]
                    prefsManager.saveName(doc.getString("name") ?: "")
                    prefsManager.savePhone(doc.getString("phone") ?: "")
                }
                Toast.makeText(this, getString(R.string.login_success), Toast.LENGTH_SHORT).show()
                navigateToHome()
            }
            .addOnFailureListener {
                if (isFinishing || isDestroyed) return@addOnFailureListener

                showLoading(false)
                isSubmitting = false
                // Still navigate to home even if profile fetch fails
                Toast.makeText(this, getString(R.string.login_success), Toast.LENGTH_SHORT).show()
                navigateToHome()
            }
    }

    /**
     * Navigate to Home/Dashboard screen and clear back stack.
     */
    private fun navigateToHome() {
        val intent = Intent(this, HomeActivity::class.java)
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        startActivity(intent)
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(R.anim.fade_in, 0)
    }

    /**
     * Show/hide loading indicator and disable/enable login button.
     */
    private fun showLoading(show: Boolean) {
        binding.progressBar.visibility = if (show) View.VISIBLE else View.GONE
        binding.btnLogin.isEnabled = !show
        binding.btnLogin.alpha = if (show) 0.6f else 1.0f
    }
}
