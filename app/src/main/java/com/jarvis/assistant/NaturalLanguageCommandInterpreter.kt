
package com.jarvis.assistant

import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import org.json.JSONObject

data class JarvisInterpretedCommand(
    val action: String,
    val arguments: JSONObject = JSONObject(),
    val reply: String,
    val requiresConfirmation: Boolean = false
)

class NaturalLanguageCommandInterpreter {

    private val model by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI())
            .generativeModel("gemini-3.5-flash")
    }

    suspend fun interpret(spokenText: String): JarvisInterpretedCommand {
        val input = spokenText.trim().take(1000)
        if (input.isBlank()) return unknown()

        return try {
            val prompt = """
                Interpret this Android assistant command in English or Tamil.
                Return ONLY valid JSON.

                Allowed actions:
                set_alarm, set_timer, save_note, read_notes,
                create_reminder, open_app, web_search,
                flashlight_on, flashlight_off, get_battery,
                get_storage, conversation, unknown.

                Required JSON:
                {
                  "action": "action_name",
                  "arguments": {},
                  "reply": "short reply in user's language",
                  "requiresConfirmation": false
                }

                Rules:
                - set_alarm: hour (0-23), minute (0-59).
                - set_timer: durationSeconds (positive integer).
                - save_note: text.
                - create_reminder: title and timeText.
                - open_app: appName.
                - web_search: query.
                - Extract only information actually provided.
                - Never invent dates, times or details.
                - Never access bank, email, Gmail, Drive, private files,
                  photos or personal accounts.
                - Never perform calls, SMS, WhatsApp, payments or purchases.
                - Use unknown for unsupported or unclear requests.
                - Never claim an action has already been completed.

                User command: ${JSONObject.quote(input)}
            """.trimIndent()

            val response = model.generateContent(prompt)
            parse(response.text.orEmpty())
        } catch (_: Exception) {
            offlineInterpret(input)
        }
    }

    private fun parse(raw: String): JarvisInterpretedCommand {
        return try {
            val start = raw.indexOf('{')
            val end = raw.lastIndexOf('}')
            if (start < 0 || end <= start) return unknown()

            val json = JSONObject(raw.substring(start, end + 1))
            val action = json.optString("action", "unknown")

            val allowed = setOf(
                "set_alarm", "set_timer", "save_note",
                "read_notes", "create_reminder", "open_app",
                "web_search", "flashlight_on", "flashlight_off",
                "get_battery", "get_storage", "conversation", "unknown"
            )

            if (action !in allowed) return unknown()

            val args = json.optJSONObject("arguments") ?: JSONObject()
            val reply = json.optString(
                "reply",
                "I understood your request."
            ).take(240)

            JarvisInterpretedCommand(
                action = action,
                arguments = args,
                reply = reply,
                requiresConfirmation =
                    json.optBoolean("requiresConfirmation", false)
            )
        } catch (_: Exception) {
            unknown()
        }
    }

    private fun offlineInterpret(text: String): JarvisInterpretedCommand {
        val value = text.lowercase()
            .replace(Regex("[^\\p{L}\\p{N}\\s:]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

        if (
            value.contains("flashlight") ||
            value.contains("torch") ||
            value.contains("டார்ச்") ||
            value.contains("லைட்")
        ) {
            val off = value.contains("off") ||
                value.contains("அணை")

            return JarvisInterpretedCommand(
                action = if (off) "flashlight_off" else "flashlight_on",
                reply = if (off) "Turning off the flashlight."
                    else "Turning on the flashlight."
            )
        }

        if (value.contains("battery") || value.contains("பேட்டரி")) {
            return JarvisInterpretedCommand(
                "get_battery",
                reply = "Checking battery status."
            )
        }

        if (
            value.contains("read my notes") ||
            value.contains("show my notes") ||
            value.contains("என் குறிப்புகள்")
        ) {
            return JarvisInterpretedCommand(
                "read_notes",
                reply = "Reading your saved notes."
            )
        }

        val note = Regex("^(save|remember|note down)\\s+(.+)$")
            .find(value)

        if (note != null) {
            return JarvisInterpretedCommand(
                action = "save_note",
                arguments = JSONObject().put(
                    "text",
                    note.groupValues[2]
                ),
                reply = "Saving that note."
            )
        }

        return unknown()
    }

    private fun unknown() = JarvisInterpretedCommand(
        action = "unknown",
        reply = "Sorry, I couldn't understand that command."
    )
}
