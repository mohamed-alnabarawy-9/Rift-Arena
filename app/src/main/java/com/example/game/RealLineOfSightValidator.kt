package com.example.game

import com.example.ar.DepthGridSnapshot
import com.example.ar.OcclusionStatus
import com.example.data.model.RoomPlayer
import com.example.data.model.TeamSide
import kotlin.math.abs

/**
 * Explicit outcome returned by [RealLineOfSightValidator] — the single mandatory gate
 * before any shot can register as a hit or reduce enemy HP in real RIFT ARENA matches.
 */
enum class LineOfSightOutcome(val wireValue: String, val labelAr: String) {
    HIT("HIT", "إصابة مؤكدة"),
    BLOCKED_BY_COVER("BLOCKED_BY_COVER", "الهدف محجوب خلف حاجز واقعي"),
    NOT_VISIBLE("NOT_VISIBLE", "الخصم غير ظاهر في مجال الكاميرا"),
    TRACKING_UNRELIABLE("TRACKING_UNRELIABLE", "بيانات التتبع أو الرؤية غير مستقرة أو قديمة"),
    DEPTH_UNRELIABLE("DEPTH_UNRELIABLE", "بيانات العمق غير موثوقة أو غير متوفرة — رُفضت الإصابة"),
    INVALID_TARGET("INVALID_TARGET", "هدف غير صالح (غير مسجّل أو زميل أو مكرر)");

    val isHit: Boolean get() = this == HIT
}

data class RealLineOfSightResult(
    val outcome: LineOfSightOutcome,
    val targeted: ProjectedTarget? = null,
    val hitZone: HitZone = HitZone.NONE,
    val trackingSource: String = "REAL_LOS_GATE",
    val obstacleDistanceMeters: Float? = null,
    val targetDistanceMeters: Double? = null,
    val blockedReasonAr: String? = null
)

/**
 * **Single Authoritative Client Gatekeeper** for Real Line of Sight (Fail-Closed).
 *
 * A hit is allowed (`HIT`) ONLY when ALL four conditions hold simultaneously:
 * 1. The target is a registered, alive **enemy** player in the current room (`INVALID_TARGET` otherwise).
 * 2. The target is visibly present inside a **fresh** live camera frame (`MAX_POSE_AGE_MS = 350ms`)
 *    with a valid, non-lost persistent tracking identity (`NOT_VISIBLE` / `TRACKING_UNRELIABLE` otherwise).
 * 3. The manual crosshair/raycast intersects a **reliably visible** anatomical zone (`HEAD`, `UPPER_BODY`,
 *    `TORSO`, `LIMBS`) of that detected body (`NOT_VISIBLE` otherwise — zero spatial/Firestore fallback!).
 * 4. A **fresh, reliable** ARCore `DEPTH16` reading (`MAX_DEPTH_AGE_MS = 400ms`, coverage >= 18%)
 *    proves NO real-world obstacle (sofa, table, wall) blocks the ray to **that specific zone**
 *    (`BLOCKED_BY_COVER` / `DEPTH_UNRELIABLE` otherwise — never turns uncertainty into a hit!).
 *
 * Security disclosure:
 * This gate executes on-device using local RAM camera/depth frames (zero video uploaded, zero face recognition).
 * Firestore Security Rules enforce auth, membership, HP caps (`<= 1000`), shot delta (`<= 300`), and `shotId`
 * uniqueness, but cannot execute server-side 3D raycasting against real-world camera geometry.
 */
object RealLineOfSightValidator {

    const val MAX_POSE_AGE_MS = 350L
    const val MAX_DEPTH_AGE_MS = 400L
    const val MIN_DEPTH_COVERAGE_RATIO = 0.18f
    const val COVER_MARGIN_METERS = 0.45f

    const val MIN_HEAD_CONFIDENCE = 0.72f
    const val MIN_UPPER_BODY_CONFIDENCE = 0.40f
    const val MIN_TORSO_CONFIDENCE = 0.40f
    const val MIN_BODY_CONFIDENCE = 0.35f
    const val MIN_TRACKING_AGE_FRAMES = 2

    fun validate(
        screenWidth: Float,
        screenHeight: Float,
        crosshairX: Float,
        crosshairY: Float,
        myPlayer: RoomPlayer,
        projectedPlayers: List<ProjectedTarget>,
        detectedPoses: List<DetectedPosePerson>,
        poseFrameTimestampMs: Long,
        depthGrid: DepthGridSnapshot?,
        depthMetersAtCenter: Double?,
        arTrackingSafe: Boolean,
        requireSharedOriginForAr: Boolean,
        sharedOriginReady: Boolean,
        nowMs: Long,
        minTrackingAgeFrames: Int = MIN_TRACKING_AGE_FRAMES,
        shotId: String? = null,
        shotDeduplicator: CombatEngine.ShotDeduplicator? = null
    ): RealLineOfSightResult {
        if (screenWidth <= 1f || screenHeight <= 1f) {
            return RealLineOfSightResult(
                outcome = LineOfSightOutcome.NOT_VISIBLE,
                blockedReasonAr = LineOfSightOutcome.NOT_VISIBLE.labelAr
            )
        }

        // Deduplication gate (when evaluating an actual fired shot)
        if (!shotId.isNullOrBlank() && shotDeduplicator != null) {
            if (!shotDeduplicator.markAndCheckFirst(shotId)) {
                return RealLineOfSightResult(
                    outcome = LineOfSightOutcome.INVALID_TARGET,
                    trackingSource = "DUPLICATE_SHOT_ID",
                    blockedReasonAr = "تم رفض الطلقة: معرّف طلقة مكرر"
                )
            }
        }

        // Gate 1: ARCore Motion Tracking stability & shared origin calibration
        if (!arTrackingSafe) {
            return RealLineOfSightResult(
                outcome = LineOfSightOutcome.TRACKING_UNRELIABLE,
                trackingSource = "TRACKING_PAUSED",
                blockedReasonAr = "تم إيقاف تسجيل الإصابات مؤقتًا — التتبع المكاني غير مستقر"
            )
        }
        if (requireSharedOriginForAr && !sharedOriginReady) {
            return RealLineOfSightResult(
                outcome = LineOfSightOutcome.TRACKING_UNRELIABLE,
                trackingSource = "ORIGIN_UNCALIBRATED",
                blockedReasonAr = "أكمل معايرة نقطة الأصل المشتركة (Cloud Anchor أو AprilTag) أولًا"
            )
        }

        // Gate 2: Freshness check on live camera pose detections (NO stale frames!)
        val chNormX = (crosshairX / screenWidth).coerceIn(0f, 1f)
        val chNormY = (crosshairY / screenHeight).coerceIn(0f, 1f)

        // Check if crosshair is strictly outside viewport
        if (crosshairX !in 0f..screenWidth || crosshairY !in 0f..screenHeight) {
            return RealLineOfSightResult(
                outcome = LineOfSightOutcome.NOT_VISIBLE,
                trackingSource = "OUT_OF_FOV",
                blockedReasonAr = LineOfSightOutcome.NOT_VISIBLE.labelAr
            )
        }

        if (detectedPoses.isEmpty()) {
            // Strict rule: ZERO spatial/Firestore position fallback!
            return RealLineOfSightResult(
                outcome = LineOfSightOutcome.NOT_VISIBLE,
                trackingSource = "NO_LIVE_POSE",
                blockedReasonAr = LineOfSightOutcome.NOT_VISIBLE.labelAr
            )
        }

        val effectivePoseTs = poseFrameTimestampMs.takeIf { it > 0L }
            ?: detectedPoses.maxOfOrNull { it.capturedAtMs } ?: 0L
        if (effectivePoseTs <= 0L || (nowMs - effectivePoseTs) > MAX_POSE_AGE_MS || (effectivePoseTs - nowMs) > 1000L) {
            return RealLineOfSightResult(
                outcome = LineOfSightOutcome.TRACKING_UNRELIABLE,
                trackingSource = "STALE_POSE_FRAME",
                blockedReasonAr = "بيانات الرؤية قديمة — تم رفض الإصابة مؤقتًا"
            )
        }

        // Filter poses strictly to fresh detections first (expired -> TRACKING_UNRELIABLE)
        val freshPoses = detectedPoses.filter { pose ->
            val ts = if (pose.capturedAtMs > 0L) pose.capturedAtMs else effectivePoseTs
            (nowMs - ts) <= MAX_POSE_AGE_MS
        }
        if (freshPoses.isEmpty()) {
            return RealLineOfSightResult(
                outcome = LineOfSightOutcome.TRACKING_UNRELIABLE,
                trackingSource = "POSE_EXPIRED",
                blockedReasonAr = "انتهت صلاحية بيانات رؤية الخصم — تم رفض الإصابة"
            )
        }

        // Then require visibility inside camera FOV (out-of-FOV -> NOT_VISIBLE)
        val visiblePoses = freshPoses.filter { pose ->
            pose.fullBodyRectNorm.right > 0f &&
                pose.fullBodyRectNorm.left < 1f &&
                pose.fullBodyRectNorm.bottom > 0f &&
                pose.fullBodyRectNorm.top < 1f
        }
        if (visiblePoses.isEmpty()) {
            return RealLineOfSightResult(
                outcome = LineOfSightOutcome.NOT_VISIBLE,
                trackingSource = "OUT_OF_FOV",
                blockedReasonAr = LineOfSightOutcome.NOT_VISIBLE.labelAr
            )
        }

        // Gate 3: Intersect manual crosshair with a specific anatomical zone
        val candidate = visiblePoses
            .map { pose -> pose to classifyStrictZone(pose, chNormX, chNormY) }
            .firstOrNull { (_, zone) -> zone != HitZone.NONE }

        if (candidate == null) {
            // Enemy may exist on minimap/Firestore or even elsewhere in camera frame,
            // but crosshair does NOT hit any visible body part.
            return RealLineOfSightResult(
                outcome = LineOfSightOutcome.NOT_VISIBLE,
                trackingSource = "CROSSHAIR_MISS",
                blockedReasonAr = null
            )
        }

        val (pose, zone) = candidate

        // Validate tracking integrity of the intersected person
        if (pose.trackingLost) {
            return RealLineOfSightResult(
                outcome = LineOfSightOutcome.TRACKING_UNRELIABLE,
                trackingSource = "POSE_TRACKING_LOST",
                blockedReasonAr = "فُقد تتبع الجسم مؤقتًا — تم رفض الإصابة"
            )
        }
        if (pose.trackingId <= 0 || pose.trackingAgeFrames < minTrackingAgeFrames) {
            return RealLineOfSightResult(
                outcome = LineOfSightOutcome.TRACKING_UNRELIABLE,
                trackingSource = "UNSTABLE_TRACK_ID",
                blockedReasonAr = "تتبع الشخص غير مستقر بعد — انتظر ثبات الرؤية"
            )
        }
        if (pose.bodyConfidence < MIN_BODY_CONFIDENCE) {
            return RealLineOfSightResult(
                outcome = LineOfSightOutcome.TRACKING_UNRELIABLE,
                trackingSource = "LOW_BODY_CONFIDENCE",
                blockedReasonAr = "ثقة رصد الجسم غير كافية لتأكيد الإصابة"
            )
        }

        // Per-zone visibility/confidence guard (never guess hidden zones!)
        val zoneConfidence = when (zone) {
            HitZone.HEAD -> pose.headConfidence
            HitZone.UPPER_BODY -> pose.upperBodyConfidence
            HitZone.TORSO -> pose.torsoConfidence
            HitZone.LIMBS -> pose.limbsConfidence
            HitZone.NONE -> 0f
        }
        val minRequiredZoneConf = when (zone) {
            HitZone.HEAD -> MIN_HEAD_CONFIDENCE
            HitZone.UPPER_BODY -> MIN_UPPER_BODY_CONFIDENCE
            HitZone.TORSO -> MIN_TORSO_CONFIDENCE
            HitZone.LIMBS -> MIN_BODY_CONFIDENCE
            HitZone.NONE -> 1f
        }
        if (zoneConfidence < minRequiredZoneConf) {
            return RealLineOfSightResult(
                outcome = LineOfSightOutcome.TRACKING_UNRELIABLE,
                trackingSource = "LOW_ZONE_CONFIDENCE_${zone.wireValue}",
                blockedReasonAr = "الجزء المستهدف (${zone.labelAr}) غير واضح بما يكفي"
            )
        }

        // Gate 4: Match visible tracked body strictly to a registered ALIVE ENEMY (no bystanders/teammates!)
        val registeredAliveOthers = projectedPlayers.filter { it.player.alive }
        val aliveEnemies = registeredAliveOthers.filter { !it.isFriendly }

        if (aliveEnemies.isEmpty()) {
            // Check whether a teammate is the only registered alive player in front cone
            val teammateLikely = registeredAliveOthers.any { it.isFriendly && abs(it.relAngleDeg) <= 75f }
            return RealLineOfSightResult(
                outcome = LineOfSightOutcome.INVALID_TARGET,
                trackingSource = if (teammateLikely) "FRIENDLY_FIRE_BLOCKED" else "BYSTANDER_REJECTED",
                blockedReasonAr = if (teammateLikely) "زميل في الفريق — ممنوع إصابته" else "شخص خارج المباراة — لا يُحتسب هدفًا"
            )
        }

        // Disallow hitting a teammate when multiple players exist and teammate is directly aligned closer
        val matchedAllCandidate = registeredAliveOthers
            .filter {
                val coordsUnseparated = (it.player.lat == 0.0 && it.player.lng == 0.0 &&
                    it.player.relX == 0.0 && it.player.relZ == 0.0 &&
                    it.player.sharedX == 0.0 && it.player.sharedZ == 0.0)
                coordsUnseparated || abs(it.relAngleDeg) <= 75f
            }
            .minByOrNull { abs(it.relAngleDeg) + (it.distanceMeters.toFloat() * 0.6f) }

        if (matchedAllCandidate != null && matchedAllCandidate.isFriendly) {
            return RealLineOfSightResult(
                outcome = LineOfSightOutcome.INVALID_TARGET,
                trackingSource = "FRIENDLY_FIRE_BLOCKED",
                blockedReasonAr = "زميل في الفريق — ممنوع إصابته"
            )
        }

        val coordsUnseparated = aliveEnemies.all {
            (it.player.lat == 0.0 && it.player.lng == 0.0 &&
                it.player.relX == 0.0 && it.player.relZ == 0.0 &&
                it.player.sharedX == 0.0 && it.player.sharedZ == 0.0) ||
                it.distanceMeters <= 4.5
        }
        val matchedEnemy = when {
            aliveEnemies.size == 1 && (coordsUnseparated || abs(aliveEnemies[0].relAngleDeg) <= 105f) ->
                aliveEnemies[0]
            else ->
                aliveEnemies
                    .filter { abs(it.relAngleDeg) <= 75f || coordsUnseparated }
                    .minByOrNull { abs(it.relAngleDeg) + (it.distanceMeters.toFloat() * 0.6f) }
        } ?: return RealLineOfSightResult(
            outcome = LineOfSightOutcome.INVALID_TARGET,
            trackingSource = "POSE_UNMATCHED_BYSTANDER",
            blockedReasonAr = "شخص غير مطابق للاعب مسجّل في الغرفة"
        )

        // Never allow hitting self even if data is malformed
        if (matchedEnemy.player.playerUid == myPlayer.playerUid ||
            (myPlayer.team != TeamSide.SOLO.wireValue &&
                matchedEnemy.player.team != TeamSide.SOLO.wireValue &&
                matchedEnemy.player.team == myPlayer.team)
        ) {
            return RealLineOfSightResult(
                outcome = LineOfSightOutcome.INVALID_TARGET,
                trackingSource = "INVALID_TEAM_TARGET",
                blockedReasonAr = "هدف غير صالح"
            )
        }

        // Gate 5: Fail-Closed Real Depth API Occlusion Check ON THE TARGETED ZONE
        if (depthGrid == null || !depthGrid.isRealDepthApi) {
            return RealLineOfSightResult(
                outcome = LineOfSightOutcome.DEPTH_UNRELIABLE,
                trackingSource = "DEPTH_MISSING",
                targetDistanceMeters = matchedEnemy.distanceMeters,
                blockedReasonAr = "بيانات العمق غير متوفرة على هذا الجهاز — لا يمكن إثبات خلو خط الرؤية"
            )
        }
        if (depthGrid.timestampMs <= 0L || (nowMs - depthGrid.timestampMs) > MAX_DEPTH_AGE_MS || (depthGrid.timestampMs - nowMs) > 1000L) {
            return RealLineOfSightResult(
                outcome = LineOfSightOutcome.DEPTH_UNRELIABLE,
                trackingSource = "DEPTH_STALE",
                targetDistanceMeters = matchedEnemy.distanceMeters,
                blockedReasonAr = "بيانات العمق قديمة — تم رفض الإصابة مؤقتًا"
            )
        }
        if (depthGrid.validCoverageRatio < MIN_DEPTH_COVERAGE_RATIO) {
            return RealLineOfSightResult(
                outcome = LineOfSightOutcome.DEPTH_UNRELIABLE,
                trackingSource = "DEPTH_LOW_COVERAGE",
                targetDistanceMeters = matchedEnemy.distanceMeters,
                blockedReasonAr = "تغطية العمق ضعيفة — تم رفض الإصابة مؤقتًا"
            )
        }

        // Use reliable shared 3D distance when available; fallback to pose estimate ONLY for comparing
        // against real Depth16 (never to bypass missing depth!).
        val enemyHasSharedDist = matchedEnemy.player.trackingState == "TRACKING" &&
            myPlayer.trackingState == "TRACKING" &&
            (matchedEnemy.player.sharedX != 0.0 || matchedEnemy.player.sharedZ != 0.0)
        val expectedEnemyDistMeters = (
            if (enemyHasSharedDist) matchedEnemy.distanceMeters
            else (pose.estimatedDistanceMeters.takeIf { it > 0.5 } ?: depthMetersAtCenter ?: matchedEnemy.distanceMeters)
        ).coerceIn(0.8, 65.0)

        val zoneRect = when (zone) {
            HitZone.HEAD -> pose.headRectNorm
            HitZone.UPPER_BODY -> pose.upperBodyRectNorm
            HitZone.TORSO -> pose.torsoRectNorm
            HitZone.LIMBS -> pose.fullBodyRectNorm
            HitZone.NONE -> pose.fullBodyRectNorm
        }
        val depthCheck = depthGrid.evaluateZoneOcclusion(
            normX = chNormX,
            normY = chNormY,
            zoneRectNorm = zoneRect,
            targetDistanceMeters = expectedEnemyDistMeters,
            nowMs = nowMs,
            maxAgeMs = MAX_DEPTH_AGE_MS,
            coverMarginMeters = COVER_MARGIN_METERS,
            minCoverageRatio = MIN_DEPTH_COVERAGE_RATIO
        )

        if (!depthCheck.reliable || depthCheck.status == OcclusionStatus.DEPTH_UNRELIABLE) {
            return RealLineOfSightResult(
                outcome = LineOfSightOutcome.DEPTH_UNRELIABLE,
                trackingSource = "DEPTH_ZONE_UNRELIABLE",
                targetDistanceMeters = expectedEnemyDistMeters,
                blockedReasonAr = "تعذر التحقق من العمق عند (${zone.labelAr}) — تم رفض الإصابة"
            )
        }

        if (depthCheck.status == OcclusionStatus.OCCLUDED_BY_COVER) {
            return RealLineOfSightResult(
                outcome = LineOfSightOutcome.BLOCKED_BY_COVER,
                trackingSource = "DEPTH_OCCLUDED_${zone.wireValue}",
                obstacleDistanceMeters = depthCheck.obstacleDistanceMeters,
                targetDistanceMeters = expectedEnemyDistMeters,
                blockedReasonAr = "${zone.labelAr} محجوب خلف عائق (${String.format(java.util.Locale.US, "%.1f", depthCheck.obstacleDistanceMeters ?: 0f)}م)"
            )
        }

        // All 4 real line-of-sight conditions & Fail-Closed guards passed!
        val confirmedTarget = matchedEnemy.copy(
            distanceMeters = expectedEnemyDistMeters,
            bodyRect = pose.fullBodyRectNorm.toPixels(screenWidth, screenHeight),
            headRect = pose.headRectNorm.toPixels(screenWidth, screenHeight),
            upperBodyRect = pose.upperBodyRectNorm.toPixels(screenWidth, screenHeight),
            torsoRect = pose.torsoRectNorm.toPixels(screenWidth, screenHeight),
            inFront = true,
            matchedByPose = true,
            headConfidence = pose.headConfidence,
            depthSource = "REAL_LOS_ARCORE_DEPTH16",
            trackingId = pose.trackingId,
            occludedByCover = false,
            occlusionReliable = true,
            obstacleDistanceMeters = depthCheck.obstacleDistanceMeters
        )

        return RealLineOfSightResult(
            outcome = LineOfSightOutcome.HIT,
            targeted = confirmedTarget,
            hitZone = zone,
            trackingSource = "REAL_LOS_ARCORE_DEPTH16",
            obstacleDistanceMeters = depthCheck.obstacleDistanceMeters,
            targetDistanceMeters = expectedEnemyDistMeters,
            blockedReasonAr = null
        )
    }

    /**
     * Classifies the anatomical hit zone intersected by `(crosshairXNorm, crosshairYNorm)`.
     * Never silently emits HEAD when `headConfidence < MIN_HEAD_CONFIDENCE` — safely returns
     * `UPPER_BODY` only if upper body overlaps/is confident, otherwise `NONE`.
     */
    fun classifyStrictZone(
        person: DetectedPosePerson,
        crosshairXNorm: Float,
        crosshairYNorm: Float
    ): HitZone {
        return when {
            person.headRectNorm.contains(crosshairXNorm, crosshairYNorm) -> {
                if (person.headConfidence >= MIN_HEAD_CONFIDENCE) HitZone.HEAD else HitZone.UPPER_BODY
            }
            person.upperBodyRectNorm.contains(crosshairXNorm, crosshairYNorm) -> HitZone.UPPER_BODY
            person.torsoRectNorm.contains(crosshairXNorm, crosshairYNorm) -> HitZone.TORSO
            person.fullBodyRectNorm.contains(crosshairXNorm, crosshairYNorm) -> HitZone.LIMBS
            else -> HitZone.NONE
        }
    }
}
