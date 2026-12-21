package com.example

import android.Manifest
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.ar.ArCoreHelper
import com.example.ar.GpsReading
import com.example.ar.checkGpsHardwareStatus
import com.example.ar.observeForegroundLocation
import com.example.data.model.ArenaEntryMode
import com.example.data.model.MovementMode
import com.example.data.model.PlayerPresenceStatus
import com.example.data.model.RoomPlayer
import com.example.data.model.UiState
import com.example.data.preferences.SettingsRepository
import com.example.data.repository.BattleRepository
import com.example.ui.auth.AuthGateScreen
import com.example.ui.auth.RegisterProfileScreen
import com.example.ui.auth.signOutSafely
import com.example.ui.lobby.FriendsScreen
import com.example.ui.lobby.FutureUpdatesScreen
import com.example.ui.lobby.HomeLobbyScreen
import com.example.ui.lobby.InvitesInboxScreen
import com.example.ui.match.ArBattleScreen
import com.example.ui.match.CameraScanCalibrationScreen
import com.example.ui.match.CreateRoomScreen
import com.example.ui.match.JoinRoomScreen
import com.example.ui.match.ModeSelectScreen
import com.example.ui.match.RoomLobbyScreen
import com.example.ui.match.SharedArCalibrationScreen
import com.example.ui.profile.ProfileCustomizationScreen
import com.example.ui.profile.SettingsScreen
import com.example.ui.profile.StatsScreen
import com.example.ui.profile.WeaponsArsenalScreen
import com.example.ui.theme.ArBattleTheme
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.PureWhite
import com.example.ui.theme.TacticalGold
import com.example.viewmodel.AppScreen
import com.example.viewmodel.BattleViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Mandatory landscape-only lock for RIFT ARENA
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        enableEdgeToEdge()

        // Immersive sticky fullscreen bars for unobstructed AR view
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())

        setContent {
            ArBattleTheme {
                ArBattleRoot()
            }
        }
    }
}

@Composable
private fun ArBattleRoot() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth -> currentUser = auth.currentUser }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthGateScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        key(user.uid) {
            AuthenticatedBattleShell(currentUserId = user.uid)
        }
    }
}

@Composable
private fun AuthenticatedBattleShell(currentUserId: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: BattleViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                BattleViewModel(
                    repository = BattleRepository(db),
                    settingsRepository = SettingsRepository(app.applicationContext),
                    currentUserId = currentUserId
                )
            }
        }
    )

    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val friendsState by viewModel.friendsState.collectAsStateWithLifecycle()
    val invitesState by viewModel.invitesState.collectAsStateWithLifecycle()
    val sentInvites by viewModel.sentInvites.collectAsStateWithLifecycle()
    val historyState by viewModel.matchHistoryState.collectAsStateWithLifecycle()
    val myRoomsState by viewModel.myRoomsState.collectAsStateWithLifecycle()
    val friendStatuses by viewModel.friendStatuses.collectAsStateWithLifecycle()

    val screen by viewModel.currentScreen.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val selectedMode by viewModel.selectedMode.collectAsStateWithLifecycle()
    val selectedFormation by viewModel.selectedFormation.collectAsStateWithLifecycle()
    val selectedEntryMode by viewModel.selectedEntryMode.collectAsStateWithLifecycle()
    val roundMinutes by viewModel.selectedRoundMinutes.collectAsStateWithLifecycle()
    val totalRounds by viewModel.selectedTotalRounds.collectAsStateWithLifecycle()
    val activeRoom by viewModel.activeRoom.collectAsStateWithLifecycle()
    val activeRoomCode by viewModel.activeRoomCode.collectAsStateWithLifecycle()
    val roomPlayers by viewModel.roomPlayers.collectAsStateWithLifecycle()
    val ammoCrates by viewModel.ammoCrates.collectAsStateWithLifecycle()
    val matchEvents by viewModel.matchEvents.collectAsStateWithLifecycle()
    val comboState by viewModel.comboState.collectAsStateWithLifecycle()
    val globalStats by viewModel.globalStats.collectAsStateWithLifecycle()
    val chatMessages by viewModel.chatMessages.collectAsStateWithLifecycle()
    val banner by viewModel.bannerMessage.collectAsStateWithLifecycle()
    val usernameError by viewModel.usernameError.collectAsStateWithLifecycle()
    val searchResult by viewModel.searchResult.collectAsStateWithLifecycle()
    val searchFeedback by viewModel.searchFeedback.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

    var arStatus by remember(context) { mutableStateOf(ArCoreHelper.checkAvailability(context)) }
    LaunchedEffect(arStatus.checking) {
        if (arStatus.checking) {
            repeat(5) {
                delay(400L)
                val updated = ArCoreHelper.checkAvailability(context)
                arStatus = updated
                if (!updated.checking) return@LaunchedEffect
            }
        }
    }

    var gpsHwStatus by remember(context) { mutableStateOf(checkGpsHardwareStatus(context)) }
    var hasLocationPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        )
    }
    val locationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { map ->
        hasLocationPermission = map[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            map[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        gpsHwStatus = checkGpsHardwareStatus(context)
    }

    // Real-time online/offline/in-room/in-match presence & hardware refresh on resume
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, screen, activeRoom?.roomCode) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    gpsHwStatus = checkGpsHardwareStatus(context)
                    hasLocationPermission = gpsHwStatus.hasFinePermission || gpsHwStatus.hasCoarsePermission
                    arStatus = ArCoreHelper.checkAvailability(context)
                    val targetPresence = when {
                        screen == AppScreen.AR_BATTLE -> PlayerPresenceStatus.IN_MATCH
                        activeRoom != null -> PlayerPresenceStatus.IN_ROOM
                        else -> PlayerPresenceStatus.ONLINE
                    }
                    viewModel.updatePresence(targetPresence)
                }
                Lifecycle.Event.ON_STOP -> {
                    viewModel.updatePresence(PlayerPresenceStatus.OFFLINE)
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(screen, activeRoom?.roomCode) {
        val targetPresence = when {
            screen == AppScreen.AR_BATTLE -> PlayerPresenceStatus.IN_MATCH
            activeRoom != null -> PlayerPresenceStatus.IN_ROOM
            else -> PlayerPresenceStatus.ONLINE
        }
        viewModel.updatePresence(targetPresence)
    }

    // Foreground GPS is active on room creation, join verification, invites acceptance, lobby calibration, or active AR match
    val needsGps = screen == AppScreen.CREATE_ROOM ||
        screen == AppScreen.JOIN_ROOM ||
        screen == AppScreen.INVITES ||
        screen == AppScreen.ROOM_LOBBY ||
        screen == AppScreen.AR_BATTLE
    var latestGps by remember { mutableStateOf<GpsReading?>(null) }
    LaunchedEffect(needsGps, hasLocationPermission) {
        if (needsGps && hasLocationPermission) {
            observeForegroundLocation(context, enabled = true).collect { fix ->
                latestGps = fix
                if (fix.hasFix && (screen == AppScreen.ROOM_LOBBY || screen == AppScreen.AR_BATTLE)) {
                    viewModel.syncLocationInArena(fix.lat, fix.lng, fix.accuracyMeters.toDouble())
                }
            }
        }
    }

    LaunchedEffect(banner) {
        if (banner != null) {
            delay(3200L)
            viewModel.clearBanner()
        }
    }

    val doSignOut = {
        viewModel.leaveRoom()
        signOutSafely(credentialManager, scope)
    }

    BackHandler(enabled = screen != AppScreen.HOME) {
        viewModel.navigateBack()
    }

    Box(modifier = Modifier.fillMaxSize().background(ObsidianBlack)) {
        when (val pState = profileState) {
            is UiState.Loading -> {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(color = TacticalGold)
                    Text("جاري تحميل ملف المحارب...", color = PureWhite, style = MaterialTheme.typography.bodyLarge)
                }
            }

            is UiState.Error -> {
                Column(
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(pState.message, color = PureWhite, style = MaterialTheme.typography.titleMedium)
                    Surface(
                        color = CharcoalSurface,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, TacticalGold),
                        modifier = Modifier.clickable { doSignOut() }
                    ) {
                        Text("إعادة تسجيل الدخول", color = TacticalGold, modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp))
                    }
                }
            }

            is UiState.Success -> {
                val profile = pState.data
                if (profile == null) {
                    RegisterProfileScreen(
                        isBusy = isBusy,
                        usernameError = usernameError,
                        onRegister = { name, av, fr, col, mode ->
                            viewModel.registerProfile(name, av, fr, col, mode)
                        },
                        onSignOut = doSignOut,
                        onClearError = { viewModel.clearUsernameError() }
                    )
                } else {
                    LaunchedEffect(profile.userId) {
                        viewModel.refreshGlobalPlayerStats(force = false)
                    }
                    val friends = (friendsState as? UiState.Success)?.data ?: emptyList()
                    val invites = (invitesState as? UiState.Success)?.data ?: emptyList()
                    val history = (historyState as? UiState.Success)?.data ?: emptyList()
                    val myRooms = (myRoomsState as? UiState.Success)?.data ?: emptyList()
                    val myRoomPlayer = roomPlayers.firstOrNull { it.playerUid == currentUserId }

                    when (screen) {
                        AppScreen.HOME -> HomeLobbyScreen(
                            profile = profile,
                            pendingInvitesCount = invites.size,
                            globalStats = globalStats,
                            arSupportLabel = arStatus.messageAr,
                            arCompatible = arStatus.installed,
                            onNavigate = { viewModel.navigate(it) }
                        )

                        AppScreen.MODE_SELECT -> ModeSelectScreen(
                            selectedMode = selectedMode,
                            selectedFormation = selectedFormation,
                            roundMinutes = roundMinutes,
                            totalRounds = totalRounds,
                            movementMode = settings.movementMode,
                            onConfigChange = { m, f, min, r -> viewModel.setMatchConfig(m, f, min, r) },
                            onMovementModeChange = { mode -> viewModel.updateSettings { it.copy(movementMode = mode) } },
                            onCreatePrivateRoom = { viewModel.navigate(AppScreen.CREATE_ROOM) },
                            onJoinRoomByCode = { viewModel.navigate(AppScreen.JOIN_ROOM) },
                            onBack = { viewModel.navigate(AppScreen.HOME) }
                        )

                        AppScreen.CREATE_ROOM -> CreateRoomScreen(
                            mode = selectedMode,
                            formation = selectedFormation,
                            roundMinutes = roundMinutes,
                            totalRounds = totalRounds,
                            entryMode = selectedEntryMode,
                            gpsFix = latestGps,
                            gpsHwStatus = gpsHwStatus,
                            hasLocationPermission = hasLocationPermission,
                            isBusy = isBusy,
                            onEntryModeChange = { viewModel.setEntryMode(it) },
                            onRequestLocationPermission = {
                                locationLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                            },
                            onCreate = { name, radius, mode ->
                                viewModel.createRoom(
                                    host = profile,
                                    roomName = name,
                                    arenaLat = if (latestGps?.hasFix == true) latestGps?.lat ?: 0.0 else 0.0,
                                    arenaLng = if (latestGps?.hasFix == true) latestGps?.lng ?: 0.0 else 0.0,
                                    radiusMeters = radius,
                                    entryMode = mode,
                                    gpsAccuracyMeters = latestGps?.accuracyMeters?.toDouble() ?: 0.0
                                )
                            },
                            onBack = { viewModel.navigate(AppScreen.HOME) }
                        )

                        AppScreen.JOIN_ROOM -> JoinRoomScreen(
                            myRooms = myRooms,
                            gpsFix = latestGps,
                            gpsHwStatus = gpsHwStatus,
                            hasLocationPermission = hasLocationPermission,
                            isBusy = isBusy,
                            onRequestLocationPermission = {
                                locationLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                            },
                            onJoin = { code ->
                                viewModel.joinRoom(
                                    code,
                                    profile,
                                    if (latestGps?.hasFix == true) latestGps?.lat ?: 0.0 else 0.0,
                                    if (latestGps?.hasFix == true) latestGps?.lng ?: 0.0 else 0.0,
                                    latestGps?.accuracyMeters?.toDouble() ?: 0.0
                                )
                            },
                            onBack = { viewModel.navigate(AppScreen.HOME) }
                        )

                        AppScreen.ROOM_LOBBY -> {
                            val room = activeRoom
                            if (room == null) {
                                if (activeRoomCode != null) {
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                            CircularProgressIndicator(color = TacticalGold)
                                            Text("جاري مزامنة بيانات الغرفة...", color = PureWhite, style = MaterialTheme.typography.bodyLarge)
                                        }
                                    }
                                } else {
                                    LaunchedEffect(Unit) { viewModel.navigate(AppScreen.HOME) }
                                }
                            } else {
                                RoomLobbyScreen(
                                    room = room,
                                    players = roomPlayers,
                                    myUid = currentUserId,
                                    arStatus = arStatus,
                                    gpsFix = latestGps,
                                    chatMessages = chatMessages,
                                    onSendChatMessage = { text -> viewModel.sendChatMessage(profile, text) },
                                    onToggleMicMuted = { muted -> viewModel.toggleVoiceMute(muted) },
                                    onToggleReady = { viewModel.toggleReady(it) },
                                    onAssignTeam = { uid, team -> viewModel.assignTeam(uid, team) },
                                    onCalibrateArena = { lat, lng, rad, anchor ->
                                        viewModel.calibrateArena(lat, lng, rad, anchor)
                                    },
                                    onOpenSharedArCalibration = { viewModel.openSharedArCalibration() },
                                    onOpenCameraScan = { viewModel.navigate(AppScreen.CAMERA_SCAN) },
                                    onSwitchEntryMode = { mode -> viewModel.switchRoomEntryMode(mode) },
                                    onMissingGpsWarning = {
                                        viewModel.showBanner("يرجى تفعيل إذن الموقع (GPS) وانتظار التقاط الإحداثيات قبل المعايرة.")
                                    },
                                    onOpenFriendsInvite = { viewModel.navigate(AppScreen.FRIENDS) },
                                    onStartMatch = { viewModel.startMatch() },
                                    onLeave = { viewModel.leaveRoom() }
                                )
                            }
                        }

                        AppScreen.SHARED_AR_CALIBRATION -> {
                            val room = activeRoom
                            if (room == null) {
                                if (activeRoomCode != null) {
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        CircularProgressIndicator(color = TacticalGold)
                                    }
                                } else {
                                    LaunchedEffect(Unit) { viewModel.navigate(AppScreen.HOME) }
                                }
                            } else {
                                SharedArCalibrationScreen(
                                    room = room,
                                    isHost = room.hostUid == currentUserId,
                                    onConfirmCalibration = { method, anchorId, anchorState, tagId, depthSup, ready ->
                                        viewModel.confirmSharedArCalibration(
                                            calibrationMethod = method,
                                            cloudAnchorId = anchorId,
                                            cloudAnchorState = anchorState,
                                            aprilTagId = tagId,
                                            depthSupported = depthSup,
                                            sharedOriginReady = ready,
                                            returnToLobby = true
                                        )
                                    },
                                    onBack = { viewModel.navigate(AppScreen.ROOM_LOBBY) }
                                )
                            }
                        }

                        AppScreen.CAMERA_SCAN -> {
                            val room = activeRoom
                            if (room == null) {
                                if (activeRoomCode != null) {
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        CircularProgressIndicator(color = TacticalGold)
                                    }
                                } else {
                                    LaunchedEffect(Unit) { viewModel.navigate(AppScreen.HOME) }
                                }
                            } else {
                                CameraScanCalibrationScreen(
                                    room = room,
                                    players = roomPlayers,
                                    isBusy = isBusy,
                                    onConfirmCalibration = { w, d, markers ->
                                        viewModel.confirmCameraScanArena(w, d, markers)
                                    },
                                    onBack = { viewModel.navigate(AppScreen.ROOM_LOBBY) }
                                )
                            }
                        }

                        AppScreen.AR_BATTLE -> {
                            val room = activeRoom
                            if (room == null) {
                                if (activeRoomCode != null) {
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        CircularProgressIndicator(color = TacticalGold)
                                    }
                                } else {
                                    LaunchedEffect(Unit) { viewModel.navigate(AppScreen.HOME) }
                                }
                            } else {
                                val fallbackPlayer = myRoomPlayer ?: RoomPlayer(
                                    playerUid = currentUserId,
                                    roomHostUid = room.hostUid,
                                    username = profile.username,
                                    avatarId = profile.avatarId,
                                    primaryWeaponId = profile.primaryWeaponId,
                                    secondaryWeaponId = profile.secondaryWeaponId,
                                    movementMode = settings.movementMode.wireValue
                                )
                                ArBattleScreen(
                                    room = room,
                                    players = roomPlayers,
                                    myPlayer = fallbackPlayer,
                                    ammoCrates = ammoCrates,
                                    matchEvents = matchEvents,
                                    comboState = comboState,
                                    settings = settings,
                                    arStatus = arStatus,
                                    onFire = { target, hitZone, dist, shotId, azDeg, trackSrc, onOut, onHit ->
                                        viewModel.fireActiveWeapon(
                                            myPlayer = fallbackPlayer,
                                            targetPlayer = target,
                                            hitZone = hitZone,
                                            distanceMeters = dist,
                                            shotId = shotId,
                                            shooterAzimuthDeg = azDeg,
                                            trackingSource = trackSrc,
                                            onOutOfAmmo = onOut,
                                            onHitConfirmed = onHit
                                        )
                                    },
                                    onReload = { viewModel.reloadActiveWeapon(fallbackPlayer) },
                                    onSwitchSlot = { viewModel.switchWeaponSlot(it) },
                                    onCrouchChanged = { crouching -> viewModel.setCrouching(crouching) },
                                    onClaimAmmoCrate = { crate -> viewModel.claimAmmoCrate(crate, fallbackPlayer) },
                                    onToggleVoiceMute = { muted -> viewModel.toggleVoiceMute(muted) },
                                    onMicSpeakingChanged = { speaking -> viewModel.updateMicSpeaking(speaking) },
                                    onSyncSpatialPose = { heading ->
                                        viewModel.syncSpatialPose(heading, arStatus.wireCode)
                                    },
                                    onSyncFullSharedPose = { sx, sy, sz, qx, qy, qz, qw, heading, trackState, trackConf, occluded, statusStr ->
                                        viewModel.syncSharedPoseInArena(
                                            sharedX = sx,
                                            sharedY = sy,
                                            sharedZ = sz,
                                            sharedQx = qx,
                                            sharedQy = qy,
                                            sharedQz = qz,
                                            sharedQw = qw,
                                            headingDeg = heading,
                                            trackingState = trackState,
                                            trackingConfidence = trackConf,
                                            depthOccluded = occluded,
                                            arStatus = statusStr
                                        )
                                    },
                                    chatMessages = chatMessages,
                                    onSendChatMessage = { text -> viewModel.sendChatMessage(profile, text) },
                                    onCompleteTutorial = { viewModel.completeTutorial() },
                                    onHideHudTips = { viewModel.setShowHudTips(false) },
                                    onOpenSettings = { viewModel.navigate(AppScreen.SETTINGS) },
                                    onRequestPause = { viewModel.requestGlobalPause(fallbackPlayer) },
                                    onEmergencyStop = { viewModel.triggerEmergencyStop(fallbackPlayer) },
                                    onResume = { viewModel.resumeMatch() },
                                    onAdvanceRound = { alphaWon -> viewModel.advanceRoundOrFinish(alphaWon, fallbackPlayer) },
                                    onExitMatch = { viewModel.leaveRoom() }
                                )
                            }
                        }

                        AppScreen.WEAPONS -> WeaponsArsenalScreen(
                            primaryWeaponId = profile.primaryWeaponId,
                            secondaryWeaponId = profile.secondaryWeaponId,
                            onEquip = { p, s -> viewModel.equipWeapons(p, s) },
                            onBack = { viewModel.navigate(AppScreen.HOME) }
                        )

                        AppScreen.FRIENDS -> {
                            LaunchedEffect(friends) {
                                viewModel.refreshFriendStatuses(friends.map { it.friendUid })
                            }
                            FriendsScreen(
                                myProfile = profile,
                                friends = friends,
                                incomingInvites = invites,
                                sentInvites = sentInvites,
                                friendStatuses = friendStatuses,
                                searchResult = searchResult,
                                searchFeedback = searchFeedback,
                                onSearch = { viewModel.searchFriend(it) },
                                onAddFriend = { uid -> viewModel.sendFriendRequest(profile, uid) },
                                onRespondInvite = { inv, accept ->
                                    viewModel.respondInvite(
                                        inv,
                                        accept,
                                        profile,
                                        if (latestGps?.hasFix == true) latestGps?.lat ?: 0.0 else 0.0,
                                        if (latestGps?.hasFix == true) latestGps?.lng ?: 0.0 else 0.0,
                                        latestGps?.accuracyMeters?.toDouble() ?: 0.0
                                    )
                                },
                                onRemoveFriend = { uid -> viewModel.removeFriend(uid) },
                                onInviteFriendToRoom = if (activeRoom != null) {
                                    { fUid -> viewModel.sendRoomInvite(profile, fUid) }
                                } else null,
                                onBack = {
                                    if (activeRoom != null) viewModel.navigate(AppScreen.ROOM_LOBBY)
                                    else viewModel.navigate(AppScreen.HOME)
                                }
                            )
                        }

                        AppScreen.INVITES -> InvitesInboxScreen(
                            invites = invites,
                            onRespond = { inv, accept ->
                                viewModel.respondInvite(
                                    inv,
                                    accept,
                                    profile,
                                    if (latestGps?.hasFix == true) latestGps?.lat ?: 0.0 else 0.0,
                                    if (latestGps?.hasFix == true) latestGps?.lng ?: 0.0 else 0.0,
                                    latestGps?.accuracyMeters?.toDouble() ?: 0.0
                                )
                            },
                            onBack = { viewModel.navigate(AppScreen.HOME) }
                        )

                        AppScreen.PROFILE -> ProfileCustomizationScreen(
                            profile = profile,
                            isBusy = isBusy,
                            onSave = { av, fr, col, mode -> viewModel.saveCustomization(av, fr, col, mode) },
                            onSignOut = doSignOut,
                            onBack = { viewModel.navigate(AppScreen.HOME) }
                        )

                        AppScreen.STATS -> StatsScreen(
                            profile = profile,
                            history = history,
                            onBack = { viewModel.navigate(AppScreen.HOME) }
                        )

                        AppScreen.SETTINGS -> SettingsScreen(
                            settings = settings,
                            onUpdate = { viewModel.updateSettings(it) },
                            onReplayTutorial = {
                                viewModel.resetTutorial()
                                viewModel.showBanner("سيظهر الدليل التفاعلي (10 خطوات) عند دخول المباراة")
                            },
                            onBack = {
                                if (activeRoom != null) viewModel.navigate(AppScreen.AR_BATTLE)
                                else viewModel.navigate(AppScreen.HOME)
                            }
                        )

                        AppScreen.UPDATES -> FutureUpdatesScreen(
                            onBack = { viewModel.navigate(AppScreen.HOME) }
                        )
                    }
                }
            }
        }

        // Global Tactical Toast Banner
        AnimatedVisibility(
            visible = banner != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 14.dp)
        ) {
            Surface(
                color = CharcoalSurface.copy(alpha = 0.96f),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.5.dp, TacticalGold),
                modifier = Modifier.clickable { viewModel.clearBanner() }
            ) {
                Text(
                    text = banner ?: "",
                    style = MaterialTheme.typography.labelLarge,
                    color = PureWhite,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                )
            }
        }
    }
}
