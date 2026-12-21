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
import com.google.ar.core.Config
import com.google.ar.core.Session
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

    /**
     * Probes whether the device supports ARCore Depth API (Config.DepthMode.AUTOMATIC)
     * without conflicting with the active CameraX preview stream.
     * Note: CameraX and ARCore cannot hold the rear camera simultaneously without
     * Shared Camera; during active CameraX+Pose matches this reports real hardware
     * support truthfully so distance estimation uses Depth when ARCore session owns camera,
     * and falls back cleanly to Pose + shared spatial calibration otherwise.
     */
    fun probeDepthSupport(context: Context): ArCoreDepthStatus {
        return try {
            val arStatus = checkAvailability(context)
            if (!arStatus.installed) {
                return ArCoreDepthStatus(
                    supported = false,
                    activeInCurrentCameraMode = false,
                    statusLabelAr = "Depth غير متاح (يُستخدم Pose + المعايرة)"
                )
            }
            val session = Session(context)
            val depthSupported = try {
                session.isDepthModeSupported(Config.DepthMode.AUTOMATIC)
            } finally {
                session.close()
            }
            Log.i(TAG_AR, "ARCore DepthMode.AUTOMATIC supported=$depthSupported")
            if (depthSupported) {
                ArCoreDepthStatus(
                    supported = true,
                    activeInCurrentCameraMode = false,
                    statusLabelAr = "Depth مدعوم بالجهاز (وضع Pose نشط)"
                )
            } else {
                ArCoreDepthStatus(
                    supported = false,
                    activeInCurrentCameraMode = false,
                    statusLabelAr = "Depth غير مدعوم — تقدير المسافة عبر Pose"
                )
            }
        } catch (e: Exception) {
            Log.w(TAG_AR, "ARCore Depth probe skipped: ${e.message}")
            ArCoreDepthStatus(
                supported = false,
                activeInCurrentCameraMode = false,
                statusLabelAr = "تقدير المسافة عبر Pose + المعايرة المكانية"
            )
        }
    }
}

data class ArCoreDepthStatus(
    val supported: Boolean = false,
    val activeInCurrentCameraMode: Boolean = false,
    val statusLabelAr: String = "جاري فحص Depth API..."
)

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

/**
 * Honest sensor-assisted crouch state.
 * Note: A handheld phone alone cannot track full human skeleton posture. This detector uses
 * linear acceleration (gravity-removed) plus a pitch/roll stability guard to detect real
 * downward vertical drops and ignore simple phone tilting.
 */
data class CrouchSensorState(
    val isCrouching: Boolean = false,
    val sensorAvailable: Boolean = true,
    val calibrated: Boolean = false,
    val verticalDropEstimateCm: Float = 0f,
    val sourceLabel: String = "LINEAR_ACCEL",
    val statusMessageAr: String = "جاري معايرة وضع الوقوف..."
)

fun observeAutoCrouch(
    context: Context,
    enabled: Boolean,
    sensitivity: Float = 1.0f
): Flow<CrouchSensorState> = callbackFlow {
    if (!enabled) {
        trySend(
            CrouchSensorState(
                isCrouching = false,
                sensorAvailable = true,
                calibrated = true,
                statusMessageAr = "تم إيقاف استشعار الانحناء من الإعدادات"
            )
        )
        awaitClose {}
        return@callbackFlow
    }

    val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    val linearSensor = sensorManager.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
    val accelSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    val rotSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)

    val activeAccel = linearSensor ?: accelSensor
    if (activeAccel == null) {
        Log.w(TAG_AR, "Auto-crouch sensors unavailable on this device")
        trySend(
            CrouchSensorState(
                isCrouching = false,
                sensorAvailable = false,
                calibrated = false,
                sourceLabel = "NONE",
                statusMessageAr = "مستشعرات الحركة العمودية غير متوفرة بشكل موثوق — يمكنك تفعيل خيار الانحناء البديل من الإعدادات"
            )
        )
        awaitClose {}
        return@callbackFlow
    }

    val sourceLabel = if (linearSensor != null) "LINEAR_ACCEL" else "ACCEL_HIGHPASS"
    val gravity = FloatArray(3)
    var gravityInit = false
    val rotMatrix = FloatArray(9)
    val orient = FloatArray(3)
    var baselinePitch = 0f
    var baselineRoll = 0f
    var currentPitch = 0f
    var currentRoll = 0f
    var hasBaseline = false
    var calibrationSamples = 0
    var pitchSum = 0f
    var rollSum = 0f

    var vertVelocity = 0f
    var vertDisplacementM = 0f
    var lastTimestampNs = 0L
    var crouching = false
    var crouchHoldUntilMs = 0L
    var lastEmitMs = 0L

    // Tuned thresholds scaled by sensitivity (higher sensitivity = smaller required drop)
    val safeSens = sensitivity.coerceIn(0.6f, 1.8f)
    val enterDropM = (0.16f / safeSens).coerceIn(0.08f, 0.28f)
    val exitDropM = enterDropM * 0.40f
    val maxTiltDeltaDeg = 16f

    val listener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            when (event.sensor.type) {
                Sensor.TYPE_ROTATION_VECTOR -> {
                    SensorManager.getRotationMatrixFromVector(rotMatrix, event.values)
                    SensorManager.getOrientation(rotMatrix, orient)
                    currentPitch = Math.toDegrees(orient[1].toDouble()).toFloat()
                    currentRoll = Math.toDegrees(orient[2].toDouble()).toFloat()
                    if (!hasBaseline) {
                        pitchSum += currentPitch
                        rollSum += currentRoll
                        calibrationSamples += 1
                        if (calibrationSamples >= 12) {
                            baselinePitch = pitchSum / calibrationSamples
                            baselineRoll = rollSum / calibrationSamples
                            hasBaseline = true
                        }
                    }
                }
                Sensor.TYPE_LINEAR_ACCELERATION, Sensor.TYPE_ACCELEROMETER -> {
                    val nowNs = event.timestamp
                    if (lastTimestampNs == 0L) {
                        lastTimestampNs = nowNs
                        return
                    }
                    val dt = ((nowNs - lastTimestampNs) / 1_000_000_000f).coerceIn(0.001f, 0.08f)
                    lastTimestampNs = nowNs

                    val linY: Float
                    if (event.sensor.type == Sensor.TYPE_LINEAR_ACCELERATION) {
                        linY = event.values[1]
                    } else {
                        if (!gravityInit) {
                            System.arraycopy(event.values, 0, gravity, 0, 3)
                            gravityInit = true
                        }
                        val alpha = 0.86f
                        gravity[0] = alpha * gravity[0] + (1 - alpha) * event.values[0]
                        gravity[1] = alpha * gravity[1] + (1 - alpha) * event.values[1]
                        gravity[2] = alpha * gravity[2] + (1 - alpha) * event.values[2]
                        linY = event.values[1] - gravity[1]
                    }

                    // Tilt guard: never trigger crouch solely from tilting/rotating the phone
                    val tiltDelta = if (hasBaseline) {
                        maxOf(
                            kotlin.math.abs(currentPitch - baselinePitch),
                            kotlin.math.abs(currentRoll - baselineRoll)
                        )
                    } else 0f
                    val tiltTooHigh = tiltDelta > maxTiltDeltaDeg

                    val filtered = if (kotlin.math.abs(linY) < 0.28f || tiltTooHigh) 0f else linY
                    vertVelocity = (vertVelocity + filtered * dt) * 0.90f
                    vertDisplacementM = (vertDisplacementM + vertVelocity * dt).coerceIn(-0.65f, 0.35f) * 0.985f

                    val nowMs = System.currentTimeMillis()
                    if (!tiltTooHigh && vertDisplacementM <= -enterDropM) {
                        if (!crouching) {
                            crouching = true
                            crouchHoldUntilMs = nowMs + 650L
                        }
                    } else if (crouching && nowMs >= crouchHoldUntilMs && vertDisplacementM >= -exitDropM) {
                        crouching = false
                    }

                    if (nowMs - lastEmitMs >= 90L) {
                        lastEmitMs = nowMs
                        trySend(
                            CrouchSensorState(
                                isCrouching = crouching,
                                sensorAvailable = true,
                                calibrated = hasBaseline || linearSensor != null,
                                verticalDropEstimateCm = (-vertDisplacementM * 100f).coerceAtLeast(0f),
                                sourceLabel = sourceLabel,
                                statusMessageAr = when {
                                    crouching -> "انحناء نشط"
                                    tiltTooHigh -> "تم تجاهل إمالة الهاتف لتفادي الانحناء الخاطئ"
                                    else -> "الوقوف الطبيعي (معايرة نشطة)"
                                }
                            )
                        )
                    }
                }
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
    }

    sensorManager.registerListener(listener, activeAccel, SensorManager.SENSOR_DELAY_GAME)
    if (rotSensor != null) {
        sensorManager.registerListener(listener, rotSensor, SensorManager.SENSOR_DELAY_GAME)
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
            WeaponSfxProfile.PISTOL -> synthShot(sr, 0.10f, 320.0, 125.0, 0.50, 0.65, rng)
            WeaponSfxProfile.HEAVY_PISTOL -> synthShot(sr, 0.18f, 195.0, 68.0, 0.68, 0.85, rng)
            WeaponSfxProfile.ENERGY_PISTOL -> synthEnergy(sr, 0.15f, 780.0, 260.0, 0.70)
            WeaponSfxProfile.SMG -> synthShot(sr, 0.07f, 355.0, 145.0, 0.52, 0.58, rng)
            WeaponSfxProfile.LMG -> synthShot(sr, 0.12f, 230.0, 82.0, 0.62, 0.76, rng)
            WeaponSfxProfile.RIFLE -> synthShot(sr, 0.12f, 265.0, 95.0, 0.58, 0.74, rng)
            WeaponSfxProfile.HEAVY_RIFLE -> synthShot(sr, 0.16f, 208.0, 70.0, 0.67, 0.82, rng)
            WeaponSfxProfile.SNIPER -> synthShot(sr, 0.36f, 185.0, 38.0, 0.78, 0.96, rng)
            WeaponSfxProfile.ENERGY_SNIPER -> synthEnergy(sr, 0.29f, 950.0, 175.0, 0.82)
        }
    }

    fun playWeaponReload(profile: WeaponSfxProfile, enabled: Boolean) {
        if (!enabled) return
        val sr = 22050
        val count = (sr * 0.26f).toInt()
        val data = ShortArray(count)
        val baseClick = when (profile) {
            WeaponSfxProfile.SNIPER -> 500.0
            WeaponSfxProfile.ENERGY_SNIPER, WeaponSfxProfile.ENERGY_PISTOL -> 1080.0
            else -> 740.0
        }
        for (i in 0 until count) {
            val t = i.toDouble() / sr
            val pulse1 = if (t < 0.06) sin(2 * PI * baseClick * t) * exp(-t * 48.0) else 0.0
            val pulse2 = if (t in 0.12..0.24) sin(2 * PI * (baseClick * 1.48) * (t - 0.12)) * exp(-(t - 0.12) * 40.0) else 0.0
            data[i] = ((pulse1 + pulse2) * 0.68 * Short.MAX_VALUE).toInt().coerceIn(-32768, 32767).toShort()
        }
        playSamples(sr, data)
    }

    fun playSniperBoltCycle(enabled: Boolean) {
        if (!enabled) return
        val sr = 22050
        val count = (sr * 0.28f).toInt()
        val data = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toDouble() / sr
            val c1 = if (t < 0.05) sin(2 * PI * 980.0 * t) * exp(-t * 60.0) else 0.0
            val c2 = if (t in 0.09..0.15) sin(2 * PI * 640.0 * (t - 0.09)) * exp(-(t - 0.09) * 52.0) else 0.0
            val c3 = if (t in 0.18..0.26) sin(2 * PI * 1180.0 * (t - 0.18)) * exp(-(t - 0.18) * 48.0) else 0.0
            data[i] = ((c1 + c2 + c3) * 0.55 * Short.MAX_VALUE).toInt().coerceIn(-32768, 32767).toShort()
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

    fun playHit(enabled: Boolean) = playTone(760.0, 90, enabled, 0.34f)
    fun playHeadshot(enabled: Boolean) = playTone(1320.0, 145, enabled, 0.42f)
    fun playIncomingDamage(enabled: Boolean) = playTone(185.0, 165, enabled, 0.46f)
    fun playEmptyClick(enabled: Boolean) = playTone(380.0, 55, enabled, 0.24f)
    fun playPauseAlert(enabled: Boolean) = playTone(620.0, 220, enabled, 0.35f)
}
