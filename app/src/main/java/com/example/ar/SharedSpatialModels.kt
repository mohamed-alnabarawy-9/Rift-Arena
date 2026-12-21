package com.example.ar

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sqrt

/**
 * Pure Kotlin 3D vector so spatial transforms, jump guards, and depth occlusion math
 * can be thoroughly unit-tested on JVM without Android or ARCore native binaries.
 */
data class Vec3(val x: Float = 0f, val y: Float = 0f, val z: Float = 0f) {
    operator fun plus(other: Vec3): Vec3 = Vec3(x + other.x, y + other.y, z + other.z)
    operator fun minus(other: Vec3): Vec3 = Vec3(x - other.x, y - other.y, z - other.z)
    operator fun times(scalar: Float): Vec3 = Vec3(x * scalar, y * scalar, z * scalar)

    fun length(): Float = sqrt(x * x + y * y + z * z)
    fun distanceTo(other: Vec3): Float = (this - other).length()

    fun normalized(): Vec3 {
        val len = length()
        return if (len > 1e-6f) Vec3(x / len, y / len, z / len) else Vec3(0f, 0f, 0f)
    }

    fun dot(other: Vec3): Float = x * other.x + y * other.y + z * other.z
}

/**
 * Unit quaternion `[x, y, z, w]` matching ARCore Pose convention.
 */
data class Quat(
    val x: Float = 0f,
    val y: Float = 0f,
    val z: Float = 0f,
    val w: Float = 1f
) {
    fun normalized(): Quat {
        val len = sqrt(x * x + y * y + z * z + w * w)
        return if (len > 1e-6f) Quat(x / len, y / len, z / len, w / len) else IDENTITY
    }

    fun conjugate(): Quat = Quat(-x, -y, -z, w)

    operator fun times(other: Quat): Quat = Quat(
        x = w * other.x + x * other.w + y * other.z - z * other.y,
        y = w * other.y - x * other.z + y * other.w + z * other.x,
        z = w * other.z + x * other.y - y * other.x + z * other.w,
        w = w * other.w - x * other.x - y * other.y - z * other.z
    )

    fun rotate(v: Vec3): Vec3 {
        val qn = normalized()
        val p = Quat(v.x, v.y, v.z, 0f)
        val res = (qn * p) * qn.conjugate()
        return Vec3(res.x, res.y, res.z)
    }

    /** Computes forward yaw (azimuth degrees `[0..360)`) assuming `-Z` is camera forward. */
    fun forwardYawDeg(): Float {
        val fwd = rotate(Vec3(0f, 0f, -1f))
        val yawRad = atan2(fwd.x.toDouble(), (-fwd.z).toDouble())
        return ((Math.toDegrees(yawRad) + 360.0) % 360.0).toFloat()
    }

    companion object {
        val IDENTITY = Quat(0f, 0f, 0f, 1f)
    }
}

data class SharedPose(
    val position: Vec3 = Vec3(),
    val rotation: Quat = Quat.IDENTITY
) {
    fun inverse(): SharedPose {
        val invRot = rotation.normalized().conjugate()
        val invPos = invRot.rotate(position * -1f)
        return SharedPose(invPos, invRot)
    }

    fun compose(local: SharedPose): SharedPose {
        val rot = (rotation.normalized() * local.rotation.normalized()).normalized()
        val pos = position + rotation.normalized().rotate(local.position)
        return SharedPose(pos, rot)
    }

    /** Transforms a point from local coordinates of this pose into world coordinates. */
    fun transformPoint(localPoint: Vec3): Vec3 =
        position + rotation.normalized().rotate(localPoint)
}

/**
 * Defines the transform between a phone's local ARCore world coordinates and the
 * room's shared coordinate origin (established by Cloud Anchor OR AprilTag fallback).
 */
data class SpatialFrameTransform(
    val originInWorld: SharedPose,
    val method: SharedCalibrationMethod = SharedCalibrationMethod.NONE
) {
    private val worldToSharedPose: SharedPose = originInWorld.inverse()

    fun worldToShared(worldPose: SharedPose): SharedPose = worldToSharedPose.compose(worldPose)
    fun worldPointToShared(worldPoint: Vec3): Vec3 = worldToSharedPose.transformPoint(worldPoint)

    fun sharedToWorld(sharedPose: SharedPose): SharedPose = originInWorld.compose(sharedPose)
    fun sharedPointToWorld(sharedPoint: Vec3): Vec3 = originInWorld.transformPoint(sharedPoint)

    companion object {
        val UNCALIBRATED = SpatialFrameTransform(
            originInWorld = SharedPose(),
            method = SharedCalibrationMethod.NONE
        )
    }
}

/**
 * Guards against sudden ARCore tracking relocalization jumps (e.g., > 2.5m jump in a single frame)
 * so players never teleport across the arena or trigger false proximity hits.
 */
class TrackingJumpGuard(
    private val maxSingleStepMeters: Float = 2.5f,
    private val maxStepSpeedMps: Float = 8.0f
) {
    private var lastAccepted: Vec3? = null
    private var lastTimestampMs: Long = 0L
    private var consecutiveRejects: Int = 0

    @Synchronized
    fun reset() {
        lastAccepted = null
        lastTimestampMs = 0L
        consecutiveRejects = 0
    }

    /**
     * Returns true if the new position is physically plausible, or false if rejected as a jump.
     * After 6 consecutive frames at the new stable location, accepts relocalization intentionally.
     */
    @Synchronized
    fun evaluate(candidate: Vec3, timestampMs: Long): Boolean {
        val prev = lastAccepted
        if (prev == null || lastTimestampMs <= 0L) {
            lastAccepted = candidate
            lastTimestampMs = timestampMs
            consecutiveRejects = 0
            return true
        }
        val dtSec = ((timestampMs - lastTimestampMs).coerceAtLeast(16L)) / 1000f
        val dist = prev.distanceTo(candidate)
        val allowed = maxOf(maxSingleStepMeters, maxStepSpeedMps * dtSec)
        if (dist <= allowed) {
            lastAccepted = candidate
            lastTimestampMs = timestampMs
            consecutiveRejects = 0
            return true
        }
        consecutiveRejects += 1
        if (consecutiveRejects >= 6) {
            // Relocalized cleanly to a new stable pose
            lastAccepted = candidate
            lastTimestampMs = timestampMs
            consecutiveRejects = 0
            return true
        }
        return false
    }
}

enum class OcclusionStatus {
    CLEAR,
    OCCLUDED_BY_COVER,
    DEPTH_UNRELIABLE
}

data class OcclusionCheckResult(
    val status: OcclusionStatus,
    val obstacleDistanceMeters: Float? = null,
    val targetDistanceMeters: Float = 0f,
    val reliable: Boolean = false
)

/**
 * Thread-safe snapshot extracted from ARCore's `frame.acquireDepthImage16Bits()` (DEPTH16 format).
 * Lower 13 bits store distance in millimeters; upper 3 bits store confidence (`0` = low).
 */
data class DepthGridSnapshot(
    val width: Int,
    val height: Int,
    val depthMm: ShortArray,
    val validCoverageRatio: Float,
    val timestampMs: Long,
    val isRealDepthApi: Boolean = true
) {
    /**
     * Samples the median valid depth (in meters) in a small 3x3 window around normalized `[0..1]` UV.
     * Returns null if depth data is missing/zero or grid is invalid.
     */
    fun sampleDepthMeters(normX: Float, normY: Float): Float? {
        if (width <= 0 || height <= 0 || depthMm.size < width * height) return null
        val cx = (normX.coerceIn(0f, 1f) * (width - 1)).toInt()
        val cy = (normY.coerceIn(0f, 1f) * (height - 1)).toInt()
        val samples = ArrayList<Int>(9)
        for (dy in -1..1) {
            for (dx in -1..1) {
                val px = (cx + dx).coerceIn(0, width - 1)
                val py = (cy + dy).coerceIn(0, height - 1)
                val raw = depthMm[py * width + px].toInt() and 0xFFFF
                val mm = raw and 0x1FFF
                if (mm in 150..20_000) {
                    samples.add(mm)
                }
            }
        }
        if (samples.isEmpty()) return null
        samples.sort()
        return samples[samples.size / 2] / 1000f
    }

    /**
     * Compares live scene obstacle depth along the crosshair ray against an enemy's estimated distance.
     * If real depth reports a solid surface closer than `targetDistanceMeters - coverMarginMeters`,
     * the shot is honestly marked [OcclusionStatus.OCCLUDED_BY_COVER].
     * Never claims reliable cover blocking when coverage is below threshold or sample is absent.
     */
    fun evaluateOcclusion(
        normX: Float,
        normY: Float,
        targetDistanceMeters: Double,
        coverMarginMeters: Float = 0.45f,
        minCoverageRatio: Float = 0.18f
    ): OcclusionCheckResult {
        val targetDist = targetDistanceMeters.toFloat()
        if (!isRealDepthApi || validCoverageRatio < minCoverageRatio || targetDist <= 0.3f) {
            return OcclusionCheckResult(
                status = OcclusionStatus.DEPTH_UNRELIABLE,
                obstacleDistanceMeters = null,
                targetDistanceMeters = targetDist,
                reliable = false
            )
        }
        val sceneDepth = sampleDepthMeters(normX, normY)
            ?: return OcclusionCheckResult(
                status = OcclusionStatus.DEPTH_UNRELIABLE,
                obstacleDistanceMeters = null,
                targetDistanceMeters = targetDist,
                reliable = false
            )
        val occluded = sceneDepth < (targetDist - coverMarginMeters)
        return OcclusionCheckResult(
            status = if (occluded) OcclusionStatus.OCCLUDED_BY_COVER else OcclusionStatus.CLEAR,
            obstacleDistanceMeters = sceneDepth,
            targetDistanceMeters = targetDist,
            reliable = true
        )
    }

    /**
     * Evaluates occlusion specifically for a targeted anatomical zone (HEAD / UPPER_BODY / TORSO / LIMBS)
     * with strict freshness TTL (`maxAgeMs`). Samples both the exact crosshair ray point and the
     * targeted zone center so partial cover (e.g., sofa blocking TORSO while HEAD peeks above)
     * accurately blocks torso hits without falsely blocking clearly visible head hits.
     */
    fun evaluateZoneOcclusion(
        normX: Float,
        normY: Float,
        zoneRectNorm: com.example.game.ScreenRect,
        targetDistanceMeters: Double,
        nowMs: Long,
        maxAgeMs: Long = 400L,
        coverMarginMeters: Float = 0.45f,
        minCoverageRatio: Float = 0.18f
    ): OcclusionCheckResult {
        val targetDist = targetDistanceMeters.toFloat()
        if (!isRealDepthApi || timestampMs <= 0L || (nowMs - timestampMs) > maxAgeMs || (timestampMs - nowMs) > 1000L) {
            return OcclusionCheckResult(
                status = OcclusionStatus.DEPTH_UNRELIABLE,
                obstacleDistanceMeters = null,
                targetDistanceMeters = targetDist,
                reliable = false
            )
        }
        if (validCoverageRatio < minCoverageRatio || targetDist <= 0.3f) {
            return OcclusionCheckResult(
                status = OcclusionStatus.DEPTH_UNRELIABLE,
                obstacleDistanceMeters = null,
                targetDistanceMeters = targetDist,
                reliable = false
            )
        }
        val rayDepth = sampleDepthMeters(normX, normY)
            ?: return OcclusionCheckResult(
                status = OcclusionStatus.DEPTH_UNRELIABLE,
                obstacleDistanceMeters = null,
                targetDistanceMeters = targetDist,
                reliable = false
            )
        val zoneCenterDepth = sampleDepthMeters(
            zoneRectNorm.centerX.coerceIn(0f, 1f),
            zoneRectNorm.centerY.coerceIn(0f, 1f)
        )
        // Use the closer solid surface along the targeted ray (ray point or zone center)
        val effectiveObstacle = if (zoneCenterDepth != null) minOf(rayDepth, zoneCenterDepth) else rayDepth
        val occluded = effectiveObstacle < (targetDist - coverMarginMeters)
        return OcclusionCheckResult(
            status = if (occluded) OcclusionStatus.OCCLUDED_BY_COVER else OcclusionStatus.CLEAR,
            obstacleDistanceMeters = effectiveObstacle,
            targetDistanceMeters = targetDist,
            reliable = true
        )
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is DepthGridSnapshot) return false
        return width == other.width &&
            height == other.height &&
            validCoverageRatio == other.validCoverageRatio &&
            timestampMs == other.timestampMs &&
            isRealDepthApi == other.isRealDepthApi &&
            depthMm.contentEquals(other.depthMm)
    }

    override fun hashCode(): Int {
        var result = width
        result = 31 * result + height
        result = 31 * result + depthMm.contentHashCode()
        result = 31 * result + validCoverageRatio.hashCode()
        result = 31 * result + timestampMs.hashCode()
        result = 31 * result + isRealDepthApi.hashCode()
        return result
    }
}

enum class ArTrackingHealth(val wireValue: String, val labelAr: String) {
    INITIALIZING("INITIALIZING", "جاري تهيئة التتبع..."),
    TRACKING("TRACKING", "تتبع مستقر"),
    PAUSED("PAUSED", "التتبع متوقف مؤقتًا"),
    LIMITED("LIMITED", "تتبع محدود"),
    UNSUPPORTED("UNSUPPORTED", "ARCore غير مدعوم");

    val isHitRegistrationSafe: Boolean get() = this == TRACKING
}

enum class CloudAnchorSyncState(val wireValue: String, val labelAr: String) {
    IDLE("IDLE", "لم تبدأ المعايرة بعد"),
    HOSTING("HOSTING", "جاري رفع نقطة الارتكاز المشتركة (Cloud Anchor)..."),
    HOSTED("HOSTED", "تم إنشاء نقطة الارتكاز المشتركة بنجاح"),
    RESOLVING("RESOLVING", "جاري مزامنة نقطة الارتكاز مع المضيف..."),
    RESOLVED("RESOLVED", "تمت مزامنة الإحداثيات مع الغرفة بنجاح"),
    FAILED("FAILED", "تعذرت مزامنة Cloud Anchor — استخدم AprilTag الاحتياطي أو أعد المحاولة");

    val isReady: Boolean get() = this == HOSTED || this == RESOLVED
}

enum class SharedCalibrationMethod(val wireValue: String, val labelAr: String) {
    NONE("NONE", "غير معاير"),
    CLOUD_ANCHOR("CLOUD_ANCHOR", "ARCore Cloud Anchor"),
    APRILTAG_OPENCV("APRILTAG_OPENCV", "AprilTag + OpenCV"),
    FALLBACK_CAMERA_ONLY("FALLBACK_CAMERA_ONLY", "وضع الكاميرا فقط (بدون مرجع مشترك)");

    val hasSharedOrigin: Boolean get() = this == CLOUD_ANCHOR || this == APRILTAG_OPENCV
}

data class SharedArSnapshot(
    val arCoreActive: Boolean = false,
    val trackingHealth: ArTrackingHealth = ArTrackingHealth.INITIALIZING,
    val trackingFailureReasonAr: String = "",
    val trackingJumpRejected: Boolean = false,
    val horizontalPlanesCount: Int = 0,
    val verticalPlanesCount: Int = 0,
    val fps: Float = 0f,
    val depthSupported: Boolean = false,
    val depthActive: Boolean = false,
    val depthCoverageRatio: Float = 0f,
    val centerDepthMeters: Float? = null,
    val latestDepthGrid: DepthGridSnapshot? = null,
    val cameraPoseWorld: SharedPose = SharedPose(),
    val cameraPoseShared: SharedPose = SharedPose(),
    val sharedOriginReady: Boolean = false,
    val calibrationMethod: SharedCalibrationMethod = SharedCalibrationMethod.NONE,
    val cloudAnchorId: String = "",
    val cloudAnchorState: CloudAnchorSyncState = CloudAnchorSyncState.IDLE,
    val cloudAnchorMessageAr: String = "",
    val aprilTagDetectedId: Int? = null,
    val aprilTagFramesStable: Int = 0,
    val aprilTagStatusAr: String = "وجّه الكاميرا نحو علامة AprilTag (ID 0) لتثبيت المرجع المشترك",
    val lastErrorAr: String? = null
) {
    val totalPlanesCount: Int get() = horizontalPlanesCount + verticalPlanesCount
    val canHostAnchor: Boolean get() = arCoreActive && trackingHealth == ArTrackingHealth.TRACKING
    val spatialOriginStatusAr: String
        get() = when {
            sharedOriginReady && calibrationMethod == SharedCalibrationMethod.CLOUD_ANCHOR ->
                "مرجع مشترك نشط (Cloud Anchor)"
            sharedOriginReady && calibrationMethod == SharedCalibrationMethod.APRILTAG_OPENCV ->
                "مرجع مشترك نشط (AprilTag #${aprilTagDetectedId ?: 0})"
            trackingHealth == ArTrackingHealth.UNSUPPORTED ->
                "جهازك لا يدعم ARCore — المعايرة المكانية محدودة"
            else ->
                "بانتظار معايرة نقطة الأصل المشتركة"
        }
}

/** Utility helper for camera-intrinsics focal length validity checks. */
fun isValidFocalLength(fx: Float, fy: Float): Boolean =
    fx.isFinite() && fy.isFinite() && fx > 50f && fy > 50f

/** Safe angle normalization for yaw readings in `[0..360)`. */
fun normalizeHeading360(deg: Float): Float {
    val m = deg % 360f
    return if (m < 0f) m + 360f else m
}

/** Angular difference shortest path `[-180..180]`. */
fun shortestAngleDiffDeg(a: Float, b: Float): Float {
    var d = (a - b) % 360f
    if (d > 180f) d -= 360f
    if (d < -180f) d += 360f
    return abs(d)
}
