package com.example

import com.example.data.model.GameMode
import com.example.data.model.TeamFormation
import com.example.data.model.WeaponCategory
import com.example.data.model.WeaponsCatalog
import com.example.data.repository.GameRulesMath
import com.example.ui.components.WeaponMeshBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GameLogicUnitTest {

    @Test
    fun `username key ensures case-insensitive uniqueness for English and Arabic`() {
        assertEquals(
            GameRulesMath.toUsernameKey("Falcon_1"),
            GameRulesMath.toUsernameKey("  falcon_1  ")
        )
        assertEquals(
            GameRulesMath.toUsernameKey("صقر العرب"),
            GameRulesMath.toUsernameKey("صقر   العرب")
        )
        assertNotEquals(
            GameRulesMath.toUsernameKey("صقر العرب"),
            GameRulesMath.toUsernameKey("ذئب الصحراء")
        )
        assertTrue(GameRulesMath.toUsernameKey("صقر العرب").matches(Regex("^[a-zA-Z0-9_\\-]+$")))
    }

    @Test
    fun `all 9 team battle formations exist and respect 12-player cap`() {
        val codes = TeamFormation.teamFormations.map { it.code }.toSet()
        val required = setOf("1v1", "2v1", "2v2", "3v1", "3v2", "3v3", "4v4", "5v5", "6v6")
        assertEquals(required, codes)
        assertTrue(TeamFormation.entries.all { it.maxPlayers <= 12 })
    }

    @Test
    fun `weapons catalog matches required specs and limits`() {
        assertEquals(21, WeaponsCatalog.allWeapons.size)
        assertEquals(WeaponCategory.entries.toSet(), WeaponsCatalog.allWeapons.map { it.category }.toSet())
        assertEquals(200, WeaponsCatalog.MAX_HP)
        assertEquals(10, WeaponsCatalog.MAX_KNIVES_PER_ROUND)
        assertEquals(2, WeaponsCatalog.MAX_GLOO_WALLS_PER_ROUND)

        // Legacy weapon IDs map cleanly to valid upgraded weapons
        listOf("pulse_pistol", "burst_blaster", "rapid_blaster", "precision_blaster", "scatter_blaster").forEach { oldId ->
            val mapped = WeaponsCatalog.byId(oldId)
            assertTrue("Expected valid weapon for alias $oldId", mapped.id.isNotBlank())
        }

        // Every weapon builds a non-empty 3D mesh
        WeaponsCatalog.allWeapons.forEach { w ->
            val mesh = WeaponMeshBuilder.build(w)
            assertTrue("Weapon ${w.id} should produce 3D faces", mesh.faces.isNotEmpty())
        }
    }

    @Test
    fun `damage calculation clamps HP cleanly at zero`() {
        assertEquals(174, GameRulesMath.calculateRemainingHp(200, 26))
        assertEquals(0, GameRulesMath.calculateRemainingHp(30, 64))
        assertEquals(200, GameRulesMath.calculateRemainingHp(200, -10))
    }

    @Test
    fun `reload consumes reserve ammo accurately without overflowing magazine`() {
        val (mag1, res1) = GameRulesMath.calculateReload(magAmmo = 5, magSize = 15, reserveAmmo = 60)
        assertEquals(15, mag1)
        assertEquals(50, res1)

        val (mag2, res2) = GameRulesMath.calculateReload(magAmmo = 5, magSize = 15, reserveAmmo = 4)
        assertEquals(9, mag2)
        assertEquals(0, res2)
    }

    @Test
    fun `auto switches to knife only when both weapons are completely empty`() {
        assertTrue(GameRulesMath.shouldAutoSwitchToKnife(0, 0, 0, 0))
        assertFalse(GameRulesMath.shouldAutoSwitchToKnife(1, 0, 0, 0))
        assertFalse(GameRulesMath.shouldAutoSwitchToKnife(0, 0, 0, 12))
    }

    @Test
    fun `gps safe arena geofence detects inside and outside correctly`() {
        val arenaLat = 30.0444
        val arenaLng = 31.2357
        assertTrue(GameRulesMath.isWithinSafeArena(30.0445, 31.2357, arenaLat, arenaLng, 50.0))
        assertFalse(GameRulesMath.isWithinSafeArena(30.0460, 31.2357, arenaLat, arenaLng, 50.0))
    }

    @Test
    fun `room codes are 6 uppercase alphanumeric chars`() {
        val code = GameRulesMath.generateRoomCode()
        assertEquals(6, code.length)
        assertTrue(code.matches(Regex("^[A-Z0-9]{6}$")))
    }

    @Test
    fun `game mode wire values round-trip safely`() {
        assertEquals(GameMode.TEAM_BATTLE, GameMode.fromWire("TEAM_BATTLE"))
        assertEquals(GameMode.BATTLE_ROYALE, GameMode.fromWire("BATTLE_ROYALE"))
        assertEquals(GameMode.TEAM_BATTLE, GameMode.fromWire("UNKNOWN"))
    }

    @Test
    fun `private match start validation blocks missing requirements and passes when ready`() {
        val tooFew = GameRulesMath.validateMatchStart(
            arenaCalibrated = true,
            playerCount = 1,
            allPlayersReady = true,
            allPlayersInSafeArena = true
        )
        assertTrue(tooFew != null && tooFew.contains("لاعبين"))

        val uncalibrated = GameRulesMath.validateMatchStart(
            arenaCalibrated = false,
            playerCount = 2,
            allPlayersReady = true,
            allPlayersInSafeArena = true
        )
        assertTrue(uncalibrated != null && uncalibrated.contains("معايرة"))

        val unready = GameRulesMath.validateMatchStart(
            arenaCalibrated = true,
            playerCount = 2,
            allPlayersReady = false,
            allPlayersInSafeArena = true
        )
        assertTrue(unready != null && unready.contains("الجاهزية"))

        val outOfArena = GameRulesMath.validateMatchStart(
            arenaCalibrated = true,
            playerCount = 2,
            allPlayersReady = true,
            allPlayersInSafeArena = false
        )
        assertTrue(outOfArena != null && outOfArena.contains("خارج حدود"))

        val ready = GameRulesMath.validateMatchStart(
            arenaCalibrated = true,
            playerCount = 4,
            allPlayersReady = true,
            allPlayersInSafeArena = true
        )
        assertEquals(null, ready)
    }

    @Test
    fun `camera scan mode skips GPS geofence check while preserving calibration and readiness gates`() {
        val uncalibrated = GameRulesMath.validateMatchStart(
            arenaCalibrated = false,
            playerCount = 2,
            allPlayersReady = true,
            allPlayersInSafeArena = false,
            entryMode = "CAMERA_SCAN"
        )
        assertTrue(uncalibrated != null && uncalibrated.contains("مسح الساحة"))

        val unreadyScan = GameRulesMath.validateMatchStart(
            arenaCalibrated = true,
            playerCount = 2,
            allPlayersReady = false,
            allPlayersInSafeArena = false,
            entryMode = "CAMERA_SCAN"
        )
        assertTrue(unreadyScan != null && unreadyScan.contains("الجاهزية"))

        val readyScan = GameRulesMath.validateMatchStart(
            arenaCalibrated = true,
            playerCount = 2,
            allPlayersReady = true,
            allPlayersInSafeArena = false,
            entryMode = "CAMERA_SCAN"
        )
        assertEquals(null, readyScan)
    }

    @Test
    fun `gps accuracy buffer allows realistic indoor drift up to 40m clamp`() {
        val arenaLat = 30.0444
        val arenaLng = 31.2357
        // ~67m north of center: outside 50m without accuracy buffer, inside with 25m accuracy buffer
        val testLat = 30.0450
        assertFalse(GameRulesMath.isWithinSafeArena(testLat, arenaLng, arenaLat, arenaLng, 50.0))
        val (withinWithBuffer, dist1) = GameRulesMath.isWithinArenaWithAccuracy(testLat, arenaLng, arenaLat, arenaLng, 50.0, 25.0)
        assertTrue(withinWithBuffer)
        assertTrue(dist1 > 50.0 && dist1 < 75.0)
        // ~111m north: still outside even when accuracy buffer clamps at 40m
        val (withinClamped, dist2) = GameRulesMath.isWithinArenaWithAccuracy(30.0454, arenaLng, arenaLat, arenaLng, 50.0, 120.0)
        assertFalse(withinClamped)
        assertTrue(dist2 > 90.0)
    }
}
