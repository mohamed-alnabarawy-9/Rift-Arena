package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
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
        val AIM_ASSIST = booleanPreferencesKey("aim_assist")
        val SFX_VOLUME = floatPreferencesKey("sfx_volume")
        val VOICE_VOLUME = floatPreferencesKey("voice_volume")
        val VIBRATION = booleanPreferencesKey("vibration")
        val GRAPHICS_QUALITY = stringPreferencesKey("graphics_quality")
        val EFFECTS_QUALITY = stringPreferencesKey("effects_quality")
        val BUTTON_SCALE = floatPreferencesKey("button_scale")
        val TWO_FINGER_COMPACT = booleanPreferencesKey("two_finger_compact")
        val MOVEMENT_MODE = stringPreferencesKey("movement_mode")
        val PRIVACY_FG_LOCATION = booleanPreferencesKey("privacy_fg_location")
        val PRIVACY_NO_RECORDING = booleanPreferencesKey("privacy_no_recording")
    }

    val settingsFlow: Flow<GameSettings> = context.settingsDataStore.data.map { prefs ->
        GameSettings(
            aimSensitivity = prefs[Keys.AIM_SENSITIVITY] ?: 1.0f,
            reticleSize = prefs[Keys.RETICLE_SIZE] ?: 1.0f,
            aimAssistEnabled = prefs[Keys.AIM_ASSIST] ?: false,
            sfxVolume = prefs[Keys.SFX_VOLUME] ?: 0.85f,
            voiceVolume = prefs[Keys.VOICE_VOLUME] ?: 0.85f,
            vibrationEnabled = prefs[Keys.VIBRATION] ?: true,
            graphicsQuality = GraphicsQuality.fromWire(prefs[Keys.GRAPHICS_QUALITY]),
            effectsQuality = GraphicsQuality.fromWire(prefs[Keys.EFFECTS_QUALITY]),
            buttonScale = prefs[Keys.BUTTON_SCALE] ?: 1.0f,
            twoFingerCompact = prefs[Keys.TWO_FINGER_COMPACT] ?: false,
            movementMode = MovementMode.fromWire(prefs[Keys.MOVEMENT_MODE]),
            privacyForegroundLocationOnly = prefs[Keys.PRIVACY_FG_LOCATION] ?: true,
            privacyNoVideoRecording = prefs[Keys.PRIVACY_NO_RECORDING] ?: true
        )
    }

    suspend fun updateSettings(transform: (GameSettings) -> GameSettings) {
        context.settingsDataStore.edit { prefs ->
            val current = GameSettings(
                aimSensitivity = prefs[Keys.AIM_SENSITIVITY] ?: 1.0f,
                reticleSize = prefs[Keys.RETICLE_SIZE] ?: 1.0f,
                aimAssistEnabled = prefs[Keys.AIM_ASSIST] ?: false,
                sfxVolume = prefs[Keys.SFX_VOLUME] ?: 0.85f,
                voiceVolume = prefs[Keys.VOICE_VOLUME] ?: 0.85f,
                vibrationEnabled = prefs[Keys.VIBRATION] ?: true,
                graphicsQuality = GraphicsQuality.fromWire(prefs[Keys.GRAPHICS_QUALITY]),
                effectsQuality = GraphicsQuality.fromWire(prefs[Keys.EFFECTS_QUALITY]),
                buttonScale = prefs[Keys.BUTTON_SCALE] ?: 1.0f,
                twoFingerCompact = prefs[Keys.TWO_FINGER_COMPACT] ?: false,
                movementMode = MovementMode.fromWire(prefs[Keys.MOVEMENT_MODE]),
                privacyForegroundLocationOnly = prefs[Keys.PRIVACY_FG_LOCATION] ?: true,
                privacyNoVideoRecording = prefs[Keys.PRIVACY_NO_RECORDING] ?: true
            )
            val next = transform(current)
            prefs[Keys.AIM_SENSITIVITY] = next.aimSensitivity.coerceIn(0.4f, 2.0f)
            prefs[Keys.RETICLE_SIZE] = next.reticleSize.coerceIn(0.6f, 1.8f)
            prefs[Keys.AIM_ASSIST] = next.aimAssistEnabled
            prefs[Keys.SFX_VOLUME] = next.sfxVolume.coerceIn(0f, 1f)
            prefs[Keys.VOICE_VOLUME] = next.voiceVolume.coerceIn(0f, 1f)
            prefs[Keys.VIBRATION] = next.vibrationEnabled
            prefs[Keys.GRAPHICS_QUALITY] = next.graphicsQuality.wireValue
            prefs[Keys.EFFECTS_QUALITY] = next.effectsQuality.wireValue
            prefs[Keys.BUTTON_SCALE] = next.buttonScale.coerceIn(0.8f, 1.35f)
            prefs[Keys.TWO_FINGER_COMPACT] = next.twoFingerCompact
            prefs[Keys.MOVEMENT_MODE] = next.movementMode.wireValue
            prefs[Keys.PRIVACY_FG_LOCATION] = next.privacyForegroundLocationOnly
            prefs[Keys.PRIVACY_NO_RECORDING] = next.privacyNoVideoRecording
        }
    }
}
