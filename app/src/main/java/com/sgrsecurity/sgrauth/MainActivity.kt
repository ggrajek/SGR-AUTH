package com.sgrsecurity.sgrauth

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONObject
import android.content.BroadcastReceiver
import android.content.Context
import android.content.IntentFilter

class MainActivity : AppCompatActivity() {

    private lateinit var challengeInput: TextView
    private lateinit var statusText: TextView

    @Volatile
    private var authoritativeChallengeId: String? = null

    @Volatile
    private var challengeCompleted = false

    private val challengeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val challengeId = intent
                ?.getStringExtra("challengeId")
                ?.trim()
                ?.uppercase()

            if (!challengeId.isNullOrEmpty()) {
                authoritativeChallengeId = challengeId
                challengeInput.text = "Session ID: $challengeId"
                statusText.text = "Login Request Ready"

                android.util.Log.d(
                    "SGR-AUTH",
                    "Live challenge updated: $challengeId"
                )
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        challengeInput = findViewById(R.id.challengeInput)
        statusText = findViewById(R.id.statusText)
        val verifyButton = findViewById<Button>(R.id.verifyButton)

        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
                android.content.pm.PackageManager.PERMISSION_GRANTED
            ) {
                requestPermissions(
                    arrayOf(android.Manifest.permission.POST_NOTIFICATIONS),
                    1001
                )
            }
        }

        com.google.firebase.messaging.FirebaseMessaging.getInstance().token
            .addOnCompleteListener { task ->
                if (task.isSuccessful) {
                    android.util.Log.d("SGR-AUTH", "FCM TOKEN: ${task.result}")
                }
            }

        statusText.text = "Checking for login request..."

        // If app was launched from an FCM notification, use that challenge.
        processChallengeIntent(intent)

        // Polling remains available only as a fallback.
        Thread {
            while (!challengeCompleted) {
                try {
                    if (authoritativeChallengeId == null) {
                        val url = URL(
                            "https://beautiful-marshmallow-26d391.netlify.app/.netlify/functions/pending-challenge?t=${System.currentTimeMillis()}"
                        )

                        val connection = url.openConnection() as HttpURLConnection
                        connection.useCaches = false
                        connection.setRequestProperty("Cache-Control", "no-cache")
                        connection.requestMethod = "GET"
                        connection.setRequestProperty("Accept", "application/json")
                        connection.connectTimeout = 5000
                        connection.readTimeout = 5000

                        val responseCode = connection.responseCode

                        if (responseCode in 200..299) {
                            val responseBody = connection.inputStream
                                .bufferedReader()
                                .use { it.readText() }

                            val json = JSONObject(responseBody)
                            val challengeId = json.optString("id", "")

                            runOnUiThread {
                                // Only use polling if FCM has not already supplied an ID.
                                if (authoritativeChallengeId == null) {
                                    if (challengeId.isNotEmpty()) {
                                        challengeInput.text = "Session ID: $challengeId"
                                        statusText.text = "Login Request Ready"
                                    } else {
                                        challengeInput.text = "Session ID: Waiting..."
                                        statusText.text = "Waiting for Login Request"
                                    }
                                }
                            }
                        }

                        connection.disconnect()
                    }

                } catch (e: Exception) {
                    runOnUiThread {
                        if (authoritativeChallengeId == null) {
                            statusText.text = "Unable to reach SGR-AUTH"
                        }
                    }
                }

                Thread.sleep(3000)
            }
        }.start()

        val executor = ContextCompat.getMainExecutor(this)

        val biometricPrompt = BiometricPrompt(
            this,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {

                override fun onAuthenticationSucceeded(
                    result: BiometricPrompt.AuthenticationResult
                ) {
                    super.onAuthenticationSucceeded(result)

                    val challengeId =
                        authoritativeChallengeId
                            ?: challengeInput.text
                                .toString()
                                .removePrefix("Session ID: ")
                                .trim()
                                .uppercase()

                    if (challengeId.isEmpty() || challengeId == "WAITING...") {
                        statusText.text = "No active login request"
                        return
                    }

                    statusText.text = "Human Verified - Approving..."

                    Thread {
                        try {
                            val url = URL(
                                "https://beautiful-marshmallow-26d391.netlify.app/.netlify/functions/approve-challenge"
                            )

                            val connection = url.openConnection() as HttpURLConnection
                            connection.requestMethod = "POST"
                            connection.setRequestProperty("Content-Type", "application/json")
                            connection.doOutput = true

                            val json =
                                """{"id":"$challengeId","decision":"approved"}"""

                            connection.outputStream.use {
                                it.write(json.toByteArray())
                            }

                            val responseCode = connection.responseCode

                            runOnUiThread {
                                if (responseCode in 200..299) {
                                    challengeCompleted = true
                                    statusText.text = "Human Verified"
                                } else {
                                    statusText.text = "Approval failed: $responseCode"
                                }
                            }

                            connection.disconnect()

                        } catch (e: Exception) {
                            runOnUiThread {
                                statusText.text = "Connection failed"
                            }
                        }
                    }.start()
                }

                override fun onAuthenticationFailed() {
                    super.onAuthenticationFailed()
                    statusText.text = "Verification Failed - Try Again"
                }

                override fun onAuthenticationError(
                    errorCode: Int,
                    errString: CharSequence
                ) {
                    super.onAuthenticationError(errorCode, errString)
                    statusText.text = "Verification cancelled - Try Again"
                }
            }
        )

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle("SGR-AUTH")
            .setSubtitle("Biometric human verification required")
            .setAllowedAuthenticators(
                androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
            )
            .setNegativeButtonText("Cancel")
            .build()

        verifyButton.setOnClickListener {
            biometricPrompt.authenticate(promptInfo)
        }
    }

    override fun onStart() {
        super.onStart()

        val filter =
            IntentFilter("com.sgrsecurity.sgrauth.NEW_CHALLENGE")

        ContextCompat.registerReceiver(
            this,
            challengeReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        loadLatestStoredChallenge()
    }

    override fun onStop() {
        super.onStop()

        try {
            unregisterReceiver(challengeReceiver)
        } catch (_: Exception) {
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        processChallengeIntent(intent)
    }

    private fun processChallengeIntent(intent: Intent?) {
        val challengeId = intent
            ?.getStringExtra("challengeId")
            ?.trim()
            ?.uppercase()

        if (!challengeId.isNullOrEmpty()) {
            authoritativeChallengeId = challengeId

            runOnUiThread {
                challengeInput.text = "Session ID: $challengeId"
                statusText.text = "Login Request Ready"
            }

            android.util.Log.d(
                "SGR-AUTH",
                "Authoritative FCM challenge received: $challengeId"
            )
        }
    }

    private fun loadLatestStoredChallenge() {
        val challengeId = getSharedPreferences("sgr_auth", MODE_PRIVATE)
            .getString("latestChallengeId", null)
            ?.trim()
            ?.uppercase()

        if (!challengeId.isNullOrEmpty() &&
            challengeId != authoritativeChallengeId) {

            authoritativeChallengeId = challengeId
            challengeCompleted = false

            challengeInput.text = "Session ID: $challengeId"
            statusText.text = "Login Request Ready"

            android.util.Log.d(
                "SGR-AUTH",
                "Latest stored challenge loaded: $challengeId"
            )
        }
    }
}