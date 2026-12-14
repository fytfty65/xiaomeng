package com.omniroute.app.feature.plan

import android.graphics.Bitmap
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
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
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.zIndex
import com.omniroute.app.core.planning.*
import com.omniroute.app.core.ui.SystemBarIcons
import com.omniroute.app.core.ui.components.*
import com.omniroute.app.core.ui.components.placeLookup
import com.omniroute.app.core.ui.theme.*
import java.time.LocalDate
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** Identical sizes keep the gateway's cached chart usable when a draft goes offline. */
internal fun chartHeight(total: Dp) =
    (total * .47f).coerceAtMost((total - 254.dp).coerceAtLeast(0.dp))

internal typealias MapLoad = suspend (String, Int, Int, Int) -> Bitmap?

@Composable
internal fun SeaMap(
    city: String,
    stops: List<RouteNode>,
    selected: Int,
    modifier: Modifier,
    load: MapLoad,
    original: List<RouteNode>? = null,
    select: (Int) -> Unit = {},
) {
    val located = stops.filter { it.hasCoordinate() }
    if (located.isEmpty()) {
        Box(
            modifier.background(Brush.verticalGradient(listOf(sea.mist, sea.blue.copy(.13f)))),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                LineIcon("map", sea.deep, 28)
                Caption(if (stops.isEmpty()) "还没有地点" else "暂无坐标 · 按站序展示")
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(12.dp)) {
                    stops.forEachIndexed { i, n ->
                        Caption(
                            (i + 1).toString() + "  " + n.name,
                            Modifier.padding(end = 6.dp)
                                .glass(CircleShape)
                                .clickable { select(i) }
                                .padding(9.dp),
                        )
                    }
                }
            }
        }
    } else
        GeographicRouteMap(
            city,
            located,
            modifier,
            null,
            0.dp,
            load,
            RouteLayer(stops, selected, sea.deep, original, select),
        )
}

@Composable
internal fun MistEditor(
    city: String,
    stops: List<RouteNode>,
    days: Int,
    tab: Int,
    date: LocalDate?,
    notes: Map<String, String>,
    dirty: Boolean,
    onDay: (Int) -> Unit,
    onEdit: (List<RouteNode>) -> Unit,
    onNote: (RouteNode) -> Unit,
    onMove: (RouteNode) -> Unit,
    onAdd: () -> Unit,
    onDelete: (RouteNode) -> Unit,
    onClose: () -> Unit,
    onSave: () -> Unit,
    onUndo: (() -> Unit)?,
    onVisit: ((Int, Int) -> Unit)?,
    load: MapLoad,
) {
    SystemBarIcons(true)
    val rows =
        stops.filter {
            when (tab) {
                0 -> it.day > 0
                -1 -> it.day < 1
                else -> it.day == tab
            }
        }
    var selected by remember(tab) { mutableIntStateOf(0) }
    var chooseDay by remember { mutableStateOf(false) }
    val state = rememberLazyListState()
    val scope = rememberCoroutineScope()
    LaunchedEffect(tab) { state.scrollToItem(0) }
    var leaving by remember { mutableStateOf(false) }
    var target by remember { mutableStateOf<RouteNode?>(null) }
    val context = LocalContext.current
    val view = LocalView.current
    val p = sea
    fun close() {
        if (dirty) leaving = true else onClose()
    }
    BackHandler { close() }
    fun move(i: Int, j: Int) {
        if (i !in rows.indices || j !in rows.indices || i == j) return
        val indices = stops.indices.filter { stops[it].day == rows[i].day }
        val ordered = indices.map { stops[it] }.toMutableList()
        ordered.add(j, ordered.removeAt(i))
        val next = stops.toMutableList()
        indices.forEachIndexed { k, idx -> next[idx] = ordered[k] }
        onEdit(next)
        selected = j
    }
    val conflicts =
        rows.zipWithNext().any { (a, b) ->
            a.day == b.day && (a.arrival ?: -1) > (b.arrival ?: 1440)
        }
    BoxWithConstraints(Modifier.fillMaxSize().background(p.mist).navigationBarsPadding()) {
        val total = maxHeight
        var fraction by rememberSaveable { mutableFloatStateOf(.47f) }
        val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val header = top + 109.dp
        val chart = chartHeight(total)
        val mapHeight = (total * fraction).coerceAtMost(chart)
        val density = LocalDensity.current
        val compact = total < 510.dp
        val sheetY = (if (compact) header else mapHeight.coerceAtLeast(header)).coerceAtMost(total)
        if (chart > header + 30.dp && !compact)
            SeaMap(city, rows, selected, Modifier.fillMaxWidth().height(chart), load) {
                selected = it
                fraction = .47f
                scope.launch { state.animateScrollToItem(it) }
            }
        Column(
            Modifier.fillMaxWidth()
                .background(
                    Brush.verticalGradient(listOf(p.mist, p.mist.copy(.5f), Color.Transparent))
                )
                .statusBarsPadding()
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SeaCircle("back", "返回", action = ::close)
                Text("编辑路线", fontWeight = FontWeight.Bold, fontSize = 19.sp, color = SeaInk)
                Box(Modifier.alpha(if (onUndo == null) .43f else 1f)) {
                    SeaCircle("undo", "撤销") { onUndo?.invoke() }
                }
            }
            val tabs = (1..days).toList() + listOf(0, -1)
            val bar = rememberLazyListState()
            LaunchedEffect(tab) { bar.animateScrollToItem(tabs.indexOf(tab).coerceAtLeast(0)) }
            Row(
                Modifier.padding(horizontal = 17.dp, vertical = if (total < 740.dp) 0.dp else 5.dp)
                    .glass(RoundedCornerShape(16.dp), .94f)
                    .padding(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val perView =
                    if (LocalConfiguration.current.screenWidthDp < 375 || density.fontScale > 1.08f)
                        2
                    else 3
                LazyRow(Modifier.weight(1f), state = bar) {
                    items(tabs) { d ->
                        val active = tab == d
                        val text =
                            when (d) {
                                0 -> "总览"
                                -1 -> "待排 · " + stops.count { it.day < 1 }
                                else ->
                                    "第 " +
                                        d +
                                        " 天" +
                                        (date?.plusDays(d - 1L)?.let {
                                            "  " + it.monthValue + "." + it.dayOfMonth
                                        } ?: "")
                            }
                        Text(
                            text,
                            Modifier.fillParentMaxWidth(1f / perView)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (active) p.blue else Color.Transparent)
                                .clickable { onDay(d) }
                                .padding(vertical = 10.dp),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            color = if (active) Color.White else SeaMuted,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                Box {
                    Box(
                        Modifier.size(34.dp)
                            .clip(CircleShape)
                            .clickable { chooseDay = true }
                            .semantics { contentDescription = "选择日期、总览或待排" },
                        contentAlignment = Alignment.Center,
                    ) {
                        LineIcon("next", SeaMuted, 17)
                    }
                    DropdownMenu(expanded = chooseDay, onDismissRequest = { chooseDay = false }) {
                        tabs.forEach { d ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        when (d) {
                                            0 -> "总览"
                                            -1 -> "待排 · " + stops.count { it.day < 1 }
                                            else ->
                                                "第 " +
                                                    d +
                                                    " 天" +
                                                    date
                                                        ?.plusDays(d - 1L)
                                                        ?.let { "   " + it.shortDay() }
                                                        .orEmpty()
                                        }
                                    )
                                },
                                onClick = {
                                    onDay(d)
                                    chooseDay = false
                                },
                            )
                        }
                    }
                }
            }
        }
        Column(
            Modifier.fillMaxWidth()
                .align(Alignment.BottomCenter)
                .height(total - sheetY)
                .glass(RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp), .88f, 14.dp)
        ) {
            Column(
                Modifier.fillMaxWidth()
                    .pointerInput(total) {
                        detectVerticalDragGestures { change, dy ->
                            change.consume()
                            fraction = (fraction + dy / total.toPx()).coerceIn(.15f, .47f)
                        }
                    }
                    .clickable { fraction = if (fraction > .32f) .18f else .47f }
                    .padding(horizontal = 18.dp, vertical = 9.dp)
            ) {
                Spacer(
                    Modifier.align(Alignment.CenterHorizontally)
                        .size(36.dp, 4.dp)
                        .background(SeaMuted.copy(.28f), CircleShape)
                )
                Row(
                    Modifier.fillMaxWidth().padding(top = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SeaTitle(
                        when (tab) {
                            0 -> "全部路线"
                            -1 -> "待排地点"
                            else -> "今日路线"
                        },
                        size = 23,
                    )
                    Caption(if (tab > 0) "长按拖动调整顺序 ⇅" else "点按地点编辑", size = 13)
                }
                if (conflicts) Caption("站序与时间冲突 · 点按地点修改时间", ink = Color(0xFFA04C29), size = 12)
            }
            // Four stops fit above the fixed rail on a normal phone. Larger text scrolls.
            val short = total - sheetY < 445.dp
            val rowHeight = ((total - sheetY - if (short) 189.dp else 194.dp) / 4f).coerceIn(60.dp, 71.dp)
            val gap = if (short) 13.dp else 16.dp
            LazyColumn(
                Modifier.weight(1f).padding(horizontal = 12.dp),
                state = state,
                contentPadding = PaddingValues(top = 5.dp, bottom = 6.dp),
            ) {
                itemsIndexed(rows) { i, n ->
                    val hint = rows.getOrNull(i + 1)?.takeIf { it.day == n.day }
                    var distance by remember(rows, tab) { mutableFloatStateOf(0f) }
                    var dragging by remember(rows, tab) { mutableStateOf(false) }
                    val step = with(density) { (rowHeight + gap).toPx() }
                    Column(
                        Modifier.fillMaxWidth().zIndex(if (dragging) 2f else 0f).graphicsLayer {
                            translationY = distance
                            scaleX = if (dragging) 1.02f else 1f
                            scaleY = scaleX
                        }
                    ) {
                        Row(
                            Modifier.fillMaxWidth()
                                .heightIn(min = rowHeight)
                                .then(
                                    if (dragging || selected == i)
                                        Modifier.glass(
                                            RoundedCornerShape(15.dp),
                                            .98f,
                                            if (dragging) 14.dp else 8.dp,
                                        )
                                    else Modifier
                                )
                                .stopStem(22.5.dp, i == 0 || rows[i - 1].day != n.day, hint == null)
                                .clickable {
                                    selected = i
                                    target = n
                                }
                                .padding(start = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            StopIndex(i + 1, selected == i)
                            Column(
                                Modifier.weight(1f).padding(horizontal = 11.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    n.name,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = SeaInk,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 16.sp,
                                )
                                Spacer(Modifier.height(2.dp))
                                Caption(
                                    (if (tab == 0) "第 " + n.day + " 天 · " else "") +
                                        (if (n.durationMinutes > 0) "停留 " else "建议 ") +
                                        n.stay +
                                        " 分钟" +
                                        if (!notes[stopNoteKey(n)].isNullOrBlank()) " · 有备注"
                                        else "",
                                    size = 13,
                                )
                            }
                            if (n.isLocked) LineIcon("lock", p.deep, 14)
                            Text(
                                n.displayTime().take(8),
                                color = SeaInk,
                                fontSize = 18.sp,
                                style = Numbers,
                            )
                            if (tab > 0)
                                Canvas(
                                    Modifier.size(44.dp)
                                        .semantics { contentDescription = "调整" + n.name + "顺序" }
                                        .pointerInput(rows, i) {
                                            detectDragGesturesAfterLongPress(
                                                onDragStart = {
                                                    dragging = true
                                                    view.performHapticFeedback(
                                                        HapticFeedbackConstants.LONG_PRESS
                                                    )
                                                },
                                                onDragCancel = {
                                                    dragging = false
                                                    distance = 0f
                                                },
                                                onDragEnd = {
                                                    val j =
                                                        (i + (distance / step).roundToInt())
                                                            .coerceIn(rows.indices)
                                                    dragging = false
                                                    distance = 0f
                                                    move(i, j)
                                                },
                                            ) { change, delta ->
                                                change.consume()
                                                distance += delta.y
                                            }
                                        }
                                ) {
                                    for (x in listOf(-1, 1)) for (y in -1..1) drawCircle(
                                        SeaMuted.copy(.6f),
                                        1.7.dp.toPx(),
                                        center + Offset(x * 3.dp.toPx(), y * 6.dp.toPx()),
                                    )
                                }
                            else Spacer(Modifier.width(12.dp))
                        }
                        if (hint != null) {
                            val long = (n.walk(hint) ?: 0) > 35
                            Box(
                                Modifier.fillMaxWidth().height(gap).stopStem(22.5.dp, false, false)
                            ) {
                                if (i != selected)
                                    HorizontalDivider(
                                        Modifier.padding(start = 45.dp, end = 6.dp)
                                            .align(Alignment.Center),
                                        color = SeaMuted.copy(.17f),
                                    )
                                Caption(
                                    if (hint.transitMinutes > 0)
                                        "预计通勤 " + hint.transitMinutes + " 分钟"
                                    else n.connection(hint),
                                    Modifier.padding(start = 44.dp)
                                        .align(Alignment.CenterStart)
                                        .requiredHeight(22.dp)
                                        .shadow(
                                            3.dp,
                                            RoundedCornerShape(7.dp),
                                            ambientColor = p.deep,
                                            spotColor = SeaMuted,
                                        )
                                        .background(
                                            if (long) Color(0xFFFFEFDC) else Color(0xFFF4FAFB)
                                        )
                                        .padding(horizontal = 9.dp, vertical = 2.dp),
                                    if (long) Color(0xFF9C452C) else SeaMuted,
                                    12,
                                )
                            }
                        }
                    }
                }
                if (rows.isEmpty())
                    item {
                        Caption(
                            if (tab < 0) "暂时没有待排地点" else "还没有地点，请添加或从待排中移入。",
                            Modifier.padding(18.dp),
                        )
                    }
            }
            ActionRail {
                SeaButton(
                    if (tab > 0) "添加地点" else "返回",
                    Modifier.weight(1f),
                    false,
                    if (tab > 0) "plus" else "back",
                ) {
                    if (tab > 0) onAdd() else onDay(1)
                }
                SeaButton(
                    if (onVisit == null) "应用修改" else "保存路线",
                    Modifier.weight(1.35f),
                    enabled = dirty && stops.any { it.day > 0 },
                    action = onSave,
                )
            }
        }
    }
    if (leaving)
        AlertDialog(
            onDismissRequest = { leaving = false },
            title = { Text("路线有未保存的修改") },
            confirmButton = { TextButton(onClick = { leaving = false }) { Text("继续编辑") } },
            dismissButton = { TextButton(onClick = onClose) { Text("放弃修改") } },
        )
    target?.let { n ->
        var time by
            remember(n) { mutableStateOf(n.displayTime().takeIf { n.arrival != null }.orEmpty()) }
        var fixed by remember(n) { mutableStateOf(n.isLocked) }
        val i = rows.indexOfFirst { it === n }
        AlertDialog(
            onDismissRequest = { target = null },
            title = { Text(n.name) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    OutlinedTextField(
                        time,
                        { time = it.take(5) },
                        label = { Text("到达时间 HH:mm") },
                        singleLine = true,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(fixed, { fixed = it })
                        Text("锁定预约时间")
                    }
                    if (tab > 0)
                        Row {
                            TextButton(
                                onClick = {
                                    move(i, i - 1)
                                    target = null
                                },
                                enabled = i > 0,
                            ) {
                                Text("上移")
                            }
                            TextButton(
                                onClick = {
                                    move(i, i + 1)
                                    target = null
                                },
                                enabled = i < rows.lastIndex,
                            ) {
                                Text("下移")
                            }
                            TextButton(
                                onClick = {
                                    onEdit(stops.map { if (it === n) n.withDay(0) else it })
                                    target = null
                                }
                            ) {
                                Text("移到待排")
                            }
                        }
                    Row {
                        TextButton(
                            onClick = {
                                target = null
                                onNote(n)
                            }
                        ) {
                            Text("备注")
                        }
                        TextButton(
                            onClick = {
                                target = null
                                onMove(n)
                            }
                        ) {
                            Text("换一天")
                        }
                        TextButton(
                            onClick = {
                                target = null
                                onDelete(n)
                            }
                        ) {
                            Text("移除")
                        }
                    }
                    PlaceLinks(n.placeLookup(city), SeaInk)
                    if (onVisit != null && !dirty && tab > 0)
                        TextButton(
                            onClick = {
                                target = null
                                onVisit(tab, i)
                            }
                        ) {
                            Text("查看地点与打卡 →")
                        }
                }
            },
            confirmButton = {
                TextButton(
                    enabled =
                        time.matches(Regex("([01]?[0-9]|2[0-3]):[0-5][0-9]")) ||
                            time.isEmpty() && !fixed && n.arrival == null,
                    onClick = {
                        val nextTime =
                            if (time == n.displayTime() || time.isEmpty()) n.time else time
                        onEdit(
                            stops.map {
                                if (it === n) n.scheduled(nextTime, n.durationMinutes, fixed)
                                else it
                            }
                        )
                        target = null
                    },
                ) {
                    Text("完成")
                }
            },
            dismissButton = { TextButton(onClick = { target = null }) { Text("取消") } },
        )
    }
}
