package com.example.ui.match

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.opengl.GLSurfaceView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import com.example.ar.AprilTagCodec
import com.example.ar.AprilTagOpenCvDetector
import com.example.ar.ArCoreSessionController
import com.example.ar.ArTrackingHealth
import com.example.ar.CloudAnchorSyncState
import com.example.ar.MultiPersonPoseTracker
import com.example.ar.SharedCalibrationMethod
import com.example.data.model.GameRoom
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.DangerRed
import com.example.ui.theme.HealthGreen
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.TacticalGold

@Composable
fun SharedArCalibrationScreen(
    room: GameRoom,
    isHost: Boolean,
    onConfirmCalibration: (
        calibrationMethod: String,
        cloudAnchorId: String,
        cloudAnchorState: String,
        aprilTagId: Long,
        depthSupported: Boolean,
        sharedOriginReady: Boolean
    ) -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val activity = context as? Activity

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    var scanAprilTagMode by remember { mutableStateOf(false) }
    var showPrintableMarkerDialog by remember { mutableStateOf(false) }
    var detectedPeopleCount by remember { mutableIntStateOf(0) }
    var poseTrackerLabel by remember { mutableStateOf("جاري فحص نموذج Multi-Pose...") }

    val aprilTagDetector = remember { AprilTagOpenCvDetector(requiredStableFrames = 4) }
    val poseTracker = remember { MultiPersonPoseTracker(context, maxPoses = 4) }

    val sessionHolder = remember { arrayOfNulls<ArCoreSessionController>(1) }
    val controller = remember {
        ArCoreSessionController(context) { frame ->
            val ctrl = sessionHolder[0] ?: return@ArCoreSessionController
            if (scanAprilTagMode) {
                val feedback = aprilTagDetector.detect(frame)
                val det = feedback.detection
                if (det != null && det.locked) {
                    ctrl.applyAprilTagSharedOrigin(
                        tagId = det.tagId,
                        originInWorld = det.poseInWorld,
                        stableFrames = det.stableFrames
                    )
                    scanAprilTagMode = false
                } else {
                    ctrl.updateAprilTagStatus(
                        detectedId = det?.tagId,
                        stableFrames = det?.stableFrames ?: 0,
                        messageAr = feedback.statusMessageAr
                    )
                }
            }
            val bmp = frame.bitmapForPose
            if (bmp != null) {
                try {
                    val people = poseTracker.detectPeople(bmp, frame.timestampMs)
                    detectedPeopleCount = people.size
                    poseTrackerLabel = poseTracker.statusLabelAr
                } finally {
                    bmp.recycle()
                }
            }
        }.also { sessionHolder[0] = it }
    }

    // Keep unused references cleanly avoided by removing extra controllers below — actually clean right now:
    val arState by controller.state.collectAsState()
    var glSurfaceRef by remember { mutableStateOf<GLSurfaceView?>(null) }

    LaunchedEffect(hasCameraPermission) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        } else {
            controller.resume(activity)
            glSurfaceRef?.onResume()
        }
    }

    // Auto-resolve Cloud Anchor on joiner if host already published one
    LaunchedEffect(room.cloudAnchorId, arState.trackingHealth) {
        if (!isHost && room.cloudAnchorId.isNotBlank() &&
            arState.trackingHealth == ArTrackingHealth.TRACKING &&
            arState.cloudAnchorState == CloudAnchorSyncState.IDLE
        ) {
            controller.requestResolveCloudAnchor(room.cloudAnchorId)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            glSurfaceRef?.onPause()
            controller.pause()
            controller.destroy()
            poseTracker.close()
        }
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianBlack)
        ) {
            if (hasCameraPermission) {
                AndroidView(
                    factory = { ctx ->
                        GLSurfaceView(ctx).also { gl ->
                            controller.attachSurfaceView(gl)
                            glSurfaceRef = gl
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Subtle dark scrim on side panel side for readability
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x55000000))
            )

            // Center AprilTag reticle when scanning marker
            if (scanAprilTagMode) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 110.dp)
                        .size(190.dp)
                        .border(2.5.dp, TacticalGold, RoundedCornerShape(14.dp))
                ) {
                    Text(
                        text = "ضع علامة AprilTag #0 داخل الإطار",
                        color = TacticalGold,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 8.dp)
                            .background(Color(0xAA000000), RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            // Right-side Calibration Checklist Panel (RTL layout -> Start is Right)
            Surface(
                color = Color(0xD80A0F0D),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, TacticalGold.copy(alpha = 0.45f)),
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(12.dp)
                    .fillMaxHeight(0.95f)
                    .fillMaxWidth(0.46f)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = onBack,
                                modifier = Modifier.testTag("calibration_back_button")
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "رجوع",
                                    tint = TacticalGold
                                )
                            }
                            Text(
                                text = "معايرة الساحة المشتركة (AR)",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                        }
                        Surface(
                            color = if (arState.arCoreActive) HealthGreen.copy(alpha = 0.2f) else DangerRed.copy(alpha = 0.2f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "${arState.fps.toInt()} FPS",
                                color = if (arState.arCoreActive) HealthGreen else DangerRed,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    CalibrationStepRow(
                        title = "إذن الكاميرا",
                        detail = if (hasCameraPermission) "ممنوح ونشط" else "مطلوب لتشغيل AR",
                        ok = hasCameraPermission
                    )
                    CalibrationStepRow(
                        title = "ARCore Motion Tracking",
                        detail = arState.trackingFailureReasonAr.ifBlank { arState.trackingHealth.labelAr },
                        ok = arState.trackingHealth == ArTrackingHealth.TRACKING
                    )
                    CalibrationStepRow(
                        title = "مسح أسطح الغرفة",
                        detail = "أفقية: ${arState.horizontalPlanesCount} • عمودية: ${arState.verticalPlanesCount}",
                        ok = arState.totalPlanesCount >= 1
                    )
                    CalibrationStepRow(
                        title = "المرجع المشترك (Cloud Anchor / AprilTag)",
                        detail = when {
                            arState.sharedOriginReady -> arState.spatialOriginStatusAr
                            scanAprilTagMode -> arState.aprilTagStatusAr
                            arState.cloudAnchorMessageAr.isNotBlank() -> arState.cloudAnchorMessageAr
                            else -> "أنشئ Cloud Anchor أو امسح علامة AprilTag"
                        },
                        ok = arState.sharedOriginReady
                    )
                    CalibrationStepRow(
                        title = "ARCore Depth API",
                        detail = when {
                            arState.depthActive -> "نشط • تغطية ${(arState.depthCoverageRatio * 100).toInt()}%"
                            arState.depthSupported -> "مدعوم — حرّك الهاتف قليلًا لبناء خريطة العمق"
                            else -> "غير مدعوم على هذا الجهاز (دقة حجب العوائق محدودة)"
                        },
                        ok = arState.depthActive
                    )
                    CalibrationStepRow(
                        title = "تتبع الأشخاص المتعددين",
                        detail = "$poseTrackerLabel • مرصود الآن: $detectedPeopleCount",
                        ok = poseTracker.isAvailable
                    )

                    Spacer(modifier = Modifier.height(2.dp))

                    // Action Buttons: Cloud Anchor + AprilTag fallback + Show Tag
                    if (isHost) {
                        Button(
                            onClick = {
                                scanAprilTagMode = false
                                controller.requestHostCloudAnchor { hostedId ->
                                    onConfirmCalibration(
                                        SharedCalibrationMethod.CLOUD_ANCHOR.wireValue,
                                        hostedId,
                                        CloudAnchorSyncState.HOSTED.wireValue,
                                        0L,
                                        arState.depthSupported,
                                        true
                                    )
                                }
                            },
                            enabled = arState.canHostAnchor && arState.cloudAnchorState != CloudAnchorSyncState.HOSTING,
                            colors = ButtonDefaults.buttonColors(containerColor = TacticalGold, contentColor = ObsidianBlack),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("host_cloud_anchor_button")
                        ) {
                            if (arState.cloudAnchorState == CloudAnchorSyncState.HOSTING) {
                                CircularProgressIndicator(
                                    color = ObsidianBlack,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("جاري إنشاء Cloud Anchor...", fontWeight = FontWeight.Bold)
                            } else {
                                Icon(Icons.Default.CloudUpload, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("إنشاء نقطة ارتكاز (Cloud Anchor)", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                        }
                    } else if (room.cloudAnchorId.isNotBlank()) {
                        Button(
                            onClick = {
                                scanAprilTagMode = false
                                controller.requestResolveCloudAnchor(room.cloudAnchorId)
                            },
                            enabled = arState.canHostAnchor && arState.cloudAnchorState != CloudAnchorSyncState.RESOLVING,
                            colors = ButtonDefaults.buttonColors(containerColor = TacticalGold, contentColor = ObsidianBlack),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("resolve_cloud_anchor_button")
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("مزامنة Cloud Anchor المضيف", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                aprilTagDetector.resetStability()
                                scanAprilTagMode = !scanAprilTagMode
                            },
                            border = BorderStroke(1.dp, HealthGreen),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = HealthGreen),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("toggle_apriltag_scan_button")
                        ) {
                            Icon(Icons.Default.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (scanAprilTagMode) "إيقاف المسح" else "مسح AprilTag",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        OutlinedButton(
                            onClick = { showPrintableMarkerDialog = true },
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.4f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("show_apriltag_marker_button")
                        ) {
                            Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("عرض العلامة", fontSize = 12.sp)
                        }
                    }

                    if (arState.sharedOriginReady) {
                        Button(
                            onClick = {
                                onConfirmCalibration(
                                    arState.calibrationMethod.wireValue,
                                    arState.cloudAnchorId,
                                    arState.cloudAnchorState.wireValue,
                                    (arState.aprilTagDetectedId ?: 0).toLong(),
                                    arState.depthSupported,
                                    true
                                )
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = HealthGreen, contentColor = ObsidianBlack),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("confirm_shared_ar_button")
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("تأكيد المعايرة والعودة للغرفة", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }

                    if (arState.lastErrorAr != null) {
                        Surface(
                            color = DangerRed.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, DangerRed.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = arState.lastErrorAr ?: "",
                                color = Color(0xFFFFB4AB),
                                fontSize = 11.sp,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    }
                }
            }

            if (showPrintableMarkerDialog) {
                PrintableAprilTagDialog(
                    tagId = AprilTagCodec.DEFAULT_TAG_ID,
                    onDismiss = { showPrintableMarkerDialog = false }
                )
            }
        }
    }
}

@Composable
private fun CalibrationStepRow(
    title: String,
    detail: String,
    ok: Boolean
) {
    Surface(
        color = CharcoalSurface.copy(alpha = 0.85f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, if (ok) HealthGreen.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.12f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(if (ok) HealthGreen.copy(alpha = 0.2f) else TacticalGold.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (ok) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                    contentDescription = null,
                    tint = if (ok) HealthGreen else TacticalGold,
                    modifier = Modifier.size(15.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = detail,
                    color = Color(0xFFBDC8C2),
                    fontSize = 10.sp
                )
            }
        }
    }
}

@Composable
fun PrintableAprilTagDialog(
    tagId: Int = AprilTagCodec.DEFAULT_TAG_ID,
    onDismiss: () -> Unit
) {
    val grid = remember(tagId) { AprilTagCodec.generateMarkerGrid10x10(tagId) }
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = Color.White,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(2.dp, TacticalGold),
            modifier = Modifier.padding(12.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "علامة AprilTag (tag36h11 — ID $tagId)",
                    color = ObsidianBlack,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
                Canvas(
                    modifier = Modifier
                        .size(210.dp)
                        .border(1.dp, Color(0xFFCCCCCC))
                ) {
                    val cellW = size.width / 10f
                    val cellH = size.height / 10f
                    for (r in 0 until 10) {
                        for (c in 0 until 10) {
                            drawRect(
                                color = if (grid[r][c]) Color.White else Color.Black,
                                topLeft = Offset(c * cellW, r * cellH),
                                size = Size(cellW + 0.5f, cellH + 0.5f)
                            )
                        }
                    }
                }
                Text(
                    text = "اطبعها بعرض 16 سم أو اعرضها على شاشة ثانية، وامسحها من الهاتفين لتثبيت نفس نقطة الأصل المشتركة.",
                    color = Color(0xFF222222),
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center
                )
                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = ObsidianBlack, contentColor = TacticalGold),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("close_apriltag_dialog_button")
                ) {
                    Text("إغلاق", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
