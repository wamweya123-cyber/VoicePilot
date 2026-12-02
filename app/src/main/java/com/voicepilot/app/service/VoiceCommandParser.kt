package com.voicepilot.app.service

class VoiceCommandParser {

    fun parse(text: String): ParsedVoiceCommand {
        val normalizedText = text.trim().lowercase()

        if (normalizedText.isEmpty()) {
            return ParsedVoiceCommand(originalText = text, command = "unknown", confidence = 0f)
        }

        val command = when {
            normalizedText == "help" || normalizedText == "what can you do" ||
                normalizedText == "show commands" || normalizedText == "what commands do you understand" -> "help"
            normalizedText == "repeat" || normalizedText == "repeat that" ||
                normalizedText == "say that again" -> "repeat"
            normalizedText == "confirm message" || normalizedText == "send message now" -> "confirm_message"
            normalizedText == "cancel message" -> "cancel_message"
            normalizedText == "confirm email" -> "confirm_email"
            normalizedText == "cancel email" -> "cancel_email"
            isEmailCommand(text) -> "email_compose"
            isMessageCommand(text) -> "message_compose"

            normalizedText == "play" ||
                normalizedText.startsWith("play music") ||
                normalizedText.startsWith("resume music") ||
                normalizedText == "resume" ||
                normalizedText == "continue music" -> "media_play"

            normalizedText == "pause" ||
                normalizedText.startsWith("pause music") ||
                normalizedText == "pause playback" -> "media_pause"

            normalizedText == "next" ||
                normalizedText.contains("next song") ||
                normalizedText.contains("next track") ||
                normalizedText.contains("skip song") ||
                normalizedText.contains("skip track") -> "media_next"

            normalizedText == "previous" ||
                normalizedText == "previous song" ||
                normalizedText == "previous track" ||
                normalizedText.contains("go back song") ||
                normalizedText.contains("go back track") -> "media_previous"

            normalizedText == "stop music" ||
                normalizedText == "stop the music" ||
                normalizedText == "stop playback" ||
                normalizedText == "stop playing" -> "media_stop"

            normalizedText == "confirm" || normalizedText == "confirm call" -> "confirm_call"
            normalizedText == "cancel" || normalizedText == "cancel call" -> "cancel_call"
            normalizedText.startsWith("call ") -> "contact_call"

            normalizedText.startsWith("open ") ||
                normalizedText.startsWith("launch ") ||
                normalizedText.startsWith("start ") -> "open"

            normalizedText.startsWith("close ") || normalizedText.startsWith("stop ") -> "close"
            normalizedText.startsWith("go back") || normalizedText == "back" -> "back"
            normalizedText.startsWith("go home") || normalizedText == "home" -> "home"

            normalizedText.contains("volume up") ||
                normalizedText.contains("increase volume") -> "volume_up"

            normalizedText.contains("volume down") ||
                normalizedText.contains("decrease volume") -> "volume_down"

            normalizedText == "mute" ||
                normalizedText == "mute music" ||
                normalizedText == "mute media" -> "mute"

            normalizedText.contains("take screenshot") ||
                normalizedText.contains("take a screenshot") -> "screenshot"

            else -> "unknown"
        }

        return ParsedVoiceCommand(
            originalText = text,
            command = command,
            arguments = extractArguments(text, command),
            confidence = if (command == "unknown") 0.5f else 1.0f
        )
    }

    private fun isEmailCommand(text: String): Boolean =
        Regex("^email\\s+to\\s+[^\\s]+@[^\\s]+\\s+(?:subject\\s+(.+?)\\s+)?saying\\s+.+$", RegexOption.IGNORE_CASE)
            .matches(text.trim())

    private fun isMessageCommand(text: String): Boolean {
        val patterns = listOf(
            Regex("^(?:send\\s+)?whatsapp(?:\\s+message)?\\s+to\\s+.+?\\s+(?:saying|with message)\\s+.+$", RegexOption.IGNORE_CASE),
            Regex("^(?:send\\s+)?(?:sms|text)(?:\\s+message)?\\s+to\\s+.+?\\s+(?:saying|with message)\\s+.+$", RegexOption.IGNORE_CASE)
        )
        return patterns.any { it.matches(text.trim()) }
    }

    private fun extractArguments(text: String, command: String): List<String> {
        val raw = text.trim()
        return when (command) {
            "open" -> raw.replaceFirst(Regex("^(open|launch|start)\\s+", RegexOption.IGNORE_CASE), "")
                .trim().split(Regex("\\s+")).filter { it.isNotBlank() }

            "close" -> raw.replaceFirst(Regex("^(close|stop)\\s+", RegexOption.IGNORE_CASE), "")
                .trim().split(Regex("\\s+")).filter { it.isNotBlank() }

            "contact_call" -> raw.replaceFirst(Regex("^call\\s+", RegexOption.IGNORE_CASE), "")
                .trim().split(Regex("\\s+")).filter { it.isNotBlank() }

            "email_compose" -> {
                val match = Regex(
                    "^email\\s+to\\s+([^\\s]+@[^\\s]+)(?:\\s+subject\\s+(.+?))?\\s+saying\\s+(.+)$",
                    RegexOption.IGNORE_CASE
                ).find(raw) ?: return emptyList()
                listOf(match.groupValues[1].trim(), match.groupValues[2].trim(), match.groupValues[3].trim())
            }

            "message_compose" -> {
                val match = Regex(
                    "^(?:send\\s+)?(whatsapp|sms|text)(?:\\s+message)?\\s+to\\s+(.+?)\\s+(?:saying|with message)\\s+(.+)$",
                    RegexOption.IGNORE_CASE
                ).find(raw) ?: return emptyList()
                val channel = if (match.groupValues[1].equals("whatsapp", true)) "whatsapp" else "sms"
                listOf(channel, match.groupValues[2].trim(), match.groupValues[3].trim())
            }

            else -> emptyList()
        }
    }
}