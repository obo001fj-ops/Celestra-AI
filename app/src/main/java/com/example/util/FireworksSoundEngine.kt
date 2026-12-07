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
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

enum class FireworkShellStyle {
    CHRYSANTHEMUM,
    PEONY,
    WILLOW,
    PALM_CRACKLE
}

data class FireworkShowCue(
    val launchStartSec: Float,
    val ascentDurationSec: Float,
    val burstDurationSec: Float,
    val style: FireworkShellStyle,
    val crackleDensity: Float = 1.0f,
    val bassScale: Float = 1.0f
)

/**
 * Pure-Kotlin real-time PCM fireworks synthesizer synchronized sample-for-sample with
 * MiddleChatFireworksOverlay.
 *
 * Plays through a single streaming AudioTrack (MODE_STREAM) with mixed mortar launch thumps,
 * rising aerodynamic rocket hisses/whistles, supersonic sky airburst cracks, resonant booms,
 * distant reflections, and sparkling sky crackles—preventing Android AudioTrack slot exhaustion
 * and keeping every shoot & explosion locked to the visual rockets.
 */
class FireworksSoundEngine {

    @Volatile
    private var activeTrack: AudioTrack? = null
    private var showJob: Job? = null

    fun playFireworksShow(scope: CoroutineScope) {
        stop()
        showJob = scope.launch(Dispatchers.IO) {
            var track: AudioTrack? = null
            try {
                val showPcm = generateSynchronizedShowPcm(
                    cues = SHOW_CUES,
                    totalDurationMs = SHOW_TOTAL_DURATION_MS,
                    sampleRate = SAMPLE_RATE
                )
                val minBufBytes = AudioTrack.getMinBufferSize(
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(4096)

                val attributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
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
                track.setVolume(0.96f)
                track.play()

                val chunkSamples = 1024
                var offset = 0
                while (isActive && offset < showPcm.size) {
                    val count = minOf(chunkSamples, showPcm.size - offset)
                    val written = track.write(showPcm, offset, count)
                    if (written <= 0) break
                    offset += written
                }
            } catch (_: Exception) {
                // Ignore playback errors on devices/tests without audio output hardware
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
        showJob?.cancel()
        showJob = null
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
        const val SHOW_TOTAL_DURATION_MS = 5700

        /**
         * Shared choreography between visual rockets and synchronized PCM sound effects.
         * Launch sounds begin immediately at launchStartSec; airburst crack + deep boom hit
         * cleanly at launchStartSec + ascentDurationSec.
         */
        val SHOW_CUES = listOf(
            FireworkShowCue(0.05f, 0.56f, 1.55f, FireworkShellStyle.CHRYSANTHEMUM, crackleDensity = 0.8f, bassScale = 0.90f),
            FireworkShowCue(0.42f, 0.54f, 1.50f, FireworkShellStyle.PEONY, crackleDensity = 0.6f, bassScale = 0.88f),
            FireworkShowCue(0.84f, 0.58f, 1.75f, FireworkShellStyle.WILLOW, crackleDensity = 1.1f, bassScale = 0.95f),
            FireworkShowCue(1.26f, 0.52f, 1.48f, FireworkShellStyle.PALM_CRACKLE, crackleDensity = 1.5f, bassScale = 0.92f),
            FireworkShowCue(1.68f, 0.56f, 1.62f, FireworkShellStyle.CHRYSANTHEMUM, crackleDensity = 1.0f, bassScale = 0.95f),
            FireworkShowCue(2.12f, 0.58f, 1.75f, FireworkShellStyle.WILLOW, crackleDensity = 1.1f, bassScale = 0.96f),
            FireworkShowCue(2.54f, 0.50f, 1.46f, FireworkShellStyle.PEONY, crackleDensity = 0.8f, bassScale = 0.90f),
            FireworkShowCue(2.96f, 0.56f, 1.65f, FireworkShellStyle.PALM_CRACKLE, crackleDensity = 1.6f, bassScale = 1.02f),
            FireworkShowCue(3.38f, 0.52f, 1.55f, FireworkShellStyle.CHRYSANTHEMUM, crackleDensity = 1.2f, bassScale = 1.00f),
            FireworkShowCue(3.62f, 0.55f, 1.72f, FireworkShellStyle.WILLOW, crackleDensity = 1.3f, bassScale = 1.05f),
            FireworkShowCue(3.92f, 0.54f, 1.78f, FireworkShellStyle.PALM_CRACKLE, crackleDensity = 1.8f, bassScale = 1.12f)
        )

        /**
         * Pre-mixes the entire natural fireworks show (mortar thump, rising propellant hiss & screech,
         * sharp sky airburst, resonant boom, and crackling stars) into one click-free PCM buffer.
         */
        fun generateSynchronizedShowPcm(
            cues: List<FireworkShowCue> = SHOW_CUES,
            totalDurationMs: Int = SHOW_TOTAL_DURATION_MS,
            sampleRate: Int = SAMPLE_RATE
        ): ShortArray {
            val totalSamples = ((sampleRate * totalDurationMs) / 1000).coerceAtLeast(1)
            val mix = DoubleArray(totalSamples)

            cues.forEachIndexed { idx, cue ->
                val launchSample = (cue.launchStartSec * sampleRate).toInt().coerceIn(0, totalSamples - 1)
                val ascentMs = (cue.ascentDurationSec * 1000f).toInt().coerceAtLeast(180)
                val whistle = generateShootWhistlePcm(
                    sampleRate = sampleRate,
                    durationMs = ascentMs,
                    seed = 100 + idx * 17
                )
                for (j in whistle.indices) {
                    val dst = launchSample + j
                    if (dst < totalSamples) {
                        mix[dst] += (whistle[j].toDouble() / Short.MAX_VALUE) * 0.62
                    }
                }

                val burstSample = ((cue.launchStartSec + cue.ascentDurationSec) * sampleRate)
                    .toInt()
                    .coerceIn(0, totalSamples - 1)
                val boomDurationMs = if (cue.style == FireworkShellStyle.WILLOW || cue.style == FireworkShellStyle.PALM_CRACKLE) 960 else 820
                val boom = generateExplosionBoomPcm(
                    sampleRate = sampleRate,
                    durationMs = boomDurationMs,
                    seed = 500 + idx * 31,
                    crackleDensity = cue.crackleDensity
                )
                val boomGain = (0.78 * cue.bassScale).coerceIn(0.4, 1.15)
                for (j in boom.indices) {
                    val dst = burstSample + j
                    if (dst < totalSamples) {
                        mix[dst] += (boom[j].toDouble() / Short.MAX_VALUE) * boomGain
                    }
                }
            }

            // Soft-limit / warm analog saturation so overlapping sky booms stay punchy without harsh clipping
            val output = ShortArray(totalSamples)
            val fadeOutStart = (totalSamples - sampleRate / 4).coerceAtLeast(0)
            for (i in 0 until totalSamples) {
                var v = tanh(mix[i] * 0.92)
                if (i >= fadeOutStart) {
                    val tail = 1.0 - (i - fadeOutStart).toDouble() / (totalSamples - fadeOutStart).coerceAtLeast(1)
                    v *= tail.coerceIn(0.0, 1.0)
                }
                output[i] = (v.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
            }
            return output
        }

        /**
         * Synthesizes a natural firework rocket launch:
         * initial mortar tube pop/thump + sizzling black-powder propellant hiss + rising Doppler whistle.
         */
        fun generateShootWhistlePcm(
            sampleRate: Int = SAMPLE_RATE,
            durationMs: Int = 440,
            seed: Int = 42
        ): ShortArray {
            val totalSamples = ((sampleRate * durationMs) / 1000).coerceAtLeast(1)
            val output = ShortArray(totalSamples)
            val rng = Random(seed)
            var phase = 0.0
            var thumpPhase = 0.0
            var hissState = 0.0
            var prevNoise = 0.0

            for (i in 0 until totalSamples) {
                val t = i.toDouble() / sampleRate.toDouble()
                val u = i.toDouble() / totalSamples.toDouble()

                // 1. Mortar kick / tube pop at ignition (first ~75ms)
                val thumpFreq = 45.0 + 95.0 * exp(-34.0 * t)
                thumpPhase += (2.0 * PI * thumpFreq) / sampleRate
                val thumpEnv = exp(-28.0 * t) * (t / 0.003).coerceIn(0.0, 1.0)
                val mortarThump = sin(thumpPhase) * thumpEnv * 0.72

                // 2. Sizzling propellant tail hiss (band-shaped bright noise with micro-crackles)
                val white = rng.nextDouble() * 2.0 - 1.0
                val hpNoise = white - prevNoise * 0.65
                prevNoise = white
                hissState = hissState * 0.45 + hpNoise * 0.55
                val hissEnv = (u / 0.04).coerceIn(0.0, 1.0) * (1.0 - 0.35 * u)
                val sizzle = hissState * hissEnv * 0.52

                // 3. Natural aerodynamic rocket screech/whistle rising with slight flutter
                val attack = (u / 0.07).coerceIn(0.0, 1.0)
                val decay = (1.0 - ((u - 0.72).coerceAtLeast(0.0) / 0.28)).coerceIn(0.0, 1.0)
                val flutter = 1.0 + 0.14 * sin(2.0 * PI * 32.0 * t)
                val freq = (320.0 + 1320.0 * (u * u * 0.65 + u * 0.35)) * flutter
                phase += (2.0 * PI * freq) / sampleRate
                val whistle = (sin(phase) * 0.38 + sin(phase * 2.0) * 0.08) * attack * decay

                val sample = tanh((mortarThump + sizzle + whistle) * 0.92).coerceIn(-1.0, 1.0)
                output[i] = (sample * Short.MAX_VALUE).toInt().toShort()
            }
            return output
        }

        /**
         * Synthesizes a natural sky firework explosion:
         * crisp supersonic airburst snap + deep atmospheric boom + rolling sky echo + sparkling star crackles.
         */
        fun generateExplosionBoomPcm(
            sampleRate: Int = SAMPLE_RATE,
            durationMs: Int = 620,
            seed: Int = 99,
            crackleDensity: Float = 1.0f
        ): ShortArray {
            val totalSamples = ((sampleRate * durationMs) / 1000).coerceAtLeast(1)
            val output = ShortArray(totalSamples)
            val rng = Random(seed)
            var subPhase = 0.0
            var lowNoise = 0.0
            var echoNoise = 0.0
            var crackleHold = 0.0
            var prevWhite = 0.0

            for (i in 0 until totalSamples) {
                val t = i.toDouble() / sampleRate.toDouble()
                val u = i.toDouble() / totalSamples.toDouble()

                // 1. Sharp initial airburst snap (0..22ms)
                val white = rng.nextDouble() * 2.0 - 1.0
                val snapEnv = exp(-120.0 * t)
                val airburstSnap = (white - prevWhite * 0.4) * snapEnv * 0.85
                prevWhite = white

                // 2. Deep chest-punching sub-bass shockwave (155 Hz falling to 32 Hz)
                val boomFreq = 32.0 + 123.0 * exp(-18.0 * t)
                subPhase += (2.0 * PI * boomFreq) / sampleRate
                val boomEnv = exp(-5.4 * t) * (t / 0.005).coerceIn(0.0, 1.0)
                val boom = sin(subPhase) * boomEnv * 0.88

                // 3. Broad atmospheric explosion roar + delayed sky reflection rumble (~130ms tail)
                lowNoise = lowNoise * 0.62 + white * 0.38
                val blastEnv = exp(-7.2 * t) * (t / 0.004).coerceIn(0.0, 1.0)
                val blast = lowNoise * blastEnv * 0.72

                echoNoise = echoNoise * 0.78 + white * 0.22
                val echoT = (t - 0.11).coerceAtLeast(0.0)
                val echoEnv = if (t > 0.11) exp(-4.8 * echoT) * (echoT / 0.04).coerceIn(0.0, 1.0) else 0.0
                val skyEcho = echoNoise * echoEnv * 0.36

                // 4. Sparkling high-frequency star crackles blooming in the sky after detonation
                if (u in 0.16..0.94 && rng.nextDouble() < (0.022 * crackleDensity)) {
                    crackleHold = (if (rng.nextBoolean()) 1.0 else -1.0) * (0.48 + rng.nextDouble() * 0.52)
                } else {
                    crackleHold *= 0.81
                }
                val crackleWindow = ((u - 0.14) / 0.10).coerceIn(0.0, 1.0) * (1.0 - u).coerceIn(0.0, 1.0)
                val crackle = crackleHold * crackleWindow * 0.62

                val tailFade = if (u > 0.86) ((1.0 - u) / 0.14).coerceIn(0.0, 1.0) else 1.0
                val mixed = tanh((airburstSnap + boom + blast + skyEcho + crackle) * tailFade).coerceIn(-1.0, 1.0)
                output[i] = (mixed * Short.MAX_VALUE).toInt().toShort()
            }
            return output
        }
    }
}
