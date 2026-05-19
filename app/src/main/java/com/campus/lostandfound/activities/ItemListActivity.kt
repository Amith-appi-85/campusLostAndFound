package com.campus.lostandfound.activities

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import com.campus.lostandfound.R
import com.campus.lostandfound.adapters.ItemAdapter
import com.campus.lostandfound.databinding.ActivityItemListBinding
import com.campus.lostandfound.models.Item
import com.campus.lostandfound.utils.PrefsManager
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query

class ItemListActivity : AppCompatActivity() {

    private lateinit var binding: ActivityItemListBinding
    private lateinit var firestore: FirebaseFirestore
    private lateinit var prefsManager: PrefsManager
    private lateinit var itemAdapter: ItemAdapter
    private val allItems = mutableListOf<Item>()
    private val filteredItems = mutableListOf<Item>()
    private var currentFilter = "All"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityItemListBinding.inflate(layoutInflater)
        setContentView(binding.root)
        firestore = FirebaseFirestore.getInstance()
        prefsManager = PrefsManager(this)
        setupRecyclerView()
        setupFilterChips()
        binding.btnBack.setOnClickListener { finish() }
        loadItems()
    }

    private fun setupRecyclerView() {
        itemAdapter = ItemAdapter(
            itemList = filteredItems,
            currentUserEmail = prefsManager.getUserEmail(),
            onFoundClick = { item -> onActionButtonClick(item) },
            onMarkFoundClick = { item -> markItemAsResolved(item) }
        )
        binding.rvItems.apply {
            layoutManager = LinearLayoutManager(this@ItemListActivity)
            adapter = itemAdapter
            setHasFixedSize(false)
        }
    }

    private fun setupFilterChips() {
        binding.chipAll.setOnClickListener { filterItems("All") }
        binding.chipLost.setOnClickListener { filterItems("Lost") }
        binding.chipFound.setOnClickListener { filterItems("Found") }
    }

    private fun loadItems() {
        firestore.collection("items")
            .orderBy("timestamp", Query.Direction.DESCENDING)
            .get()
            .addOnSuccessListener { documents ->
                if (isFinishing || isDestroyed) return@addOnSuccessListener
                allItems.clear()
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
                    allItems.add(item)
                }
                filterItems(currentFilter)
            }
            .addOnFailureListener {
                if (isFinishing || isDestroyed) return@addOnFailureListener
                updateEmptyState(true)
            }
    }

    private fun filterItems(type: String) {
        currentFilter = type
        filteredItems.clear()
        when (type) {
            "All" -> filteredItems.addAll(allItems)
            "Lost" -> filteredItems.addAll(allItems.filter { it.type.equals("Lost", ignoreCase = true) })
            "Found" -> filteredItems.addAll(allItems.filter { it.type.equals("Found", ignoreCase = true) })
        }
        itemAdapter.notifyDataSetChanged()
        updateEmptyState(filteredItems.isEmpty())
    }

    private fun updateEmptyState(isEmpty: Boolean) {
        binding.layoutEmpty.visibility = if (isEmpty) View.VISIBLE else View.GONE
        binding.rvItems.visibility = if (isEmpty) View.GONE else View.VISIBLE
    }

    private fun onActionButtonClick(item: Item) {
        if (item.type.equals("Lost", ignoreCase = true)) showFoundDialog(item)
        else showClaimDialog(item)
    }

    private fun showFoundDialog(item: Item) {
        if (isFinishing || isDestroyed) return
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_found_item, null)
        val etPhone = dialogView.findViewById<TextInputEditText>(R.id.etFinderPhone)
        val etLocation = dialogView.findViewById<TextInputEditText>(R.id.etFinderLocation)
        val btnSubmit = dialogView.findViewById<MaterialButton>(R.id.btnDialogSubmit)
        val btnCancel = dialogView.findViewById<MaterialButton>(R.id.btnDialogCancel)
        val dialog = AlertDialog.Builder(this).setView(dialogView).setCancelable(true).create()
        dialog.window?.apply {
            setBackgroundDrawableResource(android.R.color.transparent)
            decorView.setPadding(48, 0, 48, 0)
        }
        val userPhone = prefsManager.getUserPhone()
        if (userPhone.isNotEmpty()) etPhone.setText(userPhone)
        btnCancel.setOnClickListener { dialog.dismiss() }
        var submitting = false
        btnSubmit.setOnClickListener {
            if (submitting) return@setOnClickListener
            val phone = etPhone.text.toString().trim()
            val location = etLocation.text.toString().trim()
            if (phone.isEmpty() || location.isEmpty()) {
                Toast.makeText(this, getString(R.string.error_fill_fields), Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            submitting = true; btnSubmit.isEnabled = false
            val updates = hashMapOf<String, Any>("status" to "claimed", "finderPhone" to phone, "finderLocation" to location, "finderName" to prefsManager.getUserName())
            firestore.collection("items").document(item.id).update(updates)
                .addOnSuccessListener {
                    if (isFinishing || isDestroyed) return@addOnSuccessListener
                    Toast.makeText(this, getString(R.string.claim_submitted), Toast.LENGTH_SHORT).show()
                    dialog.dismiss(); loadItems()
                }
                .addOnFailureListener { e ->
                    if (isFinishing || isDestroyed) return@addOnFailureListener
                    submitting = false; btnSubmit.isEnabled = true
                    Toast.makeText(this, "Error: ${e.message}", Toast.LENGTH_LONG).show()
                }
        }
        dialog.show()
    }

    private fun showClaimDialog(item: Item) {
        if (isFinishing || isDestroyed) return
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_claim_item, null)
        val etName = dialogView.findViewById<TextInputEditText>(R.id.etClaimantName)
        val etPhone = dialogView.findViewById<TextInputEditText>(R.id.etClaimantPhone)
        val btnSubmit = dialogView.findViewById<MaterialButton>(R.id.btnDialogSubmit)
        val btnCancel = dialogView.findViewById<MaterialButton>(R.id.btnDialogCancel)
        val dialog = AlertDialog.Builder(this).setView(dialogView).setCancelable(true).create()
        dialog.window?.apply {
            setBackgroundDrawableResource(android.R.color.transparent)
            decorView.setPadding(48, 0, 48, 0)
        }
        val userName = prefsManager.getUserName()
        val userPhone = prefsManager.getUserPhone()
        if (userName.isNotEmpty()) etName.setText(userName)
        if (userPhone.isNotEmpty()) etPhone.setText(userPhone)
        btnCancel.setOnClickListener { dialog.dismiss() }
        var submitting = false
        btnSubmit.setOnClickListener {
            if (submitting) return@setOnClickListener
            val name = etName.text.toString().trim()
            val phone = etPhone.text.toString().trim()
            if (name.isEmpty() || phone.isEmpty()) {
                Toast.makeText(this, getString(R.string.error_fill_fields), Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            submitting = true; btnSubmit.isEnabled = false
            val updates = hashMapOf<String, Any>("status" to "claimed", "finderName" to name, "finderPhone" to phone)
            firestore.collection("items").document(item.id).update(updates)
                .addOnSuccessListener {
                    if (isFinishing || isDestroyed) return@addOnSuccessListener
                    Toast.makeText(this, getString(R.string.claim_submitted), Toast.LENGTH_SHORT).show()
                    dialog.dismiss(); loadItems()
                }
                .addOnFailureListener { e ->
                    if (isFinishing || isDestroyed) return@addOnFailureListener
                    submitting = false; btnSubmit.isEnabled = true
                    Toast.makeText(this, "Error: ${e.message}", Toast.LENGTH_LONG).show()
                }
        }
        dialog.show()
    }

    private fun markItemAsResolved(item: Item) {
        if (isFinishing || isDestroyed) return
        val message = if (item.type.equals("Lost", ignoreCase = true))
            "Mark this item as retrieved? This means you got your item back."
        else "Mark this item as returned? This means you gave it back to the owner."
        AlertDialog.Builder(this).setTitle("Confirm").setMessage(message)
            .setPositiveButton(getString(R.string.yes)) { _, _ ->
                firestore.collection("items").document(item.id).update(hashMapOf<String, Any>("status" to "resolved"))
                    .addOnSuccessListener {
                        if (isFinishing || isDestroyed) return@addOnSuccessListener
                        Toast.makeText(this, getString(R.string.item_marked_found), Toast.LENGTH_SHORT).show()
                        loadItems()
                    }
                    .addOnFailureListener { e ->
                        if (isFinishing || isDestroyed) return@addOnFailureListener
                        Toast.makeText(this, "Error: ${e.message}", Toast.LENGTH_LONG).show()
                    }
            }
            .setNegativeButton(getString(R.string.no)) { d, _ -> d.dismiss() }
            .setCancelable(true).show()
    }
}
