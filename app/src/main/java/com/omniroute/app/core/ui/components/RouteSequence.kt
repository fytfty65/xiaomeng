package com.omniroute.app.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.omniroute.app.R
import com.omniroute.app.core.planning.RouteNode

/** The order comes from the editable itinerary. Spacing does not represent distance. */
@Composable
internal fun RouteSequence(nodes: List<RouteNode>, missing: Int, city: String?) {
    if (nodes.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.map_no_stops), color = MapMuted)
        }
        return
    }
    Text(stringResource(R.string.map_missing_stops, missing), Modifier.padding(horizontal = 12.dp),
        color = MapMuted, fontSize = 12.sp)
    var selected by remember(nodes) { mutableStateOf<Pair<Int, Int>?>(null) }
    val days = remember(nodes) { nodes.groupBy { it.day }.toSortedMap() }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 5.dp)) {
        days.forEach { (day, stops) ->
            item {
                Text(stringResource(R.string.map_day, day), color = MapMuted,
                    fontSize = 12.sp, modifier = Modifier.padding(top = 3.dp))
            }
            itemsIndexed(stops) { index, node ->
                val key = day to index
                val expanded = selected == key
                val color = dayColor(day)
                Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { selected = if (expanded) null else key }
                    .drawBehind {
                        val x = 12.dp.toPx()
                        val y = 24.dp.toPx()
                        if (index > 0) drawLine(color, Offset(x, 0f), Offset(x, y), 2.dp.toPx())
                        if (index < stops.lastIndex) drawLine(color, Offset(x, y), Offset(x, size.height), 2.dp.toPx())
                    }.padding(vertical = 12.dp), verticalAlignment = Alignment.Top) {
                    Box(Modifier.size(24.dp).background(color, CircleShape), contentAlignment = Alignment.Center) {
                        Text((index + 1).toString(), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    Column(Modifier.weight(1f).padding(start = 10.dp)) {
                        Text(node.name, color = MapInk, fontSize = 15.sp, lineHeight = 24.sp)
                        if (expanded) {
                            val details = listOf(routeTimeText(node), node.address.ifBlank { node.description },
                                if (node.hasCoordinate()) stringResource(R.string.map_located)
                                else stringResource(R.string.map_coord_missing)).filter { it.isNotBlank() }
                            PlaceLinks(node.placeLookup(city), MapInk)
                            Text(details.joinToString(" · "), color = MapMuted, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}
