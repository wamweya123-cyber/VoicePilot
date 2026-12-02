package com.voicepilot.app.service

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.provider.ContactsContract
import android.provider.Settings
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import java.util.Locale

class VoiceExecutionEngine(
    private val context: Context
) {

    private var textToSpeech: TextToSpeech? = null
    private var pendingCallNumber: String? = null
    private var pendingCallName: String? = null

    init {
        textToSpeech = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                textToSpeech?.language = Locale.getDefault()
            }
        }
    }

    fun executeSystemAction(action: String, targetApp: String, parameter: String): String {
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
     * Contact access is read-only. A call is never placed directly:
     * VoicePilot asks for confirmation, then opens the system dialler.
     */
    fun handleContactCommand(action: String, arguments: List<String>): String {
        return try {
            when (action) {
                "call" -> findContactForCall(arguments.joinToString(" "))
                "confirm" -> openConfirmedNumberInDialler()
                "cancel" -> {
                    pendingCallNumber = null
                    pendingCallName = null
                    "The pending call has been cancelled."
                }
                else -> "That contact command is not supported."
            }
        } catch (error: SecurityException) {
            "Contacts permission is not available. Open VoicePilot and grant Contacts access first."
        } catch (error: Exception) {
            "I couldn't search your contacts: ${error.localizedMessage ?: "Please try again."}"
        }
    }

    private fun findContactForCall(spokenName: String): String {
        // Every new search invalidates any earlier pending call, even if
        // permission is currently unavailable.
        pendingCallNumber = null
        pendingCallName = null

        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return "Please open VoicePilot and grant Contacts access before asking me to call someone."
        }

        val suffixMatch = Regex("(?i)\\s+ending(?:\\s+in)?\\s+(\\d{4})$").find(spokenName.trim())
        val requested = spokenName.trim().replace(Regex("(?i)\\s+ending(?:\\s+in)?\\s+\\d{4}$"), "").trim()
        if (requested.isBlank()) return "Please say the name of the person you want to call."

        val normalizedRequest = normalizeContactName(requested)
        val matches = mutableListOf<Pair<String, String>>()
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )

        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            projection,
            null,
            null,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " COLLATE NOCASE ASC"
        )?.use { cursor ->
            val nameIndex = cursor.getColumnIndex(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME
            )
            val numberIndex = cursor.getColumnIndex(
                ContactsContract.CommonDataKinds.Phone.NUMBER
            )

            while (cursor.moveToNext()) {
                val name = cursor.getString(nameIndex) ?: continue
                val number = cursor.getString(numberIndex) ?: continue
                val normalizedName = normalizeContactName(name)
                if (normalizedName.contains(normalizedRequest)) {
                    matches.add(name to number)
                }
            }
        }

        val distinctMatches = matches.distinctBy { it.second }
        val suffix = suffixMatch?.groupValues?.getOrNull(1)
        val suffixFiltered = if (suffix == null) distinctMatches else distinctMatches.filter {
            it.second.filter { digit -> digit.isDigit() }.endsWith(suffix)
        }
        if (suffix != null && suffixFiltered.isEmpty()) {
            return "I couldn't find a number ending in $suffix for $requested."
        }
        val exactMatches = suffixFiltered.filter {
            normalizeContactName(it.first) == normalizedRequest
        }
        val selectedMatches = if (exactMatches.isNotEmpty()) exactMatches else suffixFiltered

        return when (selectedMatches.size) {
            0 -> "I couldn't find a contact named $requested."
            1 -> {
                val (name, number) = selectedMatches.first()
                pendingCallName = name
                pendingCallNumber = number
                val suffix = number.filter { it.isDigit() }.takeLast(4)
                "I found $name, number ending in $suffix. Say confirm call to open the dialler, or cancel call."
            }
            else -> {
                val choices = selectedMatches.take(4).joinToString("; ") { (name, number) ->
                    "$name ending in ${number.filter { it.isDigit() }.takeLast(4)}"
                }
                "I found more than one matching number: $choices. Say call $requested ending in the last four digits to choose the correct number."
            }
        }
    }

    private fun openConfirmedNumberInDialler(): String {
        val number = pendingCallNumber
            ?: return "There is no call waiting for confirmation. First say call followed by a contact name."

        val name = pendingCallName ?: "your contact"
        pendingCallNumber = null
        pendingCallName = null

        val dialIntent = Intent(
            Intent.ACTION_DIAL,
            Uri.fromParts("tel", number, null)
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(dialIntent)
        return "Opening the dialler for $name. Review the number and tap Call to place the call."
    }

    private fun normalizeContactName(name: String): String {
        return name.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }
    }

    /**
     * Sends standard Android media-button events to the active media-button
     * receiver. A compatible player must have an active playback session.
     */
    private fun executeMediaControl(parameter: String): String {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        return when (parameter) {
            "volume_up" -> {
                audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
                "Media volume increased."
            }
            "volume_down" -> {
                audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
                "Media volume decreased."
            }
            "mute" -> {
                val direction = if (audioManager.isStreamMute(AudioManager.STREAM_MUSIC)) {
                    AudioManager.ADJUST_UNMUTE
                } else AudioManager.ADJUST_MUTE
                audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
                if (direction == AudioManager.ADJUST_MUTE) "Media audio muted." else "Media audio unmuted."
            }
            "play" -> sendMediaKey(audioManager, KeyEvent.KEYCODE_MEDIA_PLAY, "Play")
            "pause" -> sendMediaKey(audioManager, KeyEvent.KEYCODE_MEDIA_PAUSE, "Pause")
            "next" -> sendMediaKey(audioManager, KeyEvent.KEYCODE_MEDIA_NEXT, "Next track")
            "previous" -> sendMediaKey(audioManager, KeyEvent.KEYCODE_MEDIA_PREVIOUS, "Previous track")
            "stop" -> sendMediaKey(audioManager, KeyEvent.KEYCODE_MEDIA_STOP, "Stop")
            else -> "That media command is not supported yet."
        }
    }

    private fun sendMediaKey(audioManager: AudioManager, keyCode: Int, actionName: String): String {
        val downTime = SystemClock.uptimeMillis()
        audioManager.dispatchMediaKeyEvent(KeyEvent(downTime, downTime, KeyEvent.ACTION_DOWN, keyCode, 0))
        val upTime = SystemClock.uptimeMillis()
        audioManager.dispatchMediaKeyEvent(KeyEvent(downTime, upTime, KeyEvent.ACTION_UP, keyCode, 0))
        return "$actionName command sent to the active media player."
    }

    private fun openApplication(appName: String): String {
        val requestedName = normalizeAppName(appName)
        if (requestedName.isBlank()) return "Please tell me which app to open."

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
            .filter { it.enabled && it.packageName != context.packageName }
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
        val matches = if (exactMatches.isNotEmpty()) exactMatches else installedLaunchableApps.filter {
            val label = normalizeAppName(it.label)
            label.contains(requestedName) || requestedName.contains(label)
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
                val choices = matches.map { it.label }.distinct().take(4).joinToString(", ")
                "I found more than one app matching $appName. Please say the full app name: $choices."
            }
        }
    }

    private fun normalizeAppName(name: String): String =
        name.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }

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

    private fun requestDeviceLock(): String =
        "Phone lock requested. Accessibility authorization is required."

    fun speak(text: String, rate: Float = 1.0f) {
        textToSpeech?.setSpeechRate(rate.coerceIn(0.5f, 2.0f))
        textToSpeech?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "VoicePilot_${System.currentTimeMillis()}")
    }

    fun shutdown() {
        textToSpeech?.stop()
        textToSpeech?.shutdown()
        textToSpeech = null
    }
}
