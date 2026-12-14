package com.omniroute.app.core.planning

import com.google.gson.JsonParser
import org.junit.Assert.*
import org.junit.Test

class TravelDayTest {
    private val json =
        """{"city":"青岛","other":34,"routes":[
        {"name":"栈桥","time":"09:00","duration_minutes":45,"note":"集合"},
        {"name":"公园","time":"10:15","duration_minutes":60,"travel_minutes":30},
        {"name":"鲁迅公园","time":"11:35","duration_minutes":40,"travel_minutes":20},
        {"name":"海滩","time":"14:00","isLocked":true,"travel_minutes":20}]}"""
    private val stops = TripContentEditor.readNodes(json)

    @Test
    fun reorderingDropsOnlyStaleIncomingLegs() {
        val reordered = reviseLegs(stops, listOf(stops[1], stops[0], stops[2], stops[3]))
        val content = TripContentEditor.apply(json, "青岛", reordered, null, 1)
        assertEquals(listOf(0, 0, 0, 20), TripContentEditor.readNodes(content).map { it.transitMinutes })
        val moved = reviseLegs(stops, listOf(stops[0], stops[1].withDay(2), stops[2], stops[3]))
        assertEquals(listOf(0, 0, 0, 20), moved.map { it.transitMinutes })
        val shifted = preview(30).nodes
        assertEquals(shifted, reviseLegs(stops, shifted))
    }

    private fun preview(delay: Int) = shiftDay(stops, 0, delay) { it.isLocked }

    @Test
    fun lunchAbsorbsDelayWithoutMovingBooking() {
        val after = preview(30)
        assertNull(after.error)
        assertEquals(30, after.absorbed)
        assertEquals(listOf("09:30", "10:45", "12:05", "14:00"), after.nodes.map { it.time })
        val content = replaceDay(json, 1, after.nodes)
        assertEquals(after.nodes, TripContentEditor.readNodes(content))
        assertEquals(34, JsonParser.parseString(content).asJsonObject["other"].asInt)
        assertEquals("集合", TripContentEditor.readNotes(content)["栈桥|09:30"])
        assertEquals("09:00", stops.first().time)
    }

    @Test
    fun noSilentChangesToReservedStops() {
        assertNull(preview(85).error)
        assertNotNull(preview(90).error)
        assertNotNull(shiftDay(stops, 3, 5) { it.isLocked }.error)
        assertNotNull(shiftDay(stops, 0, 35) { it.name == "公园" }.error)
    }

    @Test
    fun missingAndOvernightTimesNeedManualConfirmation() {
        assertNotNull(
            shiftDay(listOf(stops.first().scheduled("", 45, false)), 0, 5) { false }.error
        )
        assertNotNull(
            shiftDay(listOf(stops.first().scheduled("23:50", 45, false)), 0, 15) { false }.error
        )
    }

    @Test
    fun changingTimeAndDayRetainsMetadataAndNotes() {
        val moved = stops[0].scheduled("11:30", 60, true).withDay(2)
        val saved =
            TripContentEditor.apply(
                json,
                "青岛",
                stops.drop(1) + moved,
                TripContentEditor.readNotes(json),
                2,
            )
        val actual = TripContentEditor.readNodes(saved).last()
        assertEquals(2, actual.day)
        assertTrue(actual.isLocked)
        assertEquals(60, actual.stay)
        assertEquals("集合", TripContentEditor.readNotes(saved)["栈桥|11:30"])
    }
}
