package com.campus.lostandfound.activities

import android.content.Intent
import android.os.Bundle
import android.util.Patterns
import android.view.View
import android.view.animation.AnimationUtils
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.campus.lostandfound.R
import com.campus.lostandfound.databinding.ActivitySignupBinding
import com.campus.lostandfound.utils.PrefsManager
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

/**
 * Signup Screen Activity
 * - Firebase Authentication for creating new accounts
 * - Stores user profile in Firestore (name, email, phone)
 * - Stores user data in SharedPreferences (email, name, phone)
 * - Input validation (all fields required, valid email, matching passwords)
 * - Navigation to Login screen
 */
class SignupActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySignupBinding
    private lateinit var auth: FirebaseAuth
    private lateinit var firestore: FirebaseFirestore
    private lateinit var prefsManager: PrefsManager
    private var isSubmitting = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySignupBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Initialize Firebase and SharedPreferences
        auth = FirebaseAuth.getInstance()
        firestore = FirebaseFirestore.getInstance()
        prefsManager = PrefsManager(this)

        // Apply slide-up animation to signup card
        val slideUp = AnimationUtils.loadAnimation(this, R.anim.slide_up)
        binding.cardSignup.startAnimation(slideUp)

        setupClickListeners()
    }

    private fun setupClickListeners() {
        // Signup button click with debounce
        binding.btnSignup.setOnClickListener {
            if (isSubmitting) return@setOnClickListener
            val name = binding.etName.text.toString().trim()
            val email = binding.etEmail.text.toString().trim()
            val phone = binding.etPhone.text.toString().trim()
            val password = binding.etPassword.text.toString().trim()
            val confirmPassword = binding.etConfirmPassword.text.toString().trim()

            if (validateInput(name, email, phone, password, confirmPassword)) {
                registerUser(name, email, phone, password)
            }
        }

        // Navigate to Login screen
        binding.tvSignIn.setOnClickListener {
            finish()
            @Suppress("DEPRECATION")
            overridePendingTransition(R.anim.fade_in, 0)
        }
    }

    /**
     * Validate all signup input fields.
     * Checks: empty fields, valid email, password length, password match.
     */
    private fun validateInput(
        name: String,
        email: String,
        phone: String,
        password: String,
        confirmPassword: String
    ): Boolean {
        if (name.isEmpty() || email.isEmpty() || phone.isEmpty() ||
            password.isEmpty() || confirmPassword.isEmpty()
        ) {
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
        if (password != confirmPassword) {
            Toast.makeText(this, getString(R.string.error_password_mismatch), Toast.LENGTH_SHORT).show()
            return false
        }
        return true
    }

    /**
     * Register user with Firebase Auth, then save profile to Firestore.
     * Also saves all user data to SharedPreferences.
     */
    private fun registerUser(name: String, email: String, phone: String, password: String) {
        showLoading(true)
        isSubmitting = true

        auth.createUserWithEmailAndPassword(email, password)
            .addOnCompleteListener(this) { task ->
                if (isFinishing || isDestroyed) return@addOnCompleteListener

                if (task.isSuccessful) {
                    // Save user profile to Firestore
                    saveUserToFirestore(name, email, phone)
                } else {
                    showLoading(false)
                    isSubmitting = false
                    Toast.makeText(
                        this,
                        task.exception?.message ?: getString(R.string.error_signup_failed),
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
    }

    /**
     * Save user profile details to Firestore "users" collection.
     * Also saves to SharedPreferences and sets login session.
     */
    private fun saveUserToFirestore(
        name: String,
        email: String,
        phone: String
    ) {
        val userMap = hashMapOf(
            "name" to name,
            "email" to email,
            "phone" to phone,
            "createdAt" to System.currentTimeMillis()
        )

        firestore.collection("users")
            .add(userMap)
            .addOnSuccessListener {
                if (isFinishing || isDestroyed) return@addOnSuccessListener

                showLoading(false)
                isSubmitting = false

                // Save to SharedPreferences (no password stored for security)
                prefsManager.saveUserDetails(name, email, phone)
                prefsManager.setLoggedIn(true)

                Toast.makeText(this, getString(R.string.signup_success), Toast.LENGTH_SHORT).show()
                navigateToHome()
            }
            .addOnFailureListener { e ->
                if (isFinishing || isDestroyed) return@addOnFailureListener

                showLoading(false)
                isSubmitting = false
                Toast.makeText(
                    this,
                    "Error: ${e.message}",
                    Toast.LENGTH_LONG
                ).show()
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
     * Show/hide loading indicator and disable/enable signup button.
     */
    private fun showLoading(show: Boolean) {
        binding.progressBar.visibility = if (show) View.VISIBLE else View.GONE
        binding.btnSignup.isEnabled = !show
        binding.btnSignup.alpha = if (show) 0.6f else 1.0f
    }
}
