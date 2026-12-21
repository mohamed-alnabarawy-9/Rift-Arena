package com.example

import com.example.ar.AprilTagCodec
import com.example.ar.DepthGridSnapshot
import com.example.ar.MultiPersonIdAssociator
import com.example.ar.OcclusionStatus
import com.example.ar.Quat
import com.example.ar.SharedCalibrationMethod
import com.example.ar.SharedPose
import com.example.ar.SpatialFrameTransform
import com.example.ar.TrackingJumpGuard
import com.example.ar.Vec3
import com.example.data.model.RoomPlayer
import com.example.data.model.TeamSide
import com.example.data.repository.GameRulesMath
import com.example.game.CombatEngine
import com.example.game.DetectedPosePerson
import com.example.game.HitZone
import com.example.game.LineOfSightOutcome
import com.example.game.ScreenRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class SharedArSystemsUnitTest {

    @Test
    fun spatialFrameTransform_roundTripsTranslationAndRotation() {
        val halfYaw = Math.toRadians(90.0 * 0.5).toFloat()
        val origin = SharedPose(
            position = Vec3(2.0f, 0.5f, -3.0f),
            rotation = Quat(0f, sin(halfYaw), 0f, cos(halfYaw)).normalized()
        )
        val transform = SpatialFrameTransform(origin, SharedCalibrationMethod.CLOUD_ANCHOR)

        val worldPt = Vec3(4.5f, 1.2f, -1.0f)
        val sharedPt = transform.worldPointToShared(worldPt)
        val backToWorld = transform.sharedPointToWorld(sharedPt)

        assertEquals(worldPt.x, backToWorld.x, 1e-4f)
        assertEquals(worldPt.y, backToWorld.y, 1e-4f)
        assertEquals(worldPt.z, backToWorld.z, 1e-4f)

        // Origin maps to (0,0,0) in shared space
        val originInShared = transform.worldPointToShared(origin.position)
        assertEquals(0f, originInShared.x, 1e-4f)
        assertEquals(0f, originInShared.y, 1e-4f)
        assertEquals(0f, originInShared.z, 1e-4f)
    }

    @Test
    fun trackingJumpGuard_rejectsSuddenJumpAndAcceptsStableRelocalization() {
        val guard = TrackingJumpGuard(maxSingleStepMeters = 2.0f, maxStepSpeedMps = 6.0f)
        assertTrue(guard.evaluate(Vec3(0f, 0f, 0f), 1000L))
        assertTrue(guard.evaluate(Vec3(0.4f, 0f, -0.2f), 1100L))
        // Sudden 8m jump rejected
        assertFalse(guard.evaluate(Vec3(8.0f, 0f, 0f), 1200L))
        // Repeated stable readings at new location eventually relocalize cleanly
        repeat(5) { idx ->
            guard.evaluate(Vec3(8.0f, 0f, 0f), 1300L + idx * 100L)
        }
        assertTrue(guard.evaluate(Vec3(8.05f, 0f, 0f), 1900L))
    }

    @Test
    fun depthGrid_blocksDirectHitWhenCoverCloserThanEnemy() {
        val width = 10
        val height = 10
        // Entire depth image shows a sofa/wall at 1.8m (1800mm)
        val sofaDepth = ShortArray(width * height) { 1800.toShort() }
        val grid = DepthGridSnapshot(width, height, sofaDepth, validCoverageRatio = 0.85f, timestampMs = 1000L)

        // Enemy stands at 4.5m behind the 1.8m sofa
        val occluded = grid.evaluateOcclusion(0.5f, 0.5f, targetDistanceMeters = 4.5)
        assertTrue(occluded.reliable)
        assertEquals(OcclusionStatus.OCCLUDED_BY_COVER, occluded.status)
        assertEquals(1.8f, occluded.obstacleDistanceMeters ?: 0f, 0.05f)

        // Enemy peeks closer (1.6m) in front of the 1.8m cover -> CLEAR
        val peeking = grid.evaluateOcclusion(0.5f, 0.5f, targetDistanceMeters = 1.6)
        assertTrue(peeking.reliable)
        assertEquals(OcclusionStatus.CLEAR, peeking.status)

        // Low-coverage grid MUST report unreliable honestly
        val sparse = grid.copy(validCoverageRatio = 0.05f)
        val unreliable = sparse.evaluateOcclusion(0.5f, 0.5f, targetDistanceMeters = 4.5)
        assertFalse(unreliable.reliable)
        assertEquals(OcclusionStatus.DEPTH_UNRELIABLE, unreliable.status)
    }

    @Test
    fun aprilTagCodec_matchesAllRotationsAndCorrectsSingleBitError() {
        val code0 = AprilTagCodec.TAG36H11_CODES[0]
        var rotated = code0
        for (rot in 0 until 4) {
            val match = AprilTagCodec.matchTag36h11(rotated, maxHamming = 2)
            assertNotNull("Failed matching rotation $rot", match)
            assertEquals(0, match!!.id)
            rotated = AprilTagCodec.rotateCode90CW(rotated)
        }

        // Flip 2 bits -> still recovers ID 0
        val corrupted = code0 xor (1L shl 3) xor (1L shl 17)
        val recovered = AprilTagCodec.matchTag36h11(corrupted, maxHamming = 2)
        assertNotNull(recovered)
        assertEquals(0, recovered!!.id)
        assertEquals(2, recovered.hammingDistance)

        // Generated 10x10 matrix keeps white quiet zone and black border
        val grid = AprilTagCodec.generateMarkerGrid10x10(0)
        assertTrue(grid[0][0]) // quiet zone white
        assertFalse(grid[1][1]) // black border
    }

    @Test
    fun multiPersonAssociator_preservesIdsAcrossFrames() {
        val associator = MultiPersonIdAssociator(maxLostFrames = 4)
        val pA = DetectedPosePerson(
            centerXNorm = 0.30f, centerYNorm = 0.50f,
            fullBodyRectNorm = ScreenRect(0.20f, 0.25f, 0.40f, 0.75f),
            headRectNorm = ScreenRect(0.25f, 0.25f, 0.35f, 0.35f),
            upperBodyRectNorm = ScreenRect(0.22f, 0.35f, 0.38f, 0.50f),
            torsoRectNorm = ScreenRect(0.22f, 0.50f, 0.38f, 0.65f),
            headConfidence = 0.9f, bodyConfidence = 0.9f,
            shoulderSpanNorm = 0.14f, estimatedDistanceMeters = 3.0
        )
        val pB = pA.copy(
            centerXNorm = 0.72f,
            fullBodyRectNorm = ScreenRect(0.62f, 0.25f, 0.82f, 0.75f),
            headRectNorm = ScreenRect(0.67f, 0.25f, 0.77f, 0.35f),
            upperBodyRectNorm = ScreenRect(0.64f, 0.35f, 0.80f, 0.50f),
            torsoRectNorm = ScreenRect(0.64f, 0.50f, 0.80f, 0.65f)
        )

        val frame1 = associator.update(listOf(pA, pB))
        assertEquals(2, frame1.size)
        val idA = frame1[0].trackingId
        val idB = frame1[1].trackingId
        assertTrue(idA != idB)

        // Slight movement keeps identical IDs
        val pAMoved = pA.copy(
            centerXNorm = 0.33f,
            fullBodyRectNorm = ScreenRect(0.23f, 0.26f, 0.43f, 0.76f)
        )
        val frame2 = associator.update(listOf(pB, pAMoved))
        assertEquals(idB, frame2[0].trackingId)
        assertEquals(idA, frame2[1].trackingId)
        assertEquals(2, frame2[1].trackingAgeFrames)
    }

    @Test
    fun combatEngine_blocksShotWhenOccludedOrTrackingLost() {
        val me = RoomPlayer(
            playerUid = "me", team = TeamSide.ALPHA.wireValue, alive = true,
            trackingState = "TRACKING", sharedX = 0.0, sharedY = 0.0, sharedZ = 0.001
        )
        val enemy = RoomPlayer(
            playerUid = "enemy", team = TeamSide.BRAVO.wireValue, alive = true,
            trackingState = "TRACKING", sharedX = 0.0, sharedY = 0.0, sharedZ = -5.0
        )
        val now = 5000L
        val enemyPose = DetectedPosePerson(
            centerXNorm = 0.50f,
            centerYNorm = 0.50f,
            fullBodyRectNorm = ScreenRect(0.42f, 0.25f, 0.58f, 0.78f),
            headRectNorm = ScreenRect(0.45f, 0.25f, 0.55f, 0.36f),
            upperBodyRectNorm = ScreenRect(0.42f, 0.36f, 0.58f, 0.52f),
            torsoRectNorm = ScreenRect(0.42f, 0.52f, 0.58f, 0.68f),
            headConfidence = 0.90f,
            bodyConfidence = 0.90f,
            upperBodyConfidence = 0.90f,
            torsoConfidence = 0.90f,
            limbsConfidence = 0.88f,
            shoulderSpanNorm = 0.14f,
            estimatedDistanceMeters = 5.0,
            trackingId = 3,
            trackingAgeFrames = 4,
            trackingLost = false,
            capturedAtMs = now
        )
        val wallDepth = DepthGridSnapshot(
            width = 8, height = 8,
            depthMm = ShortArray(64) { 2000.toShort() }, // 2.0m wall in front of 5.0m enemy
            validCoverageRatio = 0.9f,
            timestampMs = now
        )

        val blockedByCover = CombatEngine.evaluateCrosshair(
            screenWidth = 1000f, screenHeight = 500f,
            crosshairX = 500f, crosshairY = 250f,
            cameraAzimuthDeg = 0f, cameraPitchDeg = 0f, zoomFactor = 1f,
            myPlayer = me, allPlayers = listOf(me, enemy),
            useGps = false,
            detectedPoses = listOf(enemyPose),
            poseFrameTimestampMs = now,
            depthGrid = wallDepth,
            arTrackingSafe = true,
            nowMs = now
        )
        assertNull(blockedByCover.targeted)
        assertEquals(HitZone.NONE, blockedByCover.hitZone)
        assertEquals(LineOfSightOutcome.BLOCKED_BY_COVER, blockedByCover.losOutcome)
        assertTrue(blockedByCover.occludedByCover)
        assertTrue(blockedByCover.occlusionReliable)

        val blockedByTrackingLoss = CombatEngine.evaluateCrosshair(
            screenWidth = 1000f, screenHeight = 500f,
            crosshairX = 500f, crosshairY = 250f,
            cameraAzimuthDeg = 0f, cameraPitchDeg = 0f, zoomFactor = 1f,
            myPlayer = me, allPlayers = listOf(me, enemy),
            useGps = false,
            detectedPoses = listOf(enemyPose),
            poseFrameTimestampMs = now,
            depthGrid = wallDepth,
            arTrackingSafe = false,
            nowMs = now
        )
        assertNull(blockedByTrackingLoss.targeted)
        assertEquals(LineOfSightOutcome.TRACKING_UNRELIABLE, blockedByTrackingLoss.losOutcome)
        assertNotNull(blockedByTrackingLoss.blockedReasonAr)
    }

    @Test
    fun validateMatchStart_sharedArSkipsGpsButRequiresCalibration() {
        val uncalibrated = GameRulesMath.validateMatchStart(
            arenaCalibrated = false,
            playerCount = 2,
            allPlayersReady = true,
            allPlayersInSafeArena = false,
            entryMode = "SHARED_AR"
        )
        assertNotNull(uncalibrated)

        val readyNoGps = GameRulesMath.validateMatchStart(
            arenaCalibrated = true,
            playerCount = 2,
            allPlayersReady = true,
            allPlayersInSafeArena = false,
            entryMode = "SHARED_AR"
        )
        assertNull(readyNoGps)
    }
}
