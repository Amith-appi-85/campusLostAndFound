package com.campus.lostandfound.activities

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.animation.AnimationUtils
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import com.campus.lostandfound.R
import com.campus.lostandfound.adapters.ItemAdapter
import com.campus.lostandfound.databinding.ActivityHomeBinding
import com.campus.lostandfound.models.Item
import com.campus.lostandfound.utils.PrefsManager
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.messaging.FirebaseMessaging

/**
 * Home / Dashboard Screen Activity
 * Now includes FCM token registration for AI match notifications.
 */
class HomeActivity : AppCompatActivity() {

    private lateinit var binding: ActivityHomeBinding
    private lateinit var prefsManager: PrefsManager
    private lateinit var firestore: FirebaseFirestore
    private lateinit var itemAdapter: ItemAdapter
    private val recentItems = mutableListOf<Item>()

    // Permission launcher for Android 13+ notification permission
    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            registerFcmToken()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityHomeBinding.inflate(layoutInflater)
        setContentView(binding.root)

        prefsManager = PrefsManager(this)
        firestore = FirebaseFirestore.getInstance()

        setupGreeting()
        setupRecyclerView()
        setupClickListeners()
        applyAnimations()
        requestNotificationPermissionAndRegisterFcm()
    }

    override fun onResume() {
        super.onResume()
        loadRecentItems()
    }

    /**
     * Request POST_NOTIFICATIONS permission (Android 13+) and register FCM token.
     */
    private fun requestNotificationPermissionAndRegisterFcm() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED
            ) {
                registerFcmToken()
            } else {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        } else {
            registerFcmToken()
        }
    }

    /**
     * Get FCM token and save to SharedPreferences + Firestore.
     */
    private fun registerFcmToken() {
        FirebaseMessaging.getInstance().token.addOnSuccessListener { token ->
            if (isFinishing || isDestroyed) return@addOnSuccessListener

            prefsManager.saveFcmToken(token)

            // Update token in Firestore users collection
            val email = prefsManager.getUserEmail()
            if (email.isNotEmpty()) {
                firestore.collection("users")
                    .whereEqualTo("email", email)
                    .get()
                    .addOnSuccessListener { docs ->
                        if (isFinishing || isDestroyed) return@addOnSuccessListener
                        for (doc in docs) {
                            doc.reference.update("fcmToken", token)
                        }
                    }
            }
        }
    }

    private fun setupGreeting() {
        val userName = prefsManager.getUserName()
        if (userName.isNotEmpty()) {
            binding.tvGreeting.text = getString(R.string.home_greeting, userName)
        }
    }

    private fun setupRecyclerView() {
        val currentEmail = prefsManager.getUserEmail()
        itemAdapter = ItemAdapter(
            itemList = recentItems,
            currentUserEmail = currentEmail,
            onFoundClick = { item -> onActionButtonClick(item) },
            onMarkFoundClick = { item -> markItemAsResolved(item) }
        )
        binding.rvRecentItems.apply {
            layoutManager = LinearLayoutManager(this@HomeActivity)
            adapter = itemAdapter
            setHasFixedSize(false)
        }
    }

    private fun setupClickListeners() {
        binding.cardPostLost.setOnClickListener {
            startActivity(Intent(this, PostLostItemActivity::class.java))
            @Suppress("DEPRECATION")
            overridePendingTransition(R.anim.slide_up, 0)
        }

        binding.cardPostFound.setOnClickListener {
            startActivity(Intent(this, PostFoundItemActivity::class.java))
            @Suppress("DEPRECATION")
            overridePendingTransition(R.anim.slide_up, 0)
        }

        binding.cardViewItems.setOnClickListener {
            startActivity(Intent(this, ItemListActivity::class.java))
            @Suppress("DEPRECATION")
            overridePendingTransition(R.anim.slide_up, 0)
        }

        binding.cardProfile.setOnClickListener {
            startActivity(Intent(this, ProfileActivity::class.java))
            @Suppress("DEPRECATION")
            overridePendingTransition(R.anim.slide_up, 0)
        }
    }

    private fun applyAnimations() {
        val slideUp = AnimationUtils.loadAnimation(this, R.anim.slide_up)
        binding.cardPostLost.startAnimation(slideUp)
        binding.cardPostFound.startAnimation(slideUp)
        binding.cardViewItems.startAnimation(slideUp)
        binding.cardProfile.startAnimation(slideUp)
    }

    private fun loadRecentItems() {
        firestore.collection("items")
            .orderBy("timestamp", Query.Direction.DESCENDING)
            .limit(5)
            .get()
            .addOnSuccessListener { documents ->
                if (isFinishing || isDestroyed) return@addOnSuccessListener

                recentItems.clear()
                for (doc in documents) {
                    val item = Item(
                        id = doc.id,
                        name = doc.getString("name") ?: "",
                        description = doc.getString("description") ?: "",
                        location = doc.getString("location") ?: "",
                        date = doc.getString("date") ?: "",
                        contact = doc.getString("contact") ?: "",
                        type = doc.getString("type") ?: "",
                        postedBy = doc.getString("postedBy") ?: "",
                        postedByEmail = doc.getString("postedByEmail") ?: "",
                        timestamp = doc.getLong("timestamp") ?: 0L,
                        imageUrl = doc.getString("imageUrl"),
                        status = doc.getString("status") ?: if ((doc.getString("type") ?: "").equals("Lost", true)) "lost" else "found",
                        finderPhone = doc.getString("finderPhone"),
                        finderLocation = doc.getString("finderLocation"),
                        finderName = doc.getString("finderName")
                    )
                    recentItems.add(item)
                }
                itemAdapter.notifyDataSetChanged()

                binding.tvNoRecentItems.visibility =
                    if (recentItems.isEmpty()) View.VISIBLE else View.GONE
            }
            .addOnFailureListener {
                if (isFinishing || isDestroyed) return@addOnFailureListener
                binding.tvNoRecentItems.visibility = View.VISIBLE
            }
    }

    private fun onActionButtonClick(item: Item) {
        if (item.type.equals("Lost", ignoreCase = true)) {
            showFoundDialog(item)
        } else {
            showClaimDialog(item)
        }
    }

    private fun showFoundDialog(item: Item) {
        if (isFinishing || isDestroyed) return

        val dialogView = LayoutInflater.from(this)
            .inflate(R.layout.dialog_found_item, null)

        val etPhone = dialogView.findViewById<TextInputEditText>(R.id.etFinderPhone)
        val etLocation = dialogView.findViewById<TextInputEditText>(R.id.etFinderLocation)
        val btnSubmit = dialogView.findViewById<MaterialButton>(R.id.btnDialogSubmit)
        val btnCancel = dialogView.findViewById<MaterialButton>(R.id.btnDialogCancel)

        val dialog = AlertDialog.Builder(this)
            .setView(dialogView)
            .setCancelable(true)
            .create()

        dialog.window?.apply {
            setBackgroundDrawableResource(android.R.color.transparent)
            decorView.setPadding(48, 0, 48, 0)
        }

        val userPhone = prefsManager.getUserPhone()
        if (userPhone.isNotEmpty()) etPhone.setText(userPhone)

        btnCancel.setOnClickListener { dialog.dismiss() }

        var isDialogSubmitting = false
        btnSubmit.setOnClickListener {
            if (isDialogSubmitting) return@setOnClickListener
            val phone = etPhone.text.toString().trim()
            val location = etLocation.text.toString().trim()

            if (phone.isEmpty() || location.isEmpty()) {
                Toast.makeText(this, getString(R.string.error_fill_fields), Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            isDialogSubmitting = true
            btnSubmit.isEnabled = false

            val updates = hashMapOf<String, Any>(
                "status" to "claimed",
                "finderPhone" to phone,
                "finderLocation" to location,
                "finderName" to prefsManager.getUserName()
            )

            firestore.collection("items").document(item.id)
                .update(updates)
                .addOnSuccessListener {
                    if (isFinishing || isDestroyed) return@addOnSuccessListener
                    Toast.makeText(this, getString(R.string.claim_submitted), Toast.LENGTH_SHORT).show()
                    dialog.dismiss()
                    loadRecentItems()
                }
                .addOnFailureListener { e ->
                    if (isFinishing || isDestroyed) return@addOnFailureListener
                    isDialogSubmitting = false
                    btnSubmit.isEnabled = true
                    Toast.makeText(this, "Error: ${e.message}", Toast.LENGTH_LONG).show()
                }
        }

        dialog.show()
    }

    private fun showClaimDialog(item: Item) {
        if (isFinishing || isDestroyed) return

        val dialogView = LayoutInflater.from(this)
            .inflate(R.layout.dialog_claim_item, null)

        val etName = dialogView.findViewById<TextInputEditText>(R.id.etClaimantName)
        val etPhone = dialogView.findViewById<TextInputEditText>(R.id.etClaimantPhone)
        val btnSubmit = dialogView.findViewById<MaterialButton>(R.id.btnDialogSubmit)
        val btnCancel = dialogView.findViewById<MaterialButton>(R.id.btnDialogCancel)

        val dialog = AlertDialog.Builder(this)
            .setView(dialogView)
            .setCancelable(true)
            .create()

        dialog.window?.apply {
            setBackgroundDrawableResource(android.R.color.transparent)
            decorView.setPadding(48, 0, 48, 0)
        }

        val userName = prefsManager.getUserName()
        val userPhone = prefsManager.getUserPhone()
        if (userName.isNotEmpty()) etName.setText(userName)
        if (userPhone.isNotEmpty()) etPhone.setText(userPhone)

        btnCancel.setOnClickListener { dialog.dismiss() }

        var isDialogSubmitting = false
        btnSubmit.setOnClickListener {
            if (isDialogSubmitting) return@setOnClickListener
            val name = etName.text.toString().trim()
            val phone = etPhone.text.toString().trim()

            if (name.isEmpty() || phone.isEmpty()) {
                Toast.makeText(this, getString(R.string.error_fill_fields), Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            isDialogSubmitting = true
            btnSubmit.isEnabled = false

            val updates = hashMapOf<String, Any>(
                "status" to "claimed",
                "finderName" to name,
                "finderPhone" to phone
            )

            firestore.collection("items").document(item.id)
                .update(updates)
                .addOnSuccessListener {
                    if (isFinishing || isDestroyed) return@addOnSuccessListener
                    Toast.makeText(this, getString(R.string.claim_submitted), Toast.LENGTH_SHORT).show()
                    dialog.dismiss()
                    loadRecentItems()
                }
                .addOnFailureListener { e ->
                    if (isFinishing || isDestroyed) return@addOnFailureListener
                    isDialogSubmitting = false
                    btnSubmit.isEnabled = true
                    Toast.makeText(this, "Error: ${e.message}", Toast.LENGTH_LONG).show()
                }
        }

        dialog.show()
    }

    private fun markItemAsResolved(item: Item) {
        if (isFinishing || isDestroyed) return

        val message = if (item.type.equals("Lost", ignoreCase = true)) {
            "Mark this item as retrieved? This means you got your item back."
        } else {
            "Mark this item as returned? This means you gave it back to the owner."
        }

        AlertDialog.Builder(this)
            .setTitle("Confirm")
            .setMessage(message)
            .setPositiveButton(getString(R.string.yes)) { _, _ ->
                val updates = hashMapOf<String, Any>("status" to "resolved")

                firestore.collection("items").document(item.id)
                    .update(updates)
                    .addOnSuccessListener {
                        if (isFinishing || isDestroyed) return@addOnSuccessListener
                        Toast.makeText(this, getString(R.string.item_marked_found), Toast.LENGTH_SHORT).show()
                        loadRecentItems()
                    }
                    .addOnFailureListener { e ->
                        if (isFinishing || isDestroyed) return@addOnFailureListener
                        Toast.makeText(this, "Error: ${e.message}", Toast.LENGTH_LONG).show()
                    }
            }
            .setNegativeButton(getString(R.string.no)) { dialog, _ -> dialog.dismiss() }
            .setCancelable(true)
            .show()
    }
}
