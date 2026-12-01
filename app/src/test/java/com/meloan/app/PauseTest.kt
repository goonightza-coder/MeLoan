package com.meloan.app

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneId

class PauseTest {
    private fun bd(s: String) = BigDecimal(s)
    private val start = LocalDate.of(2025, 9, 25).toEpochDay()
    private fun loan(method: Int = 2, n: Int = 6, open: Boolean = false, pauses: List<LoanPause> = emptyList()) =
        Loan("L1", "D1", bd("20000"), bd("5"), method, n, 0, start, Calc.ZERO, Calc.ZERO, "", 0L, openEnded = open, pauses = pauses)
    private fun pause(from: Int, count: Int, wi: Boolean) = LoanPause("p", from, count, wi, "", 0L, "")
    private fun pay(no: Int, amount: String, day: Long) =
        Payment("P$no", "L1", no, bd(amount), Calc.ZERO, LocalDate.ofEpochDay(day).atStartOfDay(ZoneId.systemDefault()).plusHours(12).toInstant().toEpochMilli(), "cash", "", "a", "RC-$no")
    private fun total(l: List<Calc.Inst>, f: (Calc.Inst) -> BigDecimal) = l.fold(Calc.ZERO) { a, i -> a + f(i) }

    @Test fun pauseWithInterestMovesEverythingToNextInstallment() {
        val s = Calc.schedule(loan(pauses = listOf(pause(2, 2, true))))
        assertEquals(6, s.size)
        assertEquals(0, s[1].amount.signum()); assertEquals(0, s[2].amount.signum())
        assertEquals(bd("3000.00"), s[3].amount)                     // 3 งวดของดอก 1,000
        assertEquals(bd("6000.00"), total(s) { it.interest })        // ดอกรวมเท่าเดิม
        assertEquals(bd("20000.00"), total(s) { it.principal })
        assertEquals(Calc.dueDay(loan(), 4), s[3].due)               // วันครบไม่เปลี่ยน
    }

    @Test fun pauseWithoutInterestWaivesInterestOnly() {
        val s = Calc.schedule(loan(method = 0, n = 4, pauses = listOf(pause(2, 2, false))))
        assertEquals(0, s[1].amount.signum())
        assertEquals(bd("2000.00"), total(s) { it.interest })        // ยกเว้นดอก 2 งวด
        assertEquals(bd("20000.00"), total(s) { it.principal })      // ต้นไม่หาย
        assertEquals(bd("16000.00"), s[3].amount)                    // ต้นของ 3 งวด + ดอกงวด 4
    }

    @Test fun openEndedPauseCreatesTargetInstallment() {
        val today = Calc.dueDay(loan(open = true), 3)               // มีงวด 1-4 ในตาราง
        val l = loan(open = true, pauses = listOf(pause(4, 3, true)))
        val s = Calc.schedule(l, emptyList(), today)
        assertEquals(7, s.size)
        assertEquals(bd("4000.00"), s[6].interest)
        val st = Calc.states(l, emptyList(), today)
        assertTrue(st.filter { it.inst.no in 4..6 }.all { it.isPaid })
        val w = Calc.schedule(loan(open = true, pauses = listOf(pause(4, 3, false))), emptyList(), today)
        assertEquals(bd("1000.00"), w[6].interest)
    }

    @Test fun pauseRules() {
        val l = loan()
        assertNull(Calc.pauseError(l, emptyList(), 2, 2))
        assertNotNull(Calc.pauseError(l, emptyList(), 5, 2))        // ไม่เหลืองวดหลังพัก
        assertNotNull(Calc.pauseError(l, listOf(pay(2, "1000", start + 40)), 2, 1))
        val withP = loan(pauses = listOf(pause(2, 2, true)))
        assertNotNull(Calc.pauseError(withP, emptyList(), 3, 1))     // ซ้อน
        assertNotNull(Calc.pauseError(withP, emptyList(), 4, 1))     // งวดรับยอดพัก
        assertNull(Calc.pauseError(withP, emptyList(), 5, 1))
        assertTrue(Calc.canCancelPause(withP, emptyList(), withP.pauses[0]))
        assertTrue(!Calc.canCancelPause(withP, listOf(pay(4, "500", start + 130)), withP.pauses[0]))
        val cancelled = loan(pauses = listOf(pause(2, 2, true).copy(cancelled = true)))
        assertEquals(bd("1000.00"), Calc.schedule(cancelled)[1].amount)
    }

    @Test fun pauseSurvivesJson() {
        val l = loan(pauses = listOf(LoanPause("x", 3, 2, false, "ร้านปิด", 5L, "นภธร", true, "เกด", 9L)))
        assertEquals(l, Json.loanOf(JSONObject(Json.loan(l).toString())))
        assertTrue(Json.loanOf(JSONObject(Json.loan(loan()).toString())).pauses.isEmpty())
    }
}
