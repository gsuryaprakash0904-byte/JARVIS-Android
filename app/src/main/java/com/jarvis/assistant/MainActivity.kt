
package com.jarvis.assistant

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class MainActivity : Activity() {

    private lateinit var statusText: TextView
    private lateinit var startButton: Button
    private lateinit var stopButton: Button
    private lateinit var assistant: PersonalAssistantManager

    private var isJarvisRunning = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        assistant = PersonalAssistantManager(this)

        isJarvisRunning =
            savedInstanceState?.getBoolean("jarvis_running") ?: false

        createInterface()
        updateStatus()
        requestNotificationPermission()
    }

    private fun createInterface() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(25), dp(24), dp(30))
            setBackgroundColor(Color.rgb(10, 17, 30))
        }

        val title = TextView(this).apply {
            text = "J.A.R.V.I.S"
            textSize = 32f
            setTextColor(Color.rgb(0, 210, 255))
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }

        val subtitle = TextView(this).apply {
            text = "PERSONAL AI ASSISTANT"
            textSize = 13f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
        }

        statusText = TextView(this).apply {
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(0, dp(25), 0, dp(25))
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
            isJarvisRunning = true
            updateStatus()
        }

        stopButton.setOnClickListener {
            isJarvisRunning = false
            updateStatus()
        }

        root.addView(title)
        root.addView(subtitle)
        root.addView(statusText)
        root.addView(startButton, buttonLayoutParams())

        root.addView(
            stopButton,
            buttonLayoutParams().apply {
                topMargin = dp(12)
            }
        )

        addSection(root, "PERSONAL ASSISTANT")

        addActionButton(root, "SET ALARM") {
            showAlarmPicker()
        }

        addActionButton(root, "SET TIMER") {
            showTimerDialog()
        }

        addActionButton(root, "CREATE REMINDER") {
            showReminderDialog()
        }

        addActionButton(root, "VIEW / CANCEL REMINDERS") {
            showReminders()
        }

        addSection(root, "NOTES")

        addActionButton(root, "SAVE NOTE") {
            showSaveNoteDialog()
        }

        addActionButton(root, "READ / DELETE NOTES") {
            showNotes()
        }

        val scrollView = ScrollView(this).apply {
            isFillViewport = true
            addView(root)
        }

        setContentView(scrollView)
    }

    private fun addSection(root: LinearLayout, text: String) {
        val heading = TextView(this).apply {
            this.text = text
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.rgb(0, 210, 255))
            setPadding(0, dp(28), 0, dp(12))
        }

        root.addView(heading)
    }

    private fun addActionButton(
        root: LinearLayout,
        text: String,
        action: () -> Unit
    ) {
        val button = createButton(
            text,
            Color.rgb(35, 65, 95)
        )

        button.setOnClickListener {
            action()
        }

        root.addView(
            button,
            buttonLayoutParams().apply {
                topMargin = dp(9)
            }
        )
    }

    private fun createButton(text: String, color: Int): Button {
        return Button(this).apply {
            this.text = text
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            isAllCaps = false

            background = GradientDrawable().apply {
                setColor(color)
                cornerRadius = dp(14).toFloat()
            }

            minHeight = dp(56)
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

    // ALARMS

    private fun showAlarmPicker() {
        val now = Calendar.getInstance()

        TimePickerDialog(
            this,
            { _, hour, minute ->
                val success = assistant.setAlarm(hour, minute)

                showMessage(
                    if (success) "Opening your clock app..."
                    else "No compatible clock app was found."
                )
            },
            now.get(Calendar.HOUR_OF_DAY),
            now.get(Calendar.MINUTE),
            false
        ).show()
    }

    // TIMERS

    private fun showTimerDialog() {
        val input = EditText(this).apply {
            hint = "Enter duration in seconds"
            inputType =
                android.text.InputType.TYPE_CLASS_NUMBER
        }

        AlertDialog.Builder(this)
            .setTitle("Set Timer")
            .setView(input)
            .setPositiveButton("START") { _, _ ->
                val seconds = input.text.toString().toIntOrNull()

                if (seconds == null || seconds <= 0) {
                    showMessage("Enter a valid duration.")
                } else {
                    val success = assistant.setTimer(seconds)

                    showMessage(
                        if (success) "Opening your clock app..."
                        else "No compatible clock app was found."
                    )
                }
            }
            .setNegativeButton("CANCEL", null)
            .show()
    }

    // REMINDERS

    private fun showReminderDialog() {
        val input = EditText(this).apply {
            hint = "What should JARVIS remind you about?"
        }

        AlertDialog.Builder(this)
            .setTitle("New Reminder")
            .setView(input)
            .setPositiveButton("NEXT") { _, _ ->
                val reminderTitle = input.text.toString().trim()

                if (reminderTitle.isEmpty()) {
                    showMessage("Enter a reminder.")
                } else {
                    chooseReminderDateTime(reminderTitle)
                }
            }
            .setNegativeButton("CANCEL", null)
            .show()
    }

    private fun chooseReminderDateTime(title: String) {
        val calendar = Calendar.getInstance()

        DatePickerDialog(
            this,
            { _, year, month, day ->
                calendar.set(Calendar.YEAR, year)
                calendar.set(Calendar.MONTH, month)
                calendar.set(Calendar.DAY_OF_MONTH, day)

                TimePickerDialog(
                    this,
                    { _, hour, minute ->
                        calendar.set(Calendar.HOUR_OF_DAY, hour)
                        calendar.set(Calendar.MINUTE, minute)
                        calendar.set(Calendar.SECOND, 0)
                        calendar.set(Calendar.MILLISECOND, 0)

                        val success = assistant.scheduleReminder(
                            title,
                            calendar.timeInMillis
                        )

                        showMessage(
                            if (success) "Reminder scheduled."
                            else "Could not schedule reminder. Check the selected date and time."
                        )
                    },
                    calendar.get(Calendar.HOUR_OF_DAY),
                    calendar.get(Calendar.MINUTE),
                    false
                ).show()
            },
            calendar.get(Calendar.YEAR),
            calendar.get(Calendar.MONTH),
            calendar.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    private fun showReminders() {
        val reminders = assistant.getReminders()

        if (reminders.isEmpty()) {
            showMessage("No saved reminders.")
            return
        }

        val formatter = SimpleDateFormat(
            "dd MMM yyyy, hh:mm a",
            Locale.getDefault()
        )

        val items = reminders.map {
            "${it.title}\n${formatter.format(it.time)}"
        }.toTypedArray()

        AlertDialog.Builder(this)
            .setTitle("Your Reminders")
            .setItems(items) { _, position ->
                val selected = reminders[position]

                AlertDialog.Builder(this)
                    .setTitle("Cancel Reminder?")
                    .setMessage(selected.title)
                    .setPositiveButton("CANCEL REMINDER") { _, _ ->
                        assistant.cancelReminder(selected.id)
                        showMessage("Reminder cancelled.")
                    }
                    .setNegativeButton("KEEP", null)
                    .show()
            }
            .setNegativeButton("CLOSE", null)
            .show()
    }

    // NOTES

    private fun showSaveNoteDialog() {
        val input = EditText(this).apply {
            hint = "Write your note here"
            minLines = 3
            gravity = Gravity.TOP
        }

        AlertDialog.Builder(this)
            .setTitle("Save Note")
            .setView(input)
            .setPositiveButton("SAVE") { _, _ ->
                val success = assistant.saveNote(
                    input.text.toString()
                )

                showMessage(
                    if (success) "Note saved."
                    else "Please enter a note."
                )
            }
            .setNegativeButton("CANCEL", null)
            .show()
    }

    private fun showNotes() {
        val notes = assistant.readNotes()

        if (notes.isEmpty()) {
            showMessage("No saved notes.")
            return
        }

        val items = notes.map { it.text }.toTypedArray()

        AlertDialog.Builder(this)
            .setTitle("Your Saved Notes")
            .setItems(items) { _, position ->
                val selected = notes[position]

                AlertDialog.Builder(this)
                    .setTitle("Saved Note")
                    .setMessage(selected.text)
                    .setPositiveButton("DELETE") { _, _ ->
                        assistant.deleteNote(selected.id)
                        showMessage("Note deleted.")
                    }
                    .setNegativeButton("CLOSE", null)
                    .show()
            }
            .setNegativeButton("CLOSE", null)
            .show()
    }

    // NOTIFICATION PERMISSION

    private fun requestNotificationPermission() {
        if (
            Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(
                arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                1001
            )
        }
    }

    private fun showMessage(message: String) {
        Toast.makeText(
            this,
            message,
            Toast.LENGTH_LONG
        ).show()
    }

    private fun buttonLayoutParams(): LinearLayout.LayoutParams {
        return LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            dp(56)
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
