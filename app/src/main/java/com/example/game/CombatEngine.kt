package com.example.game

import com.example.ar.DepthGridSnapshot
import com.example.ar.OcclusionStatus
import com.example.data.model.RoomPlayer
import com.example.data.model.TeamSide
import com.example.data.model.WeaponSpec
import com.example.data.model.WeaponsCatalog
import com.example.data.repository.GameRulesMath
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

enum class HitZone(val wireValue: String, val labelAr: String, val zoneMultiplier: Double) {
    NONE("NONE", "خطأ", 0.0),
    LIMBS("LIMBS", "أطراف", 0.72),
    TORSO("TORSO", "الجذع", 1.0),
    UPPER_BODY("UPPER_BODY", "الجزء العلوي", 1.18),
    HEAD("HEAD", "الرأس", 1.0) // HEAD uses weapon.headshotMultiplier directly
}

data class ScreenRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val centerX: Float get() = (left + right) * 0.5f
    val centerY: Float get() = (top + bottom) * 0.5f
    val width: Float get() = right - left
    val height: Float get() = bottom - top

    fun contains(x: Float, y: Float): Boolean =
        x in left..right && y in top..bottom

    fun toPixels(screenW: Float, screenH: Float): ScreenRect = ScreenRect(
        left = left * screenW,
        top = top * screenH,
        right = right * screenW,
        bottom = bottom * screenH
    )
}

/**
 * Normalized `[0..1]` human skeleton hit regions extracted on-device from camera frames.
 * Contains ZERO face descriptors or biometric templates.
 */
data class DetectedPosePerson(
    val centerXNorm: Float,
    val centerYNorm: Float,
    val fullBodyRectNorm: ScreenRect,
    val headRectNorm: ScreenRect,
    val upperBodyRectNorm: ScreenRect,
    val torsoRectNorm: ScreenRect,
    val headConfidence: Float,
    val bodyConfidence: Float,
    val shoulderSpanNorm: Float,
    val estimatedDistanceMeters: Double,
    val depthSource: String = "POSE_ESTIMATE",
    val trackingId: Int = -1,
    val trackingAgeFrames: Int = 1,
    val trackingLost: Boolean = false,
    val upperBodyConfidence: Float = bodyConfidence,
    val torsoConfidence: Float = bodyConfidence,
    val limbsConfidence: Float = bodyConfidence,
    val capturedAtMs: Long = 0L
)

data class ProjectedTarget(
    val player: RoomPlayer,
    val isFriendly: Boolean,
    val relAngleDeg: Float,
    val distanceMeters: Double,
    val bodyRect: ScreenRect,
    val headRect: ScreenRect,
    val upperBodyRect: ScreenRect,
    val torsoRect: ScreenRect,
    val inFront: Boolean,
    val matchedByPose: Boolean = false,
    val headConfidence: Float = 0f,
    val depthSource: String = "SPATIAL",
    val trackingId: Int = -1,
    val occludedByCover: Boolean = false,
    val occlusionReliable: Boolean = false,
    val obstacleDistanceMeters: Float? = null
)

data class CrosshairEvaluation(
    val targeted: ProjectedTarget? = null,
    val hitZone: HitZone = HitZone.NONE,
    val projectedAll: List<ProjectedTarget> = emptyList(),
    val poseDetectedWithoutMatch: Boolean = false,
    val trackingSource: String = "SPATIAL",
    val occludedByCover: Boolean = false,
    val occlusionReliable: Boolean = false,
    val obstacleDistanceMeters: Float? = null,
    val blockedReasonAr: String? = null,
    val losOutcome: LineOfSightOutcome = LineOfSightOutcome.NOT_VISIBLE
)

data class HitDiagnosticRecord(
    val shotId: String,
    val shooterUid: String,
    val shooterName: String,
    val targetUid: String,
    val targetName: String,
    val weaponId: String,
    val hitZone: HitZone,
    val damage: Int,
    val comboBonusPoints: Int,
    val comboStreak: Int,
    val hpBefore: Int,
    val hpAfter: Int,
    val eliminated: Boolean,
    val trackingSource: String = "SPATIAL",
    val timestampMillis: Long
)

data class ComboSnapshot(
    val streak: Int = 0,
    val lastPoints: Int = 0,
    val totalComboPoints: Int = 0,
    val lastHitAtMillis: Long = 0L
)

data class TutorialTip(
    val index: Int,
    val titleAr: String,
    val bodyAr: String
)

object CombatEngine {

    const val GLOBAL_STATS_REFRESH_MS = 24L * 60L * 60L * 1000L
    const val MIN_HEADSHOT_CONFIDENCE = 0.72f
    const val COMBO_TIMEOUT_MS = 4500L

    /** Concise rotating gameplay tips shown on the bottom-left pill (NO fake names / rank info). */
    val tutorialTips: List<TutorialTip> = listOf(
        TutorialTip(1, "وجه على العدو بدقة", "اضبط علامة التصويب الخضراء نحو جسم اللاعب المشارك ليظهر السهم الأخضر فوقه."),
        TutorialTip(2, "سلاحان فقط في المباراة", "بدّل أعلى اليمين بين الرشاش الآلي (30/120) والمسدس العادي (12/48)."),
        TutorialTip(3, "الرشاش الآلي", "استمر بالضغط على زر FIRE يمينًا للرش المستمر، وارفع إصبعك للتوقف فورًا."),
        TutorialTip(4, "المسدس العادي", "شبه آلي دقيق: طلقة واحدة لكل ضغطة ولا يتحول إلى إطلاق آلي عند الضغط المطوّل."),
        TutorialTip(5, "زر AIM يسارًا", "استخدم زر AIM تحت إبهام اليد اليسرى لتفعيل وضع التصويب المركز."),
        TutorialTip(6, "إصابة الرأس والـ Combo", "إصابة الرأس الدقيقة تُضاعف الضرر، والضربات المتتالية ترفع العداد: 10 → 20 → 30 → 40."),
        TutorialTip(7, "الصحة 1000 HP", "تبدأ المباراة بصحة 1000/1000 وتُعتمد كل إصابة عبر معاملة متزامنة ومضادة للتكرار."),
        TutorialTip(8, "إعادة التلقيم", "اضغط زر التلقيم الأصفر أعلى اليمين بجانب عداد الذخيرة عند نقص المخزن."),
        TutorialTip(9, "الانحناء بالاستشعار", "عند النزول الفعلي بهاتفك تظهر شارة «انحناء نشط» دون أزرار حركة تقليدية."),
        TutorialTip(10, "السلامة والخصوصية", "العب في مساحة آمنة خالية من العوائق. اكتشاف الجسم محلي بالكامل ولا تُرفع صور الكاميرا.")
    )

    fun shouldRefreshGlobalStats(lastRefreshedMillis: Long, nowMillis: Long): Boolean {
        if (lastRefreshedMillis <= 0L) return true
        return (nowMillis - lastRefreshedMillis) >= GLOBAL_STATS_REFRESH_MS
    }

    fun normalizeAngleDelta(raw: Float): Float {
        var d = raw % 360f
        if (d > 180f) d -= 360f
        if (d < -180f) d += 360f
        return d
    }

    /**
     * Exact Combo reward curve requested:
     * 1st hit = +10, 2nd = +20, 3rd = +30, 4th+ = +40.
     */
    fun comboPointsForStreak(streak: Int): Int = when {
        streak <= 0 -> 0
        streak == 1 -> 10
        streak == 2 -> 20
        streak == 3 -> 30
        else -> 40
    }

    fun computeRelativeBearingAndDistance(
        myLat: Double,
        myLng: Double,
        myRelX: Double,
        myRelZ: Double,
        other: RoomPlayer,
        fallbackIndex: Int,
        totalOthers: Int,
        useGps: Boolean
    ): Pair<Float, Double> {
        val hasGps = useGps &&
            (myLat != 0.0 || myLng != 0.0) &&
            (other.lat != 0.0 || other.lng != 0.0)
        if (hasGps) {
            val dLat = Math.toRadians(other.lat - myLat)
            val dLng = Math.toRadians(other.lng - myLng)
            val lat1 = Math.toRadians(myLat)
            val lat2 = Math.toRadians(other.lat)
            val y = sin(dLng) * cos(lat2)
            val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLng)
            val bearing = ((Math.toDegrees(atan2(y, x)) + 360.0) % 360.0).toFloat()
            val dist = GameRulesMath.haversineDistanceMeters(myLat, myLng, other.lat, other.lng)
                .coerceAtLeast(1.8)
            return bearing to dist
        }

        val dx = other.relX - myRelX
        val dz = other.relZ - myRelZ
        if (dx != 0.0 || dz != 0.0) {
            val bearing = ((Math.toDegrees(atan2(dx, dz)) + 360.0) % 360.0).toFloat()
            val dist = sqrt(dx * dx + dz * dz).coerceIn(2.0, 65.0)
            return bearing to dist
        }

        val spreadAngle = ((fallbackIndex - (totalOthers - 1) / 2f) * 26f + 360f) % 360f
        return spreadAngle to (7.5 + (fallbackIndex % 3) * 3.5)
    }

    /**
     * Computes relative bearing & 3D distance in the shared AR coordinate space (`sharedX`, `sharedY`, `sharedZ`).
     * Returns null when neither player has valid shared tracking coordinates.
     */
    fun computeSharedSpaceBearingAndDistance(
        myPlayer: RoomPlayer,
        other: RoomPlayer
    ): Pair<Float, Double>? {
        val myValid = myPlayer.trackingState == "TRACKING" &&
            (myPlayer.sharedX != 0.0 || myPlayer.sharedY != 0.0 || myPlayer.sharedZ != 0.0)
        val otherValid = other.trackingState == "TRACKING" &&
            (other.sharedX != 0.0 || other.sharedY != 0.0 || other.sharedZ != 0.0)
        if (!myValid || !otherValid) return null
        val dx = other.sharedX - myPlayer.sharedX
        val dy = other.sharedY - myPlayer.sharedY
        val dz = other.sharedZ - myPlayer.sharedZ
        val dist = sqrt(dx * dx + dy * dy + dz * dz).coerceIn(0.6, 65.0)
        // ARCore forward is `-Z`, right is `+X`
        val bearing = ((Math.toDegrees(atan2(dx, -dz)) + 360.0) % 360.0).toFloat()
        return bearing to dist
    }

    /**
     * Classifies an anatomical hit zone inside a detected pose person.
     * NEVER emits HEAD when headConfidence < [MIN_HEADSHOT_CONFIDENCE] (safely downgrades to UPPER_BODY).
     */
    fun classifyPoseHitZone(
        person: DetectedPosePerson,
        crosshairXNorm: Float,
        crosshairYNorm: Float
    ): HitZone {
        return when {
            person.headRectNorm.contains(crosshairXNorm, crosshairYNorm) -> {
                if (person.headConfidence >= MIN_HEADSHOT_CONFIDENCE) HitZone.HEAD else HitZone.UPPER_BODY
            }
            person.upperBodyRectNorm.contains(crosshairXNorm, crosshairYNorm) -> HitZone.UPPER_BODY
            person.torsoRectNorm.contains(crosshairXNorm, crosshairYNorm) -> HitZone.TORSO
            person.fullBodyRectNorm.contains(crosshairXNorm, crosshairYNorm) -> HitZone.LIMBS
            else -> HitZone.NONE
        }
    }

    /**
     * Fuses on-device Pose Detection + ARCore Depth/distance estimate + shared spatial calibration
     * to solve the root cause of missed hits in indoor/AR environments where GPS alone drifts.
     *
     * Strict safety rules:
     * - NEVER targets random bystanders if no registered alive enemy exists in the room.
     * - NEVER locks or pulls the crosshair onto any player (100% manual aim).
     * - NEVER emits HEADSHOT unless head landmark confidence >= [MIN_HEADSHOT_CONFIDENCE].
     */
    fun evaluateCrosshair(
        screenWidth: Float,
        screenHeight: Float,
        crosshairX: Float,
        crosshairY: Float,
        cameraAzimuthDeg: Float,
        cameraPitchDeg: Float,
        zoomFactor: Float,
        myPlayer: RoomPlayer,
        allPlayers: List<RoomPlayer>,
        useGps: Boolean,
        detectedPoses: List<DetectedPosePerson> = emptyList(),
        depthMetersAtCenter: Double? = null,
        depthGrid: DepthGridSnapshot? = null,
        arTrackingSafe: Boolean = true,
        requireSharedOriginForAr: Boolean = false,
        sharedOriginReady: Boolean = true,
        poseFrameTimestampMs: Long = 0L,
        nowMs: Long = System.currentTimeMillis(),
        minTrackingAgeFrames: Int = RealLineOfSightValidator.MIN_TRACKING_AGE_FRAMES,
        shotId: String? = null,
        shotDeduplicator: ShotDeduplicator? = null
    ): CrosshairEvaluation {
        if (screenWidth <= 1f || screenHeight <= 1f) {
            return CrosshairEvaluation(losOutcome = LineOfSightOutcome.NOT_VISIBLE)
        }
        val others = allPlayers.filter { it.playerUid != myPlayer.playerUid }
        val baseHovDeg = (62f / zoomFactor.coerceAtLeast(1f)).coerceIn(14f, 68f)
        val halfFov = baseHovDeg * 0.5f

        // Compute minimap/arrow projections ONLY for HUD situational awareness (NEVER for hit proofs!)
        val projected = mutableListOf<ProjectedTarget>()
        others.forEachIndexed { idx, other ->
            val isFriendly = myPlayer.team != TeamSide.SOLO.wireValue &&
                other.team != TeamSide.SOLO.wireValue &&
                other.team == myPlayer.team

            val sharedRel = computeSharedSpaceBearingAndDistance(myPlayer, other)
            val (worldBearing, distMeters) = sharedRel ?: computeRelativeBearingAndDistance(
                myLat = myPlayer.lat,
                myLng = myPlayer.lng,
                myRelX = myPlayer.relX,
                myRelZ = myPlayer.relZ,
                other = other,
                fallbackIndex = idx,
                totalOthers = others.size,
                useGps = useGps
            )
            val relAngle = normalizeAngleDelta(worldBearing - cameraAzimuthDeg)
            val inFront = abs(relAngle) <= halfFov + 12f

            val xRatio = (relAngle / halfFov) * 0.5f
            val centerX = screenWidth * (0.5f + xRatio)
            val crouchShift = if (other.crouching) screenHeight * 0.06f else 0f
            val pitchShift = (cameraPitchDeg.coerceIn(-35f, 35f) / 45f) * screenHeight * 0.14f
            val bodyCenterY = screenHeight * 0.51f + crouchShift + pitchShift

            val normDist = (distMeters.toFloat() / 8.0f).coerceIn(0.45f, 6.5f)
            val baseHeight = (screenHeight * 0.36f * (zoomFactor.coerceAtLeast(1f) * 0.55f + 0.45f) / normDist)
                .coerceIn(screenHeight * 0.10f, screenHeight * 0.62f)
            val finalHeight = if (other.crouching) baseHeight * 0.72f else baseHeight
            val finalWidth = (finalHeight * 0.44f).coerceIn(screenWidth * 0.042f, screenWidth * 0.28f)

            val bodyTop = bodyCenterY - finalHeight * 0.52f
            val bodyBottom = bodyCenterY + finalHeight * 0.48f
            val bodyRect = ScreenRect(centerX - finalWidth * 0.5f, bodyTop, centerX + finalWidth * 0.5f, bodyBottom)
            val headH = finalHeight * 0.22f
            val headW = finalWidth * 0.54f
            val headRect = ScreenRect(centerX - headW * 0.5f, bodyTop, centerX + headW * 0.5f, bodyTop + headH)
            val upperRect = ScreenRect(centerX - finalWidth * 0.44f, bodyTop + headH, centerX + finalWidth * 0.44f, bodyTop + finalHeight * 0.44f)
            val torsoRect = ScreenRect(centerX - finalWidth * 0.40f, bodyTop + finalHeight * 0.44f, centerX + finalWidth * 0.40f, bodyTop + finalHeight * 0.68f)

            projected.add(
                ProjectedTarget(
                    player = other,
                    isFriendly = isFriendly,
                    relAngleDeg = relAngle,
                    distanceMeters = distMeters,
                    bodyRect = bodyRect,
                    headRect = headRect,
                    upperBodyRect = upperRect,
                    torsoRect = torsoRect,
                    inFront = inFront,
                    matchedByPose = false,
                    headConfidence = 0f,
                    depthSource = "SPATIAL_HINT_ONLY"
                )
            )
        }

        // SINGLE MANDATORY GATE: All real hits MUST pass RealLineOfSightValidator (Fail-Closed, ZERO spatial fallback!)
        val los = RealLineOfSightValidator.validate(
            screenWidth = screenWidth,
            screenHeight = screenHeight,
            crosshairX = crosshairX,
            crosshairY = crosshairY,
            myPlayer = myPlayer,
            projectedPlayers = projected,
            detectedPoses = detectedPoses,
            poseFrameTimestampMs = poseFrameTimestampMs,
            depthGrid = depthGrid,
            depthMetersAtCenter = depthMetersAtCenter,
            arTrackingSafe = arTrackingSafe,
            requireSharedOriginForAr = requireSharedOriginForAr,
            sharedOriginReady = sharedOriginReady,
            nowMs = nowMs,
            minTrackingAgeFrames = minTrackingAgeFrames,
            shotId = shotId,
            shotDeduplicator = shotDeduplicator
        )

        val updatedProjected = if (los.targeted != null) {
            projected.map {
                if (it.player.playerUid == los.targeted.player.playerUid) los.targeted else it
            }
        } else {
            projected
        }

        return CrosshairEvaluation(
            targeted = if (los.outcome.isHit) los.targeted else null,
            hitZone = if (los.outcome.isHit) los.hitZone else HitZone.NONE,
            projectedAll = updatedProjected,
            poseDetectedWithoutMatch = los.outcome == LineOfSightOutcome.INVALID_TARGET &&
                los.trackingSource.contains("BYSTANDER"),
            trackingSource = los.trackingSource,
            occludedByCover = los.outcome == LineOfSightOutcome.BLOCKED_BY_COVER,
            occlusionReliable = los.outcome == LineOfSightOutcome.HIT ||
                los.outcome == LineOfSightOutcome.BLOCKED_BY_COVER,
            obstacleDistanceMeters = los.obstacleDistanceMeters,
            blockedReasonAr = los.blockedReasonAr,
            losOutcome = los.outcome
        )
    }

    /**
     * Authoritative damage formula respecting weapon base damage, anatomical zone multiplier,
     * distance falloff, subtle balanced combo streak scaling, and hard cap validated by Firestore rules.
     */
    fun computeShotDamage(
        weapon: WeaponSpec,
        hitZone: HitZone,
        distanceMeters: Double,
        comboStreak: Int = 0
    ): Int {
        if (hitZone == HitZone.NONE) return 0
        val falloff = if (distanceMeters <= weapon.rangeMeters) {
            1.0
        } else {
            val excess = distanceMeters - weapon.rangeMeters
            (1.0 - (excess / (weapon.rangeMeters.coerceAtLeast(10) * 1.4))).coerceIn(0.55, 1.0)
        }
        val zoneMult = if (hitZone == HitZone.HEAD) {
            weapon.headshotMultiplier.toDouble()
        } else {
            hitZone.zoneMultiplier
        }
        // Subtle balanced bonus for sustained confirmed hits (max +15% at 4+ streak)
        val comboMult = 1.0 + (comboStreak.coerceIn(0, 3) * 0.05)
        return (weapon.damage * zoneMult * falloff * comboMult)
            .roundToInt()
            .coerceIn(1, WeaponsCatalog.MAX_TRUSTED_SHOT_DAMAGE)
    }

    /**
     * Tracks consecutive confirmed hits cleanly:
     * 10 -> 20 -> 30 -> 40 -> 40...
     * Resets to 0 on miss or timeout; blocks duplicate shotIds.
     */
    class ComboTracker(private val timeoutMs: Long = COMBO_TIMEOUT_MS) {
        private var streak: Int = 0
        private var totalPoints: Int = 0
        private var lastHitAtMs: Long = 0L
        private val countedShots = LinkedHashSet<String>()

        @Synchronized
        fun recordHit(shotId: String, nowMs: Long): ComboSnapshot {
            if (shotId.isBlank() || countedShots.contains(shotId)) {
                return snapshot(nowMs)
            }
            if (lastHitAtMs > 0L && (nowMs - lastHitAtMs) > timeoutMs) {
                streak = 0
            }
            streak += 1
            val gained = comboPointsForStreak(streak)
            totalPoints += gained
            lastHitAtMs = nowMs
            countedShots.add(shotId)
            if (countedShots.size > 128) {
                val it = countedShots.iterator()
                if (it.hasNext()) {
                    it.next()
                    it.remove()
                }
            }
            return ComboSnapshot(
                streak = streak,
                lastPoints = gained,
                totalComboPoints = totalPoints,
                lastHitAtMillis = nowMs
            )
        }

        @Synchronized
        fun recordMiss() {
            streak = 0
            lastHitAtMs = 0L
        }

        @Synchronized
        fun snapshot(nowMs: Long): ComboSnapshot {
            if (lastHitAtMs > 0L && (nowMs - lastHitAtMs) > timeoutMs) {
                streak = 0
                lastHitAtMs = 0L
            }
            return ComboSnapshot(
                streak = streak,
                lastPoints = comboPointsForStreak(streak),
                totalComboPoints = totalPoints,
                lastHitAtMillis = lastHitAtMs
            )
        }

        @Synchronized
        fun clear() {
            streak = 0
            totalPoints = 0
            lastHitAtMs = 0L
            countedShots.clear()
        }
    }

    /**
     * Prevents duplicate damage or event processing when network listeners replay shot IDs.
     */
    class ShotDeduplicator(private val maxRemembered: Int = 256) {
        private val seen = LinkedHashSet<String>()

        @Synchronized
        fun markAndCheckFirst(shotId: String): Boolean {
            if (shotId.isBlank()) return false
            if (seen.contains(shotId)) return false
            seen.add(shotId)
            while (seen.size > maxRemembered) {
                val iter = seen.iterator()
                if (iter.hasNext()) {
                    iter.next()
                    iter.remove()
                }
            }
            return true
        }

        @Synchronized
        fun clear() {
            seen.clear()
        }
    }
}
