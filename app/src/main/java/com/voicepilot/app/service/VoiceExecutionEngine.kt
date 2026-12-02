package com.voicepilot.app.service

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.provider.Settings
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.view.KeyEvent
import java.util.Locale

class VoiceExecutionEngine(
    private val context: Context
) {

    private var textToSpeech: TextToSpeech? = null

    init {
        textToSpeech = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                textToSpeech?.language = Locale.getDefault()
            }
        }
    }

    fun executeSystemAction(
        action: String,
        targetApp: String,
        parameter: String
    ): String {
        return try {
            when (action) {
                "OPEN_APP" -> openApplication(targetApp)
                "CHANGE_SETTING" -> openRelevantSettings(parameter)
                "LAUNCH_CAMERA" -> {
                    val intent = Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE)
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(intent)
                    "Camera opened."
                }
                "SECURITY_LOCK" -> requestDeviceLock()
                "SYSTEM_NAVIGATION" -> "Navigation command received: $parameter"
                "MEDIA_CONTROL" -> executeMediaControl(parameter)
                "ACCESSIBILITY_READ" -> "Screen-reading request received."
                else -> "Command received but not yet supported: $action"
            }
        } catch (e: Exception) {
            "Unable to execute command: ${e.message ?: "Unknown error"}"
        }
    }

    /**
     * Sends standard Android media-button events to the active media-button
     * receiver. A compatible player such as VLC must have an active playback
     * session for transport commands to be handled.
     */
    private fun executeMediaControl(parameter: String): String {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

        return when (parameter) {
            "volume_up" -> {
                audioManager.adjustStreamVolume(
                    AudioManager.STREAM_MUSIC,
                    AudioManager.ADJUST_RAISE,
                    AudioManager.FLAG_SHOW_UI
                )
                "Media volume increased."
            }

            "volume_down" -> {
                audioManager.adjustStreamVolume(
                    AudioManager.STREAM_MUSIC,
                    AudioManager.ADJUST_LOWER,
                    AudioManager.FLAG_SHOW_UI
                )
                "Media volume decreased."
            }

            "mute" -> {
                val direction = if (audioManager.isStreamMute(AudioManager.STREAM_MUSIC)) {
                    AudioManager.ADJUST_UNMUTE
                } else {
                    AudioManager.ADJUST_MUTE
                }
                audioManager.adjustStreamVolume(
                    AudioManager.STREAM_MUSIC,
                    direction,
                    AudioManager.FLAG_SHOW_UI
                )
                if (direction == AudioManager.ADJUST_MUTE) {
                    "Media audio muted."
                } else {
                    "Media audio unmuted."
                }
            }

            "play" -> sendMediaKey(audioManager, KeyEvent.KEYCODE_MEDIA_PLAY, "Play")
            "pause" -> sendMediaKey(audioManager, KeyEvent.KEYCODE_MEDIA_PAUSE, "Pause")
            "next" -> sendMediaKey(audioManager, KeyEvent.KEYCODE_MEDIA_NEXT, "Next track")
            "previous" -> sendMediaKey(audioManager, KeyEvent.KEYCODE_MEDIA_PREVIOUS, "Previous track")
            "stop" -> sendMediaKey(audioManager, KeyEvent.KEYCODE_MEDIA_STOP, "Stop")
            else -> "That media command is not supported yet."
        }
    }

    private fun sendMediaKey(
        audioManager: AudioManager,
        keyCode: Int,
        actionName: String
    ): String {
        val downTime = SystemClock.uptimeMillis()
        audioManager.dispatchMediaKeyEvent(
            KeyEvent(downTime, downTime, KeyEvent.ACTION_DOWN, keyCode, 0)
        )
        val upTime = SystemClock.uptimeMillis()
        audioManager.dispatchMediaKeyEvent(
            KeyEvent(downTime, upTime, KeyEvent.ACTION_UP, keyCode, 0)
        )
        return "$actionName command sent to the active media player."
    }

    /**
     * Finds apps by their visible launcher label instead of relying on a
     * manually maintained package-name list. QUERY_ALL_PACKAGES is declared
     * in the manifest so this also works on Android 11 and later.
     */
    private fun openApplication(appName: String): String {
        val requestedName = normalizeAppName(appName)
        if (requestedName.isBlank()) {
            return "Please tell me which app to open."
        }

        // Settings is a special system destination and may not expose a
        // normal launcher entry on every Android device.
        if (requestedName == "settings" || requestedName == "androidsettings") {
            val settingsIntent = Intent(Settings.ACTION_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(settingsIntent)
            return "Opening Android settings."
        }

        val packageManager = context.packageManager
        val installedLaunchableApps = packageManager.getInstalledApplications(0)
            .asSequence()
            .filter { it.enabled }
            .filter { it.packageName != context.packageName }
            .mapNotNull { applicationInfo ->
                val launchIntent = packageManager.getLaunchIntentForPackage(applicationInfo.packageName)
                    ?: return@mapNotNull null
                val label = packageManager.getApplicationLabel(applicationInfo).toString()
                if (label.isBlank()) return@mapNotNull null
                LaunchableApp(label, applicationInfo.packageName, launchIntent)
            }
            .toList()

        val exactMatches = installedLaunchableApps.filter {
            normalizeAppName(it.label) == requestedName
        }

        // Allows short spoken names such as "WhatsApp" to match a launcher
        // label such as "WhatsApp Messenger", without guessing between apps.
        val matches = if (exactMatches.isNotEmpty()) {
            exactMatches
        } else {
            installedLaunchableApps.filter {
                val label = normalizeAppName(it.label)
                label.contains(requestedName) || requestedName.contains(label)
            }
        }

        return when (matches.size) {
            0 -> "I couldn't find $appName among the apps available to open on this phone."
            1 -> {
                val app = matches.first()
                app.launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(app.launchIntent)
                "Opening ${app.label}."
            }
            else -> {
                val choices = matches
                    .map { it.label }
                    .distinct()
                    .take(4)
                    .joinToString(", ")
                "I found more than one app matching $appName. Please say the full app name: $choices."
            }
        }
    }

    private fun normalizeAppName(name: String): String {
        return name.lowercase(Locale.ROOT)
            .filter { it.isLetterOrDigit() }
    }

    private data class LaunchableApp(
        val label: String,
        val packageName: String,
        val launchIntent: Intent
    )

    private fun openRelevantSettings(parameter: String): String {
        val intent = Intent(Settings.ACTION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return "Opening Android settings."
    }

    private fun requestDeviceLock(): String {
        /*
         * Device locking will be connected to the enabled
         * Accessibility Service in a later step.
         *
         * We deliberately don't attempt to bypass Android's
         * security restrictions here.
         */
        return "Phone lock requested. Accessibility authorization is required."
    }

    fun speak(text: String, rate: Float = 1.0f) {
        textToSpeech?.setSpeechRate(rate.coerceIn(0.5f, 2.0f))
        textToSpeech?.speak(
            text,
            TextToSpeech.QUEUE_FLUSH,
            null,
            "VoicePilot_${System.currentTimeMillis()}"
        )
    }

    fun shutdown() {
        textToSpeech?.stop()
        textToSpeech?.shutdown()
        textToSpeech = null
    }
}
