package com.omniroute.app.feature.trip

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.*
import com.omniroute.app.core.ui.wheelScroll
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.*
import com.omniroute.app.AppContainer
import com.omniroute.app.core.auth.TravelVault
import com.omniroute.app.core.network.dto.*
import com.omniroute.app.core.planning.*
import com.omniroute.app.core.ui.components.*
import com.omniroute.app.core.ui.theme.*
import kotlinx.coroutines.*

@Composable
internal fun StayEntry(
    container: AppContainer, trip: TripPlanDto,
    onOpen: () -> Unit,
) {
    val world = LocalJourneySeason.current.world
    if (trip.days < 2) return
    val owner = container.authRepository.user?.id ?: return
    val context = LocalContext.current
    val saved by produceState<StayPlan?>(null, trip.id, owner) {
        value = withContext(Dispatchers.IO) { TravelVault(context).stay(owner, trip.id) }
    }
    val note = saved
    val caption = when {
        note == null -> "从两天的路线选住处，算每晚可用预算"
        !note.fits(trip.days) -> "行程天数有变，请核对住宿日期"
        else -> "第 ${note.day} 天入住  ·  ${note.rooms} 间 × ${note.nights} 晚" +
            (note.order?.let { "   订单 ¥" + yuan(it) } ?: "")
    }
    Row(Modifier.fillMaxWidth().spatialIsland(20.dp).clickable(onClick = onOpen).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(42.dp).background(world.light.copy(.14f), RoundedCornerShape(13.dp)), Alignment.Center) {
            LineIcon("pin", world.light)
        }
        Column(Modifier.weight(1f)) {
            SeaTitle(note?.name?.takeIf { it.isNotBlank() } ?: "住在哪里", size = 19, ink = world.ink)
            Caption(caption, Modifier.padding(top = 3.dp), ink = world.secondary, size = 12)
        }
        LineIcon("next", world.light, 17)
    }
}

@Composable
internal fun DepartureChecks(content: String?) {
    val world = LocalJourneySeason.current.world
    val checks = remember(content) { routeChecks(TripContentEditor.readNodes(content)) }
    if (checks.isEmpty()) return
    var expanded by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(top = 10.dp).spatialIsland(18.dp).clickable { expanded = !expanded }
        .padding(horizontal = 16.dp, vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LineIcon("time", world.light, 18)
            Text("出发前核对   ·   ${checks.size} 项", Modifier.weight(1f).padding(start = 9.dp),
                color = world.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Caption(if (expanded) "收起" else "查看", ink = world.light)
        }
        if (expanded) checks.forEach { Caption(it, Modifier.padding(top = 9.dp), world.secondary) }
    }
}

private data class Ledger(val totals: BudgetSummaryDto, val entries: List<ExpenseDto>)

@Composable
internal fun StayPlanner(container: AppContainer, trip: TripPlanDto, initialTab: Int = 0, close: () -> Unit) {
    val context = LocalContext.current
    val owner = container.authRepository.user?.id.orEmpty()
    val vault = remember { TravelVault(context.applicationContext) }
    var initial by remember(trip.id, owner) { mutableStateOf<StayPlan?>(null) }
    var ledger by remember(trip.id) { mutableStateOf<Ledger?>(null) }
    var loading by remember { mutableStateOf(true) }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(trip.id, owner) {
        initial = withContext(Dispatchers.IO) { vault.stay(owner, trip.id) } ?:
            StayPlan(nights = (trip.days - 1).coerceAtLeast(1))
    }
    LaunchedEffect(trip.id, reload) {
        loading = true
        ledger = withContext(Dispatchers.IO) {
            runCatching {
                Ledger(container.budgetRepository.summary(trip.id), container.budgetRepository.expenses(trip.id))
            }.getOrNull()
        }
        loading = false
    }
    BackHandler(onBack = close)
    val first = initial
    if (first == null) {
        Box(Modifier.fillMaxSize().background(sea.mist), Alignment.Center) { CircularProgressIndicator(color = sea.blue) }
        return
    }
    if (trip.days < 2) { LaunchedEffect(Unit) { close() }; return }
    JournalTheme {
        key(owner, trip.id) {
            StayForm(trip, first, ledger, loading, initialTab, retry = { reload++ }, close) { draft ->
                withContext(Dispatchers.IO) {
                    check(owner.isNotBlank() && owner == container.authRepository.user?.id)
                    vault.saveStay(owner, trip.id, draft)
                }
            }
        }
    }
}

@Composable
private fun StayForm(
    trip: TripPlanDto, first: StayPlan, ledger: Ledger?, loading: Boolean, initialTab: Int, retry: () -> Unit,
    close: () -> Unit, save: suspend (StayPlan) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val city = trip.destCity.orEmpty()
    val nodes = remember(trip.content) { TripContentEditor.readNodes(trip.content) }
    val start = remember(trip.content) { trip.start() }
    val p = sea
    var tab by rememberSaveable { mutableIntStateOf(initialTab) }
    var day by rememberSaveable { mutableIntStateOf(first.day.coerceIn(1, trip.days - 1)) }
    var nights by rememberSaveable { mutableIntStateOf(first.nights.coerceIn(1, trip.days - day)) }
    var rooms by rememberSaveable { mutableIntStateOf(first.rooms.coerceIn(1, 99)) }
    var hotel by rememberSaveable { mutableStateOf(first.name) }
    var address by rememberSaveable { mutableStateOf(first.address) }
    var deadline by rememberSaveable { mutableStateOf(first.deadline) }
    var total by rememberSaveable { mutableStateOf(first.order?.let(::yuan).orEmpty()) }
    var target by rememberSaveable { mutableStateOf((first.target ?: trip.plannedBudget())?.let(::yuan).orEmpty()) }
    var other by rememberSaveable { mutableStateOf(first.other.takeIf { it > 0 }?.let(::yuan).orEmpty()) }
    var buffer by rememberSaveable { mutableStateOf(first.buffer.takeIf { it > 0 }?.let(::yuan).orEmpty()) }
    var link by rememberSaveable { mutableStateOf(first.expenseId) }
    var writing by remember { mutableStateOf(false) }
    var saveError by remember { mutableStateOf(false) }
    val snapshot = ledger?.totals
    val currencyOk = snapshot?.currency.isNullOrBlank() || snapshot?.currency == "CNY"
    val budget = snapshot?.totalBudgetCents?.takeIf { it > 0 }
    val draft = StayPlan(day, nights, rooms, hotel.trim(), address.trim(), deadline.trim(),
        parseYuan(total), link, parseYuan(other) ?: 0, parseYuan(buffer) ?: 0, parseYuan(target))
    val amountError = listOf(total, other, buffer, target).any { it.isNotBlank() && parseYuan(it) == null }
    val invalidInput = when {
        amountError -> "金额请填写数字，最多 8 位整数、2 位小数"
        hotel.isBlank() && listOf(address, deadline, total).any { it.isNotBlank() } -> "请在「订单」中补充住宿名称"
        deadline.isNotBlank() && !Regex("([01]?[0-9]|2[0-3]):[0-5][0-9]").matches(deadline.trim()) -> "最晚到店请按 22:00 的格式填写"
        else -> null
    }
    val error = invalidInput ?: if (saveError) "保存失败，请检查本机存储后重试" else null
    val entries = ledger?.entries.orEmpty()
    val options = entries.filter {
        if (total.isBlank()) isStayExpense(it.id, it.amountCents, it.currency, it.category)
        else draft.matches(it)
    }
    val linked = options.any { it.id == link && draft.matches(it) }
    val allowance = if (snapshot != null && currencyOk && !amountError)
        draft.allowance(budget ?: draft.target ?: 0L, snapshot.spentCents, entries) else null
    val lastDay = day + nights
    fun search(query: String) {
        if (!PlaceLookup(query, city, null, null, null).openMap(context))
            Toast.makeText(context, "暂时无法打开地图", Toast.LENGTH_SHORT).show()
    }
    val scroll = rememberScrollState()
    val scrolled by remember { derivedStateOf { scroll.value > 12 } }
    var chooseDay by rememberSaveable { mutableStateOf(false) }
    val dates = start?.let { it.plusDays(day - 1L).shortDay() + " — " + it.plusDays(lastDay - 1L).shortDay() }
    JournalPage("住宿计划", scrolled, { if (!writing) close() },
        action = { SeaCircle("sync", "刷新账本", dark = true) { if (!loading) retry() } },
        footer = {
            BackHandler(enabled = writing) { }
            if (error != null) Caption(error, Modifier.padding(18.dp, 6.dp), ink = Clay, size = 12)
            ActionRail {
                SeaButton("取消", Modifier.weight(1f), false, enabled = !writing, action = close)
                SeaButton(if (writing) "保存中…" else "保存住宿计划", Modifier.weight(1.7f),
                    symbol = "check", enabled = !writing && invalidInput == null) {
                    saveError = false
                    if (invalidInput == null) {
                        writing = true
                        scope.launch {
                            try {
                                save(draft)
                                close()
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (_: Exception) {
                                saveError = true
                            } finally {
                                writing = false
                            }
                        }
                    }
                }
            }
        }
    ) {
        val height = (maxHeight * .30f).coerceIn(183.dp, 252.dp)
        Column(Modifier.fillMaxSize().verticalScroll(scroll).wheelScroll(scroll)) {
            JournalCover(height, cityPhoto = city) {
                JournalKicker(cityImprint(city) + "   /   " + nights.toString().padStart(2, '0') +
                    if (nights == 1) " NIGHT" else " NIGHTS")
                SeaTitle("住在哪里", Modifier.padding(top = 7.dp, bottom = 4.dp), 31, Color.White)
                Caption((dates ?: "$city   /   ${trip.days} 天") + "   ·   ${trip.travelers.coerceAtLeast(1)} 人同行",
                    ink = Color.White, size = 14)
            }
            Column(Modifier.padding(horizontal = 17.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth().glass().padding(4.dp)) {
                    listOf("选址", "住宿预算", "订单").forEachIndexed { index, text ->
                        Box(Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                            .background(if (index == tab) p.deep else Color.Transparent)
                            .semantics { selected = index == tab }.clickable(role = Role.Tab) { tab = index }.heightIn(min = 42.dp), contentAlignment = Alignment.Center) {
                            Text(text, color = if (index == tab) Color.White else SeaMuted, fontSize = 14.sp)
                        }
                    }
                }
                if (!first.fits(trip.days)) Caption("行程天数有变，请重新确认入住和离店日。", ink = Clay)
                Row(Modifier.fillMaxWidth().heightIn(min = 40.dp)
                    .clickable(enabled = trip.days > 2) { chooseDay = !chooseDay },
                    verticalAlignment = Alignment.CenterVertically) {
                    SeaTitle("第 $day 天入住", Modifier.weight(1f), 21)
                    Caption(dates ?: "第 $lastDay 天离店", ink = p.deep)
                    if (trip.days > 2) LineIcon("next", p.deep, 16)
                }
                if (chooseDay && trip.days > 2) Row(Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (night in 1 until trip.days.coerceAtMost(366)) {
                        val active = night == day
                        Text("第 $night 晚", color = if (active) p.deep else SeaMuted, fontSize = 13.sp,
                            modifier = Modifier.clip(RoundedCornerShape(18.dp))
                                .background(if (active) Color.White else Color.Transparent)
                                .border(1.dp, p.deep.copy(if (active) .6f else .17f), RoundedCornerShape(18.dp))
                                .clickable { day = night; nights = minOf(nights, trip.days - day); chooseDay = false }
                                .padding(15.dp, 10.dp))
                    }
                }
                HorizontalDivider(color = SeaMuted.copy(.14f))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Counter(nights, "晚", trip.days - day, Modifier.weight(1f)) { nights = it }
                    Counter(rooms, "间", 99, Modifier.weight(1f)) { rooms = it }
                }
                when (tab) {
                    0 -> {
                        val anchors = remember(nodes, day) { stayAnchors(nodes, day) }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Caption("按行程找住处", Modifier.weight(1f))
                            Caption("高德地图  ↗", Modifier.clickable { search("$city 酒店") }, ink = p.deep, size = 12)
                        }
                        Column(Modifier.fillMaxWidth().glass().padding(horizontal = 16.dp)) {
                            anchors.ifEmpty { listOf(StayAnchor(city, "这两天缺少路线，先按目的地查找")) }
                                .forEachIndexed { index, anchor ->
                                    if (index > 0) HorizontalDivider(color = p.deep.copy(.14f))
                                    Row(Modifier.fillMaxWidth().clickable { search(anchor.place + " 附近酒店") }
                                        .padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Box(Modifier.size(36.dp).background(p.blue.copy(.12f), RoundedCornerShape(50)),
                                            Alignment.Center) {
                                            LineIcon(if (index == 0) "pin" else "compass", p.deep, 20)
                                        }
                                        Column(Modifier.weight(1f).padding(horizontal = 13.dp)) {
                                            SeaTitle(anchor.place + "附近", size = 19, lines = 2)
                                            Caption(anchor.reason, Modifier.padding(top = 4.dp), size = 12)
                                        }
                                        LineIcon("arrow", p.deep, 18)
                                    }
                                }
                        }
                    }
                    1 -> {
                        when {
                            loading -> Caption("正在读取账本…")
                            ledger == null -> SeaButton("账本未连接，点此重试", Modifier.fillMaxWidth(), false, action = retry)
                            !currencyOk -> Caption("账本币种为 ${snapshot?.currency}，暂不与人民币订单合算。", ink = Clay)
                            budget == null -> Entry("全程预算（元，仅本机试算）", target, money = true) { target = it }
                            else -> Caption("全程预算 ¥${yuan(budget)}    /    账本已花 ¥${yuan(ledger.totals.spentCents)}", ink = p.deep)
                        }
                        Entry("后续非住宿开销（元）", other, money = true) { other = it }
                        Entry("留作机动（元）", buffer, money = true) { buffer = it }
                        Caption("填写全员合计，已入账的开销无需再填。留空按 0 元预留。")
                    }
                    2 -> {
                        Entry("酒店或民宿名称", hotel) { hotel = it }
                        Entry("地址或地标", address) { address = it }
                        if (hotel.isNotBlank()) Row(Modifier.fillMaxWidth()
                            .clickable { search(hotel.trim() + " " + address.trim()) }.padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            LineIcon("compass", p.deep, 18)
                            Caption("在高德核对位置  ↗", Modifier.padding(start = 8.dp), p.deep)
                        }
                        Entry("最晚到店（选填，如 22:00）", deadline) { deadline = it }
                        Entry("订单总额（元，全房全晚）", total, money = true) { total = it; link = null }
                        draft.roomRate()?.let {
                            Caption("按订单折合 ¥${yuan(it)} / 间夜" + if (linked) " · 已关联账本支出" else " · 未自动记账", ink = p.deep)
                        }
                        if (options.isNotEmpty() && currencyOk) {
                            Caption(if (total.isBlank()) "住宿已记账？选择一笔支出填入金额并关联。"
                                else "若这笔住宿已记账，请勾选对应支出，避免重复扣减。")
                            options.forEach { entry ->
                                val checked = link == entry.id
                                Row(Modifier.fillMaxWidth().toggleable(checked, role = Role.Checkbox) { selected ->
                                    link = if (selected) entry.id else null
                                    if (selected) total = yuan(entry.amountCents)
                                }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(checked = checked, onCheckedChange = null, modifier = Modifier.padding(10.dp))
                                    Caption(entry.createdAt.orEmpty().take(10) + "  " + entry.note.orEmpty(),
                                        Modifier.weight(1f))
                                    Text("¥" + yuan(entry.amountCents), style = Numbers, fontSize = 15.sp, color = p.deep)
                                }
                            }
                        }
                        if (link != null && ledger != null && options.none { it.id == link })
                            Caption("之前的支出已变更，暂按未记账计算。", ink = Clay)
                        if (first.name.isNotBlank()) TextButton(onClick = {
                            hotel = ""; address = ""; deadline = ""; total = ""; link = null
                        }) { Text("清空本机订单信息", color = Clay) }
                    }
                }
                if (allowance != null) {
                    Row(Modifier.fillMaxWidth().glass().padding(16.dp, 12.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Caption(if (linked) "预算上限 · 已关联账本支出" else "住宿预算上限", size = 12)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("¥${yuan(allowance.roomLimit)}", color = p.deep, fontSize = 27.sp, style = Numbers)
                                Caption("  / 间夜", ink = p.deep)
                            }
                            val balance = allowance.margin ?: allowance.pool
                            Caption(when {
                                balance < 0 -> "超出预算 ¥${yuan(-balance)}"
                                allowance.margin != null -> "扣除住宿和预留后，余 ¥${yuan(balance)}"
                                else -> "住宿共可用 ¥${yuan(balance)}"
                            }, ink = if (balance < 0) Clay else SeaMuted, size = 12)
                        }
                        Postmark(city, Modifier.size(74.dp).rotate(-12f))
                    }
                } else if (tab == 0) {
                    Caption("想知道每晚能花多少？在「住宿预算」中填写其余开销。")
                }
                Caption(if (tab == 0) "预算上限仅供参考，房价与空房请在预订时核实。"
                    else "仅保存在此设备，不会下单或更改云端账本。", size = 12)
                Spacer(Modifier.height(8.dp))
            }
        }

    }
}

@Composable
private fun Counter(count: Int, unit: String, max: Int, modifier: Modifier, change: (Int) -> Unit) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween) {
        TextButton({ change(count - 1) }, Modifier.width(44.dp).semantics { contentDescription = "减少一$unit" }, enabled = count > 1, contentPadding = PaddingValues(0.dp)) {
            Box(Modifier.size(31.dp).background(Color.White.copy(.75f), RoundedCornerShape(50)), Alignment.Center) {
                Text("−", color = if (count > 1) sea.deep else SeaMuted.copy(.45f), fontSize = 20.sp)
            }
        }
        Text("$count $unit", color = SeaInk, style = Numbers, fontSize = 14.sp)
        TextButton({ change(count + 1) }, Modifier.width(44.dp).semantics { contentDescription = "增加一$unit" }, enabled = count < max, contentPadding = PaddingValues(0.dp)) {
            Box(Modifier.size(31.dp).background(Color.White.copy(.75f), RoundedCornerShape(50)), Alignment.Center) {
                Text("+", color = if (count < max) sea.deep else SeaMuted.copy(.45f), fontSize = 20.sp)
            }
        }
    }
}

@Composable
private fun Entry(label: String, value: String, money: Boolean = false, update: (String) -> Unit) {
    val p = sea
    TextField(value, { if (it.length <= 160) update(it) }, Modifier.fillMaxWidth(),
        label = { Text(label, fontSize = 13.sp) }, singleLine = true,
        shape = RoundedCornerShape(14.dp),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = Color.White, unfocusedContainerColor = Color.White.copy(.74f),
            focusedLabelColor = p.deep, unfocusedLabelColor = SeaMuted, cursorColor = p.deep,
            focusedTextColor = SeaInk, unfocusedTextColor = SeaInk, focusedIndicatorColor = p.blue,
            unfocusedIndicatorColor = Color.Transparent),
        keyboardOptions = KeyboardOptions(keyboardType = if (money) KeyboardType.Decimal else KeyboardType.Text))
}
