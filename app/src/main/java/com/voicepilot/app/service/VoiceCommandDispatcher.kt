package com.voicepilot.app.service

class VoiceCommandDispatcher(
    private val executionEngine: VoiceExecutionEngine
) {

    fun dispatch(command: ParsedVoiceCommand): String {
        return when (command.command) {
            "open" -> {
                val targetApp = command.arguments.joinToString(" ")
                if (targetApp.isBlank()) "Please tell me which app to open."
                else executionEngine.executeSystemAction("OPEN_APP", targetApp, "")
            }

            "contact_call" -> executionEngine.handleContactCommand("call", command.arguments)
            "confirm_call" -> executionEngine.handleContactCommand("confirm", emptyList())
            "cancel_call" -> executionEngine.handleContactCommand("cancel", emptyList())

            "message_compose" -> executionEngine.handleMessageCommand("prepare", command.arguments)
            "confirm_message" -> executionEngine.handleMessageCommand("confirm", emptyList())
            "cancel_message" -> executionEngine.handleMessageCommand("cancel", emptyList())
            "email_compose" -> executionEngine.handleEmailCommand("prepare", command.arguments)
            "confirm_email" -> executionEngine.handleEmailCommand("confirm", emptyList())
            "cancel_email" -> executionEngine.handleEmailCommand("cancel", emptyList())

            "media_play" -> media("play")
            "media_pause" -> media("pause")
            "media_next" -> media("next")
            "media_previous" -> media("previous")
            "media_stop" -> media("stop")
            "back" -> executionEngine.executeSystemAction("SYSTEM_NAVIGATION", "", "back")
            "home" -> executionEngine.executeSystemAction("SYSTEM_NAVIGATION", "", "home")
            "volume_up" -> media("volume_up")
            "volume_down" -> media("volume_down")
            "mute" -> media("mute")
            "screenshot" -> executionEngine.executeSystemAction("ACCESSIBILITY_READ", "", "screenshot")
            "close" -> "Closing apps will be connected to the Accessibility Service later."
            "unknown" -> "I didn't understand that command."
            else -> "Command not supported yet: ${command.command}"
        }
    }

    private fun media(parameter: String): String =
        executionEngine.executeSystemAction("MEDIA_CONTROL", "", parameter)
}