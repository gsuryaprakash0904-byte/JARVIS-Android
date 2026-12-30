
package com.jarvis.assistant

import android.app.Activity
import android.os.Bundle
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {

    private lateinit var statusText: TextView
    private lateinit var startButton: Button
    private lateinit var stopButton: Button

    private var isJarvisRunning = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        isJarvisRunning =
            savedInstanceState?.getBoolean("jarvis_running") ?: false

        createInterface()
        updateStatus()
    }

    private fun createInterface() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(28), dp(32), dp(28), dp(32))
            setBackgroundColor(Color.rgb(10, 17, 30))
        }

        val title = TextView(this).apply {
            text = "J.A.R.V.I.S"
            textSize = 34f
            setTextColor(Color.rgb(0, 210, 255))
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            gravity = Gravity.CENTER
        }

        val subtitle = TextView(this).apply {
            text = "PERSONAL AI ASSISTANT"
            textSize = 13f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
        }

        statusText = TextView(this).apply {
            textSize = 19f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(0, dp(45), 0, dp(35))
        }

        startButton = createButton(
            text = "START JARVIS",
            color = Color.rgb(0, 150, 110)
        )

        stopButton = createButton(
            text = "STOP JARVIS",
            color = Color.rgb(190, 55, 65)
        )

        startButton.setOnClickListener {
            isJarvisRunning = true
            updateStatus()
        }

        stopButton.setOnClickListener {
            isJarvisRunning = false
            updateStatus()
        }

        root.addView(
            title,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )

        root.addView(
            subtitle,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )

        root.addView(
            statusText,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )

        root.addView(
            startButton,
            buttonLayoutParams()
        )

        root.addView(
            stopButton,
            buttonLayoutParams().apply {
                topMargin = dp(18)
            }
        )

        setContentView(root)
    }

    private fun createButton(text: String, color: Int): Button {
        return Button(this).apply {
            this.text = text
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            isAllCaps = false

            background = GradientDrawable().apply {
                setColor(color)
                cornerRadius = dp(14).toFloat()
            }

            minHeight = dp(58)
            stateListAnimator = null
        }
    }

    private fun updateStatus() {
        if (isJarvisRunning) {
            statusText.text = "● JARVIS IS STARTED"
            statusText.setTextColor(Color.rgb(0, 230, 150))
            startButton.isEnabled = false
            stopButton.isEnabled = true
            startButton.alpha = 0.5f
            stopButton.alpha = 1f
        } else {
            statusText.text = "● JARVIS IS STOPPED"
            statusText.setTextColor(Color.rgb(255, 90, 90))
            startButton.isEnabled = true
            stopButton.isEnabled = false
            startButton.alpha = 1f
            stopButton.alpha = 0.5f
        }
    }

    private fun buttonLayoutParams(): LinearLayout.LayoutParams {
        return LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            dp(58)
        )
    }

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density).toInt()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("jarvis_running", isJarvisRunning)
        super.onSaveInstanceState(outState)
    }
}
