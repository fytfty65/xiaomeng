package com.omniroute.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LaunchMotionTest {
    @Test fun initialBitmapUsesTheFullInsetArtwork() {
        // The launcher's outer frame spans 800 pixels of the 900px image.
        // At 420 dpi this occupies 416.64 pixels on the system splash.
        assertEquals(416.64f, LaunchMotion.iconSide(2.625f) * 800f / 900f, .01f)
    }

    @Test fun revealStartsClosedAndFinishesBeforeTheLastControlsSettle() {
        assertEquals(0f, LaunchMotion.opening(480f), 0f)
        assertEquals(0f, LaunchMotion.opening(700f), 0f)
        assertTrue(LaunchMotion.opening(820f) in 0.25f..0.30f)
        assertEquals(1f, LaunchMotion.opening(LaunchMotion.END), 0f)
        assertEquals(1f, LaunchMotion.phase(LaunchMotion.END, 955, 1100), 0f)
    }

    @Test fun windowRevealsAllCornersEvenOffCentre() {
        for ((w, h) in listOf(1080f to 2400f, 720f to 1280f, 2400f to 1080f, 1536f to 2048f)) {
            val side = LaunchMotion.plateSide(w, h, 2.625f)
            val x = w / 2 + 25.5f * side / 400f
            val y = h * .413f + 31f * side / 400f
            val clear = LaunchMotion.radius(w, h, x, y, 1f) * LaunchMotion.FEATHER_START
            for (x0 in listOf(0f, w)) for (y0 in listOf(0f, h)) {
                assertTrue(kotlin.math.hypot(x0 - x, y0 - y) <= clear + .01f)
            }
        }
    }
}
