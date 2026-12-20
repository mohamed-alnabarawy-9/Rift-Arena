package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.model.AmmoCrate
import com.example.data.model.ArenaEntryMode
import com.example.data.model.FriendEntry
import com.example.data.model.GameMode
import com.example.data.model.GameRoom
import com.example.data.model.GlooWall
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
                    "primaryWeaponId" to "m4_vanguard",
                    "secondaryWeaponId" to "deagle_apex",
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

    fun observeGlooWalls(roomCode: String): Flow<List<GlooWall>> =
        db.collection("rooms").document(roomCode).collection("gloo_walls")
            .snapshots()
            .map { it.toObjects(GlooWall::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }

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
        val anchorCode = if (entryMode == ArenaEntryMode.CAMERA_SCAN) "SCAN-$code" else "QR-$code"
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
                    "arenaLat" to if (entryMode == ArenaEntryMode.CAMERA_SCAN) 0.0 else arenaLat,
                    "arenaLng" to if (entryMode == ArenaEntryMode.CAMERA_SCAN) 0.0 else arenaLng,
                    "arenaRadiusMeters" to arenaRadiusMeters.coerceIn(5.0, 500.0),
                    "arenaWidthMeters" to 16.0,
                    "arenaDepthMeters" to 12.0,
                    "scannedPlayerCount" to 0L,
                    "arenaAnchorCode" to anchorCode,
                    "arenaCalibrated" to calibrated,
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
                arenaLat = if (entryMode == ArenaEntryMode.CAMERA_SCAN) 0.0 else arenaLat,
                arenaLng = if (entryMode == ArenaEntryMode.CAMERA_SCAN) 0.0 else arenaLng,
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
        val primary = WeaponsCatalog.byId(profile.primaryWeaponId)
        val secondary = WeaponsCatalog.byId(profile.secondaryWeaponId)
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
                    "knivesLeft" to WeaponsCatalog.MAX_KNIVES_PER_ROUND.toLong(),
                    "glooWallsLeft" to WeaponsCatalog.MAX_GLOO_WALLS_PER_ROUND.toLong(),
                    "movementMode" to profile.movementMode,
                    "inSafeArena" to inSafeArena,
                    "distanceFromCenterMeters" to distanceFromCenterMeters,
                    "lat" to lat,
                    "lng" to lng,
                    "gpsAccuracyMeters" to gpsAccuracyMeters.coerceAtLeast(0.0),
                    "relX" to 0.0,
                    "relZ" to 0.0,
                    "headingDeg" to 0.0,
                    "arStatus" to "UNKNOWN",
                    "appStatus" to PlayerPresenceStatus.IN_ROOM.wireValue,
                    "eliminations" to 0L,
                    "damageDealt" to 0L,
                    "voiceMuted" to true,
                    "speaking" to false,
                    "lastHitDamage" to 0L,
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

    suspend fun applyHitDamage(
        roomCode: String,
        attacker: RoomPlayer,
        target: RoomPlayer,
        damage: Int,
        roundNumber: Long
    ): Result<Boolean> {
        return try {
            val uid = requireUserId()
            val newHp = GameRulesMath.calculateRemainingHp(target.hp.toInt(), damage)
            val eliminated = newHp == 0 && target.alive
            val now = System.currentTimeMillis()

            db.collection("rooms").document(roomCode).collection("players").document(target.playerUid)
                .update(
                    mapOf(
                        "hp" to newHp.toLong(),
                        "alive" to (newHp > 0),
                        "lastHitDamage" to damage.toLong(),
                        "lastHitAtMillis" to now,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()

            db.collection("rooms").document(roomCode).collection("players").document(uid)
                .update(
                    mapOf(
                        "damageDealt" to (attacker.damageDealt + damage.toLong()),
                        "eliminations" to (attacker.eliminations + if (eliminated) 1L else 0L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()

            logEvent(
                roomCode = roomCode,
                actorUid = uid,
                actorName = attacker.username,
                targetUid = target.playerUid,
                type = if (eliminated) "ELIM" else "HIT",
                value = damage.toLong(),
                roundNumber = roundNumber
            )
            Result.success(eliminated)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "rooms/$roomCode/players/${target.playerUid}")
            Result.failure(e)
        }
    }

    suspend fun deployGlooWall(
        roomCode: String,
        player: RoomPlayer,
        headingDeg: Double,
        roundNumber: Long
    ): Result<Unit> = runSafeWrite("rooms/$roomCode/gloo_walls") { uid ->
        val wallId = "gw_${UUID.randomUUID().toString().take(8)}"
        val now = System.currentTimeMillis()
        val radians = Math.toRadians(headingDeg)
        val dist = 2.4
        db.collection("rooms").document(roomCode).collection("gloo_walls").document(wallId)
            .set(
                mapOf(
                    "ownerUid" to uid,
                    "ownerName" to player.username,
                    "roundNumber" to roundNumber,
                    "posX" to kotlin.math.sin(radians) * dist,
                    "posY" to 0.0,
                    "posZ" to kotlin.math.cos(radians) * dist,
                    "headingDeg" to headingDeg,
                    "distanceMeters" to dist,
                    "hp" to WeaponsCatalog.GLOO_WALL_MAX_HP.toLong(),
                    "expiresAtMillis" to (now + WeaponsCatalog.GLOO_WALL_DURATION_MS),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

        db.collection("rooms").document(roomCode).collection("players").document(uid)
            .update(
                mapOf(
                    "glooWallsLeft" to (player.glooWallsLeft - 1L).coerceAtLeast(0L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

        logEvent(roomCode, uid, player.username, "", "GLOO_WALL", 1L, roundNumber)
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
        val primarySpec = WeaponsCatalog.byId(player.primaryWeaponId)
        val secondarySpec = WeaponsCatalog.byId(player.secondaryWeaponId)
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
                val pSpec = WeaponsCatalog.byId(p.primaryWeaponId)
                val sSpec = WeaponsCatalog.byId(p.secondaryWeaponId)
                db.collection("rooms").document(room.roomCode).collection("players").document(p.playerUid)
                    .update(
                        mapOf(
                            "hp" to WeaponsCatalog.MAX_HP.toLong(),
                            "alive" to true,
                            "knivesLeft" to WeaponsCatalog.MAX_KNIVES_PER_ROUND.toLong(),
                            "glooWallsLeft" to WeaponsCatalog.MAX_GLOO_WALLS_PER_ROUND.toLong(),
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
                nextAlpha > nextBravo -> "الفريق الأخضر"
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
        roundNumber: Long
    ) {
        try {
            val eventId = "ev_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"
            db.collection("rooms").document(roomCode).collection("events").document(eventId)
                .set(
                    mapOf(
                        "actorUid" to actorUid,
                        "actorName" to actorName,
                        "targetUid" to targetUid,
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
