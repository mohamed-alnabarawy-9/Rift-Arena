package com.example.ar

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.example.game.DetectedPosePerson
import com.example.game.ScreenRect
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.components.containers.NormalizedLandmark
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarker
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Pure Kotlin IoU + centroid multi-person tracker that maintains persistent `trackingId`s
 * across consecutive frames (local-only in RAM; zero biometric/face descriptors).
 */
class MultiPersonIdAssociator(
    private val maxLostFrames: Int = 8,
    private val minMatchScore: Float = 0.22f
) {
    private data class TrackState(
        val id: Int,
        var lastPerson: DetectedPosePerson,
        var lostFrames: Int = 0,
        var ageFrames: Int = 1
    )

    private var nextTrackId = 1
    private val activeTracks = mutableListOf<TrackState>()

    @Synchronized
    fun reset() {
        activeTracks.clear()
        nextTrackId = 1
    }

    @Synchronized
    fun update(detections: List<DetectedPosePerson>): List<DetectedPosePerson> {
        val matchedTrackIndices = HashSet<Int>()
        val result = ArrayList<DetectedPosePerson>(detections.size)

        for (det in detections) {
            var bestIdx = -1
            var bestScore = minMatchScore
            for (i in activeTracks.indices) {
                if (matchedTrackIndices.contains(i)) continue
                val prev = activeTracks[i].lastPerson
                val iou = computeIoU(prev.fullBodyRectNorm, det.fullBodyRectNorm)
                val dx = prev.centerXNorm - det.centerXNorm
                val dy = prev.centerYNorm - det.centerYNorm
                val centerDist = sqrt(dx * dx + dy * dy)
                val distSim = (1f - (centerDist / 0.45f)).coerceIn(0f, 1f)
                val score = iou * 0.65f + distSim * 0.35f
                if (score > bestScore) {
                    bestScore = score
                    bestIdx = i
                }
            }

            if (bestIdx >= 0) {
                val track = activeTracks[bestIdx]
                matchedTrackIndices.add(bestIdx)
                track.lostFrames = 0
                track.ageFrames += 1
                val trackedPerson = det.copy(
                    trackingId = track.id,
                    trackingAgeFrames = track.ageFrames,
                    trackingLost = false
                )
                track.lastPerson = trackedPerson
                result.add(trackedPerson)
            } else {
                val assignedId = nextTrackId++
                val trackedPerson = det.copy(
                    trackingId = assignedId,
                    trackingAgeFrames = 1,
                    trackingLost = false
                )
                activeTracks.add(TrackState(id = assignedId, lastPerson = trackedPerson))
                matchedTrackIndices.add(activeTracks.lastIndex)
                result.add(trackedPerson)
            }
        }

        val iterator = activeTracks.iterator()
        var idx = 0
        while (iterator.hasNext()) {
            val t = iterator.next()
            if (!matchedTrackIndices.contains(idx)) {
                t.lostFrames += 1
                if (t.lostFrames > maxLostFrames) {
                    iterator.remove()
                }
            }
            idx += 1
        }
        return result
    }

    private fun computeIoU(a: ScreenRect, b: ScreenRect): Float {
        val ix1 = max(a.left, b.left)
        val iy1 = max(a.top, b.top)
        val ix2 = min(a.right, b.right)
        val iy2 = min(a.bottom, b.bottom)
        val iw = (ix2 - ix1).coerceAtLeast(0f)
        val ih = (iy2 - iy1).coerceAtLeast(0f)
        val inter = iw * ih
        if (inter <= 0f) return 0f
        val areaA = (a.width * a.height).coerceAtLeast(1e-5f)
        val areaB = (b.width * b.height).coerceAtLeast(1e-5f)
        return (inter / (areaA + areaB - inter)).coerceIn(0f, 1f)
    }
}

/**
 * True local **Multi-Person Pose Tracker** powered by MediaPipe Tasks Vision (`0.10.20`, Apache 2.0,
 * `minSdk = 24` compatible) running the bundled `pose_landmarker_lite.task` with `numPoses = 4`.
 *
 * Privacy guarantees:
 * - Processes frames strictly in RAM on-device (ZERO images uploaded, ZERO video saved).
 * - ZERO face recognition or biometric templates.
 * - Exposes persistent tracking IDs and honest `HEAD` landmark confidence gating.
 */
class MultiPersonPoseTracker(
    context: Context,
    private val maxPoses: Int = 4,
    private val modelAssetPath: String = "pose_landmarker_lite.task"
) {
    private val appContext = context.applicationContext
    private val associator = MultiPersonIdAssociator()
    private var landmarker: PoseLandmarker? = null
    private var initAttempted = false

    @Volatile
    var isAvailable: Boolean = false
        private set

    @Volatile
    var statusLabelAr: String = "جاري تهيئة تتبع الأشخاص المتعددين..."
        private set

    fun ensureInitialized(): Boolean {
        if (initAttempted) return isAvailable
        initAttempted = true
        return try {
            val baseOptions = BaseOptions.builder()
                .setModelAssetPath(modelAssetPath)
                .build()
            val options = PoseLandmarker.PoseLandmarkerOptions.builder()
                .setBaseOptions(baseOptions)
                .setRunningMode(RunningMode.IMAGE)
                .setNumPoses(maxPoses)
                .setMinPoseDetectionConfidence(0.45f)
                .setMinPosePresenceConfidence(0.45f)
                .setMinTrackingConfidence(0.45f)
                .build()
            landmarker = PoseLandmarker.createFromOptions(appContext, options)
            isAvailable = true
            statusLabelAr = "تتبع متعدد الأشخاص نشط (حتى $maxPoses لاعبين)"
            Log.i(TAG, "MediaPipe Multi-Person PoseLandmarker initialized (maxPoses=$maxPoses)")
            true
        } catch (e: Throwable) {
            isAvailable = false
            statusLabelAr = "تعذر تشغيل نموذج Multi-Pose — يعمل وضع التتبع الأحادي الاحتياطي"
            Log.w(TAG, "MediaPipe PoseLandmarker unavailable: ${e.message}")
            false
        }
    }

    fun detectPeople(bitmap: Bitmap, timestampMs: Long = System.currentTimeMillis()): List<DetectedPosePerson> {
        if (!ensureInitialized()) return emptyList()
        val activeLandmarker = landmarker ?: return emptyList()
        return try {
            val mpImage = BitmapImageBuilder(bitmap).build()
            val result = activeLandmarker.detect(mpImage)
            val rawPeople = result.landmarks().mapNotNull { landmarks ->
                extractPersonFromLandmarks(landmarks, timestampMs)
            }
            associator.update(rawPeople)
        } catch (e: Throwable) {
            Log.w(TAG, "Multi-person pose detect warning: ${e.message}")
            emptyList()
        }
    }

    fun resetTracking() {
        associator.reset()
    }

    fun close() {
        try {
            landmarker?.close()
        } catch (_: Exception) {
        } finally {
            landmarker = null
            isAvailable = false
        }
    }

    private fun extractPersonFromLandmarks(
        landmarks: List<NormalizedLandmark>,
        timestampMs: Long
    ): DetectedPosePerson? {
        if (landmarks.size < 29) return null
        val nose = landmarks[0]
        val leftEye = landmarks[2]
        val rightEye = landmarks[5]
        val leftShoulder = landmarks[11]
        val rightShoulder = landmarks[12]
        val leftHip = landmarks[23]
        val rightHip = landmarks[24]
        val leftKnee = landmarks[25]
        val rightKnee = landmarks[26]
        val leftAnkle = landmarks[27]
        val rightAnkle = landmarks[28]

        fun vis(lm: NormalizedLandmark): Float = lm.visibility().orElse(0f)

        val shoulderConf = min(vis(leftShoulder), vis(rightShoulder))
        val hipConf = min(vis(leftHip), vis(rightHip))
        val lowerConf = max(min(vis(leftKnee), vis(rightKnee)), min(vis(leftAnkle), vis(rightAnkle)))
        val bodyConf = max(shoulderConf * 0.7f + hipConf * 0.3f, (vis(nose) + shoulderConf) * 0.5f)
            .coerceIn(0f, 1f)
        if (bodyConf < 0.32f) return null

        val headConf = ((vis(nose) + vis(leftEye) + vis(rightEye)) / 3f).coerceIn(0f, 1f)
        val upperBodyConf = ((vis(leftShoulder) + vis(rightShoulder)) * 0.5f).coerceIn(0f, 1f)
        val torsoConf = ((shoulderConf + hipConf) * 0.5f).coerceIn(0f, 1f)
        val limbsConf = max(hipConf, lowerConf).coerceIn(0f, 1f)

        val xs = landmarks.filter { vis(it) >= 0.30f }.map { it.x() }
        val ys = landmarks.filter { vis(it) >= 0.30f }.map { it.y() }
        if (xs.isEmpty() || ys.isEmpty()) return null

        val minX = xs.minOrNull() ?: return null
        val maxX = xs.maxOrNull() ?: return null
        val minY = ys.minOrNull() ?: return null
        val maxY = ys.maxOrNull() ?: return null

        val bodyW = (maxX - minX).coerceAtLeast(0.06f)
        val bodyH = (maxY - minY).coerceAtLeast(0.14f)
        val padX = bodyW * 0.08f
        val padY = bodyH * 0.04f

        val fullRect = ScreenRect(
            left = (minX - padX).coerceIn(0f, 1f),
            top = (minY - padY).coerceIn(0f, 1f),
            right = (maxX + padX).coerceIn(0f, 1f),
            bottom = (maxY + padY).coerceIn(0f, 1f)
        )

        val shoulderSpan = abs(rightShoulder.x() - leftShoulder.x()).coerceAtLeast(0.04f)
        val shoulderCenterX = (leftShoulder.x() + rightShoulder.x()) * 0.5f
        val shoulderY = (leftShoulder.y() + rightShoulder.y()) * 0.5f
        val hipY = (leftHip.y() + rightHip.y()) * 0.5f
        val ankleY = max(leftAnkle.y(), rightAnkle.y())

        val headW = (shoulderSpan * 0.72f).coerceIn(0.045f, 0.22f)
        val headTop = (nose.y() - headW * 0.85f).coerceIn(0f, shoulderY)
        val headBottom = (shoulderY - 0.008f).coerceIn(headTop + 0.03f, 1f)
        val headRect = ScreenRect(
            left = (shoulderCenterX - headW * 0.5f).coerceIn(0f, 1f),
            top = headTop,
            right = (shoulderCenterX + headW * 0.5f).coerceIn(0f, 1f),
            bottom = headBottom
        )

        val torsoBottom = hipY.coerceIn(shoulderY + 0.06f, ankleY.coerceAtLeast(shoulderY + 0.08f))
        val upperBottom = (shoulderY + (torsoBottom - shoulderY) * 0.48f).coerceIn(shoulderY + 0.04f, 1f)
        val upperRect = ScreenRect(
            left = (shoulderCenterX - shoulderSpan * 0.62f).coerceIn(0f, 1f),
            top = shoulderY.coerceIn(0f, 1f),
            right = (shoulderCenterX + shoulderSpan * 0.62f).coerceIn(0f, 1f),
            bottom = upperBottom
        )
        val torsoRect = ScreenRect(
            left = (shoulderCenterX - shoulderSpan * 0.54f).coerceIn(0f, 1f),
            top = upperBottom,
            right = (shoulderCenterX + shoulderSpan * 0.54f).coerceIn(0f, 1f),
            bottom = torsoBottom.coerceIn(upperBottom + 0.02f, 1f)
        )

        // Monocular estimate fallback (~0.42m adult shoulder span * typical phone focal ratio ~0.82)
        val estDistMeters = (0.42 / shoulderSpan.toDouble() * 0.82).coerceIn(1.2, 22.0)

        return DetectedPosePerson(
            centerXNorm = fullRect.centerX,
            centerYNorm = fullRect.centerY,
            fullBodyRectNorm = fullRect,
            headRectNorm = headRect,
            upperBodyRectNorm = upperRect,
            torsoRectNorm = torsoRect,
            headConfidence = headConf,
            bodyConfidence = bodyConf,
            upperBodyConfidence = upperBodyConf,
            torsoConfidence = torsoConf,
            limbsConfidence = limbsConf,
            shoulderSpanNorm = shoulderSpan,
            estimatedDistanceMeters = estDistMeters,
            depthSource = "MEDIAPIPE_MULTIPOSE",
            capturedAtMs = timestampMs
        )
    }

    companion object {
        private const val TAG = "MultiPersonPoseTracker"
    }
}
