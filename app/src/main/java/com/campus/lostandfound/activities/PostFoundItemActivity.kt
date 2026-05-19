package com.campus.lostandfound.activities

import android.Manifest
import android.app.DatePickerDialog
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import com.campus.lostandfound.R
import com.campus.lostandfound.ai.ContentModerator
import com.campus.lostandfound.databinding.ActivityPostFoundBinding
import com.campus.lostandfound.models.ModerationResult
import com.campus.lostandfound.utils.PrefsManager
import com.google.android.material.button.MaterialButton
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.storage.FirebaseStorage
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.UUID

class PostFoundItemActivity : AppCompatActivity() {

    private lateinit var binding: ActivityPostFoundBinding
    private lateinit var firestore: FirebaseFirestore
    private lateinit var storage: FirebaseStorage
    private lateinit var prefsManager: PrefsManager
    private val calendar = Calendar.getInstance()
    private var imageUri: Uri? = null
    private var cameraUri: Uri? = null
    private var isSubmitting = false

    private val pickImageLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            imageUri = uri
            binding.ivItemImage.setImageURI(uri)
            binding.ivItemImage.setPadding(0, 0, 0, 0)
            binding.ivItemImage.imageTintList = null
            binding.tvImageHint.text = "Tap to change photo"
        }
    }

    private val takePictureLauncher = registerForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        if (success && cameraUri != null) {
            imageUri = cameraUri
            binding.ivItemImage.setImageURI(cameraUri)
            binding.ivItemImage.setPadding(0, 0, 0, 0)
            binding.ivItemImage.imageTintList = null
            binding.tvImageHint.text = "Tap to change photo"
        }
    }

    private val cameraPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchCamera()
        } else {
            Toast.makeText(this, "Camera permission is required to take photos", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityPostFoundBinding.inflate(layoutInflater)
        setContentView(binding.root)

        firestore = FirebaseFirestore.getInstance()
        storage = FirebaseStorage.getInstance()
        prefsManager = PrefsManager(this)

        setupDatePicker()
        setupClickListeners()
    }

    private fun showImagePickerDialog() {
        val options = arrayOf("📷  Take Photo", "🖼️  Choose from Gallery")
        AlertDialog.Builder(this)
            .setTitle("Add Photo")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> checkCameraPermissionAndLaunch()
                    1 -> pickImageLauncher.launch("image/*")
                }
            }
            .show()
    }

    private fun checkCameraPermissionAndLaunch() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
            == PackageManager.PERMISSION_GRANTED
        ) {
            launchCamera()
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    private fun launchCamera() {
        val photoFile = File(cacheDir, "camera_photos").also { it.mkdirs() }
        val file = File(photoFile, "IMG_${System.currentTimeMillis()}.jpg")
        cameraUri = FileProvider.getUriForFile(this, "${packageName}.fileprovider", file)
        takePictureLauncher.launch(cameraUri)
    }

    private fun setupDatePicker() {
        binding.etDate.setOnClickListener {
            val year = calendar.get(Calendar.YEAR)
            val month = calendar.get(Calendar.MONTH)
            val day = calendar.get(Calendar.DAY_OF_MONTH)

            val datePickerDialog = DatePickerDialog(
                this,
                { _, selectedYear, selectedMonth, selectedDay ->
                    calendar.set(selectedYear, selectedMonth, selectedDay)
                    val dateFormat = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
                    binding.etDate.setText(dateFormat.format(calendar.time))
                },
                year, month, day
            )
            datePickerDialog.datePicker.maxDate = System.currentTimeMillis()
            datePickerDialog.show()
        }
    }

    private fun setupClickListeners() {
        binding.btnBack.setOnClickListener { finish() }

        binding.cardImage.setOnClickListener {
            showImagePickerDialog()
        }

        binding.btnSubmit.setOnClickListener {
            if (isSubmitting) return@setOnClickListener
            val name = binding.etItemName.text.toString().trim()
            val description = binding.etDescription.text.toString().trim()
            val location = binding.etLocation.text.toString().trim()
            val date = binding.etDate.text.toString().trim()
            val contact = binding.etContact.text.toString().trim()

            if (validateInput(name, description, location, date, contact)) {
                // Run AI moderation before submitting
                moderateAndSubmit(name, description, location, date, contact)
            }
        }
    }

    private fun validateInput(
        name: String, description: String, location: String, date: String, contact: String
    ): Boolean {
        if (name.isEmpty() || description.isEmpty() || location.isEmpty() ||
            date.isEmpty() || contact.isEmpty()
        ) {
            Toast.makeText(this, getString(R.string.error_empty_fields), Toast.LENGTH_SHORT).show()
            return false
        }
        return true
    }

    /**
     * Run AI content moderation, then either submit or show warning.
     */
    private fun moderateAndSubmit(
        name: String, description: String, location: String, date: String, contact: String
    ) {
        showLoading(true, getString(R.string.ai_checking))
        isSubmitting = true

        lifecycleScope.launch {
            val result = ContentModerator.moderateItem(
                name, description, location, prefsManager.getUserEmail()
            )

            if (isFinishing || isDestroyed) return@launch

            if (result.approved) {
                // Approved — proceed with upload
                submitItem(name, description, location, date, contact)
            } else {
                // Flagged — show warning dialog
                showLoading(false)
                isSubmitting = false
                showModerationWarning(result, name, description, location, date, contact)
            }
        }
    }

    /**
     * Show moderation warning dialog with option to submit anyway.
     */
    private fun showModerationWarning(
        result: ModerationResult,
        name: String, description: String, location: String, date: String, contact: String
    ) {
        if (isFinishing || isDestroyed) return

        val dialogView = LayoutInflater.from(this)
            .inflate(R.layout.dialog_moderation_warning, null)

        val tvTitle = dialogView.findViewById<TextView>(R.id.tvWarningTitle)
        val tvReason = dialogView.findViewById<TextView>(R.id.tvWarningReason)
        val tvConfidence = dialogView.findViewById<TextView>(R.id.tvWarningConfidence)
        val btnCancel = dialogView.findViewById<MaterialButton>(R.id.btnWarningCancel)
        val btnSubmit = dialogView.findViewById<MaterialButton>(R.id.btnWarningSubmit)

        tvTitle.text = when {
            result.isDuplicate -> getString(R.string.moderation_duplicate_title)
            result.isSpam -> getString(R.string.moderation_spam_title)
            else -> getString(R.string.moderation_warning_title)
        }
        tvReason.text = result.reason
        tvConfidence.text = getString(R.string.moderation_confidence, result.confidence)

        val dialog = AlertDialog.Builder(this)
            .setView(dialogView)
            .setCancelable(true)
            .create()

        dialog.window?.apply {
            setBackgroundDrawableResource(android.R.color.transparent)
            decorView.setPadding(48, 0, 48, 0)
        }

        btnCancel.setOnClickListener { dialog.dismiss() }
        if (result.isSpam) {
            btnSubmit.visibility = View.GONE
            btnCancel.text = getString(android.R.string.ok)
            val params = btnCancel.layoutParams as android.widget.LinearLayout.LayoutParams
            params.marginEnd = 0
            btnCancel.layoutParams = params
        } else {
            btnSubmit.setOnClickListener {
                dialog.dismiss()
                submitItem(name, description, location, date, contact)
            }
        }
        dialog.show()
    }

    private fun submitItem(
        name: String, description: String, location: String, date: String, contact: String
    ) {
        showLoading(true)
        isSubmitting = true

        val currentUri = imageUri
        if (currentUri != null) {
            val fileName = UUID.randomUUID().toString() + ".jpg"
            val storageRef = storage.reference.child("item_images/$fileName")

            storageRef.putFile(currentUri)
                .addOnSuccessListener {
                    if (isFinishing || isDestroyed) return@addOnSuccessListener
                    storageRef.downloadUrl.addOnSuccessListener { uri ->
                        if (isFinishing || isDestroyed) return@addOnSuccessListener
                        saveItemToFirestore(name, description, location, date, contact, uri.toString())
                    }.addOnFailureListener { e ->
                        if (isFinishing || isDestroyed) return@addOnFailureListener
                        showLoading(false); isSubmitting = false
                        Toast.makeText(this, "Error: ${e.message}", Toast.LENGTH_LONG).show()
                    }
                }
                .addOnFailureListener { e ->
                    if (isFinishing || isDestroyed) return@addOnFailureListener
                    showLoading(false); isSubmitting = false
                    Toast.makeText(this, "Image Upload Failed: ${e.message}", Toast.LENGTH_LONG).show()
                }
        } else {
            saveItemToFirestore(name, description, location, date, contact, null)
        }
    }

    private fun saveItemToFirestore(
        name: String, description: String, location: String, date: String, contact: String, imageUrl: String?
    ) {
        val itemMap = hashMapOf(
            "name" to name,
            "description" to description,
            "location" to location,
            "date" to date,
            "contact" to contact,
            "type" to "Found",
            "status" to "found",
            "postedBy" to prefsManager.getUserName(),
            "postedByEmail" to prefsManager.getUserEmail(),
            "timestamp" to System.currentTimeMillis(),
            "moderationStatus" to "approved",
            "fcmToken" to prefsManager.getFcmToken()
        )

        if (imageUrl != null) {
            itemMap["imageUrl"] = imageUrl
        }

        firestore.collection("items")
            .add(itemMap)
            .addOnSuccessListener {
                if (isFinishing || isDestroyed) return@addOnSuccessListener
                showLoading(false); isSubmitting = false
                prefsManager.incrementItemsPosted()
                Toast.makeText(this, getString(R.string.item_posted), Toast.LENGTH_SHORT).show()
                finish()
            }
            .addOnFailureListener { e ->
                if (isFinishing || isDestroyed) return@addOnFailureListener
                showLoading(false); isSubmitting = false
                Toast.makeText(this, "Error: ${e.message}", Toast.LENGTH_LONG).show()
            }
    }

    private fun showLoading(show: Boolean, message: String? = null) {
        binding.progressBar.visibility = if (show) View.VISIBLE else View.GONE
        binding.btnSubmit.isEnabled = !show
        binding.btnSubmit.alpha = if (show) 0.6f else 1.0f
        if (show && message != null) {
            binding.btnSubmit.text = message
        } else if (!show) {
            binding.btnSubmit.text = getString(R.string.btn_submit)
        }
    }
}
