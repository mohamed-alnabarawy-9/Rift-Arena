package com.example.ar

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import kotlin.math.sqrt

data class MicTelemetry(
    val levelRms: Float = 0f,
    val speaking: Boolean = false
)

/**
 * Optional local-only microphone level detector using Android AudioRecord.
 *
 * NOTE: This does NOT transmit or stream audio over the network (no WebRTC/TURN
 * in this phase). Text chat via Firestore works completely independently of this
 * microphone toggle. Never saves audio to disk.
 */
@SuppressLint("MissingPermission")
fun observeLiveMicLevel(active: Boolean): Flow<MicTelemetry> = callbackFlow {
    if (!active) {
        trySend(MicTelemetry(0f, false))
        awaitClose { }
        return@callbackFlow
    }

    val sampleRate = 16000
    val channelConfig = AudioFormat.CHANNEL_IN_MONO
    val audioFormat = AudioFormat.ENCODING_PCM_16BIT
    val minBuffer = AudioRecord.getMinBufferSize(sampleRate, channelConfig, audioFormat).coerceAtLeast(1024)

    val recorder = try {
        AudioRecord(
            MediaRecorder.AudioSource.VOICE_COMMUNICATION,
            sampleRate,
            channelConfig,
            audioFormat,
            minBuffer
        )
    } catch (_: Exception) {
        trySend(MicTelemetry(0f, false))
        close()
        return@callbackFlow
    }

    if (recorder.state != AudioRecord.STATE_INITIALIZED) {
        recorder.release()
        trySend(MicTelemetry(0f, false))
        close()
        return@callbackFlow
    }

    val running = AtomicBoolean(true)
    try {
        recorder.startRecording()
    } catch (_: Exception) {
        recorder.release()
        trySend(MicTelemetry(0f, false))
        close()
        return@callbackFlow
    }
    val buffer = ShortArray(minBuffer / 2)

    val worker = thread(isDaemon = true, name = "RiftArenaMicMeter") {
        while (running.get()) {
            val read = recorder.read(buffer, 0, buffer.size)
            if (read > 0) {
                var sum = 0.0
                for (i in 0 until read) {
                    val v = buffer[i] / Short.MAX_VALUE.toDouble()
                    sum += v * v
                }
                val rms = sqrt(sum / read).toFloat().coerceIn(0f, 1f)
                trySend(MicTelemetry(rms, rms > 0.06f))
            }
            try {
                Thread.sleep(160L)
            } catch (_: InterruptedException) {
                break
            }
        }
    }

    awaitClose {
        running.set(false)
        worker.interrupt()
        try {
            recorder.stop()
        } catch (_: Exception) {
        }
        recorder.release()
    }
}
