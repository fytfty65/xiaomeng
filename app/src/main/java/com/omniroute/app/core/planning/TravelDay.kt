package com.omniroute.app.core.planning

import com.google.gson.JsonParser
import com.omniroute.app.core.network.dto.TripPlanDto
import com.omniroute.app.core.ui.components.routeLegMeters
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

internal val RouteNode.key
    get() = visitKey
internal val RouteNode.knownStay: Int?
    get() =
        durationMinutes.takeIf { it in 1..1440 }
            ?: run {
                val times = clock.findAll(time).take(2).map { parseMinute(it.value)!! }.toList()
                if (times.size == 2 && times[1] > times[0]) times[1] - times[0] else null
            }
internal val RouteNode.stay get() = knownStay ?: 45
private val clock = Regex("""(?<!\d)([01]?\d|2[0-3]):([0-5]\d)(?!\d)""")

internal fun parseMinute(value: String) =
    clock.find(value)?.groupValues?.let { it[1].toInt() * 60 + it[2].toInt() }

internal fun minuteText(value: Int) = "%02d:%02d".format(Locale.ROOT, value / 60, value % 60)

internal val RouteNode.arrival
    get() = parseMinute(time)

internal fun RouteNode.displayTime() = arrival?.let(::minuteText) ?: time.ifBlank { "待定" }

/** Travel time belongs to the incoming leg, not the destination alone. */
internal fun reviseLegs(before: List<RouteNode>, after: List<RouteNode>): List<RouteNode> {
    fun id(n: RouteNode) = n.origin ?: listOf(n.name, n.address, n.lng, n.lat)
    fun legs(nodes: List<RouteNode>) = buildList {
        val last = mutableMapOf<Int, Any>()
        for (stop in nodes) {
            val key = id(stop)
            add(Triple(stop.day, last.put(stop.day, key), key))
        }
    }
    val original = legs(before).toSet()
    return after.zip(legs(after)) { n, leg ->
        if (n.transitMinutes > 0 && leg !in original) n.withoutTransit() else n
    }
}

internal fun RouteNode.connection(next: RouteNode): String {
    if (next.transitMinutes in 1..1440) return "计划通勤 " + next.transitMinutes + " 分钟"
    if (!hasCoordinate() || !next.hasCoordinate()) return "交通待确认"
    val metres = routeLegMeters(this, next)
    val label = if (metres < 1000) "${metres.roundToInt()} 米"
        else "%.1f 公里".format(Locale.ROOT, metres / 1000)
    return "直线 $label · 用时待核对"
}

internal fun TripPlanDto.start(): LocalDate? =
    runCatching {
            val root = JsonParser.parseString(content).asJsonObject
            LocalDate.parse((root["start_date"] ?: root["startDate"]).asString.take(10))
        }
        .getOrNull()

internal fun LocalDate.shortDay() = format(DateTimeFormatter.ofPattern("MM.dd"))

internal fun TripPlanDto.today(today: LocalDate = LocalDate.now()) =
    start()?.let {
        (today.toEpochDay() - it.toEpochDay() + 1).takeIf { n -> n in 1L..days.toLong() }?.toInt()
    }

internal data class Shift(val nodes: List<RouteNode>, val error: String?, val absorbed: Int)

/** Reflow only this day. Missing travel data cannot be treated as free time. */
internal fun shiftDay(
    stops: List<RouteNode>,
    index: Int,
    delay: Int,
    fixed: (RouteNode) -> Boolean,
): Shift {
    var remaining = delay
    val changed = stops.toMutableList()
    fun rejected(reason: String) = Shift(changed, reason, delay - remaining)
    for (i in index..stops.lastIndex) {
        if (remaining == 0) break
        val n = stops[i]
        val at = n.arrival ?: return rejected("请先在路线中补充「" + n.name + "」的时间")
        if (i > index) {
            val prev = stops[i - 1]
            val travel =
                n.transitMinutes.takeIf { it in 1..1440 && prev.knownStay != null }
            if (travel != null)
                remaining =
                    (remaining - (at - prev.arrival!! - prev.stay - travel).coerceAtLeast(0))
                        .coerceAtLeast(0)
        }
        if (remaining == 0) break
        if (fixed(n)) return rejected("「" + n.name + "」已锁定，还差 " + remaining + " 分钟。请缩短停留或先取消锁定。")
        if (at + remaining >= 1440 || at + remaining + (n.knownStay ?: 0) > 1440 ||
            clock.findAll(n.time).any { parseMinute(it.value)!! + remaining >= 1440 }) return rejected("已跨过午夜，请在路线中调整所属日期。")
        val newTime =
            clock.replace(n.time) { minuteText(parseMinute(it.value)!! + remaining) }
        changed[i] = n.scheduled(newTime, n.durationMinutes, n.isLocked)
    }
    return Shift(changed, null, delay - remaining)
}

internal fun replaceDay(content: String, day: Int, replacements: List<RouteNode>): String {
    val root = JsonParser.parseString(content).asJsonObject
    val all = TripContentEditor.collectStored(root)
    val stored = all.filter { RouteNode.parse(it.json, it.fallbackDay)?.day == day }
    require(stored.size == replacements.size)
    stored.zip(replacements).forEach { (s, n) ->
        val obj = s.json
        require(RouteNode.storedName(obj) == n.name)
        if (n.time.isNotEmpty()) obj.addProperty("time", n.time)
        if (n.durationMinutes > 0) {
            obj.addProperty("duration_minutes", n.durationMinutes)
            if (obj.has("duration_min")) obj.addProperty("duration_min", n.durationMinutes)
        }
    }
    // Some Web exports mirror routes in both places. Write one canonical set.
    root.add(
        "routes",
        com.google.gson.JsonArray().also { array ->
            all.forEach {
                if (!it.json.has("day")) it.json.addProperty("day", it.fallbackDay)
                array.add(it.json)
            }
        },
    )
    root["days"]
        ?.takeIf { it.isJsonArray }
        ?.asJsonArray
        ?.forEach { if (it.isJsonObject) it.asJsonObject.remove("routes") }
    return root.toString()
}

/** The server may only count stops with activity. Use the current itinerary as the denominator. */
internal data class TripProgress(val total: Int, val visited: Int, val skipped: Int, val started: Boolean) {
    val done = visited + skipped
    val percent = if (total == 0) 0 else done * 100 / total
    val phase = when {
        total > 0 && done == total -> "completed"
        started -> "in_progress"
        else -> "planned"
    }
}

internal fun tripProgress(statuses: List<String?>): TripProgress =
    TripProgress(statuses.size, statuses.count { it == "visited" }, statuses.count { it == "skipped" },
        statuses.any { it == "in_progress" || it == "delayed" || it == "visited" || it == "skipped" })
