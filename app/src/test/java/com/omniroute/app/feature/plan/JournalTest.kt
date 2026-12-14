package com.omniroute.app.feature.plan

import com.google.gson.Gson
import com.omniroute.app.core.network.dto.ExpenseDto
import com.omniroute.app.core.network.dto.TripPlanDto
import com.omniroute.app.core.planning.*
import org.junit.Assert.*
import org.junit.Test

class JournalTest {
    private val gson = Gson()
    private val form = PlanningUiState(
        destination = "青岛", origin = "上海", startDate = "2027-07-16", budget = "3000",
        preferences = setOf("海边慢走", "摄影"), transport = "公共交通", mustSee = "栈桥、八大关",
        chatText = "青岛三日游",
    )
    private val stay = StayPlan(nights = 2, order = 72000, expenseId = "hotel", other = 180000, buffer = 40000)
    private val receipt = ExpenseDto().apply {
        id = "hotel"
        amountCents = 72000
        category = "住宿"
        currency = "CNY"
    }

    @Test fun draftRoundTripKeepsInputsAndExcludesTransientState() {
        val draft = form.copy(writingDraft = true, preparing = true, errorText = "网络错误").draftSnapshot()
        val restored = gson.fromJson(gson.toJson(draft), PlanDraft::class.java)
            .restore(PlanningUiState(destination = "杭州", errorText = "不可用"))
        assertEquals(form.draftSnapshot(), restored.draftSnapshot())
        assertFalse(restored.writingDraft || restored.preparing)
        assertNull(restored.errorText)
    }

    @Test fun detailsAreForwardedWithSelectedPreferences() {
        val intent = with(form) {
            PlanRequest(destination, origin, startDate, days, travelers, budget.toInt(), tripPreferences()).buildIntent()
        }
        for (entry in listOf("上海", "青岛", "2027-07-16", "3000", "摄影", "交通偏好：公共交通", "必去地点：栈桥、八大关"))
            assertTrue(entry, entry in intent)
        assertTrue(PlanningUiState().tripPreferences().isEmpty())
    }

    @Test fun budgetHintIsOptionalAndInFen() {
        fun hint(content: String) = gson.fromJson(gson.toJson(mapOf("Content" to content)), TripPlanDto::class.java).plannedBudget()
        assertEquals(300000L, hint("""{"planned_budget_cny_cents":300000}"""))
        for (content in listOf("{}", "legacy", """{"planned_budget_cny_cents":-200}""", """{"planned_budget_cny_cents":0.1}"""))
            assertNull(hint(content))
    }

    @Test fun linkedStayAndLedgerShowTheSameRemainingAmount() {
        val linked = stay.allowance(300000, 72000, listOf(receipt))!!
        val ledger = stay.allocate(300000, 72000, linked = true)
        assertEquals(40000L, linked.roomLimit)
        assertEquals(36000L, stay.roomRate())
        assertEquals(8000L, ledger.remaining)
        assertEquals(ledger.remaining, linked.margin)
        assertEquals(0L, ledger.outstanding)
        assertEquals(ledger.remaining, stay.allocate(300000, 0, linked = false).remaining)
    }

    @Test fun changedReceiptCannotSilentlyCancelOutstandingOrder() {
        fun checkMissing() {
            val allowance = stay.allowance(300000, 72000, listOf(receipt))!!
            assertEquals(-64000L, allowance.margin)
            assertEquals(4000L, allowance.roomLimit)
        }
        receipt.id = "other"
        checkMissing()
        receipt.id = "hotel"
        receipt.currency = "USD"
        checkMissing()
        receipt.currency = "CNY"
        receipt.amountCents++
        checkMissing()
        receipt.amountCents--
        receipt.category = "交通"
        checkMissing()
    }

    @Test fun amountsDoNotRoundOrAcceptIncompleteInput() {
        assertEquals(123456789L, parseYuan("1234567.89"))
        assertEquals("0.01", yuan(1))
        listOf("", ".", "0.", "1.005", "1e5", "-1", "999999999", "NaN").forEach { assertNull(parseYuan(it)) }
    }
}
