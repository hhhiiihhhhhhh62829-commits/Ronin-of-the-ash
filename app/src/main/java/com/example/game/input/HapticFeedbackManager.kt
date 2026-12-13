package com.example.game.input

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/**
 * Native Android haptic feedback wrapper tuned for tactile swordfighting sensations:
 * subtle ticks for slashes/dodges, crisp metallic double-clangs for deflects, and heavy
 * impacts for thrusts, Shinobi Arts, and Deathblows.
 */
class HapticFeedbackManager(context: Context) {

    private val vibrator: Vibrator? = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    } catch (_: Throwable) {
        null
    }

    @Volatile
    var enabled: Boolean = true

    fun tickLight() {
        if (!enabled) return
        triggerOneShot(18L, 95)
    }

    fun stepDodge() {
        if (!enabled) return
        triggerOneShot(24L, 125)
    }

    fun deflectClang() {
        if (!enabled) return
        val v = vibrator ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val timings = longArrayOf(0L, 22L, 28L, 38L)
                val amps = intArrayOf(0, 220, 0, 255)
                v.vibrate(VibrationEffect.createWaveform(timings, amps, -1))
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(longArrayOf(0L, 22L, 28L, 38L), -1)
            }
        } catch (_: Throwable) {
        }
    }

    fun guardBlock() {
        if (!enabled) return
        triggerOneShot(28L, 150)
    }

    fun heavyImpact() {
        if (!enabled) return
        triggerOneShot(52L, 245)
    }

    fun damageTaken() {
        if (!enabled) return
        triggerOneShot(68L, 255)
    }

    private fun triggerOneShot(durationMs: Long, amplitude: Int) {
        val v = vibrator ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                v.vibrate(VibrationEffect.createOneShot(durationMs, amplitude.coerceIn(1, 255)))
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(durationMs)
            }
        } catch (_: Throwable) {
        }
    }
}
