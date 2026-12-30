
package com.jarvis.assistant

import android.provider.AlarmClock
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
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

class PersonalAssistantManager(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(
        "jarvis_personal_assistant",
        Context.MODE_PRIVATE
    )

    private val alarmManager =
        appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    companion object {
        private const val NOTES_KEY = "saved_notes"
        private const val REMINDERS_KEY = "saved_reminders"
        const val CHANNEL_ID = "jarvis_reminders"
    }

    init {
        createNotificationChannel()
    }

    // ALARMS
    fun setAlarm(hour: Int, minute: Int): Boolean {
    val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
        putExtra(AlarmClock.EXTRA_HOUR, hour)
        putExtra(AlarmClock.EXTRA_MINUTES, minute)
        putExtra(AlarmClock.EXTRA_MESSAGE, "JARVIS Alarm")
        putExtra(AlarmClock.EXTRA_SKIP_UI, false)
    }

    return launchSystemClock(intent)
}

    // TIMERS
    fun setTimer(seconds: Int): Boolean {
    if (seconds <= 0) return false

    val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
        putExtra(AlarmClock.EXTRA_LENGTH, seconds)
        putExtra(AlarmClock.EXTRA_MESSAGE, "JARVIS Timer")
        putExtra(AlarmClock.EXTRA_SKIP_UI, false)
    }

    return launchSystemClock(intent)
}

    private fun launchSystemClock(intent: Intent): Boolean {
        return try {
            if (intent.resolveActivity(appContext.packageManager) == null) {
                false
            } else {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                appContext.startActivity(intent)
                true
            }
        } catch (_: Exception) {
            false
        }
    }

    // SAVE NOTES
    fun saveNote(text: String): Boolean {
        val cleanText = text.trim()
        if (cleanText.isEmpty()) return false

        val notes = readNotes().toMutableList()
        notes.add(
            JarvisNote(
                id = System.currentTimeMillis(),
                text = cleanText
            )
        )

        val array = JSONArray()

        notes.forEach {
            array.put(
                JSONObject().apply {
                    put("id", it.id)
                    put("text", it.text)
                }
            )
        }

        prefs.edit().putString(NOTES_KEY, array.toString()).apply()
        return true
    }

    // READ NOTES
    fun readNotes(): List<JarvisNote> {
        val result = mutableListOf<JarvisNote>()

        return try {
            val array = JSONArray(
                prefs.getString(NOTES_KEY, "[]")
            )

            for (i in 0 until array.length()) {
                val item = array.getJSONObject(i)

                result.add(
                    JarvisNote(
                        item.getLong("id"),
                        item.getString("text")
                    )
                )
            }

            result
        } catch (_: Exception) {
            emptyList()
        }
    }

    // DELETE NOTE
    fun deleteNote(id: Long): Boolean {
        val notes = readNotes().filterNot { it.id == id }
        val array = JSONArray()

        notes.forEach {
            array.put(
                JSONObject().apply {
                    put("id", it.id)
                    put("text", it.text)
                }
            )
        }

        prefs.edit().putString(NOTES_KEY, array.toString()).apply()
        return true
    }

    // SCHEDULE REMINDER
    fun scheduleReminder(title: String, triggerAtMillis: Long): Boolean {
        if (title.isBlank() || triggerAtMillis <= System.currentTimeMillis()) {
            return false
        }

        val reminder = JarvisReminder(
            id = (System.currentTimeMillis() % Int.MAX_VALUE).toInt(),
            title = title.trim(),
            time = triggerAtMillis
        )

        return try {
            saveReminder(reminder)

            val intent = Intent(appContext, ReminderReceiver::class.java).apply {
                putExtra("reminder_id", reminder.id)
                putExtra("reminder_title", reminder.title)
            }

            val pendingIntent = PendingIntent.getBroadcast(
                appContext,
                reminder.id,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                alarmManager.canScheduleExactAlarms()
            ) {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
            } else {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
            }

            true
        } catch (_: Exception) {
            false
        }
    }

    // LIST REMINDERS
    fun getReminders(): List<JarvisReminder> {
        val result = mutableListOf<JarvisReminder>()

        return try {
            val array = JSONArray(
                prefs.getString(REMINDERS_KEY, "[]")
            )

            for (i in 0 until array.length()) {
                val item = array.getJSONObject(i)

                result.add(
                    JarvisReminder(
                        item.getInt("id"),
                        item.getString("title"),
                        item.getLong("time")
                    )
                )
            }

            result
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveReminder(reminder: JarvisReminder) {
        val reminders = getReminders().toMutableList()
        reminders.removeAll { it.id == reminder.id }
        reminders.add(reminder)

        val array = JSONArray()

        reminders.forEach {
            array.put(
                JSONObject().apply {
                    put("id", it.id)
                    put("title", it.title)
                    put("time", it.time)
                }
            )
        }

        prefs.edit().putString(REMINDERS_KEY, array.toString()).apply()
    }

    // CANCEL REMINDER
    fun cancelReminder(id: Int): Boolean {
        val intent = Intent(appContext, ReminderReceiver::class.java)

        val pendingIntent = PendingIntent.getBroadcast(
            appContext,
            id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        alarmManager.cancel(pendingIntent)
        pendingIntent.cancel()

        val remaining = getReminders().filterNot { it.id == id }
        val array = JSONArray()

        remaining.forEach {
            array.put(
                JSONObject().apply {
                    put("id", it.id)
                    put("title", it.title)
                    put("time", it.time)
                }
            )
        }

        prefs.edit().putString(REMINDERS_KEY, array.toString()).apply()
        return true
    }

    // RESTORE REMINDERS AFTER PHONE RESTART
    fun restoreReminders() {
        getReminders().forEach { reminder ->
            if (reminder.time > System.currentTimeMillis()) {
                val intent = Intent(
                    appContext,
                    ReminderReceiver::class.java
                ).apply {
                    putExtra("reminder_id", reminder.id)
                    putExtra("reminder_title", reminder.title)
                }

                val pendingIntent = PendingIntent.getBroadcast(
                    appContext,
                    reminder.id,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or
                        PendingIntent.FLAG_IMMUTABLE
                )

                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                        alarmManager.canScheduleExactAlarms()
                    ) {
                        alarmManager.setExactAndAllowWhileIdle(
                            AlarmManager.RTC_WAKEUP,
                            reminder.time,
                            pendingIntent
                        )
                    } else {
                        alarmManager.setAndAllowWhileIdle(
                            AlarmManager.RTC_WAKEUP,
                            reminder.time,
                            pendingIntent
                        )
                    }
                } catch (_: Exception) {
                    // Keep the reminder saved if scheduling is unavailable.
                }
            }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "JARVIS Reminders",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Scheduled reminders from JARVIS"
            }

            val manager = appContext.getSystemService(
                Context.NOTIFICATION_SERVICE
            ) as NotificationManager

            manager.createNotificationChannel(channel)
        }
    }
}

class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra("reminder_id", 0)
        val title = intent.getStringExtra("reminder_title") ?: "JARVIS Reminder"

        val manager = context.getSystemService(
            Context.NOTIFICATION_SERVICE
        ) as NotificationManager

        val notification = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            android.app.Notification.Builder(context, PersonalAssistantManager.CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            android.app.Notification.Builder(context)
        }.apply {
            setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            setContentTitle("JARVIS Reminder")
            setContentText(title)
            setAutoCancel(true)
            setPriority(android.app.Notification.PRIORITY_HIGH)
        }.build()

        manager.notify(id, notification)
    }
}

class JarvisBootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            PersonalAssistantManager(context).restoreReminders()
        }
    }
}
