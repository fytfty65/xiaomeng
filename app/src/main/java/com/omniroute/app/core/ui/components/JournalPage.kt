package com.omniroute.app.core.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.omniroute.app.core.ui.SystemBarIcons
import com.omniroute.app.core.ui.theme.*

/** The sheet stays light even inside the night edition and in system dark mode. */
@Composable
internal fun JournalTheme(content: @Composable () -> Unit) {
    val p = sea
    val palette = LightAppPalette.copy(brand = p.deep, brandDark = p.deep, brandLight = p.blue,
        ink = SeaInk, muted = SeaMuted, fieldBg = p.mist, background = p.mist,
        brandTint = p.mist, border = SeaMuted.copy(.20f), divider = SeaMuted.copy(.16f))
    CompositionLocalProvider(LocalAppPalette provides palette) {
        MaterialTheme(colorScheme = lightColorScheme(
            primary = p.deep, onPrimary = Color.White, primaryContainer = p.mist, onPrimaryContainer = SeaInk,
            surface = Color.White, onSurface = SeaInk, surfaceContainerHigh = Color.White,
            surfaceVariant = p.mist, onSurfaceVariant = SeaMuted, surfaceTint = p.deep,
            secondary = p.deep, secondaryContainer = p.mist, onSecondaryContainer = SeaInk,
        ), content = content)
    }
}

/** Shared safe area and persistent controls. The cover can scroll under the toolbar. */
@Composable
internal fun JournalPage(
    title: String,
    scrolled: Boolean,
    back: () -> Unit,
    action: @Composable () -> Unit,
    footer: @Composable () -> Unit,
    content: @Composable BoxWithConstraintsScope.() -> Unit,
) {
    val p = sea
    SystemBarIcons(false, true)
    val shade by animateFloatAsState(if (scrolled) 1f else 0f, label = "顶栏遮罩")
    Box(Modifier.fillMaxSize().background(p.mist)
        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)), Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 680.dp).fillMaxSize().navigationBarsPadding().imePadding()) {
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
                content()
                Row(Modifier.fillMaxWidth().drawBehind {
                    drawRect(Brush.verticalGradient(listOf(
                        lerp(Color(0x3A082536), p.deep, shade),
                        lerp(Color.Transparent, p.deep.copy(.96f), shade))))
                }.statusBarsPadding().padding(horizontal = 14.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    SeaCircle("back", "返回", dark = true, action = back)
                    Box(Modifier.weight(1f), Alignment.Center) {
                        Text(title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                            style = androidx.compose.ui.text.TextStyle(shadow = Shadow(Color(0x77213845), blurRadius = 6f)),
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Box(Modifier.width(44.dp), Alignment.Center) { action() }
                }
            }
            footer()
        }
    }
}

/** The extra 26 dp is the part of the photo tucked behind the rounded paper edge. */
@Composable
internal fun JournalCover(
    height: Dp,
    cityPhoto: String? = null,
    framing: Float = -.87f,
    content: @Composable ColumnScope.() -> Unit,
) {
    val p = sea
    val season = LocalJourneySeason.current
    val overlay: @Composable BoxScope.() -> Unit = {
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(
            0f to Color(0x600B293F), .29f to Color(0x1F102B3B),
            .49f to Color(0x53132939),
            .77f to Color(0x82142E3B), 1f to Color(0xA6102938))))
        Box(Modifier.matchParentSize().background(Brush.horizontalGradient(
            listOf(Color(0x30112633), Color.Transparent))))
        Column(Modifier.fillMaxWidth().heightIn(min = height + 26.dp).statusBarsPadding()
            .padding(start = 21.dp, end = 21.dp, top = 66.dp, bottom = 48.dp),
            verticalArrangement = Arrangement.Bottom, content = content)
        Box(Modifier.fillMaxWidth().height(26.dp).align(Alignment.BottomCenter)
            .background(p.mist, RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)))
    }
    if (cityPhoto != null) {
        DestinationCover(cityPhoto, false, Modifier.fillMaxWidth(), creditAlignment = Alignment.CenterEnd, content = overlay)
    } else Box(Modifier.fillMaxWidth()) {
        Image(painterResource(season.world.illustration), null, Modifier.matchParentSize(),
            contentScale = ContentScale.Crop, alignment = BiasAlignment(0f, framing))
        overlay()
    }
}

@Composable
internal fun JournalKicker(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Spacer(Modifier.size(23.dp, 1.dp).background(Color.White.copy(.86f)))
        Text(text, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
            letterSpacing = .15.em, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun JournalChoice(label: String, active: Boolean, modifier: Modifier = Modifier, action: () -> Unit) {
    val p = sea
    val shape = RoundedCornerShape(22.dp)
    Row(modifier.heightIn(min = 40.dp).clip(shape)
        .background(if (active) lerp(p.mist, p.blue, .14f) else Color.White.copy(.52f))
        .border(1.dp, if (active) p.blue.copy(.75f) else SeaMuted.copy(.24f), shape)
        .semantics { selected = active }
        .clickable(role = Role.Button, onClick = action)
        .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        if (active) {
            LineIcon("check", p.deep, 14)
            Spacer(Modifier.width(4.dp))
        }
        Text(label, color = if (active) p.deep else SeaMuted, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
            fontSize = 13.sp, lineHeight = 18.sp)
    }
}
