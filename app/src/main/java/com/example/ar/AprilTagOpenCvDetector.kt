package com.example.ar

import android.util.Log
import org.opencv.android.OpenCVLoader
import org.opencv.calib3d.Calib3d
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfDouble
import org.opencv.core.MatOfPoint
import org.opencv.core.MatOfPoint2f
import org.opencv.core.MatOfPoint3f
import org.opencv.core.Point
import org.opencv.core.Point3
import org.opencv.core.Size
import org.opencv.core.TermCriteria
import org.opencv.imgproc.Imgproc
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Pure Kotlin AprilTag `tag36h11` codec (official codes from AprilRobotics/apriltag, BSD 2-Clause).
 * Used both by the OpenCV detector and the in-app printable/displayable calibration marker,
 * and unit-tested directly on JVM.
 */
object AprilTagCodec {
    /** Official first 6 codes of `tag36h11` (`codedata[0..5]` from `AprilRobotics/apriltag/tag36h11.c`). */
    val TAG36H11_CODES: LongArray = longArrayOf(
        0x0000000d7e00984bL, // ID 0
        0x0000000dda664ca7L, // ID 1
        0x0000000dc4a1c821L, // ID 2
        0x0000000e17b470e9L, // ID 3
        0x0000000ef91d01b1L, // ID 4
        0x0000000f429cdd73L  // ID 5
    )

    const val DEFAULT_TAG_ID = 0
    const val DEFAULT_TAG_SIZE_METERS = 0.16f // 16cm printed A4/screen marker

    data class TagMatch(
        val id: Int,
        val rotationStepsCW: Int, // 0, 1, 2, or 3 quarter-turns clockwise to align with canonical orientation
        val hammingDistance: Int
    )

    /** Rotates a 6x6 packed 36-bit tag code 90 degrees clockwise. */
    fun rotateCode90CW(code: Long): Long {
        var out = 0L
        for (r in 0 until 6) {
            for (c in 0 until 6) {
                val srcBitIdx = 35 - (r * 6 + c)
                val bit = (code ushr srcBitIdx) and 1L
                val dstR = c
                val dstC = 5 - r
                val dstBitIdx = 35 - (dstR * 6 + dstC)
                out = out or (bit shl dstBitIdx)
            }
        }
        return out
    }

    fun hammingDistance(a: Long, b: Long): Int =
        java.lang.Long.bitCount((a xor b) and 0xFFFFFFFFFL)

    /**
     * Matches an extracted 36-bit payload (`1` = white, `0` = black, row-major MSB first)
     * across all 4 rotations with error-correction tolerance up to `maxHamming`.
     */
    fun matchTag36h11(observedCode: Long, maxHamming: Int = 2): TagMatch? {
        var best: TagMatch? = null
        val obs = observedCode and 0xFFFFFFFFFL
        for (id in TAG36H11_CODES.indices) {
            var candidate = TAG36H11_CODES[id]
            for (rot in 0 until 4) {
                val dist = hammingDistance(obs, candidate)
                if (dist <= maxHamming && (best == null || dist < best.hammingDistance)) {
                    best = TagMatch(id = id, rotationStepsCW = rot, hammingDistance = dist)
                }
                candidate = rotateCode90CW(candidate)
            }
        }
        return best
    }

    /**
     * Generates a 10x10 boolean matrix (`true` = white, `false` = black):
     * - 1-cell white quiet zone border
     * - 1-cell black fiducial frame
     * - 6x6 official `tag36h11` data cells
     */
    fun generateMarkerGrid10x10(tagId: Int = DEFAULT_TAG_ID): Array<BooleanArray> {
        val code = TAG36H11_CODES[tagId.coerceIn(0, TAG36H11_CODES.lastIndex)]
        val grid = Array(10) { BooleanArray(10) { true } } // white quiet zone
        for (r in 1..8) {
            for (c in 1..8) {
                grid[r][c] = false // black border
            }
        }
        for (r in 0 until 6) {
            for (c in 0 until 6) {
                val bitIdx = 35 - (r * 6 + c)
                val isWhite = ((code ushr bitIdx) and 1L) == 1L
                grid[r + 2][c + 2] = isWhite
            }
        }
        return grid
    }
}

data class AprilTagDetection(
    val tagId: Int,
    val hammingDistance: Int,
    val corners: List<Pair<Float, Float>>,
    val poseInCamera: SharedPose,
    val poseInWorld: SharedPose,
    val blurVariance: Double,
    val stableFrames: Int,
    val locked: Boolean
)

/**
 * Genuine OpenCV 4.11.0 AprilTag (`tag36h11`) detector & 6-DoF pose estimator.
 *
 * Uses OpenCV ONLY for real CV tasks:
 * - Laplacian blur rejection
 * - Adaptive threshold + contour quad extraction
 * - `Imgproc.cornerSubPix` sub-pixel refinement
 * - `Imgproc.warpPerspective` bit grid sampling
 * - `Calib3d.solvePnP` 6-DoF marker pose estimation with ARCore camera intrinsics
 */
class AprilTagOpenCvDetector(
    private val tagSizeMeters: Float = AprilTagCodec.DEFAULT_TAG_SIZE_METERS,
    private val requiredStableFrames: Int = 4,
    private val minBlurVariance: Double = 55.0
) {
    private var openCvReady = false
    private var initAttempted = false

    private var lastTagId: Int? = null
    private var lastTagWorldPos: Vec3? = null
    private var stableFrameCount: Int = 0

    fun ensureInitialized(): Boolean {
        if (initAttempted) return openCvReady
        initAttempted = true
        return try {
            openCvReady = OpenCVLoader.initLocal()
            Log.i(TAG, "OpenCVLoader.initLocal() = $openCvReady")
            openCvReady
        } catch (e: Throwable) {
            Log.e(TAG, "OpenCV native initialization failed: ${e.message}")
            openCvReady = false
            false
        }
    }

    fun resetStability() {
        lastTagId = null
        lastTagWorldPos = null
        stableFrameCount = 0
    }

    data class DetectionFeedback(
        val detection: AprilTagDetection?,
        val statusMessageAr: String
    )

    fun detect(frame: CameraAnalysisFrame): DetectionFeedback {
        if (!ensureInitialized()) {
            return DetectionFeedback(
                detection = null,
                statusMessageAr = "تعذر تشغيل OpenCV لاكتشاف AprilTag على هذا الجهاز."
            )
        }
        if (frame.width < 64 || frame.height < 64 || frame.grayBytes.size < frame.width * frame.height) {
            return DetectionFeedback(null, "إطار الكاميرا غير جاهز بعد.")
        }

        val gray = Mat(frame.height, frame.width, CvType.CV_8UC1)
        val lap = Mat()
        val thresh = Mat()
        val hierarchy = Mat()
        val warped = Mat()

        return try {
            gray.put(0, 0, frame.grayBytes)

            // 1) Blur rejection via Laplacian variance
            Imgproc.Laplacian(gray, lap, CvType.CV_64F)
            val meanMat = org.opencv.core.MatOfDouble()
            val stdMat = org.opencv.core.MatOfDouble()
            Core.meanStdDev(lap, meanMat, stdMat)
            val stdVal = stdMat.get(0, 0)?.get(0) ?: 0.0
            val blurVariance = stdVal * stdVal
            meanMat.release()
            stdMat.release()

            if (blurVariance < minBlurVariance) {
                return DetectionFeedback(
                    null,
                    "الصورة غير حادة (تشوش حركة) — ثبّت الهاتف أمام علامة AprilTag."
                )
            }

            // 2) Adaptive threshold + contours
            Imgproc.adaptiveThreshold(
                gray,
                thresh,
                255.0,
                Imgproc.ADAPTIVE_THRESH_GAUSSIAN_C,
                Imgproc.THRESH_BINARY_INV,
                21,
                5.0
            )
            val contours = ArrayList<MatOfPoint>()
            Imgproc.findContours(
                thresh,
                contours,
                hierarchy,
                Imgproc.RETR_LIST,
                Imgproc.CHAIN_APPROX_SIMPLE
            )

            val minArea = (frame.width * frame.height) * 0.008
            val maxArea = (frame.width * frame.height) * 0.72
            val warpSize = 80.0
            val cellSize = warpSize / 8.0
            val dstCorners = MatOfPoint2f(
                Point(0.0, 0.0),
                Point(warpSize - 1.0, 0.0),
                Point(warpSize - 1.0, warpSize - 1.0),
                Point(0.0, warpSize - 1.0)
            )
            val subPixCriteria = TermCriteria(
                TermCriteria.EPS + TermCriteria.MAX_ITER,
                20,
                0.03
            )

            var foundDetection: AprilTagDetection? = null

            for (contour in contours) {
                val area = Imgproc.contourArea(contour)
                if (area < minArea || area > maxArea) {
                    contour.release()
                    continue
                }
                val contour2f = MatOfPoint2f(*contour.toArray())
                val peri = Imgproc.arcLength(contour2f, true)
                val approx = MatOfPoint2f()
                Imgproc.approxPolyDP(contour2f, approx, 0.035 * peri, true)
                val approxPts = approx.toArray()
                val approxInt = MatOfPoint(*approxPts.map { Point(it.x, it.y) }.toTypedArray())
                val isQuad = approxPts.size == 4 && Imgproc.isContourConvex(approxInt)
                approxInt.release()
                contour.release()
                contour2f.release()

                if (!isQuad) {
                    approx.release()
                    continue
                }

                // Order corners clockwise: TL, TR, BR, BL
                val ordered = orderCornersClockwise(approxPts)
                approx.release()

                val cornerMat = MatOfPoint2f(*ordered)
                try {
                    Imgproc.cornerSubPix(gray, cornerMat, Size(5.0, 5.0), Size(-1.0, -1.0), subPixCriteria)
                } catch (_: Exception) {
                }
                val refined = cornerMat.toArray()

                val persp = Imgproc.getPerspectiveTransform(cornerMat, dstCorners)
                Imgproc.warpPerspective(gray, warped, persp, Size(warpSize, warpSize))
                persp.release()

                // Threshold warped patch using Otsu to adapt to local lighting across tag
                val bin = Mat()
                Imgproc.threshold(warped, bin, 0.0, 255.0, Imgproc.THRESH_BINARY or Imgproc.THRESH_OTSU)

                // Verify outer 1-cell border is black (>= 22 of 28 border cells dark)
                var darkBorder = 0
                var borderTotal = 0
                for (r in 0 until 8) {
                    for (c in 0 until 8) {
                        if (r == 0 || r == 7 || c == 0 || c == 7) {
                            borderTotal += 1
                            if (sampleCellMean(bin, r, c, cellSize) < 110.0) {
                                darkBorder += 1
                            }
                        }
                    }
                }
                if (darkBorder < borderTotal - 6) {
                    bin.release()
                    cornerMat.release()
                    continue
                }

                // Extract 6x6 inner code bits (`1` = white, `0` = black)
                var codeBits = 0L
                for (r in 0 until 6) {
                    for (c in 0 until 6) {
                        val isWhite = sampleCellMean(bin, r + 1, c + 1, cellSize) >= 127.0
                        codeBits = (codeBits shl 1) or if (isWhite) 1L else 0L
                    }
                }
                bin.release()

                val match = AprilTagCodec.matchTag36h11(codeBits, maxHamming = 2)
                if (match != null) {
                    // Align quad corners with tag's canonical orientation
                    val aligned = rotateCorners(refined, match.rotationStepsCW)
                    val poseInCam = estimatePosePnP(aligned, frame)
                    cornerMat.release()
                    if (poseInCam != null) {
                        // Convert OpenCV camera convention (+X right, +Y down, +Z forward)
                        // to ARCore camera convention (+X right, +Y up, -Z forward).
                        val arCamPose = openCvPoseToArCorePose(poseInCam)
                        val worldPose = frame.cameraPoseWorld.compose(arCamPose)

                        val prevPos = lastTagWorldPos
                        val drift = prevPos?.distanceTo(worldPose.position) ?: 0f
                        if (lastTagId == match.id && (prevPos == null || drift <= 0.16f)) {
                            stableFrameCount += 1
                        } else {
                            lastTagId = match.id
                            stableFrameCount = 1
                        }
                        lastTagWorldPos = worldPose.position

                        val locked = stableFrameCount >= requiredStableFrames
                        foundDetection = AprilTagDetection(
                            tagId = match.id,
                            hammingDistance = match.hammingDistance,
                            corners = aligned.map { Pair(it.x.toFloat() / frame.width, it.y.toFloat() / frame.height) },
                            poseInCamera = arCamPose,
                            poseInWorld = worldPose,
                            blurVariance = blurVariance,
                            stableFrames = stableFrameCount,
                            locked = locked
                        )
                        break
                    }
                } else {
                    cornerMat.release()
                }
            }
            dstCorners.release()

            if (foundDetection != null) {
                val msg = if (foundDetection.locked) {
                    "تم التقاط وتثبيت AprilTag #${foundDetection.tagId} بنجاح!"
                } else {
                    "تم رصد AprilTag #${foundDetection.tagId} — ثبّت الهاتف (${foundDetection.stableFrames}/$requiredStableFrames)..."
                }
                DetectionFeedback(foundDetection, msg)
            } else {
                DetectionFeedback(
                    null,
                    "لم يتم رصد علامة AprilTag (ID 0) — وجّه الكاميرا مباشرة نحو العلامة بإضاءة جيدة."
                )
            }
        } catch (e: Throwable) {
            Log.w(TAG, "AprilTag detect warning: ${e.message}")
            DetectionFeedback(null, "جاري مسح العلامة...")
        } finally {
            gray.release()
            lap.release()
            thresh.release()
            hierarchy.release()
            warped.release()
        }
    }

    private fun sampleCellMean(bin: Mat, row: Int, col: Int, cellSize: Double): Double {
        val x0 = (col * cellSize + cellSize * 0.25).toInt().coerceIn(0, bin.cols() - 1)
        val y0 = (row * cellSize + cellSize * 0.25).toInt().coerceIn(0, bin.rows() - 1)
        val x1 = ((col + 1) * cellSize - cellSize * 0.25).toInt().coerceIn(x0 + 1, bin.cols())
        val y1 = ((row + 1) * cellSize - cellSize * 0.25).toInt().coerceIn(y0 + 1, bin.rows())
        val sub = bin.submat(y0, y1, x0, x1)
        val mean = Core.mean(sub).`val`[0]
        sub.release()
        return mean
    }

    private fun orderCornersClockwise(pts: Array<Point>): Array<Point> {
        val cx = pts.sumOf { it.x } / pts.size
        val cy = pts.sumOf { it.y } / pts.size
        val sorted = pts.sortedBy { atan2(it.y - cy, it.x - cx) }
        // Rotate list so TL (minimum x+y) is first
        val tlIndex = sorted.indices.minByOrNull { sorted[it].x + sorted[it].y } ?: 0
        return Array(4) { i -> sorted[(tlIndex + i) % 4] }
    }

    private fun rotateCorners(corners: Array<Point>, rotCW: Int): Array<Point> {
        val shift = ((rotCW % 4) + 4) % 4
        return Array(4) { i -> corners[(i + shift) % 4] }
    }

    private fun estimatePosePnP(corners: Array<Point>, frame: CameraAnalysisFrame): SharedPose? {
        if (!isValidFocalLength(frame.fx, frame.fy)) return null
        val half = tagSizeMeters * 0.5
        val objPts = MatOfPoint3f(
            Point3(-half, half, 0.0),
            Point3(half, half, 0.0),
            Point3(half, -half, 0.0),
            Point3(-half, -half, 0.0)
        )
        val imgPts = MatOfPoint2f(*corners)
        val cameraMatrix = Mat(3, 3, CvType.CV_64F).apply {
            put(0, 0, frame.fx.toDouble(), 0.0, frame.cx.toDouble())
            put(1, 0, 0.0, frame.fy.toDouble(), frame.cy.toDouble())
            put(2, 0, 0.0, 0.0, 1.0)
        }
        val distCoeffs = MatOfDouble(0.0, 0.0, 0.0, 0.0)
        val rvec = Mat()
        val tvec = Mat()
        val rotMat = Mat()

        return try {
            val ok = Calib3d.solvePnP(
                objPts,
                imgPts,
                cameraMatrix,
                distCoeffs,
                rvec,
                tvec,
                false,
                Calib3d.SOLVEPNP_ITERATIVE
            )
            if (!ok) return null
            val tx = tvec.get(0, 0)[0].toFloat()
            val ty = tvec.get(1, 0)[0].toFloat()
            val tz = tvec.get(2, 0)[0].toFloat()
            val dist = sqrt(tx * tx + ty * ty + tz * tz)
            if (!dist.isFinite() || dist < 0.15f || dist > 10.0f) return null

            Calib3d.Rodrigues(rvec, rotMat)
            val quat = rotationMatrixToQuat(rotMat)
            SharedPose(Vec3(tx, ty, tz), quat)
        } catch (_: Throwable) {
            null
        } finally {
            objPts.release()
            imgPts.release()
            cameraMatrix.release()
            distCoeffs.release()
            rvec.release()
            tvec.release()
            rotMat.release()
        }
    }

    private fun openCvPoseToArCorePose(cvPose: SharedPose): SharedPose {
        // Flip Y and Z axes: OpenCV (+X, +Y down, +Z fwd) -> ARCore (+X, +Y up, -Z fwd)
        val pos = Vec3(cvPose.position.x, -cvPose.position.y, -cvPose.position.z)
        val q = cvPose.rotation
        val rot = Quat(q.x, -q.y, -q.z, q.w).normalized()
        return SharedPose(pos, rot)
    }

    private fun rotationMatrixToQuat(r: Mat): Quat {
        val m00 = r.get(0, 0)[0]
        val m01 = r.get(0, 1)[0]
        val m02 = r.get(0, 2)[0]
        val m10 = r.get(1, 0)[0]
        val m11 = r.get(1, 1)[0]
        val m12 = r.get(1, 2)[0]
        val m20 = r.get(2, 0)[0]
        val m21 = r.get(2, 1)[0]
        val m22 = r.get(2, 2)[0]

        val trace = m00 + m11 + m22
        val w: Double
        val x: Double
        val y: Double
        val z: Double
        if (trace > 0) {
            val s = 0.5 / sqrt(trace + 1.0)
            w = 0.25 / s
            x = (m21 - m12) * s
            y = (m02 - m20) * s
            z = (m10 - m01) * s
        } else if (m00 > m11 && m00 > m22) {
            val s = 2.0 * sqrt(max(1e-8, 1.0 + m00 - m11 - m22))
            w = (m21 - m12) / s
            x = 0.25 * s
            y = (m01 + m10) / s
            z = (m02 + m20) / s
        } else if (m11 > m22) {
            val s = 2.0 * sqrt(max(1e-8, 1.0 + m11 - m00 - m22))
            w = (m02 - m20) / s
            x = (m01 + m10) / s
            y = 0.25 * s
            z = (m12 + m21) / s
        } else {
            val s = 2.0 * sqrt(max(1e-8, 1.0 + m22 - m00 - m11))
            w = (m10 - m01) / s
            x = (m02 + m20) / s
            y = (m12 + m21) / s
            z = 0.25 * s
        }
        return Quat(x.toFloat(), y.toFloat(), z.toFloat(), w.toFloat()).normalized()
    }

    companion object {
        private const val TAG = "AprilTagOpenCv"
    }
}
