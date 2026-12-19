package com.monkeydog.dinosaur.mobile

internal enum class SwipeMode { BRIGHTNESS, VOLUME, SWITCH, NONE }

internal fun swipeMode(fullscreen: Boolean, videos: Boolean, fraction: Float): SwipeMode = when {
    videos && (!fullscreen || fraction in 0.4f..0.6f) -> SwipeMode.SWITCH
    !fullscreen -> SwipeMode.NONE
    fraction < 0.5f -> SwipeMode.BRIGHTNESS
    else -> SwipeMode.VOLUME
}

internal fun swipeLevel(start: Float, distance: Float, height: Int): Float =
    (start + distance / (height.coerceAtLeast(1) * 0.75f)).coerceIn(0f, 1f)
