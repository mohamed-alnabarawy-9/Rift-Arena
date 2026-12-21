package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.GameSettings
import com.example.data.model.GraphicsQuality
import com.example.data.model.MovementMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "ar_battle_settings"
)

class SettingsRepository(private val context: Context) {
    private object Keys {
        val AIM_SENSITIVITY = floatPreferencesKey("aim_sensitivity")
        val RETICLE_SIZE = floatPreferencesKey("reticle_size")
        val SFX_VOLUME = floatPreferencesKey("sfx_volume")
        val VOICE_VOLUME = floatPreferencesKey("voice_volume")
        val VIBRATION = booleanPreferencesKey("vibration")
        val GRAPHICS_QUALITY = stringPreferencesKey("graphics_quality")
        val EFFECTS_QUALITY = stringPreferencesKey("effects_quality")
        val BUTTON_SCALE = floatPreferencesKey("button_scale")
        val MOVEMENT_MODE = stringPreferencesKey("movement_mode")
        val SENSOR_CROUCH_ENABLED = booleanPreferencesKey("sensor_crouch_enabled")
        val CROUCH_SENSITIVITY = floatPreferencesKey("crouch_sensitivity")
        val FALLBACK_CROUCH_TOGGLE = booleanPreferencesKey("fallback_crouch_toggle")
        val SHOW_HUD_TIPS = booleanPreferencesKey("show_hud_tips")
        val TUTORIAL_COMPLETED = booleanPreferencesKey("tutorial_completed")
        val CACHED_TOTAL_PLAYERS = longPreferencesKey("cached_total_players")
        val CACHED_PLAYER_RANK = longPreferencesKey("cached_player_rank")
        val LAST_GLOBAL_STATS_REFRESH = longPreferencesKey("last_global_stats_refresh")
        val REDUCE_DAMAGE_EFFECTS = booleanPreferencesKey("reduce_damage_effects")
        val PRIVACY_FG_LOCATION = booleanPreferencesKey("privacy_fg_location")
        val PRIVACY_NO_RECORDING = booleanPreferencesKey("privacy_no_recording")
    }

    private fun readFrom(prefs: Preferences): GameSettings = GameSettings(
        aimSensitivity = prefs[Keys.AIM_SENSITIVITY] ?: 1.0f,
        reticleSize = prefs[Keys.RETICLE_SIZE] ?: 1.0f,
        sfxVolume = prefs[Keys.SFX_VOLUME] ?: 0.85f,
        voiceVolume = prefs[Keys.VOICE_VOLUME] ?: 0.85f,
        vibrationEnabled = prefs[Keys.VIBRATION] ?: true,
        graphicsQuality = GraphicsQuality.fromWire(prefs[Keys.GRAPHICS_QUALITY]),
        effectsQuality = GraphicsQuality.fromWire(prefs[Keys.EFFECTS_QUALITY]),
        buttonScale = prefs[Keys.BUTTON_SCALE] ?: 1.0f,
        movementMode = MovementMode.fromWire(prefs[Keys.MOVEMENT_MODE]),
        sensorCrouchEnabled = prefs[Keys.SENSOR_CROUCH_ENABLED] ?: true,
        crouchSensitivity = prefs[Keys.CROUCH_SENSITIVITY] ?: 1.0f,
        fallbackCrouchToggleEnabled = prefs[Keys.FALLBACK_CROUCH_TOGGLE] ?: false,
        showHudTips = prefs[Keys.SHOW_HUD_TIPS] ?: true,
        tutorialCompleted = prefs[Keys.TUTORIAL_COMPLETED] ?: false,
        cachedTotalPlayers = prefs[Keys.CACHED_TOTAL_PLAYERS] ?: 0L,
        cachedPlayerRank = prefs[Keys.CACHED_PLAYER_RANK] ?: 0L,
        lastGlobalStatsRefreshMillis = prefs[Keys.LAST_GLOBAL_STATS_REFRESH] ?: 0L,
        reduceDamageEffects = prefs[Keys.REDUCE_DAMAGE_EFFECTS] ?: false,
        privacyForegroundLocationOnly = prefs[Keys.PRIVACY_FG_LOCATION] ?: true,
        privacyNoVideoRecording = prefs[Keys.PRIVACY_NO_RECORDING] ?: true
    )

    val settingsFlow: Flow<GameSettings> = context.settingsDataStore.data.map(::readFrom)

    suspend fun updateSettings(transform: (GameSettings) -> GameSettings) {
        context.settingsDataStore.edit { prefs ->
            val next = transform(readFrom(prefs))
            prefs[Keys.AIM_SENSITIVITY] = next.aimSensitivity.coerceIn(0.4f, 2.0f)
            prefs[Keys.RETICLE_SIZE] = next.reticleSize.coerceIn(0.6f, 1.8f)
            prefs[Keys.SFX_VOLUME] = next.sfxVolume.coerceIn(0f, 1f)
            prefs[Keys.VOICE_VOLUME] = next.voiceVolume.coerceIn(0f, 1f)
            prefs[Keys.VIBRATION] = next.vibrationEnabled
            prefs[Keys.GRAPHICS_QUALITY] = next.graphicsQuality.wireValue
            prefs[Keys.EFFECTS_QUALITY] = next.effectsQuality.wireValue
            prefs[Keys.BUTTON_SCALE] = next.buttonScale.coerceIn(0.8f, 1.35f)
            prefs[Keys.MOVEMENT_MODE] = next.movementMode.wireValue
            prefs[Keys.SENSOR_CROUCH_ENABLED] = next.sensorCrouchEnabled
            prefs[Keys.CROUCH_SENSITIVITY] = next.crouchSensitivity.coerceIn(0.6f, 1.8f)
            prefs[Keys.FALLBACK_CROUCH_TOGGLE] = next.fallbackCrouchToggleEnabled
            prefs[Keys.SHOW_HUD_TIPS] = next.showHudTips
            prefs[Keys.TUTORIAL_COMPLETED] = next.tutorialCompleted
            prefs[Keys.CACHED_TOTAL_PLAYERS] = next.cachedTotalPlayers.coerceAtLeast(0L)
            prefs[Keys.CACHED_PLAYER_RANK] = next.cachedPlayerRank.coerceAtLeast(0L)
            prefs[Keys.LAST_GLOBAL_STATS_REFRESH] = next.lastGlobalStatsRefreshMillis.coerceAtLeast(0L)
            prefs[Keys.REDUCE_DAMAGE_EFFECTS] = next.reduceDamageEffects
            prefs[Keys.PRIVACY_FG_LOCATION] = next.privacyForegroundLocationOnly
            prefs[Keys.PRIVACY_NO_RECORDING] = next.privacyNoVideoRecording
        }
    }
}
