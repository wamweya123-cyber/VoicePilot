package com.voicepilot.app.service

class VoiceCommandParser {

    fun parse(text: String): ParsedVoiceCommand {
        val normalizedText = text.trim().lowercase()

        if (normalizedText.isEmpty()) {
            return ParsedVoiceCommand(
                originalText = text,
                command = "unknown",
                confidence = 0f
            )
        }

        val command = when {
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

            normalizedText.startsWith("open ") -> "open"
            normalizedText.startsWith("launch ") -> "open"
            normalizedText.startsWith("start ") -> "open"

            normalizedText.startsWith("close ") -> "close"
            normalizedText.startsWith("stop ") -> "close"

            normalizedText.startsWith("go back") -> "back"
            normalizedText == "back" -> "back"

            normalizedText.startsWith("go home") -> "home"
            normalizedText == "home" -> "home"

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

        val arguments = extractArguments(normalizedText, command)

        return ParsedVoiceCommand(
            originalText = text,
            command = command,
            arguments = arguments,
            confidence = if (command == "unknown") 0.5f else 1.0f
        )
    }

    private fun extractArguments(text: String, command: String): List<String> {
        return when (command) {
            "open" -> text
                .removePrefix("open ")
                .removePrefix("launch ")
                .removePrefix("start ")
                .trim()
                .split(" ")
                .filter { it.isNotBlank() }

            "close" -> text
                .removePrefix("close ")
                .removePrefix("stop ")
                .trim()
                .split(" ")
                .filter { it.isNotBlank() }

            "contact_call" -> text.removePrefix("call ").trim()
                .split(Regex("\\s+"))
                .filter { it.isNotBlank() }

            else -> emptyList()
        }
    }
}
