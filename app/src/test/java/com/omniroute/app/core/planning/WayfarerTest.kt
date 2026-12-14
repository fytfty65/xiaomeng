package com.omniroute.app.core.planning

import com.omniroute.app.core.network.dto.ExpenseDto
import org.junit.Assert.*
import org.junit.Test

class WayfarerTest {
    private fun nodes(raw: String) = TripContentEditor.readNodes("""{"routes":[$raw]}""")
    private val stay = StayPlan(nights = 2, other = 180000, buffer = 40000)
    private val paid = stay.copy(order = 72000, expenseId = "a")
    private val entry = ExpenseDto().apply {
        id = "a"
        amountCents = 72000
        category = "住宿"
        currency = "CNY"
    }

    @Test fun missingOrderIsNotFree() {
        val plan = stay.allowance(300000, 0, emptyList())!!
        assertEquals(40000L, plan.roomLimit)
        assertNull(plan.margin)
        assertNull(stay.roomRate())
        assertNull(stay.allowance(0, 0, emptyList()))
        assertEquals(8000L, paid.copy(expenseId = null).allowance(300000, 0, emptyList())!!.margin)
    }

    @Test fun confirmedExpenseIsOnlyCountedOnce() {
        assertEquals(36000L, paid.roomRate())
        assertEquals(8000L, paid.allowance(300000, 72000, listOf(entry))!!.margin)
        assertEquals(-64000L, paid.allowance(300000, 72000, emptyList())!!.margin)
        entry.currency = "EUR"
        assertFalse(paid.matches(entry))
        entry.currency = "CNY"
        entry.category = "餐饮"
        assertFalse(paid.matches(entry))
        entry.category = "住宿"
        entry.amountCents++
        assertFalse(paid.matches(entry))
    }

    @Test fun validStayHasAnActualNight() {
        assertFalse(stay.fits(1))
        assertFalse(stay.copy(day = 2).fits(3))
        assertTrue(stay.fits(3))
        assertNull(stay.copy(rooms = 0).allowance(300000, 0, emptyList()))
        assertEquals(0L, stay.allowance(100000, 100, emptyList())!!.roomLimit)
        assertEquals(20000L, stay.copy(rooms = 2).allowance(300003, 0, emptyList())!!.roomLimit)
    }

    @Test fun validYuanAmountsStayExact() {
        assertEquals(1001L, parseYuan("10.01"))
        assertEquals("10.01", yuan(1001))
        listOf("", "-1", "1.999", "1e8", "999999999", "NaN", "12.").forEach { assertNull(parseYuan(it)) }
    }

    @Test fun hotelProvenanceCannotStandInForAPrice() {
        assertEquals(PriceEvidence.Unknown, priceEvidence(true, "verified", false, "平台", "2026-07-01"))
        assertEquals(PriceEvidence.Unknown, priceEvidence(false, "verified", false, "平台", null))
        assertEquals(PriceEvidence.Estimate, priceEvidence(false, "estimated", false, null, null))
        assertEquals(PriceEvidence.Unknown, priceEvidence(false, "stale", true, null, null))
        assertEquals(PriceEvidence.Published, priceEvidence(false, "official", false, "景区", "2026-07-01"))
        assertEquals("房价待核实", nodes("""{"name":"海岸酒店","cost_estimate":"599"}""").first().costForDisplay())
    }

    @Test fun anchorsUseOnlySurroundingVisits() {
        val visits = nodes("""{"name":"早市"},{"name":"栈桥"},{"name":"甲酒店"},
            {"day":2,"name":"乙酒店"},{"day":2,"name":"八大关"},{"day":2,"name":"广场"}""")
        assertEquals(listOf("栈桥", "八大关"), stayAnchors(visits, 1).map { it.place })
        assertEquals("广场", stayAnchors(visits, 2).single().place)
        assertTrue(stayAnchors(visits, 3).isEmpty())
    }

    @Test fun repeatedVisitFollowsItsOwnCheckIn() {
        val raw = """{"routes":[{"name":"栈桥","time":"08:00"},{"name":"栈桥","time":"19:00"}]}"""
        val visits = TripContentEditor.readNodes(raw)
        assertEquals("1:栈桥", visits.first().key)
        assertNotEquals(visits.first().key, visits.last().key)
        val revised = TripContentEditor.apply(raw, "青岛", visits.reversed(), emptyMap(), 1)
        val expected = visits.reversed().map { it.key }
        assertEquals(expected, TripContentEditor.readNodes(revised).map { it.key })
        assertEquals(expected, TripItinerary.parse(revised).days.first().items.map { it.visitKey })
    }

    @Test fun pendingTransportCannotAbsorbADelay() {
        val visits = nodes("""{"name":"A","time":"09:00","duration_minutes":30},
            {"name":"B","time":"12:00","is_locked":true}""")
        assertEquals("交通待确认", visits[0].connection(visits[1]))
        assertNotNull(shiftDay(visits, 0, 30) { it.isLocked }.error)
        assertTrue(routeChecks(visits).any { "交通用时" in it })
    }

    @Test fun impossibleConnectionsAndMidnightAreFlagged() {
        val visits = nodes("""{"name":"A","time":"09:00","duration_minutes":45},
            {"name":"B","time":"09:50","travel_minutes":15}""")
        assertTrue(routeChecks(visits).any { "10 分钟" in it })
        val evening = nodes("""{"name":"A","time":"23:00—23:55"}""")
        assertNotNull(shiftDay(evening, 0, 15) { false }.error)
    }

    @Test fun progressUsesAllStopsAndKeepsSkippedSeparate() {
        val journey = tripProgress(listOf("visited", null, "planned", null))
        assertEquals(25, journey.percent)
        assertEquals("in_progress", journey.phase)
        val finished = tripProgress(listOf("visited", "skipped"))
        assertEquals(1, finished.visited)
        assertEquals("completed", finished.phase)
        assertEquals(0, tripProgress(emptyList()).percent)
    }
}
