package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.RiskPolicy
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.aetherDataStore: DataStore<Preferences> by preferencesDataStore(name = "aether_prefs")

data class AetherSettings(
    val activeProviderId: String = "gemini_cloud",
    val assistantName: String = "Aether",
    val systemPrompt: String = "You are Aether, an autonomous, voice-first Android personal AI assistant. Be crisp, warm, and action-oriented. When the user shares their screen or asks to operate the phone, inspect available context accurately, explain what you see honestly, and never fabricate actions or results.",
    val themeMode: ThemeMode = ThemeMode.DARK,
    val riskPolicy: RiskPolicy = RiskPolicy.ASK_SENSITIVE,
    // Voice & Speech
    val ttsEnabled: Boolean = true,
    val ttsRate: Float = 1.04f,
    val ttsPitch: Float = 1.0f,
    val continuousConversation: Boolean = true,
    val bargeInInterrupt: Boolean = true,
    val wakeWordEnabled: Boolean = false,
    val wakeWordPhrase: String = "Hey Aether",
    val headsetTriggerEnabled: Boolean = true,
    // Live Screen Intelligence
    val screenSampleIntervalMs: Int = 2500,
    val screenChangeThreshold: Float = 4.5f,
    val includeUiHierarchy: Boolean = true,
    val allowScreenSendToCloud: Boolean = true,
    // Automation & Backends
    val autoVerifyActions: Boolean = true,
    val maxTaskRetries: Int = 2,
    val adbHost: String = "127.0.0.1",
    val adbPort: Int = 5555,
    val shizukuEnabled: Boolean = false,
    val rootEnabled: Boolean = false,
    val taskerIntegrationEnabled: Boolean = true,
    // Floating / Background / Privacy
    val floatingOrbEnabled: Boolean = false,
    val persistConversationHistory: Boolean = true,
    val keepScreenAwakeInLive: Boolean = true,
    val verboseDiagnostics: Boolean = false
)

class AetherPreferences(private val context: Context) {
    private object Keys {
        val ACTIVE_PROVIDER = stringPreferencesKey("active_provider_id")
        val ASSISTANT_NAME = stringPreferencesKey("assistant_name")
        val SYSTEM_PROMPT = stringPreferencesKey("system_prompt")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val RISK_POLICY = stringPreferencesKey("risk_policy")
        val TTS_ENABLED = booleanPreferencesKey("tts_enabled")
        val TTS_RATE = floatPreferencesKey("tts_rate")
        val TTS_PITCH = floatPreferencesKey("tts_pitch")
        val CONTINUOUS_CONVO = booleanPreferencesKey("continuous_convo")
        val BARGE_IN = booleanPreferencesKey("barge_in_interrupt")
        val WAKE_WORD = booleanPreferencesKey("wake_word_enabled")
        val WAKE_PHRASE = stringPreferencesKey("wake_word_phrase")
        val HEADSET_TRIGGER = booleanPreferencesKey("headset_trigger")
        val SCREEN_INTERVAL = intPreferencesKey("screen_sample_interval_ms")
        val SCREEN_THRESHOLD = floatPreferencesKey("screen_change_threshold")
        val INCLUDE_UI_TREE = booleanPreferencesKey("include_ui_hierarchy")
        val ALLOW_SCREEN_CLOUD = booleanPreferencesKey("allow_screen_send_to_cloud")
        val AUTO_VERIFY = booleanPreferencesKey("auto_verify_actions")
        val MAX_RETRIES = intPreferencesKey("max_task_retries")
        val ADB_HOST = stringPreferencesKey("adb_host")
        val ADB_PORT = intPreferencesKey("adb_port")
        val SHIZUKU_ENABLED = booleanPreferencesKey("shizuku_enabled")
        val ROOT_ENABLED = booleanPreferencesKey("root_enabled")
        val TASKER_ENABLED = booleanPreferencesKey("tasker_enabled")
        val FLOATING_ORB = booleanPreferencesKey("floating_orb_enabled")
        val PERSIST_HISTORY = booleanPreferencesKey("persist_history")
        val KEEP_AWAKE_LIVE = booleanPreferencesKey("keep_awake_live")
        val VERBOSE_LOGS = booleanPreferencesKey("verbose_logs")
    }

    val settingsFlow: Flow<AetherSettings> = context.aetherDataStore.data.map { p ->
        AetherSettings(
            activeProviderId = p[Keys.ACTIVE_PROVIDER] ?: "gemini_cloud",
            assistantName = p[Keys.ASSISTANT_NAME] ?: "Aether",
            systemPrompt = p[Keys.SYSTEM_PROMPT] ?: AetherSettings().systemPrompt,
            themeMode = runCatching { ThemeMode.valueOf(p[Keys.THEME_MODE] ?: "DARK") }.getOrDefault(ThemeMode.DARK),
            riskPolicy = runCatching { RiskPolicy.valueOf(p[Keys.RISK_POLICY] ?: "ASK_SENSITIVE") }.getOrDefault(RiskPolicy.ASK_SENSITIVE),
            ttsEnabled = p[Keys.TTS_ENABLED] ?: true,
            ttsRate = p[Keys.TTS_RATE] ?: 1.04f,
            ttsPitch = p[Keys.TTS_PITCH] ?: 1.0f,
            continuousConversation = p[Keys.CONTINUOUS_CONVO] ?: true,
            bargeInInterrupt = p[Keys.BARGE_IN] ?: true,
            wakeWordEnabled = p[Keys.WAKE_WORD] ?: false,
            wakeWordPhrase = p[Keys.WAKE_PHRASE] ?: "Hey Aether",
            headsetTriggerEnabled = p[Keys.HEADSET_TRIGGER] ?: true,
            screenSampleIntervalMs = p[Keys.SCREEN_INTERVAL] ?: 2500,
            screenChangeThreshold = p[Keys.SCREEN_THRESHOLD] ?: 4.5f,
            includeUiHierarchy = p[Keys.INCLUDE_UI_TREE] ?: true,
            allowScreenSendToCloud = p[Keys.ALLOW_SCREEN_CLOUD] ?: true,
            autoVerifyActions = p[Keys.AUTO_VERIFY] ?: true,
            maxTaskRetries = p[Keys.MAX_RETRIES] ?: 2,
            adbHost = p[Keys.ADB_HOST] ?: "127.0.0.1",
            adbPort = p[Keys.ADB_PORT] ?: 5555,
            shizukuEnabled = p[Keys.SHIZUKU_ENABLED] ?: false,
            rootEnabled = p[Keys.ROOT_ENABLED] ?: false,
            taskerIntegrationEnabled = p[Keys.TASKER_ENABLED] ?: true,
            floatingOrbEnabled = p[Keys.FLOATING_ORB] ?: false,
            persistConversationHistory = p[Keys.PERSIST_HISTORY] ?: true,
            keepScreenAwakeInLive = p[Keys.KEEP_AWAKE_LIVE] ?: true,
            verboseDiagnostics = p[Keys.VERBOSE_LOGS] ?: false
        )
    }

    suspend fun updateString(key: String, value: String) {
        context.aetherDataStore.edit { p ->
            when (key) {
                "active_provider_id" -> p[Keys.ACTIVE_PROVIDER] = value
                "assistant_name" -> p[Keys.ASSISTANT_NAME] = value
                "system_prompt" -> p[Keys.SYSTEM_PROMPT] = value
                "theme_mode" -> p[Keys.THEME_MODE] = value
                "risk_policy" -> p[Keys.RISK_POLICY] = value
                "wake_word_phrase" -> p[Keys.WAKE_PHRASE] = value
                "adb_host" -> p[Keys.ADB_HOST] = value
            }
        }
    }

    suspend fun updateBoolean(key: String, value: Boolean) {
        context.aetherDataStore.edit { p ->
            when (key) {
                "tts_enabled" -> p[Keys.TTS_ENABLED] = value
                "continuous_convo" -> p[Keys.CONTINUOUS_CONVO] = value
                "barge_in_interrupt" -> p[Keys.BARGE_IN] = value
                "wake_word_enabled" -> p[Keys.WAKE_WORD] = value
                "headset_trigger" -> p[Keys.HEADSET_TRIGGER] = value
                "include_ui_hierarchy" -> p[Keys.INCLUDE_UI_TREE] = value
                "allow_screen_send_to_cloud" -> p[Keys.ALLOW_SCREEN_CLOUD] = value
                "auto_verify_actions" -> p[Keys.AUTO_VERIFY] = value
                "shizuku_enabled" -> p[Keys.SHIZUKU_ENABLED] = value
                "root_enabled" -> p[Keys.ROOT_ENABLED] = value
                "tasker_enabled" -> p[Keys.TASKER_ENABLED] = value
                "floating_orb_enabled" -> p[Keys.FLOATING_ORB] = value
                "persist_history" -> p[Keys.PERSIST_HISTORY] = value
                "keep_awake_live" -> p[Keys.KEEP_AWAKE_LIVE] = value
                "verbose_logs" -> p[Keys.VERBOSE_LOGS] = value
            }
        }
    }

    suspend fun updateInt(key: String, value: Int) {
        context.aetherDataStore.edit { p ->
            when (key) {
                "screen_sample_interval_ms" -> p[Keys.SCREEN_INTERVAL] = value
                "max_task_retries" -> p[Keys.MAX_RETRIES] = value
                "adb_port" -> p[Keys.ADB_PORT] = value
            }
        }
    }

    suspend fun updateFloat(key: String, value: Float) {
        context.aetherDataStore.edit { p ->
            when (key) {
                "tts_rate" -> p[Keys.TTS_RATE] = value
                "tts_pitch" -> p[Keys.TTS_PITCH] = value
                "screen_change_threshold" -> p[Keys.SCREEN_THRESHOLD] = value
            }
        }
    }
}
