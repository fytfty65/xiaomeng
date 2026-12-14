package com.omniroute.app.feature.trip

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.*
import com.omniroute.app.core.auth.TravelVault
import com.omniroute.app.core.data.RouteDatabase
import com.omniroute.app.core.network.dto.TripPlanDto
import com.omniroute.app.core.planning.*
import com.omniroute.app.core.ui.components.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** No navigation into authenticated destinations, writes or outgoing intents. */
@Composable
internal fun OfflineLibrary(owner: String, trips: List<TripPlanDto>, checking: Boolean,
                            retry: () -> Unit, leaveLabel: String = "返回登录", leave: () -> Unit) {
    com.omniroute.app.core.ui.SystemBarIcons(true)
    val context = LocalContext.current
    var current by rememberSaveable(owner) { mutableStateOf(trips.first().id) }
    val trip = trips.firstOrNull { it.id == current } ?: trips.first()
    val p = sea
    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(p.mist, Color.White)))
        .safeDrawingPadding().padding(horizontal = 20.dp)) {
        Spacer(Modifier.height(24.dp))
        Caption("OMNIROUTE     /     OFFLINE", ink = p.deep, size = 11)
        SeaTitle("离线路书", Modifier.padding(vertical = 8.dp), size = 31)
        Caption("暂时无法连接 · 仅供查看，本机内容可能与云端不同")
        LazyRow(Modifier.padding(vertical = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(trips) { item ->
                val active = item.id == trip.id
                Text(item.title.orEmpty().ifBlank { item.destCity ?: "我的行程" },
                    Modifier.background(if (active) p.deep else Color.White, RoundedCornerShape(14.dp))
                        .clickable { current = item.id }.padding(14.dp),
                    color = if (active) Color.White else SeaInk, fontSize = 14.sp)
            }
        }
        key(trip.id) {
            val data by produceState<Triple<Boolean, List<RouteNode>, StayPlan?>?>(null) {
                value = withContext(Dispatchers.IO) {
                    val draft = runCatching { RouteDatabase.open(context).get(owner, trip.id) }.getOrNull()
                    Triple(draft != null, TripContentEditor.readNodes(draft?.content ?: trip.content),
                        TravelVault(context).stay(owner, trip.id))
                }
            }
            LazyColumn(Modifier.weight(1f)) {
                val copy = data
                if (copy == null) item { Caption("正在打开本机副本…") }
                else {
                    if (copy.first) item { Caption("未同步草稿 · 仅本机可见", ink = Clay) }
                    copy.third?.takeIf { it.name.isNotBlank() }?.let { stay ->
                        item {
                            Column(Modifier.fillMaxWidth().glass().padding(16.dp)) {
                                Caption("第 ${stay.day} 天入住  /  ${stay.nights} 晚" + stay.deadline.takeIf { it.isNotBlank() }?.let { "   最晚 $it 到店" }.orEmpty())
                                SeaTitle(stay.name, size = 20, lines = 2)
                                if (stay.address.isNotBlank()) Text(stay.address, color = SeaMuted, fontSize = 13.sp)
                            }
                        }
                    }
                    if (copy.second.isEmpty()) item { Caption("这份副本还没有地点") }
                    for ((day, stops) in copy.second.groupBy { it.day }) {
                        item { SeaTitle("第 $day 天", Modifier.padding(vertical = 12.dp), 21) }
                        itemsIndexed(stops) { i, node ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                                Text(node.displayTime(), Modifier.width(66.dp), style = Numbers, color = p.deep)
                                Column(Modifier.weight(1f)) {
                                    Text(node.name, color = SeaInk, style = Numbers)
                                    if (node.address.isNotBlank()) Text(node.address, color = SeaMuted, fontSize = 13.sp)
                                    stops.getOrNull(i + 1)?.let { Caption(node.connection(it), size = 12) }
                                }
                            }
                        }
                    }
                }
            }
        }
        Row(Modifier.padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SeaButton(leaveLabel, Modifier.weight(1f), primary = false, enabled = !checking, action = leave)
            SeaButton(if (checking) "连接中…" else "重新连接", Modifier.weight(1.4f), enabled = !checking, action = retry)
        }
    }
}
