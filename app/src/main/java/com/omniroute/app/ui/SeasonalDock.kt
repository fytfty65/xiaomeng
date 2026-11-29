package com.omniroute.app.ui

import com.omniroute.app.R
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalDensity
import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.omniroute.app.core.ui.ContentMaxWidth
import com.omniroute.app.core.ui.theme.JourneySeason
import com.omniroute.app.core.ui.theme.world
import kotlinx.coroutines.launch

internal val DockContentPadding = 108.dp

@Composable
internal fun SeasonalDock(season: JourneySeason, selected: DockItem, warning: Boolean, onPick: (DockItem) -> Unit) {
    val style = season.world
    val dark by animateColorAsState(style.glass.copy(alpha = if (season.ordinal < 2) .89f else .90f), tween(450))
    val light by animateColorAsState(style.light, tween(450))
    val onLight by animateColorAsState(style.onLight, tween(450))
    val accent by animateColorAsState(style.accent, tween(450))
    val muted by animateColorAsState(style.secondary.copy(alpha = .65f), tween(450))
    val rim by animateColorAsState(if (season == JourneySeason.Autumn) Color(0x4DFFE8D1) else Color(0x52FFFFFF), tween(450))
    val scrim by animateColorAsState(style.shadow.copy(alpha = .92f), tween(450))
    val warningLabel = stringResource(R.string.dock_warning)
    val dockHeight = 64.dp + 10.dp * (LocalDensity.current.fontScale - 1f).coerceAtLeast(0f)
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
        Spacer(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, scrim)))
            .navigationBarsPadding().height(104.dp))
        BoxWithConstraints(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
            .widthIn(max = ContentMaxWidth).fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 10.dp).height(dockHeight)) {
            Spacer(Modifier.matchParentSize().shadow(14.dp, CircleShape).background(dark, CircleShape)
                .border(1.dp, Brush.verticalGradient(listOf(rim, Color.White.copy(alpha = .10f))), CircleShape))
            val cellWidth = maxWidth / DockItem.entries.size
            val marker by animateDpAsState(cellWidth * (selected.ordinal + .5f) - 1.5.dp, tween(260))
            Spacer(Modifier.align(Alignment.BottomStart).offset(x = marker, y = (-4).dp).size(3.dp).background(accent, CircleShape))
            Row(Modifier.fillMaxSize().selectableGroup()) {
                DockItem.entries.forEach { item ->
                    val active = selected == item
                    val central = item == DockItem.Plan
                    val scale = remember { Animatable(1f) }
                    val rotation by animateFloatAsState(if (active && central) 45f else 0f, tween(180))
                    val ring by animateFloatAsState(if (active && central) 1.18f else 1f, tween(200))
                    val showWarning = item == DockItem.Profile && warning
                    val ink = if (central) onLight else if (active) light else muted
                    Box(Modifier.weight(1f).fillMaxHeight()
                        .then(if (showWarning) Modifier.semantics { stateDescription = warningLabel } else Modifier)
                        .selectable(active, role = Role.Tab, onClick = {
                            scope.launch {
                                scale.snapTo(.88f)
                                scale.animateTo(1.06f, tween(115))
                                scale.animateTo(1f, tween(145))
                            }
                            if (central) view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                            onPick(item)
                        }), contentAlignment = Alignment.TopCenter) {
                        Box(Modifier.offset(y = if (central) (-5).dp else 9.dp)
                            .size(if (central) 46.dp else 26.dp).scale(scale.value), contentAlignment = Alignment.Center) {
                            if (central) {
                                Spacer(Modifier.matchParentSize().scale(ring).border(1.dp, accent.copy(alpha = .65f), CircleShape))
                                Spacer(Modifier.padding(2.dp).fillMaxSize().background(light, CircleShape))
                            }
                            DockGlyph(item, ink, accent, active, Modifier.rotate(rotation))
                            if (showWarning) {
                                val pulse by rememberInfiniteTransition().animateFloat(initialValue = .75f, targetValue = 1f,
                                    animationSpec = infiniteRepeatable(tween(950), RepeatMode.Reverse))
                                Spacer(Modifier.align(Alignment.TopEnd).size(8.dp).background(dark, CircleShape).padding(1.dp)
                                    .scale(pulse).background(Color(0xFFFFB776), CircleShape))
                            }
                        }
                        Text(stringResource(item.label), Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp),
                            color = if (central || active) light else muted, fontSize = 10.sp, lineHeight = 12.sp,
                            fontWeight = if (active || central) FontWeight.Medium else FontWeight.Normal, maxLines = 1)
                    }
                }
            }
        }
    }
}
