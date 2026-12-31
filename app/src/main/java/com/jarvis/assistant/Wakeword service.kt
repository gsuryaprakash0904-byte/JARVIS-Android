
package com.jarvis.assistant

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.openwakeword.OpenWakeWord
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class WakeWordService : Service(), TextToSpeech.OnInitListener {

    companion object {
        const val ACTION_START = "com.jarvis.assistant.START"
        const val ACTION_STOP = "com.jarvis.assistant.STOP"

        private const val CHANNEL_ID = "jarvis_voice_channel"
        private const val NOTIFICATION_ID = 1001
        private const val TAG = "JARVIS"
        private const val WAKE_RETRY_DELAY = 3000L
        private const val SPEECH_RETRY_DELAY = 700L
    }

    private val handler = Handler(Looper.getMainLooper())
    private val serviceScope =
    CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

private val commandInterpreter =
    NaturalLanguageCommandInterpreter()

private lateinit var personalAssistant: PersonalAssistantManager

    private var wakeWord: OpenWakeWord? = null
    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null

    private var ttsReady = false
    private var isAwake = false
    private var isStopped = false
    private var forceStandardRecognizer = false
    private var isSpeaking = false

    private val wakeWordRetryRunnable = Runnable {
        startWakeWordDetection()
    }

    private val speechRetryRunnable = Runnable {
        startCommandListening()
    }

    override fun onCreate() {
    super.onCreate()
    createNotificationChannel()
    personalAssistant = PersonalAssistantManager(this)
    tts = TextToSpeech(this, this)
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int
    ): Int {

        if (intent?.action == ACTION_STOP) {
            stopEverything()
            return START_NOT_STICKY
        }

        startForeground(
            NOTIFICATION_ID,
            createNotification()
        )

        if (isStopped) {
            isStopped = false
            isAwake = false
        }

        startWakeWordDetection()

        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            ttsReady = true
            tts?.language = Locale.US
            tts?.setSpeechRate(0.92f)
            tts?.setPitch(0.90f)
        } else {
            Log.e(TAG, "Text-to-speech initialization failed")
        }
    }

    private fun startWakeWordDetection() {
        if (isStopped || isAwake || wakeWord != null) return

        handler.removeCallbacks(wakeWordRetryRunnable)

        try {
            val detector = OpenWakeWord.Builder(this)
                .setModel(OpenWakeWord.BuiltInModel.HEY_JARVIS)
                .setThreshold(0.35f)
                .build()

            wakeWord = detector

            detector.start(
                onStopped = {
                    if (
                        wakeWord === detector &&
                        !isStopped &&
                        !isAwake
                    ) {
                        Log.w(
                            TAG,
                            "Wake-word engine stopped unexpectedly. Scheduling recovery."
                        )

                        wakeWord = null

                        try {
                            detector.release()
                        } catch (e: Exception) {
                            Log.e(
                                TAG,
                                "Failed to release stopped wake-word engine",
                                e
                            )
                        }

                        scheduleWakeWordRetry()
                    }
                }
            ) {
                if (
                    wakeWord === detector &&
                    !isStopped &&
                    !isAwake
                ) {
                    onWakeWordDetected()
                }
            }

            Log.d(TAG, "Waiting for Hey JARVIS")

        } catch (e: Exception) {
            Log.e(TAG, "Wake-word startup failed", e)

            wakeWord = null
            scheduleWakeWordRetry()
        }
    }

    private fun scheduleWakeWordRetry() {
        if (isStopped || isAwake) return

        handler.removeCallbacks(wakeWordRetryRunnable)
        handler.postDelayed(
            wakeWordRetryRunnable,
            WAKE_RETRY_DELAY
        )
    }

    private fun onWakeWordDetected() {
        if (isStopped || isAwake) return

        isAwake = true

        handler.removeCallbacks(wakeWordRetryRunnable)
        stopWakeWordDetection()

        Log.d(TAG, "Hey JARVIS detected")

        speakThen(
            "How can I help you?",
            { startCommandListening() }
        )
    }

    private fun stopWakeWordDetection() {
        handler.removeCallbacks(wakeWordRetryRunnable)

        val detector = wakeWord
        wakeWord = null

        try {
            detector?.stop()
            detector?.release()
        } catch (e: Exception) {
            Log.e(TAG, "Wake-word cleanup error", e)
        }
    }

    private fun startCommandListening() {
        if (isStopped || !isAwake || isSpeaking) return

        handler.removeCallbacks(speechRetryRunnable)

        try {
            destroySpeechRecognizer()

            speechRecognizer = when {
                Build.VERSION.SDK_INT >= 31 &&
                    !forceStandardRecognizer &&
                    SpeechRecognizer.isOnDeviceRecognitionAvailable(this) -> {
                    SpeechRecognizer.createOnDeviceSpeechRecognizer(this)
                }

                else -> {
                    SpeechRecognizer.createSpeechRecognizer(this)
                }
            }

            speechRecognizer?.setRecognitionListener(
                createRecognitionListener()
            )

            val speechIntent = Intent(
                RecognizerIntent.ACTION_RECOGNIZE_SPEECH
            ).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                )
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE,
                    Locale.US.toLanguageTag()
                )
                putExtra(
                    RecognizerIntent.EXTRA_PARTIAL_RESULTS,
                    false
                )
                putExtra(
                    RecognizerIntent.EXTRA_PREFER_OFFLINE,
                    !forceStandardRecognizer
                )
            }

            speechRecognizer?.startListening(speechIntent)

            Log.d(TAG, "Listening for a command")

        } catch (e: Exception) {
            Log.e(TAG, "Speech recognition startup failed", e)
            scheduleListeningRetry()
        }
    }

    private fun createRecognitionListener(): RecognitionListener {
        return object : RecognitionListener {

            override fun onReadyForSpeech(params: android.os.Bundle?) {}

            override fun onBeginningOfSpeech() {}

            override fun onRmsChanged(rmsdB: Float) {}

            override fun onBufferReceived(buffer: ByteArray?) {}

            override fun onEndOfSpeech() {}

            override fun onError(error: Int) {
                Log.w(TAG, "Speech recognition error: $error")

                destroySpeechRecognizer()

                if (
                    !forceStandardRecognizer &&
                    (error == 12 || error == 13 || error == 14)
                ) {
                    forceStandardRecognizer = true
                }

                scheduleListeningRetry()
            }

            override fun onResults(results: android.os.Bundle?) {
                val command = results
                    ?.getStringArrayList(
                        SpeechRecognizer.RESULTS_RECOGNITION
                    )
                    ?.firstOrNull()
                    ?.trim()
                    .orEmpty()

                destroySpeechRecognizer()

                if (command.isBlank()) {
                    scheduleListeningRetry()
                } else {
                    handleRecognizedCommand(command)
                }
            }

            override fun onPartialResults(
                partialResults: android.os.Bundle?
            ) {}

            override fun onEvent(
                eventType: Int,
                params: android.os.Bundle?
            ) {}
        }
    }

    private fun handleRecognizedCommand(command: String) {
    if (isStopped || !isAwake) return

    Log.d(TAG, "Recognized: $command")

    val normalized = command
        .lowercase(Locale.ROOT)
        .replace(Regex("[^a-z0-9 ]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()

    if (
        normalized.contains("jarvis sleep") ||
        normalized == "sleep jarvis"
    ) {
        isAwake = false
        forceStandardRecognizer = false

        speakThen("Going to sleep.") {
            startWakeWordDetection()
        }
        return
    }

    serviceScope.launch {
        try {
            val result = commandInterpreter.interpret(command)

            if (isStopped || !isAwake) return@launch

            val reply = when (result.action) {
                "set_alarm" -> {
                    val hour = result.arguments.optInt("hour", -1)
                    val minute = result.arguments.optInt("minute", -1)

                    if (hour in 0..23 && minute in 0..59 &&
                        personalAssistant.setAlarm(hour, minute)
                    ) "Opening the clock to set your alarm."
                    else "I couldn't set that alarm."
                }

                "set_timer" -> {
                    val seconds = result.arguments.optInt("durationSeconds", 0)

                    if (seconds > 0 && personalAssistant.setTimer(seconds))
                        "Opening the clock to set your timer."
                    else "I couldn't set that timer."
                }

                "save_note" -> {
                    if (personalAssistant.saveNote(
                            result.arguments.optString("text", "")
                        )
                    ) "Your note has been saved."
                    else "I couldn't save that note."
                }

                "read_notes" -> {
                    val notes = personalAssistant.readNotes()
                    if (notes.isEmpty()) "You don't have any saved notes."
                    else "Your saved notes are: " +
                        notes.take(5).joinToString(". ") { it.text }
                }

                "conversation" -> result.reply
                else -> result.reply
            }

            speakThen(reply) {
                startCommandListening()
            }

        } catch (e: Exception) {
            Log.e(TAG, "Command interpretation failed", e)
            speakThen("Sorry, I couldn't process that command.") {
                startCommandListening()
            }
        }
    }
    }

    private fun speakThen(
        message: String,
        afterSpeech: () -> Unit
    ) {
        if (isStopped) return

        if (!ttsReady || tts == null) {
            handler.postDelayed(
                { if (!isStopped) afterSpeech() },
                1000
            )
            return
        }

        isSpeaking = true

        val utteranceId = "JARVIS_${System.currentTimeMillis()}"

        tts?.setOnUtteranceProgressListener(
            object : UtteranceProgressListener() {

                override fun onStart(id: String?) {}

                override fun onDone(id: String?) {
                    handler.post {
                        isSpeaking = false
                        if (!isStopped) afterSpeech()
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(id: String?) {
                    handler.post {
                        isSpeaking = false
                        if (!isStopped) afterSpeech()
                    }
                }

                override fun onError(
                    id: String?,
                    errorCode: Int
                ) {
                    handler.post {
                        isSpeaking = false
                        if (!isStopped) afterSpeech()
                    }
                }
            }
        )

        val result = tts?.speak(
            message,
            TextToSpeech.QUEUE_FLUSH,
            null,
            utteranceId
        )

        if (result == TextToSpeech.ERROR) {
            isSpeaking = false
            handler.postDelayed(
                { if (!isStopped) afterSpeech() },
                500
            )
        }
    }

    private fun scheduleListeningRetry() {
        if (isStopped || !isAwake) return

        handler.removeCallbacks(speechRetryRunnable)
        handler.postDelayed(
            speechRetryRunnable,
            SPEECH_RETRY_DELAY
        )
    }

    private fun destroySpeechRecognizer() {
        val oldRecognizer = speechRecognizer
        speechRecognizer = null

        try {
            oldRecognizer?.cancel()
            oldRecognizer?.destroy()
        } catch (e: Exception) {
            Log.e(TAG, "Speech recognizer cleanup error", e)
        }
    }

    private fun stopEverything() {
        isStopped = true
        isAwake = false
        serviceScope.cancel()

        handler.removeCallbacksAndMessages(null)

        destroySpeechRecognizer()
        stopWakeWordDetection()

        try {
            tts?.stop()
            tts?.shutdown()
        } catch (e: Exception) {
            Log.e(TAG, "TTS cleanup error", e)
        }

        tts = null
        ttsReady = false
        isSpeaking = false

        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        stopEverything()
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "JARVIS Voice Assistant",
                NotificationManager.IMPORTANCE_LOW
            )

            getSystemService(NotificationManager::class.java)
                .createNotificationChannel(channel)
        }
    }

    private fun createNotification(): Notification {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
                .setContentTitle("JARVIS is running")
                .setContentText("Voice assistant is active")
                .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setOngoing(true)
                .build()
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
                .setContentTitle("JARVIS is running")
                .setContentText("Voice assistant is active")
                .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setOngoing(true)
                .build()
        }
    }
}
