package com.example.data.repository

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

fun handleFirestoreError(
    exception: Throwable,
    operationType: OperationType,
    path: String?
): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val currentUser = try {
        FirebaseAuth.getInstance().currentUser
    } catch (_: Exception) {
        null
    }

    val providerInfoList = currentUser?.providerData?.map { provider ->
        JSONObject().apply {
            put("providerId", provider.providerId)
            put("email", provider.email)
        }
    } ?: emptyList()

    val authInfoJson = JSONObject().apply {
        put("userId", currentUser?.uid)
        put("email", currentUser?.email)
        put("emailVerified", currentUser?.isEmailVerified)
        put("tenantId", currentUser?.tenantId)
        put("providerInfo", JSONArray(providerInfoList))
    }

    val errorInfoJson = JSONObject().apply {
        put("error", rootError.message ?: rootError.toString())
        put("operationType", operationType.value)
        put("path", path)
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    return jsonString
}

/**
 * Normalizes any Arabic or English player username into a safe Firestore document ID
 * matching `^[a-zA-Z0-9_\\-]+$`, guaranteeing case-insensitive global uniqueness.
 */
object GameRulesMath {
    const val MAX_GPS_ACCURACY_BUFFER_METERS = 40.0

    fun toUsernameKey(rawName: String): String {
        val cleaned = rawName.trim().lowercase(java.util.Locale.ROOT).replace(Regex("\\s+"), "_")
        if (cleaned.matches(Regex("^[a-z0-9_\\-]{2,30}$"))) {
            return "u_$cleaned"
        }
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(cleaned.toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString("") { String.format(java.util.Locale.ROOT, "%02x", it) }.take(24)
        return "h_$hex"
    }

    fun generateRoomCode(): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return buildString {
            repeat(6) {
                append(chars.random())
            }
        }
    }

    fun haversineDistanceMeters(
        lat1: Double,
        lng1: Double,
        lat2: Double,
        lng2: Double
    ): Double {
        val earthRadiusMeters = 6_371_000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLng / 2).pow(2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return earthRadiusMeters * c
    }

    fun isWithinSafeArena(
        playerLat: Double,
        playerLng: Double,
        arenaLat: Double,
        arenaLng: Double,
        radiusMeters: Double,
        accuracyMeters: Double = 0.0
    ): Boolean {
        if (arenaLat == 0.0 && arenaLng == 0.0) return true
        if (playerLat == 0.0 && playerLng == 0.0) return false
        val buffer = accuracyMeters.coerceIn(0.0, MAX_GPS_ACCURACY_BUFFER_METERS)
        return haversineDistanceMeters(playerLat, playerLng, arenaLat, arenaLng) <= (radiusMeters + buffer)
    }

    fun isWithinArenaWithAccuracy(
        playerLat: Double,
        playerLng: Double,
        arenaLat: Double,
        arenaLng: Double,
        radiusMeters: Double,
        accuracyMeters: Double = 0.0
    ): Pair<Boolean, Double> {
        if (arenaLat == 0.0 && arenaLng == 0.0) return true to 0.0
        if (playerLat == 0.0 && playerLng == 0.0) return false to -1.0
        val dist = haversineDistanceMeters(playerLat, playerLng, arenaLat, arenaLng)
        val buffer = accuracyMeters.coerceIn(0.0, MAX_GPS_ACCURACY_BUFFER_METERS)
        return (dist <= radiusMeters + buffer) to dist
    }

    fun calculateRemainingHp(currentHp: Int, damage: Int): Int =
        (currentHp - damage.coerceAtLeast(0)).coerceAtLeast(0)

    fun calculateReload(magAmmo: Int, magSize: Int, reserveAmmo: Int): Pair<Int, Int> {
        val needed = (magSize - magAmmo).coerceAtLeast(0)
        val loaded = minOf(needed, reserveAmmo.coerceAtLeast(0))
        return (magAmmo + loaded) to (reserveAmmo - loaded)
    }

    fun shouldAutoSwitchToKnife(
        primaryMag: Int,
        primaryReserve: Int,
        secondaryMag: Int,
        secondaryReserve: Int
    ): Boolean = primaryMag <= 0 && primaryReserve <= 0 && secondaryMag <= 0 && secondaryReserve <= 0

    /**
     * Validates that a private match can legally start.
     * Supports both GPS_AR and optional CAMERA_SCAN (non-GPS) entry modes.
     * Returns null if ready, or a clear Arabic reason blocking start.
     */
    fun validateMatchStart(
        arenaCalibrated: Boolean,
        playerCount: Int,
        allPlayersReady: Boolean,
        allPlayersInSafeArena: Boolean,
        entryMode: String = "GPS_AR"
    ): String? {
        if (playerCount < 2) {
            return "لا يمكن بدء المباراة: يلزم وجود لاعبين اثنين على الأقل داخل الغرفة الخاصة."
        }
        if (!arenaCalibrated) {
            return if (entryMode == "CAMERA_SCAN") {
                "لا يمكن بدء المباراة: يجب إتمام مسح الساحة بالكاميرا وتأكيد حدودها أولًا."
            } else {
                "لا يمكن بدء المباراة: يجب معايرة ساحة اللعب (GPS + رمز QR) أولًا."
            }
        }
        if (!allPlayersReady) {
            return "لا يمكن بدء المباراة: جميع المشاركين يجب أن يؤكدوا الجاهزية."
        }
        if (entryMode != "CAMERA_SCAN" && !allPlayersInSafeArena) {
            return "لا يمكن بدء المباراة: يوجد لاعب خارج حدود الساحة الآمنة."
        }
        return null
    }
}
