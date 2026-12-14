package com.omniroute.app.feature.budget



import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.*
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import com.omniroute.app.core.ui.theme.editionRim
import androidx.compose.foundation.shape.CircleShape
import com.omniroute.app.core.ui.theme.EditionSurface
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.omniroute.app.AppContainer
import com.omniroute.app.R
import com.omniroute.app.core.ocr.ReceiptCache
import com.omniroute.app.core.planning.*
import com.omniroute.app.core.ui.components.*
import androidx.compose.runtime.derivedStateOf
import com.omniroute.app.core.ui.theme.LocalAppPalette
import com.omniroute.app.core.ui.wheelScroll
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.roundToLong

private val EXPENSE_CATEGORIES = listOf("餐饮", "住宿", "交通", "门票", "购物", "其他")
private val SUPPORTED_CURRENCIES = listOf("CNY", "USD", "EUR", "JPY", "HKD", "THB")

/** 预算管家：设置预算、逐笔记账、超支预警与分类复盘。 */
@Composable
fun BudgetScreen(
    container: AppContainer,
    tripId: String,
    onBack: () -> Unit,
) {
    JournalTheme { BudgetContent(container, tripId, onBack) }
}

@Composable
private fun BudgetContent(container: AppContainer, tripId: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val viewModel: BudgetViewModel = viewModel(
        factory = BudgetViewModel.factory(container, tripId, context),
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val palette = LocalAppPalette.current
    var stayTab by rememberSaveable(tripId) { mutableStateOf<Int?>(null) }
    val journey = state.trip
    if (stayTab != null && journey != null) {
        com.omniroute.app.feature.trip.StayPlanner(container, journey, initialTab = stayTab ?: 0) {
            stayTab = null
            viewModel.reloadReserve()
            viewModel.refresh()
        }
        return
    }

    LaunchedEffect(state.notice) {
        if (state.notice != null) {
            delay(3_000)
            viewModel.clearNotice()
        }
    }

    val receiptPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri -> if (uri != null) viewModel.submitReceipt(uri) }

    // 相机会把照片写进 FileProvider 暴露的 cache 目录，回调用同一个 uri 读取识别。
    // 用 rememberSaveable 存字符串：拍照期间 Activity 可能被系统回收重建。
    var pendingCaptureUri by rememberSaveable { mutableStateOf<String?>(null) }
    var showReceiptSource by rememberSaveable { mutableStateOf(false) }
    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
    ) { success ->
        val uri = pendingCaptureUri?.let { Uri.parse(it) }
        pendingCaptureUri = null
        when {
            success && uri != null -> viewModel.submitReceipt(uri)
            // 取消拍照：相机可能留下 0 字节文件，交给 ViewModel 清掉。
            uri != null -> viewModel.discardReceipt(uri)
        }
    }

    val launchCamera = {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            ReceiptCache.newFile(context),
        )
        pendingCaptureUri = uri.toString()
        try {
            takePictureLauncher.launch(uri)
        } catch (_: android.content.ActivityNotFoundException) {
            pendingCaptureUri = null
            viewModel.discardReceipt(uri)
            showReceiptSource = true
            android.widget.Toast.makeText(context, "没有可用的相机，请从相册选择", android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    TravelLedger(state, viewModel, onBack, openStay = { stayTab = it }, receipt = { showReceiptSource = true })
    if (state.editingReserve) ReserveDialog(state, viewModel)

    if (showReceiptSource) {
        AlertDialog(
            onDismissRequest = { showReceiptSource = false },
            title = {
                Text(
                    text = stringResource(R.string.budget_receipt_source_title),
                    fontSize = 16.sp,
                )
            },
            text = {
                Column {
                    TextButton(
                        onClick = {
                            showReceiptSource = false
                            launchCamera()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = stringResource(R.string.budget_receipt_camera),
                            color = palette.ink,
                            fontSize = 14.sp,
                        )
                    }
                    TextButton(
                        onClick = {
                            showReceiptSource = false
                            receiptPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = stringResource(R.string.budget_receipt_gallery),
                            color = palette.ink,
                            fontSize = 14.sp,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showReceiptSource = false }) {
                    Text(text = stringResource(R.string.common_cancel))
                }
            },
        )
    }

    if (state.recognizing) {
        RecognitionDialog()
    }

    if (state.showAddExpense) {
        ExpenseDialog(
            initialCategory = state.entryCategory,
            currency = state.currency,
            submitting = state.submitting,
            error = state.actionError,
            onDismiss = viewModel::dismissAddExpense,
            onConfirm = viewModel::submitExpense,
        )
    }

    if (state.showSetBudget) {
        BudgetDialog(
            initialCurrency = state.currency,
            initialCents = state.totalBudgetCents.takeIf { it > 0 }
                ?: if (state.currency == "CNY") state.stay?.target?.takeIf { it > 0 } ?: journey?.plannedBudget() else null,
            estimate = state.estimateYuan,
            estimating = state.estimating,
            destination = state.destination,
            days = state.days,
            submitting = state.submitting,
            error = state.actionError,
            onDismiss = viewModel::dismissSetBudget,
            onConfirm = viewModel::submitBudget,
        )
    }
}

@Composable
private fun CategoryGlyph(index: Int) {
    val palette = LocalAppPalette.current
    Canvas(Modifier.size(45.dp).background(palette.fieldBg, RoundedCornerShape(9.dp)).padding(10.dp)) {
        val u = size.minDimension / 24f
        val stroke = Stroke(1.5f * u)
        fun line(x: Int, y: Int, xx: Int, yy: Int) =
            drawLine(palette.ink, Offset(x*u, y*u), Offset(xx*u, yy*u), stroke.width, StrokeCap.Round)
        when (index) {
            0 -> { for (x in listOf(4, 7, 10)) line(x, 3, x, 10)
                line(4, 10, 10, 10); line(7, 10, 7, 22); line(18, 3, 18, 22); line(15, 13, 18, 13); line(15, 13, 18, 3) }
            2 -> { drawRoundRect(palette.ink, Offset(4*u, 3*u), Size(16*u, 15*u), CornerRadius(3*u), style = stroke)
                line(5, 11, 19, 11); line(8, 18, 5, 22); line(16, 18, 19, 22); line(8, 15, 9, 15); line(15, 15, 16, 15) }
            1 -> { line(3, 5, 3, 21); line(3, 16, 21, 16); line(21, 12, 21, 21); line(4, 12, 21, 12)
                drawCircle(palette.ink, 2*u, Offset(8*u, 9*u), style = stroke); line(13, 10, 20, 10) }
            else -> { drawRoundRect(palette.ink, Offset(2*u, 6*u), Size(20*u, 13*u), CornerRadius(2*u), style = stroke)
                line(15, 7, 15, 9); line(15, 12, 15, 13); line(15, 16, 15, 18); line(5, 12, 10, 12) }
        }
    }
}

@Composable
private fun TravelLedger(state: BudgetUiState, vm: BudgetViewModel, back: () -> Unit,
                         openStay: (Int) -> Unit, receipt: () -> Unit) {
    val p = sea
    val list = rememberLazyListState()
    val shaded by remember { derivedStateOf { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > 12 } }
    val enabled = !state.recognizing && !state.submitting && !state.loading && state.reserveReady && state.error == null
    val cny = state.currency == "CNY"
    val stay = state.stay.takeIf { cny }
    val linked = state.expenses.firstOrNull {
        stay != null && it.id == stay.expenseId && stay.matches(it.id, it.amountCents, it.currency, it.category)
    }
    val allocation = (stay ?: StayPlan()).allocate(state.totalBudgetCents, state.spentCents, linked != null)
    val trip = state.trip
    var categories by rememberSaveable { mutableStateOf(false) }
    JournalPage("旅行账本", shaded, back,
        action = { SeaCircle("edit", "设置预算", dark = true) { if (enabled) vm.openSetBudget() } },
        footer = {
            state.notice?.let { Caption(it, Modifier.padding(20.dp, 5.dp), ink = p.deep) }
            ActionRail {
                SeaButton("拍小票", Modifier.weight(1f), false, "scan", enabled, receipt)
                SeaButton("记一笔", Modifier.weight(1.9f), symbol = "plus", enabled = enabled,
                    action = vm::openAddExpense)
            }
        }
    ) {
        val coverHeight = (maxHeight * .37f).coerceIn(206.dp, 294.dp)
        val body = Modifier.padding(horizontal = 20.dp)
        val compact = maxWidth < 360.dp || androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.2f
        LazyColumn(Modifier.fillMaxSize().wheelScroll(list), state = list,
            contentPadding = PaddingValues(bottom = 25.dp)) {
            item(key = "cover") {
                JournalCover(coverHeight, framing = -.32f) { LedgerHero(state) }
            }
            if (state.error != null) {
                item {
                    Column(body.fillMaxWidth().glass().padding(15.dp)) {
                        Text(state.error, color = SeaInk)
                        TextButton(onClick = vm::refresh) { Text("重新加载账本") }
                    }
                }
            } else if (state.loading || !state.reserveReady) {
                item { Box(Modifier.fillMaxWidth().padding(36.dp), Alignment.Center) { CircularProgressIndicator(color = p.blue) } }
            } else {
                item(key = "allocation") {
                    Column(body) {
                        if (state.hasBudget) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                SeaTitle(if (cny) "余下的钱，怎么分？" else "账面收支", Modifier.weight(1f), 21, lines = 2)
                                Text(if (cny) "调整预留" else "调整预算",
                                    Modifier.clickable(enabled) { if (cny) vm.editReserve(true) else vm.openSetBudget() }
                                        .padding(vertical = 12.dp),
                                    fontSize = 13.sp, color = p.deep, fontWeight = FontWeight.SemiBold)
                            }
                            AllocationChart(state, allocation, linked != null)
                        } else {
                            SeaTitle("为这趟旅行定个预算", size = 22)
                            Caption("已入账的支出会自动计入。", Modifier.padding(vertical = 10.dp))
                            SeaButton("设置预算", Modifier.fillMaxWidth(), enabled = enabled, action = vm::openSetBudget)
                        }
                        if (state.hasBudget && state.level in listOf("warning", "over")) {
                            Spacer(Modifier.height(12.dp))
                            AdviceCard(state.level)
                        }
                        if (trip != null && trip.days > 1 && linked == null) {
                            Row(Modifier.fillMaxWidth().padding(top = 12.dp).glass().clickable { openStay(0) }
                                .padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                LineIcon("stay", p.deep)
                                Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                                    Text(stay?.name?.ifBlank { "住宿计划" } ?: "住宿计划", color = SeaInk,
                                        fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                    Caption(when {
                                        !cny -> "住宿计划暂以人民币单独试算"
                                        stay?.order == null -> "选住处、算每晚额度或补充订单"
                                        else -> "住宿已预留 · 已记账请关联支出"
                                    }, size = 12)
                                }
                                LineIcon("next", p.deep, 16)
                            }
                        }
                    }
                }
                item(key = "detail") {
                    Row(body.padding(top = 22.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        SeaTitle("支出明细", Modifier.weight(1f), 22)
                        Caption("共 ${state.expenses.size} 笔")
                    }
                }
                if (state.expenses.isEmpty()) item {
                    Caption("还没有支出，可拍小票或手动记一笔。", body.padding(vertical = 12.dp))
                }
                items(state.expenses) { expense ->
                    val matched = expense == linked
                    Column(body.padding(bottom = 10.dp)) {
                        Row(Modifier.fillMaxWidth().glass()
                            .then(if (matched && trip != null && trip.days > 1) Modifier.clickable { openStay(2) } else Modifier)
                            .padding(horizontal = 14.dp, vertical = 15.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                            val index = EXPENSE_CATEGORIES.indexOf(expense.category)
                            if (index in 0..3) CategoryGlyph(index)
                            else LineIcon("wallet", p.deep, 22)
                            Column(Modifier.weight(1f)) {
                                SeaTitle(expense.note.ifBlank { expense.category.ifBlank { "其他支出" } }, size = 17, lines = 2)
                                val detail = if (matched && stay != null) {
                                    if (compact) "已关联住宿 ›" else "已关联订单 · ${stay.rooms} 间 × ${stay.nights} 晚  ›"
                                } else {
                                    listOf(expense.category, expense.createdAt.take(10))
                                        .filter { it.isNotBlank() }.joinToString(" · ")
                                }
                                Caption(detail, Modifier.padding(top = 4.dp), size = 12)
                            }
                            Text(moneyText(expense.amountCents, expense.currency.ifBlank { state.currency }),
                                color = SeaInk, fontSize = 15.sp, style = Numbers)
                        }
                        if (matched) Row(Modifier.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            LineIcon("check", p.deep, 16)
                            Caption("  这笔住宿已入账，预留时不再扣除。", size = 12)
                        }
                    }
                }
                item(key = "categories") {
                    Column(body) {
                        if (state.categories.isNotEmpty()) {
                            Row(Modifier.fillMaxWidth().clickable { categories = !categories }.padding(vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                SeaTitle("分类占比", Modifier.weight(1f), 19)
                                Caption(if (categories) "收起" else "展开", ink = p.deep)
                            }
                            if (categories) CategoryCard(state)
                        }
                        Spacer(Modifier.height(12.dp))
                        Caption("分类快记", size = 14)
                        Row(Modifier.fillMaxWidth().padding(top = 9.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            EXPENSE_CATEGORIES.take(4).forEach { label ->
                                JournalChoice(label, false, Modifier.weight(1f)) { if (enabled) vm.openCategorizedExpense(label) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LedgerHero(state: BudgetUiState) {
    val trip = state.trip
    val date = trip?.start()
    val location = trip?.destCity?.ifBlank { null } ?: "我的行程"
    val range = when {
        date != null -> date.shortDay() + " — " + date.plusDays(trip.days.coerceAtLeast(1) - 1L).shortDay()
        state.days > 0 -> "${state.days} 天"
        else -> "TRAVEL LEDGER"
    }
    JournalKicker("$location   /   $range")
    Spacer(Modifier.height(11.dp))
    if (state.loading || state.error != null) {
        SeaTitle(if (state.loading) "正在读取账本" else "暂时无法更新", size = 25, ink = Color.White)
        return
    }
    val ratio = if (state.totalBudgetCents > 0) state.spentCents.toFloat() / state.totalBudgetCents else 0f
    val fill by androidx.compose.animation.core.animateFloatAsState(ratio.coerceIn(0f, 1f), label = "已用预算")
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Caption("已支出", ink = Color.White, size = 15)
            val money = moneyText(state.spentCents, state.currency)
            Text(money, color = Color.White, style = Numbers, fontSize = when {
                money.length > 12 -> 22.sp
                money.length > 9 -> 29.sp
                else -> 41.sp
            }, letterSpacing = (-.6).sp)
        }
        if (state.hasBudget) Box(Modifier.size(78.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.matchParentSize().padding(4.dp)) {
                val stroke = Stroke(5.dp.toPx(), cap = StrokeCap.Round)
                drawArc(Color.White.copy(.36f), -90f, 360f, false, style = stroke)
                drawArc(if (ratio > 1f) Color(0xFFFFAB8F) else Color(0xFFFFE5AC), -90f, 360f * fill, false, style = stroke)
            }
            Text(if (ratio >= 10f) "999%+" else "${(ratio * 100).roundToInt()}%", color = Color.White,
                fontSize = 17.sp, style = Numbers)
        }
    }
    Spacer(Modifier.height(16.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        if (state.hasBudget) {
            Caption("总预算 " + compactMoney(state.totalBudgetCents, state.currency), Modifier.weight(1f, fill = false), Color.White)
            val balance = state.totalBudgetCents - state.spentCents
            Caption((if (balance < 0) "已超支 " else "账面余额 ") + compactMoney(kotlin.math.abs(balance), state.currency),
                Modifier.weight(1f, fill = false), Color.White)
        } else Caption("尚未设定全程预算", ink = Color.White)
    }
}

private fun compactMoney(amount: Long, currency: String) = moneyText(amount, currency).removeSuffix(".00")

private data class Share(val label: String, val cost: Long, val tint: Color)

@Composable
private fun AllocationChart(state: BudgetUiState, plan: Allocation, linked: Boolean) {
    val p = sea
    val rows = buildList {
        val category = state.categories.singleOrNull()?.name?.takeIf { it.isNotBlank() }
        add(Share(if (category != null) "已记账 · $category" else "已记账", plan.spent, p.blue))
        if (plan.outstanding > 0) add(Share("待付或未入账住宿", plan.outstanding, Color(0xFF8076B1)))
        if (state.currency == "CNY") {
            add(Share("后续餐饮、交通等", plan.other, androidx.compose.ui.graphics.lerp(p.blue, Color.White, .44f)))
            add(Share("机动金", plan.buffer, Color(0xFFD9A56E)))
        }
    }
    val pieces = rows + Share("剩余", plan.remaining, p.deep.copy(.13f))
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp).height(10.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        pieces.filter { it.cost > 0 }.forEach {
            Spacer(Modifier.weight(it.cost.toFloat()).fillMaxHeight().background(it.tint, CircleShape))
        }
    }
    rows.forEach { line ->
        Row(Modifier.fillMaxWidth().heightIn(min = 36.dp), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.size(8.dp).background(line.tint, CircleShape))
            Text(line.label, Modifier.weight(1f).padding(horizontal = 9.dp), color = SeaInk, fontSize = 14.sp)
            Text(compactMoney(line.cost, state.currency), color = SeaInk, fontSize = 15.sp, style = Numbers)
        }
    }
    Tear(Modifier.padding(vertical = 11.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        val label = when {
            plan.remaining < 0 -> "超出预算"
            state.currency != "CNY" -> "账面余额"
            state.days > 1 && !linked && state.stay?.order == null -> "预留后余额（住宿待核对）"
            else -> "预留后可自由支配"
        }
        Text(label, Modifier.weight(1f), color = SeaInk, fontSize = 14.sp)
        Text(moneyText(kotlin.math.abs(plan.remaining), state.currency), style = Numbers,
            fontSize = 23.sp, color = if (plan.remaining < 0) Clay else p.deep)
    }
}


@Composable
private fun ReserveDialog(state: BudgetUiState, vm: BudgetViewModel) {
    var other by rememberSaveable { mutableStateOf(state.stay?.other?.takeIf { it > 0 }?.let(::yuan).orEmpty()) }
    var buffer by rememberSaveable { mutableStateOf(state.stay?.buffer?.takeIf { it > 0 }?.let(::yuan).orEmpty()) }
    val dismiss = { vm.editReserve(false) }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { SeaTitle("调整预留", size = 22) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Caption("只填接下来要花的钱。住宿订单和已记账支出会单独计算，预留保存在本机。")
                OutlinedTextField(
                    value = other, onValueChange = { other = it }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    label = { Text("后续餐饮、交通等（元）") }, enabled = !state.submitting,
                )
                OutlinedTextField(
                    value = buffer, onValueChange = { buffer = it }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    label = { Text("机动金（元）") }, enabled = !state.submitting,
                )
                state.actionError?.let { Text(it, color = Clay, fontSize = 13.sp) }
            }
        },
        dismissButton = { TextButton(onClick = dismiss, enabled = !state.submitting) { Text("取消") } },
        confirmButton = {
            TextButton(onClick = { vm.saveReserve(other, buffer) }, enabled = !state.submitting) { Text("保存") }
        },
    )
}

@Composable
private fun RecognitionDialog() {
    val palette = LocalAppPalette.current
    Dialog(onDismissRequest = {}) {
        Surface(shape = RoundedCornerShape(16.dp), color = palette.surface) {
            Row(
                modifier = Modifier.padding(horizontal = 22.dp, vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(
                    color = palette.brand,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = stringResource(R.string.budget_ocr_running),
                    fontSize = 13.sp,
                    color = palette.ink,
                )
            }
        }
    }
}

@Composable
private fun CategoryCard(state: BudgetUiState) {
    val palette = LocalAppPalette.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = EditionSurface,
        modifier = Modifier.editionRim(RoundedCornerShape(16.dp)).fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = stringResource(R.string.budget_category_title),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = palette.ink,
            )
            Spacer(modifier = Modifier.height(10.dp))
            val colors = listOf(sea.deep, sea.blue, Clay, Color(0xFF8076B1))
            val segments = state.categories.filter { it.cents > 0 }
            if (segments.isNotEmpty()) {
                Row(
                    Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(50)),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    segments.forEachIndexed { index, category ->
                        Box(Modifier.weight(category.cents.toFloat()).fillMaxHeight().background(colors[index % colors.size]))
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
            state.categories.forEach { category ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = category.name,
                        fontSize = 12.sp,
                        color = palette.ink,
                        modifier = Modifier.width(52.dp),
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(6.dp)
                            .clip(RoundedCornerShape(50))
                            .background(palette.fieldBg),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth((category.pct / 100.0).coerceIn(0.0, 1.0).toFloat())
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(50))
                                .background(palette.brand),
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = moneyText(category.cents, state.currency),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.ink,
                    )
                }
            }
        }
    }
}

@Composable
private fun AdviceCard(level: String) {
    val palette = LocalAppPalette.current
    val (background, foreground, textRes) = when (level) {
        "over" -> Triple(palette.errorBg, palette.errorFg, R.string.budget_advice_over)
        "warning" -> Triple(palette.warningBg, palette.warningFg, R.string.budget_advice_warning)
        else -> Triple(palette.brandTint, palette.brand, R.string.budget_advice_safe)
    }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = background,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Filled.Warning,
                contentDescription = null,
                tint = foreground,
                modifier = Modifier.size(15.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(textRes),
                fontSize = 12.sp,
                color = foreground,
            )
        }
    }
}

@Composable
private fun ExpenseDialog(
    initialCategory: String?,
    currency: String,
    submitting: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onConfirm: (String, String, String) -> Unit,
) {
    var amount by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf(initialCategory ?: EXPENSE_CATEGORIES.first()) }
    AlertDialog(
        onDismissRequest = { if (!submitting) onDismiss() },
        title = { Text(text = stringResource(R.string.budget_add_title), fontSize = 16.sp) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                val requester = remember { FocusRequester() }
                val keyboard = LocalSoftwareKeyboardController.current
                LaunchedEffect(initialCategory) { if (initialCategory != null) { requester.requestFocus(); keyboard?.show() } }
                OutlinedTextField(
                    modifier = Modifier.focusRequester(requester),
                    value = amount,
                    onValueChange = { amount = it },
                    singleLine = true,
                    enabled = !submitting,
                    label = { Text(text = stringResource(R.string.budget_amount_label, currency)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                Spacer(modifier = Modifier.height(10.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(EXPENSE_CATEGORIES) { item ->
                        SelectChip(
                            text = item,
                            selected = item == category,
                            enabled = !submitting,
                            onClick = { category = item },
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(40) },
                    singleLine = true,
                    enabled = !submitting,
                    label = { Text(text = stringResource(R.string.budget_note_label)) },
                )
                if (error != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = error,
                        fontSize = 12.sp,
                        color = LocalAppPalette.current.errorFg,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !submitting,
                onClick = { onConfirm(category, amount, note) },
            ) {
                Text(
                    text = stringResource(
                        if (submitting) R.string.budget_submitting else R.string.budget_add_confirm,
                    ),
                    color = LocalAppPalette.current.brand,
                )
            }
        },
        dismissButton = {
            TextButton(enabled = !submitting, onClick = onDismiss) {
                Text(text = stringResource(R.string.common_cancel))
            }
        },
    )
}

@Composable
private fun BudgetDialog(
    initialCents: Long?,
    initialCurrency: String,
    estimate: Double?,
    estimating: Boolean,
    destination: String,
    days: Int,
    submitting: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit,
) {
    val palette = LocalAppPalette.current
    val placeLabel = destination.ifBlank { stringResource(R.string.budget_predict_unknown_city) }
    var editedAmount by rememberSaveable { mutableStateOf<String?>(null) }
    val amount = editedAmount ?: initialCents?.let(::yuan).orEmpty()
    var currency by rememberSaveable { mutableStateOf(initialCurrency) }
    AlertDialog(
        onDismissRequest = { if (!submitting) onDismiss() },
        title = { Text(text = stringResource(R.string.budget_set_title), fontSize = 16.sp) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = amount,
                    onValueChange = { editedAmount = it },
                    singleLine = true,
                    enabled = !submitting,
                    label = { Text(text = stringResource(R.string.budget_total_amount_label)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                Spacer(modifier = Modifier.height(10.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(SUPPORTED_CURRENCIES) { item ->
                        SelectChip(
                            text = item,
                            selected = item == currency,
                            enabled = !submitting,
                            onClick = { currency = item },
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                when {
                    estimating -> {
                        Text(
                            text = stringResource(R.string.budget_predict_loading),
                            fontSize = 11.5.sp,
                            color = palette.muted,
                        )
                    }

                    estimate != null && estimate.isFinite() && estimate > 0 && currency == "CNY" -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = stringResource(
                                    R.string.budget_predict_hint,
                                    placeLabel,
                                    days,
                                    moneyText((estimate * 100).roundToLong(), currency),
                                ),
                                fontSize = 11.5.sp,
                                color = palette.muted,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                enabled = !submitting,
                                onClick = { editedAmount = String.format(Locale.CHINA, "%.0f", estimate) },
                            ) {
                                Text(
                                    text = stringResource(R.string.budget_predict_fill),
                                    fontSize = 12.sp,
                                    color = palette.brand,
                                )
                            }
                        }
                    }
                }
                if (error != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = error,
                        fontSize = 12.sp,
                        color = LocalAppPalette.current.errorFg,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !submitting,
                onClick = { onConfirm(amount, currency) },
            ) {
                Text(
                    text = stringResource(
                        if (submitting) R.string.budget_submitting else R.string.budget_set_confirm,
                    ),
                    color = LocalAppPalette.current.brand,
                )
            }
        },
        dismissButton = {
            TextButton(enabled = !submitting, onClick = onDismiss) {
                Text(text = stringResource(R.string.common_cancel))
            }
        },
    )
}

@Composable
private fun SelectChip(
    text: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val palette = LocalAppPalette.current
    Surface(
        shape = RoundedCornerShape(50),
        color = if (selected) palette.brand else palette.fieldBg,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick),
    ) {
        Text(
            text = text,
            fontSize = 11.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) palette.onBrand else palette.muted,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
        )
    }
}

private fun moneyText(cents: Long, currency: String): String {
    val symbol = when (currency.uppercase(Locale.US)) {
        "CNY" -> "¥"
        "USD" -> "$"
        "EUR" -> "€"
        "JPY" -> "¥"
        "GBP" -> "£"
        "HKD" -> "HK$"
        "TWD" -> "NT$"
        "KRW" -> "₩"
        "THB" -> "฿"
        "SGD" -> "S$"
        else -> "${currency.uppercase(Locale.US)} "
    }
    return symbol + String.format(Locale.CHINA, "%,.2f", cents / 100.0)
}
