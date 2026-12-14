package com.omniroute.app.ui

import kotlin.math.hypot
import kotlin.math.max

/** Shared clock for the engraving, the reveal and the first screen. Times are milliseconds. */
internal object LaunchMotion {
    const val END = 1100f
    const val REVEAL = 700
    const val CLEAR = 1040
    const val FEATHER_START = .76f

    fun phase(time: Float, start: Int, end: Int): Float {
        val x = ((time - start) / (end - start)).coerceIn(0f, 1f)
        return x * x * (3f - 2f * x)
    }

    fun opening(time: Float) = phase(time, REVEAL, CLEAR)

    // Reach the farthest corner with the fully transparent portion of the gradient.
    fun radius(w: Float, h: Float, x: Float, y: Float, progress: Float): Float =
        hypot(max(x, w - x), max(y, h - y)) * progress / FEATHER_START

    // The system icon view can report only the 192dp masked viewport. The inset is
    // relative to the full 288dp no-background artwork, never that smaller viewport.
    fun iconSide(density: Float) = 288f * density * (1f - 2f * .19f)

    fun plateSide(w: Float, h: Float, density: Float) = minOf(w * .93f, h * .54f, 406f * density)
}
