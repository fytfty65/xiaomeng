package com.omniroute.app.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import com.omniroute.app.R

// Each path is authored on the same 24 × 24 grid. The face takes ink separately
// from the outline so the active state retains the original silhouette.
internal enum class DockItem(@StringRes val label: Int, val outline: String, val face: String? = null) {
    Home(
        R.string.dock_home,
        "M2.5,11.2 L12,3 L21.5,11.2 M5,10 V20.5 H19 V10",
        "M5,10 L12,4 L19,10 V20.5 H5 Z",
    ),
    Trips(
        R.string.dock_trips,
        "M6.7,19 H13.2 C18.6,19 18.3,12.1 13,12.1 H9 C3.7,12.1 4,5 9.3,5 H13",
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
    Canvas(modifier.size(24.dp)) {
        scale(size.minDimension / 24f, pivot = Offset.Zero) {
            val stroke = Stroke(1.6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            val detailStyle = if (selected) Fill else stroke
            val sheen = accent.copy(alpha = .22f)
            if (item == DockItem.Profile || item == DockItem.Community) {
                if (selected) drawCircle(sheen, 9.4f, Offset(12f, 12f))
                drawCircle(ink, 9.4f, Offset(12f, 12f), style = stroke)
            }
            if (selected && face != null) drawPath(face, if (item == DockItem.Home) sheen else ink)
            drawPath(outline, ink, style = if (item == DockItem.Plan) Fill else stroke)
            when (item) {
                DockItem.Home -> drawRect(ink, Offset(10f, 12.5f), Size(4f, 4f), style = detailStyle)
                DockItem.Trips -> {
                    drawCircle(ink, 1.8f, Offset(4.3f, 19f), style = stroke)
                    if (face != null) drawPath(face, ink, style = stroke)
                }
                DockItem.Profile -> drawCircle(ink, 2.8f, Offset(12f, 9f), style = detailStyle)
                DockItem.Plan -> {
                    drawLine(ink, Offset(19f, 2.5f), Offset(19f, 6.5f), 1.4f, StrokeCap.Round)
                    drawLine(ink, Offset(17f, 4.5f), Offset(21f, 4.5f), 1.4f, StrokeCap.Round)
                }
                DockItem.Community -> Unit
            }
        }
    }
}
