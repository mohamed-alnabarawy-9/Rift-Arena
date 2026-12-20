package com.example.ar

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.data.model.WeaponSfxProfile
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.ar.core.ArCoreApk
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

private const val TAG_AR = "RiftArenaAR"
private const val TAG_GPS = "RiftArenaGPS"

data class ArCoreStatus(
    val supported: Boolean = false,
    val installed: Boolean = false,
    val needsUpdate: Boolean = false,
    val checking: Boolean = false,
    val wireCode: String = "UNKNOWN",
    val messageAr: String = "جاري فحص توافق ARCore..."
)

data class GpsHardwareStatus(
    val hasFinePermission: Boolean = false,
    val hasCoarsePermission: Boolean = false,
    val gpsProviderEnabled: Boolean = false,
    val networkProviderEnabled: Boolean = false,
    val locationServicesEnabled: Boolean = false,
    val diagnosticMessageAr: String = ""
) {
    val hasAnyLocationPermission: Boolean get() = hasFinePermission || hasCoarsePermission
    val isReady: Boolean get() = hasAnyLocationPermission && locationServicesEnabled
}

object ArCoreHelper {
    fun checkAvailability(context: Context): ArCoreStatus {
        return try {
            val availability = ArCoreApk.getInstance().checkAvailability(context)
            Log.d(TAG_AR, "ARCore availability = $availability")
            when (availability) {
                ArCoreApk.Availability.SUPPORTED_INSTALLED -> ArCoreStatus(
                    supported = true,
                    installed = true,
                    needsUpdate = false,
                    checking = false,
                    wireCode = "SUPPORTED_INSTALLED",
                    messageAr = "ARCore مدعوم ومثبّت وجاهز للتتبع المكاني."
                )
                ArCoreApk.Availability.SUPPORTED_APK_TOO_OLD -> ArCoreStatus(
                    supported = true,
                    installed = true,
                    needsUpdate = true,
                    checking = false,
                    wireCode = "SUPPORTED_APK_TOO_OLD",
                    messageAr = "خدمات Google Play لـ AR تحتاج تحديثًا للحصول على تتبع أفضل."
                )
                ArCoreApk.Availability.SUPPORTED_NOT_INSTALLED -> ArCoreStatus(
                    supported = true,
                    installed = false,
                    needsUpdate = true,
                    checking = false,
                    wireCode = "SUPPORTED_NOT_INSTALLED",
                    messageAr = "الجهاز يدعم ARCore ولكن الخدمة غير مثبّتة — يمكنك التثبيت أو استخدام وضع مسح الكاميرا."
                )
                ArCoreApk.Availability.UNKNOWN_CHECKING -> ArCoreStatus(
                    supported = false,
                    installed = false,
                    checking = true,
                    wireCode = "UNKNOWN_CHECKING",
                    messageAr = "جاري التحقق من توفر ARCore..."
                )
                else -> ArCoreStatus(
                    supported = false,
                    installed = false,
                    checking = false,
                    wireCode = availability.name,
                    messageAr = "ARCore غير متاح — يعمل وضع CameraX + المستشعرات أو وضع مسح الكاميرا."
                )
            }
        } catch (e: Exception) {
            Log.w(TAG_AR, "ARCore availability check failed: ${e.message}")
            ArCoreStatus(
                supported = false,
                installed = false,
                checking = false,
                wireCode = "ERROR",
                messageAr = "تعذر فحص ARCore — يعمل وضع CameraX التوافقي."
            )
        }
    }

    /**
     * Prompts the user to install or update Google Play Services for AR when supported.
     * Returns true if already installed and ready.
     */
    fun requestInstallOrUpdate(activity: Activity): Boolean {
        return try {
            val result = ArCoreApk.getInstance().requestInstall(activity, true)
            Log.d(TAG_AR, "ARCore requestInstall = $result")
            result == ArCoreApk.InstallStatus.INSTALLED
        } catch (e: Exception) {
            Log.w(TAG_AR, "ARCore requestInstall failed: ${e.message}")
            false
        }
    }
}

fun checkGpsHardwareStatus(context: Context): GpsHardwareStatus {
    val hasFine = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_FINE_LOCATION
    ) == PackageManager.PERMISSION_GRANTED
    val hasCoarse = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_COARSE_LOCATION
    ) == PackageManager.PERMISSION_GRANTED
    val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    val gpsOn = try {
        lm?.isProviderEnabled(LocationManager.GPS_PROVIDER) == true
    } catch (_: Exception) {
        false
    }
    val netOn = try {
        lm?.isProviderEnabled(LocationManager.NETWORK_PROVIDER) == true
    } catch (_: Exception) {
        false
    }
    val servicesOn = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            lm?.isLocationEnabled == true
        } else {
            gpsOn || netOn
        }
    } catch (_: Exception) {
        gpsOn || netOn
    }

    val message = when {
        !hasFine && !hasCoarse ->
            "إذن الموقع غير مفعّل. فعّل الإذن أو استخدم وضع مسح الكاميرا (بدون GPS)."
        !servicesOn ->
            "خدمة الموقع (GPS) مغلقة في إعدادات الهاتف. افتح الإعدادات وشغّل الموقع."
        !hasFine && hasCoarse ->
            "الموقع التقريبي فقط مفعّل — يُفضّل تفعيل الموقع الدقيق لثبات حدود الساحة."
        !gpsOn && netOn ->
            "إشارة GPS الفضائية غير مفعّلة (الشبكة فقط) — قد تقل الدقة داخل المباني."
        else ->
            "GPS جاهز ويعمل بشكل طبيعي."
    }

    Log.d(
        TAG_GPS,
        "GPS status: fine=$hasFine coarse=$hasCoarse gpsOn=$gpsOn netOn=$netOn servicesOn=$servicesOn"
    )
    return GpsHardwareStatus(
        hasFinePermission = hasFine,
        hasCoarsePermission = hasCoarse,
        gpsProviderEnabled = gpsOn,
        networkProviderEnabled = netOn,
        locationServicesEnabled = servicesOn,
        diagnosticMessageAr = message
    )
}

data class OrientationState(
    val azimuthDeg: Float = 0f,
    val pitchDeg: Float = 0f,
    val rollDeg: Float = 0f,
    val sensorSource: String = "ROTATION_VECTOR"
)

fun observeDeviceOrientation(context: Context): Flow<OrientationState> = callbackFlow {
    val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    val rotationVector = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    val accelSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    val magnetSensor = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)

    val rotationMatrix = FloatArray(9)
    val orientation = FloatArray(3)
    val lastAccel = FloatArray(3)
    val lastMagnet = FloatArray(3)
    var hasAccel = false
    var hasMagnet = false
    var lastEmit = 0L

    fun emitOrientation(source: String) {
        val now = System.currentTimeMillis()
        if (now - lastEmit < 50L) return
        lastEmit = now
        SensorManager.getOrientation(rotationMatrix, orientation)
        val az = ((Math.toDegrees(orientation[0].toDouble()).toFloat() + 360f) % 360f)
        val pitch = Math.toDegrees(orientation[1].toDouble()).toFloat()
        val roll = Math.toDegrees(orientation[2].toDouble()).toFloat()
        trySend(OrientationState(az, pitch, roll, source))
    }

    val listener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            when (event.sensor.type) {
                Sensor.TYPE_ROTATION_VECTOR -> {
                    SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                    emitOrientation("ROTATION_VECTOR")
                }
                Sensor.TYPE_ACCELEROMETER -> {
                    System.arraycopy(event.values, 0, lastAccel, 0, 3)
                    hasAccel = true
                    if (hasMagnet && SensorManager.getRotationMatrix(rotationMatrix, null, lastAccel, lastMagnet)) {
                        emitOrientation("ACCEL_MAGNET")
                    }
                }
                Sensor.TYPE_MAGNETIC_FIELD -> {
                    System.arraycopy(event.values, 0, lastMagnet, 0, 3)
                    hasMagnet = true
                    if (hasAccel && SensorManager.getRotationMatrix(rotationMatrix, null, lastAccel, lastMagnet)) {
                        emitOrientation("ACCEL_MAGNET")
                    }
                }
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
    }

    if (rotationVector != null) {
        Log.d(TAG_AR, "Orientation source: TYPE_ROTATION_VECTOR")
        sensorManager.registerListener(listener, rotationVector, SensorManager.SENSOR_DELAY_GAME)
    } else if (accelSensor != null && magnetSensor != null) {
        Log.d(TAG_AR, "Orientation fallback: ACCELEROMETER + MAGNETIC_FIELD")
        sensorManager.registerListener(listener, accelSensor, SensorManager.SENSOR_DELAY_GAME)
        sensorManager.registerListener(listener, magnetSensor, SensorManager.SENSOR_DELAY_GAME)
    } else {
        Log.w(TAG_AR, "No orientation sensors available on device")
    }

    awaitClose {
        sensorManager.unregisterListener(listener)
    }
}

data class GpsReading(
    val lat: Double = 0.0,
    val lng: Double = 0.0,
    val accuracyMeters: Float = 0f,
    val hasFix: Boolean = false,
    val provider: String = "",
    val errorAr: String? = null
)

@SuppressLint("MissingPermission")
fun observeForegroundLocation(context: Context, enabled: Boolean): Flow<GpsReading> = callbackFlow {
    if (!enabled) {
        trySend(GpsReading(hasFix = false))
        awaitClose { }
        return@callbackFlow
    }

    val hw = checkGpsHardwareStatus(context)
    if (!hw.hasAnyLocationPermission) {
        Log.w(TAG_GPS, "Cannot start GPS observer: missing location permission")
        trySend(GpsReading(hasFix = false, errorAr = hw.diagnosticMessageAr))
        awaitClose { }
        return@callbackFlow
    }
    if (!hw.locationServicesEnabled) {
        Log.w(TAG_GPS, "Cannot start GPS observer: location services disabled")
        trySend(GpsReading(hasFix = false, errorAr = hw.diagnosticMessageAr))
        awaitClose { }
        return@callbackFlow
    }

    val client = LocationServices.getFusedLocationProviderClient(context)
    val priority = if (hw.hasFinePermission) {
        Priority.PRIORITY_HIGH_ACCURACY
    } else {
        Priority.PRIORITY_BALANCED_POWER_ACCURACY
    }

    val request = LocationRequest.Builder(priority, 2000L)
        .setMinUpdateIntervalMillis(1200L)
        .setWaitForAccurateLocation(false)
        .build()

    val callback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            val loc: Location = result.lastLocation ?: return
            Log.d(
                TAG_GPS,
                "GPS fix: lat=${loc.latitude} lng=${loc.longitude} acc=${loc.accuracy}m provider=${loc.provider}"
            )
            trySend(
                GpsReading(
                    lat = loc.latitude,
                    lng = loc.longitude,
                    accuracyMeters = loc.accuracy,
                    hasFix = true,
                    provider = loc.provider ?: "fused",
                    errorAr = null
                )
            )
        }
    }

    try {
        // Seed immediately with last known location so room creation/joining never stalls on 0.0
        client.lastLocation.addOnSuccessListener { loc ->
            if (loc != null) {
                Log.d(
                    TAG_GPS,
                    "Seeded lastLocation: lat=${loc.latitude} lng=${loc.longitude} acc=${loc.accuracy}m"
                )
                trySend(
                    GpsReading(
                        lat = loc.latitude,
                        lng = loc.longitude,
                        accuracyMeters = loc.accuracy,
                        hasFix = true,
                        provider = loc.provider ?: "last_known",
                        errorAr = null
                    )
                )
            }
        }.addOnFailureListener { e ->
            Log.w(TAG_GPS, "lastLocation fetch failed: ${e.message}")
        }

        client.requestLocationUpdates(request, callback, Looper.getMainLooper())
            .addOnFailureListener { e ->
                Log.e(TAG_GPS, "requestLocationUpdates failed", e)
                trySend(GpsReading(hasFix = false, errorAr = "فشل تحديث موقع GPS: ${e.message}"))
            }
    } catch (e: SecurityException) {
        Log.e(TAG_GPS, "SecurityException starting GPS updates", e)
        trySend(GpsReading(hasFix = false, errorAr = "تم رفض إذن الموقع من النظام."))
    } catch (e: Exception) {
        Log.e(TAG_GPS, "Unexpected GPS error", e)
        trySend(GpsReading(hasFix = false, errorAr = "خطأ في خدمة الموقع: ${e.message}"))
    }

    awaitClose {
        try {
            client.removeLocationUpdates(callback)
        } catch (e: Exception) {
            Log.w(TAG_GPS, "removeLocationUpdates warning: ${e.message}")
        }
    }
}

fun triggerHaptic(context: Context, durationMs: Long = 35L) {
    try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            vm.defaultVibrator.vibrate(
                VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE)
            )
        } else {
            @Suppress("DEPRECATION")
            val v = context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                v.vibrate(VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(durationMs)
            }
        }
    } catch (_: Exception) {
    }
}

/**
 * Distinct procedural metallic/energy SFX synthesizer per weapon profile.
 * Generates punchy, non-copyrighted fire & reload sounds in real time without bundled MP3 bloat.
 */
object TacticalSfx {
    private fun playSamples(sampleRate: Int, samples: ShortArray) {
        thread(isDaemon = true) {
            try {
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(samples.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.write(samples, 0, samples.size)
                track.play()
                Thread.sleep((samples.size * 1000L / sampleRate) + 40L)
                track.release()
            } catch (_: Exception) {
            }
        }
    }

    fun playWeaponFire(profile: WeaponSfxProfile, enabled: Boolean) {
        if (!enabled) return
        val sr = 22050
        val rng = Random(System.nanoTime())
        when (profile) {
            WeaponSfxProfile.RIFLE -> synthShot(sr, 0.12f, 260.0, 95.0, 0.55, 0.72, rng)
            WeaponSfxProfile.HEAVY_RIFLE -> synthShot(sr, 0.16f, 210.0, 72.0, 0.65, 0.80, rng)
            WeaponSfxProfile.SMG -> synthShot(sr, 0.08f, 340.0, 140.0, 0.50, 0.58, rng)
            WeaponSfxProfile.SHOTGUN -> synthShot(sr, 0.24f, 150.0, 48.0, 0.82, 0.90, rng)
            WeaponSfxProfile.SNIPER -> synthShot(sr, 0.34f, 185.0, 42.0, 0.75, 0.95, rng)
            WeaponSfxProfile.ENERGY_SNIPER -> synthEnergy(sr, 0.28f, 920.0, 180.0, 0.80)
            WeaponSfxProfile.PISTOL -> synthShot(sr, 0.10f, 300.0, 120.0, 0.48, 0.62, rng)
            WeaponSfxProfile.HEAVY_PISTOL -> synthShot(sr, 0.18f, 190.0, 68.0, 0.66, 0.82, rng)
            WeaponSfxProfile.ENERGY_PISTOL -> synthEnergy(sr, 0.15f, 760.0, 260.0, 0.68)
            WeaponSfxProfile.LMG -> synthShot(sr, 0.13f, 225.0, 82.0, 0.60, 0.74, rng)
            WeaponSfxProfile.BOW -> synthEnergy(sr, 0.18f, 440.0, 920.0, 0.45)
            WeaponSfxProfile.LAUNCHER -> synthShot(sr, 0.38f, 120.0, 32.0, 0.78, 0.92, rng)
            WeaponSfxProfile.KNIFE -> synthSlash(sr, rng)
        }
    }

    fun playWeaponReload(profile: WeaponSfxProfile, enabled: Boolean) {
        if (!enabled) return
        val sr = 22050
        val count = (sr * 0.24f).toInt()
        val data = ShortArray(count)
        val baseClick = when (profile) {
            WeaponSfxProfile.SHOTGUN, WeaponSfxProfile.SNIPER -> 520.0
            WeaponSfxProfile.ENERGY_SNIPER, WeaponSfxProfile.ENERGY_PISTOL, WeaponSfxProfile.BOW -> 1080.0
            else -> 720.0
        }
        for (i in 0 until count) {
            val t = i.toDouble() / sr
            val pulse1 = if (t < 0.06) sin(2 * PI * baseClick * t) * exp(-t * 48.0) else 0.0
            val pulse2 = if (t in 0.11..0.22) sin(2 * PI * (baseClick * 1.45) * (t - 0.11)) * exp(-(t - 0.11) * 42.0) else 0.0
            data[i] = ((pulse1 + pulse2) * 0.65 * Short.MAX_VALUE).toInt().coerceIn(-32768, 32767).toShort()
        }
        playSamples(sr, data)
    }

    private fun synthShot(
        sr: Int,
        durationSec: Float,
        startFreq: Double,
        endFreq: Double,
        noiseMix: Double,
        volume: Double,
        rng: Random
    ) {
        val count = (sr * durationSec).toInt()
        val data = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toDouble() / sr
            val p = t / durationSec
            val freq = startFreq + (endFreq - startFreq) * p
            val env = exp(-t * (6.2 / durationSec))
            val body = sin(2.0 * PI * freq * t)
            val noise = (rng.nextDouble() * 2.0 - 1.0) * exp(-t * (10.5 / durationSec))
            val sample = (body * (1.0 - noiseMix) + noise * noiseMix) * env * volume
            data[i] = (sample * Short.MAX_VALUE).toInt().coerceIn(-32768, 32767).toShort()
        }
        playSamples(sr, data)
    }

    private fun synthEnergy(
        sr: Int,
        durationSec: Float,
        startFreq: Double,
        endFreq: Double,
        volume: Double
    ) {
        val count = (sr * durationSec).toInt()
        val data = ShortArray(count)
        var phase = 0.0
        for (i in 0 until count) {
            val t = i.toDouble() / sr
            val p = t / durationSec
            val freq = startFreq + (endFreq - startFreq) * p
            phase += 2.0 * PI * freq / sr
            val env = exp(-t * (4.0 / durationSec))
            val wave = sin(phase) * 0.72 + sin(phase * 2.0) * 0.28
            data[i] = (wave * env * volume * Short.MAX_VALUE).toInt().coerceIn(-32768, 32767).toShort()
        }
        playSamples(sr, data)
    }

    private fun synthSlash(sr: Int, rng: Random) {
        val count = (sr * 0.14f).toInt()
        val data = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toDouble() / sr
            val p = t / 0.14
            val env = sin(PI * p)
            val shimmer = sin(2.0 * PI * (1200.0 + 900.0 * p) * t) * 0.3
            val whoosh = (rng.nextDouble() * 2.0 - 1.0) * 0.55
            data[i] = ((shimmer + whoosh) * env * 0.65 * Short.MAX_VALUE).toInt().coerceIn(-32768, 32767).toShort()
        }
        playSamples(sr, data)
    }

    // Legacy wrappers kept for existing callers
    fun playTone(freqHz: Double, durationMs: Int, enabled: Boolean, volume: Float = 0.28f) {
        if (!enabled) return
        val sr = 22050
        val count = (sr * durationMs / 1000.0).toInt().coerceAtLeast(256)
        val data = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toDouble() / sr
            val env = exp(-t * 14.0)
            val wave = sin(2.0 * PI * freqHz * t) * env * volume
            data[i] = (wave * Short.MAX_VALUE).toInt().coerceIn(-32768, 32767).toShort()
        }
        playSamples(sr, data)
    }

    fun playShot(enabled: Boolean, pitchMultiplier: Float = 1f) =
        synthShot(22050, 0.11f, 240.0 * pitchMultiplier, 90.0 * pitchMultiplier, 0.52, 0.65, Random(System.nanoTime()))

    fun playHit(enabled: Boolean) = playTone(760.0, 95, enabled, 0.32f)
    fun playGlooWall(enabled: Boolean) = playTone(480.0, 180, enabled, 0.26f)
    fun playPauseAlert(enabled: Boolean) = playTone(620.0, 220, enabled, 0.35f)
}
