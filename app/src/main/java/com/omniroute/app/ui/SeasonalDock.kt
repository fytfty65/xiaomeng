package com.omniroute.app.ui

import com.omniroute.app.core.ui.components.*
import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.omniroute.app.R
import com.omniroute.app.core.ui.ContentMaxWidth
import com.omniroute.app.core.ui.theme.JourneySeason
import com.omniroute.app.core.ui.theme.world
import kotlin.math.abs
import kotlin.math.roundToInt

internal val DockContentPadding = 108.dp

@Composable
internal fun SeasonalDock(season: JourneySeason, selected: DockItem, warning: Boolean, onPick: (DockItem) -> Unit) {
    val style = season.world
    val dark by animateColorAsState(style.glass.copy(alpha = .96f), tween(450), label = "glass")
    val ivory by animateColorAsState(style.light, tween(450), label = "ivory")
    val onIvory by animateColorAsState(style.onLight, tween(450), label = "engraving")
    val accent by animateColorAsState(style.accent, tween(450), label = "seasonal light")
    val secondary by animateColorAsState(lerp(style.secondary, style.light, .56f), tween(450), label = "secondary ink")
    val scrim by animateColorAsState(style.shadow.copy(alpha = .70f), tween(450), label = "shadow")
    val dockHeight = 68.dp + 12.dp * (LocalDensity.current.fontScale - 1f).coerceAtLeast(0f)
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
        Spacer(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, scrim)))
            .navigationBarsPadding().height(104.dp))
        BoxWithConstraints(
            Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                .widthIn(max = ContentMaxWidth).fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 10.dp)
                .height(dockHeight).shadow(10.dp, CircleShape).clip(CircleShape),
        ) {
            val cell = maxWidth / DockItem.entries.size
            val position = animateFloatAsState(selected.ordinal.toFloat(), spring(dampingRatio = .82f, stiffness = 340f), label = "tab light")
            Spacer(Modifier.matchParentSize().dockGlass(dark, secondary, ivory))
            // One shared pool travels with the indicator through the space between tabs.
            Box(Modifier.offset { IntOffset((position.value * cell.toPx()).roundToInt(), 0) }
                .width(cell).fillMaxHeight(), contentAlignment = Alignment.BottomCenter) {
                Spacer(Modifier.matchParentSize().drawWithCache {
                    val pool = Brush.radialGradient(listOf(accent.copy(alpha = .27f), Color.Transparent),
                        center = Offset(size.width * .5f, size.height * .38f), radius = minOf(size.width * .48f, 34.dp.toPx()))
                    onDrawBehind { drawRect(pool) }
                })
                Canvas(Modifier.padding(bottom = 1.dp).size(width = 22.dp, height = 9.dp)) {
                    val stretch = abs(selected.ordinal - position.value).coerceAtMost(1f) * 4.dp.toPx()
                    drawCircle(accent.copy(alpha = .20f), 4.dp.toPx())
                    drawLine(lerp(accent, ivory, .50f), center - Offset(stretch, 0f),
                        center + Offset(stretch + .1f, 0f), 3.5.dp.toPx(), StrokeCap.Round)
                    drawCircle(ivory, .9.dp.toPx())
                }
            }
            Row(Modifier.fillMaxSize().selectableGroup()) {
                DockItem.entries.forEach { item ->
                    DockTab(item, selected == item, ivory, onIvory, secondary, accent,
                        hasWarning = item == DockItem.Profile && warning, modifier = Modifier.weight(1f),
                        onClick = { onPick(item) })
                }
            }
        }
    }
}

// A lit bevel at the perimeter leaves the middle dark enough to hold fine lettering.
private fun Modifier.dockGlass(base: Color, reflection: Color, ivory: Color): Modifier = drawWithCache {
    val body = Brush.verticalGradient(
        0f to lerp(base, reflection, .26f), .20f to lerp(base, reflection, .11f),
        .64f to base, 1f to lerp(base, Color.Black, .15f),
    )
    onDrawBehind { drawRect(body) }
}.border(1.dp, Brush.verticalGradient(listOf(ivory.copy(alpha = .53f), reflection.copy(alpha = .30f),
    reflection.copy(alpha = .40f))), CircleShape)
    .padding(2.dp).border(.5.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = .11f),
        Color.Transparent, Color.White.copy(alpha = .07f))), CircleShape)

@Composable
private fun DockTab(
    item: DockItem, active: Boolean, ivory: Color, onIvory: Color, secondary: Color, accent: Color,
    hasWarning: Boolean, modifier: Modifier, onClick: () -> Unit,
) {
    val central = item == DockItem.Plan
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale = animateFloatAsState(when {
        pressed -> .89f
        active && !central -> 1.09f
        else -> 1f
    }, spring(dampingRatio = .55f, stiffness = 650f), label = "press")
    val lift = animateDpAsState(if (active && !central) (-1).dp else 0.dp, spring(stiffness = 440f), label = "lift")
    val ink by animateColorAsState(if (central || active) ivory else secondary, tween(160), label = "ink")
    val rotation = animateFloatAsState(if (central && (pressed || active)) 32f else 0f, tween(160), label = "turn")
    val warningLabel = stringResource(R.string.dock_warning)
    val view = LocalView.current
    Box(modifier.fillMaxHeight()
        .then(if (hasWarning) Modifier.semantics { stateDescription = warningLabel } else Modifier)
        .selectable(active, interactionSource = interaction, indication = null, role = Role.Tab, onClick = {
            if (central) view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
            onClick()
        }), contentAlignment = Alignment.TopCenter) {
        if (central) {
            PlanningSeal(ivory, accent, onIvory, scale, rotation)
        } else {
            Box(Modifier.padding(top = 9.dp).size(28.dp).graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
                translationY = lift.value.toPx()
            }, contentAlignment = Alignment.Center) {
                DockGlyph(item, ink, accent, active, Modifier.size(27.dp))
                if (hasWarning) {
                    val pulse = rememberInfiniteTransition(label = "unread").animateFloat(.82f, 1f,
                        infiniteRepeatable(tween(1100), RepeatMode.Reverse), label = "signal")
                    Spacer(Modifier.align(Alignment.TopEnd).size(8.dp).background(onIvory, CircleShape).padding(1.dp)
                        .graphicsLayer { alpha = pulse.value }.background(Color(0xFFFFB66B), CircleShape))
                }
            }
        }
        Text(stringResource(item.label), Modifier.align(Alignment.BottomCenter).padding(bottom = 9.dp),
            color = ink, fontSize = 11.sp, lineHeight = 13.sp, letterSpacing = .3.sp,
            fontWeight = if (active || central) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1)
    }
}

@Composable
private fun PlanningSeal(ivory: Color, accent: Color, engraving: Color, scale: State<Float>, rotation: State<Float>) {
    val breath = rememberInfiniteTransition(label = "lantern").animateFloat(.67f, 1f,
        infiniteRepeatable(tween(2450, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "bloom")
    val foil = RoundedCornerShape(13.dp)
    Box(Modifier.fillMaxWidth().fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
        Spacer(Modifier.matchParentSize().graphicsLayer { alpha = breath.value }.drawWithCache {
            val bloom = Brush.radialGradient(
                0f to ivory.copy(alpha = .74f), .46f to accent.copy(alpha = .48f), 1f to Color.Transparent,
                center = Offset(size.width * .5f, 22.dp.toPx()), radius = minOf(size.width * .49f, 37.dp.toPx()),
            )
            onDrawBehind { drawRect(bloom) }
        })
        Box(Modifier.padding(top = 5.dp).size(width = 41.dp, height = 35.dp).graphicsLayer {
            scaleX = scale.value
            scaleY = scale.value
        }.background(Brush.linearGradient(listOf(lerp(ivory, Color.White, .76f), ivory,
            lerp(ivory, accent, .33f))), foil).border(1.dp, ivory, foil), contentAlignment = Alignment.Center) {
            DockGlyph(DockItem.Plan, engraving, accent, true, Modifier.size(23.dp).graphicsLayer { rotationZ = rotation.value })
        }
    }
}

@Composable internal fun MistDock(season:JourneySeason,warning:Boolean,onPick:(DockItem)->Unit) {
    val p=season.sea
    Box(Modifier.fillMaxWidth().background(Brush.verticalGradient(
        listOf(Color.Transparent, p.mist.copy(.74f), p.mist)
    )), contentAlignment = Alignment.BottomCenter) {
    Row(Modifier.navigationBarsPadding().widthIn(max=ContentMaxWidth).fillMaxWidth().padding(horizontal=20.dp,vertical=14.dp)
        .height(68.dp).glass(CircleShape,.93f,16.dp).selectableGroup(),verticalAlignment=Alignment.CenterVertically) {
        DockItem.entries.forEach { item ->
            val plan=item==DockItem.Plan
            val active=item==DockItem.Home
            val ink=if(active)SeaInk else if(plan)p.deep else SeaMuted
            val view=LocalView.current
            Column(Modifier.weight(1f).fillMaxHeight().selectable(active,role=Role.Tab) {
                if(plan)view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                onPick(item)
            },horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
                Box(Modifier.size(28.dp),contentAlignment=Alignment.Center){
                    if(plan){
                        Spacer(Modifier.offset(y=9.dp).requiredSize(55.dp).background(Brush.radialGradient(listOf(p.blue.copy(.20f),p.blue.copy(.085f))),CircleShape))
                        LineIcon("wave",ink,25)
                    }else DockGlyph(item,ink,p.blue,active,Modifier.size(25.dp))
                    if(warning && item==DockItem.Profile) Spacer(Modifier.align(Alignment.TopEnd).size(7.dp).background(Clay,CircleShape))
                }
                Text(stringResource(item.label),fontSize=12.sp,color=ink,fontWeight=if(active)FontWeight.Bold else FontWeight.Medium)
            }
        }
    }
}
}
