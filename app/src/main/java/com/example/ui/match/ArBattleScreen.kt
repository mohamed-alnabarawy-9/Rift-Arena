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
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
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
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Wifi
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ar.ArCoreStatus
import com.example.ar.CrouchSensorState
import com.example.ar.MicTelemetry
import com.example.ar.OrientationState
import com.example.ar.TacticalSfx
import com.example.ar.observeAutoCrouch
import com.example.ar.observeDeviceOrientation
import com.example.ar.observeLiveMicLevel
import com.example.ar.triggerHaptic
import com.example.data.model.AmmoCrate
import com.example.data.model.ArenaEntryMode
import com.example.data.model.GameRoom
import com.example.data.model.GameSettings
import com.example.data.model.GlobalPlayerStats
import com.example.data.model.MatchEvent
import com.example.data.model.RoomChatMessage
import com.example.data.model.RoomPlayer
import com.example.data.model.RoomStatus
import com.example.data.model.TeamSide
import com.example.data.model.WeaponSpec
import com.example.data.model.WeaponsCatalog
import com.example.game.CombatEngine
import com.example.game.HitZone
import com.example.ui.components.FirstPersonWeapon3DView
import com.example.ui.components.TacticalPrimaryButton
import com.example.ui.theme.ChakraPetchFontFamily
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.DangerRed
import com.example.ui.theme.DarkEmerald
import com.example.ui.theme.HealthGreen
import com.example.ui.theme.HudButtonGlass
import com.example.ui.theme.HudScrimDark
import com.example.ui.theme.MutedSilver
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SteelBorder
import com.example.ui.theme.TacticalGold
import kotlinx.coroutines.delay
import java.util.UUID
import kotlin.math.roundToInt

@Composable
fun ArBattleScreen(
    room: GameRoom,
    players: List<RoomPlayer>,
    myPlayer: RoomPlayer,
    ammoCrates: List<AmmoCrate>,
    matchEvents: List<MatchEvent>,
    globalStats: GlobalPlayerStats,
    settings: GameSettings,
    arStatus: ArCoreStatus,
    onFire: (
        target: RoomPlayer?,
        hitZone: HitZone,
        distanceMeters: Double,
        shotId: String,
        onOutOfAmmo: () -> Unit,
        onHit: (damage: Int, hitZone: HitZone, eliminated: Boolean) -> Unit
    ) -> Unit,
    onReload: () -> Unit,
    onSwitchSlot: (Long) -> Unit,
    onCrouchChanged: (Boolean) -> Unit,
    onClaimAmmoCrate: (AmmoCrate) -> Unit,
    onToggleVoiceMute: (Boolean) -> Unit,
    onMicSpeakingChanged: (Boolean) -> Unit = {},
    onSyncSpatialPose: (headingDeg: Double) -> Unit = {},
    chatMessages: List<RoomChatMessage> = emptyList(),
    onSendChatMessage: (String) -> Unit = {},
    onCompleteTutorial: () -> Unit = {},
    onHideHudTips: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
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
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        hasCameraPermission = it
    }
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasMicPermission = granted
        if (granted) onToggleVoiceMute(false)
    }
    LaunchedEffect(Unit) {
        if (!hasCameraPermission) cameraLauncher.launch(Manifest.permission.CAMERA)
    }

    // Live device compass/pitch + sensor-assisted auto-crouch (no full-body pose claim)
    val orientation by remember(context) { observeDeviceOrientation(context) }
        .collectAsStateWithLifecycle(initialValue = OrientationState())
    val crouchSensor by remember(context, settings.sensorCrouchEnabled, settings.crouchSensitivity) {
        observeAutoCrouch(
            context = context,
            enabled = settings.sensorCrouchEnabled,
            sensitivity = settings.crouchSensitivity
        )
    }.collectAsStateWithLifecycle(initialValue = CrouchSensorState())

    var fallbackCrouching by remember { mutableStateOf(false) }
    val effectiveCrouching = if (crouchSensor.sensorAvailable && settings.sensorCrouchEnabled) {
        crouchSensor.isCrouching
    } else if (settings.fallbackCrouchToggleEnabled) {
        fallbackCrouching
    } else {
        false
    }
    LaunchedEffect(effectiveCrouching) {
        onCrouchChanged(effectiveCrouching)
    }

    // Optional local-only mic level monitor
    val micActive = hasMicPermission && !myPlayer.voiceMuted
    val micTelemetry by remember(micActive) { observeLiveMicLevel(micActive) }
        .collectAsStateWithLifecycle(initialValue = MicTelemetry())
    LaunchedEffect(micTelemetry.speaking) {
        if (micActive) onMicSpeakingChanged(micTelemetry.speaking)
    }

    val roomStatus = RoomStatus.fromWire(room.status)
    val entryMode = ArenaEntryMode.fromWire(room.entryMode)
    val isFrozen = roomStatus == RoomStatus.PAUSED ||
        roomStatus == RoomStatus.EMERGENCY_STOP ||
        roomStatus == RoomStatus.COUNTDOWN_PAUSE ||
        roomStatus == RoomStatus.FINISHED

    var secondsLeft by remember { mutableIntStateOf((room.roundDurationMinutes * 60).toInt()) }
    LaunchedEffect(room.roundEndsAtMillis, room.status) {
        while (true) {
            if (roomStatus == RoomStatus.ACTIVE && room.roundEndsAtMillis > 0L) {
                secondsLeft = ((room.roundEndsAtMillis - System.currentTimeMillis()) / 1000L).toInt().coerceAtLeast(0)
            }
            delay(500L)
        }
    }

    LaunchedEffect(room.status) {
        while (roomStatus == RoomStatus.ACTIVE) {
            onSyncSpatialPose(orientation.azimuthDeg.toDouble())
            delay(1800L)
        }
    }

    // Active weapon state (strictly Slot 1 or Slot 2 — NO knife slot)
    val activeSlot = if (myPlayer.activeWeaponSlot == 2L) 2L else 1L
    val activeWeapon: WeaponSpec = remember(activeSlot, myPlayer.primaryWeaponId, myPlayer.secondaryWeaponId) {
        WeaponsCatalog.byId(if (activeSlot == 2L) myPlayer.secondaryWeaponId else myPlayer.primaryWeaponId)
    }
    val currentMag = if (activeSlot == 2L) myPlayer.secondaryMagAmmo else myPlayer.primaryMagAmmo
    val currentReserve = if (activeSlot == 2L) myPlayer.secondaryReserveAmmo else myPlayer.primaryReserveAmmo

    // Combat animation & fire-control state
    var recoilPulse by remember { mutableFloatStateOf(0f) }
    var progressiveRecoil by remember { mutableFloatStateOf(0f) }
    var muzzleFlash by remember { mutableStateOf(false) }
    var shellProgress by remember { mutableFloatStateOf(0f) }
    var shellTrigger by remember { mutableIntStateOf(0) }
    var reloading by remember { mutableStateOf(false) }
    var reloadTrigger by remember { mutableIntStateOf(0) }
    var boltCycling by remember { mutableStateOf(false) }
    var boltTrigger by remember { mutableIntStateOf(0) }
    var scopeOpen by remember { mutableStateOf(false) }
    var fireHeld by remember { mutableStateOf(false) }
    var lastFireAt by remember { mutableLongStateOf(0L) }
    var manualPanYaw by remember { mutableFloatStateOf(0f) }
    var manualPanPitch by remember { mutableFloatStateOf(0f) }
    var hitMarkerDamage by remember { mutableIntStateOf(0) }
    var hitMarkerHeadshot by remember { mutableStateOf(false) }
    var hitMarkerElim by remember { mutableStateOf(false) }
    var hitMarkerVisible by remember { mutableStateOf(false) }
    var outOfAmmoFlash by remember { mutableStateOf(false) }
    var showChatOverlay by remember { mutableStateOf(false) }

    // 10-step tutorial & concise rotating left HUD tips
    var tutorialVisible by remember { mutableStateOf(!settings.tutorialCompleted) }
    var tutorialStep by remember { mutableIntStateOf(0) }
    var tipIndex by remember { mutableIntStateOf(0) }

    // Reset scope/reload cleanly on slot switch
    LaunchedEffect(activeSlot) {
        reloading = false
        boltCycling = false
        scopeOpen = false
        progressiveRecoil = 0f
    }

    LaunchedEffect(reloadTrigger) {
        if (reloadTrigger > 0 && reloading) {
            delay(activeWeapon.reloadTimeMs.coerceIn(500L, 4500L))
            if (reloading) {
                onReload()
                reloading = false
            }
        }
    }

    LaunchedEffect(boltTrigger) {
        if (boltTrigger > 0 && boltCycling) {
            delay(320L)
            TacticalSfx.playSniperBoltCycle(settings.sfxVolume > 0f)
            delay((activeWeapon.boltCycleMs - 320L).coerceAtLeast(350L))
            boltCycling = false
        }
    }

    LaunchedEffect(recoilPulse) {
        if (recoilPulse > 0f) {
            delay(70L)
            muzzleFlash = false
            recoilPulse = 0f
        }
    }
    LaunchedEffect(fireHeld) {
        if (!fireHeld) {
            delay(180L)
            progressiveRecoil = 0f
        }
    }
    LaunchedEffect(shellTrigger) {
        if (shellTrigger > 0) {
            var p = 0f
            while (p < 1f) {
                p += 0.14f
                shellProgress = p.coerceAtMost(1f)
                delay(22L)
            }
            shellProgress = 0f
        }
    }
    LaunchedEffect(hitMarkerVisible) {
        if (hitMarkerVisible) {
            delay(700L)
            hitMarkerVisible = false
        }
    }
    LaunchedEffect(outOfAmmoFlash) {
        if (outOfAmmoFlash) {
            delay(900L)
            outOfAmmoFlash = false
        }
    }

    val animatedRecoil by animateFloatAsState(
        targetValue = (recoilPulse + progressiveRecoil).coerceIn(0f, 1.4f),
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 920f),
        label = "fp_recoil"
    )

    val screenShakeX = if (settings.vibrationEnabled && muzzleFlash) ((Math.random().toFloat() - 0.5f) * 8f) else 0f
    val screenShakeY = if (settings.vibrationEnabled && muzzleFlash) (4f * activeWeapon.recoilKick) else 0f

    val zoomFactor = when {
        scopeOpen && activeWeapon.isSniper -> activeWeapon.scopeZoom.coerceAtLeast(4f)
        scopeOpen -> 1.85f
        else -> 1f
    }
    val effectiveAzimuth = (orientation.azimuthDeg + manualPanYaw + 360f) % 360f
    val effectivePitch = (orientation.pitchDeg + manualPanPitch).coerceIn(-35f, 35f)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
    ) {
        val screenW = constraints.maxWidth.toFloat()
        val screenH = constraints.maxHeight.toFloat()

        // Strictly manual center-crosshair evaluation against real hitbox rects (NO aim lock!)
        val evaluation = remember(
            screenW,
            screenH,
            effectiveAzimuth,
            effectivePitch,
            zoomFactor,
            myPlayer,
            players,
            entryMode
        ) {
            CombatEngine.evaluateCrosshair(
                screenWidth = screenW,
                screenHeight = screenH,
                crosshairX = screenW * 0.5f,
                crosshairY = screenH * 0.5f,
                cameraAzimuthDeg = effectiveAzimuth,
                cameraPitchDeg = effectivePitch,
                zoomFactor = zoomFactor,
                myPlayer = myPlayer,
                allPlayers = players,
                useGps = entryMode == ArenaEntryMode.GPS_AR
            )
        }

        // Latest refs for continuous auto-fire coroutine loop
        val latestWeapon by rememberUpdatedState(activeWeapon)
        val latestMag by rememberUpdatedState(currentMag)
        val latestEval by rememberUpdatedState(evaluation)
        val latestFrozen by rememberUpdatedState(isFrozen)
        val latestAlive by rememberUpdatedState(myPlayer.alive)
        val latestReloading by rememberUpdatedState(reloading)
        val latestBolt by rememberUpdatedState(boltCycling)

        fun executeSingleShot() {
            val wpn = latestWeapon
            if (latestFrozen || !latestAlive || latestReloading || latestBolt) return
            val now = System.currentTimeMillis()
            if (now - lastFireAt < wpn.fireRateMs) return
            if (latestMag <= 0L) {
                TacticalSfx.playEmptyClick(settings.sfxVolume > 0f)
                outOfAmmoFlash = true
                return
            }
            lastFireAt = now
            recoilPulse = 1f
            progressiveRecoil = (progressiveRecoil + 0.14f * wpn.recoilKick).coerceAtMost(0.45f)
            muzzleFlash = true
            shellTrigger += 1
            TacticalSfx.playWeaponFire(wpn.sfxProfile, settings.sfxVolume > 0f)
            if (settings.vibrationEnabled) triggerHaptic(context, if (wpn.isSniper) 48L else 24L)

            if (wpn.isSniper) {
                boltCycling = true
                boltTrigger += 1
            }

            val target = latestEval.targeted
            val shotId = "sh_${UUID.randomUUID().toString().take(12)}"
            onFire(
                if (target != null && !target.isFriendly) target.player else null,
                if (target != null && !target.isFriendly) latestEval.hitZone else HitZone.NONE,
                target?.distanceMeters ?: 0.0,
                shotId,
                {
                    TacticalSfx.playEmptyClick(settings.sfxVolume > 0f)
                    outOfAmmoFlash = true
                },
                { dmg, zone, elim ->
                    if (zone == HitZone.HEAD) TacticalSfx.playHeadshot(settings.sfxVolume > 0f)
                    else TacticalSfx.playHit(settings.sfxVolume > 0f)
                    hitMarkerDamage = dmg
                    hitMarkerHeadshot = zone == HitZone.HEAD
                    hitMarkerElim = elim
                    hitMarkerVisible = true
                }
            )
        }

        // Continuous full-auto spray while FIRE button is held (stops immediately on release)
        LaunchedEffect(fireHeld, activeWeapon.id, isFrozen) {
            if (!fireHeld || isFrozen) return@LaunchedEffect
            if (activeWeapon.isFullAuto) {
                while (fireHeld && !latestFrozen && latestAlive && !latestReloading) {
                    executeSingleShot()
                    delay(latestWeapon.fireRateMs.coerceAtLeast(65L))
                }
            }
        }

        // 1. Live Rear Camera Feed
        if (hasCameraPermission) {
            LiveCameraPreview(
                modifier = Modifier
                    .fillMaxSize()
                    .offset { IntOffset(screenShakeX.roundToInt(), screenShakeY.roundToInt()) }
            )
        } else {
            Box(
                modifier = Modifier.fillMaxSize().background(ObsidianBlack),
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

        // 2. Manual Camera/Aim Drag Surface (never pulls toward any target!)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(settings.aimSensitivity, isFrozen) {
                    detectDragGestures { change, dragAmount ->
                        if (!isFrozen) {
                            change.consume()
                            val sens = (0.16f * settings.aimSensitivity / zoomFactor.coerceAtLeast(1f))
                            manualPanYaw = (manualPanYaw + dragAmount.x * sens) % 360f
                            manualPanPitch = (manualPanPitch + dragAmount.y * sens * 0.7f).coerceIn(-30f, 30f)
                        }
                    }
                }
        )

        // 3. Ammo Crates in Arena (AR Heading Projected)
        ammoCrates.filter { !it.claimed }.forEach { crate ->
            val relAngle = CombatEngine.normalizeAngleDelta(crate.angleDeg.toFloat() - effectiveAzimuth)
            if (kotlin.math.abs(relAngle) < 55f) {
                val xPx = screenW * 0.5f + (relAngle / 55f) * (screenW * 0.42f)
                Surface(
                    modifier = Modifier
                        .offset { IntOffset((xPx - 58f).roundToInt(), (screenH * 0.63f).roundToInt()) }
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

        // 4. Target Bracket Overlay (red bracket + downward arrow + name + HP ONLY on hovered target)
        TargetBracketOverlay(evaluation = evaluation)

        // 5. Sniper Optical Scope Vignette Overlay
        if (scopeOpen && activeWeapon.isSniper) {
            SniperScopeOverlay(zoomLabel = "x${activeWeapon.scopeZoom.toInt()}")
        }

        // 6. Center Crisp Crosshair + Hit Marker & Headshot Feedback
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (!(scopeOpen && activeWeapon.isSniper)) {
                AimReticle(
                    sizeScale = settings.reticleSize,
                    targeted = evaluation.targeted != null && !evaluation.targeted.isFriendly,
                    hitActive = hitMarkerVisible
                )
            }
            if (hitMarkerVisible) {
                HitMarkerOverlay(
                    damage = hitMarkerDamage,
                    isHeadshot = hitMarkerHeadshot,
                    eliminated = hitMarkerElim
                )
            }
            if (outOfAmmoFlash) {
                Text(
                    text = "لا توجد ذخيرة — أعد التلقيم",
                    color = DangerRed,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier
                        .offset(y = 36.dp)
                        .background(Color(0xCC0A0D0F), RoundedCornerShape(6.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }

        // 7. First-Person 3D Metallic Weapon + Two Gloved Hands (Bottom-Center, hidden inside sniper scope)
        if (!(scopeOpen && activeWeapon.isSniper)) {
            FirstPersonWeapon3DView(
                weapon = activeWeapon,
                recoil = animatedRecoil,
                muzzleFlash = muzzleFlash,
                reloading = reloading,
                boltCycling = boltCycling,
                shellProgress = shellProgress,
                crouching = effectiveCrouching,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 32.dp)
                    .size(width = 320.dp, height = 195.dp)
            )
        }

        // 8. Bottom-Center HP 200 / 200 Bar with White Heart Icon & Bright Green Fill
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .safeDrawingPadding()
                .padding(bottom = 6.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xCC0A0D0F))
                .border(1.4.dp, SteelBorder, RoundedCornerShape(16.dp))
                .padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF1F2933))
                    .border(1.5.dp, PureWhite.copy(alpha = 0.8f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Favorite, contentDescription = "الصحة", tint = PureWhite, modifier = Modifier.size(16.dp))
            }
            Column(modifier = Modifier.width(195.dp)) {
                Text(
                    text = "HP ${myPlayer.hp} / ${myPlayer.maxHp.coerceAtLeast(200L)}",
                    fontFamily = ChakraPetchFontFamily,
                    color = PureWhite,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(9.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color(0xFF12181D))
                        .border(1.dp, Color.Black, RoundedCornerShape(5.dp))
                ) {
                    val ratio = (myPlayer.hp.toFloat() / myPlayer.maxHp.coerceAtLeast(200L).toFloat()).coerceIn(0f, 1f)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(ratio)
                            .height(9.dp)
                            .background(if (ratio > 0.35f) Color(0xFF28E836) else DangerRed)
                    )
                }
            }
        }

        // 9. TOP-LEFT: Circular Gold-Bordered Minimap + Live Connection Pill + Compact Settings Gear
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .safeDrawingPadding()
                .padding(start = 10.dp, top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.Top
        ) {
            Column(
                horizontalAlignment = Alignment.Start,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                TacticalMinimap(
                    projectedTargets = evaluation.projectedAll,
                    cameraAzimuthDeg = effectiveAzimuth
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xCC0A0D0F))
                        .border(1.dp, if (hasCameraPermission) HealthGreen else DangerRed, RoundedCornerShape(8.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Wifi,
                        contentDescription = null,
                        tint = if (hasCameraPermission) HealthGreen else DangerRed,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = if (entryMode == ArenaEntryMode.CAMERA_SCAN) "مسح كاميرا" else if (myPlayer.inSafeArena) "GPS آمن" else "خارج الحدود",
                        color = if (entryMode == ArenaEntryMode.CAMERA_SCAN || myPlayer.inSafeArena) HealthGreen else DangerRed,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                // Compact kill feed directly under minimap status chip
                LeftKillFeedAndAlerts(events = matchEvents)
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("hud_settings_button")
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color(0xCC11161C))
                            .border(1.dp, TacticalGold.copy(alpha = 0.65f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Settings, contentDescription = "الإعدادات", tint = PureWhite, modifier = Modifier.size(18.dp))
                    }
                }
                IconButton(
                    onClick = onRequestPause,
                    enabled = !isFrozen,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("hud_stop_pause_button")
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(TacticalGold.copy(alpha = 0.25f))
                            .border(1.dp, TacticalGold, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Pause, contentDescription = "إيقاف مؤقت", tint = TacticalGold, modifier = Modifier.size(18.dp))
                    }
                }
                IconButton(
                    onClick = {
                        TacticalSfx.playPauseAlert(settings.sfxVolume > 0f)
                        onEmergencyStop()
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("hud_emergency_stop_button")
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(DangerRed.copy(alpha = 0.85f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Dangerous, contentDescription = "إيقاف طوارئ فوري", tint = PureWhite, modifier = Modifier.size(18.dp))
                    }
                }
                IconButton(
                    onClick = onExitMatch,
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(Color(0xB811161C)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = "مغادرة", tint = MutedSilver, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        // 10. TOP-CENTER: Blue/Red Scoreboard + Timer + Round + Registered Players/Rank
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .safeDrawingPadding()
                .padding(top = 0.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            TopScoreboardBanner(
                alphaScore = room.teamAlphaScore,
                bravoScore = room.teamBravoScore,
                remainingSeconds = secondsLeft.toLong(),
                currentRound = room.currentRound,
                totalRounds = room.totalRounds,
                globalStats = globalStats
            )
            if (entryMode == ArenaEntryMode.GPS_AR && !myPlayer.inSafeArena) {
                Surface(color = DangerRed.copy(alpha = 0.92f), shape = RoundedCornerShape(8.dp)) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = PureWhite, modifier = Modifier.size(14.dp))
                        Text(stringResource(id = R.string.arena_out_of_bounds), fontSize = 11.sp, color = PureWhite, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // 11. TOP-RIGHT: Gold-Bordered Weapon + Ammo Card with Circular Yellow Reload Button
        Column(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .safeDrawingPadding()
                .padding(end = 10.dp, top = 6.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            TopRightWeaponAmmoCard(
                weapon = activeWeapon,
                magAmmo = currentMag,
                reserveAmmo = currentReserve,
                reloading = reloading,
                activeSlot = activeSlot,
                onSwitchSlot = { onSwitchSlot(if (activeSlot == 1L) 2L else 1L) },
                onReload = {
                    if (!reloading && !boltCycling && currentReserve > 0L && currentMag < activeWeapon.magSize) {
                        reloading = true
                        TacticalSfx.playWeaponReload(activeWeapon.sfxProfile, settings.sfxVolume > 0f)
                        reloadTrigger += 1
                    }
                }
            )

            // Sensor Auto-Crouch Status Badge (green «انحناء نشط» when crouched)
            AnimatedVisibility(visible = effectiveCrouching, enter = fadeIn(), exit = fadeOut()) {
                Surface(
                    color = HealthGreen.copy(alpha = 0.92f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.2.dp, PureWhite.copy(alpha = 0.8f)),
                    modifier = Modifier.testTag("hud_crouch_active_badge")
                ) {
                    Text(
                        text = stringResource(id = R.string.crouch_active_badge),
                        color = ObsidianBlack,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Black,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }

        // 12. RIGHT SIDE: Scope/Aim Button (mid-upper right) ABOVE Large Round FIRE Button (bottom-right)
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .safeDrawingPadding()
                .padding(end = 18.dp, bottom = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Round Scope/Aim button matching reference screenshot
            Surface(
                color = if (scopeOpen) TacticalGold.copy(alpha = 0.35f) else Color(0xCC101419),
                shape = CircleShape,
                border = BorderStroke(2.dp, if (scopeOpen) TacticalGold else PureWhite.copy(alpha = 0.85f)),
                modifier = Modifier
                    .size(62.dp)
                    .clickable(enabled = !isFrozen && myPlayer.alive) { scopeOpen = !scopeOpen }
                    .testTag("hud_scope_button")
                    .semantics { contentDescription = "منظار التصويب" }
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.MyLocation,
                        contentDescription = null,
                        tint = if (scopeOpen) TacticalGold else PureWhite,
                        modifier = Modifier.size(26.dp)
                    )
                    Text(
                        text = if (activeWeapon.isSniper) "x${activeWeapon.scopeZoom.toInt()}" else "تصويب",
                        color = if (scopeOpen) TacticalGold else PureWhite,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black
                    )
                }
            }

            // Large Round Gold-Bordered FIRE Button with white bullet icon (press & hold for auto!)
            val fireSize = (88f * settings.buttonScale).coerceIn(76f, 108f).dp
            Box(
                modifier = Modifier
                    .size(fireSize)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            if (fireHeld) listOf(Color(0x99F59E0B), Color(0xDD1A1105))
                            else listOf(Color(0x55D4AF37), Color(0xDD0A0D0F))
                        )
                    )
                    .border(
                        width = if (fireHeld) 4.dp else 3.dp,
                        brush = Brush.sweepGradient(listOf(TacticalGold, Color(0xFFFFB300), Color(0xFFFFE57F), TacticalGold)),
                        shape = CircleShape
                    )
                    .pointerInput(activeWeapon.id, isFrozen, myPlayer.alive) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            if (!isFrozen && myPlayer.alive) {
                                fireHeld = true
                                executeSingleShot()
                            }
                            waitForUpOrCancellation()
                            fireHeld = false
                        }
                    }
                    .testTag("hud_fire_button")
                    .semantics { contentDescription = "إطلاق النار" },
                contentAlignment = Alignment.Center
            ) {
                if (reloading) {
                    Text("تلقيم..", color = TacticalGold, fontSize = 13.sp, fontWeight = FontWeight.Black)
                } else {
                    // Tilted white tactical bullet silhouette matching reference FIRE button
                    Canvas(modifier = Modifier.size(44.dp)) {
                        rotate(degrees = -42f) {
                            val w = size.width
                            val h = size.height
                            val bullet = Path().apply {
                                moveTo(w * 0.5f, h * 0.06f)
                                quadraticTo(w * 0.72f, h * 0.25f, w * 0.70f, h * 0.44f)
                                lineTo(w * 0.70f, h * 0.88f)
                                lineTo(w * 0.30f, h * 0.88f)
                                lineTo(w * 0.30f, h * 0.44f)
                                quadraticTo(w * 0.28f, h * 0.25f, w * 0.5f, h * 0.06f)
                                close()
                            }
                            drawPath(bullet, color = PureWhite)
                            drawLine(
                                color = Color(0xFF1F2933),
                                start = Offset(w * 0.30f, h * 0.76f),
                                end = Offset(w * 0.70f, h * 0.76f),
                                strokeWidth = 3.5f
                            )
                        }
                    }
                }
            }
        }

        // 13. BOTTOM-LEFT: Lightbulb Tip Pill + Compact Chat/Mic + Optional Fallback Crouch (only if enabled in Settings)
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .safeDrawingPadding()
                .padding(start = 12.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Honest sensor notice if auto-crouch sensors are unavailable
            if (!crouchSensor.sensorAvailable && settings.sensorCrouchEnabled) {
                Surface(
                    color = HudScrimDark,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, TacticalGold.copy(alpha = 0.5f))
                ) {
                    Text(
                        text = stringResource(id = R.string.crouch_sensor_unavailable),
                        color = TacticalGold,
                        fontSize = 10.sp,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            // Secondary crouch toggle shown ONLY if explicitly enabled in Settings as sensor fallback
            if (settings.fallbackCrouchToggleEnabled && !crouchSensor.sensorAvailable) {
                Surface(
                    color = if (fallbackCrouching) HealthGreen else HudButtonGlass,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, if (fallbackCrouching) PureWhite else SteelBorder),
                    modifier = Modifier
                        .height(48.dp)
                        .clickable { fallbackCrouching = !fallbackCrouching }
                        .testTag("hud_fallback_crouch_toggle")
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                        Text(
                            text = if (fallbackCrouching) "انحناء نشط" else "بديل الانحناء",
                            color = if (fallbackCrouching) ObsidianBlack else PureWhite,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                // Optional local-only mic button
                IconButton(
                    onClick = {
                        if (!hasMicPermission) micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        else onToggleVoiceMute(!myPlayer.voiceMuted)
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("hud_mic_button")
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(if (myPlayer.voiceMuted) HudButtonGlass else DarkEmerald)
                            .border(1.dp, if (myPlayer.voiceMuted) SteelBorder else HealthGreen, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (myPlayer.voiceMuted) Icons.Default.MicOff else Icons.Default.Mic,
                            contentDescription = "ميكروفون اختياري (محلي فقط)",
                            tint = if (micTelemetry.speaking && !myPlayer.voiceMuted) HealthGreen else PureWhite,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                // Room Text Chat Button
                IconButton(
                    onClick = { showChatOverlay = !showChatOverlay },
                    modifier = Modifier
                        .size(48.dp)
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
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(if (showChatOverlay) DarkEmerald else HudButtonGlass)
                                .border(1.dp, TacticalGold.copy(alpha = 0.7f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.ChatBubbleOutline, contentDescription = "شات الغرفة", tint = TacticalGold, modifier = Modifier.size(18.dp))
                        }
                    }
                }
                if (micActive) {
                    Box(
                        modifier = Modifier.width(5.dp).height(28.dp).background(HudScrimDark, RoundedCornerShape(3.dp)),
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height((28f * micTelemetry.levelRms * 4f).coerceIn(4f, 28f).dp)
                                .background(if (micTelemetry.speaking) HealthGreen else TacticalGold, RoundedCornerShape(3.dp))
                        )
                    }
                }
            }

            // Reference-matched bottom-left lightbulb tip pill
            if (settings.showHudTips) {
                val tip = CombatEngine.tutorialTips[tipIndex % CombatEngine.tutorialTips.size]
                BottomLeftTipPill(
                    tip = tip,
                    onNextTip = { tipIndex = (tipIndex + 1) % CombatEngine.tutorialTips.size },
                    onOpenTutorial = {
                        tutorialStep = tipIndex
                        tutorialVisible = true
                    },
                    onHideTips = onHideHudTips
                )
            }
        }

        // 14. Overlays (Pause / Emergency Stop / Eliminated / Finished / Chat / 10-Step Tutorial)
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
                subtitle = "الأزرق ${room.teamAlphaScore} • الأحمر ${room.teamBravoScore}  |  إقصاءاتك: ${myPlayer.eliminations}  |  الضرر: ${myPlayer.damageDealt}",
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

        InteractiveTutorialOverlay(
            visible = tutorialVisible,
            stepIndex = tutorialStep,
            tips = CombatEngine.tutorialTips,
            onStepChange = { tutorialStep = it },
            onDismiss = {
                tutorialVisible = false
                onCompleteTutorial()
            }
        )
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
    val providerRef = remember { mutableStateOf<ProcessCameraProvider?>(null) }
    DisposableEffect(lifecycleOwner) {
        val future = ProcessCameraProvider.getInstance(context)
        val executor = ContextCompat.getMainExecutor(context)
        var disposed = false
        future.addListener({
            if (disposed) return@addListener
            try {
                val cameraProvider = future.get()
                providerRef.value = cameraProvider
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview)
            } catch (_: Exception) {
            }
        }, executor)
        onDispose {
            disposed = true
            try {
                providerRef.value?.unbindAll()
                providerRef.value = null
            } catch (_: Exception) {
            }
        }
    }
    AndroidView(factory = { previewView }, modifier = modifier)
}

@Composable
private fun AimReticle(sizeScale: Float, targeted: Boolean, hitActive: Boolean) {
    val s = (28f * sizeScale).dp
    Canvas(modifier = Modifier.size(s)) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val gap = size.minDimension * 0.22f
        val arm = size.minDimension * 0.45f
        val col = when {
            hitActive -> DangerRed
            targeted -> Color(0xFFFF4D4D)
            else -> PureWhite
        }
        drawCircle(col, radius = 2.6f, center = Offset(cx, cy))
        drawLine(col, Offset(cx - arm, cy), Offset(cx - gap, cy), strokeWidth = 2.6f, cap = StrokeCap.Round)
        drawLine(col, Offset(cx + gap, cy), Offset(cx + arm, cy), strokeWidth = 2.6f, cap = StrokeCap.Round)
        drawLine(col, Offset(cx, cy - arm), Offset(cx, cy - gap), strokeWidth = 2.6f, cap = StrokeCap.Round)
        drawLine(col, Offset(cx, cy + gap), Offset(cx, cy + arm), strokeWidth = 2.6f, cap = StrokeCap.Round)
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
