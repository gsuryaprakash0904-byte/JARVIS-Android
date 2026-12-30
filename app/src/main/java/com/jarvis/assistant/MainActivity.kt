
package com.jarvis.assistant

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private lateinit var statusText: TextView
    private lateinit var startButton: Button
    private lateinit var stopButton: Button

    companion object {
        private const val AUDIO_PERMISSION_REQUEST = 2001
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        createInterface()
        updateStatus(false)
    }

    private fun createInterface() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(28, 30, 28, 30)
            setBackgroundColor(Color.rgb(10, 17, 30))
        }

        val title = TextView(this).apply {
            text = "J.A.R.V.I.S"
            textSize = 34f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(0, 210, 255))
        }

        val subtitle = TextView(this).apply {
            text = "PERSONAL AI ASSISTANT"
            textSize = 13f
            gravity = Gravity.CENTER
            setTextColor(Color.LTGRAY)
        }

        statusText = TextView(this).apply {
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(0, 40, 0, 35)
        }

        startButton = createButton(
            "START JARVIS",
            Color.rgb(0, 150, 110)
        )

        stopButton = createButton(
            "STOP JARVIS",
            Color.rgb(190, 55, 65)
        )

        startButton.setOnClickListener {
            checkAudioPermissionAndStart()
        }

        stopButton.setOnClickListener {
            stopJarvis()
        }

        root.addView(title)
        root.addView(subtitle)
        root.addView(statusText)

        root.addView(
            startButton,
            buttonParams()
        )

        root.addView(
            stopButton,
            buttonParams().apply {
                topMargin = 16
            }
        )

        setContentView(root)
    }

    private fun createButton(
        text: String,
        color: Int
    ): Button {
        return Button(this).apply {
            this.text = text
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            isAllCaps = false
            minHeight = 60

            background = GradientDrawable().apply {
                setColor(color)
                cornerRadius = 18f
            }

            stateListAnimator = null
        }
    }

    private fun buttonParams(): LinearLayout.LayoutParams {
        return LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            60
        )
    }

    private fun checkAudioPermissionAndStart() {
        if (
            checkSelfPermission(Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(
                arrayOf(Manifest.permission.RECORD_AUDIO),
                AUDIO_PERMISSION_REQUEST
            )
            return
        }

        startJarvis()
    }

    private fun startJarvis() {
        try {
            val intent = Intent(
                this,
                WakeWordService::class.java
            ).apply {
                action = WakeWordService.ACTION_START
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(intent)
            } else {
                startService(intent)
            }

            updateStatus(true)
            Toast.makeText(
                this,
                "JARVIS is started",
                Toast.LENGTH_SHORT
            ).show()

        } catch (e: Exception) {
            updateStatus(false)

            Toast.makeText(
                this,
                "Could not start JARVIS: ${e.message}",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun stopJarvis() {
        val intent = Intent(
            this,
            WakeWordService::class.java
        )

        stopService(intent)
        updateStatus(false)

        Toast.makeText(
            this,
            "JARVIS is stopped",
            Toast.LENGTH_SHORT
        ).show()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(
            requestCode,
            permissions,
            grantResults
        )

        if (requestCode == AUDIO_PERMISSION_REQUEST) {
            if (
                grantResults.isNotEmpty() &&
                grantResults[0] == PackageManager.PERMISSION_GRANTED
            ) {
                startJarvis()
            } else {
                Toast.makeText(
                    this,
                    "Microphone permission is required",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun updateStatus(running: Boolean) {
        if (running) {
            statusText.text = "● JARVIS IS STARTED"
            statusText.setTextColor(
                Color.rgb(0, 230, 150)
            )
            startButton.isEnabled = false
            stopButton.isEnabled = true
            startButton.alpha = 0.5f
            stopButton.alpha = 1f
        } else {
            statusText.text = "● JARVIS IS STOPPED"
            statusText.setTextColor(
                Color.rgb(255, 90, 90)
            )
            startButton.isEnabled = true
            stopButton.isEnabled = false
            startButton.alpha = 1f
            stopButton.alpha = 0.5f
        }
    }
}
