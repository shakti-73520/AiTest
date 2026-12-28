package com.example

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.firebase.configureAppCheck
import com.example.ui.AetherApp
import com.example.ui.AetherViewModel
import com.example.ui.theme.MyApplicationTheme

class MainActivity : ComponentActivity() {

    private val viewModel: AetherViewModel by viewModels()

    private val mediaProjectionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == RESULT_OK && data != null) {
            viewModel.startScreenShare(result.resultCode, data)
            viewModel.requestNavigate("live")
        }
    }

    private val micPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.refreshPermissions()
        if (granted) viewModel.startVoiceListening()
    }

    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { viewModel.refreshPermissions() }

    private val runtimePermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { viewModel.refreshPermissions() }

    private val assistantRoleLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { viewModel.refreshDiagnostics() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Mandatory App Check init with launch intent BEFORE UI, ViewModels, or Firebase calls
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        handleLaunchIntent(intent)

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            MyApplicationTheme(themeMode = settings.themeMode) {
                AetherApp(
                    viewModel = viewModel,
                    onRequestScreenShare = { launchScreenShareConsent() },
                    onRequestMicThenListen = { ensureMicAndListen() },
                    onRequestDefaultAssistant = { launchDefaultAssistantRequest() },
                    onRequestPermissionAction = { permId -> handlePermissionRequest(permId) }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLaunchIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshDiagnostics()
    }

    private fun handleLaunchIntent(intent: Intent?) {
        when (intent?.action) {
            "com.example.action.OPEN_VOICE", Intent.ACTION_ASSIST, Intent.ACTION_VOICE_COMMAND -> {
                viewModel.requestNavigate("live")
            }
            "com.example.action.OPEN_LIVE" -> {
                viewModel.requestNavigate("live")
            }
        }
    }

    private fun launchScreenShareConsent() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        val mgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        mediaProjectionLauncher.launch(mgr.createScreenCaptureIntent())
    }

    private fun ensureMicAndListen() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            viewModel.startVoiceListening()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun launchDefaultAssistantRequest() {
        viewModel.backends.buildDefaultAssistantIntent()?.let { intent ->
            runCatching { assistantRoleLauncher.launch(intent) }
        }
    }

    private fun handlePermissionRequest(permId: String) {
        when (permId) {
            "mic" -> micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            "notif" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            "accessibility" -> viewModel.backends.openSettingsScreen("accessibility")
            "overlay" -> viewModel.backends.openSettingsScreen("overlay")
            "default_assist" -> launchDefaultAssistantRequest()
            "location" -> runtimePermLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
            "contacts" -> runtimePermLauncher.launch(Manifest.permission.READ_CONTACTS)
            "calendar" -> runtimePermLauncher.launch(Manifest.permission.READ_CALENDAR)
            "shizuku" -> viewModel.backends.openSettingsScreen("developer")
        }
    }
}
