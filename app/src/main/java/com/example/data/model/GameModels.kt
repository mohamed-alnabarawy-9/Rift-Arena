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
    SHARED_AR(
        "SHARED_AR",
        "ساحة AR مشتركة (نفس المكان)",
        "لعب جماعي حقيقي في نفس الغرفة عبر ARCore Motion Tracking + Cloud Anchors أو علامة AprilTag + Depth API (بدون الحاجة لـ GPS)"
    ),
    GPS_AR(
        "GPS_AR",
        "وضع GPS + AR",
        "تحديد الساحة بالموقع الجغرافي وكود QR ومراقبة حدود الأمان (خارجي اختياري)"
    ),
    CAMERA_SCAN(
        "CAMERA_SCAN",
        "وضع مسح الكاميرا (بدون GPS)",
        "مسح ميداني مباشر بالكاميرا لتحديد حدود الساحة ومواقع اللاعبين واتجاهاتهم دون حفظ صور أو تعرّف على الوجوه"
    );

    companion object {
        fun fromWire(value: String?): ArenaEntryMode =
            entries.firstOrNull { it.wireValue == value } ?: SHARED_AR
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
    REAL_MOVEMENT("REAL_MOVEMENT", "حركة حقيقية + استشعار", "التحرك الفعلي بأمان مع كشف الانحناء عبر المستشعرات وARCore");

    companion object {
        fun fromWire(value: String?): MovementMode = REAL_MOVEMENT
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
    ALPHA("ALPHA", "الفريق الأزرق"),
    BRAVO("BRAVO", "الفريق الأحمر"),
    SOLO("SOLO", "فردي");

    companion object {
        fun fromWire(value: String?): TeamSide =
            entries.firstOrNull { it.wireValue == value } ?: ALPHA
    }
}

enum class FireMode(val wireValue: String, val labelAr: String) {
    SEMI_AUTO("SEMI_AUTO", "نصف آلي"),
    FULL_AUTO("FULL_AUTO", "آلي مستمر"),
    BOLT_ACTION("BOLT_ACTION", "طلقة واحدة / تلقيم يدوي")
}

/**
 * Final 4 weapon classes specified for RIFT ARENA FPS:
 * 1. Pistols
 * 2. Automatic Machine Guns / SMGs
 * 3. Assault Rifles
 * 4. Long-Range Sniper Rifles
 */
enum class WeaponCategory(val wireValue: String, val labelAr: String, val shortAr: String) {
    PISTOL("PISTOL", "مسدسات", "مسدس"),
    AUTOMATIC_SMG("AUTOMATIC_SMG", "رشاشات آلية", "رشاش آلي"),
    ASSAULT_RIFLE("ASSAULT_RIFLE", "بنادق هجومية", "هجومي"),
    SNIPER("SNIPER", "قناصات بعيدة المدى", "قناصة");

    companion object {
        fun fromWire(value: String?): WeaponCategory =
            entries.firstOrNull { it.wireValue == value } ?: ASSAULT_RIFLE
    }
}

enum class WeaponMeshStyle {
    PISTOL_DEAGLE,
    PISTOL_G18,
    PISTOL_ENERGY,
    SMG_MP40,
    SMG_P90,
    SMG_MP5,
    LMG_M249,
    AR_M4,
    AR_AK,
    AR_SCAR,
    SNIPER_AWM,
    SNIPER_M82B,
    SNIPER_ENERGY
}

enum class WeaponSfxProfile {
    PISTOL,
    HEAVY_PISTOL,
    ENERGY_PISTOL,
    SMG,
    LMG,
    RIFLE,
    HEAVY_RIFLE,
    SNIPER,
    ENERGY_SNIPER
}

data class WeaponSpec(
    val id: String,
    val nameAr: String,
    val nameEn: String,
    val typeAr: String,
    val category: WeaponCategory,
    val fireMode: FireMode,
    val meshStyle: WeaponMeshStyle,
    val sfxProfile: WeaponSfxProfile,
    val damage: Int,
    val headshotMultiplier: Float,
    val fireRateMs: Long,
    val boltCycleMs: Long = 0L,
    val rangeMeters: Int,
    val magSize: Int,
    val reserveAmmo: Int,
    val reloadTimeMs: Long,
    val accuracy: Int,
    val recoilKick: Float,
    val scopeZoom: Float = 1.6f,
    val accentColor: Color,
    val metalTint: Color = Color(0xFF283038),
    val descriptionAr: String = "",
    @DrawableRes val drawableRes: Int? = null
) {
    val reserveMax: Int get() = reserveAmmo
    val isSniper: Boolean get() = category == WeaponCategory.SNIPER
    val isFullAuto: Boolean get() = fireMode == FireMode.FULL_AUTO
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
    val secondaryWeaponId: String = "g18_tactical",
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

data class GlobalPlayerStats(
    val totalRegisteredPlayers: Long = 0L,
    val userRank: Long = 0L,
    val isFirstRegistration: Boolean = false,
    val lastRefreshedMillis: Long = 0L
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
    val entryMode: String = ArenaEntryMode.SHARED_AR.wireValue,
    val arenaLat: Double = 0.0,
    val arenaLng: Double = 0.0,
    val arenaRadiusMeters: Double = 45.0,
    val arenaWidthMeters: Double = 16.0,
    val arenaDepthMeters: Double = 12.0,
    val scannedPlayerCount: Long = 0L,
    val arenaAnchorCode: String = "",
    @get:PropertyName("arenaCalibrated") @set:PropertyName("arenaCalibrated") var arenaCalibrated: Boolean = false,
    val cloudAnchorId: String = "",
    val cloudAnchorState: String = "IDLE",
    val calibrationMethod: String = "NONE",
    val aprilTagId: Long = 0L,
    val aprilTagSizeMeters: Double = 0.16,
    @get:PropertyName("depthSupported") @set:PropertyName("depthSupported") var depthSupported: Boolean = false,
    @get:PropertyName("sharedOriginReady") @set:PropertyName("sharedOriginReady") var sharedOriginReady: Boolean = false,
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
    val hp: Long = 1000L,
    val maxHp: Long = 1000L,
    @get:PropertyName("alive") @set:PropertyName("alive") var alive: Boolean = true,
    val primaryWeaponId: String = "m4_vanguard",
    val secondaryWeaponId: String = "g18_tactical",
    val activeWeaponSlot: Long = 1L, // 1=Automatic Rifle, 2=Standard Pistol
    val primaryMagAmmo: Long = 30L,
    val primaryReserveAmmo: Long = 120L,
    val secondaryMagAmmo: Long = 12L,
    val secondaryReserveAmmo: Long = 48L,
    @get:PropertyName("crouching") @set:PropertyName("crouching") var crouching: Boolean = false,
    val movementMode: String = MovementMode.REAL_MOVEMENT.wireValue,
    @get:PropertyName("inSafeArena") @set:PropertyName("inSafeArena") var inSafeArena: Boolean = true,
    val distanceFromCenterMeters: Double = 0.0,
    val lat: Double = 0.0,
    val lng: Double = 0.0,
    val gpsAccuracyMeters: Double = 0.0,
    val relX: Double = 0.0,
    val relZ: Double = 0.0,
    val sharedX: Double = 0.0,
    val sharedY: Double = 0.0,
    val sharedZ: Double = 0.0,
    val sharedQx: Double = 0.0,
    val sharedQy: Double = 0.0,
    val sharedQz: Double = 0.0,
    val sharedQw: Double = 1.0,
    val trackingState: String = "INITIALIZING",
    val trackingConfidence: Double = 0.0,
    @get:PropertyName("depthOccluded") @set:PropertyName("depthOccluded") var depthOccluded: Boolean = false,
    val headingDeg: Double = 0.0,
    val arStatus: String = "UNKNOWN",
    val appStatus: String = PlayerPresenceStatus.IN_ROOM.wireValue,
    val eliminations: Long = 0L,
    val damageDealt: Long = 0L,
    val comboCount: Long = 0L,
    val comboPoints: Long = 0L,
    @get:PropertyName("voiceMuted") @set:PropertyName("voiceMuted") var voiceMuted: Boolean = true,
    @get:PropertyName("speaking") @set:PropertyName("speaking") var speaking: Boolean = false,
    val lastHitDamage: Long = 0L,
    val lastHitZone: String = "",
    val lastHitByUid: String = "",
    val lastHitShotId: String = "",
    val lastHitFromAzimuthDeg: Double = 0.0,
    val lastHitAtMillis: Long = 0L,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

data class MatchEvent(
    @DocumentId val docId: String = "",
    val actorUid: String = "",
    val actorName: String = "",
    val targetUid: String = "",
    val targetName: String = "",
    val weaponId: String = "",
    val hitZone: String = "",
    val hpBefore: Long = 0L,
    val hpAfter: Long = 0L,
    val shotId: String = "",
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

data class ScannedMarker(
    val id: String,
    val label: String,
    val normX: Float,
    val normY: Float,
    val relX: Double,
    val relZ: Double,
    val headingDeg: Double,
    val confidence: Float,
    val source: String = "SCAN"
)

data class GameSettings(
    val aimSensitivity: Float = 1.0f,
    val reticleSize: Float = 1.0f,
    val sfxVolume: Float = 0.85f,
    val voiceVolume: Float = 0.85f,
    val vibrationEnabled: Boolean = true,
    val graphicsQuality: GraphicsQuality = GraphicsQuality.MEDIUM,
    val effectsQuality: GraphicsQuality = GraphicsQuality.MEDIUM,
    val buttonScale: Float = 1.0f,
    val movementMode: MovementMode = MovementMode.REAL_MOVEMENT,
    val sensorCrouchEnabled: Boolean = true,
    val crouchSensitivity: Float = 1.0f,
    val fallbackCrouchToggleEnabled: Boolean = false,
    val showHudTips: Boolean = true,
    val tutorialCompleted: Boolean = false,
    val cachedTotalPlayers: Long = 0L,
    val cachedPlayerRank: Long = 0L,
    val lastGlobalStatsRefreshMillis: Long = 0L,
    val reduceDamageEffects: Boolean = false,
    val privacyForegroundLocationOnly: Boolean = true,
    val privacyNoVideoRecording: Boolean = true
)
