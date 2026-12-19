package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class GameMode(val wireValue: String, val labelAr: String, val subtitleAr: String) {
    TEAM_BATTLE("TEAM_BATTLE", "مباريات الفرق", "معركة جماعية تكتيكية بين الفريق الأخضر والأحمر"),
    BATTLE_ROYALE("BATTLE_ROYALE", "باتل رويال", "البقاء للأقوى داخل الساحة الآمنة");

    companion object {
        fun fromWire(value: String?): GameMode =
            entries.firstOrNull { it.wireValue == value } ?: TEAM_BATTLE
    }
}

enum class TeamFormation(
    val code: String,
    val labelAr: String,
    val alphaSize: Int,
    val bravoSize: Int,
    val maxPlayers: Int,
    val mode: GameMode
) {
    ONE_V_ONE("1v1", "1 ضد 1", 1, 1, 2, GameMode.TEAM_BATTLE),
    TWO_V_ONE("2v1", "2 ضد 1", 2, 1, 3, GameMode.TEAM_BATTLE),
    TWO_V_TWO("2v2", "2 ضد 2", 2, 2, 4, GameMode.TEAM_BATTLE),
    THREE_V_ONE("3v1", "3 ضد 1", 3, 1, 4, GameMode.TEAM_BATTLE),
    THREE_V_TWO("3v2", "3 ضد 2", 3, 2, 5, GameMode.TEAM_BATTLE),
    THREE_V_THREE("3v3", "3 ضد 3", 3, 3, 6, GameMode.TEAM_BATTLE),
    FOUR_V_FOUR("4v4", "4 ضد 4", 4, 4, 8, GameMode.TEAM_BATTLE),
    FIVE_V_FIVE("5v5", "5 ضد 5", 5, 5, 10, GameMode.TEAM_BATTLE),
    SIX_V_SIX("6v6", "6 ضد 6", 6, 6, 12, GameMode.TEAM_BATTLE),
    BR_SOLO("BR_SOLO", "فردي (حتى 12)", 0, 0, 12, GameMode.BATTLE_ROYALE),
    BR_SQUAD("BR_SQUAD", "فرق (حتى 12)", 6, 6, 12, GameMode.BATTLE_ROYALE);

    companion object {
        val teamFormations: List<TeamFormation> = entries.filter { it.mode == GameMode.TEAM_BATTLE }
        val brFormations: List<TeamFormation> = entries.filter { it.mode == GameMode.BATTLE_ROYALE }
        fun fromCode(code: String?): TeamFormation =
            entries.firstOrNull { it.code == code } ?: ONE_V_ONE
    }
}

enum class MovementMode(val wireValue: String, val labelAr: String, val descAr: String) {
    REAL_MOVEMENT(
        "REAL_MOVEMENT",
        "حركة حقيقية",
        "تتحرك برجليك داخل الساحة وتتابع الكاميرا ومستشعرات ARCore حركتك"
    ),
    VIRTUAL_MOVEMENT(
        "VIRTUAL_MOVEMENT",
        "حركة بالأزرار",
        "تحكم افتراضي عبر أزرار الشاشة مع بقاء الكاميرا موجهة للعالم الحقيقي"
    );

    companion object {
        fun fromWire(value: String?): MovementMode =
            entries.firstOrNull { it.wireValue == value } ?: REAL_MOVEMENT
    }
}

enum class RoomStatus(val wireValue: String, val labelAr: String) {
    LOBBY("LOBBY", "في الانتظار"),
    CALIBRATING("CALIBRATING", "جاري معايرة الساحة"),
    COUNTDOWN_PAUSE("COUNTDOWN_PAUSE", "إيقاف خلال ثانيتين"),
    PAUSED("PAUSED", "متوقفة مؤقتًا"),
    EMERGENCY_STOP("EMERGENCY_STOP", "توقف طوارئ فوري"),
    ACTIVE("ACTIVE", "المباراة جارية"),
    ROUND_END("ROUND_END", "انتهت الجولة"),
    FINISHED("FINISHED", "انتهت المباراة");

    companion object {
        fun fromWire(value: String?): RoomStatus =
            entries.firstOrNull { it.wireValue == value } ?: LOBBY
    }
}

enum class TeamSide(val wireValue: String, val labelAr: String) {
    ALPHA("ALPHA", "الفريق الأخضر"),
    BRAVO("BRAVO", "الفريق الأحمر"),
    SOLO("SOLO", "فردي");

    companion object {
        fun fromWire(value: String?): TeamSide =
            entries.firstOrNull { it.wireValue == value } ?: ALPHA
    }
}

enum class GraphicsQuality(val wireValue: String, val labelAr: String) {
    LOW("LOW", "منخفضة"),
    MEDIUM("MEDIUM", "متوسطة"),
    HIGH("HIGH", "عالية");

    companion object {
        fun fromWire(value: String?): GraphicsQuality =
            entries.firstOrNull { it.wireValue == value } ?: HIGH
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val docId: String = "",
    val userId: String = "",
    val username: String = "",
    val usernameKey: String = "",
    val avatarId: String = "tactical_1",
    val frameId: String = "gold_hex",
    val nameColorHex: String = "#F4F6F8",
    val level: Long = 1L,
    val xp: Long = 0L,
    val totalMatches: Long = 0L,
    val wins: Long = 0L,
    val losses: Long = 0L,
    val roundsPlayed: Long = 0L,
    val performancePoints: Long = 0L,
    val bestScore: Long = 0L,
    val primaryWeaponId: String = "pulse_pistol",
    val secondaryWeaponId: String = "burst_blaster",
    val movementMode: String = MovementMode.REAL_MOVEMENT.wireValue,
    val status: String = "ONLINE",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PlayerCard(
    @DocumentId val docId: String = "",
    val userId: String = "",
    val username: String = "",
    val usernameKey: String = "",
    val avatarId: String = "tactical_1",
    val frameId: String = "gold_hex",
    val nameColorHex: String = "#F4F6F8",
    val level: Long = 1L,
    val wins: Long = 0L,
    val status: String = "ONLINE",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FriendEntry(
    @DocumentId val docId: String = "",
    val friendUid: String = "",
    val friendUsername: String = "",
    val friendAvatarId: String = "tactical_1",
    val friendLevel: Long = 1L,
    val status: String = "ACCEPTED",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MatchHistoryEntry(
    @DocumentId val docId: String = "",
    val roomCode: String = "",
    val mode: String = GameMode.TEAM_BATTLE.wireValue,
    val formation: String = "1v1",
    val won: Boolean = false,
    val roundsWon: Long = 0L,
    val roundsLost: Long = 0L,
    val score: Long = 0L,
    val eliminations: Long = 0L,
    val damageDealt: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Invite(
    @DocumentId val docId: String = "",
    val fromUid: String = "",
    val fromUsername: String = "",
    val fromAvatarId: String = "tactical_1",
    val toUid: String = "",
    val type: String = "FRIEND_REQUEST",
    val roomCode: String = "",
    val roomName: String = "",
    val status: String = "PENDING",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GameRoom(
    @DocumentId val docId: String = "",
    val roomCode: String = "",
    val name: String = "",
    val hostUid: String = "",
    val mode: String = GameMode.TEAM_BATTLE.wireValue,
    val formation: String = "1v1",
    val maxPlayers: Long = 2L,
    val roundDurationMinutes: Long = 3L,
    val totalRounds: Long = 4L,
    val currentRound: Long = 1L,
    val roundEndsAtMillis: Long = 0L,
    val status: String = RoomStatus.LOBBY.wireValue,
    val arenaLat: Double = 0.0,
    val arenaLng: Double = 0.0,
    val arenaRadiusMeters: Double = 45.0,
    val arenaAnchorCode: String = "",
    val arenaCalibrated: Boolean = false,
    val teamAlphaScore: Long = 0L,
    val teamBravoScore: Long = 0L,
    val winnerLabel: String = "",
    val pauseRequestedBy: String = "",
    val pauseRequestedByName: String = "",
    val pauseCountdownEndsAtMillis: Long = 0L,
    val pauseCooldownEndsAtMillis: Long = 0L,
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RoomPlayer(
    @DocumentId val docId: String = "",
    val playerUid: String = "",
    val roomHostUid: String = "",
    val username: String = "",
    val avatarId: String = "tactical_1",
    val team: String = TeamSide.ALPHA.wireValue,
    val ready: Boolean = false,
    val connected: Boolean = true,
    val hp: Long = 200L,
    val maxHp: Long = 200L,
    val alive: Boolean = true,
    val primaryWeaponId: String = "pulse_pistol",
    val secondaryWeaponId: String = "burst_blaster",
    val activeWeaponSlot: Long = 1L,
    val primaryMagAmmo: Long = 15L,
    val primaryReserveAmmo: Long = 60L,
    val secondaryMagAmmo: Long = 18L,
    val secondaryReserveAmmo: Long = 72L,
    val knivesLeft: Long = 10L,
    val glooWallsLeft: Long = 2L,
    val movementMode: String = MovementMode.REAL_MOVEMENT.wireValue,
    val inSafeArena: Boolean = true,
    val distanceFromCenterMeters: Double = 0.0,
    val lat: Double = 0.0,
    val lng: Double = 0.0,
    val eliminations: Long = 0L,
    val damageDealt: Long = 0L,
    val voiceMuted: Boolean = false,
    val speaking: Boolean = false,
    val lastHitDamage: Long = 0L,
    val lastHitAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GlooWall(
    @DocumentId val docId: String = "",
    val ownerUid: String = "",
    val ownerName: String = "",
    val roundNumber: Long = 1L,
    val posX: Double = 0.0,
    val posY: Double = 0.0,
    val posZ: Double = 2.0,
    val headingDeg: Double = 0.0,
    val distanceMeters: Double = 2.0,
    val hp: Long = 250L,
    val expiresAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MatchEvent(
    @DocumentId val docId: String = "",
    val actorUid: String = "",
    val actorName: String = "",
    val targetUid: String = "",
    val type: String = "",
    val value: Long = 0L,
    val roundNumber: Long = 1L,
    val eventTimeMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AmmoCrate(
    @DocumentId val docId: String = "",
    val label: String = "صندوق ذخيرة",
    val angleDeg: Double = 0.0,
    val distanceMeters: Double = 4.0,
    val amount: Long = 30L,
    val claimed: Boolean = false,
    val claimedByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RoomChatMessage(
    @DocumentId val docId: String = "",
    val senderUid: String = "",
    val senderName: String = "",
    val senderAvatarId: String = "tactical_1",
    val text: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
data class GameSettings(
    val aimSensitivity: Float = 1.0f,
    val reticleSize: Float = 1.0f,
    val aimAssistEnabled: Boolean = false,
    val sfxVolume: Float = 0.85f,
    val voiceVolume: Float = 0.85f,
    val vibrationEnabled: Boolean = true,
    val graphicsQuality: GraphicsQuality = GraphicsQuality.HIGH,
    val effectsQuality: GraphicsQuality = GraphicsQuality.HIGH,
    val buttonScale: Float = 1.0f,
    val twoFingerCompact: Boolean = false,
    val movementMode: MovementMode = MovementMode.REAL_MOVEMENT,
    val privacyForegroundLocationOnly: Boolean = true,
    val privacyNoVideoRecording: Boolean = true
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
