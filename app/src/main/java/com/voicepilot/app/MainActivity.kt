package com.voicepilot.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.voicepilot.app.service.VoicePilotService

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { VoicePilotDashboard() }
    }
}

@Composable
fun VoicePilotDashboard() {
    val context = LocalContext.current
    var serviceRunning by remember { mutableStateOf(false) }

    fun startVoiceControl() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        ) return

        val intent = Intent(context, VoicePilotService::class.java).apply {
            action = VoicePilotService.ACTION_START_LISTENING
        }
        try {
            ContextCompat.startForegroundService(context, intent)
            serviceRunning = true
            Toast.makeText(context, "Voice control started", Toast.LENGTH_SHORT).show()
        } catch (error: Exception) {
            serviceRunning = false
            Toast.makeText(
                context,
                "Could not start voice control: ${error.localizedMessage ?: "Please try again."}",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    val microphonePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startVoiceControl() else Toast.makeText(
            context,
            "Microphone permission is required for voice control.",
            Toast.LENGTH_LONG
        ).show()
    }

    val contactsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val message = if (granted) {
            "Contacts access granted. You can now ask VoicePilot to find a contact."
        } else {
            "Contacts access was not granted. Contact search will remain unavailable."
        }
        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("VoicePilot", style = MaterialTheme.typography.headlineLarge)
        Spacer(modifier = Modifier.height(12.dp))
        Text("Your voice-controlled Android assistant", style = MaterialTheme.typography.bodyLarge)
        Spacer(modifier = Modifier.height(32.dp))
        Text(
            text = if (serviceRunning) "Service Status: Running" else "Service Status: Not running",
            style = MaterialTheme.typography.bodyLarge
        )
        Spacer(modifier = Modifier.height(20.dp))

        Button(
            onClick = {
                if (serviceRunning) {
                    context.stopService(Intent(context, VoicePilotService::class.java))
                    serviceRunning = false
                    Toast.makeText(context, "Voice control stopped", Toast.LENGTH_SHORT).show()
                } else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                    PackageManager.PERMISSION_GRANTED
                ) {
                    startVoiceControl()
                } else {
                    microphonePermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (serviceRunning) "Stop Voice Control" else "Start Voice Control")
        }

        Spacer(modifier = Modifier.height(12.dp))

        Button(
            onClick = {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
                    PackageManager.PERMISSION_GRANTED
                ) {
                    Toast.makeText(context, "Contacts access is already enabled.", Toast.LENGTH_SHORT).show()
                } else {
                    contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Grant Contacts Access")
        }

        Spacer(modifier = Modifier.height(12.dp))

        Button(
            onClick = {
                try {
                    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                } catch (error: Exception) {
                    Toast.makeText(context, "Unable to open Accessibility Settings.", Toast.LENGTH_LONG).show()
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Accessibility Settings")
        }

        Spacer(modifier = Modifier.height(24.dp))
        Text("v1.0 - Intelligent Voice Assistant", style = MaterialTheme.typography.bodySmall)
    }
}
