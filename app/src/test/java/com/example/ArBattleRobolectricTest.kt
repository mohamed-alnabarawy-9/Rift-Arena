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
    fun `datastore persists settings and movement mode cleanly`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = SettingsRepository(context)
        repo.updateSettings {
            it.copy(
                aimSensitivity = 1.4f,
                aimAssistEnabled = true,
                movementMode = MovementMode.VIRTUAL_MOVEMENT,
                vibrationEnabled = false
            )
        }
        val saved = repo.settingsFlow.first()
        assertEquals(1.4f, saved.aimSensitivity, 0.01f)
        assertTrue(saved.aimAssistEnabled)
        assertEquals(MovementMode.VIRTUAL_MOVEMENT, saved.movementMode)
        assertEquals(false, saved.vibrationEnabled)
    }
}
