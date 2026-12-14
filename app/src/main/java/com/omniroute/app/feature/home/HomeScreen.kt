package com.omniroute.app.feature.home

import android.animation.ValueAnimator
import android.view.HapticFeedbackConstants
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.*
import androidx.lifecycle.*
import androidx.lifecycle.compose.*
import com.omniroute.app.R
import com.omniroute.app.core.planning.*
import com.omniroute.app.core.ui.SystemBarIcons
import com.omniroute.app.core.ui.components.*
import com.omniroute.app.core.ui.theme.*
import com.omniroute.app.feature.auth.stepBy
import com.omniroute.app.ui.launchIsland
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomeScreen(
    viewModel: HomeViewModel,
    onPreview: (JourneySeason) -> Unit,
    onStartPlanning: () -> Unit,
    onQuickPlan: (String, Int) -> Unit,
    onSeasonChange: (JourneySeason) -> Unit,
    onOpenSeason: () -> Unit,
    onOpenTrip: (String) -> Unit,
    onFocusTrip: (String, String) -> Unit,
    onSeeAll: () -> Unit,
    onBudget: (String) -> Unit,
    onPacking: (String) -> Unit,
    onOpenRoom: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenProfile: () -> Unit,
    onLoggedOut: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val preference = LocalJourneySeason.current
    var season by rememberSaveable(preference) { mutableStateOf(preference) }
    androidx.compose.runtime.SideEffect { onPreview(season) }
    var playing by rememberSaveable { mutableStateOf(true) }
    val scroll = rememberScrollState()
    val active = state.current
    var accountOpen by rememberSaveable { mutableStateOf(false) }
    val tripsError = state.tripsError

    val lifecycle by
        androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val moving = lifecycle == Lifecycle.State.RESUMED && ValueAnimator.areAnimatorsEnabled()
    val keyboard = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    LaunchedEffect(
        season,
        playing,
        moving,
        keyboard,
        accountOpen,
        scroll.isScrollInProgress,
        active,
    ) {
        if (
            playing &&
                moving &&
                !keyboard &&
                !accountOpen &&
                !scroll.isScrollInProgress &&
                active == null
        ) {
            delay(8000)
            season = season.stepBy(1)
        }
    }
    fun choose(choice: JourneySeason) {
        playing = false
        season = choice
        onSeasonChange(choice)
    }
    fun enter(action: () -> Unit) {
        onSeasonChange(season)
        action()
    }

    LifecycleResumeEffect(viewModel) {
        viewModel.loadTrips()
        onPauseOrDispose {}
    }
    LaunchedEffect(viewModel) { viewModel.events.collect { onLoggedOut() } }

    val p = season.sea
    val density = LocalDensity.current
    val shade = (scroll.value / with(density) { 116.dp.toPx() }).coerceIn(0f, 1f)
    val context = LocalContext.current
    SystemBarIcons(false, active != null)
    CompositionLocalProvider(LocalJourneySeason provides season) {
        BoxWithConstraints(
            Modifier.fillMaxSize().background(if (active != null) p.mist else season.world.shadow)
        ) {
            val tall = maxHeight
            val screenWidth = maxWidth
            val short = active != null && tall < 795.dp
            val cover = if (active == null) tall else (tall * .64f).coerceIn(408.dp, 665.dp)
            Crossfade(season, animationSpec = tween(550), label = "季节画幅") { frame ->
                Box(
                    Modifier.fillMaxWidth().height(cover).graphicsLayer {
                        translationY = -scroll.value * .4f
                    }
                ) {
                    Image(
                        painterResource(frame.world.illustration),
                        null,
                        Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                        alignment = Alignment.TopCenter,
                    )
                    Spacer(
                        Modifier.fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0f to Color(0x29042038),
                                    .31f to Color.Transparent,
                                    .53f to
                                        if (active == null) Color(0x65032029)
                                        else Color(0x17062E42),
                                    1f to
                                        if (active == null) frame.world.shadow
                                        else Color(0x550B313F),
                                )
                            )
                    )
                    if (active != null) {
                        if (frame == JourneySeason.Summer)
                            Spacer(
                                Modifier.fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            0f to Color(0x486ACCF5),
                                            .24f to Color(0x1FA4E4F9),
                                            .51f to Color.Transparent,
                                        )
                                    )
                            )
                        Spacer(
                            Modifier.fillMaxSize().drawWithCache {
                                val scrim =
                                    Brush.radialGradient(
                                        listOf(Color(0x75082430), Color.Transparent),
                                        androidx.compose.ui.geometry.Offset(
                                            size.width * .24f,
                                            size.height * .56f,
                                        ),
                                        size.width * .65f,
                                    )
                                onDrawBehind { drawRect(scrim) }
                            }
                        )
                        Spacer(
                            Modifier.align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .height(147.dp)
                                .background(
                                    Brush.verticalGradient(listOf(Color.Transparent, p.mist))
                                )
                        )
                    }
                }
            }
            PullToRefreshBox(
                state.refreshing,
                viewModel::refresh,
                Modifier.fillMaxSize().imePadding(),
                contentAlignment = Alignment.TopCenter,
            ) {
                Column(
                    Modifier.widthIn(max = 620.dp)
                        .fillMaxSize()
                        .verticalScroll(scroll)
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 111.dp)
                ) {
                    Spacer(
                        Modifier.height(
                            if (active == null) (tall * .365f).coerceAtLeast(198.dp)
                            else if (short) (tall * .159f).coerceAtLeast(96.dp) else cover * .335f
                        )
                    )
                    Box(
                        Modifier.fillMaxWidth().launchIsland(820).pointerInput(season) {
                            var dx = 0f
                            detectHorizontalDragGestures(
                                onDragStart = { dx = 0f },
                                onDragEnd = {
                                    if (kotlin.math.abs(dx) > 46.dp.toPx())
                                        choose(season.stepBy(if (dx < 0) 1 else -1))
                                },
                            ) { c, d ->
                                c.consume()
                                dx += d
                            }
                        }
                    ) {
                        Column(
                            Modifier.fillMaxWidth()
                                .padding(horizontal = 7.dp, vertical = if (short) 2.dp else 8.dp)
                        ) {
                            Text(
                                "0" + (season.ordinal + 1) + "   /   " + season.name.uppercase(),
                                color = Color.White,
                                letterSpacing = 2.sp,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier =
                                    Modifier.clickable { choose(season.stepBy(1)) }
                                        .padding(vertical = 6.dp),
                            )
                            if (active != null) {
                                val trip = active.trip
                                val dates =
                                    trip.start()?.let {
                                        it.shortDay() +
                                            " — " +
                                            it.plusDays((trip.days - 1).coerceAtLeast(0).toLong())
                                                .shortDay()
                                    }
                                val city = trip.destCity.orEmpty()
                                SeaTitle(
                                    trip.title?.takeUnless {
                                        it.isBlank() || it == city + " " + trip.days + " 日行程"
                                    }
                                        ?: when {
                                            city.removeSuffix("市") == "青岛" -> "青岛，沿海而行"
                                            city.isNotBlank() -> city + "，一路漫游"
                                            else -> "今天的旅程"
                                        },
                                    Modifier.clickable { onOpenTrip(trip.id) },
                                    if (screenWidth >= 384.dp && !short) 36 else 29,
                                    Color.White,
                                )
                                Spacer(Modifier.height(if (short) 3.dp else 7.dp))
                                Text(
                                    listOfNotNull(
                                            dates,
                                            "第 " + active.day + " 天",
                                            trip.travelers
                                                .takeIf { it > 0 }
                                                ?.let { it.toString() + " 人同行" },
                                        )
                                        .joinToString("   |   "),
                                    fontSize = if (short) 13.sp else 15.sp,
                                    style = Numbers,
                                    color = Color.White,
                                )
                                Spacer(Modifier.height(10.dp))
                                val alert = state.alerts
                                Row(
                                    Modifier.clip(CircleShape)
                                        .background(Color(0x513B5960))
                                        .border(1.dp, Color.White.copy(.60f), CircleShape)
                                        .clickable(onClick = onOpenNotifications)
                                        .padding(horizontal = 11.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    val warning = alert?.hasWarning == true
                                    LineIcon(
                                        if (warning) "warning" else "shield",
                                        if (warning) Color(0xFFFFD2A0) else Color.White,
                                        16,
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Caption(
                                        when {
                                            warning -> "有行程预警"
                                            alert == null || state.alertsUnavailable -> "气象与路况  ›"
                                            else -> "暂无新提醒"
                                        },
                                        ink = Color.White,
                                        size = 13,
                                    )
                                }
                            } else {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    SeaTitle(
                                        listOf("春日漫游", "山海来信", "山林晚秋", "寻雪而行")[season.ordinal],
                                        Modifier.weight(1f),
                                        34,
                                        Color.White,
                                    )
                                    Caption(
                                        "季节灵感 ↗",
                                        Modifier.clip(CircleShape)
                                            .border(1.dp, Color.White.copy(.65f), CircleShape)
                                            .clickable { enter(onOpenSeason) }
                                            .padding(horizontal = 13.dp, vertical = 9.dp),
                                        Color.White,
                                    )
                                }
                                Row(
                                    Modifier.padding(top = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    JourneySeason.entries.forEach { item ->
                                        Box(
                                            Modifier.width(if (item == season) 34.dp else 16.dp)
                                                .height(3.dp)
                                                .background(
                                                    Color.White.copy(
                                                        if (item == season) 1f else .43f
                                                    ),
                                                    CircleShape,
                                                )
                                                .clickable { choose(item) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(if (active == null) 20.dp else 9.dp))
                    if (active == null)
                        Departure(
                            season,
                            onStartPlanning,
                            { q, d -> enter { onQuickPlan(q, d) } },
                            { playing = false },
                            onOpenRoom,
                            onOpenNotifications,
                        )
                    else {
                        val id = active.trip.id
                        val node = active.stops.getOrNull(active.position)
                        val view = LocalView.current
                        val ticket = TicketShape(.636f)
                        BoxWithConstraints(Modifier.fillMaxWidth().launchIsland(875)) {
                            val h =
                                (tall * .262f).coerceIn(183.dp, 248.dp) +
                                    110.dp * (density.fontScale - 1f).coerceAtLeast(0f)
                            val w = maxWidth
                            if (android.os.Build.VERSION.SDK_INT >= 31)
                                Box(Modifier.fillMaxWidth().height(h).clip(ticket)) {
                                    Image(
                                        painterResource(season.world.frost),
                                        null,
                                        Modifier.fillMaxSize().blur(20.dp),
                                        contentScale = ContentScale.Crop,
                                    )
                                }
                            Column(Modifier.fillMaxWidth().height(h).glass(ticket, .79f, 16.dp)) {
                                Row(
                                    Modifier.weight(.636f)
                                        .fillMaxWidth()
                                        .clickable {
                                            onFocusTrip(
                                                id,
                                                "stop:" + active.day + ":" + active.position,
                                            )
                                        }
                                        .padding(horizontal = 20.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        if (node != null) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Box(
                                                    Modifier.size(13.dp)
                                                        .background(Clay.copy(.21f), CircleShape),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Spacer(
                                                        Modifier.size(7.dp)
                                                            .background(Clay, CircleShape)
                                                    )
                                                }
                                                Text(
                                                    "  下一站",
                                                    color = Color(0xFFAA4829),
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                )
                                                Spacer(
                                                    Modifier.padding(horizontal = 12.dp)
                                                        .width(1.dp)
                                                        .height(12.dp)
                                                        .background(SeaMuted.copy(.44f))
                                                )
                                                Text(
                                                    "%02d / %02d"
                                                        .format(
                                                            active.position + 1,
                                                            active.stops.size,
                                                        ),
                                                    color = SeaMuted,
                                                    style = Numbers,
                                                    letterSpacing = 1.2.sp,
                                                    fontSize = 13.sp,
                                                )
                                            }
                                        } else Caption("今日路线已完成", ink = p.deep)
                                        SeaTitle(
                                            node?.name ?: "今日足迹",
                                            Modifier.padding(vertical = if (short) 4.dp else 10.dp),
                                            when {
                                                (node?.name?.length ?: 0) > 6 ->
                                                    if (w < 340.dp) 21 else 25
                                                short -> 27
                                                else -> 32
                                            },
                                        )
                                        if (node != null)
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                LineIcon("time", SeaMuted, 16)
                                                Text(
                                                    "  " + node.displayTime(),
                                                    color = SeaInk,
                                                    fontSize = 15.sp,
                                                    style = Numbers,
                                                )
                                                Caption(
                                                    "  抵达   ·   " +
                                                        (if (node.durationMinutes == 0) "建议"
                                                        else "停留") +
                                                        " " +
                                                        node.stay +
                                                        " 分钟",
                                                    size = if (w < 346.dp) 12 else 14,
                                                )
                                            }
                                    }
                                    Postmark(
                                        active.trip.destCity.orEmpty(),
                                        Modifier.size(if (w < 330.dp) 66.dp else 90.dp).rotate(12f),
                                    )
                                }
                                Tear()
                                Row(
                                    Modifier.weight(.364f).padding(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    SeaButton(
                                        when {
                                            node == null -> "查看旅程"
                                            density.fontScale > 1.2f -> "出发 ↗"
                                            node.name.length > (if (w < 347.dp) 3 else 5) ->
                                                "前往下一站 ↗"
                                            else -> "出发去" + node.name + " ↗"
                                        },
                                        Modifier.weight(1.35f),
                                    ) {
                                        if (node != null)
                                            onFocusTrip(
                                                id,
                                                "stop:" + active.day + ":" + active.position,
                                            )
                                        else onOpenTrip(id)
                                    }
                                    SeaButton("查看路线", Modifier.weight(1f), false, "map") {
                                        onFocusTrip(id, "edit:" + active.day)
                                    }
                                }
                            }
                            if (node != null)
                                Box(
                                    Modifier.offset(y = h * .636f - 13.dp)
                                        .fillMaxWidth()
                                        .height(26.dp)
                                        .pointerInput(node) {
                                            var x = 0f
                                            detectHorizontalDragGestures(
                                                onDragStart = { x = 0f },
                                                onDragEnd = {
                                                    if (x > size.width * .4f) {
                                                        view.performHapticFeedback(
                                                            if (
                                                                android.os.Build.VERSION.SDK_INT >=
                                                                    30
                                                            )
                                                                HapticFeedbackConstants.CONFIRM
                                                            else HapticFeedbackConstants.LONG_PRESS
                                                        )
                                                        node.navigate(context, active.trip.destCity)
                                                    }
                                                },
                                            ) { c, d ->
                                                c.consume()
                                                x += d
                                            }
                                        }
                                )
                        }
                        Row(
                            Modifier.fillMaxWidth()
                                .padding(
                                    top = if (short) 9.dp else 24.dp,
                                    bottom = if (short) 4.dp else 12.dp,
                                ),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "随行工具",
                                Modifier.weight(1f),
                                fontSize = 19.sp,
                                fontWeight = FontWeight.Bold,
                                color = SeaInk,
                            )
                            Caption(
                                "全部行程  ›",
                                Modifier.clickable(onClick = onSeeAll).padding(7.dp),
                                size = 14,
                            )
                        }
                        Row(
                            Modifier.fillMaxWidth().launchIsland(920),
                            horizontalArrangement = Arrangement.spacedBy(9.dp),
                        ) {
                            val acts =
                                listOf(
                                    onOpenRoom,
                                    onOpenNotifications,
                                    { onBudget(id) },
                                    { onPacking(id) },
                                )
                            listOf("协作房间", "行程护航", "预算账本", "出行清单").forEachIndexed { i, label ->
                                Column(
                                    Modifier.weight(1f)
                                        .glass(RoundedCornerShape(15.dp), .92f, 10.dp)
                                        .clickable(onClick = acts[i])
                                        .padding(vertical = if (short) 10.dp else 19.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    LineIcon(
                                        listOf("people", "shield", "wallet", "list")[i],
                                        SeaMuted,
                                        if (short) 23 else 28,
                                    )
                                    Spacer(Modifier.height(if (short) 5.dp else 10.dp))
                                    Text(
                                        label,
                                        color = SeaInk,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = if (screenWidth < 362.dp) 12.sp else 14.sp,
                                    )
                                }
                            }
                        }
                    }
                    state.hasDraft?.let { id ->
                        Text(
                            "●  有一份路线草稿待同步　›",
                            Modifier.padding(top = 12.dp)
                                .glass()
                                .clickable { onOpenTrip(id) }
                                .padding(13.dp),
                            color = Color(0xFF89441D),
                        )
                    }
                    if (tripsError != null || state.profileError != null)
                        Text(
                            "部分数据未更新，点击重试",
                            Modifier.padding(top = 12.dp)
                                .glass()
                                .clickable {
                                    viewModel.loadProfile()
                                    viewModel.refresh()
                                }
                                .padding(12.dp),
                            color = SeaInk,
                        )
                }
            }
            Row(
                Modifier.fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color(0xFF102E3F).copy(.94f * shade),
                                Color(0xFF102E3F).copy(.65f * shade),
                            )
                        )
                    )
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 10.dp)
                    .launchIsland(820),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OmniSeasonLogo(diameter = 26.dp, tint = Color.White)
                Text(
                    "OMNIROUTE",
                    Modifier.weight(1f).padding(start = 8.dp),
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.8.sp,
                )
                Row(
                    Modifier.shadow(9.dp, CircleShape, ambientColor = SeaInk, spotColor = SeaInk)
                        .clip(CircleShape)
                        .background(Color.White.copy(.31f))
                        .border(1.dp, Color.White.copy(.65f), CircleShape)
                        .padding(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = onOpenNotifications,
                        modifier = Modifier.size(36.dp).semantics { contentDescription = "风险通知" },
                    ) {
                        LineIcon(
                            "bell",
                            if (state.alerts?.hasWarning == true) Color(0xFFFFCF91) else Color.White,
                        )
                    }
                    Box(
                        Modifier.size(34.dp)
                            .background(Color(0xFFFFEFD7), CircleShape)
                            .clip(CircleShape)
                            .clickable { accountOpen = true }
                            .semantics { contentDescription = "账号与季节" },
                        contentAlignment = Alignment.Center,
                    ) {
                        SeaTitle(
                            state.user?.displayName.orEmpty().take(1).ifBlank { "旅" },
                            size = 16,
                        )
                    }
                }
            }
            if (accountOpen)
                HomeAccountDrawer(
                    state,
                    season,
                    { accountOpen = false },
                    ::choose,
                    {
                        accountOpen = false
                        enter(onOpenProfile)
                    },
                    viewModel::logout,
                )
        }
    }
}

@Composable
private fun Departure(
    season: JourneySeason,
    plan: () -> Unit,
    submit: (String, Int) -> Unit,
    touch: () -> Unit,
    room: () -> Unit,
    alerts: () -> Unit,
) {
    val winter = season == JourneySeason.Winter
    val paper = listOf(0xFFFFFBF2, 0xFFF5FBFB, 0xFFFFF3E4, 0xFF253149)[season.ordinal]
    val ink = if (winter) Color.White else SeaInk
    val accent = if (winter) Color(0xFFFFE5BE) else sea.deep
    var query by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf(false) }
    val suggestions =
        stringArrayResource(
            listOf(
                R.array.home_suggestions_spring,
                R.array.home_suggestions_summer,
                R.array.home_suggestions_autumn,
                R.array.home_suggestions_winter,
            )[season.ordinal]
        )
    val focus = LocalFocusManager.current
    fun start() {
        val parsed = parseQuickPlan(query)
        error = parsed == null
        if (parsed != null) {
            focus.clearFocus()
            submit(parsed.city, parsed.days)
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val compact = maxWidth < 328.dp
        val height = 238.dp + 115.dp * (LocalDensity.current.fontScale - 1f).coerceAtLeast(0f)
        val ticket = TicketShape(.75f)
        Column(
            Modifier.fillMaxWidth()
                .height(height)
                .launchIsland(895)
                .shadow(12.dp, ticket)
                .background(Color(paper))
                .border(1.dp, Color.White.copy(.25f), ticket)
        ) {
            Column(
                Modifier.fillMaxWidth().weight(.75f).padding(horizontal = 18.dp),
                verticalArrangement = Arrangement.SpaceEvenly,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SeaTitle("下一站，去哪里？", Modifier.weight(1f), if (compact) 20 else 23, ink)
                    Caption(
                        "详细规划 ›",
                        Modifier.clickable(onClick = plan).padding(vertical = 7.dp),
                        accent,
                    )
                }
                Row(
                    Modifier.fillMaxWidth()
                        .background(ink.copy(.06f), RoundedCornerShape(15.dp))
                        .border(
                            1.dp,
                            if (error) Clay else ink.copy(.15f),
                            RoundedCornerShape(15.dp),
                        )
                        .padding(start = 12.dp, end = 5.dp, top = 5.dp, bottom = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LineIcon("search", ink.copy(.66f), 18)
                    BasicTextField(
                        query,
                        {
                            touch()
                            query = it.take(45)
                            error = false
                        },
                        modifier =
                            Modifier.weight(1f).padding(horizontal = 8.dp).semantics {
                                contentDescription = "目的地与天数"
                            },
                        singleLine = true,
                        textStyle = TextStyle(color = ink, fontSize = 15.sp),
                        cursorBrush = SolidColor(accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(onGo = { start() }),
                        decorationBox = { field ->
                            Box {
                                if (query.isEmpty())
                                    Caption(
                                        "例如 " + suggestions.first() + " 3 天",
                                        ink = ink.copy(.69f),
                                        size = 14,
                                    )
                                field()
                            }
                        },
                    )
                    Text(
                        "出发 →",
                        Modifier.clip(RoundedCornerShape(11.dp))
                            .background(accent)
                            .clickable { start() }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        color = if (winter) SeaInk else Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                if (error)
                    Caption(
                        "请输入城市和 1–30 天的天数",
                        ink = if (winter) Color.White else Color(0xFFA34527),
                    )
                else
                    Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        suggestions.take(3).forEach { city ->
                            Caption(
                                city,
                                Modifier.background(accent.copy(.09f), CircleShape)
                                    .clickable {
                                        touch()
                                        query = city + " 3 天"
                                    }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                accent,
                            )
                        }
                    }
            }
            Tear()
            Row(
                Modifier.fillMaxWidth().weight(.25f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                listOf("协作房间", "行程护航").forEachIndexed { index, t ->
                    Row(
                        Modifier.clickable(onClick = if (index == 0) room else alerts)
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LineIcon(if (index == 0) "people" else "shield", accent, 18)
                        Spacer(Modifier.width(7.dp))
                        Caption(t, ink = accent, size = 14)
                    }
                    if (index == 0) Spacer(Modifier.size(1.dp, 16.dp).background(accent.copy(.28f)))
                }
            }
        }
    }
}
