package com.saadm.zenith.ui.settings

enum class TransitionStyle(
    val label: String,
    val storageValue: String,
    val slides: Boolean,
    val fades: Boolean
) {
    SlideOnly(
        label = "Full-width slide",
        storageValue = "slide_only",
        slides = true,
        fades = false
    ),
    FadeSlide(
        label = "Fade-Slide Blend",
        storageValue = "fade_slide",
        slides = true,
        fades = true
    ),
    Fade(
        label = "Fade only",
        storageValue = "fade",
        slides = false,
        fades = true
    );

    companion object {
        fun fromStorageValue(value: String?): TransitionStyle {
            return entries.firstOrNull { it.storageValue == value } ?: DEFAULT_TRANSITION_STYLE
        }
    }
}

/** Nothing animates: every change is immediate. */
const val NO_ANIMATION_MILLIS = 0

// A stored value outside this set falls back to the default.
val TransitionDurationOptions = listOf(NO_ANIMATION_MILLIS, 100, 150, 200, 300, 400)
const val DEFAULT_TRANSITION_DURATION_MILLIS = 200
val DEFAULT_TRANSITION_STYLE = TransitionStyle.SlideOnly

fun normalizeTransitionDurationMillis(durationMillis: Int): Int {
    return TransitionDurationOptions.firstOrNull { it == durationMillis }
        ?: DEFAULT_TRANSITION_DURATION_MILLIS
}

fun durationLabel(durationMillis: Int): String =
    if (durationMillis == NO_ANIMATION_MILLIS) "Off" else "$durationMillis ms"
