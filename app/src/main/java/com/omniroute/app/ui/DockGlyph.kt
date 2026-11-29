package com.omniroute.app.ui

import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import com.omniroute.app.R

// Each path is authored on the same 24 × 24 grid. The face takes ink separately
// from the outline so the active state retains the original silhouette.
internal enum class DockItem(@StringRes val label: Int, val outline: String, val face: String? = null) {
    Home(
        R.string.dock_home,
        "M2.2,10.8 L12,2.7 L21.8,10.8 M4.4,12 L12,5.8 L19.6,12 M5,11.6 V20.6 H19 V11.6",
        "M5,11.6 L12,5.8 L19,11.6 V20.6 H5 Z",
    ),
    Trips(
        R.string.dock_trips,
        "M7.2,19.3 H14.5 C19.4,19.3 19.6,12.2 14.5,12.2 H9.1 C4.2,12.2 4.2,5.2 9.4,5.2 H12.7",
        "M17.6,10 C16.8,8.8 14.4,6.7 14.4,5.2 C14.4,1.1 20.8,1.1 20.8,5.2 C20.8,6.7 18.5,8.8 17.6,10 Z",
    ),
    Plan(
        R.string.dock_plan,
        "M12,2.2 Q13.7,10.1 21.5,12 Q13.7,14 12,21.8 Q10.3,14 2.5,12 Q10.3,10.1 12,2.2 Z",
    ),
    Community(
        R.string.dock_community,
        "M16.9,6.7 L13.8,13.8 L7.1,17.3 L10.1,10.2 Z",
        "M16.9,6.7 L13.8,13.8 L10.1,10.2 Z",
    ),
    Profile(R.string.dock_profile, "M5.4,18.6 C6.9,12.9 17.1,12.9 18.6,18.6"),
}

@Composable
internal fun DockGlyph(item: DockItem, ink: Color, accent: Color, selected: Boolean, modifier: Modifier = Modifier) {
    val outline = remember(item) { PathParser().parsePathString(item.outline).toPath() }
    val face = remember(item) { item.face?.let { PathParser().parsePathString(it).toPath() } }
    val reveal = animateFloatAsState(if (selected) 1f else 0f, tween(280), label = "engraved detail")
    val route = remember(item) {
        if (item == DockItem.Trips) PathMeasure().apply { setPath(outline, false) } else null
    }
    val traced = remember { Path() }
    Canvas(modifier.size(24.dp)) {
        scale(size.minDimension / 24f, pivot = Offset.Zero) {
            val stroke = Stroke(1.6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            val detailStyle = if (selected) Fill else stroke
            val progress = reveal.value
            val sheen = accent.copy(alpha = .22f * progress)
            if (item == DockItem.Profile || item == DockItem.Community) {
                drawCircle(sheen, 9.4f, Offset(12f, 12f))
                drawCircle(ink, 9.4f, Offset(12f, 12f), style = stroke)
            }
            val pivot = Offset(12f, 12f)
            rotate(if (item == DockItem.Community) 16f * (1f - progress) else 0f, pivot) {
                if (face != null && progress > 0f) {
                    val pigment = if (item == DockItem.Home) lerp(accent, ink, .55f) else ink
                    drawPath(face, pigment.copy(alpha = progress))
                }
                drawPath(outline, ink, style = if (item == DockItem.Plan) Fill else stroke)
            }
            if (route != null && progress > 0f) {
                traced.reset()
                route.getSegment(0f, route.length * progress, traced)
                drawPath(traced, accent.copy(alpha = .26f), style = Stroke(4.6f, cap = StrokeCap.Round))
                drawPath(traced, lerp(accent, ink, .65f), style = stroke)
            }
            when (item) {
                DockItem.Home -> {
                    val timber = if (selected) Color(0xFF413833) else ink
                    drawRoundRect(timber, Offset(11.7f, 13f), Size(4.1f, 7.3f), CornerRadius(.7f),
                        style = detailStyle)
                    val window = Offset(8.3f, 14.4f)
                    if (progress > 0f) {
                        drawCircle(Brush.radialGradient(listOf(Color(0xFFFFCA7B), Color.Transparent),
                            window, 3.6f), 3.6f, window, alpha = progress)
                    }
                    drawRoundRect(if (selected) Color(0xFFFFE5AA) else ink, Offset(7f, 13f),
                        Size(2.7f, 2.8f), CornerRadius(.5f), style = detailStyle)
                }
                DockItem.Trips -> {
                    drawCircle(ink, 1.8f, Offset(4.1f, 19.3f), style = detailStyle)
                    if (face != null) drawPath(face, ink, style = stroke)
                }
                DockItem.Profile -> drawCircle(ink, 2.8f, Offset(12f, 9f), style = detailStyle)
                DockItem.Plan -> {
                    drawLine(ink, Offset(19f, 2.5f), Offset(19f, 6.5f), 1.4f, StrokeCap.Round)
                    drawLine(ink, Offset(17f, 4.5f), Offset(21f, 4.5f), 1.4f, StrokeCap.Round)
                }
                DockItem.Community -> {
                    drawLine(ink, Offset(12f, 2.7f), Offset(12f, 4.6f), 1.25f, StrokeCap.Round)
                    drawLine(ink, Offset(12f, 19.4f), Offset(12f, 21.3f), 1.25f, StrokeCap.Round)
                }
            }
        }
    }
}
