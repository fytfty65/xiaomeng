package com.omniroute.app.core.ui.components

import com.omniroute.app.core.planning.TripContentEditor
import org.junit.Assert.*
import org.junit.Test

class DayChartFrameTest {
    private val day =
        TripContentEditor.readNodes(
            """{"routes":[
            {"name":"栈桥","time":"09:00","lng":120.317,"lat":36.062},
            {"name":"小青岛公园","time":"10:15","lng":120.323,"lat":36.053},
            {"name":"第一海水浴场","time":"14:00","lng":120.347,"lat":36.060}]}"""
        )

    @Test
    fun visitAndDraftUseSameCacheKeyEvenAfterChangingTheSchedule() {
        val visit = dayChartFrame(day, 1080, 1098, false)!!
        val reordered = day.reversed().map { it.scheduled("12:00", 60, false) }
        val draft = dayChartFrame(reordered + day, 1080, 1098, false)
        assertEquals(visit, draft)
        assertEquals(1024, visit.width)
        assertEquals(1024, visit.height)
        assertTrue(visit.requestZoom in 3..17)
    }

    @Test
    fun missingCoordinatesAndEmptyViewsDoNotIssueMapRequests() {
        val unknown = TripContentEditor.readNodes("""{"routes":[{"name":"待定"}]}""")
        assertNull(dayChartFrame(unknown, 880, 820, true))
        assertNull(dayChartFrame(day, 880, 0, true))
        assertEquals(
            dayChartFrame(day, 880, 820, true),
            dayChartFrame(day + unknown, 880, 820, true),
        )
    }
}
