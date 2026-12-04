package com.saadm.zenith.ui.components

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

/** One length for every change of figures, so whatever changes together moves together. */
const val CHANGE_MILLIS = 450
private const val LEAVE_MILLIS = 160

/**
 * Shows [value]; a new one rises and fades in while the old one lifts away. Compose applies the system
 * animator scale, so at 0 it is instant.
 */
@Composable
fun <T> Changing(
    value: T,
    modifier: Modifier = Modifier,
    align: Alignment = Alignment.TopStart,
    content: @Composable (T) -> Unit
) {
    val travel = with(LocalDensity.current) { 16.dp.roundToPx() }
    AnimatedContent(
        targetState = value,
        modifier = modifier,
        transitionSpec = {
            // The old one is mostly gone before the new one shows, so two figures are never read on top of each other.
            // The travel is capped, so a tall block such as a legend does not lurch.
            (fadeIn(tween(CHANGE_MILLIS - LEAVE_MILLIS / 2, LEAVE_MILLIS / 2)) +
                slideInVertically(tween(CHANGE_MILLIS)) { minOf(it / 2, travel) }) togetherWith
                (fadeOut(tween(LEAVE_MILLIS)) + slideOutVertically(tween(LEAVE_MILLIS)) { -minOf(it / 2, travel) }) using
                SizeTransform(clip = false) { _, _ -> tween(CHANGE_MILLIS) }
        },
        contentAlignment = align,
        label = "change"
    ) { content(it) }
}

/** A chart length: grows from nothing when first drawn, then glides to each new [target]. */
@Composable
fun grownTo(target: Float): State<Float> {
    val length = remember { Animatable(0f) }
    LaunchedEffect(target) { length.animateTo(target, tween(CHANGE_MILLIS)) }
    return length.asState()
}
