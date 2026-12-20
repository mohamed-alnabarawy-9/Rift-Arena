package com.example.ar

import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.example.data.model.ScannedMarker
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sqrt

data class ArenaScanSnapshot(
    val detectedMarkers: List<ScannedMarker> = emptyList(),
    val arenaWidthMeters: Double = 16.0,
    val arenaDepthMeters: Double = 12.0,
    val sceneStabilityScore: Float = 0f,
    val lowLightWarning: Boolean = false
)

/**
 * Privacy-preserving on-device CameraX frame analyzer for the optional CAMERA_SCAN
 * arena setup mode (works WITHOUT GPS).
 *
 * - Processes ONLY luminance (Y-plane) in memory at low resolution.
 * - ZERO face recognition or biometric extraction.
 * - ZERO image saving or cloud upload — every frame is closed immediately.
 * - Detects prominent vertical silhouette/motion columns so players can review,
 *   adjust, and confirm approximate positions & headings inside the arena frame.
 */
class CameraScanAnalyzer(
    private val headingDegProvider: () -> Float,
    private val onSnapshot: (ArenaScanSnapshot) -> Unit
) : ImageAnalysis.Analyzer {

    private var lastFrameColumns: FloatArray? = null
    private var lastEmitMillis = 0L
    private val columns = 24

    override fun analyze(image: ImageProxy) {
        try {
            val now = System.currentTimeMillis()
            if (now - lastEmitMillis < 260L) return
            lastEmitMillis = now

            val plane = image.planes.firstOrNull() ?: return
            val buffer = plane.buffer
            val rowStride = plane.rowStride
            val pixelStride = plane.pixelStride
            val w = image.width
            val h = image.height
            if (w < 16 || h < 16) return

            val colMean = FloatArray(columns)
            val colContrast = FloatArray(columns)
            var totalLuma = 0.0
            var totalSamples = 0

            val yStart = (h * 0.22f).toInt()
            val yEnd = (h * 0.88f).toInt()
            val yStep = ((yEnd - yStart) / 28).coerceAtLeast(1)

            for (c in 0 until columns) {
                val xStart = (w * c) / columns
                val xEnd = ((w * (c + 1)) / columns).coerceAtLeast(xStart + 1)
                val xStep = ((xEnd - xStart) / 4).coerceAtLeast(1)
                var sum = 0f
                var prev = -1f
                var edgeSum = 0f
                var count = 0

                var y = yStart
                while (y < yEnd) {
                    val rowOffset = y * rowStride
                    var x = xStart
                    while (x < xEnd) {
                        val idx = rowOffset + x * pixelStride
                        if (idx >= 0 && idx < buffer.limit()) {
                            val luma = (buffer.get(idx).toInt() and 0xFF).toFloat()
                            sum += luma
                            if (prev >= 0f) edgeSum += abs(luma - prev)
                            prev = luma
                            totalLuma += luma
                            totalSamples++
                            count++
                        }
                        x += xStep
                    }
                    y += yStep
                }
                if (count > 0) {
                    colMean[c] = sum / count
                    colContrast[c] = edgeSum / count
                }
            }

            val avgLuma = if (totalSamples > 0) totalLuma / totalSamples else 128.0
            val lowLight = avgLuma < 45.0

            val prevCols = lastFrameColumns
            val activity = FloatArray(columns)
            var stabilityDiff = 0f
            for (c in 0 until columns) {
                val motion = if (prevCols != null) abs(colMean[c] - prevCols[c]) else 0f
                activity[c] = (colContrast[c] * 0.72f) + (motion * 1.15f)
                stabilityDiff += motion
            }
            lastFrameColumns = colMean

            val meanAct = activity.average().toFloat().coerceAtLeast(1f)
            val stdAct = sqrt(activity.map { (it - meanAct) * (it - meanAct) }.average().toFloat())
            val threshold = meanAct + (stdAct * 0.85f).coerceAtLeast(5f)

            // Peak-pick up to 4 candidate silhouette columns separated cleanly horizontally
            val peaks = mutableListOf<Pair<Int, Float>>()
            for (c in 1 until columns - 1) {
                if (activity[c] >= threshold &&
                    activity[c] >= activity[c - 1] &&
                    activity[c] >= activity[c + 1]
                ) {
                    peaks.add(c to activity[c])
                }
            }
            peaks.sortByDescending { it.second }

            val chosen = mutableListOf<Pair<Int, Float>>()
            for (p in peaks) {
                if (chosen.size >= 4) break
                if (chosen.none { abs(it.first - p.first) < 4 }) {
                    chosen.add(p)
                }
            }

            val headingDeg = headingDegProvider().toDouble()
            val widthMeters = 16.0
            val depthMeters = 12.0
            val markers = chosen.sortedBy { it.first }.mapIndexed { idx, (col, score) ->
                val normX = (col + 0.5f) / columns.toFloat()
                val relX = (normX - 0.5) * widthMeters
                // Approximate depth from edge prominence (stronger edges usually closer)
                val closeness = ((score / (threshold * 2.2f)).coerceIn(0.25f, 0.92f))
                val relZ = (1.0 - closeness) * depthMeters + 2.0
                val dist = hypot(relX, relZ)
                val bearing = (headingDeg + Math.toDegrees(atan2(relX, dist))).let {
                    ((it % 360.0) + 360.0) % 360.0
                }
                ScannedMarker(
                    id = "scan_$idx",
                    label = "موقع ${idx + 1}",
                    normX = normX,
                    normY = 0.56f,
                    relX = relX,
                    relZ = relZ,
                    headingDeg = bearing,
                    confidence = ((score - meanAct) / (stdAct * 2f + 1f)).coerceIn(0.25f, 0.95f),
                    source = "SCAN"
                )
            }

            val stabilityScore = (1f - (stabilityDiff / (columns * 24f))).coerceIn(0f, 1f)
            onSnapshot(
                ArenaScanSnapshot(
                    detectedMarkers = markers,
                    arenaWidthMeters = widthMeters,
                    arenaDepthMeters = depthMeters,
                    sceneStabilityScore = stabilityScore,
                    lowLightWarning = lowLight
                )
            )
        } finally {
            image.close()
        }
    }
}
