package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.model.AmmoCrate
import com.example.data.model.ArenaEntryMode
import com.example.data.model.FriendEntry
import com.example.data.model.GameMode
import com.example.data.model.GameRoom
import com.example.data.model.GlobalPlayerStats
import com.example.data.model.Invite
import com.example.data.model.MatchEvent
import com.example.data.model.MatchHistoryEntry
import com.example.data.model.MovementMode
import com.example.data.model.PlayerCard
import com.example.data.model.PlayerPresenceStatus
import com.example.data.model.RoomChatMessage
import com.example.data.model.RoomPlayer
import com.example.data.model.RoomStatus
import com.example.data.model.ScannedMarker
import com.example.data.model.TeamFormation
import com.example.data.model.TeamSide
import com.example.data.model.UserProfile
import com.example.data.model.WeaponsCatalog
import com.example.game.CombatEngine
import com.example.game.HitDiagnosticRecord
import com.example.game.HitZone
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Locale
import java.util.UUID

private const val TAG_REPO = "RiftArenaRepo"

class BattleRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("يجب تسجيل الدخول عبر Google قبل الوصول للخادم.")

    // -------------------- Account & Unique Username --------------------

    fun observeProfile(userId: String): Flow<UserProfile?> =
        db.collection("users").document(userId)
            .snapshots()
            .map { snap ->
                if (!snap.exists()) null
                else snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }

    /**
     * Atomically registers the signed-in player's immutable rank ticket (`/player_ranks/{uid}`)
     * and increments the global unique registered players counter (`/meta/player_stats`) once.
     * Never double-counts returning players and exposes zero personal fields.
     */
    suspend fun ensureGlobalPlayerStats(): Result<GlobalPlayerStats> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val statsRef = db.collection("meta").document("player_stats")
        val rankRef = db.collection("player_ranks").document(uid)
        val now = System.currentTimeMillis()
        return try {
            val result = db.runTransaction { tx ->
                val rankSnap = tx.get(rankRef)
                val statsSnap = tx.get(statsRef)
                val currentTotal = (statsSnap.getLong("totalRegisteredPlayers") ?: 0L).coerceAtLeast(0L)

                if (rankSnap.exists()) {
                    val myRank = (rankSnap.getLong("rank") ?: currentTotal).coerceAtLeast(1L)
                    GlobalPlayerStats(
                        totalRegisteredPlayers = maxOf(currentTotal, myRank),
                        userRank = myRank,
                        isFirstRegistration = false,
                        lastRefreshedMillis = now
                    )
                } else {
                    val nextTotal = currentTotal + 1L
                    tx.set(
                        statsRef,
                        mapOf(
                            "totalRegisteredPlayers" to nextTotal,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    tx.set(
                        rankRef,
                        mapOf(
                            "userId" to uid,
                            "rank" to nextTotal,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                    GlobalPlayerStats(
                        totalRegisteredPlayers = nextTotal,
                        userRank = nextTotal,
                        isFirstRegistration = true,
                        lastRefreshedMillis = now
                    )
                }
            }.await()
            Result.success(result)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "meta/player_stats")
            Result.failure(e)
        }
    }

    suspend fun registerUniqueProfile(
        usernameRaw: String,
        avatarId: String,
        frameId: String,
        nameColorHex: String,
        movementMode: MovementMode
    ): Result<UserProfile> {
        val cleanName = usernameRaw.trim()
        if (cleanName.length < 2 || cleanName.length > 30) {
            return Result.failure(IllegalArgumentException("اسم اللاعب يجب أن يكون بين حرفين و30 حرفًا"))
        }
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val key = GameRulesMath.toUsernameKey(cleanName)
        val usernameRef = db.collection("usernames").document(key)
        val userRef = db.collection("users").document(uid)
        val cardRef = db.collection("player_cards").document(uid)

        return try {
            db.runTransaction { tx ->
                val existingClaim = tx.get(usernameRef)
                if (existingClaim.exists() && existingClaim.getString("ownerUid") != uid) {
                    throw UsernameTakenException()
                }
                if (!existingClaim.exists()) {
                    tx.set(
                        usernameRef,
                        mapOf(
                            "ownerUid" to uid,
                            "displayName" to cleanName,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                val profilePayload = mapOf(
                    "userId" to uid,
                    "username" to cleanName,
                    "usernameKey" to key,
                    "avatarId" to avatarId,
                    "frameId" to frameId,
                    "nameColorHex" to nameColorHex,
                    "level" to 1L,
                    "xp" to 0L,
                    "totalMatches" to 0L,
                    "wins" to 0L,
                    "losses" to 0L,
                    "roundsPlayed" to 0L,
                    "performancePoints" to 0L,
                    "bestScore" to 0L,
                    "primaryWeaponId" to WeaponsCatalog.MATCH_PRIMARY_ID,
                    "secondaryWeaponId" to WeaponsCatalog.MATCH_SECONDARY_ID,
                    "movementMode" to movementMode.wireValue,
                    "status" to PlayerPresenceStatus.ONLINE.wireValue,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                val cardPayload = mapOf(
                    "userId" to uid,
                    "username" to cleanName,
                    "usernameKey" to key,
                    "avatarId" to avatarId,
                    "frameId" to frameId,
                    "nameColorHex" to nameColorHex,
                    "level" to 1L,
                    "wins" to 0L,
                    "status" to "ONLINE",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                tx.set(userRef, profilePayload)
                tx.set(cardRef, cardPayload)
            }.await()

            Result.success(
                UserProfile(
                    userId = uid,
                    username = cleanName,
                    usernameKey = key,
                    avatarId = avatarId,
                    frameId = frameId,
                    nameColorHex = nameColorHex,
                    movementMode = movementMode.wireValue
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: UsernameTakenException) {
            Result.failure(e)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "usernames/$key")
            Result.failure(e)
        }
    }

    suspend fun updateCustomization(
        avatarId: String,
        frameId: String,
        nameColorHex: String,
        movementMode: MovementMode
    ): Result<Unit> = runSafeWrite("users") { uid ->
        val updates = mapOf(
            "avatarId" to avatarId,
            "frameId" to frameId,
            "nameColorHex" to nameColorHex,
            "movementMode" to movementMode.wireValue,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        db.collection("users").document(uid).update(updates).await()
        db.collection("player_cards").document(uid).update(
            mapOf(
                "avatarId" to avatarId,
                "frameId" to frameId,
                "nameColorHex" to nameColorHex,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    suspend fun updateLoadout(primaryWeaponId: String, secondaryWeaponId: String): Result<Unit> =
        runSafeWrite("users") { uid ->
            db.collection("users").document(uid).update(
                mapOf(
                    "primaryWeaponId" to primaryWeaponId,
                    "secondaryWeaponId" to secondaryWeaponId,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

    // -------------------- Friends & Search --------------------

    fun observeFriends(userId: String): Flow<List<FriendEntry>> =
        db.collection("users").document(userId).collection("friends")
            .snapshots()
            .map { it.toObjects(FriendEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }

    fun observeIncomingInvites(userId: String): Flow<List<Invite>> =
        db.collection("invites")
            .whereEqualTo("toUid", userId)
            .snapshots()
            .map { snap ->
                snap.toObjects(Invite::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .filter { it.status == "PENDING" }
            }

    fun observeSentInvites(userId: String): Flow<List<Invite>> =
        db.collection("invites")
            .whereEqualTo("fromUid", userId)
            .snapshots()
            .map { snap ->
                snap.toObjects(Invite::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }

    fun observeFriendStatuses(friendUids: List<String>): Flow<Map<String, String>> {
        val unique = friendUids.filter { it.isNotBlank() }.distinct().take(20)
        if (unique.isEmpty()) return flowOf(emptyMap())
        val flows = unique.map { uid ->
            db.collection("player_cards").document(uid)
                .snapshots()
                .map { snap -> uid to (snap.getString("status") ?: PlayerPresenceStatus.OFFLINE.wireValue) }
        }
        return combine(flows) { pairs -> pairs.toMap() }
    }

    suspend fun updatePresence(status: PlayerPresenceStatus): Result<Unit> =
        runSafeWrite("presence") { uid ->
            val payload = mapOf(
                "status" to status.wireValue,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            try {
                db.collection("users").document(uid).update(payload).await()
            } catch (_: Exception) {
                // Profile may not exist yet before registration
            }
            try {
                db.collection("player_cards").document(uid).update(payload).await()
            } catch (_: Exception) {
            }
        }

    suspend fun ensureFriendEntry(
        friendUid: String,
        fallbackUsername: String = "صديق",
        fallbackAvatarId: String = "tactical_1"
    ): Result<Unit> = runSafeWrite("users/friends/$friendUid") { uid ->
        val ref = db.collection("users").document(uid).collection("friends").document(friendUid)
        if (ref.get().await().exists()) return@runSafeWrite
        var username = fallbackUsername
        var avatarId = fallbackAvatarId
        var level = 1L
        try {
            val cardSnap = db.collection("player_cards").document(friendUid).get().await()
            if (cardSnap.exists()) {
                username = cardSnap.getString("username") ?: username
                avatarId = cardSnap.getString("avatarId") ?: avatarId
                level = cardSnap.getLong("level") ?: level
            }
        } catch (_: Exception) {
        }
        ref.set(
            mapOf(
                "friendUid" to friendUid,
                "friendUsername" to username,
                "friendAvatarId" to avatarId,
                "friendLevel" to level,
                "status" to "ACCEPTED",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    fun observeMatchHistory(userId: String): Flow<List<MatchHistoryEntry>> =
        db.collection("users").document(userId).collection("match_history")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(20)
            .snapshots()
            .map { it.toObjects(MatchHistoryEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }

    suspend fun findPlayerByUsername(usernameRaw: String): Result<PlayerCard?> {
        val clean = usernameRaw.trim()
        if (clean.length < 2) return Result.success(null)
        val key = GameRulesMath.toUsernameKey(clean)
        return try {
            requireUserId()
            val claimSnap = db.collection("usernames").document(key).get().await()
            if (!claimSnap.exists()) return Result.success(null)
            val ownerUid = claimSnap.getString("ownerUid") ?: return Result.success(null)
            val cardSnap = db.collection("player_cards").document(ownerUid).get().await()
            Result.success(
                cardSnap.toObject(PlayerCard::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "usernames/$key")
            Result.failure(e)
        }
    }

    suspend fun fetchFriendStatuses(friendUids: List<String>): Map<String, String> {
        val result = mutableMapOf<String, String>()
        if (friendUids.isEmpty()) return result
        try {
            requireUserId()
            friendUids.distinct().take(30).forEach { fUid ->
                try {
                    val snap = db.collection("player_cards").document(fUid).get().await()
                    val status = snap.getString("status")
                    if (!status.isNullOrBlank()) {
                        result[fUid] = status
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Skip unreachable card safely
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
        return result
    }

    suspend fun sendFriendRequest(sender: UserProfile, targetUid: String): Result<Unit> =
        runSafeWrite("invites") { uid ->
            require(targetUid != uid) { "لا يمكنك إضافة نفسك كصديق" }
            val existingFriend = db.collection("users").document(uid).collection("friends")
                .document(targetUid).get().await()
            if (existingFriend.exists()) {
                throw IllegalStateException("هذا اللاعب موجود بالفعل في قائمة أصدقائك")
            }
            val dupSnap = db.collection("invites")
                .whereEqualTo("fromUid", uid)
                .whereEqualTo("toUid", targetUid)
                .get().await()
            val alreadyPending = dupSnap.documents.any {
                it.getString("type") == "FRIEND_REQUEST" && it.getString("status") == "PENDING"
            }
            if (alreadyPending) {
                throw IllegalStateException("تم إرسال طلب صداقة مسبقًا وينتظر القبول")
            }
            val inviteId = "fr_${uid.take(8)}_${targetUid.take(8)}_${System.currentTimeMillis()}"
            db.collection("invites").document(inviteId).set(
                mapOf(
                    "fromUid" to uid,
                    "fromUsername" to sender.username,
                    "fromAvatarId" to sender.avatarId,
                    "toUid" to targetUid,
                    "type" to "FRIEND_REQUEST",
                    "roomCode" to "",
                    "roomName" to "",
                    "status" to "PENDING",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

    suspend fun sendRoomInvite(sender: UserProfile, targetUid: String, room: GameRoom): Result<Unit> =
        runSafeWrite("invites") { uid ->
            val inviteId = "rm_${room.roomCode}_${targetUid.take(8)}_${System.currentTimeMillis()}"
            db.collection("invites").document(inviteId).set(
                mapOf(
                    "fromUid" to uid,
                    "fromUsername" to sender.username,
                    "fromAvatarId" to sender.avatarId,
                    "toUid" to targetUid,
                    "type" to "ROOM_INVITE",
                    "roomCode" to room.roomCode,
                    "roomName" to room.name,
                    "status" to "PENDING",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

    suspend fun respondToInvite(invite: Invite, accept: Boolean, myProfile: UserProfile): Result<Unit> =
        runSafeWrite("invites/${invite.docId}") { uid ->
            val newStatus = if (accept) "ACCEPTED" else "REJECTED"
            db.collection("invites").document(invite.docId).update(
                mapOf(
                    "status" to newStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            if (accept && invite.type == "FRIEND_REQUEST") {
                ensureFriendEntry(
                    friendUid = invite.fromUid,
                    fallbackUsername = invite.fromUsername,
                    fallbackAvatarId = invite.fromAvatarId
                ).getOrThrow()
            }
        }

    suspend fun removeFriend(friendUid: String): Result<Unit> =
        runSafeWrite("users/friends/$friendUid") { uid ->
            db.collection("users").document(uid).collection("friends").document(friendUid).delete().await()
        }

    // -------------------- Private Rooms & Real-Arena Gating --------------------

    fun observeMyRooms(userId: String): Flow<List<GameRoom>> =
        db.collection("rooms")
            .whereArrayContains("memberUids", userId)
            .snapshots()
            .map { snap ->
                snap.toObjects(GameRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .filter { it.status != RoomStatus.FINISHED.wireValue }
            }

    fun observeRoom(roomCode: String): Flow<GameRoom?> =
        db.collection("rooms").document(roomCode)
            .snapshots()
            .map { snap ->
                if (!snap.exists()) null
                else snap.toObject(GameRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }

    fun observeRoomPlayers(roomCode: String): Flow<List<RoomPlayer>> =
        db.collection("rooms").document(roomCode).collection("players")
            .snapshots()
            .map { it.toObjects(RoomPlayer::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }

    fun observeAmmoCrates(roomCode: String): Flow<List<AmmoCrate>> =
        db.collection("rooms").document(roomCode).collection("ammo_crates")
            .snapshots()
            .map { it.toObjects(AmmoCrate::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }

    fun observeMatchEvents(roomCode: String): Flow<List<MatchEvent>> =
        db.collection("rooms").document(roomCode).collection("events")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(15)
            .snapshots()
            .map { it.toObjects(MatchEvent::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }

    suspend fun createRoom(
        host: UserProfile,
        roomName: String,
        mode: GameMode,
        formation: TeamFormation,
        roundDurationMinutes: Int,
        totalRounds: Int,
        entryMode: ArenaEntryMode,
        arenaLat: Double,
        arenaLng: Double,
        arenaRadiusMeters: Double,
        gpsAccuracyMeters: Double = 0.0
    ): Result<GameRoom> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val code = GameRulesMath.generateRoomCode()
        val safeName = roomName.trim().ifBlank { "غرفة ${host.username}" }.take(40)
        val anchorCode = when (entryMode) {
            ArenaEntryMode.SHARED_AR -> "AR-$code"
            ArenaEntryMode.CAMERA_SCAN -> "SCAN-$code"
            ArenaEntryMode.GPS_AR -> "QR-$code"
        }
        val calibrated = entryMode == ArenaEntryMode.GPS_AR && (arenaLat != 0.0 || arenaLng != 0.0)
        val roomRef = db.collection("rooms").document(code)
        Log.d(TAG_REPO, "Creating room $code entryMode=${entryMode.wireValue} calibrated=$calibrated lat=$arenaLat lng=$arenaLng acc=$gpsAccuracyMeters")
        return try {
            roomRef.set(
                mapOf(
                    "roomCode" to code,
                    "name" to safeName,
                    "hostUid" to uid,
                    "mode" to mode.wireValue,
                    "formation" to formation.code,
                    "maxPlayers" to formation.maxPlayers.toLong().coerceIn(2L, 12L),
                    "roundDurationMinutes" to roundDurationMinutes.toLong(),
                    "totalRounds" to totalRounds.toLong(),
                    "currentRound" to 1L,
                    "roundEndsAtMillis" to 0L,
                    "status" to RoomStatus.LOBBY.wireValue,
                    "entryMode" to entryMode.wireValue,
                    "arenaLat" to if (entryMode == ArenaEntryMode.GPS_AR) arenaLat else 0.0,
                    "arenaLng" to if (entryMode == ArenaEntryMode.GPS_AR) arenaLng else 0.0,
                    "arenaRadiusMeters" to arenaRadiusMeters.coerceIn(5.0, 500.0),
                    "arenaWidthMeters" to 16.0,
                    "arenaDepthMeters" to 12.0,
                    "scannedPlayerCount" to 0L,
                    "arenaAnchorCode" to anchorCode,
                    "arenaCalibrated" to calibrated,
                    "cloudAnchorId" to "",
                    "cloudAnchorState" to "IDLE",
                    "calibrationMethod" to "NONE",
                    "aprilTagId" to 0L,
                    "aprilTagSizeMeters" to 0.16,
                    "depthSupported" to false,
                    "sharedOriginReady" to false,
                    "teamAlphaScore" to 0L,
                    "teamBravoScore" to 0L,
                    "winnerLabel" to "",
                    "pauseRequestedBy" to "",
                    "pauseRequestedByName" to "",
                    "pauseCountdownEndsAtMillis" to 0L,
                    "pauseCooldownEndsAtMillis" to 0L,
                    "memberUids" to listOf(uid),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val initialTeam = if (mode == GameMode.BATTLE_ROYALE && formation == TeamFormation.BR_SOLO) {
                TeamSide.SOLO
            } else {
                TeamSide.ALPHA
            }
            upsertRoomPlayer(code, uid, host, initialTeam, arenaLat, arenaLng, gpsAccuracyMeters, true).getOrThrow()
            seedSafeAmmoCrates(code)
            updatePresence(PlayerPresenceStatus.IN_ROOM)
            val createdRoom = GameRoom(
                docId = code,
                roomCode = code,
                name = safeName,
                hostUid = uid,
                mode = mode.wireValue,
                formation = formation.code,
                maxPlayers = formation.maxPlayers.toLong().coerceIn(2L, 12L),
                roundDurationMinutes = roundDurationMinutes.toLong(),
                totalRounds = totalRounds.toLong(),
                currentRound = 1L,
                status = RoomStatus.LOBBY.wireValue,
                entryMode = entryMode.wireValue,
                arenaLat = if (entryMode == ArenaEntryMode.GPS_AR) arenaLat else 0.0,
                arenaLng = if (entryMode == ArenaEntryMode.GPS_AR) arenaLng else 0.0,
                arenaRadiusMeters = arenaRadiusMeters.coerceIn(5.0, 500.0),
                arenaAnchorCode = anchorCode,
                arenaCalibrated = calibrated,
                memberUids = listOf(uid)
            )
            Result.success(createdRoom)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "rooms/$code")
            Result.failure(e)
        }
    }

    suspend fun joinRoom(
        roomCodeRaw: String,
        profile: UserProfile,
        lat: Double,
        lng: Double,
        gpsAccuracyMeters: Double = 0.0
    ): Result<GameRoom> {
        val code = roomCodeRaw.trim().uppercase(Locale.ROOT)
        if (code.length < 4) return Result.failure(IllegalArgumentException("رمز الغرفة غير صالح"))
        return try {
            val uid = requireUserId()
            val roomRef = db.collection("rooms").document(code)
            val snap = roomRef.get().await()
            if (!snap.exists()) return Result.failure(IllegalArgumentException("لم يتم العثور على غرفة بهذا الرمز"))
            val room = snap.toObject(GameRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return Result.failure(IllegalStateException("بيانات الغرفة غير صالحة"))

            if (room.status == RoomStatus.FINISHED.wireValue) {
                return Result.failure(IllegalStateException("هذه المباراة قد انتهت بالفعل"))
            }
            val alreadyMember = room.memberUids.contains(uid)
            if (!alreadyMember && room.memberUids.size >= room.maxPlayers.toInt()) {
                return Result.failure(IllegalStateException("الغرفة ممتلئة"))
            }
            val entryMode = ArenaEntryMode.fromWire(room.entryMode)
            var inSafeArena = true
            var distanceFromCenter = 0.0

            if (entryMode == ArenaEntryMode.GPS_AR && room.arenaCalibrated && (room.arenaLat != 0.0 || room.arenaLng != 0.0)) {
                val (inside, dist) = GameRulesMath.isWithinArenaWithAccuracy(
                    playerLat = lat,
                    playerLng = lng,
                    arenaLat = room.arenaLat,
                    arenaLng = room.arenaLng,
                    radiusMeters = room.arenaRadiusMeters,
                    accuracyMeters = gpsAccuracyMeters
                )
                Log.d(TAG_REPO, "joinRoom GPS check room=$code inside=$inside dist=${dist.toInt()}m radius=${room.arenaRadiusMeters}m acc=${gpsAccuracyMeters.toInt()}m")
                if (dist < 0) {
                    return Result.failure(
                        IllegalStateException(
                            "هذه الغرفة تستخدم وضع GPS + AR وتتطلب إشارة موقع صالحة. فعّل الموقع (GPS) أو اطلب من المضيف التبديل إلى وضع مسح الكاميرا."
                        )
                    )
                }
                val allowJoinBuffer = room.arenaRadiusMeters + gpsAccuracyMeters.coerceIn(0.0, GameRulesMath.MAX_GPS_ACCURACY_BUFFER_METERS) + 45.0
                if (dist > allowJoinBuffer) {
                    return Result.failure(
                        IllegalStateException(
                            "أنت بعيد عن ساحة اللعب المحددة (${dist.toInt()}م، الحد المسموح ${allowJoinBuffer.toInt()}م). تأكد من تواجدك في نفس الساحة أو استخدم وضع مسح الكاميرا."
                        )
                    )
                }
                inSafeArena = inside
                distanceFromCenter = dist
            } else {
                Log.d(TAG_REPO, "joinRoom room=$code entryMode=${entryMode.wireValue} skipping GPS check")
            }

            if (!alreadyMember) {
                roomRef.update(
                    mapOf(
                        "memberUids" to FieldValue.arrayUnion(uid),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            val existingPlayer = roomRef.collection("players").document(uid).get().await()
            if (!existingPlayer.exists()) {
                val team = if (room.mode == GameMode.BATTLE_ROYALE.wireValue && room.formation == TeamFormation.BR_SOLO.code) {
                    TeamSide.SOLO
                } else {
                    if (room.memberUids.size % 2 == 0) TeamSide.ALPHA else TeamSide.BRAVO
                }
                upsertRoomPlayer(code, room.hostUid, profile, team, lat, lng, gpsAccuracyMeters, inSafeArena, distanceFromCenter).getOrThrow()
            } else {
                // Reconnect cleanly without duplicating membership
                roomRef.collection("players").document(uid).update(
                    mapOf(
                        "connected" to true,
                        "lat" to lat,
                        "lng" to lng,
                        "gpsAccuracyMeters" to gpsAccuracyMeters.coerceAtLeast(0.0),
                        "distanceFromCenterMeters" to distanceFromCenter,
                        "inSafeArena" to inSafeArena,
                        "appStatus" to PlayerPresenceStatus.IN_ROOM.wireValue,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            updatePresence(PlayerPresenceStatus.IN_ROOM)
            val updatedMembers = if (alreadyMember) room.memberUids else room.memberUids + uid
            Result.success(room.copy(memberUids = updatedMembers))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "rooms/$code")
            Result.failure(e)
        }
    }

    private suspend fun upsertRoomPlayer(
        roomCode: String,
        hostUid: String,
        profile: UserProfile,
        team: TeamSide,
        lat: Double,
        lng: Double,
        gpsAccuracyMeters: Double = 0.0,
        inSafeArena: Boolean = true,
        distanceFromCenterMeters: Double = 0.0
    ): Result<Unit> = runSafeWrite("rooms/$roomCode/players") { uid ->
        val primary = WeaponsCatalog.matchWeaponBySlot(1L)
        val secondary = WeaponsCatalog.matchWeaponBySlot(2L)
        db.collection("rooms").document(roomCode).collection("players").document(uid)
            .set(
                mapOf(
                    "playerUid" to uid,
                    "roomHostUid" to hostUid,
                    "username" to profile.username,
                    "avatarId" to profile.avatarId,
                    "team" to team.wireValue,
                    "ready" to (uid == hostUid),
                    "connected" to true,
                    "hp" to WeaponsCatalog.MAX_HP.toLong(),
                    "maxHp" to WeaponsCatalog.MAX_HP.toLong(),
                    "alive" to true,
                    "primaryWeaponId" to primary.id,
                    "secondaryWeaponId" to secondary.id,
                    "activeWeaponSlot" to 1L,
                    "primaryMagAmmo" to primary.magSize.toLong(),
                    "primaryReserveAmmo" to primary.reserveMax.toLong(),
                    "secondaryMagAmmo" to secondary.magSize.toLong(),
                    "secondaryReserveAmmo" to secondary.reserveMax.toLong(),
                    "movementMode" to MovementMode.REAL_MOVEMENT.wireValue,
                    "crouching" to false,
                    "inSafeArena" to inSafeArena,
                    "distanceFromCenterMeters" to distanceFromCenterMeters,
                    "lat" to lat,
                    "lng" to lng,
                    "gpsAccuracyMeters" to gpsAccuracyMeters.coerceAtLeast(0.0),
                    "relX" to 0.0,
                    "relZ" to 0.0,
                    "sharedX" to 0.0,
                    "sharedY" to 0.0,
                    "sharedZ" to 0.0,
                    "sharedQx" to 0.0,
                    "sharedQy" to 0.0,
                    "sharedQz" to 0.0,
                    "sharedQw" to 1.0,
                    "trackingState" to "INITIALIZING",
                    "trackingConfidence" to 0.0,
                    "depthOccluded" to false,
                    "headingDeg" to 0.0,
                    "arStatus" to "UNKNOWN",
                    "appStatus" to PlayerPresenceStatus.IN_ROOM.wireValue,
                    "eliminations" to 0L,
                    "damageDealt" to 0L,
                    "comboCount" to 0L,
                    "comboPoints" to 0L,
                    "voiceMuted" to true,
                    "speaking" to false,
                    "lastHitDamage" to 0L,
                    "lastHitZone" to "",
                    "lastHitByUid" to "",
                    "lastHitShotId" to "",
                    "lastHitFromAzimuthDeg" to 0.0,
                    "lastHitAtMillis" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
    }

    private suspend fun seedSafeAmmoCrates(roomCode: String) {
        val crates = listOf(
            Triple("صندوق ذخيرة A", -35.0, 6.0),
            Triple("صندوق ذخيرة B", 42.0, 8.5),
            Triple("صندوق ذخيرة C", 120.0, 10.0)
        )
        crates.forEachIndexed { idx, (label, angle, dist) ->
            db.collection("rooms").document(roomCode)
                .collection("ammo_crates").document("crate_${idx + 1}")
                .set(
                    mapOf(
                        "label" to label,
                        "angleDeg" to angle,
                        "distanceMeters" to dist,
                        "amount" to 30L,
                        "claimed" to false,
                        "claimedByUid" to "",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
        }
    }

    suspend fun toggleReady(roomCode: String, ready: Boolean): Result<Unit> =
        runSafeWrite("rooms/$roomCode/players") { uid ->
            db.collection("rooms").document(roomCode).collection("players").document(uid)
                .update(
                    mapOf(
                        "ready" to ready,
                        "connected" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
        }

    suspend fun assignTeam(roomCode: String, targetUid: String, team: TeamSide): Result<Unit> =
        runSafeWrite("rooms/$roomCode/players/$targetUid") {
            db.collection("rooms").document(roomCode).collection("players").document(targetUid)
                .update(
                    mapOf(
                        "team" to team.wireValue,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
        }

    suspend fun calibrateArena(
        roomCode: String,
        lat: Double,
        lng: Double,
        radiusMeters: Double,
        anchorCode: String
    ): Result<Unit> = runSafeWrite("rooms/$roomCode") {
        db.collection("rooms").document(roomCode).update(
            mapOf(
                "entryMode" to ArenaEntryMode.GPS_AR.wireValue,
                "arenaLat" to lat,
                "arenaLng" to lng,
                "arenaRadiusMeters" to radiusMeters.coerceIn(5.0, 500.0),
                "arenaAnchorCode" to anchorCode.take(64),
                "arenaCalibrated" to true,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    suspend fun switchRoomEntryMode(roomCode: String, entryMode: ArenaEntryMode): Result<Unit> =
        runSafeWrite("rooms/$roomCode") {
            db.collection("rooms").document(roomCode).update(
                mapOf(
                    "entryMode" to entryMode.wireValue,
                    "arenaCalibrated" to false,
                    "sharedOriginReady" to false,
                    "calibrationMethod" to "NONE",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

    suspend fun saveSharedArCalibration(
        roomCode: String,
        calibrationMethod: String,
        cloudAnchorId: String = "",
        cloudAnchorState: String = "IDLE",
        aprilTagId: Long = 0L,
        aprilTagSizeMeters: Double = 0.16,
        depthSupported: Boolean = false,
        sharedOriginReady: Boolean = true
    ): Result<Unit> = runSafeWrite("rooms/$roomCode") {
        val cleanAnchor = cloudAnchorId.trim().take(128)
        val anchorLabel = when {
            cleanAnchor.isNotEmpty() -> "CA-${cleanAnchor.take(10)}"
            calibrationMethod == "APRILTAG_OPENCV" -> "TAG-$aprilTagId-$roomCode"
            else -> "AR-$roomCode"
        }
        db.collection("rooms").document(roomCode).update(
            mapOf(
                "entryMode" to ArenaEntryMode.SHARED_AR.wireValue,
                "calibrationMethod" to calibrationMethod.take(32),
                "cloudAnchorId" to cleanAnchor,
                "cloudAnchorState" to cloudAnchorState.take(32),
                "aprilTagId" to aprilTagId.coerceIn(0L, 586L),
                "aprilTagSizeMeters" to aprilTagSizeMeters.coerceIn(0.05, 1.5),
                "depthSupported" to depthSupported,
                "sharedOriginReady" to sharedOriginReady,
                "arenaAnchorCode" to anchorLabel.take(64),
                "arenaCalibrated" to sharedOriginReady,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    suspend fun updateMySharedPose(
        roomCode: String,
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
    ): Result<Unit> = runSafeWrite("rooms/$roomCode/players") { uid ->
        db.collection("rooms").document(roomCode).collection("players").document(uid)
            .update(
                mapOf(
                    "sharedX" to sharedX.coerceIn(-250.0, 250.0),
                    "sharedY" to sharedY.coerceIn(-50.0, 50.0),
                    "sharedZ" to sharedZ.coerceIn(-250.0, 250.0),
                    "sharedQx" to sharedQx.coerceIn(-1.05, 1.05),
                    "sharedQy" to sharedQy.coerceIn(-1.05, 1.05),
                    "sharedQz" to sharedQz.coerceIn(-1.05, 1.05),
                    "sharedQw" to sharedQw.coerceIn(-1.05, 1.05),
                    "headingDeg" to headingDeg,
                    "trackingState" to trackingState.take(24),
                    "trackingConfidence" to trackingConfidence.coerceIn(0.0, 1.0),
                    "depthOccluded" to depthOccluded,
                    "arStatus" to arStatus.take(40),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
    }

    suspend fun calibrateCameraScanArena(
        roomCode: String,
        widthMeters: Double,
        depthMeters: Double,
        markers: List<ScannedMarker>,
        players: List<RoomPlayer>
    ): Result<Unit> = runSafeWrite("rooms/$roomCode") {
        val anchorCode = "SCAN-$roomCode-${System.currentTimeMillis().toString().takeLast(4)}"
        db.collection("rooms").document(roomCode).update(
            mapOf(
                "entryMode" to ArenaEntryMode.CAMERA_SCAN.wireValue,
                "arenaWidthMeters" to widthMeters.coerceIn(4.0, 200.0),
                "arenaDepthMeters" to depthMeters.coerceIn(4.0, 200.0),
                "scannedPlayerCount" to markers.size.toLong().coerceIn(0L, 12L),
                "arenaAnchorCode" to anchorCode.take(64),
                "arenaCalibrated" to true,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()

        // Assign relative coordinates & initial headings to room members from the scan markers
        players.forEachIndexed { idx, p ->
            val marker = markers.getOrNull(idx)
            val rx = marker?.relX ?: ((idx - (players.size - 1) / 2.0) * 3.0)
            val rz = marker?.relZ ?: 4.0
            val hd = marker?.headingDeg ?: 0.0
            db.collection("rooms").document(roomCode).collection("players").document(p.playerUid)
                .update(
                    mapOf(
                        "relX" to rx,
                        "relZ" to rz,
                        "headingDeg" to hd,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
        }
    }

    suspend fun startMatch(room: GameRoom, players: List<RoomPlayer>): Result<Unit> {
        val blockReason = GameRulesMath.validateMatchStart(
            arenaCalibrated = room.arenaCalibrated,
            playerCount = players.size,
            allPlayersReady = players.all { it.ready },
            allPlayersInSafeArena = players.all { it.inSafeArena },
            entryMode = room.entryMode
        )
        if (blockReason != null) {
            return Result.failure(IllegalStateException(blockReason))
        }
        return runSafeWrite("rooms/${room.roomCode}") {
            val endsAt = System.currentTimeMillis() + (room.roundDurationMinutes * 60_000L)
            db.collection("rooms").document(room.roomCode).update(
                mapOf(
                    "status" to RoomStatus.ACTIVE.wireValue,
                    "currentRound" to 1L,
                    "roundEndsAtMillis" to endsAt,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            updatePresence(PlayerPresenceStatus.IN_MATCH)
        }
    }

    // -------------------- Private Room Text Chat --------------------

    fun observeChatMessages(roomCode: String): Flow<List<RoomChatMessage>> =
        db.collection("rooms").document(roomCode).collection("chat_messages")
            .orderBy("createdAt", Query.Direction.ASCENDING)
            .limitToLast(100)
            .snapshots()
            .map { it.toObjects(RoomChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }

    suspend fun sendChatMessage(
        roomCode: String,
        sender: UserProfile,
        rawText: String
    ): Result<Unit> {
        val clean = rawText.trim()
        if (clean.isEmpty()) return Result.success(Unit)
        if (clean.length > 300) {
            return Result.failure(IllegalArgumentException("الرسالة طويلة جدًا (الحد الأقصى 300 حرف)"))
        }
        return runSafeWrite("rooms/$roomCode/chat_messages") { uid ->
            val msgId = "msg_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"
            db.collection("rooms").document(roomCode).collection("chat_messages").document(msgId)
                .set(
                    mapOf(
                        "senderUid" to uid,
                        "senderName" to sender.username.take(40).ifBlank { "لاعب" },
                        "senderAvatarId" to sender.avatarId.take(64),
                        "text" to clean,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
        }
    }

    suspend fun updateMyCombatState(
        roomCode: String,
        fields: Map<String, Any>
    ): Result<Unit> = runSafeWrite("rooms/$roomCode/players") { uid ->
        val mutable = fields.toMutableMap()
        mutable["updatedAt"] = FieldValue.serverTimestamp()
        db.collection("rooms").document(roomCode).collection("players").document(uid)
            .update(mutable).await()
    }

    /**
     * Trusted hit validation executed inside a Firestore transaction:
     * - Deduplicates replay shots via immutable `/rooms/{roomCode}/shot_events/{shotId}`
     * - Reads authoritative target & attacker state inside the transaction
     * - Computes zone-aware damage via [CombatEngine.computeShotDamage] capped at 260
     * - Updates target HP, alive state, attacker damage/eliminations, and logs diagnostic event
     */
    suspend fun applyValidatedShot(
        roomCode: String,
        attacker: RoomPlayer,
        target: RoomPlayer,
        weaponId: String,
        hitZone: HitZone,
        distanceMeters: Double,
        shotId: String,
        roundNumber: Long,
        comboStreak: Int = 1,
        comboBonusPoints: Int = 10,
        shooterAzimuthDeg: Double = 0.0,
        trackingSource: String = "SPATIAL"
    ): Result<HitDiagnosticRecord?> {
        if (hitZone == HitZone.NONE || shotId.isBlank()) return Result.success(null)
        return try {
            val uid = requireUserId()
            if (target.playerUid == uid) return Result.success(null)

            val roomRef = db.collection("rooms").document(roomCode)
            val dedupRef = roomRef.collection("shot_events").document(shotId)
            val targetRef = roomRef.collection("players").document(target.playerUid)
            val attackerRef = roomRef.collection("players").document(uid)
            val eventRef = roomRef.collection("events").document("ev_$shotId")

            val weapon = if (weaponId == WeaponsCatalog.MATCH_SECONDARY_ID) {
                WeaponsCatalog.matchWeaponBySlot(2L)
            } else {
                WeaponsCatalog.matchWeaponBySlot(1L)
            }
            val dmg = CombatEngine.computeShotDamage(weapon, hitZone, distanceMeters, comboStreak)
                .coerceIn(0, WeaponsCatalog.MAX_TRUSTED_SHOT_DAMAGE)
            if (dmg <= 0) return Result.success(null)

            val now = System.currentTimeMillis()
            val diagnostic = db.runTransaction { tx ->
                val dedupSnap = tx.get(dedupRef)
                if (dedupSnap.exists()) return@runTransaction null

                val targetSnap = tx.get(targetRef)
                val attackerSnap = tx.get(attackerRef)
                if (!targetSnap.exists() || !attackerSnap.exists()) return@runTransaction null

                val attackerTeam = attackerSnap.getString("team") ?: TeamSide.ALPHA.wireValue
                val targetTeam = targetSnap.getString("team") ?: TeamSide.BRAVO.wireValue
                if (attackerTeam != TeamSide.SOLO.wireValue && targetTeam == attackerTeam) {
                    return@runTransaction null
                }

                val isAlive = targetSnap.getBoolean("alive") ?: false
                val hpBefore = (targetSnap.getLong("hp") ?: 0L).toInt().coerceAtLeast(0)
                if (!isAlive || hpBefore <= 0) return@runTransaction null

                val hpAfter = (hpBefore - dmg).coerceAtLeast(0)
                val eliminated = hpAfter == 0

                // Compute incoming hit direction relative to target facing angle
                val hitFromAzimuth = ((shooterAzimuthDeg + 180.0) % 360.0 + 360.0) % 360.0

                tx.set(
                    dedupRef,
                    mapOf(
                        "shotId" to shotId,
                        "shooterUid" to uid,
                        "targetUid" to target.playerUid,
                        "weaponId" to weapon.id,
                        "hitZone" to hitZone.wireValue,
                        "damage" to dmg.toLong(),
                        "hpBefore" to hpBefore.toLong(),
                        "hpAfter" to hpAfter.toLong(),
                        "roundNumber" to roundNumber.coerceIn(1L, 5L),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                tx.update(
                    targetRef,
                    mapOf(
                        "hp" to hpAfter.toLong(),
                        "alive" to !eliminated,
                        "lastHitDamage" to dmg.toLong(),
                        "lastHitZone" to hitZone.wireValue,
                        "lastHitByUid" to uid,
                        "lastHitShotId" to shotId,
                        "lastHitFromAzimuthDeg" to hitFromAzimuth,
                        "lastHitAtMillis" to now,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                val prevDmg = attackerSnap.getLong("damageDealt") ?: 0L
                val prevElims = attackerSnap.getLong("eliminations") ?: 0L
                val prevComboPts = attackerSnap.getLong("comboPoints") ?: 0L
                tx.update(
                    attackerRef,
                    mapOf(
                        "damageDealt" to (prevDmg + dmg.toLong()),
                        "eliminations" to (prevElims + if (eliminated) 1L else 0L),
                        "comboCount" to comboStreak.toLong().coerceAtLeast(0L),
                        "comboPoints" to (prevComboPts + comboBonusPoints.toLong().coerceAtLeast(0L)),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                tx.set(
                    eventRef,
                    mapOf(
                        "actorUid" to uid,
                        "actorName" to attacker.username.take(40),
                        "targetUid" to target.playerUid,
                        "targetName" to target.username.take(40),
                        "weaponId" to weapon.id,
                        "hitZone" to hitZone.wireValue,
                        "hpBefore" to hpBefore.toLong(),
                        "hpAfter" to hpAfter.toLong(),
                        "shotId" to shotId,
                        "type" to if (eliminated) "ELIM" else "HIT",
                        "value" to dmg.toLong(),
                        "roundNumber" to roundNumber.coerceIn(1L, 5L),
                        "eventTimeMillis" to now,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                HitDiagnosticRecord(
                    shotId = shotId,
                    shooterUid = uid,
                    shooterName = attacker.username.take(40),
                    targetUid = target.playerUid,
                    targetName = target.username.take(40),
                    weaponId = weapon.id,
                    hitZone = hitZone,
                    damage = dmg,
                    comboBonusPoints = comboBonusPoints,
                    comboStreak = comboStreak,
                    hpBefore = hpBefore,
                    hpAfter = hpAfter,
                    eliminated = eliminated,
                    trackingSource = trackingSource,
                    timestampMillis = now
                )
            }.await()

            if (diagnostic != null) {
                Log.i(
                    "RiftArenaCombat",
                    "shot=${diagnostic.shotId} src=${diagnostic.trackingSource} shooter=${diagnostic.shooterUid} target=${diagnostic.targetUid} " +
                        "weapon=${diagnostic.weaponId} zone=${diagnostic.hitZone.wireValue} dmg=${diagnostic.damage} " +
                        "combo=${diagnostic.comboStreak}(+${diagnostic.comboBonusPoints}) " +
                        "hp=${diagnostic.hpBefore}->${diagnostic.hpAfter} elim=${diagnostic.eliminated}"
                )
            }
            Result.success(diagnostic)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "rooms/$roomCode/players/${target.playerUid}")
            Result.failure(e)
        }
    }

    suspend fun claimAmmoCrate(
        roomCode: String,
        crate: AmmoCrate,
        player: RoomPlayer,
        roundNumber: Long
    ): Result<Unit> = runSafeWrite("rooms/$roomCode/ammo_crates/${crate.docId}") { uid ->
        db.collection("rooms").document(roomCode).collection("ammo_crates").document(crate.docId)
            .update(
                mapOf(
                    "claimed" to true,
                    "claimedByUid" to uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        val primarySpec = WeaponsCatalog.matchWeaponBySlot(1L)
        val secondarySpec = WeaponsCatalog.matchWeaponBySlot(2L)
        val addAmmo = crate.amount
        db.collection("rooms").document(roomCode).collection("players").document(uid)
            .update(
                mapOf(
                    "primaryReserveAmmo" to (player.primaryReserveAmmo + addAmmo).coerceAtMost(primarySpec.reserveMax.toLong()),
                    "secondaryReserveAmmo" to (player.secondaryReserveAmmo + addAmmo / 2).coerceAtMost(secondarySpec.reserveMax.toLong()),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        logEvent(roomCode, uid, player.username, "", "AMMO_PICKUP", addAmmo, roundNumber)
    }

    suspend fun requestGlobalPause(room: GameRoom, player: RoomPlayer): Result<Unit> =
        runSafeWrite("rooms/${room.roomCode}") { uid ->
            val now = System.currentTimeMillis()
            if (room.pauseCooldownEndsAtMillis > now) {
                throw IllegalStateException("يرجى الانتظار قبل استخدام الإيقاف الجماعي مجددًا")
            }
            db.collection("rooms").document(room.roomCode).update(
                mapOf(
                    "status" to RoomStatus.COUNTDOWN_PAUSE.wireValue,
                    "pauseRequestedBy" to uid,
                    "pauseRequestedByName" to player.username,
                    "pauseCountdownEndsAtMillis" to (now + 2000L),
                    "pauseCooldownEndsAtMillis" to (now + 25_000L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logEvent(room.roomCode, uid, player.username, "", "PAUSE_REQUEST", 2L, room.currentRound)
        }

    suspend fun finalizeGlobalPause(roomCode: String): Result<Unit> =
        runSafeWrite("rooms/$roomCode") {
            db.collection("rooms").document(roomCode).update(
                mapOf(
                    "status" to RoomStatus.PAUSED.wireValue,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

    suspend fun triggerEmergencyStop(room: GameRoom, player: RoomPlayer): Result<Unit> =
        runSafeWrite("rooms/${room.roomCode}") { uid ->
            db.collection("rooms").document(room.roomCode).update(
                mapOf(
                    "status" to RoomStatus.EMERGENCY_STOP.wireValue,
                    "pauseRequestedBy" to uid,
                    "pauseRequestedByName" to player.username,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logEvent(room.roomCode, uid, player.username, "", "EMERGENCY_STOP", 0L, room.currentRound)
        }

    suspend fun resumeMatch(room: GameRoom): Result<Unit> =
        runSafeWrite("rooms/${room.roomCode}") {
            val endsAt = System.currentTimeMillis() + (room.roundDurationMinutes * 60_000L)
            db.collection("rooms").document(room.roomCode).update(
                mapOf(
                    "status" to RoomStatus.ACTIVE.wireValue,
                    "roundEndsAtMillis" to endsAt,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

    suspend fun finishRoundOrMatch(
        room: GameRoom,
        alphaWonRound: Boolean,
        myPlayer: RoomPlayer,
        allPlayers: List<RoomPlayer>
    ): Result<Unit> = runSafeWrite("rooms/${room.roomCode}") { uid ->
        val nextAlpha = room.teamAlphaScore + if (alphaWonRound) 1L else 0L
        val nextBravo = room.teamBravoScore + if (!alphaWonRound) 1L else 0L
        val isMatchOver = room.currentRound >= room.totalRounds
        if (!isMatchOver) {
            val nextEnds = System.currentTimeMillis() + (room.roundDurationMinutes * 60_000L)
            db.collection("rooms").document(room.roomCode).update(
                mapOf(
                    "currentRound" to (room.currentRound + 1L),
                    "teamAlphaScore" to nextAlpha,
                    "teamBravoScore" to nextBravo,
                    "roundEndsAtMillis" to nextEnds,
                    "status" to RoomStatus.ACTIVE.wireValue,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            allPlayers.forEach { p ->
                val pSpec = WeaponsCatalog.matchWeaponBySlot(1L)
                val sSpec = WeaponsCatalog.matchWeaponBySlot(2L)
                db.collection("rooms").document(room.roomCode).collection("players").document(p.playerUid)
                    .update(
                        mapOf(
                            "hp" to WeaponsCatalog.MAX_HP.toLong(),
                            "alive" to true,
                            "crouching" to false,
                            "primaryMagAmmo" to pSpec.magSize.toLong(),
                            "primaryReserveAmmo" to pSpec.reserveMax.toLong(),
                            "secondaryMagAmmo" to sSpec.magSize.toLong(),
                            "secondaryReserveAmmo" to sSpec.reserveMax.toLong(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
            }
        } else {
            val winnerLabel = when {
                room.mode == GameMode.BATTLE_ROYALE.wireValue -> myPlayer.username
                nextAlpha > nextBravo -> "الفريق الأزرق"
                nextBravo > nextAlpha -> "الفريق الأحمر"
                else -> "تعادل"
            }
            db.collection("rooms").document(room.roomCode).update(
                mapOf(
                    "teamAlphaScore" to nextAlpha,
                    "teamBravoScore" to nextBravo,
                    "winnerLabel" to winnerLabel,
                    "status" to RoomStatus.FINISHED.wireValue,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            recordMatchResult(room, myPlayer, nextAlpha >= nextBravo, nextAlpha, nextBravo, uid)
        }
    }

    private suspend fun recordMatchResult(
        room: GameRoom,
        player: RoomPlayer,
        won: Boolean,
        alphaScore: Long,
        bravoScore: Long,
        uid: String
    ) {
        val score = player.damageDealt + (player.eliminations * 120L) + if (won) 200L else 50L
        db.collection("users").document(uid).collection("match_history").document("m_${room.roomCode}_${System.currentTimeMillis()}")
            .set(
                mapOf(
                    "roomCode" to room.roomCode,
                    "mode" to room.mode,
                    "formation" to room.formation,
                    "won" to won,
                    "roundsWon" to if (player.team == TeamSide.ALPHA.wireValue) alphaScore else bravoScore,
                    "roundsLost" to if (player.team == TeamSide.ALPHA.wireValue) bravoScore else alphaScore,
                    "score" to score,
                    "eliminations" to player.eliminations,
                    "damageDealt" to player.damageDealt,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

        val userSnap = db.collection("users").document(uid).get().await()
        val prevMatches = userSnap.getLong("totalMatches") ?: 0L
        val prevWins = userSnap.getLong("wins") ?: 0L
        val prevLosses = userSnap.getLong("losses") ?: 0L
        val prevRounds = userSnap.getLong("roundsPlayed") ?: 0L
        val prevPoints = userSnap.getLong("performancePoints") ?: 0L
        val prevBest = userSnap.getLong("bestScore") ?: 0L
        val prevXp = userSnap.getLong("xp") ?: 0L
        val newXp = prevXp + score
        val newLevel = (1L + newXp / 500L).coerceAtMost(999L)

        db.collection("users").document(uid).update(
            mapOf(
                "totalMatches" to (prevMatches + 1L),
                "wins" to (prevWins + if (won) 1L else 0L),
                "losses" to (prevLosses + if (!won) 1L else 0L),
                "roundsPlayed" to (prevRounds + room.totalRounds),
                "performancePoints" to (prevPoints + score),
                "bestScore" to maxOf(prevBest, score),
                "xp" to newXp,
                "level" to newLevel,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        db.collection("player_cards").document(uid).update(
            mapOf(
                "level" to newLevel,
                "wins" to (prevWins + if (won) 1L else 0L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    suspend fun logEvent(
        roomCode: String,
        actorUid: String,
        actorName: String,
        targetUid: String,
        type: String,
        value: Long,
        roundNumber: Long,
        targetName: String = "",
        weaponId: String = "",
        hitZone: String = "",
        hpBefore: Long = 0L,
        hpAfter: Long = 0L,
        shotId: String = ""
    ) {
        try {
            val eventId = "ev_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"
            db.collection("rooms").document(roomCode).collection("events").document(eventId)
                .set(
                    mapOf(
                        "actorUid" to actorUid,
                        "actorName" to actorName,
                        "targetUid" to targetUid,
                        "targetName" to targetName,
                        "weaponId" to weaponId,
                        "hitZone" to hitZone,
                        "hpBefore" to hpBefore,
                        "hpAfter" to hpAfter,
                        "shotId" to shotId,
                        "type" to type,
                        "value" to value,
                        "roundNumber" to roundNumber.coerceIn(1L, 5L),
                        "eventTimeMillis" to System.currentTimeMillis(),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "rooms/$roomCode/events")
        }
    }

    private suspend fun runSafeWrite(path: String, block: suspend (String) -> Unit): Result<Unit> =
        try {
            val uid = requireUserId()
            block(uid)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
}

class UsernameTakenException : Exception(
    "تعذر استخدام هذا الاسم، يوجد لاعب آخر يستخدمه. يرجى اختيار اسم آخر"
)
