package com.meloan.app

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** รุ่น 3.4: แก้สัญญาที่รับเงินแล้ว แก้ใบเสร็จ คำนวณยอดใหม่ถูกต้อง และข้อมูลถังขยะกู้คืนได้ครบ */
class EditTest {
    private fun bd(s: String) = BigDecimal(s)
    private val start = LocalDate.of(2025, 1, 10).toEpochDay()
    private val today = LocalDate.of(2025, 6, 20).toEpochDay()
    private fun loan(principal: String = "80000", rate: String = "10") =
        Loan("L1", "D1", bd(principal), bd(rate), 2, 1, 0, start, Calc.ZERO, Calc.ZERO, "", 0L, openEnded = true)
    private fun pay(id: String, no: Int, amount: String) =
        Payment(id, "L1", no, bd(amount), Calc.ZERO, LocalDate.ofEpochDay(Calc.dueDay(loan(), no)).atStartOfDay(ZoneId.systemDefault()).plusHours(12).toInstant().toEpochMilli(), "เงินสด", "", "a", "R$id")

    @Test fun editPrincipalAfterPaymentsRecalculates() {
        val pays = (1..5).map { pay("P$it", it, "8000") }
        val a = Calc.summary(loan(), pays, today)
        val b = Calc.summary(loan(principal = "100000"), pays, today)
        assertEquals(bd("80000.00"), a.principalOutstanding)
        assertEquals(bd("100000.00"), b.principalOutstanding)
        // ดอกงวดละ 10,000 แต่จ่ายไว้ 8,000 → ทุกงวดที่จ่ายแล้วค้างงวดละ 2,000
        assertTrue(b.overdueAmount > a.overdueAmount)
        assertEquals(bd("10000.00"), b.overdueAmount - a.overdueAmount)
    }

    @Test fun editPaymentAmountChangesBalance() {
        val pays = (1..5).map { pay("P$it", it, "8000") }
        val edited = pays.map { if (it.id == "P3") it.copy(amount = bd("5000")) else it }
        val a = Calc.summary(loan(), pays, today).outstanding
        val b = Calc.summary(loan(), edited, today).outstanding
        assertEquals(bd("3000.00"), b - a)
    }

    @Test fun deletedLoanTrashKeepsPayments() {
        val pays = (1..3).map { pay("P$it", it, "8000") }
        val o = Json.loan(loan()).put("_payments", org.json.JSONArray().apply { pays.forEach { put(Json.payment(it)) } })
        val back = JSONObject(o.toString())
        assertEquals(loan(), Json.loanOf(back))
        val a = back.getJSONArray("_payments")
        assertEquals(3, a.length())
        assertEquals(pays[1], Json.paymentOf(a.getJSONObject(1)))
    }

    @Test fun debtorTrashStillReadsAsDebtor() {
        val d = Debtor("D1", "ทดสอบ", "", "", "", "", "", "", "", "ph.jpg", 1L)
        val o = Json.debtor(d).put("_loans", org.json.JSONArray().put(Json.loan(loan())))
        assertEquals(d, Json.debtorOf(JSONObject(o.toString())))
    }

    @Test fun atOnDayKeepsTimeOfDay() {
        val z = ZoneId.systemDefault()
        val old = LocalDate.of(2025, 3, 5).atTime(14, 30).atZone(z).toInstant().toEpochMilli()
        val moved = atOnDay(LocalDate.of(2025, 2, 1).toEpochDay(), old)
        val t = Instant.ofEpochMilli(moved).atZone(z)
        assertEquals(LocalDate.of(2025, 2, 1), t.toLocalDate())
        assertEquals(14, t.hour); assertEquals(30, t.minute)
    }
}
