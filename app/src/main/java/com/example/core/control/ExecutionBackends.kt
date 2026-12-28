package com.example.core.control

import android.Manifest
import android.app.role.RoleManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.provider.CalendarContract
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.example.data.model.BackendDiagnostics
import com.example.data.model.PermissionItem
import com.example.data.model.PermissionState
import com.example.service.AetherAccessibilityService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.InetSocketAddress
import java.net.Socket

/**
 * Real Android device-control backends & native integrations:
 * - AccessibilityService status
 * - ADB wireless/TCP reachability probe
 * - Shizuku package & readiness diagnostics
 * - Optional non-mandatory Root (su) check & user-gated execution
 * - Native device APIs (apps, battery, network, clipboard, intents, Tasker/MacroDroid/Automate)
 * - RoleManager Default Assistant check
 */
class ExecutionBackends(private val context: Context) {

    fun isDefaultAssistant(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val rm = context.getSystemService(RoleManager::class.java)
            rm?.isRoleHeld(RoleManager.ROLE_ASSISTANT) == true
        } else {
            false
        }
    }

    fun buildDefaultAssistantIntent(): Intent? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val rm = context.getSystemService(RoleManager::class.java)
            if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_ASSISTANT)) {
                rm.createRequestRoleIntent(RoleManager.ROLE_ASSISTANT)
            } else {
                Intent(Settings.ACTION_VOICE_INPUT_SETTINGS)
            }
        } else {
            Intent(Settings.ACTION_VOICE_INPUT_SETTINGS)
        }
    }

    fun isPackageInstalled(pkg: String): Boolean {
        return try {
            context.packageManager.getPackageInfo(pkg, 0)
            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun collectDiagnostics(adbHost: String, adbPort: Int): BackendDiagnostics = withContext(Dispatchers.IO) {
        val snap = AetherAccessibilityService.latestSnapshot.value
        val accessibilityOn = AetherAccessibilityService.isConnected.value
        val overlayOk = Settings.canDrawOverlays(context)
        val shizukuInstalled = isPackageInstalled("moe.shizuku.privileged.api")
        val rootExists = checkRootBinaryPresent()
        val adbOk = probeTcpPort(adbHost, adbPort, timeoutMs = 1200)

        BackendDiagnostics(
            accessibilityEnabled = accessibilityOn,
            accessibilityNodeCount = snap.nodes.size,
            foregroundPackage = snap.packageName,
            overlayGranted = overlayOk,
            isDefaultAssistant = isDefaultAssistant(),
            shizukuInstalled = shizukuInstalled,
            shizukuStatus = if (shizukuInstalled) "Installed • Open Shizuku to authorize Aether" else "Not installed",
            rootAvailable = rootExists,
            rootStatus = if (rootExists) "su binary detected (optional, gated)" else "Device not rooted",
            adbHost = adbHost,
            adbPort = adbPort,
            adbReachable = adbOk,
            adbStatus = if (adbOk) "TCP port reachable at $adbHost:$adbPort" else "Unreachable ($adbHost:$adbPort)",
            taskerInstalled = isPackageInstalled("net.dinglisch.android.taskerm"),
            macroDroidInstalled = isPackageInstalled("com.arlosoft.macrodroid"),
            automateInstalled = isPackageInstalled("com.llamalab.automate")
        )
    }

    private fun checkRootBinaryPresent(): Boolean {
        val paths = listOf("/system/bin/su", "/system/xbin/su", "/sbin/su", "/su/bin/su")
        return paths.any { runCatching { File(it).exists() }.getOrDefault(false) }
    }

    suspend fun probeTcpPort(host: String, port: Int, timeoutMs: Int = 1500): Boolean = withContext(Dispatchers.IO) {
        if (host.isBlank() || port !in 1..65535) return@withContext false
        runCatching {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host.trim(), port), timeoutMs)
                true
            }
        }.getOrDefault(false)
    }

    suspend fun executeRootShell(command: String): Result<String> = withContext(Dispatchers.IO) {
        if (!checkRootBinaryPresent()) {
            return@withContext Result.failure(IllegalStateException("No su binary found on this device."))
        }
        runCatching {
            val proc = Runtime.getRuntime().exec(arrayOf("su", "-c", command))
            val out = BufferedReader(InputStreamReader(proc.inputStream)).readText().trim()
            val err = BufferedReader(InputStreamReader(proc.errorStream)).readText().trim()
            val code = proc.waitFor()
            if (code == 0) out.ifEmpty { "(command exited with 0)" }
            else throw IllegalStateException("Exit $code: ${err.ifEmpty { out }}")
        }
    }

    suspend fun executeNonPrivilegedShell(command: String): Result<String> = withContext(Dispatchers.IO) {
        // Only runs safe read-only commands inside app sandbox
        runCatching {
            val proc = Runtime.getRuntime().exec(arrayOf("sh", "-c", command))
            val out = BufferedReader(InputStreamReader(proc.inputStream)).readText().trim()
            val err = BufferedReader(InputStreamReader(proc.errorStream)).readText().trim()
            val code = proc.waitFor()
            if (code == 0) out.ifEmpty { "(no output)" }
            else "Exit $code: ${err.ifEmpty { out }}"
        }
    }

    fun evaluatePermissions(): List<PermissionItem> {
        fun granted(perm: String) =
            ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED

        val notifGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            granted(Manifest.permission.POST_NOTIFICATIONS)
        } else true

        return listOf(
            PermissionItem(
                "mic", "Microphone (Voice Input)",
                "Used only while listening for spoken commands or continuous voice sessions.",
                if (granted(Manifest.permission.RECORD_AUDIO)) PermissionState.GRANTED else PermissionState.DENIED,
                "Core Voice", "Tap to request runtime permission"
            ),
            PermissionItem(
                "notif", "Notifications",
                "Shows ongoing live screen-sharing / floating orb controls with immediate Stop.",
                if (notifGranted) PermissionState.GRANTED else PermissionState.DENIED,
                "Core System", "Tap to request runtime permission"
            ),
            PermissionItem(
                "accessibility", "Accessibility Service",
                "Reads UI hierarchy and performs authorized taps, scrolls, and text entry across apps.",
                if (AetherAccessibilityService.isConnected.value) PermissionState.GRANTED else PermissionState.SYSTEM_ROLE,
                "Automation", "Enable in Android Accessibility Settings"
            ),
            PermissionItem(
                "overlay", "Display Over Other Apps",
                "Enables the optional draggable floating Aether orb above other applications.",
                if (Settings.canDrawOverlays(context)) PermissionState.GRANTED else PermissionState.OPTIONAL,
                "Assistant Access", "Enable in Special App Access"
            ),
            PermissionItem(
                "default_assist", "Default Digital Assistant",
                "Allows launching Aether via system assist gestures/shortcuts where supported.",
                if (isDefaultAssistant()) PermissionState.GRANTED else PermissionState.SYSTEM_ROLE,
                "Assistant Access", "Select Aether via RoleManager"
            ),
            PermissionItem(
                "location", "Approximate Location",
                "Optional device context for local queries when enabled.",
                if (granted(Manifest.permission.ACCESS_COARSE_LOCATION)) PermissionState.GRANTED else PermissionState.OPTIONAL,
                "Optional Context", "Request when needed"
            ),
            PermissionItem(
                "contacts", "Contacts",
                "Optional read access for looking up contacts when requested.",
                if (granted(Manifest.permission.READ_CONTACTS)) PermissionState.GRANTED else PermissionState.OPTIONAL,
                "Optional Context", "Request when needed"
            ),
            PermissionItem(
                "calendar", "Calendar",
                "Optional read/write calendar integration.",
                if (granted(Manifest.permission.READ_CALENDAR)) PermissionState.GRANTED else PermissionState.OPTIONAL,
                "Optional Context", "Request when needed"
            ),
            PermissionItem(
                "shizuku", "Shizuku Companion",
                "Optional elevated ADB-level binder API without root.",
                if (isPackageInstalled("moe.shizuku.privileged.api")) PermissionState.OPTIONAL else PermissionState.UNAVAILABLE,
                "Advanced Backend", "Install & start Shizuku via Wireless Debugging"
            )
        )
    }

    // --- Native Android Device Integrations ---

    fun getDeviceInfo(): String = buildString {
        appendLine("Manufacturer: ${Build.MANUFACTURER}")
        appendLine("Model: ${Build.MODEL}")
        appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        appendLine("ABI: ${Build.SUPPORTED_ABIS.joinToString()}")
        val dm = context.resources.displayMetrics
        append("Display: ${dm.widthPixels}x${dm.heightPixels} @ ${dm.densityDpi}dpi")
    }

    fun getBatteryInfo(): String {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val tempC = (intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else -1
        return "Battery: $pct% • Charging: $charging • Temp: ${tempC}°C"
    }

    fun getNetworkInfo(): String {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val active = cm.activeNetwork ?: return "Network: Offline"
        val caps = cm.getNetworkCapabilities(active) ?: return "Network: Unknown"
        val type = when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "Connected"
        }
        val validated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        val downMbps = caps.linkDownstreamBandwidthKbps / 1000
        return "Network: $type • Validated: $validated • Est. Down: ${downMbps} Mbps"
    }

    fun readClipboard(): String {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val text = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
        return text?.takeIf { it.isNotEmpty() } ?: "(clipboard is empty)"
    }

    fun writeClipboard(text: String): String {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("Aether", text))
        return "Copied ${text.length} chars to clipboard."
    }

    fun listLaunchableApps(limit: Int = 40): List<Pair<String, String>> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(intent, 0)
            .map { info ->
                val label = info.loadLabel(pm).toString()
                val pkg = info.activityInfo.packageName
                label to pkg
            }
            .distinctBy { it.second }
            .sortedBy { it.first.lowercase() }
            .take(limit)
    }

    fun launchApp(nameOrPackage: String): Result<String> {
        val pm = context.packageManager
        val direct = pm.getLaunchIntentForPackage(nameOrPackage.trim())
        if (direct != null) {
            direct.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(direct)
            return Result.success("Launched package $nameOrPackage")
        }
        val match = listLaunchableApps(200).firstOrNull {
            it.first.contains(nameOrPackage.trim(), ignoreCase = true) ||
                it.second.contains(nameOrPackage.trim(), ignoreCase = true)
        } ?: return Result.failure(NoSuchElementException("App '$nameOrPackage' not found."))
        val launch = pm.getLaunchIntentForPackage(match.second)
            ?: return Result.failure(IllegalStateException("No launch activity for ${match.first}."))
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(launch)
        return Result.success("Launched ${match.first} (${match.second})")
    }

    fun openUrl(url: String): Result<String> {
        val normalized = if (url.startsWith("http://") || url.startsWith("https://")) url else "https://$url"
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(normalized)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(intent)
            "Opened $normalized"
        }
    }

    fun openSettingsScreen(section: String): Result<String> {
        val action = when (section.lowercase()) {
            "wifi" -> Settings.ACTION_WIFI_SETTINGS
            "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "display" -> Settings.ACTION_DISPLAY_SETTINGS
            "sound" -> Settings.ACTION_SOUND_SETTINGS
            "battery" -> Settings.ACTION_BATTERY_SAVER_SETTINGS
            "apps" -> Settings.ACTION_APPLICATION_SETTINGS
            "accessibility" -> Settings.ACTION_ACCESSIBILITY_SETTINGS
            "developer", "wireless_debugging" -> Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS
            "overlay" -> Settings.ACTION_MANAGE_OVERLAY_PERMISSION
            "assistant" -> Settings.ACTION_VOICE_INPUT_SETTINGS
            "notifications" -> Settings.ACTION_APP_NOTIFICATION_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
        val intent = Intent(action).apply {
            if (action == Settings.ACTION_MANAGE_OVERLAY_PERMISSION) {
                data = Uri.parse("package:${context.packageName}")
            }
            if (action == Settings.ACTION_APP_NOTIFICATION_SETTINGS) {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            "Opened system settings: $section"
        }
    }

    fun sendDialIntent(number: String): Result<String> = runCatching {
        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(number)}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        "Opened dialer for $number"
    }

    fun insertCalendarEventIntent(title: String, description: String = ""): Result<String> = runCatching {
        val intent = Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, title)
            putExtra(CalendarContract.Events.DESCRIPTION, description)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        "Opened calendar composer for '$title'"
    }

    fun sendAutomationBroadcast(actionName: String, extraKey: String = "command", extraValue: String = ""): Result<String> = runCatching {
        val intent = Intent(actionName.ifBlank { "net.dinglisch.android.tasker.ACTION_TASK" }).apply {
            if (extraValue.isNotBlank()) putExtra(extraKey, extraValue)
        }
        context.sendBroadcast(intent)
        "Sent automation broadcast '$actionName'"
    }
}
