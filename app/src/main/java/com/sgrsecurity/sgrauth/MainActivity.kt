package com.sgrsecurity.sgrauth

import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONObject

class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val verifyButton = findViewById<Button>(R.id.verifyButton)
        val statusText = findViewById<TextView>(R.id.statusText)
        val challengeInput = findViewById<TextView>(R.id.challengeInput)

        statusText.text = "Checking for login request..."

        Thread {
            while (true) {
            try {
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
                        if (challengeId.isNotEmpty()) {
                            challengeInput.text = "Session ID: $challengeId"
                            statusText.text = "Login Request Ready"
                                                    } else {
                            challengeInput.text= "Session ID: Waiting..."
                            statusText.text = "Waiting for Login Request"
                        }
                    }
                } else {
                    runOnUiThread {
                        statusText.text = "Unable to check for request"
                    }
                }

                connection.disconnect()

            } catch (e: Exception) {
                runOnUiThread {
                    statusText.text = "Unable to reach SGR-AUTH"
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
                    val challengeId = challengeInput.text
                        .toString()
                        .removePrefix("Session ID: ")
                        .trim()
                        .uppercase()

                    if (challengeId.isEmpty()) {
                        statusText.text = "Enter Challenge ID"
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
                    statusText.text = "Biometric not recognized"
                }

                override fun onAuthenticationError(
                    errorCode: Int,
                    errString: CharSequence
                ) {
                    super.onAuthenticationError(errorCode, errString)
                    statusText.text = "Verification cancelled"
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
}