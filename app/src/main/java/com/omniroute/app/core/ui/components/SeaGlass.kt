package com.omniroute.app.core.ui.components

import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.omniroute.app.core.planning.*
import com.omniroute.app.core.ui.components.*
import com.omniroute.app.core.ui.theme.*

internal data class SeaPalette(val mist: Color, val blue: Color, val deep: Color)

internal val JourneySeason.sea
    get() =
        when (this) {
            JourneySeason.Spring ->
                SeaPalette(Color(0xFFF1F5EC), Color(0xFF37816F), Color(0xFF235D51))
            JourneySeason.Summer ->
                SeaPalette(Color(0xFFE8F3F7), Color(0xFF2B92B3), Color(0xFF227C9D))
            JourneySeason.Autumn ->
                SeaPalette(Color(0xFFFAF0E6), Color(0xFFBC643B), Color(0xFF8F4026))
            JourneySeason.Winter ->
                SeaPalette(Color(0xFFEBF1F6), Color(0xFF506B87), Color(0xFF2C4458))
        }
internal val SeaInk = Color(0xFF122B38)
internal val SeaMuted = Color(0xFF4B6370)
internal val Clay = Color(0xFFD96B43)
internal val Amber = Color(0xFFE89B48)
internal val Numbers = TextStyle(fontFeatureSettings = "tnum", fontWeight = FontWeight.SemiBold)
internal val sea: SeaPalette
    @Composable get() = LocalJourneySeason.current.sea

internal fun Modifier.glass(
    shape: Shape = RoundedCornerShape(16.dp),
    opacity: Float = .80f,
    elevation: Dp = 7.dp,
): Modifier {
    val shade = Color(0xA03D6E80)
    return shadow(elevation, shape, clip = false, ambientColor = shade, spotColor = shade)
        .clip(shape)
        .background(
            Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = if (Build.VERSION.SDK_INT < 31) .93f else opacity),
                    Color(0xEDF0F8FA),
                )
            )
        )
        .border(1.dp, Color(0xF2FFFFFF), shape)
}

internal class TicketShape(private val seam: Float = .61f) : Shape {
    override fun createOutline(
        size: androidx.compose.ui.geometry.Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val r = with(density) { 10.dp.toPx() }
        val base =
            Path().apply {
                addRoundRect(
                    androidx.compose.ui.geometry.RoundRect(
                        0f,
                        0f,
                        size.width,
                        size.height,
                        androidx.compose.ui.geometry.CornerRadius(r * 2.4f),
                    )
                )
            }
        val holes =
            Path().apply {
                listOf(0f, size.width).forEach {
                    addOval(androidx.compose.ui.geometry.Rect(Offset(it, size.height * seam), r))
                }
            }
        return Outline.Generic(Path.combine(PathOperation.Difference, base, holes))
    }
}

@Composable
internal fun Tear(modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxWidth().padding(horizontal = 12.dp).height(1.dp)) {
        drawLine(
            SeaMuted.copy(.32f),
            Offset.Zero,
            Offset(size.width, 0f),
            1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())),
        )
    }
}

@Composable
internal fun SeaTitle(
    text: String,
    modifier: Modifier = Modifier,
    size: Int = 26,
    ink: Color = SeaInk,
    lines: Int = 1,
) {
    Text(
        text,
        modifier,
        color = ink,
        fontFamily = FolioSerif,
        fontSize = size.sp,
        fontWeight = FontWeight.Bold,
        style =
            TextStyle(
                shadow =
                    if (ink == Color.White) Shadow(Color(0x78213944), Offset(0f, 2f), 10f) else null
            ),
        lineHeight = (size * 1.29).sp,
        letterSpacing = .02.em,
        maxLines = lines,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
internal fun Caption(
    text: String,
    modifier: Modifier = Modifier,
    ink: Color = SeaMuted,
    size: Int = 13,
) {
    Text(
        text,
        modifier,
        color = ink,
        fontSize = size.sp,
        lineHeight = (size * 1.45).sp,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
internal fun SeaButton(
    label: String,
    modifier: Modifier = Modifier,
    primary: Boolean = true,
    symbol: String = "",
    enabled: Boolean = true,
    action: () -> Unit,
) {
    val p = sea
    val ink = if (primary) Color.White else SeaInk
    val shape = RoundedCornerShape(13.dp)
    val trailing = label.endsWith("↗") || label.endsWith("→")
    val glow = p.blue.copy(.15f)
    val pressed by
        androidx.compose.animation.animateColorAsState(
            if (enabled) p.blue else lerp(p.blue, Color.White, .46f),
            label = "按钮亮度",
        )
    Row(
        modifier
            .heightIn(min = 51.dp)
            .then(
                if (primary)
                    Modifier.shadow(
                            if (enabled) 10.dp else 1.dp,
                            shape,
                            ambientColor = p.blue,
                            spotColor = p.deep,
                        )
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    pressed,
                                    if (enabled) lerp(p.blue, p.deep, .52f) else pressed,
                                    pressed,
                                )
                            ),
                            shape,
                        )
                        .border(
                            1.dp,
                            Brush.verticalGradient(
                                listOf(Color.White.copy(.6f), glow, Color.White.copy(.32f))
                            ),
                            shape,
                        )
                else
                    Modifier.background(Color.White.copy(.35f), shape)
                        .border(1.dp, SeaMuted.copy(.40f), shape)
            )
            .clip(shape)
            .clickable(
                enabled = enabled,
                role = androidx.compose.ui.semantics.Role.Button,
                onClick = action,
            )
            .padding(horizontal = 8.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (symbol != "" && symbol != "check") {
            LineIcon(symbol, ink, 18)
            Spacer(Modifier.width(6.dp))
        }
        Text(
            label.removeSuffix("↗").removeSuffix("→").trimEnd(),
            Modifier.weight(1f, fill = false),
            color = ink,
            fontSize = if (primary) 17.sp else 15.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (trailing || symbol == "check") {
            Spacer(Modifier.width(if (primary) 9.dp else 4.dp))
            LineIcon(if (label.endsWith("→")) "forward" else if (trailing) "arrow" else "check", ink, if (primary) 18 else 14)
        }
    }
}

@Composable
internal fun ActionRail(content: @Composable RowScope.() -> Unit) {
    HorizontalDivider(color = SeaMuted.copy(.18f))
    Row(
        Modifier.fillMaxWidth()
            .background(Brush.verticalGradient(listOf(sea.mist.copy(.66f), Color.White.copy(.24f))))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
internal fun StopIndex(number: Int, selected: Boolean, solid: Boolean = false) {
    val p = sea
    val tint = if (selected) Clay else p.blue
    Box(
        Modifier.size(25.dp)
            .shadow(
                if (selected) 5.dp else 0.dp,
                CircleShape,
                ambientColor = tint,
                spotColor = tint,
            )
            .background(
                if (selected || solid)
                    Brush.linearGradient(
                        listOf(lerp(tint, Color.White, .19f), tint, lerp(tint, SeaInk, .1f))
                    )
                else Brush.verticalGradient(listOf(lerp(p.mist, p.blue, .16f), p.mist)),
                CircleShape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            number.toString(),
            color = if (selected || solid) Color.White else SeaInk,
            style = Numbers,
            fontSize = 14.sp,
        )
    }
}

/** Position the stem behind the numbered stops, including the spaces between rows. */
internal fun Modifier.stopStem(x: Dp, first: Boolean, last: Boolean, dashed: Boolean = true) =
    drawBehind {
        val mid = size.height / 2
        drawLine(
            SeaMuted.copy(.42f),
            Offset(x.toPx(), if (first) mid else 0f),
            Offset(x.toPx(), if (last) mid else size.height),
            1.dp.toPx(),
            pathEffect =
                if (dashed) PathEffect.dashPathEffect(floatArrayOf(2.5.dp.toPx(), 3.dp.toPx()))
                else null,
        )
    }

private val lines =
    mapOf(
        "calendar" to "M4 5H20V21H4ZM4 10H20M8 2V7M16 2V7M8 14H10M14 14H16M8 17H10",
        "scan" to "M3 9V4H8M16 4H21V9M21 15V20H16M8 20H3V15M3 12H21M8 8H16M8 16H16",
        "stay" to "M2 6V20M22 20V12H2M6 12V9H10V12M13 12V8H20V12M2 16H22",
        "forward" to "M4 12H20M13 5L20 12L13 19",
        "back" to "M20 12H4M11 5L4 12L11 19",
        "arrow" to "M5 19L19 5M6 5H19V18",
        "next" to "M9 5L16 12L9 19",
        "close" to "M5 5L19 19M19 5L5 19",
        "check" to "M4 12L10 18L20 6",
        "undo" to "M4 10L10 4M4 10L10 16M4 10H14Q21 10 21 17V19",
        "plus" to "M12 4V20M4 12H20",
        "wave" to "M2 7Q7 3 12 7T22 7M2 12Q7 8 12 12T22 12M2 17Q7 13 12 17T22 17",
        "bell" to "M3 18Q6 16 6 10Q6 4 12 4Q18 4 18 10Q18 16 21 18ZM10 21Q12 23 14 21M12 2V4",
        "people" to
            "M12 8A4 4 0 1 1 4 8A4 4 0 1 1 12 8M1 21Q1 14 8 14Q15 14 15 21M16 4C21 4 21 12 16 12M17 15Q22 15 22 21",
        "shield" to "M12 2L21 6V10Q21 18 12 22Q3 18 3 10V6ZM8 11L11 14L16 9",
        "wallet" to "M20 8H5Q1 8 4 4L16 2L17 7M3 6V19Q3 21 5 21H20V8M21 12H16Q13 14 16 17H21Z",
        "list" to "M8 5H4V22H20V5H16M8 2H16V7H8ZM8 12H16M8 16H16",
        "time" to "M22 12A10 10 0 1 1 2 12A10 10 0 1 1 22 12M12 6V12L16 14",
        "map" to
            "M6 20A2 2 0 1 1 2 20A2 2 0 1 1 6 20H15Q23 20 19 14Q18 12 14 12H8Q1 12 5 6Q6 4 10 4H16M21 4A2.5 2.5 0 1 1 16 4A2.5 2.5 0 1 1 21 4",
        "pin" to
            "M12 22Q4 14 4 10A8 8 0 1 1 20 10Q20 14 12 22ZM15 10A3 3 0 1 1 9 10A3 3 0 1 1 15 10",
        "share" to
            "M8 12A3 3 0 1 1 2 12A3 3 0 1 1 8 12M21 5A3 3 0 1 1 15 5A3 3 0 1 1 21 5M21 19A3 3 0 1 1 15 19A3 3 0 1 1 21 19M8 10.5L15 6.5M8 13.5L15 17.5",
        "warning" to "M10 4Q12 1 14 4L22 18Q23 21 20 21H4Q1 21 2 18ZM12 9V13M12 16V16.5",
        "sync" to "M3 4V10H9M3 10A9 9 0 0 1 20 8M21 20V14H15M21 14A9 9 0 0 1 4 16",
        "compass" to "M2 10L22 2L14 22L11 13ZM11 13L22 2",
        "book" to "M12 6Q7 3 2 5V19Q7 17 12 20Q17 17 22 19V5Q17 3 12 6V20",
        "walk" to
            "M15 4A2 2 0 1 1 11 4A2 2 0 1 1 15 4M5 14L6 10L12 8L15 12L19 13M12 8L10 15L14 18L15 22M10 15L8 20L5 22",
        "completed" to "M22 12A10 10 0 1 1 2 12A10 10 0 1 1 22 12M7 12L10 15L17 8",
        "edit" to "M4 16L17 3L21 7L8 20L3 21ZM14 6L18 10",
        "search" to "M17 10A7 7 0 1 1 3 10A7 7 0 1 1 17 10M15 16L21 22",
        "lock" to "M5 10H19V21H5ZM8 10V7A4 4 0 1 1 16 7V10M12 14V17",
    )

@Composable
internal fun LineIcon(name: String, ink: Color = SeaInk, size: Int = 21) {
    val path = remember(name) { PathParser().parsePathString(lines.getValue(name)).toPath() }
    Canvas(Modifier.size(size.dp)) {
        val k = this.size.width / 24f
        drawContext.canvas.save()
        drawContext.canvas.scale(k, k)
        drawPath(path, ink, style = Stroke(1.75f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawContext.canvas.restore()
    }
}

@Composable
internal fun SeaCircle(icon: String, desc: String, dark: Boolean = false, action: () -> Unit) {
    Box(
        Modifier.size(44.dp)
            .shadow(
                7.dp,
                CircleShape,
                ambientColor = Color(0x77578199),
                spotColor = Color(0xAA365A6A),
            )
            .semantics { contentDescription = desc }
            .clip(CircleShape)
            .background(if (dark) Color(0x33E1F6FF) else Color(0xE6FFFFFF))
            .border(1.dp, Color.White.copy(.58f), CircleShape)
            .clickable(onClick = action),
        contentAlignment = Alignment.Center,
    ) {
        LineIcon(icon, if (dark) Color.White else SeaInk)
    }
}

internal fun cityImprint(city: String) =
    when (city.removeSuffix("市")) {
        "青岛" -> "QINGDAO"
        "扬州" -> "YANGZHOU"
        "乌鲁木齐" -> "URUMQI"
        "北京" -> "BEIJING"
        "上海" -> "SHANGHAI"
        "大理" -> "DALI"
        "杭州" -> "HANGZHOU"
        "成都" -> "CHENGDU"
        "西安" -> "XI'AN"
        "厦门" -> "XIAMEN"
        else -> city.take(8).ifBlank { "VOYAGE" }
    }

@Composable
internal fun Postmark(
    city: String,
    modifier: Modifier = Modifier,
    landmark: String? = null,
    souvenir: Boolean = false,
) {
    val ink = if (landmark == null) sea.deep.copy(.85f) else Color(0xD1AC462E)
    val cityName = cityImprint(city)
    val art =
        remember(landmark, souvenir) {
            PathParser()
                .parsePathString(
                    if (landmark == null)
                        "M39 63L45 38H55L61 63M43 38H57M46 38V29H54V38M43 29L50 23L57 29ZM42 49L57 44M41 56L59 51M26 31L39 34M26 39L39 36M61 34L74 30M61 36L73 39M30 63H70M25 54Q30 50 34 54Q37 50 39 51M62 50Q66 46 69 50Q72 46 76 48"
                    else if (souvenir)
                        "M23 45Q40 42 50 28Q60 42 77 45L74 48H26ZM50 23V28M50 28L41 44M50 28L59 44M30 48V62M38 48V62M46 48V62M54 48V62M62 48V62M70 48V62M26 62H74M25 38Q28 42 36 38M75 38Q72 42 64 38"
                    else
                        "M24 43Q41 41 50 26Q59 41 76 43L73 45H27ZM50 26V22M41 42L50 26L59 42M29 48V59M71 48V59"
                )
                .toPath()
        }
    Canvas(modifier) {
        val k = size.width / 100f
        val canvas = drawContext.canvas
        canvas.save()
        canvas.scale(k, k)
        val paint =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = ink.toArgb()
                typeface = Typeface.DEFAULT_BOLD
                textSize = 8f
                letterSpacing = .19f
                textAlign = Paint.Align.CENTER
            }
        for (r in listOf(48f, 45f, 32f)) drawCircle(
            ink,
            r,
            Offset(50f, 50f),
            style = Stroke(if (r == 48f) 1.9f else .9f),
        )
        fun curve(t: String, bottom: Boolean) {
            val arc =
                android.graphics.Path().apply {
                    val d = if (bottom) 42f else 35f
                    addArc(50 - d, 50 - d, 50 + d, 50 + d, 180f, if (bottom) -180f else 180f)
                }
            canvas.nativeCanvas.drawTextOnPath(t, arc, 0f, 0f, paint)
        }
        curve(cityName, false)
        curve("OMNIROUTE", true)
        listOf(11f, 89f).forEach { drawCircle(ink, 1.9f, Offset(it, 50f)) }
        drawPath(art, ink, style = Stroke(1.8f))
        if (landmark != null && !souvenir) {
            paint.textSize = if (landmark.length > 3) 8f else 14f
            paint.letterSpacing = .02f
            canvas.nativeCanvas.drawText(landmark.take(5), 50f, 60f, paint)
        }
        repeat(5) { i ->
            val y = 47f + i * 5
            val wave =
                Path().apply {
                    moveTo(-53f, y)
                    relativeCubicTo(21f, -9f, 30f, 8f, 57f, 0f)
                }
            drawPath(wave, ink.copy(.38f), style = Stroke(.9f))
        }
        repeat(2) { i ->
            val y = 65f + i * 5
            drawPath(
                Path().apply {
                    moveTo(33f, y)
                    repeat(3) { relativeCubicTo(4f, -4f, 7f, 4f, 11f, 0f) }
                },
                ink,
                style = Stroke(1.5f),
            )
        }
        canvas.restore()
    }
}
