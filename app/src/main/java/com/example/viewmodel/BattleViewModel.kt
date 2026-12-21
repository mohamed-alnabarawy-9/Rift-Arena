package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.AmmoCrate
import com.example.data.model.FriendEntry
import com.example.data.model.GameMode
import com.example.data.model.GameRoom
import com.example.data.model.GameSettings
import com.example.data.model.GlobalPlayerStats
import com.example.data.model.Invite
import com.example.data.model.MatchEvent
import com.example.data.model.MatchHistoryEntry
import com.example.data.model.MovementMode
import com.example.data.model.PlayerCard
import com.example.data.model.RoomChatMessage
import com.example.data.model.RoomPlayer
import com.example.data.model.RoomStatus
import com.example.data.model.TeamFormation
import com.example.data.model.TeamSide
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.model.WeaponsCatalog
import com.example.data.preferences.SettingsRepository
import com.example.data.repository.BattleRepository
import com.example.data.repository.GameRulesMath
import com.example.data.repository.UsernameTakenException
import com.example.game.CombatEngine
import com.example.game.ComboSnapshot
import com.example.game.HitDiagnosticRecord
import com.example.game.HitZone
import com.example.game.CombatEngine.ShotDeduplicator
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

import com.example.data.model.ArenaEntryMode
import com.example.data.model.PlayerPresenceStatus
import com.example.data.model.ScannedMarker
import kotlinx.coroutines.flow.onEach

enum class AppScreen {
    HOME,
    MODE_SELECT,
    CREATE_ROOM,
    JOIN_ROOM,
    ROOM_LOBBY,
    SHARED_AR_CALIBRATION,
    CAMERA_SCAN,
    AR_BATTLE,
    WEAPONS,
    FRIENDS,
    INVITES,
    PROFILE,
    STATS,
    SETTINGS,
    UPDATES
}

class BattleViewModel(
    private val repository: BattleRepository,
    private val settingsRepository: SettingsRepository,
    val currentUserId: String
) : ViewModel() {

    private val _currentScreen = MutableStateFlow(AppScreen.HOME)
    val currentScreen: StateFlow<AppScreen> = _currentScreen.asStateFlow()

    private val _selectedMode = MutableStateFlow(GameMode.TEAM_BATTLE)
    val selectedMode: StateFlow<GameMode> = _selectedMode.asStateFlow()

    private val _selectedFormation = MutableStateFlow(TeamFormation.ONE_V_ONE)
    val selectedFormation: StateFlow<TeamFormation> = _selectedFormation.asStateFlow()

    private val _selectedRoundMinutes = MutableStateFlow(3)
    val selectedRoundMinutes: StateFlow<Int> = _selectedRoundMinutes.asStateFlow()

    private val _selectedTotalRounds = MutableStateFlow(4)
    val selectedTotalRounds: StateFlow<Int> = _selectedTotalRounds.asStateFlow()

    private val _bannerMessage = MutableStateFlow<String?>(null)
    val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

    private val _usernameError = MutableStateFlow<String?>(null)
    val usernameError: StateFlow<String?> = _usernameError.asStateFlow()

    private val _searchResult = MutableStateFlow<PlayerCard?>(null)
    val searchResult: StateFlow<PlayerCard?> = _searchResult.asStateFlow()

    private val _searchFeedback = MutableStateFlow<String?>(null)
    val searchFeedback: StateFlow<String?> = _searchFeedback.asStateFlow()

    private val _activeRoomCode = MutableStateFlow<String?>(null)
    val activeRoomCode: StateFlow<String?> = _activeRoomCode.asStateFlow()

    private val _activeRoom = MutableStateFlow<GameRoom?>(null)
    val activeRoom: StateFlow<GameRoom?> = _activeRoom.asStateFlow()

    private val _roomPlayers = MutableStateFlow<List<RoomPlayer>>(emptyList())
    val roomPlayers: StateFlow<List<RoomPlayer>> = _roomPlayers.asStateFlow()

    private val _ammoCrates = MutableStateFlow<List<AmmoCrate>>(emptyList())
    val ammoCrates: StateFlow<List<AmmoCrate>> = _ammoCrates.asStateFlow()

    private val _matchEvents = MutableStateFlow<List<MatchEvent>>(emptyList())
    val matchEvents: StateFlow<List<MatchEvent>> = _matchEvents.asStateFlow()

    private val _chatMessages = MutableStateFlow<List<RoomChatMessage>>(emptyList())
    val chatMessages: StateFlow<List<RoomChatMessage>> = _chatMessages.asStateFlow()

    private val _friendStatuses = MutableStateFlow<Map<String, String>>(emptyMap())
    val friendStatuses: StateFlow<Map<String, String>> = _friendStatuses.asStateFlow()

    private val _globalStats = MutableStateFlow(GlobalPlayerStats())
    val globalStats: StateFlow<GlobalPlayerStats> = _globalStats.asStateFlow()

    private val _lastHitDiagnostic = MutableStateFlow<HitDiagnosticRecord?>(null)
    val lastHitDiagnostic: StateFlow<HitDiagnosticRecord?> = _lastHitDiagnostic.asStateFlow()

    private val _comboState = MutableStateFlow(ComboSnapshot())
    val comboState: StateFlow<ComboSnapshot> = _comboState.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _selectedEntryMode = MutableStateFlow(ArenaEntryMode.SHARED_AR)
    val selectedEntryMode: StateFlow<ArenaEntryMode> = _selectedEntryMode.asStateFlow()
    private var lastSharedPoseSyncMs: Long = 0L

    private val _sentInvites = MutableStateFlow<List<Invite>>(emptyList())
    val sentInvites: StateFlow<List<Invite>> = _sentInvites.asStateFlow()

    private val shotDeduplicator = ShotDeduplicator()
    private val comboTracker = CombatEngine.ComboTracker()
    private var globalStatsRefreshRequested = false
    private var roomListenersJob: Job? = null
    private var pauseFinalizeJob: Job? = null
    private var friendStatusJob: Job? = null
    private var sentInvitesJob: Job? = null

    init {
        startSentInviteSync()
    }

    private fun startSentInviteSync() {
        sentInvitesJob?.cancel()
        sentInvitesJob = viewModelScope.launch {
            repository.observeSentInvites(currentUserId)
                .catch { emitOrRethrow(it) }
                .collect { list ->
                    _sentInvites.value = list
                    // Auto-materialize accepted friend requests into the sender's friends list!
                    list.filter { it.type == "FRIEND_REQUEST" && it.status == "ACCEPTED" }
                        .forEach { accepted ->
                            if (accepted.toUid.isNotBlank()) {
                                repository.ensureFriendEntry(accepted.toUid)
                            }
                        }
                }
        }
    }

    val settings: StateFlow<GameSettings> = settingsRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), GameSettings())

    val profileState: StateFlow<UiState<UserProfile?>> = repository.observeProfile(currentUserId)
        .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
        .catch { error -> emitOrRethrow(error)?.let { emit(UiState.Error(it)) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val friendsState: StateFlow<UiState<List<FriendEntry>>> = repository.observeFriends(currentUserId)
        .map<List<FriendEntry>, UiState<List<FriendEntry>>> { UiState.Success(it) }
        .catch { error -> emitOrRethrow(error)?.let { emit(UiState.Error(it)) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val invitesState: StateFlow<UiState<List<Invite>>> = repository.observeIncomingInvites(currentUserId)
        .map<List<Invite>, UiState<List<Invite>>> { UiState.Success(it) }
        .catch { error -> emitOrRethrow(error)?.let { emit(UiState.Error(it)) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val matchHistoryState: StateFlow<UiState<List<MatchHistoryEntry>>> = repository.observeMatchHistory(currentUserId)
        .map<List<MatchHistoryEntry>, UiState<List<MatchHistoryEntry>>> { UiState.Success(it) }
        .catch { error -> emitOrRethrow(error)?.let { emit(UiState.Error(it)) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val myRoomsState: StateFlow<UiState<List<GameRoom>>> = repository.observeMyRooms(currentUserId)
        .map<List<GameRoom>, UiState<List<GameRoom>>> { UiState.Success(it) }
        .catch { error -> emitOrRethrow(error)?.let { emit(UiState.Error(it)) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    private fun emitOrRethrow(error: Throwable): String? {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        return (firestoreError ?: error).localizedMessage ?: "حدث خطأ في الاتصال بالخادم"
    }

    fun navigate(screen: AppScreen) {
        _currentScreen.value = screen
    }

    fun navigateBack() {
        when (_currentScreen.value) {
            AppScreen.HOME -> Unit
            AppScreen.CAMERA_SCAN -> _currentScreen.value = AppScreen.ROOM_LOBBY
            AppScreen.AR_BATTLE -> _currentScreen.value = AppScreen.ROOM_LOBBY
            AppScreen.ROOM_LOBBY -> _currentScreen.value = AppScreen.HOME
            else -> _currentScreen.value = AppScreen.HOME
        }
    }

    fun setEntryMode(mode: ArenaEntryMode) {
        _selectedEntryMode.value = mode
    }

    fun updatePresence(status: PlayerPresenceStatus) {
        viewModelScope.launch { repository.updatePresence(status) }
    }

    fun clearBanner() {
        _bannerMessage.value = null
    }

    fun showBanner(message: String) {
        _bannerMessage.value = message
    }

    fun setMatchConfig(
        mode: GameMode? = null,
        formation: TeamFormation? = null,
        roundMinutes: Int? = null,
        totalRounds: Int? = null
    ) {
        mode?.let {
            _selectedMode.value = it
            if (_selectedFormation.value.mode != it) {
                _selectedFormation.value = if (it == GameMode.TEAM_BATTLE) TeamFormation.ONE_V_ONE else TeamFormation.BR_SOLO
            }
        }
        formation?.let { _selectedFormation.value = it }
        roundMinutes?.let { _selectedRoundMinutes.value = it }
        totalRounds?.let { _selectedTotalRounds.value = it }
    }

    fun updateSettings(transform: (GameSettings) -> GameSettings) {
        viewModelScope.launch { settingsRepository.updateSettings(transform) }
    }

    fun completeTutorial() {
        updateSettings { it.copy(tutorialCompleted = true) }
    }

    fun resetTutorial() {
        updateSettings { it.copy(tutorialCompleted = false, showHudTips = true) }
    }

    fun setShowHudTips(show: Boolean) {
        updateSettings { it.copy(showHudTips = show) }
    }

    /**
     * Loads cached global registered players & user rank from DataStore immediately,
     * and refreshes from Firestore at most once every 24h (unless forced).
     */
    fun refreshGlobalPlayerStats(force: Boolean = false) {
        if (!force && globalStatsRefreshRequested) return
        globalStatsRefreshRequested = true
        viewModelScope.launch {
            val currentSettings = settings.value
            if (currentSettings.cachedTotalPlayers > 0L || currentSettings.cachedPlayerRank > 0L) {
                _globalStats.value = GlobalPlayerStats(
                    totalRegisteredPlayers = currentSettings.cachedTotalPlayers,
                    userRank = currentSettings.cachedPlayerRank,
                    isFirstRegistration = false,
                    lastRefreshedMillis = currentSettings.lastGlobalStatsRefreshMillis
                )
            }
            val now = System.currentTimeMillis()
            if (!force && !CombatEngine.shouldRefreshGlobalStats(currentSettings.lastGlobalStatsRefreshMillis, now) &&
                currentSettings.cachedPlayerRank > 0L
            ) {
                return@launch
            }
            repository.ensureGlobalPlayerStats()
                .onSuccess { stats ->
                    _globalStats.value = stats
                    settingsRepository.updateSettings {
                        it.copy(
                            cachedTotalPlayers = stats.totalRegisteredPlayers,
                            cachedPlayerRank = stats.userRank,
                            lastGlobalStatsRefreshMillis = stats.lastRefreshedMillis
                        )
                    }
                    if (stats.isFirstRegistration && stats.userRank > 0L) {
                        _bannerMessage.value = "ترتيبك بين اللاعبين: ${stats.userRank}"
                    }
                }
        }
    }

    // -------------------- Account Registration & Customization --------------------

    fun registerProfile(
        username: String,
        avatarId: String,
        frameId: String,
        nameColorHex: String,
        movementMode: MovementMode
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            _usernameError.value = null
            val res = repository.registerUniqueProfile(username, avatarId, frameId, nameColorHex, movementMode)
            _isBusy.value = false
            res.onSuccess {
                updateSettings { it.copy(movementMode = MovementMode.REAL_MOVEMENT) }
                refreshGlobalPlayerStats(force = true)
                _bannerMessage.value = "تم تسجيل حسابك بنجاح وحجز الاسم الفريد"
            }.onFailure { err ->
                if (err is UsernameTakenException) {
                    _usernameError.value = err.message
                } else {
                    _usernameError.value = err.localizedMessage ?: "تعذر إنشاء الحساب"
                }
            }
        }
    }

    fun clearUsernameError() {
        _usernameError.value = null
    }

    fun saveCustomization(
        avatarId: String,
        frameId: String,
        nameColorHex: String,
        movementMode: MovementMode
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.updateCustomization(avatarId, frameId, nameColorHex, movementMode)
            _isBusy.value = false
            res.onSuccess {
                updateSettings { it.copy(movementMode = movementMode) }
                _bannerMessage.value = "تم حفظ التخصيصات على الخادم"
            }.onFailure {
                _bannerMessage.value = "تعذر حفظ التخصيصات: ${it.localizedMessage}"
            }
        }
    }

    fun equipWeapons(primaryId: String, secondaryId: String) {
        viewModelScope.launch {
            val res = repository.updateLoadout(primaryId, secondaryId)
            res.onSuccess { _bannerMessage.value = "تم حفظ تجهيز الأسلحة" }
                .onFailure { _bannerMessage.value = "تعذر تحديث الأسلحة" }
        }
    }

    // -------------------- Friends & Invites --------------------

    fun searchFriend(username: String) {
        viewModelScope.launch {
            _searchFeedback.value = null
            _searchResult.value = null
            val res = repository.findPlayerByUsername(username)
            res.onSuccess { card ->
                if (card == null) {
                    _searchFeedback.value = "لا يوجد لاعب مسجل بهذا الاسم"
                } else if (card.userId == currentUserId) {
                    _searchFeedback.value = "هذا هو حسابك الحالي"
                } else {
                    _searchResult.value = card
                }
            }.onFailure {
                _searchFeedback.value = "تعذر البحث حاليًا"
            }
        }
    }

    fun sendFriendRequest(sender: UserProfile, targetUid: String) {
        viewModelScope.launch {
            val res = repository.sendFriendRequest(sender, targetUid)
            res.onSuccess {
                _bannerMessage.value = "تم إرسال طلب الصداقة"
                _searchResult.value = null
            }.onFailure {
                _bannerMessage.value = it.localizedMessage ?: "تعذر إرسال طلب الصداقة"
            }
        }
    }

    fun sendRoomInvite(sender: UserProfile, friendUid: String) {
        val room = _activeRoom.value ?: return
        viewModelScope.launch {
            repository.sendRoomInvite(sender, friendUid, room)
                .onSuccess { _bannerMessage.value = "تم إرسال دعوة الغرفة بنجاح" }
                .onFailure { _bannerMessage.value = "تعذر إرسال الدعوة" }
        }
    }

    fun respondInvite(
        invite: Invite,
        accept: Boolean,
        myProfile: UserProfile,
        lat: Double,
        lng: Double,
        gpsAccuracyMeters: Double = 0.0
    ) {
        viewModelScope.launch {
            if (accept && invite.type == "ROOM_INVITE" && invite.roomCode.isNotBlank()) {
                _isBusy.value = true
                val joinRes = repository.joinRoom(invite.roomCode, myProfile, lat, lng, gpsAccuracyMeters)
                _isBusy.value = false
                joinRes.onSuccess { room ->
                    repository.respondToInvite(invite, true, myProfile)
                    _activeRoom.value = room
                    attachRoom(room.roomCode)
                    _currentScreen.value = if (room.status == RoomStatus.ACTIVE.wireValue) {
                        AppScreen.AR_BATTLE
                    } else {
                        AppScreen.ROOM_LOBBY
                    }
                }.onFailure { err ->
                    // Keep invite pending if join failed (e.g., GPS disabled or too far)
                    _bannerMessage.value = err.localizedMessage ?: "تعذر الدخول للغرفة"
                }
                return@launch
            }
            repository.respondToInvite(invite, accept, myProfile)
                .onSuccess {
                    _bannerMessage.value = if (accept) "تم قبول الطلب وإضافة الصديق" else "تم رفض الطلب"
                }
                .onFailure {
                    _bannerMessage.value = it.localizedMessage ?: "تعذر تنفيذ العملية"
                }
        }
    }

    fun removeFriend(friendUid: String) {
        viewModelScope.launch {
            repository.removeFriend(friendUid)
                .onSuccess { _bannerMessage.value = "تم حذف الصديق" }
        }
    }

    fun refreshFriendStatuses(friendUids: List<String>) {
        if (friendUids.isEmpty()) {
            _friendStatuses.value = emptyMap()
            return
        }
        friendStatusJob?.cancel()
        friendStatusJob = viewModelScope.launch {
            repository.observeFriendStatuses(friendUids)
                .catch { emitOrRethrow(it) }
                .collect { _friendStatuses.value = it }
        }
    }

    // -------------------- Private Rooms & Real-Arena Gating --------------------

    fun createRoom(
        host: UserProfile,
        roomName: String,
        arenaLat: Double,
        arenaLng: Double,
        radiusMeters: Double,
        entryMode: ArenaEntryMode = _selectedEntryMode.value,
        gpsAccuracyMeters: Double = 0.0
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.createRoom(
                host = host,
                roomName = roomName,
                mode = _selectedMode.value,
                formation = _selectedFormation.value,
                roundDurationMinutes = _selectedRoundMinutes.value,
                totalRounds = _selectedTotalRounds.value,
                entryMode = entryMode,
                arenaLat = arenaLat,
                arenaLng = arenaLng,
                arenaRadiusMeters = radiusMeters,
                gpsAccuracyMeters = gpsAccuracyMeters
            )
            _isBusy.value = false
            res.onSuccess { room ->
                // Populate immediately so UI never bounces back to HOME while listener connects
                _activeRoom.value = room
                attachRoom(room.roomCode)
                _currentScreen.value = when (entryMode) {
                    ArenaEntryMode.SHARED_AR -> AppScreen.SHARED_AR_CALIBRATION
                    ArenaEntryMode.CAMERA_SCAN -> AppScreen.CAMERA_SCAN
                    ArenaEntryMode.GPS_AR -> AppScreen.ROOM_LOBBY
                }
            }.onFailure {
                _bannerMessage.value = it.localizedMessage ?: "تعذر إنشاء الغرفة"
            }
        }
    }

    fun joinRoom(
        roomCode: String,
        profile: UserProfile,
        lat: Double,
        lng: Double,
        gpsAccuracyMeters: Double = 0.0
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.joinRoom(roomCode, profile, lat, lng, gpsAccuracyMeters)
            _isBusy.value = false
            res.onSuccess { room ->
                _activeRoom.value = room
                attachRoom(room.roomCode)
                _currentScreen.value = if (room.status == RoomStatus.ACTIVE.wireValue) {
                    AppScreen.AR_BATTLE
                } else {
                    AppScreen.ROOM_LOBBY
                }
            }.onFailure {
                _bannerMessage.value = it.localizedMessage ?: "تعذر الانضمام إلى الغرفة"
            }
        }
    }

    private fun attachRoom(roomCode: String) {
        if (_activeRoomCode.value == roomCode && roomListenersJob?.isActive == true) return
        roomListenersJob?.cancel()
        _activeRoomCode.value = roomCode
        roomListenersJob = viewModelScope.launch {
            launch {
                repository.observeRoom(roomCode)
                    .catch { emitOrRethrow(it) }
                    .collect { room ->
                        _activeRoom.value = room
                        if (room?.status == RoomStatus.ACTIVE.wireValue &&
                            _currentScreen.value == AppScreen.ROOM_LOBBY
                        ) {
                            _currentScreen.value = AppScreen.AR_BATTLE
                        }
                        if (room?.status == RoomStatus.COUNTDOWN_PAUSE.wireValue &&
                            room.hostUid == currentUserId &&
                            pauseFinalizeJob?.isActive != true
                        ) {
                            pauseFinalizeJob = launch {
                                val wait = (room.pauseCountdownEndsAtMillis - System.currentTimeMillis()).coerceIn(200L, 2500L)
                                delay(wait)
                                repository.finalizeGlobalPause(roomCode)
                            }
                        }
                    }
            }
            launch {
                repository.observeRoomPlayers(roomCode)
                    .catch { emitOrRethrow(it) }
                    .collect { _roomPlayers.value = it }
            }
            launch {
                repository.observeAmmoCrates(roomCode)
                    .catch { emitOrRethrow(it) }
                    .collect { _ammoCrates.value = it }
            }
            launch {
                repository.observeMatchEvents(roomCode)
                    .catch { emitOrRethrow(it) }
                    .collect { _matchEvents.value = it }
            }
            launch {
                repository.observeChatMessages(roomCode)
                    .catch { emitOrRethrow(it) }
                    .collect { _chatMessages.value = it }
            }
        }
    }

    fun leaveRoom() {
        roomListenersJob?.cancel()
        pauseFinalizeJob?.cancel()
        _activeRoomCode.value = null
        _activeRoom.value = null
        _roomPlayers.value = emptyList()
        _ammoCrates.value = emptyList()
        _matchEvents.value = emptyList()
        _chatMessages.value = emptyList()
        _lastHitDiagnostic.value = null
        _comboState.value = ComboSnapshot()
        shotDeduplicator.clear()
        comboTracker.clear()
        _currentScreen.value = AppScreen.HOME
        updatePresence(PlayerPresenceStatus.ONLINE)
    }

    fun toggleReady(ready: Boolean) {
        val code = _activeRoomCode.value ?: return
        viewModelScope.launch { repository.toggleReady(code, ready) }
    }

    fun assignTeam(targetUid: String, team: TeamSide) {
        val code = _activeRoomCode.value ?: return
        viewModelScope.launch { repository.assignTeam(code, targetUid, team) }
    }

    fun calibrateArena(lat: Double, lng: Double, radiusMeters: Double, anchorCode: String) {
        val code = _activeRoomCode.value ?: return
        viewModelScope.launch {
            repository.calibrateArena(code, lat, lng, radiusMeters, anchorCode)
                .onSuccess { _bannerMessage.value = "تمت معايرة الساحة وتثبيت المرجع المكاني" }
                .onFailure { _bannerMessage.value = "تعذر معايرة الساحة" }
        }
    }

    fun switchRoomEntryMode(mode: ArenaEntryMode) {
        val code = _activeRoomCode.value ?: return
        viewModelScope.launch {
            repository.switchRoomEntryMode(code, mode)
                .onSuccess {
                    _bannerMessage.value = "تم التبديل إلى ${mode.labelAr}"
                    if (mode == ArenaEntryMode.CAMERA_SCAN) {
                        _currentScreen.value = AppScreen.CAMERA_SCAN
                    } else if (mode == ArenaEntryMode.SHARED_AR) {
                        _currentScreen.value = AppScreen.SHARED_AR_CALIBRATION
                    }
                }
                .onFailure { _bannerMessage.value = "تعذر تغيير وضع الدخول" }
        }
    }

    fun openSharedArCalibration() {
        _currentScreen.value = AppScreen.SHARED_AR_CALIBRATION
    }

    fun confirmSharedArCalibration(
        calibrationMethod: String,
        cloudAnchorId: String = "",
        cloudAnchorState: String = "IDLE",
        aprilTagId: Long = 0L,
        aprilTagSizeMeters: Double = 0.16,
        depthSupported: Boolean = false,
        sharedOriginReady: Boolean = true,
        returnToLobby: Boolean = true
    ) {
        val code = _activeRoomCode.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.saveSharedArCalibration(
                roomCode = code,
                calibrationMethod = calibrationMethod,
                cloudAnchorId = cloudAnchorId,
                cloudAnchorState = cloudAnchorState,
                aprilTagId = aprilTagId,
                aprilTagSizeMeters = aprilTagSizeMeters,
                depthSupported = depthSupported,
                sharedOriginReady = sharedOriginReady
            )
            _isBusy.value = false
            res.onSuccess {
                _bannerMessage.value = if (calibrationMethod == "CLOUD_ANCHOR") {
                    "تم تثبيت Cloud Anchor المشترك للغرفة بنجاح"
                } else {
                    "تم تثبيت المرجع المشترك عبر AprilTag #$aprilTagId بنجاح"
                }
                if (returnToLobby) {
                    _currentScreen.value = AppScreen.ROOM_LOBBY
                }
            }.onFailure {
                _bannerMessage.value = it.localizedMessage ?: "تعذر حفظ بيانات المعايرة المكانية"
            }
        }
    }

    fun syncSharedPoseInArena(
        sharedX: Double,
        sharedY: Double,
        sharedZ: Double,
        sharedQx: Double,
        sharedQy: Double,
        sharedQz: Double,
        sharedQw: Double,
        headingDeg: Double,
        trackingState: String,
        trackingConfidence: Double,
        depthOccluded: Boolean,
        arStatus: String
    ) {
        val room = _activeRoom.value ?: return
        val now = System.currentTimeMillis()
        if (now - lastSharedPoseSyncMs < 200L) return
        lastSharedPoseSyncMs = now
        viewModelScope.launch {
            repository.updateMySharedPose(
                roomCode = room.roomCode,
                sharedX = sharedX,
                sharedY = sharedY,
                sharedZ = sharedZ,
                sharedQx = sharedQx,
                sharedQy = sharedQy,
                sharedQz = sharedQz,
                sharedQw = sharedQw,
                headingDeg = headingDeg,
                trackingState = trackingState,
                trackingConfidence = trackingConfidence,
                depthOccluded = depthOccluded,
                arStatus = arStatus
            )
        }
    }

    fun confirmCameraScanArena(
        widthMeters: Double,
        depthMeters: Double,
        markers: List<ScannedMarker>
    ) {
        val code = _activeRoomCode.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.calibrateCameraScanArena(
                roomCode = code,
                widthMeters = widthMeters,
                depthMeters = depthMeters,
                markers = markers,
                players = _roomPlayers.value
            )
            _isBusy.value = false
            res.onSuccess {
                _bannerMessage.value = "تم تثبيت الساحة بوضع مسح الكاميرا (${markers.size} مواقع)"
                _currentScreen.value = AppScreen.ROOM_LOBBY
            }.onFailure {
                _bannerMessage.value = it.localizedMessage ?: "تعذر حفظ بيانات مسح الكاميرا"
            }
        }
    }

    fun getStartBlockReason(room: GameRoom, players: List<RoomPlayer>): String? =
        GameRulesMath.validateMatchStart(
            arenaCalibrated = room.arenaCalibrated,
            playerCount = players.size,
            allPlayersReady = players.all { it.ready },
            allPlayersInSafeArena = players.all { it.inSafeArena },
            entryMode = room.entryMode
        )

    fun startMatch() {
        val room = _activeRoom.value ?: return
        val players = _roomPlayers.value
        val blockReason = getStartBlockReason(room, players)
        if (blockReason != null) {
            _bannerMessage.value = blockReason
            return
        }
        viewModelScope.launch {
            repository.startMatch(room, players)
                .onSuccess { _currentScreen.value = AppScreen.AR_BATTLE }
                .onFailure { _bannerMessage.value = it.localizedMessage ?: "تعذر بدء المباراة" }
        }
    }

    // -------------------- Active AR Combat Actions --------------------

    fun syncLocationInArena(lat: Double, lng: Double, gpsAccuracyMeters: Double = 0.0) {
        val room = _activeRoom.value ?: return
        if (ArenaEntryMode.fromWire(room.entryMode) != ArenaEntryMode.GPS_AR) return
        val (inside, dist) = GameRulesMath.isWithinArenaWithAccuracy(
            playerLat = lat,
            playerLng = lng,
            arenaLat = room.arenaLat,
            arenaLng = room.arenaLng,
            radiusMeters = room.arenaRadiusMeters,
            accuracyMeters = gpsAccuracyMeters
        )
        viewModelScope.launch {
            repository.updateMyCombatState(
                room.roomCode,
                mapOf(
                    "lat" to lat,
                    "lng" to lng,
                    "gpsAccuracyMeters" to gpsAccuracyMeters.coerceAtLeast(0.0),
                    "distanceFromCenterMeters" to dist.coerceAtLeast(0.0),
                    "inSafeArena" to inside
                )
            )
        }
    }

    fun syncSpatialPose(headingDeg: Double, arStatusWire: String) {
        val room = _activeRoom.value ?: return
        viewModelScope.launch {
            repository.updateMyCombatState(
                room.roomCode,
                mapOf(
                    "headingDeg" to headingDeg,
                    "arStatus" to arStatusWire.take(40)
                )
            )
        }
    }

    fun switchWeaponSlot(slot: Long) {
        val code = _activeRoomCode.value ?: return
        val clamped = if (slot == 2L) 2L else 1L
        viewModelScope.launch {
            repository.updateMyCombatState(code, mapOf("activeWeaponSlot" to clamped))
        }
    }

    fun setCrouching(crouching: Boolean) {
        val code = _activeRoomCode.value ?: return
        viewModelScope.launch {
            repository.updateMyCombatState(code, mapOf("crouching" to crouching))
        }
    }

    fun fireActiveWeapon(
        myPlayer: RoomPlayer,
        targetPlayer: RoomPlayer?,
        hitZone: HitZone,
        distanceMeters: Double,
        shotId: String,
        shooterAzimuthDeg: Double = 0.0,
        trackingSource: String = "SPATIAL",
        onOutOfAmmo: () -> Unit,
        onHitConfirmed: (Int, HitZone, Boolean, ComboSnapshot) -> Unit
    ) {
        val room = _activeRoom.value ?: return
        if (room.status != RoomStatus.ACTIVE.wireValue || !myPlayer.alive) return

        val slot = if (myPlayer.activeWeaponSlot == 2L) 2L else 1L
        val weaponSpec = WeaponsCatalog.matchWeaponBySlot(slot)
        val currentMag = (if (slot == 1L) myPlayer.primaryMagAmmo else myPlayer.secondaryMagAmmo).toInt()
        val currentReserve = (if (slot == 1L) myPlayer.primaryReserveAmmo else myPlayer.secondaryReserveAmmo).toInt()

        if (currentMag <= 0) {
            onOutOfAmmo()
            return
        }

        if (!shotDeduplicator.markAndCheckFirst(shotId)) return

        val shotCost = 1
        val newMag = (currentMag - shotCost).coerceAtLeast(0)
        val fieldKey = if (slot == 1L) "primaryMagAmmo" else "secondaryMagAmmo"
        val nowMs = System.currentTimeMillis()
        val isPotentialHit = targetPlayer != null &&
            targetPlayer.alive &&
            targetPlayer.playerUid != myPlayer.playerUid &&
            (myPlayer.team == TeamSide.SOLO.wireValue || targetPlayer.team != myPlayer.team) &&
            hitZone != HitZone.NONE

        viewModelScope.launch {
            if (!isPotentialHit) {
                val hadStreak = _comboState.value.streak > 0
                comboTracker.recordMiss()
                _comboState.value = comboTracker.snapshot(nowMs)
                val missUpdates = if (hadStreak) {
                    mapOf(fieldKey to newMag.toLong(), "comboCount" to 0L)
                } else {
                    mapOf(fieldKey to newMag.toLong())
                }
                repository.updateMyCombatState(room.roomCode, missUpdates)
                return@launch
            }

            repository.updateMyCombatState(room.roomCode, mapOf(fieldKey to newMag.toLong()))

            val previewCombo = comboTracker.snapshot(nowMs)
            val expectedStreak = if (previewCombo.lastHitAtMillis > 0L && (nowMs - previewCombo.lastHitAtMillis) <= CombatEngine.COMBO_TIMEOUT_MS) {
                previewCombo.streak + 1
            } else 1
            val expectedBonus = CombatEngine.comboPointsForStreak(expectedStreak)

            repository.applyValidatedShot(
                roomCode = room.roomCode,
                attacker = myPlayer,
                target = targetPlayer,
                weaponId = weaponSpec.id,
                hitZone = hitZone,
                distanceMeters = distanceMeters,
                shotId = shotId,
                roundNumber = room.currentRound,
                comboStreak = expectedStreak,
                comboBonusPoints = expectedBonus,
                shooterAzimuthDeg = shooterAzimuthDeg,
                trackingSource = trackingSource
            ).onSuccess { diagnostic ->
                if (diagnostic != null) {
                    val confirmedCombo = comboTracker.recordHit(shotId, nowMs)
                    _comboState.value = confirmedCombo
                    _lastHitDiagnostic.value = diagnostic
                    onHitConfirmed(diagnostic.damage, diagnostic.hitZone, diagnostic.eliminated, confirmedCombo)
                } else {
                    comboTracker.recordMiss()
                    _comboState.value = comboTracker.snapshot(nowMs)
                }
            }.onFailure {
                comboTracker.recordMiss()
                _comboState.value = comboTracker.snapshot(nowMs)
            }
        }
        // Prompt player if reserve is also empty after spending last round
        if (newMag == 0 && currentReserve <= 0) {
            _bannerMessage.value = "نفدت الذخيرة! بدّل السلاح أو التقط صندوق ذخيرة"
        }
    }

    fun reloadActiveWeapon(myPlayer: RoomPlayer) {
        val room = _activeRoom.value ?: return
        val slot = if (myPlayer.activeWeaponSlot == 2L) 2L else 1L
        val spec = WeaponsCatalog.matchWeaponBySlot(slot)
        val mag = (if (slot == 1L) myPlayer.primaryMagAmmo else myPlayer.secondaryMagAmmo).toInt()
        val reserve = (if (slot == 1L) myPlayer.primaryReserveAmmo else myPlayer.secondaryReserveAmmo).toInt()
        if (reserve <= 0 || mag >= spec.magSize) return

        val (newMag, newReserve) = GameRulesMath.calculateReload(mag, spec.magSize, reserve)
        val updates = if (slot == 1L) {
            mapOf("primaryMagAmmo" to newMag.toLong(), "primaryReserveAmmo" to newReserve.toLong())
        } else {
            mapOf("secondaryMagAmmo" to newMag.toLong(), "secondaryReserveAmmo" to newReserve.toLong())
        }
        viewModelScope.launch {
            repository.updateMyCombatState(room.roomCode, updates)
            repository.logEvent(room.roomCode, currentUserId, myPlayer.username, "", "RELOAD", newMag.toLong(), room.currentRound)
        }
    }

    fun claimAmmoCrate(crate: AmmoCrate, myPlayer: RoomPlayer) {
        val room = _activeRoom.value ?: return
        if (crate.claimed) return
        viewModelScope.launch {
            repository.claimAmmoCrate(room.roomCode, crate, myPlayer, room.currentRound)
                .onSuccess { _bannerMessage.value = "تم التقاط ذخيرة (+${crate.amount})" }
        }
    }

    fun toggleVoiceMute(muted: Boolean) {
        val code = _activeRoomCode.value ?: return
        viewModelScope.launch {
            repository.updateMyCombatState(code, mapOf("voiceMuted" to muted, "speaking" to false))
        }
    }

    fun updateMicSpeaking(speaking: Boolean) {
        val code = _activeRoomCode.value ?: return
        viewModelScope.launch {
            repository.updateMyCombatState(code, mapOf("speaking" to speaking))
        }
    }

    fun sendChatMessage(sender: UserProfile, text: String) {
        val code = _activeRoomCode.value ?: return
        viewModelScope.launch {
            repository.sendChatMessage(code, sender, text)
                .onFailure { _bannerMessage.value = it.localizedMessage ?: "تعذر إرسال الرسالة" }
        }
    }

    fun requestGlobalPause(myPlayer: RoomPlayer) {
        val room = _activeRoom.value ?: return
        viewModelScope.launch {
            repository.requestGlobalPause(room, myPlayer)
                .onFailure { _bannerMessage.value = it.localizedMessage }
        }
    }

    fun triggerEmergencyStop(myPlayer: RoomPlayer) {
        val room = _activeRoom.value ?: return
        viewModelScope.launch { repository.triggerEmergencyStop(room, myPlayer) }
    }

    fun resumeMatch() {
        val room = _activeRoom.value ?: return
        viewModelScope.launch { repository.resumeMatch(room) }
    }

    fun advanceRoundOrFinish(alphaWon: Boolean, myPlayer: RoomPlayer) {
        val room = _activeRoom.value ?: return
        comboTracker.clear()
        _comboState.value = ComboSnapshot()
        viewModelScope.launch {
            repository.finishRoundOrMatch(room, alphaWon, myPlayer, _roomPlayers.value)
        }
    }

    override fun onCleared() {
        super.onCleared()
        roomListenersJob?.cancel()
        pauseFinalizeJob?.cancel()
        friendStatusJob?.cancel()
        sentInvitesJob?.cancel()
    }
}
