package com.campus.lostandfound.services

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.campus.lostandfound.R
import com.campus.lostandfound.activities.ItemListActivity
import com.campus.lostandfound.utils.PrefsManager
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

/**
 * Firebase Cloud Messaging service for receiving push notifications.
 * Handles match notifications when AI finds potential matches for lost items.
 */
class FCMService : FirebaseMessagingService() {

    companion object {
        const val CHANNEL_ID = "match_notifications"
        const val CHANNEL_NAME = "Match Notifications"
        private var notificationId = 0
    }

    /**
     * Called when a new FCM token is generated.
     * Saves token to SharedPreferences and updates Firestore user record.
     */
    override fun onNewToken(token: String) {
        super.onNewToken(token)
        val prefs = PrefsManager(this)
        prefs.saveFcmToken(token)

        // Update token in Firestore users collection
        val email = prefs.getUserEmail()
        if (email.isNotEmpty()) {
            FirebaseFirestore.getInstance()
                .collection("users")
                .whereEqualTo("email", email)
                .get()
                .addOnSuccessListener { docs ->
                    for (doc in docs) {
                        doc.reference.update("fcmToken", token)
                    }
                }
        }
    }

    /**
     * Called when a push notification is received.
     * Creates a notification with the match details.
     */
    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)

        createNotificationChannel()

        val title = message.notification?.title ?: "Match Found!"
        val body = message.notification?.body ?: "A possible match was found for your item."
        val type = message.data["type"] ?: "match"

        // Build intent for when user taps the notification
        val intent = Intent(this, ItemListActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("fromNotification", true)
            putExtra("notificationType", type)
            message.data["lostItemId"]?.let { putExtra("lostItemId", it) }
            message.data["foundItemId"]?.let { putExtra("foundItemId", it) }
        }

        val pendingIntent = PendingIntent.getActivity(
            this, notificationId, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_app_logo)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        val notificationManager =
            getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(notificationId++, notification)
    }

    /**
     * Create notification channel for Android 8.0+
     */
    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Notifications when AI finds potential matches for your lost items"
                enableLights(true)
                enableVibration(true)
            }

            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }
}
