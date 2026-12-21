package com.example.ar

import android.annotation.SuppressLint
import android.util.Log
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.example.game.DetectedPosePerson
import com.example.game.ScreenRect
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.pose.Pose
import com.google.mlkit.vision.pose.PoseDetection
import com.google.mlkit.vision.pose.PoseDetector
import com.google.mlkit.vision.pose.PoseLandmark
import com.google.mlkit.vision.pose.defaults.PoseDetectorOptions
import java.io.Closeable
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

private const val TAG_POSE = "RiftArenaPose"

data class PoseDetectionFrame(
    val persons: List<DetectedPosePerson> = emptyList(),
    val analyzerActive: Boolean = false,
    val inferenceTimeMs: Long = 0L,
    val timestampMs: Long = 0L,
    val errorAr: String? = null
)

/**
 * Privacy-preserving on-device CameraX pose detector powered by bundled ML Kit Pose Detection
 * (BlazePose 33 body landmarks — same core architecture as MediaPipe Pose Landmarker).
 *
 * - Processes frames strictly in device RAM; ZERO image saving, ZERO video upload.
 * - ZERO face recognition or biometric identity storage.
 * - Extracts anatomical hit regions (HEAD, UPPER_BODY, TORSO, LIMBS) with landmark confidence
 *   so HEADSHOT is never awarded when head landmark precision is insufficient.
 */
class PoseDetectionAnalyzer(
    private val minFrameIntervalMs: Long = 75L,
    private val onPoseFrame: (PoseDetectionFrame) -> Unit
) : ImageAnalysis.Analyzer, Closeable {

    private val detector: PoseDetector by lazy {
        val options = PoseDetectorOptions.Builder()
            .setDetectorMode(PoseDetectorOptions.STREAM_MODE)
            .build()
        PoseDetection.getClient(options)
    }

    private val processing = AtomicBoolean(false)
    private val associator = MultiPersonIdAssociator(maxLostFrames = 3)
    private var lastSubmittedAtMs = 0L
    private var closed = false

    @SuppressLint("UnsafeOptInUsageError")
    override fun analyze(imageProxy: ImageProxy) {
        if (closed) {
            imageProxy.close()
            return
        }
        val now = System.currentTimeMillis()
        if (now - lastSubmittedAtMs < minFrameIntervalMs || !processing.compareAndSet(false, true)) {
            imageProxy.close()
            return
        }
        val mediaImage = imageProxy.image
        if (mediaImage == null) {
            processing.set(false)
            imageProxy.close()
            return
        }

        lastSubmittedAtMs = now
        val rotationDeg = imageProxy.imageInfo.rotationDegrees
        val uprightWidth: Float
        val uprightHeight: Float
        if (rotationDeg == 90 || rotationDeg == 270) {
            uprightWidth = imageProxy.height.toFloat()
            uprightHeight = imageProxy.width.toFloat()
        } else {
            uprightWidth = imageProxy.width.toFloat()
            uprightHeight = imageProxy.height.toFloat()
        }
        val startMs = now

        try {
            val inputImage = InputImage.fromMediaImage(mediaImage, rotationDeg)
            detector.process(inputImage)
                .addOnSuccessListener { pose ->
                    if (!closed) {
                        val person = extractNormalizedPerson(pose, uprightWidth, uprightHeight, startMs)
                        val associated = if (person != null) associator.update(listOf(person)) else {
                            associator.update(emptyList())
                            emptyList()
                        }
                        val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                        onPoseFrame(
                            PoseDetectionFrame(
                                persons = associated,
                                analyzerActive = true,
                                inferenceTimeMs = elapsed,
                                timestampMs = startMs,
                                errorAr = null
                            )
                        )
                    }
                }
                .addOnFailureListener { e ->
                    Log.w(TAG_POSE, "Pose detection failed: ${e.message}")
                    if (!closed) {
                        onPoseFrame(
                            PoseDetectionFrame(
                                persons = emptyList(),
                                analyzerActive = false,
                                inferenceTimeMs = 0L,
                                timestampMs = startMs,
                                errorAr = e.localizedMessage
                            )
                        )
                    }
                }
                .addOnCompleteListener {
                    processing.set(false)
                    imageProxy.close()
                }
        } catch (e: Exception) {
            Log.w(TAG_POSE, "Pose analyzer input error: ${e.message}")
            processing.set(false)
            imageProxy.close()
        }
    }

    override fun close() {
        closed = true
        try {
            detector.close()
        } catch (e: Exception) {
            Log.w(TAG_POSE, "Pose detector close warning: ${e.message}")
        }
    }

    companion object {
        private const val MIN_BODY_CONFIDENCE = 0.45f

        /**
         * Converts ML Kit 33-point body pose into normalized `[0..1]` anatomical hit regions.
         * Never stores face descriptors; uses only spatial landmark positions & visibility scores.
         */
        fun extractNormalizedPerson(
            pose: Pose,
            imageWidth: Float,
            imageHeight: Float,
            timestampMs: Long = System.currentTimeMillis()
        ): DetectedPosePerson? {
            if (imageWidth <= 1f || imageHeight <= 1f) return null

            fun lm(type: Int): PoseLandmark? =
                pose.getPoseLandmark(type)?.takeIf { it.inFrameLikelihood >= MIN_BODY_CONFIDENCE }

            val ls = lm(PoseLandmark.LEFT_SHOULDER)
            val rs = lm(PoseLandmark.RIGHT_SHOULDER)
            val lh = lm(PoseLandmark.LEFT_HIP)
            val rh = lm(PoseLandmark.RIGHT_HIP)

            // Require at least one shoulder and one core anchor to confirm a human body
            if (ls == null && rs == null) return null
            if (ls == null && lh == null && rh == null) return null
            if (rs == null && lh == null && rh == null) return null

            fun nx(p: PoseLandmark) = (p.position.x / imageWidth).coerceIn(0f, 1f)
            fun ny(p: PoseLandmark) = (p.position.y / imageHeight).coerceIn(0f, 1f)

            val allBody = listOfNotNull(
                ls, rs, lh, rh,
                lm(PoseLandmark.LEFT_ELBOW), lm(PoseLandmark.RIGHT_ELBOW),
                lm(PoseLandmark.LEFT_WRIST), lm(PoseLandmark.RIGHT_WRIST),
                lm(PoseLandmark.LEFT_KNEE), lm(PoseLandmark.RIGHT_KNEE),
                lm(PoseLandmark.LEFT_ANKLE), lm(PoseLandmark.RIGHT_ANKLE),
                lm(PoseLandmark.NOSE), lm(PoseLandmark.LEFT_EAR), lm(PoseLandmark.RIGHT_EAR)
            )
            if (allBody.size < 3) return null

            val shoulderXs = listOfNotNull(ls?.let(::nx), rs?.let(::nx))
            val shoulderYs = listOfNotNull(ls?.let(::ny), rs?.let(::ny))
            val shoulderCenterX = shoulderXs.average().toFloat()
            val shoulderTopY = shoulderYs.minOrNull() ?: 0.35f
            val shoulderSpanNorm = if (ls != null && rs != null) {
                hypot((nx(ls) - nx(rs)).toDouble(), (ny(ls) - ny(rs)).toDouble()).toFloat()
                    .coerceIn(0.03f, 0.70f)
            } else {
                0.14f
            }

            // Head anatomical region derived from head landmarks with strict confidence reporting
            val nose = pose.getPoseLandmark(PoseLandmark.NOSE)
            val leftEar = pose.getPoseLandmark(PoseLandmark.LEFT_EAR)
            val rightEar = pose.getPoseLandmark(PoseLandmark.RIGHT_EAR)
            val headLandmarks = listOfNotNull(nose, leftEar, rightEar)
                .filter { it.inFrameLikelihood >= 0.45f }

            val headConfidence: Float
            val headRect: ScreenRect
            if (headLandmarks.isNotEmpty()) {
                headConfidence = headLandmarks.map { it.inFrameLikelihood }.average().toFloat()
                val hcx = headLandmarks.map(::nx).average().toFloat()
                val hcy = headLandmarks.map(::ny).average().toFloat()
                val headRadiusX = (shoulderSpanNorm * 0.36f).coerceIn(0.03f, 0.14f)
                val headRadiusY = (shoulderSpanNorm * 0.56f).coerceIn(0.045f, 0.20f)
                headRect = ScreenRect(
                    left = (hcx - headRadiusX).coerceIn(0f, 1f),
                    top = (hcy - headRadiusY * 0.95f).coerceIn(0f, 1f),
                    right = (hcx + headRadiusX).coerceIn(0f, 1f),
                    bottom = (min(hcy + headRadiusY * 0.75f, shoulderTopY + 0.01f)).coerceIn(0f, 1f)
                )
            } else {
                headConfidence = 0f
                val hHalfW = (shoulderSpanNorm * 0.34f).coerceIn(0.025f, 0.12f)
                val hHeight = (shoulderSpanNorm * 0.68f).coerceIn(0.045f, 0.18f)
                headRect = ScreenRect(
                    left = (shoulderCenterX - hHalfW).coerceIn(0f, 1f),
                    top = (shoulderTopY - hHeight).coerceIn(0f, 1f),
                    right = (shoulderCenterX + hHalfW).coerceIn(0f, 1f),
                    bottom = shoulderTopY.coerceIn(0f, 1f)
                )
            }

            // Upper body & torso hit boxes from shoulders down to hips
            val hipXs = listOfNotNull(lh?.let(::nx), rh?.let(::nx))
            val hipYs = listOfNotNull(lh?.let(::ny), rh?.let(::ny))
            val torsoLeft = min(
                shoulderXs.minOrNull() ?: (shoulderCenterX - shoulderSpanNorm * 0.5f),
                hipXs.minOrNull() ?: (shoulderCenterX - shoulderSpanNorm * 0.45f)
            ) - shoulderSpanNorm * 0.14f
            val torsoRight = max(
                shoulderXs.maxOrNull() ?: (shoulderCenterX + shoulderSpanNorm * 0.5f),
                hipXs.maxOrNull() ?: (shoulderCenterX + shoulderSpanNorm * 0.45f)
            ) + shoulderSpanNorm * 0.14f
            val hipBottomY = if (hipYs.isNotEmpty()) {
                hipYs.maxOrNull()!!
            } else {
                (shoulderTopY + shoulderSpanNorm * 1.45f).coerceAtMost(0.95f)
            }
            val upperSplitY = shoulderTopY + (hipBottomY - shoulderTopY) * 0.48f

            val upperBodyRect = ScreenRect(
                left = torsoLeft.coerceIn(0f, 1f),
                top = (shoulderTopY - 0.015f).coerceIn(0f, 1f),
                right = torsoRight.coerceIn(0f, 1f),
                bottom = upperSplitY.coerceIn(0f, 1f)
            )
            val torsoRect = ScreenRect(
                left = (torsoLeft + shoulderSpanNorm * 0.04f).coerceIn(0f, 1f),
                top = upperSplitY.coerceIn(0f, 1f),
                right = (torsoRight - shoulderSpanNorm * 0.04f).coerceIn(0f, 1f),
                bottom = (hipBottomY + 0.02f).coerceIn(0f, 1f)
            )

            // Full body envelope covering limbs as fallback hit area
            val minX = allBody.minOf(::nx) - 0.025f
            val maxX = allBody.maxOf(::nx) + 0.025f
            val minY = min(headRect.top, allBody.minOf(::ny))
            val maxY = allBody.maxOf(::ny) + 0.03f
            val fullBodyRect = ScreenRect(
                left = minX.coerceIn(0f, 1f),
                top = minY.coerceIn(0f, 1f),
                right = maxX.coerceIn(0f, 1f),
                bottom = maxY.coerceIn(0f, 1f)
            )

            // Monocular fallback distance estimation from adult shoulder span (~0.42m avg)
            // Used only when ARCore Depth API is not supplying metric depth.
            val estimatedDistM = (0.48f / shoulderSpanNorm.coerceAtLeast(0.035f))
                .toDouble()
                .coerceIn(1.5, 38.0)
            val avgConfidence = allBody.map { it.inFrameLikelihood }.average().toFloat()
            val bodyCenteredX = abs(fullBodyRect.centerX - 0.5f)
            val isStandingOrCrouched = fullBodyRect.height > 0.14f

            if (!isStandingOrCrouched && bodyCenteredX > 0.48f) return null

            val upperScores = listOfNotNull(ls, rs).map { it.inFrameLikelihood }
            val upperBodyConf = if (upperScores.isNotEmpty()) upperScores.average().toFloat() else 0f
            val torsoScores = listOfNotNull(ls, rs, lh, rh).map { it.inFrameLikelihood }
            val torsoConf = if (torsoScores.isNotEmpty()) torsoScores.average().toFloat() else 0f
            val limbScores = listOfNotNull(
                lm(PoseLandmark.LEFT_ELBOW), lm(PoseLandmark.RIGHT_ELBOW),
                lm(PoseLandmark.LEFT_WRIST), lm(PoseLandmark.RIGHT_WRIST),
                lm(PoseLandmark.LEFT_KNEE), lm(PoseLandmark.RIGHT_KNEE),
                lm(PoseLandmark.LEFT_ANKLE), lm(PoseLandmark.RIGHT_ANKLE)
            ).map { it.inFrameLikelihood }
            val limbsConf = if (limbScores.isNotEmpty()) limbScores.average().toFloat() else 0f

            return DetectedPosePerson(
                centerXNorm = fullBodyRect.centerX,
                centerYNorm = fullBodyRect.centerY,
                fullBodyRectNorm = fullBodyRect,
                headRectNorm = headRect,
                upperBodyRectNorm = upperBodyRect,
                torsoRectNorm = torsoRect,
                headConfidence = headConfidence,
                bodyConfidence = avgConfidence,
                shoulderSpanNorm = shoulderSpanNorm,
                estimatedDistanceMeters = estimatedDistM,
                depthSource = "POSE_ESTIMATE",
                upperBodyConfidence = upperBodyConf,
                torsoConfidence = torsoConf,
                limbsConfidence = limbsConf,
                capturedAtMs = timestampMs
            )
        }
    }
}
