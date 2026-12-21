package com.example

import com.example.ar.DepthGridSnapshot
import com.example.data.model.GameMode
import com.example.data.model.RoomPlayer
import com.example.data.model.TeamFormation
import com.example.data.model.WeaponCategory
import com.example.data.model.FireMode
import com.example.data.model.WeaponsCatalog
import com.example.data.repository.GameRulesMath
import com.example.game.CombatEngine
import com.example.game.DetectedPosePerson
import com.example.game.HitZone
import com.example.game.LineOfSightOutcome
import com.example.game.ScreenRect
import com.example.ui.components.WeaponMeshBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
    fun `weapons catalog matches final 4 classes and 13 metallic weapons`() {
        assertEquals(13, WeaponsCatalog.allWeapons.size)
        assertEquals(4, WeaponCategory.entries.size)
        assertEquals(WeaponCategory.entries.toSet(), WeaponsCatalog.allWeapons.map { it.category }.toSet())
        assertEquals(1000, WeaponsCatalog.MAX_HP)
        assertEquals(300, WeaponsCatalog.MAX_TRUSTED_SHOT_DAMAGE)

        // All sniper rifles must be bolt-action with scope zoom >= 4x
        val snipers = WeaponsCatalog.byCategory(WeaponCategory.SNIPER)
        assertEquals(3, snipers.size)
        assertTrue(snipers.all { it.isSniper && it.scopeZoom >= 4f && it.boltCycleMs > 0L })

        // Legacy weapon IDs map cleanly to valid current weapons
        listOf("pulse_pistol", "burst_blaster", "rapid_blaster", "precision_blaster", "g18_rapid").forEach { oldId ->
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
    fun `combat engine evaluates manual crosshair accurately for HEAD, BODY, and NONE`() {
        val me = RoomPlayer(
            playerUid = "me",
            username = "Me",
            team = "ALPHA",
            relX = 0.0,
            relZ = 0.0,
            alive = true
        )
        val enemy = RoomPlayer(
            playerUid = "enemy",
            username = "Target",
            team = "BRAVO",
            relX = 0.0,
            relZ = 8.0,
            alive = true,
            hp = 1000L,
            maxHp = 1000L
        )

        val now = 10_000L
        val liveEnemyPose = DetectedPosePerson(
            centerXNorm = 0.50f,
            centerYNorm = 0.50f,
            fullBodyRectNorm = ScreenRect(0.44f, 0.30f, 0.56f, 0.70f),
            headRectNorm = ScreenRect(0.46f, 0.30f, 0.54f, 0.40f),
            upperBodyRectNorm = ScreenRect(0.44f, 0.40f, 0.56f, 0.52f),
            torsoRectNorm = ScreenRect(0.44f, 0.52f, 0.56f, 0.62f),
            headConfidence = 0.90f,
            bodyConfidence = 0.90f,
            upperBodyConfidence = 0.90f,
            torsoConfidence = 0.90f,
            limbsConfidence = 0.85f,
            shoulderSpanNorm = 0.12f,
            estimatedDistanceMeters = 8.0,
            trackingId = 1,
            trackingAgeFrames = 3,
            trackingLost = false,
            capturedAtMs = now
        )
        val clearDepth = DepthGridSnapshot(
            width = 10,
            height = 10,
            depthMm = ShortArray(100) { 8000.toShort() },
            validCoverageRatio = 0.90f,
            timestampMs = now
        )

        // Looking straight at visible enemy with clear depth hits UPPER_BODY / TORSO at screen center
        val bodyEval = CombatEngine.evaluateCrosshair(
            screenWidth = 1000f,
            screenHeight = 600f,
            crosshairX = 500f,
            crosshairY = 306f,
            cameraAzimuthDeg = 0f,
            cameraPitchDeg = 0f,
            zoomFactor = 1f,
            myPlayer = me,
            allPlayers = listOf(me, enemy),
            useGps = false,
            detectedPoses = listOf(liveEnemyPose),
            poseFrameTimestampMs = now,
            depthGrid = clearDepth,
            nowMs = now
        )
        assertEquals(LineOfSightOutcome.HIT, bodyEval.losOutcome)
        assertNotNull(bodyEval.targeted)
        assertTrue(bodyEval.hitZone in setOf(HitZone.TORSO, HitZone.UPPER_BODY))

        // Looking directly at head height hits HEAD
        val headRect = bodyEval.targeted!!.headRect
        val headEval = CombatEngine.evaluateCrosshair(
            screenWidth = 1000f,
            screenHeight = 600f,
            crosshairX = headRect.centerX,
            crosshairY = headRect.centerY,
            cameraAzimuthDeg = 0f,
            cameraPitchDeg = 0f,
            zoomFactor = 1f,
            myPlayer = me,
            allPlayers = listOf(me, enemy),
            useGps = false,
            detectedPoses = listOf(liveEnemyPose),
            poseFrameTimestampMs = now,
            depthGrid = clearDepth,
            nowMs = now
        )
        assertEquals(LineOfSightOutcome.HIT, headEval.losOutcome)
        assertEquals(HitZone.HEAD, headEval.hitZone)

        // Looking 70 degrees away (no enemy visible in live camera frame) MUST NOT hit or lock onto target
        val awayEval = CombatEngine.evaluateCrosshair(
            screenWidth = 1000f,
            screenHeight = 600f,
            crosshairX = 500f,
            crosshairY = 306f,
            cameraAzimuthDeg = 70f,
            cameraPitchDeg = 0f,
            zoomFactor = 1f,
            myPlayer = me,
            allPlayers = listOf(me, enemy),
            useGps = false,
            detectedPoses = emptyList(),
            depthGrid = clearDepth,
            nowMs = now
        )
        assertEquals(LineOfSightOutcome.NOT_VISIBLE, awayEval.losOutcome)
        assertNull(awayEval.targeted)
        assertEquals(HitZone.NONE, awayEval.hitZone)
    }

    @Test
    fun `match uses strictly 2 distinct weapons full-auto rifle and semi-auto pistol`() {
        assertEquals(2, WeaponsCatalog.matchWeapons.size)
        val rifle = WeaponsCatalog.matchWeaponBySlot(1L)
        val pistol = WeaponsCatalog.matchWeaponBySlot(2L)
        assertEquals("m4_vanguard", rifle.id)
        assertEquals("رشاش آلي", rifle.nameAr)
        assertEquals(FireMode.FULL_AUTO, rifle.fireMode)
        assertEquals(30, rifle.magSize)
        assertEquals(120, rifle.reserveMax)

        assertEquals("g18_tactical", pistol.id)
        assertEquals("مسدس عادي", pistol.nameAr)
        assertEquals(FireMode.SEMI_AUTO, pistol.fireMode)
        assertEquals(12, pistol.magSize)
        assertEquals(48, pistol.reserveMax)

        // Rifle & pistol have independent damage and headshot scaling
        val rifleTorso = CombatEngine.computeShotDamage(rifle, HitZone.TORSO, 10.0)
        val pistolTorso = CombatEngine.computeShotDamage(pistol, HitZone.TORSO, 10.0)
        assertNotEquals(rifleTorso, pistolTorso)
        assertTrue(CombatEngine.computeShotDamage(rifle, HitZone.LIMBS, 10.0) < rifleTorso)
        assertTrue(CombatEngine.computeShotDamage(rifle, HitZone.UPPER_BODY, 10.0) > rifleTorso)
        assertTrue(CombatEngine.computeShotDamage(rifle, HitZone.HEAD, 10.0) > rifleTorso)
    }

    @Test
    fun `pose detection fuses with enemy, rejects bystanders, and guards low-confidence headshots`() {
        val me = RoomPlayer(playerUid = "me", username = "Me", team = "ALPHA", alive = true)
        val enemy = RoomPlayer(playerUid = "enemy", username = "Rival", team = "BRAVO", alive = true, hp = 1000L, maxHp = 1000L)
        val lowConfPose = DetectedPosePerson(
            centerXNorm = 0.5f,
            centerYNorm = 0.5f,
            fullBodyRectNorm = ScreenRect(0.38f, 0.20f, 0.62f, 0.85f),
            headRectNorm = ScreenRect(0.44f, 0.20f, 0.56f, 0.34f),
            upperBodyRectNorm = ScreenRect(0.40f, 0.34f, 0.60f, 0.52f),
            torsoRectNorm = ScreenRect(0.41f, 0.52f, 0.59f, 0.70f),
            headConfidence = 0.55f, // below MIN_HEADSHOT_CONFIDENCE (0.72f)
            bodyConfidence = 0.90f,
            shoulderSpanNorm = 0.16f,
            estimatedDistanceMeters = 4.2
        )
        // Low-confidence head MUST downgrade safely to UPPER_BODY
        assertEquals(HitZone.UPPER_BODY, CombatEngine.classifyPoseHitZone(lowConfPose, 0.5f, 0.27f))
        val now = 20_000L
        val highConfPose = lowConfPose.copy(
            headConfidence = 0.88f,
            upperBodyConfidence = 0.90f,
            torsoConfidence = 0.90f,
            limbsConfidence = 0.88f,
            trackingId = 7,
            trackingAgeFrames = 4,
            trackingLost = false,
            capturedAtMs = now
        )
        assertEquals(HitZone.HEAD, CombatEngine.classifyPoseHitZone(highConfPose, 0.5f, 0.27f))

        val clearDepth = DepthGridSnapshot(
            width = 10,
            height = 10,
            depthMm = ShortArray(100) { 4200.toShort() },
            validCoverageRatio = 0.88f,
            timestampMs = now
        )

        // Pose fused with registered alive enemy + fresh clear Depth16 works even when GPS coordinates are identical indoors
        val fused = CombatEngine.evaluateCrosshair(
            screenWidth = 1000f,
            screenHeight = 600f,
            crosshairX = 500f,
            crosshairY = 162f,
            cameraAzimuthDeg = 12f,
            cameraPitchDeg = 0f,
            zoomFactor = 1f,
            myPlayer = me,
            allPlayers = listOf(me, enemy),
            useGps = true,
            detectedPoses = listOf(highConfPose),
            poseFrameTimestampMs = now,
            depthGrid = clearDepth,
            nowMs = now
        )
        assertEquals(LineOfSightOutcome.HIT, fused.losOutcome)
        assertNotNull(fused.targeted)
        assertTrue(fused.targeted!!.matchedByPose)
        assertEquals(HitZone.HEAD, fused.hitZone)

        // Bystander detected with NO alive enemies MUST NOT target anyone
        val bystander = CombatEngine.evaluateCrosshair(
            screenWidth = 1000f,
            screenHeight = 600f,
            crosshairX = 500f,
            crosshairY = 300f,
            cameraAzimuthDeg = 0f,
            cameraPitchDeg = 0f,
            zoomFactor = 1f,
            myPlayer = me,
            allPlayers = listOf(me),
            useGps = false,
            detectedPoses = listOf(highConfPose),
            poseFrameTimestampMs = now,
            depthGrid = clearDepth,
            nowMs = now
        )
        assertEquals(LineOfSightOutcome.INVALID_TARGET, bystander.losOutcome)
        assertNull(bystander.targeted)
        assertTrue(bystander.poseDetectedWithoutMatch)
        assertEquals(HitZone.NONE, bystander.hitZone)
    }

    @Test
    fun `combo tracker advances 10-20-30-40, ignores duplicate shotId, and resets on miss or timeout`() {
        val tracker = CombatEngine.ComboTracker(timeoutMs = 4000L)
        assertEquals(10, tracker.recordHit("s1", 1000L).lastPoints)
        assertEquals(10, tracker.recordHit("s1", 1200L).lastPoints) // duplicate ignored
        assertEquals(20, tracker.recordHit("s2", 1800L).lastPoints)
        assertEquals(30, tracker.recordHit("s3", 2400L).lastPoints)
        assertEquals(40, tracker.recordHit("s4", 3000L).lastPoints)
        val fifth = tracker.recordHit("s5", 3500L)
        assertEquals(40, fifth.lastPoints)
        assertEquals(5, fifth.streak)
        assertEquals(140, fifth.totalComboPoints)

        // Timeout resets streak back to 0 so next hit starts at +10
        assertEquals(0, tracker.snapshot(9000L).streak)
        assertEquals(10, tracker.recordHit("s6", 9100L).lastPoints)

        // Explicit miss resets streak back to 0
        tracker.recordMiss()
        assertEquals(0, tracker.snapshot(9200L).streak)
    }

    @Test
    fun `combat damage applies headshot multiplier, falloff, and hard cap`() {
        val sniper = WeaponsCatalog.byCategory(WeaponCategory.SNIPER).first()
        val bodyDmg = CombatEngine.computeShotDamage(sniper, HitZone.TORSO, 20.0)
        val headDmg = CombatEngine.computeShotDamage(sniper, HitZone.HEAD, 20.0)
        val farDmg = CombatEngine.computeShotDamage(sniper, HitZone.TORSO, 140.0)
        assertTrue(headDmg > bodyDmg)
        assertTrue(headDmg <= WeaponsCatalog.MAX_TRUSTED_SHOT_DAMAGE)
        assertTrue(farDmg <= bodyDmg)
        assertEquals(0, CombatEngine.computeShotDamage(sniper, HitZone.NONE, 10.0))
    }

    @Test
    fun `shot deduplicator blocks replay shots cleanly`() {
        val dedup = CombatEngine.ShotDeduplicator(maxRemembered = 4)
        assertTrue(dedup.markAndCheckFirst("s1"))
        assertFalse(dedup.markAndCheckFirst("s1"))
        assertFalse(dedup.markAndCheckFirst(""))
        dedup.clear()
        assertTrue(dedup.markAndCheckFirst("s1"))
    }

    @Test
    fun `tutorial has exactly 10 steps and global stats refresh throttles to 24h`() {
        assertEquals(10, CombatEngine.tutorialTips.size)
        val now = 10_000_000_000L
        assertTrue(CombatEngine.shouldRefreshGlobalStats(0L, now))
        assertFalse(CombatEngine.shouldRefreshGlobalStats(now - 60_000L, now))
        assertTrue(CombatEngine.shouldRefreshGlobalStats(now - CombatEngine.GLOBAL_STATS_REFRESH_MS, now))
    }

    @Test
    fun `damage calculation clamps HP cleanly at zero`() {
        assertEquals(974, GameRulesMath.calculateRemainingHp(1000, 26))
        assertEquals(0, GameRulesMath.calculateRemainingHp(30, 64))
        assertEquals(1000, GameRulesMath.calculateRemainingHp(1000, -10))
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
            allPlayersInSafeArena = false,
            entryMode = "GPS_AR"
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
        val testLat = 30.0450
        assertFalse(GameRulesMath.isWithinSafeArena(testLat, arenaLng, arenaLat, arenaLng, 50.0))
        val (withinWithBuffer, dist1) = GameRulesMath.isWithinArenaWithAccuracy(testLat, arenaLng, arenaLat, arenaLng, 50.0, 25.0)
        assertTrue(withinWithBuffer)
        assertTrue(dist1 > 50.0 && dist1 < 75.0)
        val (withinClamped, dist2) = GameRulesMath.isWithinArenaWithAccuracy(30.0454, arenaLng, arenaLat, arenaLng, 50.0, 120.0)
        assertFalse(withinClamped)
        assertTrue(dist2 > 90.0)
    }
}
