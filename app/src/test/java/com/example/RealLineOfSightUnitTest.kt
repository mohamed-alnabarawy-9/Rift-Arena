package com.example

import com.example.ar.DepthGridSnapshot
import com.example.data.model.RoomPlayer
import com.example.data.model.TeamSide
import com.example.game.CombatEngine
import com.example.game.DetectedPosePerson
import com.example.game.HitZone
import com.example.game.LineOfSightOutcome
import com.example.game.ScreenRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Exhaustive automated verification of the strict Fail-Closed Real Line of Sight gatekeeper.
 * Covers all 12 mandatory combat safety cases plus extra edge cases (partial cover, low coverage,
 * unstable trackingId age, stale depth TTL).
 */
class RealLineOfSightUnitTest {

    private val now = 1_700_000_000_000L
    private val w = 1000f
    private val h = 600f

    private fun mePlayer(): RoomPlayer = RoomPlayer(
        playerUid = "me_uid",
        username = "Shooter",
        team = TeamSide.ALPHA.wireValue,
        alive = true,
        hp = 1000L,
        maxHp = 1000L,
        trackingState = "TRACKING",
        sharedX = 0.0,
        sharedY = 0.0,
        sharedZ = 0.001
    )

    private fun enemyPlayer(
        uid: String = "enemy_uid",
        sharedX: Double = 0.0,
        sharedZ: Double = -4.0,
        team: String = TeamSide.BRAVO.wireValue,
        alive: Boolean = true
    ): RoomPlayer = RoomPlayer(
        playerUid = uid,
        username = "Enemy",
        team = team,
        alive = alive,
        hp = 1000L,
        maxHp = 1000L,
        trackingState = "TRACKING",
        sharedX = sharedX,
        sharedY = 0.0,
        sharedZ = sharedZ
    )

    private fun freshPose(
        headConf: Float = 0.92f,
        bodyConf: Float = 0.90f,
        upperConf: Float = 0.90f,
        torsoConf: Float = 0.90f,
        limbsConf: Float = 0.88f,
        trackingId: Int = 11,
        trackingAgeFrames: Int = 4,
        trackingLost: Boolean = false,
        capturedAtMs: Long = now,
        distMeters: Double = 4.0,
        rectLeft: Float = 0.40f,
        rectRight: Float = 0.60f,
        rectTop: Float = 0.18f,
        rectBottom: Float = 0.86f
    ): DetectedPosePerson = DetectedPosePerson(
        centerXNorm = (rectLeft + rectRight) * 0.5f,
        centerYNorm = (rectTop + rectBottom) * 0.5f,
        fullBodyRectNorm = ScreenRect(rectLeft, rectTop, rectRight, rectBottom),
        headRectNorm = ScreenRect(rectLeft + 0.04f, rectTop, rectRight - 0.04f, rectTop + 0.14f),
        upperBodyRectNorm = ScreenRect(rectLeft + 0.01f, rectTop + 0.14f, rectRight - 0.01f, rectTop + 0.30f),
        torsoRectNorm = ScreenRect(rectLeft + 0.02f, rectTop + 0.30f, rectRight - 0.02f, rectTop + 0.48f),
        headConfidence = headConf,
        bodyConfidence = bodyConf,
        upperBodyConfidence = upperConf,
        torsoConfidence = torsoConf,
        limbsConfidence = limbsConf,
        shoulderSpanNorm = 0.14f,
        estimatedDistanceMeters = distMeters,
        trackingId = trackingId,
        trackingAgeFrames = trackingAgeFrames,
        trackingLost = trackingLost,
        capturedAtMs = capturedAtMs
    )

    private fun uniformDepth(
        distanceMm: Short,
        coverage: Float = 0.90f,
        timestampMs: Long = now,
        isRealDepthApi: Boolean = true,
        gridW: Int = 10,
        gridH: Int = 10
    ): DepthGridSnapshot = DepthGridSnapshot(
        width = gridW,
        height = gridH,
        depthMm = ShortArray(gridW * gridH) { distanceMm },
        validCoverageRatio = coverage,
        timestampMs = timestampMs,
        isRealDepthApi = isRealDepthApi
    )

    private fun partialCoverDepth(
        coverRowStartNorm: Float = 0.42f,
        coverDistanceMm: Short = 1800,
        backgroundDistanceMm: Short = 4200,
        gridW: Int = 20,
        gridH: Int = 20
    ): DepthGridSnapshot {
        val data = ShortArray(gridW * gridH)
        for (y in 0 until gridH) {
            val v = y.toFloat() / (gridH - 1).toFloat()
            val d = if (v >= coverRowStartNorm) coverDistanceMm else backgroundDistanceMm
            for (x in 0 until gridW) {
                data[y * gridW + x] = d
            }
        }
        return DepthGridSnapshot(
            width = gridW,
            height = gridH,
            depthMm = data,
            validCoverageRatio = 0.92f,
            timestampMs = now,
            isRealDepthApi = true
        )
    }

    // 1. Visible enemy, crosshair hits -> HIT
    @Test
    fun case01_visibleEnemyCrosshairHits_returnsHit() {
        val me = mePlayer()
        val enemy = enemyPlayer()
        val pose = freshPose()
        val res = CombatEngine.evaluateCrosshair(
            screenWidth = w, screenHeight = h,
            crosshairX = 500f, crosshairY = h * 0.54f,
            cameraAzimuthDeg = 0f, cameraPitchDeg = 0f, zoomFactor = 1f,
            myPlayer = me, allPlayers = listOf(me, enemy), useGps = false,
            detectedPoses = listOf(pose), poseFrameTimestampMs = now,
            depthGrid = uniformDepth(4000),
            nowMs = now
        )
        assertEquals(LineOfSightOutcome.HIT, res.losOutcome)
        assertNotNull(res.targeted)
        assertEquals(HitZone.TORSO, res.hitZone)
    }

    // 2. Visible enemy, crosshair misses -> NOT_VISIBLE, zero hit
    @Test
    fun case02_visibleEnemyCrosshairMisses_returnsNoHit() {
        val me = mePlayer()
        val enemy = enemyPlayer()
        val pose = freshPose()
        val res = CombatEngine.evaluateCrosshair(
            screenWidth = w, screenHeight = h,
            crosshairX = 120f, crosshairY = 120f,
            cameraAzimuthDeg = 0f, cameraPitchDeg = 0f, zoomFactor = 1f,
            myPlayer = me, allPlayers = listOf(me, enemy), useGps = false,
            detectedPoses = listOf(pose), poseFrameTimestampMs = now,
            depthGrid = uniformDepth(4000),
            nowMs = now
        )
        assertEquals(LineOfSightOutcome.NOT_VISIBLE, res.losOutcome)
        assertNull(res.targeted)
        assertEquals(HitZone.NONE, res.hitZone)
    }

    // 3. Enemy outside camera FOV -> NOT_VISIBLE
    @Test
    fun case03_enemyOutsideCameraFov_returnsNotVisible() {
        val me = mePlayer()
        val enemy = enemyPlayer(sharedX = 4.0, sharedZ = 4.0) // behind player
        val offscreenPose = freshPose(rectLeft = 1.2f, rectRight = 1.4f)
        val res = CombatEngine.evaluateCrosshair(
            screenWidth = w, screenHeight = h,
            crosshairX = 500f, crosshairY = 300f,
            cameraAzimuthDeg = 0f, cameraPitchDeg = 0f, zoomFactor = 1f,
            myPlayer = me, allPlayers = listOf(me, enemy), useGps = false,
            detectedPoses = listOf(offscreenPose), poseFrameTimestampMs = now,
            depthGrid = uniformDepth(4000),
            nowMs = now
        )
        assertEquals(LineOfSightOutcome.NOT_VISIBLE, res.losOutcome)
        assertNull(res.targeted)
        assertEquals(HitZone.NONE, res.hitZone)
    }

    // 4. Enemy behind real cover -> BLOCKED_BY_COVER
    @Test
    fun case04_enemyBehindCover_returnsBlockedByCover() {
        val me = mePlayer()
        val enemy = enemyPlayer(sharedZ = -4.5)
        val pose = freshPose(distMeters = 4.5)
        val res = CombatEngine.evaluateCrosshair(
            screenWidth = w, screenHeight = h,
            crosshairX = 500f, crosshairY = h * 0.54f,
            cameraAzimuthDeg = 0f, cameraPitchDeg = 0f, zoomFactor = 1f,
            myPlayer = me, allPlayers = listOf(me, enemy), useGps = false,
            detectedPoses = listOf(pose), poseFrameTimestampMs = now,
            depthGrid = uniformDepth(1800), // sofa/wall at 1.8m
            nowMs = now
        )
        assertEquals(LineOfSightOutcome.BLOCKED_BY_COVER, res.losOutcome)
        assertNull(res.targeted)
        assertTrue(res.occludedByCover)
        assertEquals(HitZone.NONE, res.hitZone)
    }

    // 5. Partial cover: head peeking above sofa can be hit as HEAD, torso behind sofa is BLOCKED_BY_COVER
    @Test
    fun case05_headPeekingAboveSofa_allowsHeadAndBlocksTorso() {
        val me = mePlayer()
        val enemy = enemyPlayer(sharedZ = -4.2)
        val pose = freshPose(distMeters = 4.2)
        // Sofa starts at yNorm = 0.42 (below headRect bottom 0.32, covering torsoRect 0.48..0.66)
        val sofaDepth = partialCoverDepth(coverRowStartNorm = 0.42f, coverDistanceMm = 1800, backgroundDistanceMm = 4200)

        val headRes = CombatEngine.evaluateCrosshair(
            screenWidth = w, screenHeight = h,
            crosshairX = 500f, crosshairY = h * 0.25f, // HEAD center
            cameraAzimuthDeg = 0f, cameraPitchDeg = 0f, zoomFactor = 1f,
            myPlayer = me, allPlayers = listOf(me, enemy), useGps = false,
            detectedPoses = listOf(pose), poseFrameTimestampMs = now,
            depthGrid = sofaDepth,
            nowMs = now
        )
        assertEquals(LineOfSightOutcome.HIT, headRes.losOutcome)
        assertEquals(HitZone.HEAD, headRes.hitZone)
        assertNotNull(headRes.targeted)

        val torsoRes = CombatEngine.evaluateCrosshair(
            screenWidth = w, screenHeight = h,
            crosshairX = 500f, crosshairY = h * 0.56f, // TORSO center behind sofa
            cameraAzimuthDeg = 0f, cameraPitchDeg = 0f, zoomFactor = 1f,
            myPlayer = me, allPlayers = listOf(me, enemy), useGps = false,
            detectedPoses = listOf(pose), poseFrameTimestampMs = now,
            depthGrid = sofaDepth,
            nowMs = now
        )
        assertEquals(LineOfSightOutcome.BLOCKED_BY_COVER, torsoRes.losOutcome)
        assertNull(torsoRes.targeted)
        assertEquals(HitZone.NONE, torsoRes.hitZone)
    }

    // 6. Tracking lost (ARCore unsafe OR pose.trackingLost) -> TRACKING_UNRELIABLE
    @Test
    fun case06_trackingLost_returnsTrackingUnreliable() {
        val me = mePlayer()
        val enemy = enemyPlayer()
        val resArUnsafe = CombatEngine.evaluateCrosshair(
            screenWidth = w, screenHeight = h,
            crosshairX = 500f, crosshairY = h * 0.54f,
            cameraAzimuthDeg = 0f, cameraPitchDeg = 0f, zoomFactor = 1f,
            myPlayer = me, allPlayers = listOf(me, enemy), useGps = false,
            detectedPoses = listOf(freshPose()), poseFrameTimestampMs = now,
            depthGrid = uniformDepth(4000),
            arTrackingSafe = false,
            nowMs = now
        )
        assertEquals(LineOfSightOutcome.TRACKING_UNRELIABLE, resArUnsafe.losOutcome)
        assertNull(resArUnsafe.targeted)

        val resPoseLost = CombatEngine.evaluateCrosshair(
            screenWidth = w, screenHeight = h,
            crosshairX = 500f, crosshairY = h * 0.54f,
            cameraAzimuthDeg = 0f, cameraPitchDeg = 0f, zoomFactor = 1f,
            myPlayer = me, allPlayers = listOf(me, enemy), useGps = false,
            detectedPoses = listOf(freshPose(trackingLost = true)), poseFrameTimestampMs = now,
            depthGrid = uniformDepth(4000),
            arTrackingSafe = true,
            nowMs = now
        )
        assertEquals(LineOfSightOutcome.TRACKING_UNRELIABLE, resPoseLost.losOutcome)
        assertNull(resPoseLost.targeted)
    }

    // 7. Stale pose (> 350ms) -> rejected with TRACKING_UNRELIABLE
    @Test
    fun case07_stalePoseData_rejected() {
        val me = mePlayer()
        val enemy = enemyPlayer()
        val staleTs = now - 500L
        val res = CombatEngine.evaluateCrosshair(
            screenWidth = w, screenHeight = h,
            crosshairX = 500f, crosshairY = h * 0.54f,
            cameraAzimuthDeg = 0f, cameraPitchDeg = 0f, zoomFactor = 1f,
            myPlayer = me, allPlayers = listOf(me, enemy), useGps = false,
            detectedPoses = listOf(freshPose(capturedAtMs = staleTs)), poseFrameTimestampMs = staleTs,
            depthGrid = uniformDepth(4000),
            nowMs = now
        )
        assertEquals(LineOfSightOutcome.TRACKING_UNRELIABLE, res.losOutcome)
        assertNull(res.targeted)
    }

    // 8. Missing, low-coverage, or stale depth -> DEPTH_UNRELIABLE (fail-closed!)
    @Test
    fun case08_unreliableOrMissingOrStaleDepth_returnsDepthUnreliable() {
        val me = mePlayer()
        val enemy = enemyPlayer()
        val pose = freshPose()

        val missing = CombatEngine.evaluateCrosshair(
            screenWidth = w, screenHeight = h,
            crosshairX = 500f, crosshairY = h * 0.54f,
            cameraAzimuthDeg = 0f, cameraPitchDeg = 0f, zoomFactor = 1f,
            myPlayer = me, allPlayers = listOf(me, enemy), useGps = false,
            detectedPoses = listOf(pose), poseFrameTimestampMs = now,
            depthGrid = null,
            nowMs = now
        )
        assertEquals(LineOfSightOutcome.DEPTH_UNRELIABLE, missing.losOutcome)
        assertNull(missing.targeted)

        val lowCoverage = CombatEngine.evaluateCrosshair(
            screenWidth = w, screenHeight = h,
            crosshairX = 500f, crosshairY = h * 0.54f,
            cameraAzimuthDeg = 0f, cameraPitchDeg = 0f, zoomFactor = 1f,
            myPlayer = me, allPlayers = listOf(me, enemy), useGps = false,
            detectedPoses = listOf(pose), poseFrameTimestampMs = now,
            depthGrid = uniformDepth(4000, coverage = 0.08f),
            nowMs = now
        )
        assertEquals(LineOfSightOutcome.DEPTH_UNRELIABLE, lowCoverage.losOutcome)
        assertNull(lowCoverage.targeted)

        val staleDepth = CombatEngine.evaluateCrosshair(
            screenWidth = w, screenHeight = h,
            crosshairX = 500f, crosshairY = h * 0.54f,
            cameraAzimuthDeg = 0f, cameraPitchDeg = 0f, zoomFactor = 1f,
            myPlayer = me, allPlayers = listOf(me, enemy), useGps = false,
            detectedPoses = listOf(pose), poseFrameTimestampMs = now,
            depthGrid = uniformDepth(4000, timestampMs = now - 600L),
            nowMs = now
        )
        assertEquals(LineOfSightOutcome.DEPTH_UNRELIABLE, staleDepth.losOutcome)
        assertNull(staleDepth.targeted)
    }

    // 9. Bystander not registered in room -> INVALID_TARGET
    @Test
    fun case09_unregisteredBystander_returnsInvalidTarget() {
        val me = mePlayer()
        val res = CombatEngine.evaluateCrosshair(
            screenWidth = w, screenHeight = h,
            crosshairX = 500f, crosshairY = h * 0.54f,
            cameraAzimuthDeg = 0f, cameraPitchDeg = 0f, zoomFactor = 1f,
            myPlayer = me, allPlayers = listOf(me), useGps = false,
            detectedPoses = listOf(freshPose()), poseFrameTimestampMs = now,
            depthGrid = uniformDepth(4000),
            nowMs = now
        )
        assertEquals(LineOfSightOutcome.INVALID_TARGET, res.losOutcome)
        assertNull(res.targeted)
        assertTrue(res.poseDetectedWithoutMatch)
    }

    // 10. Teammate friendly fire -> INVALID_TARGET (zero damage)
    @Test
    fun case10_teammateFriendlyFire_blocked() {
        val me = mePlayer()
        val teammate = enemyPlayer(uid = "mate_uid", team = TeamSide.ALPHA.wireValue)
        val res = CombatEngine.evaluateCrosshair(
            screenWidth = w, screenHeight = h,
            crosshairX = 500f, crosshairY = h * 0.54f,
            cameraAzimuthDeg = 0f, cameraPitchDeg = 0f, zoomFactor = 1f,
            myPlayer = me, allPlayers = listOf(me, teammate), useGps = false,
            detectedPoses = listOf(freshPose()), poseFrameTimestampMs = now,
            depthGrid = uniformDepth(4000),
            nowMs = now
        )
        assertEquals(LineOfSightOutcome.INVALID_TARGET, res.losOutcome)
        assertNull(res.targeted)
        assertEquals(HitZone.NONE, res.hitZone)
    }

    // 11. Old Firestore/shared position alone with NO live camera pose -> CANNOT hit (NOT_VISIBLE)
    @Test
    fun case11_firestorePositionWithoutLivePose_cannotHit() {
        val me = mePlayer()
        val enemy = enemyPlayer(sharedX = 0.0, sharedZ = -4.0)
        val res = CombatEngine.evaluateCrosshair(
            screenWidth = w, screenHeight = h,
            crosshairX = 500f, crosshairY = h * 0.54f,
            cameraAzimuthDeg = 0f, cameraPitchDeg = 0f, zoomFactor = 1f,
            myPlayer = me, allPlayers = listOf(me, enemy), useGps = false,
            detectedPoses = emptyList(),
            depthGrid = uniformDepth(4000),
            nowMs = now
        )
        assertEquals(LineOfSightOutcome.NOT_VISIBLE, res.losOutcome)
        assertNull(res.targeted)
        assertEquals(HitZone.NONE, res.hitZone)
    }

    // 12. Duplicate shotId -> blocked with INVALID_TARGET
    @Test
    fun case12_duplicateShotId_blocked() {
        val me = mePlayer()
        val enemy = enemyPlayer()
        val pose = freshPose()
        val depth = uniformDepth(4000)
        val dedup = CombatEngine.ShotDeduplicator()

        val first = CombatEngine.evaluateCrosshair(
            screenWidth = w, screenHeight = h,
            crosshairX = 500f, crosshairY = h * 0.54f,
            cameraAzimuthDeg = 0f, cameraPitchDeg = 0f, zoomFactor = 1f,
            myPlayer = me, allPlayers = listOf(me, enemy), useGps = false,
            detectedPoses = listOf(pose), poseFrameTimestampMs = now,
            depthGrid = depth, nowMs = now,
            shotId = "sh_unique_42", shotDeduplicator = dedup
        )
        assertEquals(LineOfSightOutcome.HIT, first.losOutcome)
        assertNotNull(first.targeted)

        val second = CombatEngine.evaluateCrosshair(
            screenWidth = w, screenHeight = h,
            crosshairX = 500f, crosshairY = h * 0.54f,
            cameraAzimuthDeg = 0f, cameraPitchDeg = 0f, zoomFactor = 1f,
            myPlayer = me, allPlayers = listOf(me, enemy), useGps = false,
            detectedPoses = listOf(pose), poseFrameTimestampMs = now,
            depthGrid = depth, nowMs = now,
            shotId = "sh_unique_42", shotDeduplicator = dedup
        )
        assertEquals(LineOfSightOutcome.INVALID_TARGET, second.losOutcome)
        assertNull(second.targeted)
        assertEquals(HitZone.NONE, second.hitZone)
    }

    // Extra: Unstable trackingAgeFrames (< 2) rejected
    @Test
    fun extra_unstableTrackingAgeFrames_rejected() {
        val me = mePlayer()
        val enemy = enemyPlayer()
        val res = CombatEngine.evaluateCrosshair(
            screenWidth = w, screenHeight = h,
            crosshairX = 500f, crosshairY = h * 0.54f,
            cameraAzimuthDeg = 0f, cameraPitchDeg = 0f, zoomFactor = 1f,
            myPlayer = me, allPlayers = listOf(me, enemy), useGps = false,
            detectedPoses = listOf(freshPose(trackingAgeFrames = 1)), poseFrameTimestampMs = now,
            depthGrid = uniformDepth(4000),
            nowMs = now
        )
        assertEquals(LineOfSightOutcome.TRACKING_UNRELIABLE, res.losOutcome)
        assertNull(res.targeted)
    }

    // Extra: Uncalibrated shared origin blocks hits
    @Test
    fun extra_uncalibratedSharedOrigin_rejected() {
        val me = mePlayer()
        val enemy = enemyPlayer()
        val res = CombatEngine.evaluateCrosshair(
            screenWidth = w, screenHeight = h,
            crosshairX = 500f, crosshairY = h * 0.54f,
            cameraAzimuthDeg = 0f, cameraPitchDeg = 0f, zoomFactor = 1f,
            myPlayer = me, allPlayers = listOf(me, enemy), useGps = false,
            detectedPoses = listOf(freshPose()), poseFrameTimestampMs = now,
            depthGrid = uniformDepth(4000),
            requireSharedOriginForAr = true,
            sharedOriginReady = false,
            nowMs = now
        )
        assertEquals(LineOfSightOutcome.TRACKING_UNRELIABLE, res.losOutcome)
        assertNull(res.targeted)
    }
}
