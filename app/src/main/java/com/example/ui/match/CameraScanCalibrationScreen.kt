package com.example.ui.match

import android.Manifest
import android.content.pm.PackageManager
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.PersonPin
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ar.ArenaScanSnapshot
import com.example.ar.CameraScanAnalyzer
import com.example.ar.observeDeviceOrientation
import com.example.data.model.GameRoom
import com.example.data.model.RoomPlayer
import com.example.data.model.ScannedMarker
import com.example.ui.components.StatusPill
import com.example.ui.components.TacticalPrimaryButton
import com.example.ui.components.TacticalTopBar
import com.example.ui.theme.ChakraPetchFontFamily
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.DangerRed
import com.example.ui.theme.DarkEmerald
import com.example.ui.theme.GunmetalCard
import com.example.ui.theme.HealthGreen
import com.example.ui.theme.IceBlueGloo
import com.example.ui.theme.MutedSilver
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SteelBorder
import com.example.ui.theme.TacticalGold
import java.util.concurrent.Executors

/**
 * Optional non-GPS arena setup mode using live CameraX luminance/silhouette column analysis.
 * - Zero face recognition
 * - Zero saving or uploading of personal photos
 * - Lets players review detected silhouettes AND manually tap to place/adjust markers
 *   for exact arena width/depth and relative player positions before starting the round.
 */
@Composable
fun CameraScanCalibrationScreen(
    room: GameRoom,
    players: List<RoomPlayer>,
    isBusy: Boolean,
    onConfirmCalibration: (widthMeters: Double, depthMeters: Double, markers: List<ScannedMarker>) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> hasCameraPermission = granted }

    var headingDeg by remember { mutableFloatStateOf(0f) }
    var sensorSource by remember { mutableStateOf("ROTATION_VECTOR") }
    LaunchedEffect(Unit) {
        observeDeviceOrientation(context).collect {
            headingDeg = it.azimuthDeg
            sensorSource = it.sensorSource
        }
    }

    var scanSnapshot by remember { mutableStateOf(ArenaScanSnapshot()) }
    var arenaWidth by remember { mutableDoubleStateOf(room.arenaWidthMeters.coerceIn(8.0, 40.0)) }
    var arenaDepth by remember { mutableDoubleStateOf(room.arenaDepthMeters.coerceIn(8.0, 32.0)) }
    val manualMarkers = remember { mutableStateListOf<ScannedMarker>() }
    var providerRef by remember { mutableStateOf<ProcessCameraProvider?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            try {
                providerRef?.unbindAll()
            } catch (_: Exception) {
            }
            analysisExecutor.shutdown()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .safeDrawingPadding()
    ) {
        TacticalTopBar(
            title = "مسح الساحة بالكاميرا (بدون GPS)",
            subtitle = "الغرفة ${room.roomCode} • خصوصية كاملة بدون حفظ صور أو تعرّف على الوجوه",
            onBack = onBack,
            trailing = {
                StatusPill(
                    text = "اتجاه ${headingDeg.toInt()}°",
                    color = HealthGreen
                )
            }
        )

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Live CameraX Preview + Silhouette Detection + Tap-to-Mark Overlay
            Box(
                modifier = Modifier
                    .weight(1.35f)
                    .fillMaxHeight()
                    .background(CharcoalSurface, RoundedCornerShape(12.dp))
                    .border(1.5.dp, TacticalGold.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
            ) {
                if (hasCameraPermission) {
                    AndroidView(
                        factory = { ctx ->
                            PreviewView(ctx).apply {
                                scaleType = PreviewView.ScaleType.FILL_CENTER
                            }
                        },
                        update = { previewView ->
                            if (providerRef != null) return@AndroidView
                            val future = ProcessCameraProvider.getInstance(context)
                            future.addListener({
                                try {
                                    val provider = future.get()
                                    providerRef = provider
                                    val preview = Preview.Builder().build().also {
                                        it.setSurfaceProvider(previewView.surfaceProvider)
                                    }
                                    val analysis = ImageAnalysis.Builder()
                                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                        .build()
                                        .also { ia ->
                                            ia.setAnalyzer(
                                                analysisExecutor,
                                                CameraScanAnalyzer(
                                                    headingDegProvider = { headingDeg },
                                                    onSnapshot = { snap -> scanSnapshot = snap }
                                                )
                                            )
                                        }
                                    provider.unbindAll()
                                    provider.bindToLifecycle(
                                        lifecycleOwner,
                                        CameraSelector.DEFAULT_BACK_CAMERA,
                                        preview,
                                        analysis
                                    )
                                } catch (e: Exception) {
                                    Log.e("CameraScan", "Failed to bind CameraX scan preview", e)
                                }
                            }, ContextCompat.getMainExecutor(context))
                        },
                        modifier = Modifier.fillMaxSize()
                    )

                    // Interactive Arena Bounds + Detected Markers + Manual Tap Placement
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(arenaWidth, arenaDepth, headingDeg) {
                                detectTapGestures { offset ->
                                    if (size.width <= 0 || size.height <= 0) return@detectTapGestures
                                    val nx = (offset.x / size.width).coerceIn(0.08f, 0.92f)
                                    val ny = (offset.y / size.height).coerceIn(0.18f, 0.88f)
                                    val relX = (nx - 0.5) * arenaWidth
                                    val relZ = (1.0 - ny) * arenaDepth + 1.5
                                    if (manualMarkers.size >= 12) manualMarkers.removeAt(0)
                                    manualMarkers.add(
                                        ScannedMarker(
                                            id = "man_${System.currentTimeMillis()}",
                                            label = "لاعب ${manualMarkers.size + 1}",
                                            normX = nx,
                                            normY = ny,
                                            relX = relX,
                                            relZ = relZ,
                                            headingDeg = headingDeg.toDouble(),
                                            confidence = 1f,
                                            source = "MANUAL"
                                        )
                                    )
                                }
                            }
                    ) {
                        val w = size.width
                        val h = size.height
                        // Dashed arena safe rectangle frame
                        drawRect(
                            color = HealthGreen.copy(alpha = 0.8f),
                            topLeft = Offset(w * 0.08f, h * 0.14f),
                            size = Size(w * 0.84f, h * 0.72f),
                            style = Stroke(
                                width = 3f,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(18f, 10f))
                            )
                        )
                        // Auto-detected silhouette markers (amber/cyan dashed box)
                        scanSnapshot.detectedMarkers.forEach { m ->
                            val cx = m.normX * w
                            val cy = m.normY * h
                            drawRect(
                                color = IceBlueGloo.copy(alpha = 0.78f),
                                topLeft = Offset(cx - 28f, cy - 58f),
                                size = Size(56f, 116f),
                                style = Stroke(width = 2.5f)
                            )
                            drawCircle(color = IceBlueGloo, radius = 6f, center = Offset(cx, cy))
                        }
                        // Manually confirmed player markers (solid emerald/gold)
                        manualMarkers.forEach { m ->
                            val cx = m.normX * w
                            val cy = m.normY * h
                            drawCircle(color = TacticalGold.copy(alpha = 0.25f), radius = 26f, center = Offset(cx, cy))
                            drawCircle(color = TacticalGold, radius = 10f, center = Offset(cx, cy))
                            drawCircle(color = ObsidianBlack, radius = 4f, center = Offset(cx, cy))
                        }
                    }

                    // Status badges over preview
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        StatusPill(
                            text = "رصد تلقائي: ${scanSnapshot.detectedMarkers.size}",
                            color = IceBlueGloo
                        )
                        StatusPill(
                            text = "مثبّت يدويًا: ${manualMarkers.size}",
                            color = TacticalGold
                        )
                        if (scanSnapshot.lowLightWarning) {
                            StatusPill(text = "إضاءة منخفضة", color = DangerRed)
                        }
                    }
                    Surface(
                        color = ObsidianBlack.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(10.dp)
                    ) {
                        Text(
                            text = "اضغط على الشاشة لتثبيت مواقع اللاعبين داخل الساحة أو اعتمد الرصد التلقائي",
                            style = MaterialTheme.typography.labelSmall,
                            color = PureWhite,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier.align(Alignment.Center).padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Default.CameraAlt, contentDescription = null, tint = TacticalGold, modifier = Modifier.size(38.dp))
                        Text("يلزم إذن الكاميرا لمسح الساحة", style = MaterialTheme.typography.titleMedium, color = PureWhite)
                        TacticalPrimaryButton(
                            text = "تفعيل الكاميرا",
                            icon = Icons.Default.CameraAlt,
                            onClick = { cameraLauncher.launch(Manifest.permission.CAMERA) },
                            modifier = Modifier.testTag("camera_scan_permission_button")
                        )
                    }
                }
            }

            // Right Controls & Transparency Notice Panel
            Surface(
                modifier = Modifier
                    .weight(0.65f)
                    .fillMaxHeight(),
                color = CharcoalSurface,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, SteelBorder)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("ضبط أبعاد الساحة", style = MaterialTheme.typography.titleMedium, color = TacticalGold)

                    Text(
                        text = "العرض: ${arenaWidth.toInt()} م",
                        fontFamily = ChakraPetchFontFamily,
                        fontSize = 12.sp,
                        color = PureWhite
                    )
                    Slider(
                        value = arenaWidth.toFloat(),
                        onValueChange = { arenaWidth = it.toDouble() },
                        valueRange = 8f..40f,
                        colors = SliderDefaults.colors(thumbColor = TacticalGold, activeTrackColor = HealthGreen)
                    )

                    Text(
                        text = "العمق: ${arenaDepth.toInt()} م",
                        fontFamily = ChakraPetchFontFamily,
                        fontSize = 12.sp,
                        color = PureWhite
                    )
                    Slider(
                        value = arenaDepth.toFloat(),
                        onValueChange = { arenaDepth = it.toDouble() },
                        valueRange = 8f..32f,
                        colors = SliderDefaults.colors(thumbColor = TacticalGold, activeTrackColor = HealthGreen)
                    )

                    Surface(
                        color = GunmetalCard,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, SteelBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                Icon(Icons.Default.Info, contentDescription = null, tint = IceBlueGloo, modifier = Modifier.size(16.dp))
                                Text("ملاحظة تقنية صريحة", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = IceBlueGloo)
                            }
                            Text(
                                text = "هذا الوضع يعمل بالمعالجة المحلية بالكاميرا ($sensorSource) بدون GPS أو حفظ صور أو تعرّف على الوجوه. يضبط الإحداثيات النسبية بين الأجهزة عبر Firestore ويفضّل وقوف اللاعبين باتجاه مرجع واحد عند التأكيد.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MutedSilver
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        TacticalPrimaryButton(
                            text = "اعتماد الرصد (${scanSnapshot.detectedMarkers.size})",
                            icon = Icons.Default.PersonPin,
                            containerColor = GunmetalCard,
                            borderColor = IceBlueGloo,
                            enabled = scanSnapshot.detectedMarkers.isNotEmpty(),
                            onClick = {
                                manualMarkers.clear()
                                manualMarkers.addAll(scanSnapshot.detectedMarkers)
                            },
                            modifier = Modifier.weight(1f)
                        )
                        TacticalPrimaryButton(
                            text = "مسح",
                            icon = Icons.Default.Clear,
                            containerColor = GunmetalCard,
                            borderColor = DangerRed,
                            enabled = manualMarkers.isNotEmpty(),
                            onClick = { manualMarkers.clear() }
                        )
                    }

                    Spacer(Modifier.weight(1f))

                    val finalMarkers = if (manualMarkers.isNotEmpty()) {
                        manualMarkers.toList()
                    } else if (scanSnapshot.detectedMarkers.isNotEmpty()) {
                        scanSnapshot.detectedMarkers
                    } else {
                        players.mapIndexed { idx, p ->
                            ScannedMarker(
                                id = "default_$idx",
                                label = p.username,
                                normX = if (players.size <= 1) 0.5f else 0.25f + (idx.toFloat() / (players.size - 1)) * 0.5f,
                                normY = 0.55f,
                                relX = (idx - (players.size - 1) / 2.0) * 3.0,
                                relZ = 4.5,
                                headingDeg = headingDeg.toDouble(),
                                confidence = 0.5f,
                                source = "MANUAL"
                            )
                        }
                    }

                    TacticalPrimaryButton(
                        text = if (isBusy) "جاري الحفظ..." else "تأكيد حدود الساحة والعودة للغرفة",
                        icon = Icons.Default.CheckCircle,
                        containerColor = DarkEmerald,
                        borderColor = TacticalGold,
                        enabled = !isBusy,
                        onClick = {
                            onConfirmCalibration(arenaWidth, arenaDepth, finalMarkers)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("confirm_camera_scan_button")
                    )
                }
            }
        }
    }
}
