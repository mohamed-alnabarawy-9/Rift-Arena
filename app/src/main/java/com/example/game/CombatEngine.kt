package com.example.game

import com.example.data.model.RoomPlayer
import com.example.data.model.TeamSide
import com.example.data.model.WeaponSpec
import com.example.data.repository.GameRulesMath
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

enum class HitZone(val wireValue: String, val labelAr: String) {
    NONE("NONE", "خطأ"),
    BODY("BODY", "الجسم"),
    HEAD("HEAD", "الرأس")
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
}

data class ProjectedTarget(
    val player: RoomPlayer,
    val isFriendly: Boolean,
    val relAngleDeg: Float,
    val distanceMeters: Double,
    val bodyRect: ScreenRect,
    val headRect: ScreenRect,
    val inFront: Boolean
)

data class CrosshairEvaluation(
    val targeted: ProjectedTarget? = null,
    val hitZone: HitZone = HitZone.NONE,
    val projectedAll: List<ProjectedTarget> = emptyList()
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
    val hpBefore: Int,
    val hpAfter: Int,
    val eliminated: Boolean,
    val timestampMillis: Long
)

data class TutorialTip(
    val index: Int,
    val titleAr: String,
    val bodyAr: String
)

object CombatEngine {

    const val GLOBAL_STATS_REFRESH_MS = 24L * 60L * 60L * 1000L

    /** All 10 required interactive tutorial steps shown on first launch & concise left HUD pill. */
    val tutorialTips: List<TutorialTip> = listOf(
        TutorialTip(1, "تحريك الكاميرا والتصويب", "اسحب على الشاشة أو وجّه هاتفك نحو الساحة لضبط علامة التصويب يدويًا."),
        TutorialTip(2, "تحديد الخصم بصريًا", "عندما تقع علامة التصويب على جسم الخصم يظهر إطار أحمر وسهم فوقه مع اسمه وصحته."),
        TutorialTip(3, "إطلاق النار", "اضغط على زر إطلاق النار الكبير أسفل اليمين لإطلاق طلقة."),
        TutorialTip(4, "الرش المستمر", "في الرشاشات الآلية والبنادق الهجومية استمر بالضغط للرش وارفع إصبعك للتوقف."),
        TutorialTip(5, "إعادة التلقيم", "اضغط زر التلقيم الدائري بجانب عداد الذخيرة أعلى اليمين عند نقص المخزن."),
        TutorialTip(6, "منظار القناصة", "اضغط زر المنظار أعلى اليمين فوق زر الإطلاق للتكبير البصري وإغلاقه للعودة."),
        TutorialTip(7, "الانحناء بالاستشعار", "عند النزول الفعلي بهاتفك تظهر شارة «انحناء نشط» الخضراء دون أزرار حركة تقليدية."),
        TutorialTip(8, "الضرر وإصابة الرأس", "إصابة الرأس تُضاعف الضرر وتُظهر تنبيه Headshot مع رقم الضرر وتحديث صحة الخصم."),
        TutorialTip(9, "الخريطة والجولات والصحة", "راقب الخريطة المصغرة أعلى اليسار، والنتيجة والوقت أعلى الوسط، وصحتك 200 HP بالأسفل."),
        TutorialTip(10, "الغرف الخاصة والأصدقاء", "جميع المباريات مع الأصدقاء فقط عبر كود الغرفة أو الدعوات المباشرة بدون بحث عشوائي.")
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

        // Deterministic spread when neither GPS nor scan coords have diverged yet
        val spreadAngle = ((fallbackIndex - (totalOthers - 1) / 2f) * 26f + 360f) % 360f
        return spreadAngle to (7.5 + (fallbackIndex % 3) * 3.5)
    }

    /**
     * Strictly visual projection & manual crosshair hit-testing.
     * NEVER snaps, pulls, or tracks the crosshair onto any player.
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
        useGps: Boolean
    ): CrosshairEvaluation {
        if (screenWidth <= 1f || screenHeight <= 1f) return CrosshairEvaluation()
        val others = allPlayers.filter { it.playerUid != myPlayer.playerUid }
        val baseHovDeg = (62f / zoomFactor.coerceAtLeast(1f)).coerceIn(10f, 68f)
        val halfFov = baseHovDeg * 0.5f

        val projected = mutableListOf<ProjectedTarget>()
        var hitTarget: ProjectedTarget? = null
        var bestZone = HitZone.NONE
        var bestDistScore = Double.MAX_VALUE

        others.forEachIndexed { idx, other ->
            val isFriendly = myPlayer.team != TeamSide.SOLO.wireValue &&
                other.team != TeamSide.SOLO.wireValue &&
                other.team == myPlayer.team

            val (worldBearing, distMeters) = computeRelativeBearingAndDistance(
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
            val inFront = abs(relAngle) <= halfFov + 10f

            val xRatio = (relAngle / halfFov) * 0.5f
            val centerX = screenWidth * (0.5f + xRatio)
            val crouchShift = if (other.crouching) screenHeight * 0.06f else 0f
            val pitchShift = (cameraPitchDeg.coerceIn(-35f, 35f) / 45f) * screenHeight * 0.14f
            val bodyCenterY = screenHeight * 0.51f + crouchShift + pitchShift

            // Realistic perspective height scales inversely with distance & grows with optical scope zoom
            val normDist = (distMeters.toFloat() / 8.0f).coerceIn(0.45f, 6.5f)
            val baseHeight = (screenHeight * 0.34f * (zoomFactor.coerceAtLeast(1f) * 0.58f + 0.42f) / normDist)
                .coerceIn(screenHeight * 0.09f, screenHeight * 0.56f)
            val finalHeight = if (other.crouching) baseHeight * 0.72f else baseHeight
            val finalWidth = (finalHeight * 0.44f).coerceIn(screenWidth * 0.036f, screenWidth * 0.28f)

            val bodyTop = bodyCenterY - finalHeight * 0.52f
            val bodyBottom = bodyCenterY + finalHeight * 0.48f
            val bodyRect = ScreenRect(
                left = centerX - finalWidth * 0.5f,
                top = bodyTop,
                right = centerX + finalWidth * 0.5f,
                bottom = bodyBottom
            )
            val headH = finalHeight * 0.24f
            val headW = finalWidth * 0.56f
            val headRect = ScreenRect(
                left = centerX - headW * 0.5f,
                top = bodyTop,
                right = centerX + headW * 0.5f,
                bottom = bodyTop + headH
            )

            val pt = ProjectedTarget(
                player = other,
                isFriendly = isFriendly,
                relAngleDeg = relAngle,
                distanceMeters = distMeters,
                bodyRect = bodyRect,
                headRect = headRect,
                inFront = inFront
            )
            projected.add(pt)

            if (other.alive && inFront) {
                val zone = when {
                    headRect.contains(crosshairX, crosshairY) -> HitZone.HEAD
                    bodyRect.contains(crosshairX, crosshairY) -> HitZone.BODY
                    else -> HitZone.NONE
                }
                if (zone != HitZone.NONE) {
                    val priority = distMeters - if (zone == HitZone.HEAD) 100.0 else 0.0
                    if (priority < bestDistScore) {
                        bestDistScore = priority
                        hitTarget = pt
                        bestZone = zone
                    }
                }
            }
        }

        return CrosshairEvaluation(
            targeted = hitTarget,
            hitZone = bestZone,
            projectedAll = projected
        )
    }

    /**
     * Authoritative damage formula respecting weapon base damage, headshot multiplier,
     * distance falloff, and hard upper cap validated by Firestore rules.
     */
    fun computeShotDamage(
        weapon: WeaponSpec,
        hitZone: HitZone,
        distanceMeters: Double
    ): Int {
        if (hitZone == HitZone.NONE) return 0
        val falloff = if (distanceMeters <= weapon.rangeMeters) {
            1.0
        } else {
            val excess = distanceMeters - weapon.rangeMeters
            (1.0 - (excess / (weapon.rangeMeters.coerceAtLeast(10) * 1.4))).coerceIn(0.55, 1.0)
        }
        val zoneMult = if (hitZone == HitZone.HEAD) weapon.headshotMultiplier.toDouble() else 1.0
        return (weapon.damage * zoneMult * falloff)
            .roundToInt()
            .coerceIn(1, 260)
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
