package com.omniroute.app.feature.plan

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.omniroute.app.R
import com.omniroute.app.core.planning.RouteNode
import com.omniroute.app.core.planning.reviseLegs
import com.omniroute.app.core.ui.components.dayColor
import com.omniroute.app.core.ui.theme.LocalAppPalette
import com.omniroute.app.feature.auth.BrandOrange
import com.omniroute.app.feature.auth.Ink
import com.omniroute.app.feature.auth.Muted

private val EditorTagBg: Color
    @Composable get() = LocalAppPalette.current.tagBg

/** 备注按「名称 + 时间」归档，调整到别的天时不会丢。 */
fun stopNoteKey(node: RouteNode): String = node.name + "|" + node.time

@Composable
fun RouteEditorScreen(
    city: String?,
    nodes: List<RouteNode>,
    dayCount: Int,
    notes: Map<String, String>,
    onNoteChange: (String, String) -> Unit,
    loadBaseMap: suspend (center: String, zoom: Int, width: Int, height: Int) -> Bitmap?,
    onClose: () -> Unit,
    onApply: (List<RouteNode>) -> Unit,
    initialDay: Int = 1,
    date: java.time.LocalDate? = null,
    onVisit: ((Int, Int) -> Unit)? = null,
) {
    var stops by remember(nodes) { mutableStateOf(nodes) }
    var tab by remember { mutableIntStateOf(initialDay) }
    var noteTarget by remember { mutableStateOf<RouteNode?>(null) }
    var dayTarget by remember { mutableStateOf<RouteNode?>(null) }
    var addDay by remember { mutableStateOf<Int?>(null) }
    var deleteTarget by remember { mutableStateOf<RouteNode?>(null) }
    val undo = remember(nodes) {
        androidx.compose.runtime.mutableStateListOf<Pair<List<RouteNode>, Map<String, String>>>()
    }
    val initialNotes = remember(nodes) { notes }
    var scratch by remember(nodes) { mutableStateOf(notes) }
    fun save() {
        (initialNotes.keys + scratch.keys).forEach { key ->
            if (scratch[key] != initialNotes[key]) onNoteChange(key, scratch[key].orEmpty())
        }
        onApply(stops)
    }
    fun snapshot() {
        undo.add(stops to scratch)
        if (undo.size > 50) undo.removeAt(0)
    }
    fun replace(next: List<RouteNode>) {
        if (next == stops) return
        snapshot()
        if (next.size == stops.size) {
            stops.zip(next).forEach { (old, edited) ->
                if (old.name == edited.name && old.origin == edited.origin && old.time != edited.time) {
                    scratch[stopNoteKey(old)]?.let {
                        scratch = scratch - stopNoteKey(old) + (stopNoteKey(edited) to it)
                    }
                }
            }
        }
        stops = reviseLegs(stops, next)
    }
    MistEditor(
        city.orEmpty(),
        stops,
        dayCount,
        tab,
        date,
        scratch,
        stops != nodes || initialNotes != scratch,
        onDay = { tab = it },
        onEdit = ::replace,
        onNote = { noteTarget = it },
        onMove = { dayTarget = it },
        onAdd = { addDay = tab },
        onDelete = { deleteTarget = it },
        onClose = onClose,
        onSave = ::save,
        onUndo =
            if (undo.isEmpty()) null
            else {
                {
                    val (prior, priorNotes) = undo.removeAt(undo.lastIndex)
                    stops = prior
                    scratch = priorNotes
                }
            },
        onVisit = onVisit,
        load = loadBaseMap,
    )
    noteTarget?.let { node ->
        var draft by remember(node) { mutableStateOf(scratch[stopNoteKey(node)] ?: "") }
        AlertDialog(
            onDismissRequest = { noteTarget = null },
            title = {
                Text(
                    text = stringResource(R.string.plan_editor_note_title, node.name),
                    fontSize = 16.sp,
                    color = Ink,
                )
            },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it.take(120) },
                    placeholder = {
                        Text(
                            text = stringResource(R.string.plan_editor_note_hint),
                            fontSize = 13.sp,
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (draft.trim() != scratch[stopNoteKey(node)].orEmpty()) {
                            snapshot()
                            scratch = scratch + (stopNoteKey(node) to draft.trim())
                        }
                        noteTarget = null
                    }
                ) {
                    Text(text = stringResource(R.string.common_save), color = BrandOrange)
                }
            },
            dismissButton = {
                TextButton(onClick = { noteTarget = null }) {
                    Text(text = stringResource(R.string.common_cancel), color = Muted)
                }
            },
        )
    }

    dayTarget?.let { node ->
        AlertDialog(
            onDismissRequest = { dayTarget = null },
            title = {
                Text(
                    text = stringResource(R.string.plan_editor_assign_title, node.name),
                    fontSize = 16.sp,
                    color = Ink,
                )
            },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    for (day in 1..dayCount) {
                        Row(
                            modifier =
                                Modifier.fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .minimumInteractiveComponentSize()
                                    .clickable(role = Role.Button) {
                                        replace(
                                            stops.map { if (it === node) it.withDay(day) else it }
                                        )
                                        dayTarget = null
                                        tab = day
                                    }
                                    .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier =
                                    Modifier.size(8.dp).background(dayColor(day), CircleShape)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(text = "DAY $day", fontSize = 14.sp, color = Ink)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { dayTarget = null }) {
                    Text(text = stringResource(R.string.common_cancel), color = Muted)
                }
            },
        )
    }

    addDay?.let { day ->
        AddStopDialog(
            day = day,
            onDismiss = { addDay = null },
            onAdd = { node ->
                replace(stops + node)
                addDay = null
            },
        )
    }

    deleteTarget?.let { node ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = {
                Text(
                    text = stringResource(R.string.plan_editor_remove_title, node.name),
                    fontSize = 16.sp,
                    color = Ink,
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.plan_editor_remove_message),
                    fontSize = 12.sp,
                    color = Muted,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        replace(stops.filter { it !== node })
                        deleteTarget = null
                    }
                ) {
                    Text(text = stringResource(R.string.common_delete), color = BrandOrange)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text(text = stringResource(R.string.common_cancel), color = Muted)
                }
            },
        )
    }
}

/** 新增停靠点：名称必填，其余选填；没有坐标的点只在列表里出现。 */
@Composable
private fun AddStopDialog(day: Int, onDismiss: () -> Unit, onAdd: (RouteNode) -> Unit) {
    var name by remember { mutableStateOf("") }
    var time by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var lnglat by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("景点") }
    val canAdd = name.isNotBlank()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.plan_editor_add_title, day),
                fontSize = 16.sp,
                color = Ink,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(30) },
                    label = {
                        Text(text = stringResource(R.string.plan_editor_add_name), fontSize = 12.sp)
                    },
                    placeholder = {
                        Text(
                            text = stringResource(R.string.plan_editor_add_name_hint),
                            fontSize = 12.sp,
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (option in listOf("景点", "餐饮", "住宿", "交通")) {
                        CategoryChip(
                            text = option,
                            selected = category == option,
                            onClick = { category = option },
                        )
                    }
                }
                OutlinedTextField(
                    value = time,
                    onValueChange = { time = it.take(12) },
                    label = {
                        Text(text = stringResource(R.string.plan_editor_add_time), fontSize = 12.sp)
                    },
                    placeholder = {
                        Text(
                            text = stringResource(R.string.plan_editor_add_time_hint),
                            fontSize = 12.sp,
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it.take(60) },
                    label = {
                        Text(
                            text = stringResource(R.string.plan_editor_add_address),
                            fontSize = 12.sp,
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = lnglat,
                    onValueChange = { lnglat = it.take(40) },
                    label = {
                        Text(
                            text = stringResource(R.string.plan_editor_add_coord),
                            fontSize = 12.sp,
                        )
                    },
                    placeholder = {
                        Text(
                            text = stringResource(R.string.plan_editor_add_coord_hint),
                            fontSize = 12.sp,
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = stringResource(R.string.plan_editor_add_coord_note),
                    fontSize = 12.sp,
                    color = Muted,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    RouteNode.create(day, name, time, category, address, lnglat)?.let(onAdd)
                },
                enabled = canAdd,
            ) {
                Text(text = stringResource(R.string.common_add), color = BrandOrange)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.common_cancel), color = Muted)
            }
        },
    )
}

@Composable
private fun CategoryChip(text: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (selected) BrandOrange else EditorTagBg,
        modifier =
            Modifier.clip(RoundedCornerShape(50))
                .minimumInteractiveComponentSize()
                .clickable(role = Role.Button, onClick = onClick),
    ) {
        Text(
            text = text,
            fontSize = 12.sp,
            color = if (selected) LocalAppPalette.current.onBrand else Ink,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}
