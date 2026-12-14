package com.omniroute.app.feature.trip

import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.google.gson.JsonParser
import com.omniroute.app.core.data.SyncResult
import com.omniroute.app.core.network.dto.TripPlanDto
import com.omniroute.app.core.planning.*
import com.omniroute.app.core.ui.SystemBarIcons
import com.omniroute.app.core.ui.components.*
import com.omniroute.app.core.ui.theme.*
import com.omniroute.app.feature.plan.MapLoad
import com.omniroute.app.feature.plan.SeaMap
import com.omniroute.app.feature.plan.chartHeight
import java.time.LocalDate

@Composable
internal fun OfflineRoute(
    result: SyncResult,
    busy: Boolean,
    load: MapLoad,
    back: () -> Unit,
    retry: () -> Unit,
    discard: () -> Unit,
    overwrite: (TripPlanDto) -> Unit,
) {
    val draft = result.draft ?: return
    val cloud = result.conflict
    val context = LocalContext.current
    val onReconnect by rememberUpdatedState(retry)
    val canRetry by rememberUpdatedState(!busy && cloud == null)
    LifecycleResumeEffect(draft.revision) {
        val manager =
            context.getSystemService(android.content.Context.CONNECTIVITY_SERVICE)
                as ConnectivityManager
        val callback =
            object : ConnectivityManager.NetworkCallback() {
                private var disconnected = manager.activeNetwork == null

                override fun onLost(network: Network) {
                    disconnected = true
                }

                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                    if (
                        disconnected &&
                            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    ) {
                        disconnected = false
                        android.os.Handler(android.os.Looper.getMainLooper()).post {
                            if (canRetry) onReconnect()
                        }
                    }
                }
            }
        manager.registerDefaultNetworkCallback(callback)
        onPauseOrDispose { manager.unregisterNetworkCallback(callback) }
    }
    val local = remember(draft) { TripContentEditor.readNodes(draft.content) }
    val original =
        remember(draft, cloud) { TripContentEditor.readNodes(cloud?.content ?: draft.base) }
    val city = remember(draft) { TripItinerary.parse(draft.content).city.orEmpty() }
    val days = (local + original).map { it.day }.distinct().sorted()
    var day by rememberSaveable(draft.revision) { mutableIntStateOf(draft.day) }
    var compare by rememberSaveable { mutableStateOf(false) }
    var decision by remember { mutableStateOf(false) }
    var discardConfirm by remember { mutableStateOf(false) }
    val current = local.filter { it.day == day }
    val old = original.filter { it.day == day }
    val showing = if (compare) old else current
    val p = sea
    SystemBarIcons(true)
    BackHandler(onBack = back)
    val start =
        remember(draft) {
            runCatching {
                    val data = JsonParser.parseString(draft.content).asJsonObject
                    LocalDate.parse((data["start_date"] ?: data["startDate"]).asString.take(10))
                }
                .getOrNull()
        }
    var menu by remember { mutableStateOf(false) }
    var focus by remember(day, compare) { mutableIntStateOf(0) }
    val scroll = rememberScrollState()
    BoxWithConstraints(Modifier.fillMaxSize().background(p.mist).navigationBarsPadding()) {
        val total = maxHeight
        val compact = total < 510.dp
        val chart =
            if (compact) WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 66.dp
            else chartHeight(total)
        val short = total - chart < 445.dp
        val stopHeight =
            ((total - chart - if (short) 229.dp else 253.dp) / 4f).coerceIn(53.dp, 66.dp)
        if (!compact) {
            SeaMap(
                city,
                showing,
                focus,
                Modifier.fillMaxWidth().height(chart),
                load,
                if (compare) null else old,
            ) {
                focus = it
            }
        }
        Column(
            Modifier.fillMaxWidth().statusBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SeaCircle("back", "返回", action = back)
                Text(
                    listOf(city, "第 " + day + " 天").filter { it.isNotBlank() }.joinToString(" · "),
                    color = SeaInk,
                    fontWeight = FontWeight.Bold,
                    fontSize = 19.sp,
                    maxLines = 1,
                )
                Box {
                    Box(
                        Modifier.size(44.dp).glass(CircleShape).clickable { menu = true },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("•••", color = SeaMuted, letterSpacing = 1.sp)
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text("放弃本机草稿") },
                            enabled = !busy,
                            onClick = {
                                menu = false
                                discardConfirm = true
                            },
                        )
                    }
                }
            }
            if (!compact) {
                val pulse =
                    rememberInfiniteTransition(label = "草稿")
                        .animateFloat(
                            .46f,
                            1f,
                            infiniteRepeatable(tween(950), RepeatMode.Reverse),
                            label = "本机",
                        )
                Row(
                    Modifier.padding(top = 10.dp)
                        .glass(CircleShape, .94f)
                        .background(Amber.copy(.07f))
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(15.dp).background(Amber.copy(.23f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Spacer(
                            Modifier.size(8.dp)
                                .graphicsLayer { alpha = pulse.value }
                                .background(Amber, CircleShape)
                        )
                    }
                    Caption(
                        if (compare) "  原计划"
                        else if (cloud != null) "  本机草稿 · 存在冲突" else "  本机草稿 · 待同步",
                        ink = Color(0xFF85491E),
                        size = 14,
                    )
                }
            }
        }
        Column(
            Modifier.fillMaxWidth()
                .padding(top = chart)
                .fillMaxHeight()
                .glass(RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp), .88f, 14.dp)
        ) {
            Spacer(
                Modifier.align(Alignment.CenterHorizontally)
                    .padding(top = 10.dp, bottom = 12.dp)
                    .size(38.dp, 4.dp)
                    .background(SeaMuted.copy(.29f), CircleShape)
            )
            Column(Modifier.weight(1f).verticalScroll(scroll).padding(horizontal = 18.dp)) {
                Row(
                    Modifier.fillMaxWidth()
                        .background(Color(0xFFFCF2E4), RoundedCornerShape(15.dp))
                        .border(1.dp, Amber.copy(.37f), RoundedCornerShape(15.dp))
                        .padding(horizontal = 14.dp, vertical = if (short) 10.dp else 14.dp)
                ) {
                    LineIcon("warning", Color(0xFF96501D), 20)
                    Column(Modifier.padding(start = 10.dp)) {
                        Text(
                            if (cloud == null) "同步待确认，草稿已保存在本机" else "云端路线有新修改",
                            color = Color(0xFF743819),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Caption(
                            if (cloud == null) "恢复连接后自动核对，也可手动重试。" else "请对照两份行程，再决定保留哪一份。",
                            Modifier.padding(top = 3.dp),
                            ink = Color(0xFF784925),
                            size = 13,
                        )
                    }
                }
                val date = start?.plusDays(day - 1L)
                Row(
                    Modifier.fillMaxWidth()
                        .padding(top = if (short) 10.dp else 15.dp, bottom = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SeaTitle(if (compare) "原计划" else "调整后的路线", Modifier.weight(1f), 22)
                    val label =
                        date?.let { it.monthValue.toString() + " 月 " + it.dayOfMonth + " 日" }
                            ?: "第 " + day + " 天"
                    Caption(
                        label + if (days.size > 1) "  ›" else "",
                        Modifier.clickable(enabled = days.size > 1) {
                                day = days[(days.indexOf(day) + 1) % days.size]
                            }
                            .padding(vertical = 6.dp),
                        size = 14,
                    )
                }
                showing.forEachIndexed { i, n ->
                    Row(
                        Modifier.fillMaxWidth()
                            .heightIn(min = stopHeight)
                            .stopStem(12.5.dp, i == 0, i == showing.lastIndex)
                            .clickable { focus = i },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        StopIndex(i + 1, focus == i)
                        Column(Modifier.weight(1f).padding(horizontal = 13.dp)) {
                            Text(
                                n.name,
                                color = SeaInk,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                            )
                            Caption("停留 " + n.stay + " 分钟", Modifier.padding(top = 3.dp), size = 13)
                        }
                        if (!compare && old.getOrNull(i) != n)
                            Spacer(
                                Modifier.padding(end = 8.dp)
                                    .size(8.dp)
                                    .background(Amber, CircleShape)
                            )
                        Text(n.displayTime(), style = Numbers, color = SeaInk, fontSize = 18.sp)
                    }
                    if (i < showing.lastIndex)
                        HorizontalDivider(
                            Modifier.padding(start = 38.dp),
                            color = SeaMuted.copy(.16f),
                        )
                }
                if (showing.isEmpty()) Caption("这一天没有安排地点。", Modifier.padding(vertical = 14.dp))
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            ActionRail {
                SeaButton(if (compare) "查看草稿" else "查看原计划", Modifier.weight(1f), false) {
                    compare = !compare
                }
                SeaButton(
                    if (cloud == null) "重新同步" else "比较版本",
                    Modifier.weight(1.5f),
                    symbol = if (cloud == null) "sync" else "",
                    enabled = !busy,
                ) {
                    if (cloud == null) retry() else decision = true
                }
            }
        }
    }
    if (decision && cloud != null)
        AlertDialog(
            onDismissRequest = { decision = false },
            title = { Text("选择要保留的整份行程") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text("使用本机版本将替换云端行程，包括其他日期的修改。")
                    listOf("云端" to original, "本机" to local).forEach { (name, items) ->
                        Text(name, Modifier.padding(vertical = 8.dp), fontWeight = FontWeight.Bold)
                        items.forEach {
                            Text(
                                "第 " +
                                    it.day +
                                    " 天 · " +
                                    it.displayTime() +
                                    "  " +
                                    it.name +
                                    "  / " +
                                    it.stay +
                                    " 分钟"
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        decision = false
                        overwrite(cloud)
                    }
                ) {
                    Text("使用本机并上传")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        decision = false
                        discardConfirm = true
                    }
                ) {
                    Text("使用云端")
                }
            },
        )
    if (discardConfirm)
        AlertDialog(
            onDismissRequest = { discardConfirm = false },
            title = { Text("放弃本机草稿？") },
            text = { Text("未同步的修改会丢失。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        discardConfirm = false
                        discard()
                    }
                ) {
                    Text("放弃草稿")
                }
            },
            dismissButton = { TextButton(onClick = { discardConfirm = false }) { Text("取消") } },
        )
}
