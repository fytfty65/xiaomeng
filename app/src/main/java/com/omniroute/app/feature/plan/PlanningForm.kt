package com.omniroute.app.feature.plan

import android.content.Context
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.omniroute.app.R
import com.omniroute.app.core.planning.shortDay
import com.omniroute.app.core.ui.components.*
import com.omniroute.app.core.ui.theme.*
import com.omniroute.app.core.ui.wheelScroll
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.delay

internal val PreferenceOptions = listOf(
    "美食", "自然风光", "人文历史", "亲子", "摄影", "慢节奏", "购物", "夜生活",
)

/** 把结构化参数翻译成「会按哪些方向检索」的提示，避免承诺具体数据源结果。 */
internal fun retrievalHint(
    context: Context,
    city: String,
    days: Int,
    preferences: Collection<String>,
): String {
    val parts = mutableListOf(
        context.getString(R.string.plan_retrieval_highlights, city),
        context.getString(R.string.plan_retrieval_pace, city, days),
    )
    if (preferences.contains("美食")) {
        parts += context.getString(R.string.plan_retrieval_food, city)
    }
    if (preferences.contains("自然风光")) {
        parts += context.getString(R.string.plan_retrieval_nature, city)
    }
    if (preferences.contains("人文历史")) {
        parts += context.getString(R.string.plan_retrieval_culture, city)
    }
    if (preferences.contains("亲子")) {
        parts += context.getString(R.string.plan_retrieval_family, city)
    }
    parts += context.getString(R.string.plan_retrieval_weather, city)
    return context.getString(
        R.string.plan_retrieval_summary,
        parts.joinToString(context.getString(R.string.plan_retrieval_join)),
    )
}

private enum class EditPart(val heading: String) {
    City("从哪里，到哪里？"), Date("哪天出发？"), Travelers("同行旅人"),
    Budget("全程预算"), Details("交通偏好与必去地点"), Idea("一句话规划"), Draft("载入上次草稿？")
}

private val seasonalCities = mapOf(
    JourneySeason.Spring to listOf("扬州", "杭州", "无锡", "林芝"),
    JourneySeason.Summer to listOf("青岛", "威海", "舟山", "厦门"),
    JourneySeason.Autumn to listOf("喀纳斯", "九寨沟", "腾冲", "阿尔山"),
    JourneySeason.Winter to listOf("哈尔滨", "禾木", "阿勒泰", "长白山"),
)

private fun tripTitle(city: String) = when (city.removeSuffix("市")) {
    "" -> "下一站，去哪里？"
    "青岛", "威海", "舟山", "厦门" -> "$city，沿海而行"
    "杭州", "无锡", "扬州" -> "$city，沿水漫步"
    "哈尔滨" -> "哈尔滨，漫步江畔"
    "乌鲁木齐" -> "乌鲁木齐，远望天山"
    else -> "去$city"
}

private fun durationLabel(days: Int): String =
    if (days in 1..10) "一二三四五六七八九十"[days - 1].toString() else days.toString()

@Composable
internal fun PlanningForm(state: PlanningUiState, vm: PlanningViewModel, back: () -> Unit, submit: () -> Unit) {
    val season = LocalJourneySeason.current
    var edit by rememberSaveable { mutableStateOf<EditPart?>(null) }
    val scroll = rememberScrollState()
    val shaded by remember { derivedStateOf { scroll.value > 12 } }
    val city = state.destination.trim()
    val date = runCatching { LocalDate.parse(state.startDate) }.getOrNull()
    val dates = date?.let {
        it.shortDay() + if (state.days == 1) "" else " — " + it.plusDays(state.days - 1L).shortDay()
    } ?: "日期待定"
    val extras = listOf(state.transport, state.mustSee).filter { it.isNotBlank() }
    val seasonalThemes = when (season) {
        JourneySeason.Spring -> listOf("赏花漫步", "古镇园林")
        JourneySeason.Summer -> listOf("海边慢走", "老城建筑")
        JourneySeason.Autumn -> listOf("秋林徒步", "山间日落")
        JourneySeason.Winter -> listOf("赏雪漫步", "温泉度假")
    }
    val themes = (seasonalThemes + listOf("摄影", "人文历史", "美食", "亲子") + state.preferences).distinct()
    var more by rememberSaveable { mutableStateOf(false) }
    val busy = state.preparing || state.writingDraft || state.chatParsing
    LaunchedEffect(state.draftNotice) {
        if (state.draftNotice != null) {
            delay(2900)
            vm.clearDraftNotice()
        }
    }

    JournalPage("规划新行程", shaded, back,
        action = { SeaCircle("edit", "一句话规划", dark = true) { edit = EditPart.Idea } },
        footer = {
            (state.errorText ?: state.draftNotice)?.let {
                Caption(it, Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
                    ink = if (state.errorText != null) Color(0xFF943B2C) else sea.deep)
            }
            ActionRail {
                SeaButton(if (state.writingDraft) "保存中…" else "存为草稿", Modifier.weight(1f), false,
                    enabled = !busy, action = vm::saveDraft)
                SeaButton(if (state.preparing) "准备中…" else "生成${durationLabel(state.days)}日路书 →",
                    Modifier.weight(1.8f), enabled = !busy) {
                    if (city.isBlank()) edit = EditPart.City else submit()
                }
            }
        }
    ) {
        val height = (maxHeight * .39f).coerceIn(190.dp, 303.dp)
        // Reserve room for a check mark and four full-width characters at the current font scale.
        val chipWidth = with(LocalDensity.current) { 52.sp.toDp() } + 44.dp
        val columns = if (maxWidth - 54.dp < chipWidth * 3) 2 else 3
        Column(Modifier.fillMaxSize().verticalScroll(scroll).wheelScroll(scroll)) {
            JournalCover(height, framing = -1f) {
                JournalKicker("0${season.ordinal + 1}   /   ${season.name.uppercase(Locale.ROOT)}")
                SeaTitle(tripTitle(city), Modifier.padding(top = 7.dp, bottom = 4.dp)
                    .clickable { edit = EditPart.City }, if (city.length > 7) 26 else 32, Color.White, 2)
                Row(Modifier.clickable { edit = EditPart.City }.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LineIcon("pin", Color.White, 16)
                    Caption(state.origin.ifBlank { "出发地待定" } + "   →   " + city.ifEmpty { "选择目的地" },
                        Modifier.weight(1f), Color.White, 14)
                }
            }
            Column(Modifier.padding(horizontal = 19.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SeaTitle("这趟旅行", Modifier.weight(1f), 22)
                    Text(if (city.isEmpty()) "选择目的地  ›" else "更换目的地  ›",
                        Modifier.clickable { edit = EditPart.City }.padding(vertical = 10.dp),
                        fontSize = 13.sp, color = sea.deep, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(9.dp))
                Column(Modifier.fillMaxWidth().glass().padding(horizontal = 15.dp)) {
                    PlanRow("calendar", "出行日期", dates + "    ${state.days} 天") { edit = EditPart.Date }
                    HorizontalDivider(color = SeaMuted.copy(.15f))
                    PlanRow("people", "同行旅人", "${state.travelers} 人") { edit = EditPart.Travelers }
                    HorizontalDivider(color = SeaMuted.copy(.15f))
                    val amount = state.budget.toIntOrNull()?.takeIf { it > 0 }
                    PlanRow("wallet", "全程预算", amount?.let { "¥ " + "%,d".format(Locale.CHINA, it) } ?: "暂不设限") {
                        edit = EditPart.Budget
                    }
                }
                Row(Modifier.padding(top = 21.dp, bottom = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                    SeaTitle("想怎样度过？", Modifier.weight(1f), 22)
                    Text(if (more) "收起" else "多选 · 更多", Modifier.clickable { more = !more }.padding(vertical = 4.dp),
                        color = sea.deep, fontSize = 13.sp)
                }
                val tags = if (more) (themes + PreferenceOptions).distinct() else themes
                tags.chunked(columns).forEach { line ->
                    Row(Modifier.fillMaxWidth().padding(bottom = 9.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        line.forEach { tag ->
                            JournalChoice(tag, tag in state.preferences, Modifier.weight(1f)) { vm.onTogglePreference(tag) }
                        }
                        repeat(columns - line.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                Row(Modifier.fillMaxWidth().clickable { edit = EditPart.Details }.padding(vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("交通偏好与必去地点", color = sea.deep, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        if (extras.isNotEmpty()) Caption(extras.joinToString(" · "))
                    }
                    LineIcon(if (extras.isEmpty()) "plus" else "edit", sea.deep, 17)
                }
                state.room?.let { Caption(stringResource(R.string.plan_form_room_hint, it.roomName, it.inviteCode)) }
                if (state.draft != null && state.draft != state.draftSnapshot()) {
                    HorizontalDivider(color = SeaMuted.copy(.15f))
                    PlanRow("book", "继续本机草稿", state.draft.destination.ifBlank { "上次的计划" }) {
                        edit = EditPart.Draft
                    }
                }
                Spacer(Modifier.height(22.dp))
            }
        }
    }
    edit?.let { part ->
        EditPlan(part, state, vm, season) { edit = null }
    }
}

@Composable
private fun PlanRow(icon: String, label: String, value: String, action: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(onClick = action).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        LineIcon(icon, sea.deep, 20)
        Text(label, color = SeaMuted, fontSize = 14.sp)
        Text(value, Modifier.weight(1f), color = SeaInk, fontSize = 15.sp, style = Numbers, maxLines = 2,
            textAlign = androidx.compose.ui.text.style.TextAlign.End, overflow = TextOverflow.Ellipsis)
        LineIcon("next", SeaMuted, 15)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditPlan(
    part: EditPart, state: PlanningUiState, vm: PlanningViewModel,
    season: JourneySeason, dismiss: () -> Unit,
) {
    var origin by rememberSaveable { mutableStateOf(state.origin) }
    var city by rememberSaveable { mutableStateOf(state.destination) }
    var days by rememberSaveable { mutableIntStateOf(state.days) }
    var travelers by rememberSaveable { mutableIntStateOf(state.travelers) }
    var budget by rememberSaveable { mutableStateOf(state.budget) }
    var transport by rememberSaveable { mutableStateOf(state.transport) }
    var places by rememberSaveable { mutableStateOf(state.mustSee) }
    var start by rememberSaveable { mutableStateOf(state.startDate) }
    var calendar by rememberSaveable { mutableStateOf(false) }
    val choices = seasonalCities.getValue(season)
    val p = sea
    ModalBottomSheet(onDismissRequest = dismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = p.mist, contentColor = SeaInk) {
        Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            SeaTitle(part.heading, size = 24)
            when (part) {
                EditPart.City -> {
                    var editingOrigin by remember { mutableStateOf(false) }
                    PlanField("目的地", city, onFocus = { editingOrigin = false }) { city = it.take(60) }
                    PlanField("出发地（选填）", origin, onFocus = { editingOrigin = true }) { origin = it.take(60) }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Caption(if (editingOrigin) "常用出发地" else "当季灵感", Modifier.weight(1f))
                        TextButton(onClick = { val previous = origin; origin = city; city = previous }) { Text("互换起点和终点") }
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (editingOrigin) {
                            listOf("上海", "北京", "杭州", "广州", "成都", "西安", "武汉", "深圳").forEach { place ->
                                JournalChoice(place, origin == place) { origin = place }
                            }
                        } else {
                            choices.forEach { place -> JournalChoice(place, city == place) { city = place } }
                        }
                    }
                }
                EditPart.Date -> {
                    PlanRow("calendar", "出发日期", start.ifEmpty { "点选日期" }) { calendar = true }
                    if (start.isNotBlank()) TextButton(onClick = { start = "" }) { Text("暂不确定日期") }
                    Quantity("出行天数", days, 30, "天") { days = it }
                    runCatching { LocalDate.parse(start) }.getOrNull()?.let {
                        Caption("行程至 ${it.plusDays(days - 1L)}，共 ${days - 1} 晚")
                    }
                }
                EditPart.Travelers -> Quantity("出行人数", travelers, 20, "人") { travelers = it }
                EditPart.Budget -> {
                    PlanField("全员合计（人民币）", budget, number = true) {
                        if (it.length <= 6 && it.all { c -> c in '0'..'9' }) budget = it
                    }
                    val amount = budget.toIntOrNull() ?: 0
                    Caption(if (amount < 1) "留空表示暂不设限。" else
                        "按 ${state.travelers} 人、${state.days} 天均分，每人每天约 ¥${amount / state.days / state.travelers}。")
                }
                EditPart.Details -> {
                    Caption("优先考虑的交通方式")
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("", "公共交通", "自驾", "步行", "打车").forEach { mode ->
                            JournalChoice(mode.ifBlank { "不限" }, transport == mode) { transport = mode }
                        }
                    }
                    PlanField("必去地点（多个地点用顿号分开）", places) { places = it.take(120) }
                    Caption("会把这些要求交给规划服务，生成后请核对路线。")
                }
                EditPart.Idea -> {
                    PlanField("说说这次想去哪、玩几天", state.chatText, multiline = true, update = vm::onChatTextChange)
                    if (state.chatParsed == null) {
                        val example = "${choices.first()}玩 3 天，喜欢美食和摄影"
                        TextButton(onClick = { vm.onChatTextChange(example) }) { Text("试试「$example」") }
                    }
                    (state.chatHint ?: state.errorText)?.let { Text(it, color = p.deep, fontSize = 14.sp) }
                }
                EditPart.Draft -> {
                    Caption("用本机上次保存的内容替换当前表单，尚未存为草稿的输入会丢失。")
                    state.draft?.let { Caption("${it.destination}  ·  ${it.days} 天  ·  ${it.travelers} 人", ink = p.deep) }
                }
            }
            val label = when {
                part != EditPart.Idea -> "确定"
                state.chatParsing -> "正在识别…"
                state.chatParsed != null -> "确认填入"
                else -> "识别行程"
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SeaButton("取消", Modifier.weight(1f), false, action = dismiss)
                SeaButton(label, Modifier.weight(1.8f),
                    enabled = when (part) {
                        EditPart.Idea -> !state.chatParsing && state.chatText.isNotBlank()
                        EditPart.City -> city.isNotBlank()
                        else -> true
                    }) {
                    when (part) {
                        EditPart.City -> { vm.onOriginChange(origin.trim()); vm.onDestinationChange(city.trim()) }
                        EditPart.Date -> {
                            vm.onDaysChange(days)
                            val selected = runCatching { LocalDate.parse(start) }.getOrNull()
                            if (selected == null) vm.onStartDateClear()
                            else vm.onStartDateSelected(selected.toEpochDay() * DAY_MS)
                        }
                        EditPart.Travelers -> vm.onTravelersChange(travelers)
                        EditPart.Budget -> vm.onBudgetChange(budget)
                        EditPart.Details -> vm.onDetails(transport, places)
                        EditPart.Draft -> vm.restoreDraft()
                        EditPart.Idea -> {
                            if (state.chatParsed == null) {
                                vm.applyChatIdea()
                                return@SeaButton
                            }
                            vm.confirmChatIdea()
                        }
                    }
                    dismiss()
                }
            }
        }
    }
    if (calendar) {
        val today = LocalDate.now().toEpochDay() * DAY_MS
        val selected = runCatching { LocalDate.parse(start).toEpochDay() * DAY_MS }.getOrDefault(today)
        val picker = rememberDatePickerState(initialSelectedDateMillis = maxOf(today, selected),
            selectableDates = remember(today) {
                object : SelectableDates {
                    override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis >= today
                }
            })
        DatePickerDialog(onDismissRequest = { calendar = false }, confirmButton = {
            TextButton(enabled = picker.selectedDateMillis != null, onClick = {
                picker.selectedDateMillis?.let { start = LocalDate.ofEpochDay(it / DAY_MS).toString() }
                calendar = false
            }) { Text("选择") }
        }, dismissButton = { TextButton(onClick = { calendar = false }) { Text("取消") } }) {
            DatePicker(picker, showModeToggle = false)
        }
    }
}

private const val DAY_MS = 86_400_000L

@Composable
private fun PlanField(label: String, value: String, number: Boolean = false, multiline: Boolean = false,
                      onFocus: () -> Unit = {}, update: (String) -> Unit) {
    OutlinedTextField(value, update, Modifier.fillMaxWidth().onFocusChanged { if (it.isFocused) onFocus() }, singleLine = !multiline,
        label = { Text(label, fontSize = 14.sp) }, shape = RoundedCornerShape(14.dp),
        keyboardOptions = KeyboardOptions(keyboardType = if (number) KeyboardType.Number else KeyboardType.Text),
        colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = SeaMuted.copy(.40f),
            unfocusedContainerColor = Color.White.copy(.6f), focusedContainerColor = Color.White))
}

@Composable
private fun Quantity(label: String, count: Int, max: Int, unit: String, update: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().glass().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f).padding(start = 8.dp), color = SeaInk)
        IconButton({ update(count - 1) }, Modifier.semantics { contentDescription = "减少$label" }, enabled = count > 1) {
            Text("−", fontSize = 22.sp)
        }
        Text("$count $unit", color = SeaInk, style = Numbers)
        IconButton({ update(count + 1) }, Modifier.semantics { contentDescription = "增加$label" }, enabled = count < max) {
            Text("+", fontSize = 22.sp)
        }
    }
}
