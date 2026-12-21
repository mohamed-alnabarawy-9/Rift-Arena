package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.MovementMode
import com.example.data.preferences.SettingsRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ArBattleRobolectricTest {

    @Test
    fun `app name and required Arabic messages match spec`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("RIFT ARENA", context.getString(R.string.app_name))
        assertEquals("ساحة القتال الواقعية", context.getString(R.string.app_name_ar))
        assertTrue(context.getString(R.string.auth_limitation_note).contains("Google"))
        assertTrue(context.getString(R.string.mic_local_only_notice).contains("محليًا"))
        assertEquals("شات الغرفة", context.getString(R.string.room_chat_title))
        assertEquals("انحناء نشط", context.getString(R.string.crouch_active_badge))
        assertEquals("عدد اللاعبين المسجلين", context.getString(R.string.registered_players_label))
        assertEquals(
            "تعذر استخدام هذا الاسم، يوجد لاعب آخر يستخدمه. يرجى اختيار اسم آخر",
            context.getString(R.string.error_username_taken)
        )
        assertEquals(
            "مغلق — انتظر التحديث الجديد عام 2027",
            context.getString(R.string.locked_future_update)
        )
    }

    @Test
    fun `datastore persists auto-crouch, tutorial, and offline global stats cache cleanly`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = SettingsRepository(context)
        repo.updateSettings {
            it.copy(
                aimSensitivity = 1.4f,
                sensorCrouchEnabled = true,
                crouchSensitivity = 1.3f,
                fallbackCrouchToggleEnabled = true,
                showHudTips = false,
                tutorialCompleted = true,
                cachedTotalPlayers = 128L,
                cachedPlayerRank = 42L,
                lastGlobalStatsRefreshMillis = 123456L,
                movementMode = MovementMode.REAL_MOVEMENT,
                vibrationEnabled = false,
                reduceDamageEffects = true
            )
        }
        val saved = repo.settingsFlow.first()
        assertEquals(1.4f, saved.aimSensitivity, 0.01f)
        assertTrue(saved.sensorCrouchEnabled)
        assertEquals(1.3f, saved.crouchSensitivity, 0.01f)
        assertTrue(saved.fallbackCrouchToggleEnabled)
        assertEquals(false, saved.showHudTips)
        assertTrue(saved.tutorialCompleted)
        assertEquals(128L, saved.cachedTotalPlayers)
        assertEquals(42L, saved.cachedPlayerRank)
        assertEquals(MovementMode.REAL_MOVEMENT, saved.movementMode)
        assertEquals(false, saved.vibrationEnabled)
        assertTrue(saved.reduceDamageEffects)
    }
}
