package com.omniroute.app.feature.trip

import android.content.Context
import android.content.Intent
import android.hardware.*
import android.os.*
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.omniroute.app.core.network.dto.TripPlanDto
import com.omniroute.app.core.planning.*
import com.omniroute.app.core.ui.SystemBarIcons
import com.omniroute.app.core.ui.components.*
import com.omniroute.app.core.ui.theme.*
import com.omniroute.app.feature.plan.chartHeight

@Composable
internal fun VisitScreen(
    trip: TripPlanDto,
    stops: List<RouteNode>,
    index: Int,
    state: TripDetailUiState,
    vm: TripDetailViewModel,
    onClose: () -> Unit,
    next: () -> Unit,
    route: () -> Unit,
    more: () -> Unit,
) {
    val node = stops[index]
    val city = trip.destCity.orEmpty()
    val context = LocalContext.current
    val following = stops.getOrNull(index + 1)
    var late by rememberSaveable(node.key) { mutableStateOf(false) }
    val checked = state.checked == node.key
    val busy = state.actionBusy
    val p = sea
    val close = { if (checked) vm.clearCard() else if (late) late = false else onClose() }
    BackHandler { if (!busy) close() }
    SystemBarIcons(checked, true)
    val share = {
        val send =
            Intent(Intent.ACTION_SEND)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, city + " · " + node.name + "\n" + node.description)
        runCatching { context.startActivity(Intent.createChooser(send, "分享地点")) }
        Unit
    }
    if (checked) {
        Footprint(city, stops, index, state, close, share, route, next)
        return
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(p.mist)) {
        val available = maxHeight
        val px = LocalDensity.current
        val widthPx = constraints.maxWidth
        val usable = constraints.maxHeight - WindowInsets.navigationBars.getBottom(px)
        val chart = chartHeight(with(px) { usable.toDp() })
        val heightPx = with(px) { chart.roundToPx() }
        LaunchedEffect(stops, widthPx, heightPx) {
            // Prepare the same chart while connected, even when opening a stop straight from Home.
            val frame =
                dayChartFrame(stops, widthPx, heightPx, chart < 348.dp) ?: return@LaunchedEffect
            vm.loadBaseMap(frame.center, frame.requestZoom, frame.width, frame.height)
        }
        val condensed = available < 775.dp
        val y =
            (available * (if (late) .23f else if (condensed) .33f else .399f)).coerceIn(
                120.dp,
                440.dp,
            )
        val roomy = available >= 850.dp
        val header = if (late) (y * .74f).coerceAtMost(155.dp) else 66.dp
        DestinationCover(
            city,
            node.name.contains("天池"),
            Modifier.fillMaxWidth().height(y + header),
            Alignment.CenterEnd,
            fogBelow = y,
        ) {
            Spacer(
                Modifier.matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color(0x36032642),
                            .82f to Color.Transparent,
                            1f to p.mist,
                        )
                    )
            )
        }
        if (!late)
            Row(
                Modifier.statusBarsPadding().padding(16.dp).fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                SeaCircle("back", "返回", true, close)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        Modifier.size(44.dp)
                            .clip(CircleShape)
                            .background(Color(0x33203544), CircleShape)
                            .border(1.dp, Color.White.copy(.6f), CircleShape)
                            .clickable(onClick = more),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("•••", color = Color.White)
                    }
                    SeaCircle("share", "分享", true, share)
                }
            }
        else
            Column(Modifier.padding(start = 22.dp, top = (y - 83.dp).coerceAtLeast(42.dp))) {
                Text(
                    "—  " + city + "   /   第 " + node.day + " 天",
                    color = Color.White,
                    letterSpacing = 1.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                )
                SeaTitle(node.name, size = 30, ink = Color.White)
            }
        Column(
            Modifier.fillMaxWidth()
                .padding(top = y)
                .fillMaxHeight()
                .glass(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), .84f, 12.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, p.mist.copy(.55f), Color.Transparent)
                    )
                )
                .navigationBarsPadding()
        ) {
            if (late) {
                DelayPanel(stops, index, state, busy, close) { shift ->
                    vm.commit(replaceDay(trip.content, node.day, shift.nodes), node.day)
                    late = false
                }
            } else {
                Column(
                    Modifier.weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 21.dp, vertical = if (roomy) 24.dp else 12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "—   第 " +
                                    node.day +
                                    " 天   /   %02d OF %02d".format(index + 1, stops.size),
                                color = p.deep,
                                letterSpacing = 1.6.sp,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            SeaTitle(
                                node.name,
                                Modifier.padding(vertical = 9.dp),
                                if (node.name.length > 7 || condensed) 25 else 32,
                                lines = 2,
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                LineIcon("pin", SeaMuted, 16)
                                Caption(
                                    node.address.ifBlank { city.ifBlank { "地址待确认" } },
                                    Modifier.padding(start = 5.dp),
                                    size = 14,
                                )
                            }
                        }
                        Postmark(
                            city,
                            Modifier.size(if (roomy) 94.dp else 72.dp).rotate(10f),
                            node.name,
                        )
                    }
                    val text =
                        node.description.ifBlank {
                            listOfNotNull(
                                    node.openTime.takeIf { it.isNotBlank() }?.let { "开放时间  " + it },
                                    node.costEstimate.takeIf { it.isNotBlank() },
                                )
                                .joinToString(" · ")
                        }
                    Text(
                        text.ifBlank { "出发前可在地图确认入口，查看最新开放时间与游览攻略。" },
                        color = SeaInk,
                        fontSize = if (condensed) 15.sp else 16.sp,
                        lineHeight = if (condensed) 23.sp else 27.sp,
                        modifier = Modifier.padding(vertical = if (roomy) 20.dp else 10.dp),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SeaButton("高德导航 ↗", Modifier.weight(1f), false, "compass") {
                            node.navigate(context, city)
                        }
                        SeaButton("马蜂窝攻略 ↗", Modifier.weight(1f), false, "book") {
                            if (!node.placeLookup(city).openGuide(context))
                                android.widget.Toast.makeText(context, "暂无可用的浏览器", 0).show()
                        }
                    }
                    var editing by rememberSaveable(node.key) { mutableStateOf(false) }
                    val at = node.arrival
                    var stay by remember(node) { mutableIntStateOf(node.stay) }
                    HorizontalDivider(
                        Modifier.padding(
                            top = if (condensed) 11.dp else 19.dp,
                            bottom = if (condensed) 0.dp else 11.dp,
                        ),
                        color = SeaMuted.copy(.19f),
                    )
                    Column(
                        Modifier.fillMaxWidth().drawBehind {
                            if (following != null) {
                                drawLine(
                                    SeaMuted.copy(.45f),
                                    Offset(6.dp.toPx(), 21.dp.toPx()),
                                    Offset(
                                        6.dp.toPx(),
                                        if (editing) size.height - 40.dp.toPx() else 93.dp.toPx(),
                                    ),
                                    1.dp.toPx(),
                                    pathEffect =
                                        PathEffect.dashPathEffect(
                                            floatArrayOf(3.dp.toPx(), 3.dp.toPx())
                                        ),
                                )
                            }
                        }
                    ) {
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 42.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            val finish =
                                if (at != null) " — " + minuteText((at + stay) % 1440) else ""
                            Spacer(
                                Modifier.size(12.dp)
                                    .background(p.deep, CircleShape)
                                    .border(2.dp, Color.White.copy(.65f), CircleShape)
                            )
                            Text(
                                node.displayTime() + finish,
                                Modifier.weight(1f).padding(start = 12.dp),
                                style = Numbers,
                                color = SeaInk,
                                fontSize = 16.sp,
                            )
                            Row(
                                Modifier.clickable { editing = !editing }.padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Caption(
                                    (if (node.durationMinutes <= 0) "建议 " else "停留 ") +
                                        stay +
                                        " 分钟  ",
                                    ink = p.deep,
                                    size = 14,
                                )
                                LineIcon("edit", p.deep, 16)
                            }
                        }
                        AnimatedVisibility(editing) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(onClick = { stay = (stay - 15).coerceAtLeast(5) }) {
                                    Text("−15 分")
                                }
                                TextButton(onClick = { stay = (stay + 15).coerceAtMost(1440) }) {
                                    Text("+15 分")
                                }
                                Spacer(Modifier.weight(1f))
                                TextButton(
                                    enabled = !busy,
                                    onClick = {
                                        val revised = stops.toMutableList()
                                        revised[index] =
                                            node.scheduled(node.time, stay, node.isLocked)
                                        vm.commit(
                                            replaceDay(trip.content, node.day, revised),
                                            node.day,
                                        )
                                        editing = false
                                    },
                                ) {
                                    Text("保存")
                                }
                            }
                        }
                        if (following != null) {
                            Row(
                                Modifier.padding(start = 23.dp).heightIn(min = 31.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                LineIcon("walk", SeaMuted, 15)
                                Caption("  " + leg(node, following), size = 13)
                            }
                            Row(
                                Modifier.fillMaxWidth()
                                    .heightIn(min = 42.dp)
                                    .clickable(onClick = next),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Spacer(
                                    Modifier.size(12.dp)
                                        .background(Color.White, CircleShape)
                                        .border(1.6.dp, SeaMuted, CircleShape)
                                )
                                Text(
                                    following.displayTime() + "   " + following.name,
                                    Modifier.weight(1f).padding(start = 12.dp),
                                    color = SeaInk,
                                    style = Numbers,
                                    fontSize = 16.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Caption("下一站  ›", ink = p.deep, size = 14)
                            }
                            if (
                                at != null &&
                                    at +
                                        stay +
                                        (following.transitMinutes.takeIf { it > 0 }
                                            ?: node.walk(following)
                                            ?: 0) > (following.arrival ?: Int.MAX_VALUE)
                            ) {
                                Caption(
                                    "时间可能不够，请核对下一站安排",
                                    Modifier.padding(top = 7.dp),
                                    Color(0xFFA24527),
                                    12,
                                )
                            }
                        } else Caption("今天的最后一站", Modifier.padding(top = 9.dp))
                    }
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                ActionRail {
                    SeaButton("晚点到", Modifier.weight(1f), false, "time", !busy) { late = true }
                    SeaButton("到达打卡", Modifier.weight(1.5f), symbol = "pin", enabled = !busy) {
                        vm.visit(node)
                    }
                }
            }
        }
    }
}

private fun leg(a: RouteNode, b: RouteNode) =
    if (b.transitMinutes > 0) "预计通勤 " + b.transitMinutes + " 分钟" else a.connection(b)

@Composable
private fun DelayPanel(
    stops: List<RouteNode>,
    index: Int,
    state: TripDetailUiState,
    busy: Boolean,
    close: () -> Unit,
    confirm: (Shift) -> Unit,
) {
    var minutes by rememberSaveable { mutableIntStateOf(30) }
    val p = sea
    fun fixed(n: RouteNode) = n.isLocked || state.bookingMarks.isBooked(n.day, n.name)
    val shift = shiftDay(stops, index, minutes, ::fixed)
    var custom by rememberSaveable { mutableStateOf(false) }
    if (custom) {
        var amount by rememberSaveable { mutableStateOf(minutes.toString()) }
        val n = amount.toIntOrNull()
        AlertDialog(
            onDismissRequest = { custom = false },
            title = { Text("自定义晚到时间") },
            text = {
                OutlinedTextField(
                    amount,
                    { amount = it.filter(Char::isDigit).take(3) },
                    label = { Text("5–360 分钟，每 5 分钟一格") },
                    singleLine = true,
                    keyboardOptions =
                        androidx.compose.foundation.text.KeyboardOptions(
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.Number
                        ),
                )
            },
            confirmButton = {
                TextButton(
                    enabled = n != null && n in 5..360 && n % 5 == 0,
                    onClick = {
                        minutes = n ?: minutes
                        custom = false
                    },
                ) {
                    Text("确定")
                }
            },
            dismissButton = { TextButton(onClick = { custom = false }) { Text("取消") } },
        )
    }
    val tight = LocalConfiguration.current.screenHeightDp < 895
    val changed = shift.nodes.indices.count { shift.nodes[it].time != stops[it].time }
    val lock = stops.drop(index).firstOrNull(::fixed)
    Column(Modifier.fillMaxSize()) {
        Spacer(
            Modifier.align(Alignment.CenterHorizontally)
                .padding(top = 10.dp)
                .size(36.dp, 4.dp)
                .background(SeaMuted.copy(.3f), CircleShape)
        )
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)
        ) {
            Row(
                Modifier.fillMaxWidth().padding(vertical = 9.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SeaTitle("预计晚到多久？", size = 24)
                SeaCircle("close", "关闭", action = close)
            }
            Ruler(minutes) { minutes = it }
            Row(
                Modifier.padding(top = if (tight) 8.dp else 15.dp, bottom = if (tight) 13.dp else 22.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf(15, 30, 60, 0).forEachIndexed { i, v ->
                    val active = minutes == v || (v == 0 && minutes !in listOf(15, 30, 60))
                    Box(
                        Modifier.weight(1f)
                            .height(40.dp)
                            .shadow(
                                if (active) 8.dp else 0.dp,
                                CircleShape,
                                ambientColor = p.blue,
                                spotColor = p.deep,
                            )
                            .clip(CircleShape)
                            .background(
                                if (active) Brush.linearGradient(listOf(p.blue, p.deep))
                                else
                                    Brush.verticalGradient(
                                        listOf(Color.White.copy(.3f), Color.Transparent)
                                    )
                            )
                            .border(1.dp, SeaMuted.copy(.3f), CircleShape)
                            .clickable { if (v == 0) custom = true else minutes = v },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            listOf("15分钟", "30分钟", "1小时", "自定义")[i],
                            color = if (active) Color.White else SeaInk,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 14.sp,
                        )
                    }
                }
            }
            Column(
                Modifier.fillMaxWidth()
                    .glass(RoundedCornerShape(14.dp), .82f, 9.dp)
                    .background(if (shift.error != null) Color(0xFFFFF0DF) else p.blue.copy(.078f))
                    .padding(16.dp)
            ) {
                val accent =
                    if (shift.error != null) Color(0xFF93431C) else lerp(p.deep, SeaInk, .39f)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LineIcon(if (shift.error == null) "time" else "warning", accent, 19)
                    Text(
                        if (shift.error != null) "需要确认时间"
                        else if (changed == 0) "保持原计划"
                        else if (index == 0 && changed < stops.size) "只顺延前 " + changed + " 站"
                        else "顺延 " + changed + " 站",
                        Modifier.padding(start = 8.dp),
                        color = accent,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                    )
                }
                Text(
                    shift.error
                        ?: ((if (shift.absorbed > 0) "利用 " + shift.absorbed + " 分钟空档，" else "") +
                            "各站停留时长不变。" +
                            (lock?.let { "仍按约定于 " + it.displayTime() + " 抵达" + it.name + "。" }
                                ?: "请核对调整后的时间。")),
                    Modifier.padding(top = 8.dp),
                    color = SeaInk,
                    fontSize = 14.sp,
                    lineHeight = 22.sp,
                )
            }
            val compact =
                LocalDensity.current.fontScale > 1.18f ||
                    LocalConfiguration.current.screenWidthDp < 360
            val before = if (compact) 63.dp else 83.dp
            val after = if (compact) 98.dp else 112.dp
            Row(Modifier.fillMaxWidth().padding(top = if (tight) 14.dp else 22.dp, bottom = 6.dp)) {
                Caption("今日路线", Modifier.weight(1f), size = 14)
                Caption("原定", Modifier.width(before), size = 14)
                Caption("调整后", Modifier.width(after), size = 14)
            }
            stops.forEachIndexed { i, n ->
                val updated = shift.nodes[i]
                val diff = (updated.arrival ?: 0) - (n.arrival ?: 0)
                Row(
                    Modifier.fillMaxWidth()
                        .heightIn(min = if (tight) 49.dp else 54.dp)
                        .stopStem(12.5.dp, i == 0, i == stops.lastIndex, dashed = false),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StopIndex(i + 1, diff > 0, solid = true)
                    Text(
                        n.name,
                        Modifier.weight(1f).padding(horizontal = 8.dp),
                        color = SeaInk,
                        fontSize = if (compact) 13.sp else 15.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        fontWeight = FontWeight.Bold,
                    )
                    Row(Modifier.width(before), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            n.displayTime().take(5),
                            color = SeaMuted,
                            fontSize = if (compact) 13.sp else 16.sp,
                            style = Numbers,
                        )
                        Text(
                            "→",
                            Modifier.weight(1f),
                            textAlign = TextAlign.Center,
                            color = SeaMuted.copy(.7f),
                            fontSize = 16.sp,
                        )
                    }
                    if (fixed(n)) {
                        Row(
                            Modifier.width(after)
                                .background(p.blue.copy(.13f), CircleShape)
                                .padding(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            LineIcon("lock", p.deep, 14)
                            Caption(
                                (if (compact) " " else " 已锁定 ") + n.displayTime(),
                                ink = p.deep,
                                size = 12,
                            )
                        }
                    } else {
                        Row(Modifier.width(after), verticalAlignment = Alignment.CenterVertically) {
                            AnimatedContent(updated.displayTime(), label = "到达时间") { t ->
                                Text(
                                    t.take(5),
                                    style = Numbers,
                                    fontSize = if (compact) 14.sp else 17.sp,
                                    color = if (diff > 0) Color(0xFFAD492E) else SeaInk,
                                )
                            }
                            if (diff > 0)
                                Caption(
                                    "+" + diff + "m",
                                    Modifier.padding(start = 6.dp)
                                        .background(Clay.copy(.16f), CircleShape)
                                        .padding(horizontal = 6.dp, vertical = 4.dp),
                                    Color(0xFF9D452D),
                                    11,
                                )
                        }
                    }
                }
                if (i != stops.lastIndex)
                    HorizontalDivider(Modifier.padding(start = 34.dp), color = SeaMuted.copy(.16f))
            }
        }
        ActionRail {
            SeaButton("保持原计划", Modifier.weight(1f), false, action = close)
            SeaButton(
                "确认调整",
                Modifier.weight(1.9f),
                symbol = "check",
                enabled = minutes > 0 && shift.error == null && !busy,
            ) {
                confirm(shift)
            }
        }
    }
}

@Composable
private fun Ruler(minutes: Int, change: (Int) -> Unit) {
    val view = LocalView.current
    val primary = sea.deep
    val center by animateFloatAsState(minutes.toFloat(), spring(stiffness = 700f), label = "滑尺")
    val value by rememberUpdatedState(minutes)
    Box(
        Modifier.fillMaxWidth().height(70.dp).clipToBounds().pointerInput(Unit) {
            var dx = 0f
            var initial = value
            detectHorizontalDragGestures(
                onDragStart = {
                    dx = 0f
                    initial = value
                }
            ) { c, amount ->
                c.consume()
                dx -= amount
                val ticks = (dx / (size.width / 14f)).toInt()
                run {
                    val v = (initial + ticks * 5).coerceIn(0, 360)
                    if (v != value) {
                        change(v)
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                }
            }
        }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val step = size.width / 70
            val text =
                android.graphics.Paint(1).apply {
                    color = SeaMuted.toArgb()
                    textSize = 13.sp.toPx()
                    textAlign = android.graphics.Paint.Align.CENTER
                }
            for (t in
                (center.toInt() - 35).coerceAtLeast(0)..(center.toInt() + 35).coerceAtMost(360)) {
                val x = size.width * .5f + (t - center) * step
                val major = t % 5 == 0
                drawLine(
                    SeaMuted.copy(if (major) .58f else .31f),
                    Offset(x, 39.dp.toPx()),
                    Offset(x, (if (major) 60 else 53).dp.toPx()),
                    1.dp.toPx(),
                )
                if (t % 15 == 0 && kotlin.math.abs(t - center) > 9)
                    drawContext.canvas.nativeCanvas.drawText(
                        if (t == 0) "0"
                        else if (t % 60 == 0) "+" + (t / 60) + "h" else "+" + t + "m",
                        x,
                        24.dp.toPx(),
                        text,
                    )
            }
            val a = Offset(size.width * .5f, 34.dp.toPx())
            val b = Offset(size.width * .5f, 61.dp.toPx())
            drawLine(primary.copy(.14f), a, b, 13.dp.toPx(), StrokeCap.Round)
            drawLine(Color.White, a, b, 8.dp.toPx(), StrokeCap.Round)
            drawLine(primary, a, b, 4.dp.toPx(), StrokeCap.Round)
        }
        Text(
            "+" + minutes + " 分钟",
            Modifier.align(Alignment.TopCenter),
            color = SeaInk,
            fontSize = 17.sp,
            style = Numbers,
        )
    }
}

@Composable
private fun Footprint(
    city: String,
    stops: List<RouteNode>,
    index: Int,
    state: TripDetailUiState,
    close: () -> Unit,
    share: () -> Unit,
    route: () -> Unit,
    next: () -> Unit,
) {
    val node = stops[index]
    val following = stops.getOrNull(index + 1)
    val p = sea
    val view = LocalView.current
    val context = LocalContext.current
    val scale = remember { Animatable(1.6f) }
    val photo = remember { Animatable(.86f) }
    var tilt by remember { mutableStateOf(Offset.Zero) }
    val completed =
        state.journeyProgress
            ?.states
            .orEmpty()
            .filter { it.status == "visited" }
            .map { it.nodeKey }
            .toSet() + node.key
    val count = stops.count { it.key in completed }
    LifecycleResumeEffect(Unit) {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val vector = manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        var origin: Offset? = null
        val listener =
            object : SensorEventListener {
                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

                override fun onSensorChanged(event: SensorEvent) {
                    val matrix = FloatArray(9)
                    SensorManager.getRotationMatrixFromVector(matrix, event.values)
                    val angles = SensorManager.getOrientation(matrix, FloatArray(3))
                    val pose = Offset(angles[1], angles[2])
                    if (origin == null) origin = pose
                    val delta = pose - origin!!
                    tilt =
                        tilt * .85f +
                            Offset(
                                (delta.x * 13).coerceIn(-3.5f, 3.5f),
                                (delta.y * 13).coerceIn(-3.5f, 3.5f),
                            ) * .15f
                }
            }
        if (vector != null && android.animation.ValueAnimator.areAnimatorsEnabled())
            manager.registerListener(listener, vector, SensorManager.SENSOR_DELAY_UI)
        onPauseOrDispose { manager.unregisterListener(listener) }
    }
    LaunchedEffect(node) {
        photo.animateTo(1f, tween(250))
        scale.animateTo(1f, tween(200))
        view.performHapticFeedback(
            if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM
            else HapticFeedbackConstants.LONG_PRESS
        )
        scale.animateTo(.97f, tween(55))
        scale.animateTo(1f, tween(95))
    }
    val whenText = state.checkedAt
    val large = LocalConfiguration.current.screenHeightDp >= 820
    Column(
        Modifier.fillMaxSize()
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFFD9EFF7), Color(0xFFF8F4E9), Color(0xFFD6EBF4))
                )
            )
            .drawWithCache {
                val sunlight =
                    Brush.radialGradient(
                        listOf(Color(0xFFFFF7E3), Color.Transparent),
                        Offset(size.width * .9f, size.height * .08f),
                        size.width * .73f,
                    )
                val light =
                    Brush.radialGradient(
                        listOf(Color(0xFFFAEFDA), Color.Transparent),
                        Offset(0f, size.height * .56f),
                        size.width * .77f,
                    )
                onDrawBehind {
                    drawRect(sunlight)
                    drawRect(light)
                }
            }
            .safeDrawingPadding()
    ) {
        Row(
            Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            SeaCircle("back", "返回", action = close)
            Text("今日足迹", color = SeaInk, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            SeaCircle("share", "分享足迹", action = share)
        }
        Column(
            Modifier.weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(top = if (large) 21.dp else 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier.widthIn(max = 420.dp)
                    .fillMaxWidth(if (large) .895f else .84f)
                    .graphicsLayer {
                        rotationZ = -1.8f
                        rotationX = tilt.x
                        rotationY = tilt.y
                        scaleX = photo.value
                        scaleY = photo.value
                    }
                    .shadow(
                        20.dp,
                        RoundedCornerShape(1.dp),
                        spotColor = Color(0xFF4E4642),
                        ambientColor = SeaInk,
                    )
                    .background(Color(0xFFFFFDF7))
                    .drawWithCache {
                        val random = kotlin.random.Random(37)
                        val points =
                            List(2400) {
                                Offset(
                                    random.nextFloat() * size.width,
                                    random.nextFloat() * size.height,
                                )
                            }
                        onDrawBehind {
                            drawPoints(points, PointMode.Points, Color(0x102D241C), .6.dp.toPx())
                        }
                    }
                    .padding(11.dp)
            ) {
                Column {
                    DestinationCover(
                        city,
                        node.name.contains("天池"),
                        Modifier.fillMaxWidth().aspectRatio(if (large) 1.36f else 1.64f),
                        Alignment.TopEnd,
                    ) {}
                    SeaTitle(
                        city + " · " + node.name,
                        Modifier.fillMaxWidth(.68f).padding(start = 10.dp, top = 17.dp),
                        24,
                        lines = 2,
                    )
                    Text(
                        cityImprint(city) + "    /    " + java.time.LocalDate.now().shortDay(),
                        Modifier.padding(start = 10.dp, top = 9.dp, bottom = 10.dp),
                        color = SeaMuted,
                        fontSize = 12.sp,
                        letterSpacing = 2.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Postmark(
                    city,
                    Modifier.align(Alignment.BottomEnd)
                        .padding(end = 4.dp, bottom = 25.dp)
                        .size(if (large) 102.dp else 88.dp)
                        .graphicsLayer {
                            rotationZ = -12f
                            scaleX = scale.value
                            scaleY = scale.value
                            alpha = ((1.6f - scale.value) / .6f).coerceIn(0f, 1f)
                        },
                    node.name,
                    souvenir = true,
                )
                Spacer(
                    Modifier.matchParentSize().drawBehind {
                        val dx = tilt.y * size.width * .08f
                        drawRect(
                            Brush.linearGradient(
                                listOf(
                                    Color.Transparent,
                                    Color.White.copy(.16f),
                                    Color.Transparent,
                                ),
                                Offset(dx, 0f),
                                Offset(dx + size.width * .6f, size.height * .45f),
                            )
                        )
                    }
                )
            }
            Column(
                Modifier.fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(top = if (large) 48.dp else 21.dp, bottom = 16.dp)
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LineIcon("completed", p.deep, 20)
                        Text(
                            "  " + whenText + " 已打卡",
                            color = p.deep,
                            style = Numbers,
                            fontSize = 16.sp,
                        )
                    }
                    Caption("今日 " + count + " / " + stops.size + " 站", size = 14)
                }
                SeaTitle(
                    if (following != null) "下一站，" + following.name else "今天的最后一站",
                    Modifier.padding(vertical = if (large) 17.dp else 10.dp),
                    if (large) 29 else 24,
                    lines = 2,
                )
                val departure = (parseMinute(whenText) ?: node.arrival ?: 0) + node.stay
                val eta =
                    following
                        ?.let {
                            it.transitMinutes.takeIf { m -> m > 0 }
                                ?: node.walk(it)?.takeIf { m -> m <= 35 }
                        }
                        ?.plus(departure)
                val advice =
                    if (following == null) "今天已打卡 " + count + " 站。"
                    else
                        "在" +
                            node.name +
                            "停留 " +
                            node.stay +
                            " 分钟，建议 " +
                            minuteText(departure % 1440) +
                            " 出发。\n" +
                            leg(node, following) +
                            (eta?.let {
                                "，预计 " +
                                    (if (it >= 1440) "次日 " else "") +
                                    minuteText(it % 1440) +
                                    " 抵达。"
                            } ?: "")
                Text(advice, color = SeaInk, fontSize = 15.sp, lineHeight = 24.sp)
                if (eta != null && eta > (following.arrival ?: Int.MAX_VALUE))
                    Caption("晚于原计划，建议重新核对后续安排。", Modifier.padding(top = 7.dp), Color(0xFFA24626))
                Row(
                    Modifier.padding(top = if (large) 23.dp else 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    stops.forEach {
                        val done = it.key in completed
                        Spacer(
                            Modifier.weight(1f)
                                .height(8.dp)
                                .then(
                                    if (done)
                                        Modifier.shadow(
                                                7.dp,
                                                CircleShape,
                                                ambientColor = p.blue,
                                                spotColor = p.blue,
                                            )
                                            .background(
                                                Brush.horizontalGradient(
                                                    listOf(
                                                        p.deep,
                                                        p.blue,
                                                        lerp(p.blue, Color.White, .45f),
                                                    )
                                                ),
                                                CircleShape,
                                            )
                                            .border(1.dp, Color.White.copy(.8f), CircleShape)
                                    else Modifier.background(SeaMuted.copy(.15f), CircleShape)
                                )
                        )
                    }
                }
            }
        }
        ActionRail {
            SeaButton("查看路线", Modifier.weight(1f), false, action = route)
            SeaButton(
                if (following != null) "前往下一站 ↗" else "返回地点",
                Modifier.weight(1.4f),
                action = if (following != null) next else close,
            )
        }
    }
}
