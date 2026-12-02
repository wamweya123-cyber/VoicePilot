package com.voicepilot.app.service

class VoiceCommandDispatcher(
    private val executionEngine: VoiceExecutionEngine
) {

    fun dispatch(command: ParsedVoiceCommand): String {
        return when (command.command) {
            "open" -> {
                val targetApp = command.arguments.joinToString(" ")
                if (targetApp.isBlank()) {
                    "Please tell me which app to open."
                } else {
                    executionEngine.executeSystemAction(
                        action = "OPEN_APP",
                        targetApp = targetApp,
                        parameter = ""
                    )
                }
            }

            "contact_call" -> executionEngine.handleContactCommand(
                action = "call",
                arguments = command.arguments
            )

            "confirm_call" -> executionEngine.handleContactCommand(
                action = "confirm",
                arguments = emptyList()
            )

            "cancel_call" -> executionEngine.handleContactCommand(
                action = "cancel",
                arguments = emptyList()
            )

            "media_play" -> media("play")
            "media_pause" -> media("pause")
            "media_next" -> media("next")
            "media_previous" -> media("previous")
            "media_stop" -> media("stop")

            "back" -> executionEngine.executeSystemAction(
                action = "SYSTEM_NAVIGATION",
                targetApp = "",
                parameter = "back"
            )

            "home" -> executionEngine.executeSystemAction(
                action = "SYSTEM_NAVIGATION",
                targetApp = "",
                parameter = "home"
            )

            "volume_up" -> media("volume_up")
            "volume_down" -> media("volume_down")
            "mute" -> media("mute")

            "screenshot" -> executionEngine.executeSystemAction(
                action = "ACCESSIBILITY_READ",
                targetApp = "",
                parameter = "screenshot"
            )

            "close" -> "Closing apps will be connected to the Accessibility Service later."
            "unknown" -> "I didn't understand that command."
            else -> "Command not supported yet: ${command.command}"
        }
    }

    private fun media(parameter: String): String {
        return executionEngine.executeSystemAction(
            action = "MEDIA_CONTROL",
            targetApp = "",
            parameter = parameter
        )
    }
}
