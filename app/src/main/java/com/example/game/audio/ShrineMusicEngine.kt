package com.example.game.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Procedural Taiko war-drum and Hirajoshi-scale Shamisen music synthesizer.
 * Streams smoothly in the background and shifts intensity between Story Dialogue and Boss Combat.
 */
class ShrineMusicEngine {

    private val sampleRate = 22050
    private val chunkSamples = 1024

    @Volatile var enabled: Boolean = true
    @Volatile var intenseCombat: Boolean = false
    @Volatile private var running = false
    @Volatile private var paused = false

    private var musicThread: Thread? = null
    private var audioTrack: AudioTrack? = null

    // Hirajoshi Japanese pentatonic scale frequencies (D minor dark-fantasy tuning)
    private val scaleHz = floatArrayOf(
        146.83f, 164.81f, 174.61f, 220.00f, 233.08f,
        293.66f, 329.63f, 349.23f, 440.00f, 466.16f
    )
    private val melodyPattern = intArrayOf(0, 2, 3, 4, 3, 2, 0, 1, 5, 4, 3, 2, 3, 0, 4, 2)

    fun start() {
        if (running) return
        running = true
        musicThread = thread(isDaemon = true, name = "ShrineMusicThread") {
            val track = createStreamTrack() ?: run {
                running = false
                return@thread
            }
            audioTrack = track
            try {
                track.play()
                val buf = ShortArray(chunkSamples)
                var sampleIdx = 0L
                var stepIdx = 0
                var samplesUntilStep = 0

                // Active voices
                var taikoEnv = 0f
                var taikoPhase = 0f
                var taikoFreq = 68f

                var shamEnv = 0f
                var shamPhase = 0f
                var shamFreq = 293.66f

                var dronePhase = 0f
                val rng = Random(108)
                var windLp = 0f

                while (running) {
                    if (!enabled || paused) {
                        Thread.sleep(60)
                        continue
                    }

                    val combat = intenseCombat
                    val samplesPerStep = if (combat) (sampleRate * 0.24f).toInt() else (sampleRate * 0.56f).toInt()

                    for (i in 0 until chunkSamples) {
                        if (samplesUntilStep <= 0) {
                            samplesUntilStep = samplesPerStep
                            val step = stepIdx % 16

                            // Taiko drum hits on strong beats
                            if (step % 4 == 0 || (combat && (step == 6 || step == 14 || step == 11))) {
                                taikoEnv = if (step % 8 == 0) 1.0f else 0.68f
                                taikoFreq = if (step % 8 == 0) 64f else 82f
                            }

                            // Shamisen plucks
                            if (combat || step % 2 == 0) {
                                val noteIdx = melodyPattern[(stepIdx / (if (combat) 1 else 2)) % melodyPattern.size]
                                shamFreq = scaleHz[noteIdx]
                                shamEnv = if (combat) 0.78f else 0.55f
                            }
                            stepIdx++
                        }
                        samplesUntilStep--

                        // Synthesize Taiko drum
                        var mix = 0f
                        if (taikoEnv > 0.001f) {
                            val tFreq = taikoFreq * (1f + taikoEnv * 0.65f)
                            taikoPhase += (2.0 * PI * tFreq / sampleRate).toFloat()
                            if (taikoPhase > 6.283185f) taikoPhase -= 6.283185f
                            mix += sin(taikoPhase) * taikoEnv * 0.42f
                            taikoEnv *= if (combat) 0.9993f else 0.99945f
                        }

                        // Synthesize Shamisen pluck (sharp percussive odd+even harmonics)
                        if (shamEnv > 0.001f) {
                            shamPhase += (2.0 * PI * shamFreq / sampleRate).toFloat()
                            if (shamPhase > 6.283185f) shamPhase -= 6.283185f
                            val pluck = sin(shamPhase) * 0.6f +
                                sin(shamPhase * 2f) * 0.28f * shamEnv +
                                sin(shamPhase * 3f) * 0.16f * shamEnv * shamEnv
                            mix += pluck * shamEnv * 0.24f
                            shamEnv *= 0.99915f
                        }

                        // Low shakuhachi/wind atmospheric drone
                        dronePhase += (2.0 * PI * 73.42f / sampleRate).toFloat()
                        if (dronePhase > 6.283185f) dronePhase -= 6.283185f
                        val noise = rng.nextFloat() * 2f - 1f
                        windLp += (noise - windLp) * 0.018f
                        mix += (sin(dronePhase) * 0.07f + windLp * 0.09f)

                        val vol = if (combat) 0.52f else 0.38f
                        buf[i] = (mix * vol * 28000f).toInt().coerceIn(-32767, 32767).toShort()
                        sampleIdx++
                    }
                    track.write(buf, 0, chunkSamples)
                }
            } catch (_: Throwable) {
            } finally {
                try {
                    track.stop()
                    track.release()
                } catch (_: Throwable) {
                }
            }
        }
    }

    fun setPaused(isPaused: Boolean) {
        paused = isPaused
    }

    fun release() {
        running = false
        try {
            musicThread?.join(250)
        } catch (_: Throwable) {
        }
        musicThread = null
        audioTrack = null
    }

    private fun createStreamTrack(): AudioTrack? {
        return try {
            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(chunkSamples * 4)
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(minBuf)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        } catch (_: Throwable) {
            null
        }
    }
}
