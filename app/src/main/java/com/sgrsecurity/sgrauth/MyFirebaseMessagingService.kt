package com.sgrsecurity.sgrauth

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

class MyFirebaseMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        Log.d("SGR-AUTH", "FCM TOKEN: $token")
    }

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        super.onMessageReceived(remoteMessage)

        Log.d("SGR-AUTH", "Push received")

        val challengeId = remoteMessage.data["challengeId"]
            ?.trim()
            ?.uppercase()

        if (challengeId.isNullOrEmpty()) {
            Log.d("SGR-AUTH", "Push received without challengeId")
            return
        }

        Log.d("SGR-AUTH", "FCM challenge received: $challengeId")

        getSharedPreferences("sgr_auth", MODE_PRIVATE)
            .edit()
            .putString("latestChallengeId", challengeId)
            .apply()

        // Tell any currently-running MainActivity about the new challenge.
        val broadcastIntent = Intent("com.sgrsecurity.sgrauth.NEW_CHALLENGE").apply {
            setPackage(packageName)
            putExtra("challengeId", challengeId)
        }
        sendBroadcast(broadcastIntent)

        // Also keep the notification path for when the app is not open.
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("challengeId", challengeId)
        }

        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val channelId = "sgr_auth_verification_v2"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "SGR-AUTH Verification",
                NotificationManager.IMPORTANCE_HIGH
            )

            val notificationManager =
                getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            notificationManager.createNotificationChannel(channel)
        }

        val notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("SGR-AUTH Human Verification")
            .setContentText("Authentication request waiting for approval")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        val notificationManager =
            getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        notificationManager.notify(1001, notification)
    }
}