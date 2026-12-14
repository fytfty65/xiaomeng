package com.omniroute.app.core.planning

import com.google.gson.Gson
import com.google.gson.JsonParser
import com.omniroute.app.core.network.dto.TripPlanDto
import com.omniroute.app.core.auth.TravelVault
import com.omniroute.app.core.network.dto.ExpenseDto
import com.omniroute.app.core.ui.components.routeLegMeters
import java.math.BigDecimal
import java.util.Locale

/** Optional initial value only. The ledger is authoritative once the user sets a budget. */
internal fun TripPlanDto.plannedBudget(): Long? = runCatching {
    JsonParser.parseString(content).asJsonObject["planned_budget_cny_cents"]?.asString
        ?.toLongOrNull()?.takeIf { it in 1..99_999_900L }
}.getOrNull()

/** Local reservation notes. All amounts are integer fen, for the whole party. */
internal data class StayPlan(
    val day: Int = 1,
    val nights: Int = 1,
    val rooms: Int = 1,
    val name: String = "",
    val address: String = "",
    val deadline: String = "",
    val order: Long? = null,
    val expenseId: String? = null,
    val other: Long = 0,
    val buffer: Long = 0,
    val target: Long? = null,
) {
    fun fits(days: Int) = day in 1 until days && nights in 1..(days - day) && rooms in 1..99
    fun roomRate() = order?.div(rooms.toLong() * nights)
    fun matches(expense: ExpenseDto) = matches(expense.id, expense.amountCents, expense.currency, expense.category)
    fun matches(id: String?, amount: Long, currency: String?, category: String?) =
        amount == order && isStayExpense(id, amount, currency, category)
}

private val stayCategories = setOf("住宿", "酒店", "lodging", "accommodation", "hotel")

internal fun isStayExpense(id: String?, amount: Long, currency: String?, category: String?) =
    !id.isNullOrBlank() && amount > 0 && (currency.isNullOrBlank() || currency == "CNY") &&
        category?.lowercase(Locale.ROOT) in stayCategories

internal fun TravelVault.stay(owner: String, id: String): StayPlan? = runCatching {
    Gson().fromJson(read(owner, "stay:$id"), StayPlan::class.java)
}.getOrNull()

internal fun TravelVault.saveStay(owner: String, id: String, plan: StayPlan) =
    write(owner, "stay:$id", Gson().toJson(plan))

internal fun parseYuan(s: String): Long? =
    if (s.matches(Regex("[0-9]{1,8}([.][0-9]{1,2})?")))
        s.toBigDecimal().movePointRight(2).longValueExact()
    else null

internal fun yuan(fen: Long) = BigDecimal.valueOf(fen, 2).stripTrailingZeros().toPlainString()

internal data class Allowance(val roomLimit: Long, val pool: Long, val margin: Long?)

internal fun StayPlan.allowance(total: Long, spent: Long, ledger: List<ExpenseDto>): Allowance? {
    if (rooms !in 1..99 || nights !in 1..365 || total <= 0 || spent < 0) return null
    val counted = expenseId != null && ledger.any { it.id == expenseId && matches(it) }
    val allocation = allocate(total, spent, counted)
    val pool = allocation.remaining + (order ?: 0L)
    return Allowance(pool.coerceAtLeast(0) / rooms / nights, pool, order?.let { allocation.remaining })
}

internal data class StayAnchor(val place: String, val reason: String)

internal fun stayAnchors(nodes: List<RouteNode>, day: Int): List<StayAnchor> {
    val visits = nodes.filter { !it.isHotel && it.name.isNotBlank() }
    val last = visits.lastOrNull { it.day == day }
    val first = visits.firstOrNull { it.day == day + 1 }
    val apart = if (last != null && first != null && last.hasCoordinate() && first.hasCoordinate())
        " · 两站直线 %.1f 公里".format(Locale.ROOT, routeLegMeters(last, first) / 1000)
    else ""
    return buildList {
        if (last != null && first?.name == last.name) {
            add(StayAnchor(last.name, "当天收尾和次日出发都在这里"))
        } else {
            if (last != null) add(StayAnchor(last.name, "当天末站，方便晚归"))
            if (first != null) add(StayAnchor(first.name, "次日首站，方便早出$apart"))
        }
    }
}

internal fun routeChecks(nodes: List<RouteNode>): List<String> = buildList {
    for ((day, stops) in nodes.groupBy { it.day }) {
        val prefix = "第 ${day} 天 · "
        for ((i, stop) in stops.withIndex()) {
            if (!stop.hasCoordinate() && stop.address.isBlank()) add(prefix + stop.name + " 缺少定位和地址")
            val at = stop.arrival
            if (at == null) {
                add(prefix + stop.name + " 到达时间待定")
                continue
            }
            val end = at + (stop.knownStay ?: 0)
            if (end > 1440) add(prefix + stop.name + " 停留跨过午夜")
            val next = stops.getOrNull(i + 1) ?: continue
            val arrive = next.arrival ?: continue
            val gap = arrive - end - next.transitMinutes.coerceAtLeast(0)
            if (gap < 0) add(prefix + stop.name + " 到 " + next.name + " 时间相差 " + -gap + " 分钟")
            else if (next.transitMinutes <= 0) add(prefix + "前往 " + next.name + " 的交通用时待核对")
        }
    }
}

/** Only an explicitly matched receipt removes an order from future commitments. */
internal data class Allocation(
    val spent: Long,
    val outstanding: Long,
    val other: Long,
    val buffer: Long,
    val remaining: Long,
)

internal fun StayPlan.allocate(total: Long, spent: Long, linked: Boolean): Allocation {
    val outstanding = if (linked) 0L else order ?: 0L
    return Allocation(spent, outstanding, other, buffer, total - spent - outstanding - other - buffer)
}
