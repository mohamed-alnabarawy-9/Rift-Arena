package com.example.ar

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Rect
import android.graphics.YuvImage
import android.media.Image
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.util.Log
import android.view.Surface
import android.view.WindowManager
import com.google.ar.core.Anchor
import com.google.ar.core.Anchor.CloudAnchorState
import com.google.ar.core.Config
import com.google.ar.core.Frame
import com.google.ar.core.Plane
import com.google.ar.core.Pose
import com.google.ar.core.Session
import com.google.ar.core.TrackingFailureReason
import com.google.ar.core.TrackingState
import com.google.ar.core.exceptions.CameraNotAvailableException
import com.google.ar.core.exceptions.NotYetAvailableException
import com.google.ar.core.exceptions.UnavailableApkTooOldException
import com.google.ar.core.exceptions.UnavailableArcoreNotInstalledException
import com.google.ar.core.exceptions.UnavailableDeviceNotCompatibleException
import com.google.ar.core.exceptions.UnavailableSdkTooOldException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.ByteArrayOutputStream
import java.nio.ByteOrder
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

data class CameraAnalysisFrame(
    val grayBytes: ByteArray,
    val width: Int,
    val height: Int,
    val fx: Float,
    val fy: Float,
    val cx: Float,
    val cy: Float,
    val cameraPoseWorld: SharedPose,
    val bitmapForPose: Bitmap?,
    val timestampMs: Long
)

/**
 * Single camera owner backed by a real ARCore [Session] + [GLSurfaceView].
 *
 * Responsibilities:
 * - 6-DoF Motion Tracking with jump guard & tracking-loss reporting
 * - Plane detection (`HORIZONTAL_AND_VERTICAL`)
 * - Real ARCore Depth API extraction via `frame.acquireDepthImage16Bits()` (closed in `finally`)
 * - Cloud Anchors modern async API (`hostCloudAnchorAsync` / `resolveCloudAnchorAsync`)
 * - AprilTag + OpenCV shared-origin fallback registration
 * - Throttled YUV camera frame dispatch off the GL thread for Multi-Person Pose & AprilTag detection
 */
class ArCoreSessionController(
    private val context: Context,
    private val onAnalysisFrame: ((CameraAnalysisFrame) -> Unit)? = null
) : GLSurfaceView.Renderer {

    private val backgroundRenderer = ArCameraBackgroundRenderer()
    private val jumpGuard = TrackingJumpGuard()
    private val analysisExecutor = Executors.newSingleThreadExecutor()
    private val analysisBusy = AtomicBoolean(false)

    @Volatile
    private var session: Session? = null

    @Volatile
    private var activeAnchor: Anchor? = null

    @Volatile
    private var spatialTransform: SpatialFrameTransform = SpatialFrameTransform.UNCALIBRATED

    @Volatile
    private var pendingHostRequest = false

    @Volatile
    private var pendingResolveId: String? = null

    @Volatile
    private var lastViewportW = 1280

    @Volatile
    private var lastViewportH = 720

    @Volatile
    private var lastDisplayRotation = Surface.ROTATION_90

    @Volatile
    private var depthSupported = false

    @Volatile
    private var lastAnalysisDispatchMs = 0L

    @Volatile
    private var lastDepthReadMs = 0L

    @Volatile
    private var lastSnapshotEmitMs = 0L

    @Volatile
    private var frameCounter = 0

    @Volatile
    private var fpsWindowStartMs = System.currentTimeMillis()

    @Volatile
    private var measuredFps = 0f

    @Volatile
    private var latestDepthGrid: DepthGridSnapshot? = null

    @Volatile
    private var onCloudAnchorHostedCallback: ((String) -> Unit)? = null

    private val _state = MutableStateFlow(SharedArSnapshot())
    val state: StateFlow<SharedArSnapshot> = _state.asStateFlow()

    fun attachSurfaceView(surfaceView: GLSurfaceView) {
        surfaceView.preserveEGLContextOnPause = true
        surfaceView.setEGLContextClientVersion(2)
        surfaceView.setEGLConfigChooser(8, 8, 8, 8, 16, 0)
        surfaceView.setRenderer(this)
        surfaceView.renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
    }

    fun resume(activity: Activity?): Boolean {
        val currentSession = session
        if (currentSession == null) {
            try {
                if (activity != null) {
                    val installStatus = ArCoreHelper.requestInstallOrUpdate(activity)
                    if (!installStatus) {
                        val avail = ArCoreHelper.checkAvailability(context)
                        if (!avail.supported) {
                            updateState {
                                it.copy(
                                    arCoreActive = false,
                                    trackingHealth = ArTrackingHealth.UNSUPPORTED,
                                    lastErrorAr = avail.messageAr
                                )
                            }
                            return false
                        }
                    }
                }
                val newSession = Session(context)
                depthSupported = newSession.isDepthModeSupported(Config.DepthMode.AUTOMATIC)
                val config = Config(newSession).apply {
                    updateMode = Config.UpdateMode.LATEST_CAMERA_IMAGE
                    focusMode = Config.FocusMode.AUTO
                    planeFindingMode = Config.PlaneFindingMode.HORIZONTAL_AND_VERTICAL
                    cloudAnchorMode = Config.CloudAnchorMode.ENABLED
                    depthMode = if (depthSupported) {
                        Config.DepthMode.AUTOMATIC
                    } else {
                        Config.DepthMode.DISABLED
                    }
                }
                newSession.configure(config)
                session = newSession
                Log.i(TAG, "ARCore Session created & configured. depthSupported=$depthSupported")
            } catch (e: UnavailableArcoreNotInstalledException) {
                return failUnsupported("خدمات Google Play لـ AR غير مثبّتة على هذا الهاتف.")
            } catch (e: UnavailableApkTooOldException) {
                return failUnsupported("يرجى تحديث خدمات Google Play لـ AR لتفعيل التتبع المكاني.")
            } catch (e: UnavailableSdkTooOldException) {
                return failUnsupported("إصدار النظام أقدم من المطلوب لـ ARCore.")
            } catch (e: UnavailableDeviceNotCompatibleException) {
                return failUnsupported("هذا الهاتف غير متوافق مع ARCore — تم تفعيل الوضع التوافقي.")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to initialize ARCore Session", e)
                return failUnsupported("تعذر تشغيل ARCore: ${e.localizedMessage ?: "خطأ غير معروف"}")
            }
        }

        return try {
            session?.resume()
            val rot = getCurrentDisplayRotation()
            lastDisplayRotation = rot
            session?.setDisplayGeometry(rot, lastViewportW, lastViewportH)
            updateState {
                it.copy(
                    arCoreActive = true,
                    depthSupported = depthSupported,
                    lastErrorAr = null
                )
            }
            true
        } catch (e: CameraNotAvailableException) {
            Log.e(TAG, "ARCore camera not available", e)
            updateState {
                it.copy(
                    arCoreActive = false,
                    trackingHealth = ArTrackingHealth.PAUSED,
                    lastErrorAr = "الكاميرا قيد الاستخدام من تطبيق آخر — أغلق التطبيقات الأخرى وأعد المحاولة."
                )
            }
            false
        } catch (e: Exception) {
            Log.e(TAG, "Error resuming ARCore session", e)
            updateState {
                it.copy(
                    arCoreActive = false,
                    lastErrorAr = "تعذر استئناف جلسة ARCore: ${e.localizedMessage}"
                )
            }
            false
        }
    }

    fun pause() {
        try {
            session?.pause()
        } catch (e: Exception) {
            Log.w(TAG, "ARCore pause warning: ${e.message}")
        }
    }

    fun destroy() {
        try {
            activeAnchor?.detach()
            activeAnchor = null
            session?.close()
            session = null
        } catch (e: Exception) {
            Log.w(TAG, "ARCore close warning: ${e.message}")
        }
        analysisExecutor.shutdownNow()
    }

    fun requestHostCloudAnchor(onHosted: (String) -> Unit) {
        onCloudAnchorHostedCallback = onHosted
        pendingHostRequest = true
        updateState {
            it.copy(
                cloudAnchorState = CloudAnchorSyncState.HOSTING,
                cloudAnchorMessageAr = "جاري إنشاء نقطة الارتكاز المشتركة — ثبّت الهاتف موجّهًا نحو تفاصيل الغرفة..."
            )
        }
    }

    fun requestResolveCloudAnchor(cloudAnchorId: String) {
        val cleanId = cloudAnchorId.trim()
        if (cleanId.isEmpty()) return
        if (_state.value.cloudAnchorId == cleanId && _state.value.cloudAnchorState == CloudAnchorSyncState.RESOLVED) {
            return
        }
        pendingResolveId = cleanId
        updateState {
            it.copy(
                cloudAnchorId = cleanId,
                cloudAnchorState = CloudAnchorSyncState.RESOLVING,
                cloudAnchorMessageAr = "جاري مزامنة نقطة الارتكاز ($cleanId)..."
            )
        }
    }

    fun applyAprilTagSharedOrigin(
        tagId: Int,
        originInWorld: SharedPose,
        stableFrames: Int
    ) {
        spatialTransform = SpatialFrameTransform(
            originInWorld = originInWorld,
            method = SharedCalibrationMethod.APRILTAG_OPENCV
        )
        jumpGuard.reset()
        updateState {
            it.copy(
                sharedOriginReady = true,
                calibrationMethod = SharedCalibrationMethod.APRILTAG_OPENCV,
                aprilTagDetectedId = tagId,
                aprilTagFramesStable = stableFrames,
                aprilTagStatusAr = "تم تثبيت المرجع المشترك عبر AprilTag #$tagId بنجاح ($stableFrames إطارات مستقرة)"
            )
        }
    }

    fun updateAprilTagStatus(detectedId: Int?, stableFrames: Int, messageAr: String) {
        updateState {
            it.copy(
                aprilTagDetectedId = detectedId,
                aprilTagFramesStable = stableFrames,
                aprilTagStatusAr = messageAr
            )
        }
    }

    fun resetCalibration() {
        activeAnchor?.detach()
        activeAnchor = null
        spatialTransform = SpatialFrameTransform.UNCALIBRATED
        pendingHostRequest = false
        pendingResolveId = null
        jumpGuard.reset()
        updateState {
            it.copy(
                sharedOriginReady = false,
                calibrationMethod = SharedCalibrationMethod.NONE,
                cloudAnchorId = "",
                cloudAnchorState = CloudAnchorSyncState.IDLE,
                cloudAnchorMessageAr = "",
                aprilTagDetectedId = null,
                aprilTagFramesStable = 0
            )
        }
    }

    fun currentSpatialTransform(): SpatialFrameTransform = spatialTransform

    private fun failUnsupported(messageAr: String): Boolean {
        updateState {
            it.copy(
                arCoreActive = false,
                trackingHealth = ArTrackingHealth.UNSUPPORTED,
                depthSupported = false,
                depthActive = false,
                lastErrorAr = messageAr
            )
        }
        return false
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glClearColor(0.03f, 0.05f, 0.04f, 1.0f)
        backgroundRenderer.createOnGlThread()
        session?.setCameraTextureName(backgroundRenderer.getTextureId())
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        lastViewportW = width.coerceAtLeast(1)
        lastViewportH = height.coerceAtLeast(1)
        GLES20.glViewport(0, 0, lastViewportW, lastViewportH)
        lastDisplayRotation = getCurrentDisplayRotation()
        session?.setDisplayGeometry(lastDisplayRotation, lastViewportW, lastViewportH)
    }

    override fun onDrawFrame(gl: GL10?) {
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        val activeSession = session ?: return

        try {
            if (backgroundRenderer.getTextureId() != -1) {
                activeSession.setCameraTextureName(backgroundRenderer.getTextureId())
            }
            val currentRot = getCurrentDisplayRotation()
            if (currentRot != lastDisplayRotation) {
                lastDisplayRotation = currentRot
                activeSession.setDisplayGeometry(currentRot, lastViewportW, lastViewportH)
            }

            val frame = activeSession.update()
            backgroundRenderer.draw(frame)

            val nowMs = System.currentTimeMillis()
            frameCounter += 1
            val elapsed = nowMs - fpsWindowStartMs
            if (elapsed >= 800L) {
                measuredFps = frameCounter * 1000f / elapsed.coerceAtLeast(1L)
                frameCounter = 0
                fpsWindowStartMs = nowMs
            }

            val camera = frame.camera
            val trackingHealth = when (camera.trackingState) {
                TrackingState.TRACKING -> ArTrackingHealth.TRACKING
                TrackingState.PAUSED -> ArTrackingHealth.PAUSED
                TrackingState.STOPPED -> ArTrackingHealth.LIMITED
            }

            val failureReasonAr = if (camera.trackingState != TrackingState.TRACKING) {
                translateTrackingFailure(camera.trackingFailureReason)
            } else {
                ""
            }

            val poseWorld = camera.pose.toSharedPose()
            var jumpRejected = false
            if (trackingHealth == ArTrackingHealth.TRACKING) {
                val plausible = jumpGuard.evaluate(poseWorld.position, nowMs)
                if (!plausible) {
                    jumpRejected = true
                }
            }

            // Update transform continuously if a Cloud Anchor is actively tracked
            val anchor = activeAnchor
            if (anchor != null && anchor.trackingState == TrackingState.TRACKING &&
                _state.value.calibrationMethod == SharedCalibrationMethod.CLOUD_ANCHOR
            ) {
                spatialTransform = SpatialFrameTransform(
                    originInWorld = anchor.pose.toSharedPose(),
                    method = SharedCalibrationMethod.CLOUD_ANCHOR
                )
            }

            // Process Cloud Anchor host / resolve requests strictly on active tracking
            if (pendingHostRequest && camera.trackingState == TrackingState.TRACKING) {
                pendingHostRequest = false
                performHostCloudAnchor(activeSession, frame)
            }
            val toResolve = pendingResolveId
            if (toResolve != null && camera.trackingState == TrackingState.TRACKING) {
                pendingResolveId = null
                performResolveCloudAnchor(activeSession, toResolve)
            }

            // Read real ARCore Depth image (DEPTH16) throttled (~120ms); purge immediately if tracking lost or stale
            if (trackingHealth != ArTrackingHealth.TRACKING) {
                latestDepthGrid = null
            } else {
                val existingDepth = latestDepthGrid
                if (existingDepth != null && (nowMs - existingDepth.timestampMs) > 400L) {
                    latestDepthGrid = null
                }
                if (depthSupported && nowMs - lastDepthReadMs >= 120L) {
                    lastDepthReadMs = nowMs
                    readRealDepthImage(frame, nowMs)
                }
            }

            // Dispatch throttled camera image off GL thread for AprilTag + Multi-Person Pose (~110ms for <350ms TTL)
            if (onAnalysisFrame != null && nowMs - lastAnalysisDispatchMs >= 110L && analysisBusy.compareAndSet(false, true)) {
                lastAnalysisDispatchMs = nowMs
                dispatchCameraAnalysisFrame(frame, poseWorld, nowMs)
            }

            // Emit HUD state snapshot (~100ms)
            if (nowMs - lastSnapshotEmitMs >= 100L) {
                lastSnapshotEmitMs = nowMs
                val allPlanes = activeSession.getAllTrackables(Plane::class.java)
                var hCount = 0
                var vCount = 0
                for (plane in allPlanes) {
                    if (plane.trackingState == TrackingState.TRACKING && plane.subsumedBy == null) {
                        if (plane.type == Plane.Type.VERTICAL) vCount++ else hCount++
                    }
                }
                val depthSnap = latestDepthGrid?.takeIf { (nowMs - it.timestampMs) <= 400L }
                val centerDepth = depthSnap?.sampleDepthMeters(0.5f, 0.5f)
                val sharedPose = if (_state.value.sharedOriginReady) {
                    spatialTransform.worldToShared(poseWorld)
                } else {
                    poseWorld
                }

                updateState {
                    it.copy(
                        arCoreActive = true,
                        trackingHealth = trackingHealth,
                        trackingFailureReasonAr = failureReasonAr,
                        trackingJumpRejected = jumpRejected,
                        horizontalPlanesCount = hCount,
                        verticalPlanesCount = vCount,
                        fps = measuredFps,
                        depthSupported = depthSupported,
                        depthActive = depthSnap != null && depthSnap.validCoverageRatio >= 0.12f,
                        depthCoverageRatio = depthSnap?.validCoverageRatio ?: 0f,
                        centerDepthMeters = centerDepth,
                        latestDepthGrid = depthSnap,
                        cameraPoseWorld = poseWorld,
                        cameraPoseShared = sharedPose
                    )
                }
            }
        } catch (e: CameraNotAvailableException) {
            Log.e(TAG, "Camera unavailable in onDrawFrame", e)
            updateState {
                it.copy(
                    trackingHealth = ArTrackingHealth.PAUSED,
                    lastErrorAr = "تم فقدان الوصول للكاميرا مؤقتًا."
                )
            }
        } catch (e: Throwable) {
            Log.w(TAG, "ARCore frame tick warning: ${e.message}")
        }
    }

    private fun readRealDepthImage(frame: Frame, nowMs: Long) {
        var depthImage: Image? = null
        try {
            depthImage = frame.acquireDepthImage16Bits()
            val plane = depthImage.planes[0]
            val srcWidth = depthImage.width
            val srcHeight = depthImage.height
            val rowStride = plane.rowStride
            val pixelStride = plane.pixelStride
            val buf = plane.buffer.order(ByteOrder.LITTLE_ENDIAN)

            // Downsample to compact ~64x48 grid for fast, allocation-light occlusion sampling
            val step = maxOf(1, srcWidth / 64)
            val gridW = maxOf(1, srcWidth / step)
            val gridH = maxOf(1, srcHeight / step)
            val out = ShortArray(gridW * gridH)
            var validCount = 0

            for (gy in 0 until gridH) {
                val sy = (gy * step).coerceAtMost(srcHeight - 1)
                for (gx in 0 until gridW) {
                    val sx = (gx * step).coerceAtMost(srcWidth - 1)
                    val offset = sy * rowStride + sx * pixelStride
                    if (offset + 1 < buf.limit()) {
                        val value = buf.getShort(offset)
                        out[gy * gridW + gx] = value
                        val mm = (value.toInt() and 0xFFFF) and 0x1FFF
                        if (mm in 150..20_000) {
                            validCount += 1
                        }
                    }
                }
            }
            val coverage = validCount.toFloat() / out.size.coerceAtLeast(1)
            latestDepthGrid = DepthGridSnapshot(
                width = gridW,
                height = gridH,
                depthMm = out,
                validCoverageRatio = coverage,
                timestampMs = nowMs,
                isRealDepthApi = true
            )
        } catch (_: NotYetAvailableException) {
            // Normal during initial camera motion frames before Depth map converges
        } catch (e: Exception) {
            Log.w(TAG, "acquireDepthImage16Bits warning: ${e.message}")
        } finally {
            depthImage?.close()
        }
    }

    private fun dispatchCameraAnalysisFrame(frame: Frame, poseWorld: SharedPose, nowMs: Long) {
        var image: Image? = null
        try {
            image = frame.acquireCameraImage()
            if (image.format != ImageFormat.YUV_420_888) {
                analysisBusy.set(false)
                return
            }
            val w = image.width
            val h = image.height
            val intrinsics = frame.camera.imageIntrinsics
            val focal = intrinsics.focalLength
            val principal = intrinsics.principalPoint

            // Copy Y plane cleanly before closing Image (zero retention of native Image)
            val yPlane = image.planes[0]
            val gray = ByteArray(w * h)
            val yBuf = yPlane.buffer
            val yRowStride = yPlane.rowStride
            val yPixelStride = yPlane.pixelStride
            if (yPixelStride == 1 && yRowStride == w) {
                yBuf.get(gray, 0, w * h)
            } else {
                val rowTemp = ByteArray(yRowStride)
                for (r in 0 until h) {
                    yBuf.position(r * yRowStride)
                    val toRead = minOf(yRowStride, yBuf.remaining())
                    yBuf.get(rowTemp, 0, toRead)
                    if (yPixelStride == 1) {
                        System.arraycopy(rowTemp, 0, gray, r * w, w)
                    } else {
                        for (c in 0 until w) {
                            gray[r * w + c] = rowTemp[c * yPixelStride]
                        }
                    }
                }
            }

            // Build a lightweight NV21 byte array for Bitmap decoding (downsampled for Pose Landmarker)
            val nv21 = yuv420ToNv21(image)
            analysisExecutor.execute {
                try {
                    val bitmap = decodeDownsampledBitmap(nv21, w, h, targetMaxWidth = 512)
                    onAnalysisFrame?.invoke(
                        CameraAnalysisFrame(
                            grayBytes = gray,
                            width = w,
                            height = h,
                            fx = focal[0],
                            fy = focal[1],
                            cx = principal[0],
                            cy = principal[1],
                            cameraPoseWorld = poseWorld,
                            bitmapForPose = bitmap,
                            timestampMs = nowMs
                        )
                    )
                } catch (e: Exception) {
                    Log.w(TAG, "Analysis frame dispatch error: ${e.message}")
                } finally {
                    analysisBusy.set(false)
                }
            }
        } catch (_: NotYetAvailableException) {
            analysisBusy.set(false)
        } catch (e: Exception) {
            Log.w(TAG, "acquireCameraImage warning: ${e.message}")
            analysisBusy.set(false)
        } finally {
            image?.close()
        }
    }

    private fun performHostCloudAnchor(activeSession: Session, frame: Frame) {
        try {
            // Prefer hit-testing a detected plane at screen center; fallback to 1.8m ahead of camera
            val hit = frame.hitTest(lastViewportW * 0.5f, lastViewportH * 0.55f)
                .firstOrNull { (it.trackable as? Plane)?.isPoseInPolygon(it.hitPose) == true }
            val anchorPose = hit?.hitPose ?: frame.camera.pose.compose(Pose.makeTranslation(0f, -0.35f, -1.8f))
            activeAnchor?.detach()
            val localAnchor = activeSession.createAnchor(anchorPose)
            activeAnchor = localAnchor

            activeSession.hostCloudAnchorAsync(localAnchor, 1) { cloudAnchorId, state ->
                Log.i(TAG, "hostCloudAnchorAsync result: state=$state id=$cloudAnchorId")
                if (state == CloudAnchorState.SUCCESS && !cloudAnchorId.isNullOrBlank()) {
                    spatialTransform = SpatialFrameTransform(
                        originInWorld = localAnchor.pose.toSharedPose(),
                        method = SharedCalibrationMethod.CLOUD_ANCHOR
                    )
                    jumpGuard.reset()
                    updateState {
                        it.copy(
                            cloudAnchorId = cloudAnchorId,
                            cloudAnchorState = CloudAnchorSyncState.HOSTED,
                            sharedOriginReady = true,
                            calibrationMethod = SharedCalibrationMethod.CLOUD_ANCHOR,
                            cloudAnchorMessageAr = "تم إنشاء نقطة الارتكاز المشتركة ($cloudAnchorId) بنجاح!"
                        )
                    }
                    onCloudAnchorHostedCallback?.invoke(cloudAnchorId)
                } else {
                    updateState {
                        it.copy(
                            cloudAnchorState = CloudAnchorSyncState.FAILED,
                            cloudAnchorMessageAr = translateCloudAnchorError(state)
                        )
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "hostCloudAnchorAsync failed", e)
            updateState {
                it.copy(
                    cloudAnchorState = CloudAnchorSyncState.FAILED,
                    cloudAnchorMessageAr = "فشل رفع نقطة الارتكاز: ${e.localizedMessage ?: "تحقق من إعداد ARCore API في Google Cloud"} — يمكنك استخدام AprilTag الاحتياطي."
                )
            }
        }
    }

    private fun performResolveCloudAnchor(activeSession: Session, cloudAnchorId: String) {
        try {
            activeSession.resolveCloudAnchorAsync(cloudAnchorId) { resolvedAnchor, state ->
                Log.i(TAG, "resolveCloudAnchorAsync result: state=$state id=$cloudAnchorId")
                if (state == CloudAnchorState.SUCCESS && resolvedAnchor != null) {
                    activeAnchor?.detach()
                    activeAnchor = resolvedAnchor
                    spatialTransform = SpatialFrameTransform(
                        originInWorld = resolvedAnchor.pose.toSharedPose(),
                        method = SharedCalibrationMethod.CLOUD_ANCHOR
                    )
                    jumpGuard.reset()
                    updateState {
                        it.copy(
                            cloudAnchorId = cloudAnchorId,
                            cloudAnchorState = CloudAnchorSyncState.RESOLVED,
                            sharedOriginReady = true,
                            calibrationMethod = SharedCalibrationMethod.CLOUD_ANCHOR,
                            cloudAnchorMessageAr = "تمت مزامنة الإحداثيات مع الغرفة بنجاح!"
                        )
                    }
                } else {
                    updateState {
                        it.copy(
                            cloudAnchorState = CloudAnchorSyncState.FAILED,
                            cloudAnchorMessageAr = translateCloudAnchorError(state)
                        )
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "resolveCloudAnchorAsync failed", e)
            updateState {
                it.copy(
                    cloudAnchorState = CloudAnchorSyncState.FAILED,
                    cloudAnchorMessageAr = "تعذرت مزامنة نقطة الارتكاز: ${e.localizedMessage} — يمكنك استخدام AprilTag الاحتياطي."
                )
            }
        }
    }

    private fun translateTrackingFailure(reason: TrackingFailureReason): String = when (reason) {
        TrackingFailureReason.INSUFFICIENT_LIGHT -> "الإضاءة منخفضة — حسّن إضاءة الغرفة لاستعادة التتبع."
        TrackingFailureReason.EXCESSIVE_MOTION -> "حركة الهاتف سريعة جدًا — أبطئ الحركة قليلًا."
        TrackingFailureReason.INSUFFICIENT_FEATURES -> "وجّه الكاميرا نحو أسطح ذات تفاصيل واضحة (تجنب الجدار الأملس)."
        TrackingFailureReason.CAMERA_UNAVAILABLE -> "الكاميرا غير متاحة حاليًا."
        TrackingFailureReason.BAD_STATE -> "حالة التتبع غير مستقرة — جاري إعادة المحاولة."
        else -> ""
    }

    private fun translateCloudAnchorError(state: CloudAnchorState): String = when (state) {
        CloudAnchorState.ERROR_NOT_AUTHORIZED ->
            "Cloud Anchors غير مصرح به: يرجى تفعيل ARCore API وإضافة مفتاح AR_CORE_API_KEY أو OAuth SHA-1 في Google Cloud. يمكنك المتابعة الآن عبر علامة AprilTag."
        CloudAnchorState.ERROR_RESOURCE_EXHAUSTED ->
            "تم تجاوز حصة Cloud Anchors مؤقتًا — استخدم AprilTag الاحتياطي أو أعد المحاولة لاحقًا."
        CloudAnchorState.ERROR_HOSTING_DATASET_PROCESSING_FAILED ->
            "تعذرت معالجة ملامح الغرفة — امسح المكان بإضاءة أوضح وأعد المحاولة أو استخدم AprilTag."
        CloudAnchorState.ERROR_RESOLVING_LOCALIZATION_NO_MATCH ->
            "لم تتطابق الزاوية الحالية مع نقطة المضيف — قف قرب نفس المنطقة وحاول مجددًا أو استخدم AprilTag."
        CloudAnchorState.ERROR_RESOLVING_SDK_VERSION_TOO_OLD ->
            "إصدار ARCore قديم — يرجى تحديث خدمات Google Play لـ AR."
        CloudAnchorState.ERROR_INTERNAL ->
            "خطأ داخلي في خدمة Cloud Anchors — أعد المحاولة أو استخدم AprilTag الاحتياطي."
        else ->
            "فشلت المزامنة ($state) — استخدم AprilTag الاحتياطي أو أعد المحاولة."
    }

    private fun getCurrentDisplayRotation(): Int {
        return try {
            val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
            @Suppress("DEPRECATION")
            wm?.defaultDisplay?.rotation ?: Surface.ROTATION_90
        } catch (_: Exception) {
            Surface.ROTATION_90
        }
    }

    private fun Pose.toSharedPose(): SharedPose = SharedPose(
        position = Vec3(tx(), ty(), tz()),
        rotation = Quat(qx(), qy(), qz(), qw()).normalized()
    )

    private fun yuv420ToNv21(image: Image): ByteArray {
        val width = image.width
        val height = image.height
        val ySize = width * height
        val uvSize = width * height / 2
        val nv21 = ByteArray(ySize + uvSize)

        val yBuffer = image.planes[0].buffer
        val uBuffer = image.planes[1].buffer
        val vBuffer = image.planes[2].buffer

        val yRowStride = image.planes[0].rowStride
        var pos = 0
        if (yRowStride == width) {
            yBuffer.get(nv21, 0, ySize)
            pos = ySize
        } else {
            val row = ByteArray(yRowStride)
            for (r in 0 until height) {
                yBuffer.position(r * yRowStride)
                val avail = minOf(yRowStride, yBuffer.remaining())
                yBuffer.get(row, 0, avail)
                System.arraycopy(row, 0, nv21, pos, width)
                pos += width
            }
        }

        val chromaRowStride = image.planes[1].rowStride
        val chromaPixelStride = image.planes[1].pixelStride
        val uRow = ByteArray(chromaRowStride)
        val vRow = ByteArray(chromaRowStride)
        val halfH = height / 2
        val halfW = width / 2
        for (r in 0 until halfH) {
            val uOff = r * chromaRowStride
            val vOff = r * image.planes[2].rowStride
            val uLen = minOf(chromaRowStride, uBuffer.limit() - uOff).coerceAtLeast(0)
            val vLen = minOf(chromaRowStride, vBuffer.limit() - vOff).coerceAtLeast(0)
            if (uLen > 0) {
                uBuffer.position(uOff)
                uBuffer.get(uRow, 0, uLen)
            }
            if (vLen > 0) {
                vBuffer.position(vOff)
                vBuffer.get(vRow, 0, vLen)
            }
            for (c in 0 until halfW) {
                val idx = c * chromaPixelStride
                if (pos + 1 < nv21.size) {
                    nv21[pos++] = if (idx < vLen) vRow[idx] else 128.toByte()
                    nv21[pos++] = if (idx < uLen) uRow[idx] else 128.toByte()
                }
            }
        }
        return nv21
    }

    private fun decodeDownsampledBitmap(nv21: ByteArray, width: Int, height: Int, targetMaxWidth: Int): Bitmap? {
        return try {
            val out = ByteArrayOutputStream()
            val yuv = YuvImage(nv21, ImageFormat.NV21, width, height, null)
            yuv.compressToJpeg(Rect(0, 0, width, height), 72, out)
            val jpeg = out.toByteArray()
            val sampleSize = when {
                width >= targetMaxWidth * 3 -> 4
                width >= targetMaxWidth * 2 -> 2
                else -> 1
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, opts)
        } catch (_: Exception) {
            null
        }
    }

    private inline fun updateState(transform: (SharedArSnapshot) -> SharedArSnapshot) {
        _state.value = transform(_state.value)
    }

    companion object {
        private const val TAG = "ArCoreSessionCtrl"
    }
}
