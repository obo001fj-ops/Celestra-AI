package com.example.util

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

/**
 * Pure-Kotlin PCM sine/harmonic wave synthesizer for CELESTRA v9.0 Make Sound/Wave tool.
 * Uses a single streaming AudioTrack with smooth attack/release fade so there are no audio clicks.
 */
class AstrelToneSoundEngine {

    @Volatile
    private var activeTrack: AudioTrack? = null
    private var playJob: Job? = null

    fun playTone(
        scope: CoroutineScope,
        frequencyHz: Double = 440.0,
        durationMs: Int = 800
    ) {
        stop()
        playJob = scope.launch(Dispatchers.IO) {
            var track: AudioTrack? = null
            try {
                val pcm = generateTonePcm(
                    frequencyHz = frequencyHz,
                    durationMs = durationMs,
                    sampleRate = SAMPLE_RATE
                )
                val minBufBytes = AudioTrack.getMinBufferSize(
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(2048)

                val attributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
                val format = AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()

                track = AudioTrack.Builder()
                    .setAudioAttributes(attributes)
                    .setAudioFormat(format)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .setBufferSizeInBytes(minBufBytes * 2)
                    .build()

                if (track.state != AudioTrack.STATE_INITIALIZED) {
                    track.release()
                    return@launch
                }

                activeTrack = track
                track.setVolume(0.75f)
                track.play()

                var offset = 0
                val chunk = 1024
                while (isActive && offset < pcm.size) {
                    val count = minOf(chunk, pcm.size - offset)
                    val written = track.write(pcm, offset, count)
                    if (written <= 0) break
                    offset += written
                }
            } catch (_: Exception) {
                // Ignore safely on devices/tests without audio output hardware
            } finally {
                val current = track ?: activeTrack
                if (activeTrack === current) {
                    activeTrack = null
                }
                if (current != null) {
                    try {
                        if (current.playState == AudioTrack.PLAYSTATE_PLAYING) {
                            current.stop()
                        }
                    } catch (_: Exception) {
                    }
                    try {
                        current.release()
                    } catch (_: Exception) {
                    }
                }
            }
        }
    }

    fun stop() {
        playJob?.cancel()
        playJob = null
        val track = activeTrack
        activeTrack = null
        if (track != null) {
            try {
                if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    track.pause()
                    track.flush()
                    track.stop()
                }
            } catch (_: Exception) {
            }
            try {
                track.release()
            } catch (_: Exception) {
            }
        }
    }

    companion object {
        const val SAMPLE_RATE = 22050

        fun generateTonePcm(
            frequencyHz: Double = 440.0,
            durationMs: Int = 800,
            sampleRate: Int = SAMPLE_RATE
        ): ShortArray {
            val totalSamples = ((sampleRate * durationMs) / 1000).coerceAtLeast(1)
            val pcm = ShortArray(totalSamples)
            val fadeSamples = (sampleRate * 0.03).toInt().coerceAtLeast(1)
            val safeFreq = frequencyHz.coerceIn(80.0, 4000.0)

            for (i in 0 until totalSamples) {
                val t = i.toDouble() / sampleRate.toDouble()
                val attack = if (i < fadeSamples) i.toDouble() / fadeSamples else 1.0
                val release = if (i > totalSamples - fadeSamples) {
                    (totalSamples - i).toDouble() / fadeSamples
                } else 1.0
                val env = minOf(attack, release).coerceIn(0.0, 1.0)
                // Warm fundamental + subtle harmonic shimmer
                val raw = sin(2.0 * PI * safeFreq * t) * 0.78 +
                    sin(2.0 * PI * safeFreq * 2.0 * t) * 0.14
                pcm[i] = (raw * env * 0.35 * Short.MAX_VALUE).toInt().coerceIn(
                    Short.MIN_VALUE.toInt(),
                    Short.MAX_VALUE.toInt()
                ).toShort()
            }
            return pcm
        }
    }
}
