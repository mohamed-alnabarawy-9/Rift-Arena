package com.example.ui.match

import android.Manifest
import android.content.pm.PackageManager
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Dangerous
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ar.ArCoreSupportStatus
import com.example.ar.DeviceOrientation
import com.example.ar.MicTelemetry
import com.example.ar.TacticalSfx
import com.example.ar.observeDeviceOrientation
import com.example.ar.observeLiveMicLevel
import com.example.data.model.AmmoCrate
import com.example.data.model.GameRoom
import com.example.data.model.GameSettings
import com.example.data.model.GlooWall
import com.example.data.model.MovementMode
import com.example.data.model.RoomChatMessage
import com.example.data.model.RoomPlayer
import com.example.data.model.RoomStatus
import com.example.data.model.TeamSide
import com.example.data.model.WeaponSpec
import com.example.data.model.WeaponsCatalog
import com.example.ui.components.StatusPill
import com.example.ui.components.TacticalHealthBar
import com.example.ui.components.TacticalPrimaryButton
import com.example.ui.theme.AlphaTeamGreen
import com.example.ui.theme.BravoTeamRed
import com.example.ui.theme.ChakraPetchFontFamily
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.DangerRed
import com.example.ui.theme.DarkEmerald
import com.example.ui.theme.GunmetalCard
import com.example.ui.theme.HealthGreen
import com.example.ui.theme.HudButtonGlass
import com.example.ui.theme.HudScrimDark
import com.example.ui.theme.IceBlueDeep
import com.example.ui.theme.IceBlueGloo
import com.example.ui.theme.MutedSilver
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SteelBorder
import com.example.ui.theme.TacticalGold
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Composable
fun ArBattleScreen(
    room: GameRoom,
    players: List<RoomPlayer>,
    myPlayer: RoomPlayer,
    glooWalls: List<GlooWall>,
    ammoCrates: List<AmmoCrate>,
    settings: GameSettings,
    arStatus: ArCoreSupportStatus,
    onFire: (target: RoomPlayer?, onOutOfAmmo: () -> Unit, onHit: (Int, Boolean) -> Unit) -> Unit,
    onReload: () -> Unit,
    onSwitchSlot: (Long) -> Unit,
    onDeployGlooWall: (headingDeg: Double) -> Unit,
    onClaimAmmoCrate: (AmmoCrate) -> Unit,
    onToggleVoiceMute: (Boolean) -> Unit,
    onMicSpeakingChanged: (Boolean) -> Unit = {},
    chatMessages: List<RoomChatMessage> = emptyList(),
    onSendChatMessage: (String) -> Unit = {},
    onRequestPause: () -> Unit,
    onEmergencyStop: () -> Unit,
    onResume: () -> Unit,
    onAdvanceRound: (alphaWon: Boolean) -> Unit,
    onExitMatch: () -> Unit
) {
    val context = LocalContext.current
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }

    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasCameraPermission = granted
    }
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasMicPermission = granted
        if (granted) onToggleVoiceMute(false)
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) cameraLauncher.launch(Manifest.permission.CAMERA)
    }

    val orientation by remember(context) { observeDeviceOrientation(context) }
        .collectAsStateWithLifecycle(initialValue = DeviceOrientation())

    val micActive = hasMicPermission && !myPlayer.voiceMuted
    val micTelemetry by remember(micActive) { observeLiveMicLevel(micActive) }
        .collectAsStateWithLifecycle(initialValue = MicTelemetry())
    LaunchedEffect(micTelemetry.speaking) {
        if (micActive) {
            onMicSpeakingChanged(micTelemetry.speaking)
        }
    }

    var recoilPulse by remember { mutableFloatStateOf(0f) }
    var muzzleFlash by remember { mutableStateOf(false) }
    var hitMarkerText by remember { mutableStateOf<String?>(null) }
    var hitMarkerVisible by remember { mutableStateOf(false) }
    var reloading by remember { mutableStateOf(false) }
    var selectedTargetUid by remember { mutableStateOf<String?>(null) }
    var aimOffsetX by remember { mutableFloatStateOf(0f) }
    var aimOffsetY by remember { mutableFloatStateOf(0f) }
    var virtualMoveLabel by remember { mutableStateOf("") }
    var showChatOverlay by remember { mutableStateOf(false) }
    var secondsLeft by remember { mutableIntStateOf((room.roundDurationMinutes * 60).toInt()) }
    var lastFireAt by remember { mutableLongStateOf(0L) }

    val roomStatus = RoomStatus.fromWire(room.status)
    val isFrozen = roomStatus == RoomStatus.PAUSED ||
        roomStatus == RoomStatus.EMERGENCY_STOP ||
        roomStatus == RoomStatus.COUNTDOWN_PAUSE ||
        roomStatus == RoomStatus.FINISHED

    LaunchedEffect(room.roundEndsAtMillis, room.status) {
        while (true) {
            if (roomStatus == RoomStatus.ACTIVE && room.roundEndsAtMillis > 0L) {
                secondsLeft = ((room.roundEndsAtMillis - System.currentTimeMillis()) / 1000L).toInt().coerceAtLeast(0)
            }
            delay(500L)
        }
    }

    LaunchedEffect(recoilPulse) {
        if (recoilPulse > 0f) {
            delay(75L)
            muzzleFlash = false
            recoilPulse = 0f
        }
    }
    LaunchedEffect(hitMarkerVisible) {
        if (hitMarkerVisible) {
            delay(650L)
            hitMarkerVisible = false
        }
    }

    val activeSlot = myPlayer.activeWeaponSlot.toInt()
    val activeWeapon: WeaponSpec = remember(activeSlot, myPlayer.primaryWeaponId, myPlayer.secondaryWeaponId) {
        WeaponsCatalog.byId(if (activeSlot == 2) myPlayer.secondaryWeaponId else myPlayer.primaryWeaponId)
    }
    val currentMag = if (activeSlot == 2) myPlayer.secondaryMagAmmo else myPlayer.primaryMagAmmo
    val currentReserve = if (activeSlot == 2) myPlayer.secondaryReserveAmmo else myPlayer.primaryReserveAmmo

    val opponents = remember(players, myPlayer.playerUid, myPlayer.team) {
        players.filter {
            it.playerUid != myPlayer.playerUid &&
                (it.team == TeamSide.SOLO.wireValue || it.team != myPlayer.team)
        }
    }
    // Strictly manual aiming — NEVER auto-fallback or aim-lock onto an opponent
    val activeTarget = opponents.firstOrNull { it.playerUid == selectedTargetUid && it.alive }

    val animatedRecoil by animateFloatAsState(
        targetValue = recoilPulse,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = 900f),
        label = "recoil"
    )
    val screenShakeX = if (settings.vibrationEnabled && muzzleFlash) ((Math.random().toFloat() - 0.5f) * 8f) else 0f
    val screenShakeY = if (settings.vibrationEnabled && muzzleFlash) (3f * activeWeapon.recoilKick) else 0f

    Box(modifier = Modifier.fillMaxSize().background(ObsidianBlack)) {
        // 1. Live Rear Camera Feed (ZERO fake static backdrops!)
        if (hasCameraPermission) {
            LiveCameraPreview(
                modifier = Modifier
                    .fillMaxSize()
                    .offset { IntOffset(screenShakeX.roundToInt(), screenShakeY.roundToInt()) }
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ObsidianBlack),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Default.CameraAlt, contentDescription = null, tint = TacticalGold, modifier = Modifier.size(48.dp))
                    Text(stringResource(id = R.string.camera_permission_needed), color = PureWhite, style = MaterialTheme.typography.titleMedium)
                    TacticalPrimaryButton("تشغيل الكاميرا الخلفية", icon = Icons.Default.CameraAlt, onClick = {
                        cameraLauncher.launch(Manifest.permission.CAMERA)
                    })
                }
            }
        }

        // Subtle drag zone for manual fine aiming (never auto-aims onto opponents!)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(settings.aimSensitivity, isFrozen) {
                    detectDragGestures(
                        onDragEnd = {
                            aimOffsetX = 0f
                            aimOffsetY = 0f
                        }
                    ) { change, dragAmount ->
                        if (!isFrozen) {
                            change.consume()
                            aimOffsetX = (aimOffsetX + dragAmount.x * 0.25f * settings.aimSensitivity).coerceIn(-65f, 65f)
                            aimOffsetY = (aimOffsetY + dragAmount.y * 0.25f * settings.aimSensitivity).coerceIn(-45f, 45f)
                        }
                    }
                }
        )

        // 2. Spatial Augmented Layer (Gloo Walls, Ammo Crates, Real-Player Floating Tags)
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val w = constraints.maxWidth.toFloat()
            val h = constraints.maxHeight.toFloat()

            // Synchronized Gloo Walls anchored in real-world heading
            glooWalls.forEach { wall ->
                val relAngle = normalizeAngleDelta(wall.headingDeg.toFloat() - orientation.azimuthDeg)
                if (kotlin.math.abs(relAngle) < 60f) {
                    val xPx = w * 0.5f + (relAngle / 60f) * (w * 0.45f)
                    val yPx = h * 0.54f
                    GlooWallOverlay(
                        wall = wall,
                        modifier = Modifier
                            .offset { IntOffset((xPx - 95f).roundToInt(), (yPx - 110f).roundToInt()) }
                    )
                }
            }

            // Virtual Ammo Crates in safe arena
            ammoCrates.filter { !it.claimed }.forEach { crate ->
                val relAngle = normalizeAngleDelta(crate.angleDeg.toFloat() - orientation.azimuthDeg)
                if (kotlin.math.abs(relAngle) < 65f) {
                    val xPx = w * 0.5f + (relAngle / 65f) * (w * 0.42f)
                    Surface(
                        modifier = Modifier
                            .offset { IntOffset((xPx - 60f).roundToInt(), (h * 0.62f).roundToInt()) }
                            .clickable { onClaimAmmoCrate(crate) },
                        color = HudScrimDark,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.5.dp, TacticalGold)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Default.Inventory2, contentDescription = "ذخيرة", tint = TacticalGold, modifier = Modifier.size(16.dp))
                            Text("التقاط +${crate.amount}", style = MaterialTheme.typography.labelSmall, color = PureWhite)
                        }
                    }
                }
            }

            // Real Player Floating AR Tags (NO 3D replacement avatars — real people seen via camera!)
            opponents.forEachIndexed { idx, opp ->
                val baseAngle = (idx - (opponents.size - 1) / 2f) * 28f
                val xPx = w * 0.5f + (baseAngle / 60f) * (w * 0.36f)
                val teamColor = if (opp.team == TeamSide.ALPHA.wireValue) AlphaTeamGreen else BravoTeamRed
                val selected = activeTarget?.playerUid == opp.playerUid
                Surface(
                    modifier = Modifier
                        .offset { IntOffset((xPx - 78f).roundToInt(), (h * 0.24f + (idx % 2) * 34f).roundToInt()) }
                        .alpha(if (opp.alive) 1f else 0.45f)
                        .clickable { selectedTargetUid = opp.playerUid },
                    color = HudScrimDark,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) TacticalGold else teamColor)
                ) {
                    Column(Modifier.padding(horizontal = 8.dp, vertical = 4.dp).width(120.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(opp.username, style = MaterialTheme.typography.labelSmall, color = PureWhite, maxLines = 1)
                            Text(
                                text = "${opp.hp}",
                                fontFamily = ChakraPetchFontFamily,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (opp.alive) HealthGreen else DangerRed
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .background(ObsidianBlack, RoundedCornerShape(2.dp))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth((opp.hp / 200f).coerceIn(0f, 1f))
                                    .height(4.dp)
                                    .background(if (opp.alive) teamColor else DangerRed, RoundedCornerShape(2.dp))
                            )
                        }
                    }
                }
            }
        }

        // 3. Center Aim Reticle + Damage Feedback Flash
        Box(
            modifier = Modifier
                .fillMaxSize()
                .offset { IntOffset(aimOffsetX.roundToInt(), aimOffsetY.roundToInt()) },
            contentAlignment = Alignment.Center
        ) {
            AimReticle(
                sizeScale = settings.reticleSize,
                hitActive = hitMarkerVisible,
                accentColor = if (activeSlot == 3) TacticalGold else PureWhite
            )
            AnimatedVisibility(visible = hitMarkerVisible && hitMarkerText != null, enter = fadeIn(tween(80)), exit = fadeOut(tween(220))) {
                Text(
                    text = hitMarkerText ?: "",
                    fontFamily = ChakraPetchFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                    color = DangerRed,
                    modifier = Modifier.offset(y = (-34).dp)
                )
            }
            Text(
                text = if (activeTarget != null) "هدف يدوي: ${activeTarget.username}" else "اضغط على هدف أمامك لتحديده",
                style = MaterialTheme.typography.labelSmall,
                color = if (activeTarget != null) TacticalGold else MutedSilver,
                modifier = Modifier
                    .offset(y = 26.dp)
                    .background(HudScrimDark, RoundedCornerShape(4.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }

        // 4. First-Person Virtual Hand & Equipped Weapon (Bottom-Right Corner)
        VirtualWeaponHandCanvas(
            weapon = activeWeapon,
            knifeEquipped = activeSlot == 3,
            recoil = animatedRecoil,
            muzzleFlash = muzzleFlash,
            reloading = reloading,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 90.dp, bottom = 0.dp)
                .size(width = 250.dp, height = 165.dp)
        )

        // 5. Top Tactical HUD Bar (Camera Active, Score, Timer, Global Pause, Emergency Stop)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .safeDrawingPadding()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Live Camera & GPS Indicator
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    StatusPill(
                        text = if (hasCameraPermission) stringResource(id = R.string.ar_camera_live_indicator) else "الكاميرا متوقفة",
                        color = if (hasCameraPermission) HealthGreen else DangerRed
                    )
                    StatusPill(
                        text = if (myPlayer.inSafeArena) "داخل الساحة (${myPlayer.distanceFromCenterMeters.toInt()}م)" else "خارج الحدود!",
                        color = if (myPlayer.inSafeArena) IceBlueGloo else DangerRed
                    )
                }

                // Score & Round Timer
                Surface(
                    color = HudScrimDark,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, TacticalGold.copy(alpha = 0.7f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("${room.teamAlphaScore}", fontFamily = ChakraPetchFontFamily, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = AlphaTeamGreen)
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("الجولة ${room.currentRound}/${room.totalRounds}", style = MaterialTheme.typography.labelSmall, color = TacticalGold)
                            val mm = secondsLeft / 60
                            val ss = secondsLeft % 60
                            Text("%02d:%02d".format(mm, ss), fontFamily = ChakraPetchFontFamily, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = PureWhite)
                        }
                        Text("${room.teamBravoScore}", fontFamily = ChakraPetchFontFamily, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = BravoTeamRed)
                    }
                }

                // Pause STOP, Emergency Stop & Exit
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        color = TacticalGold.copy(alpha = 0.22f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, TacticalGold),
                        modifier = Modifier
                            .height(40.dp)
                            .clickable(enabled = !isFrozen) { onRequestPause() }
                            .testTag("hud_stop_pause_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Default.Pause, contentDescription = "إيقاف مؤقت", tint = TacticalGold, modifier = Modifier.size(16.dp))
                            Text("STOP", fontFamily = ChakraPetchFontFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = PureWhite)
                        }
                    }
                    IconButton(
                        onClick = {
                            TacticalSfx.playWeaponFire("alarm", settings.sfxVolume)
                            onEmergencyStop()
                        },
                        modifier = Modifier
                            .background(DangerRed.copy(alpha = 0.85f), CircleShape)
                            .testTag("hud_emergency_stop_button")
                    ) {
                        Icon(Icons.Default.Dangerous, contentDescription = "إيقاف طوارئ فوري", tint = PureWhite, modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = onExitMatch) {
                        Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = "مغادرة", tint = MutedSilver)
                    }
                }
            }

            if (!arStatus.compatible) {
                Surface(
                    color = HudScrimDark,
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, TacticalGold.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = stringResource(id = R.string.arcore_unsupported_notice),
                        style = MaterialTheme.typography.labelSmall,
                        color = TacticalGold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                }
            }

            if (!myPlayer.inSafeArena) {
                Surface(
                    color = DangerRed.copy(alpha = 0.92f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = PureWhite, modifier = Modifier.size(18.dp))
                        Text(stringResource(id = R.string.arena_out_of_bounds), style = MaterialTheme.typography.labelLarge, color = PureWhite)
                    }
                }
            }
        }

        // 6. Bottom-Left Ergonomic Thumb Zone (HP 200/200, Movement Mode Controls, Voice Mic, Gloo Wall)
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .safeDrawingPadding()
                .padding(start = 14.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (settings.movementMode == MovementMode.VIRTUAL_MOVEMENT) {
                VirtualMovementPad(onDirection = { virtualMoveLabel = it })
            } else {
                StatusPill(
                    text = "البوصلة ${orientation.azimuthDeg.toInt()}° • حركة حقيقية",
                    color = TacticalGold,
                    dotVisible = false
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                // Optional Local Mic Toggle (never blocks chat or match)
                Surface(
                    color = if (myPlayer.voiceMuted) HudButtonGlass else DarkEmerald.copy(alpha = 0.85f),
                    shape = CircleShape,
                    border = BorderStroke(1.dp, if (myPlayer.voiceMuted) SteelBorder else HealthGreen),
                    modifier = Modifier
                        .size(48.dp)
                        .clickable {
                            if (!hasMicPermission) micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            else onToggleVoiceMute(!myPlayer.voiceMuted)
                        }
                        .testTag("hud_mic_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (myPlayer.voiceMuted) Icons.Default.MicOff else Icons.Default.Mic,
                            contentDescription = "ميكروفون اختياري (محلي فقط)",
                            tint = if (micTelemetry.speaking && !myPlayer.voiceMuted) HealthGreen else PureWhite,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                // Room Text Chat Toggle (always works even if mic is off/denied)
                IconButton(
                    onClick = { showChatOverlay = !showChatOverlay },
                    modifier = Modifier
                        .size(48.dp)
                        .background(if (showChatOverlay) DarkEmerald else HudButtonGlass, CircleShape)
                        .border(1.dp, TacticalGold.copy(alpha = 0.75f), CircleShape)
                        .testTag("hud_chat_button")
                ) {
                    BadgedBox(
                        badge = {
                            if (chatMessages.isNotEmpty() && !showChatOverlay) {
                                Badge(containerColor = TacticalGold, contentColor = ObsidianBlack) {
                                    Text("${chatMessages.size.coerceAtMost(99)}", fontSize = 9.sp)
                                }
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.ChatBubbleOutline,
                            contentDescription = "شات الغرفة",
                            tint = TacticalGold,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                if (micActive) {
                    Box(
                        modifier = Modifier
                            .width(6.dp)
                            .height(34.dp)
                            .background(HudScrimDark, RoundedCornerShape(3.dp)),
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height((34f * micTelemetry.levelRms * 4f).coerceIn(4f, 34f).dp)
                                .background(if (micTelemetry.speaking) HealthGreen else TacticalGold, RoundedCornerShape(3.dp))
                        )
                    }
                }

                // Gloo Wall Deploy Button (Max 2 per round)
                Surface(
                    color = IceBlueDeep.copy(alpha = if (myPlayer.glooWallsLeft > 0) 0.72f else 0.25f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.5.dp, IceBlueGloo),
                    modifier = Modifier
                        .height(48.dp)
                        .clickable(enabled = !isFrozen && myPlayer.glooWallsLeft > 0) {
                            TacticalSfx.playWeaponFire("gloo_wall", settings.sfxVolume)
                            TacticalSfx.vibratePulse(context, settings.vibrationEnabled, 45L)
                            onDeployGlooWall(orientation.azimuthDeg.toDouble())
                        }
                        .testTag("hud_gloo_wall_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.Shield, contentDescription = "جدار الثلج", tint = PureWhite, modifier = Modifier.size(20.dp))
                        Text("جدار ${myPlayer.glooWallsLeft}/2", style = MaterialTheme.typography.labelLarge, color = PureWhite)
                    }
                }
            }

            TacticalHealthBar(
                hp = myPlayer.hp.toInt(),
                maxHp = WeaponsCatalog.MAX_HP,
                modifier = Modifier
                    .width(210.dp)
                    .background(HudScrimDark, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }

        // 7. Bottom-Right Ergonomic Thumb Zone (Ammo, Reload, Switch Weapon, Knife, FIRE)
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .safeDrawingPadding()
                .padding(end = 14.dp, bottom = 10.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Weapon Slot & Ammo Readout
            Row(
                modifier = Modifier
                    .background(HudScrimDark, RoundedCornerShape(8.dp))
                    .border(1.dp, SteelBorder, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (activeSlot == 3) "سكين افتراضية" else activeWeapon.nameAr,
                    style = MaterialTheme.typography.labelLarge,
                    color = TacticalGold
                )
                Text(
                    text = if (activeSlot == 3) "${myPlayer.knivesLeft}/10" else "$currentMag / $currentReserve",
                    fontFamily = ChakraPetchFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = if (activeSlot != 3 && currentMag <= 0) DangerRed else PureWhite
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                // Knife Button (10 per round)
                CompactHudButton(
                    label = "سكين ${myPlayer.knivesLeft}",
                    active = activeSlot == 3,
                    accent = TacticalGold,
                    onClick = { onSwitchSlot(if (activeSlot == 3) 1L else 3L) },
                    modifier = Modifier.testTag("hud_knife_button")
                )
                // Switch Primary/Secondary
                IconButton(
                    onClick = { onSwitchSlot(if (activeSlot == 1) 2L else 1L) },
                    modifier = Modifier
                        .size(48.dp)
                        .background(HudButtonGlass, CircleShape)
                        .border(1.dp, SteelBorder, CircleShape)
                        .testTag("hud_switch_weapon_button")
                ) {
                    Icon(Icons.Default.SwapHoriz, contentDescription = "تبديل السلاح", tint = PureWhite)
                }
                // Reload Button
                IconButton(
                    onClick = {
                        if (!reloading && activeSlot != 3 && currentReserve > 0) {
                            reloading = true
                            TacticalSfx.playWeaponFire("reload", settings.sfxVolume)
                            onReload()
                            reloading = false
                        }
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .background(HudButtonGlass, CircleShape)
                        .border(1.dp, TacticalGold.copy(alpha = 0.7f), CircleShape)
                        .testTag("hud_reload_button")
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = "إعادة تلقيم", tint = TacticalGold)
                }

                // Primary FIRE Button
                val fireSize = (74f * settings.buttonScale).coerceIn(60f, 92f).dp
                Surface(
                    color = DangerRed.copy(alpha = if (!isFrozen && myPlayer.alive) 0.85f else 0.35f),
                    shape = CircleShape,
                    border = BorderStroke(2.5.dp, TacticalGold),
                    modifier = Modifier
                        .size(fireSize)
                        .clickable(enabled = !isFrozen && myPlayer.alive) {
                            val now = System.currentTimeMillis()
                            if (now - lastFireAt >= activeWeapon.fireRateMs || activeSlot == 3) {
                                lastFireAt = now
                                recoilPulse = 1f
                                muzzleFlash = true
                                TacticalSfx.playWeaponFire(
                                    if (activeSlot == 3) "knife" else activeWeapon.id,
                                    settings.sfxVolume
                                )
                                TacticalSfx.vibratePulse(context, settings.vibrationEnabled, 30L)
                                onFire(
                                    activeTarget,
                                    {
                                        hitMarkerText = "لا توجد ذخيرة!"
                                        hitMarkerVisible = true
                                    },
                                    { dmg, elim ->
                                        TacticalSfx.playWeaponFire("hit", settings.sfxVolume)
                                        hitMarkerText = if (elim) "خروج! -$dmg" else "-$dmg"
                                        hitMarkerVisible = true
                                    }
                                )
                            }
                        }
                        .testTag("hud_fire_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = if (activeSlot == 3) "ضربة" else "إطلاق",
                            style = MaterialTheme.typography.titleMedium,
                            color = PureWhite
                        )
                    }
                }
            }
        }

        // 8. Global Pause / Emergency Stop / Eliminated / Match Finished Overlays
        if (roomStatus == RoomStatus.COUNTDOWN_PAUSE) {
            OverlayBanner(
                title = "طلب إيقاف جماعي",
                subtitle = "ستتوقف المباراة عند جميع اللاعبين خلال ثانيتين (${room.pauseRequestedByName})",
                accent = TacticalGold
            )
        } else if (roomStatus == RoomStatus.PAUSED) {
            OverlayBanner(
                title = stringResource(id = R.string.pause_global_active),
                subtitle = "بطلب من: ${room.pauseRequestedByName} — المؤقتات والإصابات مجمدة",
                accent = TacticalGold,
                actionLabel = "استئناف المباراة",
                onAction = onResume
            )
        } else if (roomStatus == RoomStatus.EMERGENCY_STOP) {
            OverlayBanner(
                title = stringResource(id = R.string.emergency_stop_active),
                subtitle = "تم تفعيل إيقاف الطوارئ بواسطة ${room.pauseRequestedByName}",
                accent = DangerRed,
                actionLabel = "استئناف بعد التأكد من السلامة",
                onAction = onResume
            )
        } else if (roomStatus == RoomStatus.FINISHED) {
            OverlayBanner(
                title = "انتهت المباراة — الفائز: ${room.winnerLabel}",
                subtitle = "النتيجة: الأخضر ${room.teamAlphaScore} • الأحمر ${room.teamBravoScore}  |  إصاباتك: ${myPlayer.eliminations}  |  الضرر: ${myPlayer.damageDealt}",
                accent = HealthGreen,
                actionLabel = "العودة للرئيسية",
                onAction = onExitMatch
            )
        } else if (!myPlayer.alive) {
            OverlayBanner(
                title = stringResource(id = R.string.player_eliminated),
                subtitle = "انتظر انتهاء الجولة الحالية أو اضغط إنهاء الجولة للتقدم",
                accent = DangerRed,
                actionLabel = if (room.hostUid == myPlayer.playerUid) "إنهاء الجولة الحالية" else null,
                onAction = { onAdvanceRound(myPlayer.team != TeamSide.ALPHA.wireValue) }
            )
        }

        if (showChatOverlay) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ObsidianBlack.copy(alpha = 0.45f))
                    .safeDrawingPadding()
                    .padding(12.dp)
            ) {
                RoomChatPanel(
                    messages = chatMessages,
                    myUid = myPlayer.playerUid,
                    isMicMuted = myPlayer.voiceMuted,
                    onToggleMicMuted = onToggleVoiceMute,
                    onSendMessage = onSendChatMessage,
                    onClose = { showChatOverlay = false },
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .width(340.dp)
                        .height(270.dp)
                )
            }
        }
    }
}

@Composable
private fun LiveCameraPreview(modifier: Modifier = Modifier) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current
    val previewView = remember {
        PreviewView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }
    DisposableEffect(lifecycleOwner) {
        val future = ProcessCameraProvider.getInstance(context)
        val executor = ContextCompat.getMainExecutor(context)
        future.addListener({
            try {
                val cameraProvider = future.get()
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview)
            } catch (_: Exception) {
                // Safe ignore if camera unavailable on headless device
            }
        }, executor)
        onDispose {
            try {
                future.get().unbindAll()
            } catch (_: Exception) {
            }
        }
    }
    AndroidView(factory = { previewView }, modifier = modifier)
}

@Composable
private fun GlooWallOverlay(wall: GlooWall, modifier: Modifier = Modifier) {
    val hpRatio = (wall.hp / WeaponsCatalog.GLOO_WALL_MAX_HP.toFloat()).coerceIn(0f, 1f)
    Column(modifier = modifier.width(150.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .width(150.dp)
                .height(105.dp)
                .background(
                    Brush.verticalGradient(listOf(IceBlueGloo.copy(alpha = 0.55f), IceBlueDeep.copy(alpha = 0.72f))),
                    RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
                )
                .border(
                    2.dp,
                    PureWhite.copy(alpha = 0.7f),
                    RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Text("جدار ثلج", style = MaterialTheme.typography.labelLarge, color = PureWhite)
        }
        Spacer(Modifier.height(3.dp))
        Box(Modifier.fillMaxWidth().height(5.dp).background(ObsidianBlack)) {
            Box(Modifier.fillMaxWidth(hpRatio).height(5.dp).background(IceBlueGloo))
        }
    }
}

@Composable
private fun AimReticle(sizeScale: Float, hitActive: Boolean, accentColor: Color) {
    val s = (28f * sizeScale).dp
    Canvas(modifier = Modifier.size(s)) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val gap = size.minDimension * 0.22f
        val arm = size.minDimension * 0.45f
        val col = if (hitActive) DangerRed else accentColor
        drawCircle(col, radius = 2.5f, center = Offset(cx, cy))
        drawLine(col, Offset(cx - arm, cy), Offset(cx - gap, cy), strokeWidth = 2.5f, cap = StrokeCap.Round)
        drawLine(col, Offset(cx + gap, cy), Offset(cx + arm, cy), strokeWidth = 2.5f, cap = StrokeCap.Round)
        drawLine(col, Offset(cx, cy - arm), Offset(cx, cy - gap), strokeWidth = 2.5f, cap = StrokeCap.Round)
        drawLine(col, Offset(cx, cy + gap), Offset(cx, cy + arm), strokeWidth = 2.5f, cap = StrokeCap.Round)
        if (hitActive) {
            val d = size.minDimension * 0.30f
            drawLine(DangerRed, Offset(cx - d, cy - d), Offset(cx - gap * 0.6f, cy - gap * 0.6f), strokeWidth = 3f)
            drawLine(DangerRed, Offset(cx + d, cy - d), Offset(cx + gap * 0.6f, cy - gap * 0.6f), strokeWidth = 3f)
            drawLine(DangerRed, Offset(cx - d, cy + d), Offset(cx - gap * 0.6f, cy + gap * 0.6f), strokeWidth = 3f)
            drawLine(DangerRed, Offset(cx + d, cy + d), Offset(cx + gap * 0.6f, cy + gap * 0.6f), strokeWidth = 3f)
        }
    }
}

@Composable
private fun VirtualWeaponHandCanvas(
    weapon: WeaponSpec,
    knifeEquipped: Boolean,
    recoil: Float,
    muzzleFlash: Boolean,
    reloading: Boolean,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val kickY = recoil * 22f + if (reloading) 26f else 0f
        val kickX = recoil * 14f
        val tilt = -recoil * 12f * weapon.recoilKick + if (reloading) -18f else 0f

        rotate(degrees = tilt, pivot = Offset(w * 0.72f, h * 0.92f)) {
            if (knifeEquipped) {
                val blade = Path().apply {
                    moveTo(w * 0.56f + kickX, h * 0.78f + kickY)
                    lineTo(w * 0.24f + kickX, h * 0.22f + kickY)
                    lineTo(w * 0.42f + kickX, h * 0.28f + kickY)
                    lineTo(w * 0.64f + kickX, h * 0.74f + kickY)
                    close()
                }
                drawPath(blade, Brush.linearGradient(listOf(PureWhite, Color(0xFF7D8B99))))
                drawPath(blade, TacticalGold, style = Stroke(2.5f))
                drawRoundRect(Color(0xFF20272E), Offset(w * 0.54f + kickX, h * 0.70f + kickY), Size(46f, 90f), CornerRadius(12f, 12f))
            } else {
                // Muzzle energy flash
                if (muzzleFlash) {
                    drawCircle(
                        brush = Brush.radialGradient(listOf(PureWhite, weapon.accentColor, Color.Transparent)),
                        radius = 48f,
                        center = Offset(w * 0.16f + kickX, h * 0.28f + kickY)
                    )
                }
                // Futuristic hand grip + blaster barrel perspective
                drawRoundRect(
                    color = Color(0xFF1A2126),
                    topLeft = Offset(w * 0.20f + kickX, h * 0.28f + kickY),
                    size = Size(w * 0.62f, h * 0.26f),
                    cornerRadius = CornerRadius(14f, 14f)
                )
                drawRoundRect(
                    color = TacticalGold,
                    topLeft = Offset(w * 0.26f + kickX, h * 0.24f + kickY),
                    size = Size(w * 0.42f, h * 0.06f),
                    cornerRadius = CornerRadius(6f, 6f)
                )
                drawRoundRect(
                    color = weapon.accentColor,
                    topLeft = Offset(w * 0.34f + kickX, h * 0.36f + kickY),
                    size = Size(w * 0.32f, h * 0.09f),
                    cornerRadius = CornerRadius(6f, 6f)
                )
                // Virtual glove / hand silhouette
                drawRoundRect(
                    color = Color(0xFF263038),
                    topLeft = Offset(w * 0.56f + kickX, h * 0.50f + kickY),
                    size = Size(w * 0.26f, h * 0.48f),
                    cornerRadius = CornerRadius(18f, 18f)
                )
                drawRoundRect(
                    color = TacticalGold.copy(alpha = 0.5f),
                    topLeft = Offset(w * 0.56f + kickX, h * 0.50f + kickY),
                    size = Size(w * 0.26f, h * 0.48f),
                    cornerRadius = CornerRadius(18f, 18f),
                    style = Stroke(width = 2f)
                )
            }
        }
    }
}

@Composable
private fun VirtualMovementPad(onDirection: (String) -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        PadArrow("↑") { onDirection("أمام") }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            PadArrow("→") { onDirection("يمين") }
            PadArrow("↓") { onDirection("خلف") }
            PadArrow("←") { onDirection("يسار") }
        }
    }
}

@Composable
private fun PadArrow(symbol: String, onClick: () -> Unit) {
    Surface(
        color = HudButtonGlass,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, SteelBorder),
        modifier = Modifier.size(48.dp).clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(symbol, fontSize = 18.sp, color = PureWhite, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun CompactHudButton(
    label: String,
    active: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (active) accent.copy(alpha = 0.35f) else HudButtonGlass,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, if (active) accent else SteelBorder),
        modifier = modifier.height(48.dp).clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp)) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = PureWhite)
        }
    }
}

@Composable
private fun OverlayBanner(
    title: String,
    subtitle: String,
    accent: Color,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Box(
        modifier = Modifier.fillMaxSize().background(ObsidianBlack.copy(alpha = 0.72f)),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = CharcoalSurface,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(2.dp, accent)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 28.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(title, style = MaterialTheme.typography.headlineMedium, color = accent)
                Text(subtitle, style = MaterialTheme.typography.bodyLarge, color = PureWhite)
                if (actionLabel != null && onAction != null) {
                    Spacer(Modifier.height(6.dp))
                    TacticalPrimaryButton(
                        text = actionLabel,
                        icon = Icons.Default.PlayArrow,
                        containerColor = accent,
                        contentColor = ObsidianBlack,
                        onClick = onAction
                    )
                }
            }
        }
    }
}

private fun normalizeAngleDelta(raw: Float): Float {
    var d = raw % 360f
    if (d > 180f) d -= 360f
    if (d < -180f) d += 360f
    return d
}
