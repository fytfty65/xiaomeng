package com.omniroute.app.ui

import android.graphics.BitmapFactory
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.omniroute.app.R
import com.omniroute.app.core.ui.theme.JourneySeason
import com.omniroute.app.ui.LaunchMotion.phase

internal object SplashMarker {
    private var claimed = false
    fun claim(): Boolean = (!claimed).also { claimed = true }
}

internal val LocalLaunchTime = staticCompositionLocalOf<() -> Float> { { LaunchMotion.END } }

internal fun Modifier.launchIsland(start: Int): Modifier = composed {
    val elapsed = LocalLaunchTime.current
    graphicsLayer {
        val progress = phase(elapsed(), start, start + 145)
        alpha = progress
        translationY = 16.dp.toPx() * (1f - progress)
    }
}

@Composable
internal fun OmniRouteSplash(
    season: JourneySeason,
    simple: Boolean,
    motionEnabled: Boolean,
    handoff: Boolean,
    iconBounds: RectF?,
    elapsed: MutableFloatState,
    onFinished: () -> Unit,
) {
    val resources = LocalContext.current.resources
    val openingSeason = remember { season }
    val art = remember(resources, simple) {
        CompassArt(
            master = BitmapFactory.decodeResource(resources, R.drawable.splash_compass),
            titleFont = if (simple) Typeface.SERIF else resources.getFont(R.font.folio_serif),
            season = openingSeason,
            midnight = resources.getColor(R.color.launch_sea, null),
        )
    }
    val finish by rememberUpdatedState(onFinished)
    LaunchedEffect(handoff) {
        if (!handoff) return@LaunchedEffect
        if (motionEnabled) {
            val start = withFrameNanos { it }
            val duration = if (simple) 180f else LaunchMotion.END
            do {
                val time = withFrameNanos { (it - start) / 1_000_000f }
                elapsed.floatValue = time.coerceIn(0f, duration)
            } while (time < duration)
        }
        finish()
    }
    Canvas(Modifier.fillMaxSize().graphicsLayer {
        // Only the splash layer is erased. The destination is already live underneath.
        if (simple) alpha = 1f - phase(elapsed.floatValue, 0, 180)
        else compositingStrategy = CompositingStrategy.Offscreen
    }.pointerInput(Unit) {
        awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } }
    }) {
        art.draw(drawContext.canvas.nativeCanvas, size.width, size.height, density, iconBounds,
            if (simple) 0f else elapsed.floatValue)
    }
}
