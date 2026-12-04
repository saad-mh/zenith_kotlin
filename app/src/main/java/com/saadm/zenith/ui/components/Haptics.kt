package com.saadm.zenith.ui.components

import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.media.AudioAttributes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/** The switch in Settings. */
val LocalHapticsEnabled = compositionLocalOf { true }

/**
 * Vibrates the motor directly, because View.performHapticFeedback is dropped on phones with system touch
 * feedback off. It is still sent as touch vibration, so the phone's strength setting for that applies.
 */
class Haptics(private val vibrator: Vibrator, private val enabled: Boolean) {
    /** A key or a choice. */
    fun tick() = play(VibrationEffect.EFFECT_TICK)

    /** Something took hold: saved, long pressed, swiped far enough. */
    fun click() = play(VibrationEffect.EFFECT_CLICK)

    /** Something was removed. */
    fun heavy() = play(VibrationEffect.EFFECT_HEAVY_CLICK)

    private fun play(id: Int) {
        if (!enabled) return
        val effect = VibrationEffect.createPredefined(id)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            vibrator.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_TOUCH))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(effect, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).build())
        }
    }
}

@Composable
fun rememberHaptics(): Haptics {
    val context = LocalContext.current
    val enabled = LocalHapticsEnabled.current
    return remember(context, enabled) { Haptics(context.getSystemService(VibratorManager::class.java).defaultVibrator, enabled) }
}
