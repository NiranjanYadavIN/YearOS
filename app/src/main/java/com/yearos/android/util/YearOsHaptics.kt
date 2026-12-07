package com.yearos.android.util

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView

object YearOsHaptics {

    fun tick(view: View?) {
        view ?: return
        val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            HapticFeedbackConstants.CLOCK_TICK
        } else {
            HapticFeedbackConstants.KEYBOARD_TAP
        }
        runCatching { view.performHapticFeedback(constant) }
    }

    fun toggle(view: View?, checked: Boolean) {
        view ?: return
        val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            if (checked) HapticFeedbackConstants.TOGGLE_ON else HapticFeedbackConstants.TOGGLE_OFF
        } else {
            HapticFeedbackConstants.CLOCK_TICK
        }
        runCatching { view.performHapticFeedback(constant) }
    }

    fun confirm(view: View?) {
        view ?: return
        val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
        } else {
            HapticFeedbackConstants.VIRTUAL_KEY
        }
        runCatching { view.performHapticFeedback(constant) }
    }

    fun reject(view: View?) {
        view ?: return
        val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.REJECT
        } else {
            HapticFeedbackConstants.LONG_PRESS
        }
        runCatching { view.performHapticFeedback(constant) }
    }

    fun celebrate(context: Context, view: View? = null) {
        val vibrated = vibrateWaveform(
            context = context,
            timings = longArrayOf(0L, 45L, 70L, 95L),
            amplitudes = intArrayOf(0, 175, 0, 255),
        )
        if (!vibrated) {
            confirm(view)
        }
    }

    @Suppress("DEPRECATION")
    private fun vibrateWaveform(
        context: Context,
        timings: LongArray,
        amplitudes: IntArray,
    ): Boolean {
        return runCatching {
            val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                manager?.defaultVibrator
            } else {
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (vibrator == null || !vibrator.hasVibrator()) return false

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val effect = if (vibrator.hasAmplitudeControl()) {
                    VibrationEffect.createWaveform(timings, amplitudes, -1)
                } else {
                    VibrationEffect.createWaveform(timings, -1)
                }
                vibrator.vibrate(effect)
            } else {
                vibrator.vibrate(timings, -1)
            }
            true
        }.getOrDefault(false)
    }
}

class YearOsHapticController(
    private val context: Context,
    private val view: View,
) {
    fun tick() = YearOsHaptics.tick(view)
    fun toggle(checked: Boolean) = YearOsHaptics.toggle(view, checked)
    fun confirm() = YearOsHaptics.confirm(view)
    fun reject() = YearOsHaptics.reject(view)
    fun celebrate() = YearOsHaptics.celebrate(context, view)
}

@Composable
fun rememberYearOsHaptics(): YearOsHapticController {
    val context = LocalContext.current
    val view = LocalView.current
    return remember(context, view) { YearOsHapticController(context, view) }
}
