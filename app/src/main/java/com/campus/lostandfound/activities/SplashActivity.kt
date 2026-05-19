package com.campus.lostandfound.activities

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.animation.AnimationUtils
import androidx.appcompat.app.AppCompatActivity
import com.campus.lostandfound.R
import com.campus.lostandfound.databinding.ActivitySplashBinding
import com.campus.lostandfound.utils.PrefsManager

/**
 * Splash Screen Activity
 * - Displays app logo and name with fade-in animation
 * - Auto-navigates after 2 seconds
 * - Checks SharedPreferences for auto-login (session management)
 */
@SuppressLint("CustomSplashScreen")
class SplashActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySplashBinding
    private lateinit var prefsManager: PrefsManager
    private val handler = Handler(Looper.getMainLooper())
    private val navigateRunnable = Runnable { navigateToNextScreen() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySplashBinding.inflate(layoutInflater)
        setContentView(binding.root)

        prefsManager = PrefsManager(this)

        // Apply fade-in animation to logo and text
        val fadeIn = AnimationUtils.loadAnimation(this, R.anim.fade_in)
        binding.ivLogo.startAnimation(fadeIn)
        binding.tvAppName.startAnimation(fadeIn)
        binding.tvTagline.startAnimation(fadeIn)

        // Auto-navigate after 2 seconds
        handler.postDelayed(navigateRunnable, 2000)
    }

    override fun onDestroy() {
        // Cancel pending navigation to prevent leaked callback on destroyed Activity
        handler.removeCallbacks(navigateRunnable)
        super.onDestroy()
    }

    /**
     * Navigate based on login state:
     * - If logged in → Home Screen (auto-login via SharedPreferences)
     * - If not logged in → Login Screen
     */
    private fun navigateToNextScreen() {
        if (isFinishing || isDestroyed) return

        val intent = if (prefsManager.isLoggedIn()) {
            Intent(this, HomeActivity::class.java)
        } else {
            Intent(this, LoginActivity::class.java)
        }
        startActivity(intent)
        finish() // Remove splash from back stack
        @Suppress("DEPRECATION")
        overridePendingTransition(R.anim.fade_in, 0)
    }
}
