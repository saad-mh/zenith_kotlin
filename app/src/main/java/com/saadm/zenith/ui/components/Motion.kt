package com.saadm.zenith.ui.components

import com.saadm.zenith.ui.settings.DEFAULT_TRANSITION_DURATION_MILLIS
import androidx.compose.ui.MotionDurationScale
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier

/** The speed chosen in Settings, so whatever changes together moves together. Zero is no animation. */
val LocalMotionMillis = compositionLocalOf { DEFAULT_TRANSITION_DURATION_MILLIS }

/**
 * Compose's animator scale, forced to zero when animations are switched off. This reaches what takes no
 * duration of its own, such as bottom sheets and springs. Otherwise it is the phone's setting.
 */
class AppMotionScale : MotionDurationScale {
    var off = false
    var system = 1f
    override val scaleFactor: Float get() = if (off) 0f else system
}

/**
 * Shows [value]; a new one rises and fades in while the old one lifts away. Compose applies the system
 * animator scale, so at 0 it is instant.
 */
@Composable
fun <T> Changing(
    value: T,
    modifier: Modifier = Modifier,
    align: Alignment = Alignment.TopStart,
    /** What makes a value a new one. With the same key it updates in place. */
    key: (T) -> Any? = { it },
    content: @Composable (T) -> Unit
) {
    val travel = with(LocalDensity.current) { 16.dp.roundToPx() }
    val millis = LocalMotionMillis.current
    val leave = millis / 3
    AnimatedContent(
        targetState = value,
        modifier = modifier,
        transitionSpec = {
            // The old one is mostly gone before the new one shows, so two figures are never read on top of each other.
            // The travel is capped, so a tall block such as a legend does not lurch.
            (fadeIn(tween(millis - leave / 2, leave / 2)) +
                slideInVertically(tween(millis)) { minOf(it / 2, travel) }) togetherWith
                (fadeOut(tween(leave)) + slideOutVertically(tween(leave)) { -minOf(it / 2, travel) }) using
                SizeTransform(clip = false) { _, _ -> tween(millis) }
        },
        contentAlignment = align,
        contentKey = key,
        label = "change"
    ) { content(it) }
}

/** A chart length: grows from nothing when first drawn, then glides to each new [target]. */
@Composable
fun grownTo(target: Float): State<Float> {
    val millis = LocalMotionMillis.current
    val length = remember { Animatable(0f) }
    LaunchedEffect(target) { length.animateTo(target, tween(millis)) }
    return length.asState()
}
