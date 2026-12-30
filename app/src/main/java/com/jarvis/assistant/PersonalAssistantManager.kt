
package com.jarvis.assistant

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.AlarmClock
import androidx.core.app.NotificationCompat
import org.json.JSONArray
import org.json.JSONObject

data class JarvisNote(
    val id: Long,
    val text: String
)

data class JarvisReminder(
    val id: Int,
    val title: String,
    val time: Long
)

class PersonalAssistantManager(private val context: Context) {

    private val prefs = context.getSharedPreferences(
        "jarvis_personal_assistant",
        Context.MODE_PRIVATE
    )

    companion object {
        private const val NOTES_KEY = "notes"
        private const val REMINDERS_KEY = "reminders"
        private const val CHANNEL_ID = "jarvis_reminders"
    }

    init {
        createNotificationChannel()
    }

    // ALARMS

    fun setAlarm(hour: Int, minute: Int) {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour)
            putExtra(AlarmClock.EXTRA_MINUTES, minute)
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        if (intent.resolveActivity(context.packageManager) != null) {
            context.startActivity(intent)
        }
    }

    // TIMERS

    fun setTimer(seconds: Int) {
        if (seconds <= 0) return

        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, seconds)
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        if (intent.resolveActivity(context.packageManager) != null) {
            context.startActivity(intent)
        }
    }

    // NOTES

    fun saveNote(text: String): Boolean {
        if (text.isBlank()) return false

        val notes = readNotes().toMutableList()

        notes.add(
            JarvisNote(
                id = System.currentTimeMillis(),
                text = text.trim()
            )
        )

        val array = JSONArray()

        notes.forEach { note ->
            val item = JSONObject()
            item.put("id", note.id)
            item.put("text", note.text)
            array.put(item)
        }

        prefs.edit().putString(NOTES_KEY, array.toString()).apply()
        return true
    }

    fun readNotes(): List<JarvisNote> {
        val result = mutableListOf<JarvisNote>()

        val json = prefs.getString(NOTES_KEY, "[]") ?: "[]"

        try {
            val array = JSONArray(json)

            for (i in 0 until array.length()) {
                val item = array.getJSONObject(i)

                result.add(
                    JarvisNote(
                        id = item.getLong("id"),
                        text = item.getString("text")
                    )
                )
            }
        } catch (_: Exception) {
            return emptyList()
        }

        return result
    }

    fun deleteNote(id: Long): Boolean {
        val notes = readNotes().filterNot { it.id == id }
        val array = JSONArray()

        notes.forEach { note ->
            val item = JSONObject()
            item.put("id", note.id)
            item.put("text", note.text)
            array.put(item)
        }

        prefs.edit().putString(NOTES_KEY, array.toString()).apply()
        return true
    }

    // REMINDERS

    fun scheduleReminder(title: String, time: Long): Boolean {
        if (title.isBlank() || time <= System.currentTimeMillis()) {
            return false
        }

        val id = (System.currentTimeMillis() % Int.MAX_VALUE).toInt()

        val reminders = getReminders().toMutableList()
        reminders.add(
            JarvisReminder(
                id = id,
                title = title.trim(),
                time = time
            )
        )

        saveReminders(reminders)

        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra("reminder_id", id)
            putExtra("reminder_title", title.trim())
        }

        val pendingIntent = PendingIntent.getBroadcast(
            context,
            id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or
                PendingIntent.FLAG_IMMUTABLE
        )

        val alarmManager =
            context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                !alarmManager.canScheduleExactAlarms()
            ) {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    time,
                    pendingIntent
                )
            } else {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    time,
                    pendingIntent
                )
            }
        } catch (_: SecurityException) {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                time,
                pendingIntent
            )
        }

        return true
    }

    fun getReminders(): List<JarvisReminder> {
        val result = mutableListOf<JarvisReminder>()
        val json = prefs.getString(REMINDERS_KEY, "[]") ?: "[]"

        try {
            val array = JSONArray(json)

            for (i in 0 until array.length()) {
                val item = array.getJSONObject(i)

                result.add(
                    JarvisReminder(
                        id = item.getInt("id"),
                        title = item.getString("title"),
                        time = item.getLong("time")
                    )
                )
            }
        } catch (_: Exception) {
            return emptyList()
        }

        return result
    }

    fun cancelReminder(id: Int): Boolean {
        val intent = Intent(context, ReminderReceiver::class.java)

        val pendingIntent = PendingIntent.getBroadcast(
            context,
            id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or
                PendingIntent.FLAG_IMMUTABLE
        )

        val alarmManager =
            context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

        alarmManager.cancel(pendingIntent)
        pendingIntent.cancel()

        saveReminders(getReminders().filterNot { it.id == id })
        return true
    }

    private fun saveReminders(reminders: List<JarvisReminder>) {
        val array = JSONArray()

        reminders.forEach { reminder ->
            val item = JSONObject()
            item.put("id", reminder.id)
            item.put("title", reminder.title)
            item.put("time", reminder.time)
            array.put(item)
        }

        prefs.edit().putString(REMINDERS_KEY, array.toString()).apply()
    }

    // RESTORE REMINDERS AFTER REBOOT

    fun restoreReminders() {
        val now = System.currentTimeMillis()

        getReminders()
            .filter { it.time > now }
            .forEach { reminder ->
                scheduleExistingReminder(reminder)
            }
    }

    private fun scheduleExistingReminder(reminder: JarvisReminder) {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra("reminder_id", reminder.id)
            putExtra("reminder_title", reminder.title)
        }

        val pendingIntent = PendingIntent.getBroadcast(
            context,
            reminder.id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or
                PendingIntent.FLAG_IMMUTABLE
        )

        val alarmManager =
            context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                !alarmManager.canScheduleExactAlarms()
            ) {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    reminder.time,
                    pendingIntent
                )
            } else {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    reminder.time,
                    pendingIntent
                )
            }
        } catch (_: SecurityException) {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                reminder.time,
                pendingIntent
            )
        }
    }

    // NOTIFICATION CHANNEL

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "JARVIS Reminders",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Personal reminders from JARVIS"
            }

            val manager = context.getSystemService(
                Context.NOTIFICATION_SERVICE
            ) as NotificationManager

            manager.createNotificationChannel(channel)
        }
    }

    // SHOW REMINDER NOTIFICATION

    fun showReminderNotification(id: Int, title: String) {
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("JARVIS Reminder")
            .setContentText(title)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()

        val manager = context.getSystemService(
            Context.NOTIFICATION_SERVICE
        ) as NotificationManager

        manager.notify(id, notification)
    }
}

// REMINDER BROADCAST RECEIVER

class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra("reminder_id", 0)
        val title = intent.getStringExtra("reminder_title")
            ?: "Your reminder"

        PersonalAssistantManager(context)
            .showReminderNotification(id, title)
    }
}

// RESTORE REMINDERS AFTER DEVICE RESTART

class JarvisBootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            PersonalAssistantManager(context).restoreReminders()
        }
    }
}
