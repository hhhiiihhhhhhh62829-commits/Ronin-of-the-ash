package com.example.game.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.ConcurrentHashMap
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Zero-asset procedural PCM combat sound synthesizer using pre-rendered static AudioTracks.
 * Initializes asynchronously off the UI thread to keep startup instant, while delivering
 * low-latency steel deflects, clashes, blade whooshes, and warning gongs.
 */
class CombatAudioEngine {

    private val sampleRate = 22050
    private val tracks = ConcurrentHashMap<SoundKind, AudioTrack>()

    @Volatile
    var enabled: Boolean = true
    @Volatile
    private var released = false

    enum class SoundKind {
        SLASH_WHOOSH,
        DEFLECT_CLANG,
        GUARD_BLOCK,
        HEAVY_HIT,
        PERILOUS_GONG,
        DEATHBLOW,
        FIRE_WAVE,
        LIGHTNING_SLAM
    }

    init {
        thread(isDaemon = true, name = "CombatAudioInit") {
            val entries = listOf(
                SoundKind.SLASH_WHOOSH to { synthWhoosh(0.18f) },
                SoundKind.DEFLECT_CLANG to { synthMetallicClang(0.50f, highPitch = true) },
                SoundKind.GUARD_BLOCK to { synthMetallicClang(0.28f, highPitch = false) },
                SoundKind.HEAVY_HIT to { synthHeavyImpact(0.35f) },
                SoundKind.PERILOUS_GONG to { synthGong(0.65f) },
                SoundKind.DEATHBLOW to { synthDeathblow(0.70f) },
                SoundKind.FIRE_WAVE to { synthWhoosh(0.45f) },
                SoundKind.LIGHTNING_SLAM to { synthHeavyImpact(0.55f) }
            )
            for ((kind, gen) in entries) {
                if (released) break
                try {
                    val track = buildTrack(gen())
                    if (released) {
                        track.release()
                    } else {
                        tracks[kind] = track
                    }
                } catch (_: Throwable) {
                    // Gracefully ignore if host/test environment lacks audio hardware
                }
            }
        }
    }

    fun play(kind: SoundKind) {
        if (!enabled || released) return
        val track = tracks[kind] ?: return
        try {
            if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                track.stop()
            }
            track.reloadStaticData()
            track.play()
        } catch (_: Throwable) {
        }
    }

    fun release() {
        released = true
        for (t in tracks.values) {
            try {
                t.release()
            } catch (_: Throwable) {
            }
        }
        tracks.clear()
    }

    private fun buildTrack(pcm: ShortArray): AudioTrack {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val format = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(sampleRate)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()
        return AudioTrack.Builder()
            .setAudioAttributes(attrs)
            .setAudioFormat(format)
            .setBufferSizeInBytes(pcm.size * 2)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build().apply {
                write(pcm, 0, pcm.size)
            }
    }

    private fun synthWhoosh(durSec: Float): ShortArray {
        val n = (sampleRate * durSec).toInt()
        val out = ShortArray(n)
        val rng = Random(7)
        var lp = 0f
        for (i in 0 until n) {
            val t = i.toFloat() / n
            val env = sin(t * PI).toFloat()
            val noise = rng.nextFloat() * 2f - 1f
            val cutoff = 0.12f + 0.35f * sin(t * PI).toFloat()
            lp += (noise - lp) * cutoff
            out[i] = (lp * env * 13500f).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun synthMetallicClang(durSec: Float, highPitch: Boolean): ShortArray {
        val n = (sampleRate * durSec).toInt()
        val out = ShortArray(n)
        val base = if (highPitch) 1420f else 880f
        val ratios = floatArrayOf(1f, 1.54f, 2.38f, 3.17f, 4.41f)
        val rng = Random(13)
        for (i in 0 until n) {
            val t = i.toFloat() / sampleRate
            var sample = 0f
            for (rIdx in ratios.indices) {
                val freq = base * ratios[rIdx]
                val decay = exp(-t * (6.5f + rIdx * 3.8f))
                sample += sin(2.0 * PI * freq * t).toFloat() * decay * (1f / (rIdx + 1))
            }
            val transient = if (t < 0.015f) (rng.nextFloat() * 2f - 1f) * (1f - t / 0.015f) * 0.65f else 0f
            val valNorm = ((sample * 0.45f) + transient).coerceIn(-1f, 1f)
            out[i] = (valNorm * 26000f).toInt().toShort()
        }
        return out
    }

    private fun synthHeavyImpact(durSec: Float): ShortArray {
        val n = (sampleRate * durSec).toInt()
        val out = ShortArray(n)
        val rng = Random(29)
        for (i in 0 until n) {
            val t = i.toFloat() / sampleRate
            val freq = 140f * exp(-t * 8f) + 48f
            val sub = sin(2.0 * PI * freq * t).toFloat() * exp(-t * 9f)
            val crunch = (rng.nextFloat() * 2f - 1f) * exp(-t * 24f) * 0.55f
            out[i] = ((sub * 0.8f + crunch).coerceIn(-1f, 1f) * 27000f).toInt().toShort()
        }
        return out
    }

    private fun synthGong(durSec: Float): ShortArray {
        val n = (sampleRate * durSec).toInt()
        val out = ShortArray(n)
        for (i in 0 until n) {
            val t = i.toFloat() / sampleRate
            val env = (1f - exp(-t * 45f)) * exp(-t * 4.5f)
            val sig = sin(2.0 * PI * 210f * t).toFloat() * 0.6f +
                sin(2.0 * PI * 314f * t).toFloat() * 0.3f +
                sin(2.0 * PI * 528f * t).toFloat() * 0.15f
            out[i] = ((sig * env).coerceIn(-1f, 1f) * 24000f).toInt().toShort()
        }
        return out
    }

    private fun synthDeathblow(durSec: Float): ShortArray {
        val n = (sampleRate * durSec).toInt()
        val out = ShortArray(n)
        val rng = Random(99)
        for (i in 0 until n) {
            val t = i.toFloat() / sampleRate
            val boom = sin(2.0 * PI * (110f * exp(-t * 6f) + 38f) * t).toFloat() * exp(-t * 5.2f)
            val blade = sin(2.0 * PI * 1680f * t).toFloat() * exp(-t * 14f) * 0.4f
            val burst = (rng.nextFloat() * 2f - 1f) * exp(-t * 18f) * 0.5f
            out[i] = ((boom * 0.75f + blade + burst).coerceIn(-1f, 1f) * 29000f).toInt().toShort()
        }
        return out
    }
}
