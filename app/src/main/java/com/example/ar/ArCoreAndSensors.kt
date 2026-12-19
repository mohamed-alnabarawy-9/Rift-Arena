package com.example.ar

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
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
import kotlin.math.sin

enum class ArCoreSupportStatus(val labelAr: String, val compatible: Boolean) {
    SUPPORTED("ARCore مدعوم ومفعّل", true),
    NEEDS_INSTALL("ARCore مدعوم — يلزم التحديث", true),
    UNSUPPORTED("الجهاز لا يدعم ARCore — وضع الكاميرا والمستشعرات نشط", false),
    CHECKING("جاري فحص توافق ARCore...", false)
}

object ArCoreHelper {
    fun checkAvailability(context: Context): ArCoreSupportStatus {
        return try {
            when (ArCoreApk.getInstance().checkAvailability(context)) {
                ArCoreApk.Availability.SUPPORTED_INSTALLED -> ArCoreSupportStatus.SUPPORTED
                ArCoreApk.Availability.SUPPORTED_APK_TOO_OLD,
                ArCoreApk.Availability.SUPPORTED_NOT_INSTALLED -> ArCoreSupportStatus.NEEDS_INSTALL
                ArCoreApk.Availability.UNKNOWN_CHECKING -> ArCoreSupportStatus.CHECKING
                else -> ArCoreSupportStatus.UNSUPPORTED
            }
        } catch (_: Exception) {
            ArCoreSupportStatus.UNSUPPORTED
        }
    }
}

data class DeviceOrientation(
    val azimuthDeg: Float = 0f,
    val pitchDeg: Float = 0f,
    val rollDeg: Float = 0f
)

/**
 * Tracks live phone orientation using hardware rotation vector sensors so virtual
 * gloo walls, ammo crates, and player HUD tags stay anchored in real-world space.
 */
fun observeDeviceOrientation(context: Context): Flow<DeviceOrientation> = callbackFlow {
    val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    val rotationSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    val rotationMatrix = FloatArray(9)
    val orientation = FloatArray(3)

    val listener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
            SensorManager.getOrientation(rotationMatrix, orientation)
            val azimuth = ((Math.toDegrees(orientation[0].toDouble()).toFloat()) + 360f) % 360f
            val pitch = Math.toDegrees(orientation[1].toDouble()).toFloat()
            val roll = Math.toDegrees(orientation[2].toDouble()).toFloat()
            trySend(DeviceOrientation(azimuth, pitch, roll))
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    if (rotationSensor != null) {
        sensorManager.registerListener(listener, rotationSensor, SensorManager.SENSOR_DELAY_GAME)
    }
    awaitClose { sensorManager.unregisterListener(listener) }
}

data class GpsFix(
    val lat: Double,
    val lng: Double,
    val accuracyMeters: Float
)

/**
 * Foreground-only GPS observer used strictly during arena calibration and active matches.
 */
@SuppressLint("MissingPermission")
fun observeForegroundLocation(context: Context): Flow<GpsFix> = callbackFlow {
    val client = LocationServices.getFusedLocationProviderClient(context)
    val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 2500L)
        .setMinUpdateIntervalMillis(1500L)
        .build()

    val callback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            val loc = result.lastLocation ?: return
            trySend(GpsFix(loc.latitude, loc.longitude, loc.accuracy))
        }
    }

    try {
        client.lastLocation.addOnSuccessListener { loc ->
            if (loc != null) trySend(GpsFix(loc.latitude, loc.longitude, loc.accuracy))
        }
        client.requestLocationUpdates(request, callback, Looper.getMainLooper())
    } catch (_: SecurityException) {
        close()
        return@callbackFlow
    }

    awaitClose { client.removeLocationUpdates(callback) }
}

/**
 * Procedural sci-fi energy audio synthesizer so every fictional weapon has a distinct
 * firing sound without relying on external media assets.
 */
object TacticalSfx {
    fun playWeaponFire(weaponId: String, volume: Float) {
        if (volume <= 0.01f) return
        val (startHz, endHz, durationMs) = when (weaponId) {
            "pulse_pistol" -> Triple(920.0, 260.0, 95)
            "burst_blaster" -> Triple(760.0, 210.0, 115)
            "rapid_blaster" -> Triple(1100.0, 380.0, 65)
            "precision_blaster" -> Triple(1320.0, 150.0, 190)
            "scatter_blaster" -> Triple(420.0, 95.0, 165)
            "knife" -> Triple(580.0, 180.0, 80)
            "gloo_wall" -> Triple(460.0, 860.0, 180)
            "reload" -> Triple(340.0, 680.0, 140)
            "hit" -> Triple(1480.0, 980.0, 55)
            "alarm" -> Triple(880.0, 440.0, 220)
            else -> Triple(800.0, 250.0, 90)
        }
        playSweep(startHz, endHz, durationMs, volume.coerceIn(0f, 1f))
    }

    private fun playSweep(startHz: Double, endHz: Double, durationMs: Int, volume: Float) {
        thread(isDaemon = true) {
            try {
                val sampleRate = 22050
                val count = (sampleRate * durationMs) / 1000
                val samples = ShortArray(count)
                var phase = 0.0
                for (i in 0 until count) {
                    val t = i.toDouble() / count
                    val freq = startHz + (endHz - startHz) * t
                    val env = (1.0 - t) * volume
                    phase += 2.0 * PI * freq / sampleRate
                    samples[i] = (sin(phase) * env * Short.MAX_VALUE * 0.45).toInt().toShort()
                }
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
                Thread.sleep(durationMs.toLong() + 40L)
                track.release()
            } catch (_: Exception) {
                // Safe ignore on headless JVM / muted hardware
            }
        }
    }

    fun vibratePulse(context: Context, enabled: Boolean, durationMs: Long = 35L) {
        if (!enabled) return
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val mgr = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                mgr.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(durationMs)
            }
        } catch (_: Exception) {
            // Device may lack vibrator motor
        }
    }
}
