package com.example.data.model

import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.Color
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.PropertyName
import java.util.Locale

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class GameMode(val wireValue: String, val labelAr: String, val descriptionAr: String) {
    TEAM_BATTLE("TEAM_BATTLE", "معركة الفرق", "تحدي فرق من 1 ضد 1 حتى 6 ضد 6 داخل الساحة الآمنة"),
    BATTLE_ROYALE("BATTLE_ROYALE", "باتل رويال", "معركة مفتوحة حتى 12 لاعبًا — آخر صامد أو فريق منتصر");

    companion object {
        fun fromWire(value: String?): GameMode =
            entries.firstOrNull { it.wireValue == value } ?: TEAM_BATTLE
    }
}

enum class ArenaEntryMode(val wireValue: String, val labelAr: String, val descAr: String) {
    GPS_AR(
        "GPS_AR",
        "وضع GPS + AR",
        "تحديد الساحة بالموقع الجغرافي وكود QR ومراقبة حدود الأمان"
    ),
    CAMERA_SCAN(
        "CAMERA_SCAN",
        "وضع مسح الكاميرا (بدون GPS)",
        "مسح ميداني مباشر بالكاميرا لتحديد حدود الساحة ومواقع اللاعبين واتجاهاتهم دون حفظ صور أو تعرّف على الوجوه"
    );

    companion object {
        fun fromWire(value: String?): ArenaEntryMode =
            entries.firstOrNull { it.wireValue == value } ?: GPS_AR
    }
}

enum class PlayerPresenceStatus(val wireValue: String, val labelAr: String) {
    ONLINE("ONLINE", "متصل"),
    OFFLINE("OFFLINE", "غير متصل"),
    IN_ROOM("IN_ROOM", "داخل غرفة"),
    IN_MATCH("IN_MATCH", "داخل مباراة");

    companion object {
        fun fromWire(value: String?): PlayerPresenceStatus =
            entries.firstOrNull { it.wireValue == value?.uppercase(Locale.ROOT) } ?: OFFLINE
    }
}

enum class TeamFormation(
    val code: String,
    val labelAr: String,
    val maxPlayers: Int,
    val mode: GameMode
) {
    ONE_V_ONE("1v1", "1 ضد 1", 2, GameMode.TEAM_BATTLE),
    TWO_V_ONE("2v1", "2 ضد 1", 3, GameMode.TEAM_BATTLE),
    TWO_V_TWO("2v2", "2 ضد 2", 4, GameMode.TEAM_BATTLE),
    THREE_V_ONE("3v1", "3 ضد 1", 4, GameMode.TEAM_BATTLE),
    THREE_V_TWO("3v2", "3 ضد 2", 5, GameMode.TEAM_BATTLE),
    THREE_V_THREE("3v3", "3 ضد 3", 6, GameMode.TEAM_BATTLE),
    FOUR_V_FOUR("4v4", "4 ضد 4", 8, GameMode.TEAM_BATTLE),
    FIVE_V_FIVE("5v5", "5 ضد 5", 10, GameMode.TEAM_BATTLE),
    SIX_V_SIX("6v6", "6 ضد 6", 12, GameMode.TEAM_BATTLE),
    BR_SOLO("SOLO_BR", "فردي (حتى 12)", 12, GameMode.BATTLE_ROYALE),
    BR_DUO("DUO_BR", "ثنائي (حتى 12)", 12, GameMode.BATTLE_ROYALE),
    BR_SQUAD("SQUAD_BR", "فريق (حتى 12)", 12, GameMode.BATTLE_ROYALE);

    companion object {
        val teamFormations: List<TeamFormation>
            get() = entries.filter { it.mode == GameMode.TEAM_BATTLE }

        val battleRoyaleFormations: List<TeamFormation>
            get() = entries.filter { it.mode == GameMode.BATTLE_ROYALE }

        fun fromCode(code: String?): TeamFormation =
            entries.firstOrNull { it.code == code } ?: ONE_V_ONE
    }
}

enum class MovementMode(val wireValue: String, val labelAr: String, val descAr: String) {
    REAL_MOVEMENT("REAL_MOVEMENT", "حركة حقيقية", "التحرك الفعلي بأمان داخل حدود الساحة"),
    VIRTUAL_MOVEMENT("VIRTUAL_MOVEMENT", "تحكم افتراضي", "التنقل عبر أزرار افتراضية مع ثباتك في مكانك");

    companion object {
        fun fromWire(value: String?): MovementMode =
            entries.firstOrNull { it.wireValue == value } ?: REAL_MOVEMENT
    }
}

enum class GraphicsQuality(val wireValue: String, val labelAr: String) {
    LOW("LOW", "منخفضة"),
    MEDIUM("MEDIUM", "متوسطة"),
    HIGH("HIGH", "عالية");

    companion object {
        fun fromWire(value: String?): GraphicsQuality =
            entries.firstOrNull { it.wireValue == value } ?: MEDIUM
    }
}

enum class RoomStatus(val wireValue: String, val labelAr: String) {
    LOBBY("LOBBY", "في الانتظار"),
    CALIBRATING("CALIBRATING", "معايرة الساحة"),
    COUNTDOWN_PAUSE("COUNTDOWN_PAUSE", "إيقاف وشيك"),
    PAUSED("PAUSED", "موقوفة مؤقتًا"),
    EMERGENCY_STOP("EMERGENCY_STOP", "إيقاف طارئ"),
    ACTIVE("ACTIVE", "المباراة جارية"),
    ROUND_END("ROUND_END", "نهاية الجولة"),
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

enum class WeaponCategory(val wireValue: String, val labelAr: String, val shortAr: String) {
    ASSAULT_RIFLE("ASSAULT_RIFLE", "بنادق هجومية", "هجومي"),
    SMG("SMG", "رشاشات خفيفة", "خفيف"),
    SHOTGUN("SHOTGUN", "بنادق شوتجن", "شوتجن"),
    SNIPER("SNIPER", "بنادق قنص", "قناصة"),
    PISTOL("PISTOL", "مسدسات", "مسدسات"),
    MACHINE_GUN("MACHINE_GUN", "رشاشات ثقيلة", "ثقيل"),
    EXTRA("EXTRA", "أسلحة خاصة وتكتيكية", "خاص");

    companion object {
        fun fromWire(value: String?): WeaponCategory =
            entries.firstOrNull { it.wireValue == value } ?: ASSAULT_RIFLE
    }
}

enum class WeaponMeshStyle {
    AR_M4,
    AR_AK,
    AR_SCAR,
    SMG_MP40,
    SMG_P90,
    SMG_MP5,
    SHOTGUN_M1887,
    SHOTGUN_M1014,
    SHOTGUN_SPAS12,
    SNIPER_AWM,
    SNIPER_M82B,
    SNIPER_ENERGY,
    PISTOL_DEAGLE,
    PISTOL_G18,
    PISTOL_ENERGY,
    LMG_M249,
    LMG_M60,
    EXTRA_MARKSMAN,
    EXTRA_ENERGY_BOW,
    EXTRA_ENERGY_LAUNCHER,
    EXTRA_COMBAT_KNIFE
}

enum class WeaponSfxProfile {
    RIFLE,
    HEAVY_RIFLE,
    SMG,
    SHOTGUN,
    SNIPER,
    ENERGY_SNIPER,
    PISTOL,
    HEAVY_PISTOL,
    ENERGY_PISTOL,
    LMG,
    BOW,
    LAUNCHER,
    KNIFE
}

data class WeaponSpec(
    val id: String,
    val nameAr: String,
    val nameEn: String,
    val typeAr: String,
    val category: WeaponCategory,
    val meshStyle: WeaponMeshStyle,
    val sfxProfile: WeaponSfxProfile,
    val damage: Int,
    val fireRateMs: Long,
    val rangeMeters: Int,
    val magSize: Int,
    val reserveAmmo: Int,
    val reloadTimeMs: Long,
    val accuracy: Int,
    val recoilKick: Float,
    val accentColor: Color,
    val metalTint: Color = Color(0xFF2B343C),
    val descriptionAr: String = "",
    val isMelee: Boolean = false,
    val burstCount: Int = 1,
    @DrawableRes val drawableRes: Int? = null
) {
    val reserveMax: Int get() = reserveAmmo
}

data class AvatarPreset(
    val id: String,
    val labelAr: String,
    val accentColor: Color,
    val useGeneratedImage: Boolean = false
)

data class FramePreset(
    val id: String,
    val labelAr: String,
    val color: Color
)

data class UserProfile(
    @DocumentId val docId: String = "",
    val userId: String = "",
    val username: String = "",
    val usernameKey: String = "",
    val avatarId: String = "tactical_1",
    val frameId: String = "gold_hex",
    val nameColorHex: String = "#D4AF37",
    val level: Long = 1L,
    val xp: Long = 0L,
    val totalMatches: Long = 0L,
    val wins: Long = 0L,
    val losses: Long = 0L,
    val roundsPlayed: Long = 0L,
    val performancePoints: Long = 0L,
    val bestScore: Long = 0L,
    val primaryWeaponId: String = "m4_vanguard",
    val secondaryWeaponId: String = "deagle_apex",
    val movementMode: String = MovementMode.REAL_MOVEMENT.wireValue,
    val status: String = PlayerPresenceStatus.ONLINE.wireValue,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

data class PlayerCard(
    @DocumentId val docId: String = "",
    val userId: String = "",
    val username: String = "",
    val usernameKey: String = "",
    val avatarId: String = "tactical_1",
    val frameId: String = "gold_hex",
    val nameColorHex: String = "#D4AF37",
    val level: Long = 1L,
    val wins: Long = 0L,
    val status: String = PlayerPresenceStatus.ONLINE.wireValue,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

data class FriendEntry(
    @DocumentId val docId: String = "",
    val friendUid: String = "",
    val friendUsername: String = "",
    val friendAvatarId: String = "tactical_1",
    val friendLevel: Long = 1L,
    val status: String = "ACCEPTED",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

data class MatchHistoryEntry(
    @DocumentId val docId: String = "",
    val roomCode: String = "",
    val mode: String = GameMode.TEAM_BATTLE.wireValue,
    val formation: String = TeamFormation.ONE_V_ONE.code,
    @get:PropertyName("won") @set:PropertyName("won") var won: Boolean = false,
    val roundsWon: Long = 0L,
    val roundsLost: Long = 0L,
    val score: Long = 0L,
    val eliminations: Long = 0L,
    val damageDealt: Long = 0L,
    val createdAt: Timestamp? = null
)

data class Invite(
    @DocumentId val docId: String = "",
    val fromUid: String = "",
    val fromUsername: String = "",
    val fromAvatarId: String = "tactical_1",
    val toUid: String = "",
    val type: String = "FRIEND_REQUEST", // FRIEND_REQUEST | ROOM_INVITE
    val roomCode: String = "",
    val roomName: String = "",
    val status: String = "PENDING", // PENDING | ACCEPTED | REJECTED
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

data class GameRoom(
    @DocumentId val docId: String = "",
    val roomCode: String = "",
    val name: String = "",
    val hostUid: String = "",
    val mode: String = GameMode.TEAM_BATTLE.wireValue,
    val formation: String = TeamFormation.ONE_V_ONE.code,
    val maxPlayers: Long = 2L,
    val roundDurationMinutes: Long = 3L,
    val totalRounds: Long = 4L,
    val currentRound: Long = 1L,
    val roundEndsAtMillis: Long = 0L,
    val status: String = RoomStatus.LOBBY.wireValue,
    val entryMode: String = ArenaEntryMode.GPS_AR.wireValue,
    val arenaLat: Double = 0.0,
    val arenaLng: Double = 0.0,
    val arenaRadiusMeters: Double = 45.0,
    val arenaWidthMeters: Double = 16.0,
    val arenaDepthMeters: Double = 12.0,
    val scannedPlayerCount: Long = 0L,
    val arenaAnchorCode: String = "",
    @get:PropertyName("arenaCalibrated") @set:PropertyName("arenaCalibrated") var arenaCalibrated: Boolean = false,
    val teamAlphaScore: Long = 0L,
    val teamBravoScore: Long = 0L,
    val winnerLabel: String = "",
    val pauseRequestedBy: String = "",
    val pauseRequestedByName: String = "",
    val pauseCountdownEndsAtMillis: Long = 0L,
    val pauseCooldownEndsAtMillis: Long = 0L,
    val memberUids: List<String> = emptyList(),
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

data class RoomPlayer(
    @DocumentId val docId: String = "",
    val playerUid: String = "",
    val roomHostUid: String = "",
    val username: String = "",
    val avatarId: String = "tactical_1",
    val team: String = TeamSide.ALPHA.wireValue,
    @get:PropertyName("ready") @set:PropertyName("ready") var ready: Boolean = false,
    @get:PropertyName("connected") @set:PropertyName("connected") var connected: Boolean = true,
    val hp: Long = 200L,
    val maxHp: Long = 200L,
    @get:PropertyName("alive") @set:PropertyName("alive") var alive: Boolean = true,
    val primaryWeaponId: String = "m4_vanguard",
    val secondaryWeaponId: String = "deagle_apex",
    val activeWeaponSlot: Long = 1L, // 1=Primary, 2=Secondary, 3=Knife
    val primaryMagAmmo: Long = 30L,
    val primaryReserveAmmo: Long = 120L,
    val secondaryMagAmmo: Long = 7L,
    val secondaryReserveAmmo: Long = 35L,
    val knivesLeft: Long = 10L,
    val glooWallsLeft: Long = 2L,
    val movementMode: String = MovementMode.REAL_MOVEMENT.wireValue,
    @get:PropertyName("inSafeArena") @set:PropertyName("inSafeArena") var inSafeArena: Boolean = true,
    val distanceFromCenterMeters: Double = 0.0,
    val lat: Double = 0.0,
    val lng: Double = 0.0,
    val gpsAccuracyMeters: Double = 0.0,
    val relX: Double = 0.0,
    val relZ: Double = 0.0,
    val headingDeg: Double = 0.0,
    val arStatus: String = "UNKNOWN",
    val appStatus: String = PlayerPresenceStatus.IN_ROOM.wireValue,
    val eliminations: Long = 0L,
    val damageDealt: Long = 0L,
    @get:PropertyName("voiceMuted") @set:PropertyName("voiceMuted") var voiceMuted: Boolean = true,
    @get:PropertyName("speaking") @set:PropertyName("speaking") var speaking: Boolean = false,
    val lastHitDamage: Long = 0L,
    val lastHitAtMillis: Long = 0L,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

data class GlooWall(
    @DocumentId val docId: String = "",
    val ownerUid: String = "",
    val ownerName: String = "",
    val roundNumber: Long = 1L,
    val posX: Double = 0.0,
    val posY: Double = 0.0,
    val posZ: Double = 2.4,
    val headingDeg: Double = 0.0,
    val distanceMeters: Double = 2.4,
    val hp: Long = 160L,
    val expiresAtMillis: Long = 0L,
    val createdAt: Timestamp? = null
)

data class MatchEvent(
    @DocumentId val docId: String = "",
    val actorUid: String = "",
    val actorName: String = "",
    val targetUid: String = "",
    val type: String = "",
    val value: Long = 0L,
    val roundNumber: Long = 1L,
    val eventTimeMillis: Long = 0L,
    val createdAt: Timestamp? = null
)

data class AmmoCrate(
    @DocumentId val docId: String = "",
    val label: String = "صندوق ذخيرة",
    val angleDeg: Double = 0.0,
    val distanceMeters: Double = 6.0,
    val amount: Long = 24L,
    @get:PropertyName("claimed") @set:PropertyName("claimed") var claimed: Boolean = false,
    val claimedByUid: String = "",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

data class RoomChatMessage(
    @DocumentId val docId: String = "",
    val senderUid: String = "",
    val senderName: String = "",
    val senderAvatarId: String = "tactical_1",
    val text: String = "",
    val createdAt: Timestamp? = null
)

/**
 * Privacy-safe marker produced by the on-device CameraX silhouette/motion analyzer
 * or manually confirmed during optional CAMERA_SCAN arena setup.
 * Zero personal images or facial data are ever saved or transmitted.
 */
data class ScannedMarker(
    val id: String,
    val label: String,
    val normX: Float,
    val normY: Float,
    val relX: Double,
    val relZ: Double,
    val headingDeg: Double,
    val confidence: Float,
    val source: String = "SCAN" // SCAN | MANUAL
)

data class GameSettings(
    val aimSensitivity: Float = 1.0f,
    val reticleSize: Float = 1.0f,
    val aimAssistEnabled: Boolean = false,
    val sfxVolume: Float = 0.85f,
    val voiceVolume: Float = 0.85f,
    val vibrationEnabled: Boolean = true,
    val graphicsQuality: GraphicsQuality = GraphicsQuality.MEDIUM,
    val effectsQuality: GraphicsQuality = GraphicsQuality.MEDIUM,
    val buttonScale: Float = 1.0f,
    val twoFingerCompact: Boolean = false,
    val movementMode: MovementMode = MovementMode.REAL_MOVEMENT,
    val privacyForegroundLocationOnly: Boolean = true,
    val privacyNoVideoRecording: Boolean = true
)
