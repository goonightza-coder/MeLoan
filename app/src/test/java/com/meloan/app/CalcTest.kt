package com.meloan.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneId

class CalcTest {
    private fun bd(s: String) = BigDecimal(s)
    private val start = LocalDate.of(2025, 9, 25).toEpochDay()

    private fun loan(p: String = "40000", rate: String = "5", method: Int = 0, n: Int = 8, fee: String = "0", pen: String = "2", freq: Int = 0) =
        Loan("L1", "D1", bd(p), bd(rate), method, n, freq, start, bd(fee), bd(pen), "", 0L)

    private fun pay(no: Int, amount: String, pen: String, day: Long, id: String = "P$no$day") =
        Payment(id, "L1", no, bd(amount), bd(pen), LocalDate.ofEpochDay(day).atStartOfDay(ZoneId.systemDefault()).plusHours(12).toInstant().toEpochMilli(),
            "cash", "", "owner", "RC-1", false)

    @Test fun flatScheduleTotals() {
        val s = Calc.schedule(loan())
        assertEquals(8, s.size)
        assertEquals(bd("40000.00"), s.fold(Calc.ZERO) { a, i -> a + i.principal })
        assertEquals(bd("2000.00"), s[0].interest)
        assertEquals(bd("56000.00"), s.fold(Calc.ZERO) { a, i -> a + i.amount })
    }

    @Test fun feeGoesOnFirstInstallmentOnly() {
        val s = Calc.schedule(loan(fee = "500"))
        assertEquals(bd("7500.00"), s[0].amount)
        assertEquals(bd("7000.00"), s[1].amount)
    }

    @Test fun roundingPutsRemainderOnLastInstallment() {
        val s = Calc.schedule(loan(p = "10000", rate = "0", n = 3))
        assertEquals(bd("3333.33"), s[0].principal)
        assertEquals(bd("3333.33"), s[1].principal)
        assertEquals(bd("3333.34"), s[2].principal)
    }

    @Test fun reducingBalancePrincipalSumsToLoan() {
        val s = Calc.schedule(loan(method = 1, rate = "3", n = 12))
        assertEquals(bd("40000.00"), s.fold(Calc.ZERO) { a, i -> a + i.principal })
        assertTrue(s.all { it.principal.signum() > 0 })
        // ดอกเบี้ยงวดแรก = 40000 x 3% = 1200
        assertEquals(bd("1200.00"), s[0].interest)
        // ผ่อนเท่ากันโดยประมาณ (งวดสุดท้ายต่างได้ไม่เกิน 1 บาท)
        assertTrue((s[0].amount - s[11].amount).abs() < bd("1.00"))
    }

    @Test fun reducingWithZeroRateEqualsFlatZero() {
        val s = Calc.schedule(loan(method = 1, rate = "0", n = 4, p = "1000"))
        assertEquals(bd("250.00"), s[0].amount)
        assertEquals(bd("1000.00"), s.fold(Calc.ZERO) { a, i -> a + i.amount })
    }

    @Test fun monthlyAndWeeklyDueDates() {
        val m = Calc.schedule(loan())
        assertEquals(LocalDate.of(2025, 10, 25).toEpochDay(), m[0].due)
        val w = Calc.schedule(loan(freq = 1))
        assertEquals(start + 7, w[0].due)
        assertEquals(start + 14, w[1].due)
    }

    @Test fun penaltyIsDisabledButOverdueStatusRemains() {
        val l = loan(p = "5000", rate = "10", n = 1)           // งวดเดียว 5000 + 500 = 5500
        val due = Calc.schedule(l)[0].due
        val st = Calc.states(l, emptyList(), due + 3)[0]
        assertEquals(bd("5500.00"), st.unpaid)
        assertEquals(3, st.daysOverdue)
        assertEquals(bd("0.00"), st.penaltyDue)      // ปิดค่าปรับแล้ว (รุ่น 1.6)
        assertEquals(3, st.kind)
    }

    @Test fun noPenaltyBeforeOrOnDueDate() {
        val l = loan(n = 1)
        val due = Calc.schedule(l)[0].due
        assertEquals(bd("0.00"), Calc.states(l, emptyList(), due)[0].penaltyDue)
        assertEquals(2, Calc.states(l, emptyList(), due)[0].kind)
        assertEquals(1, Calc.states(l, emptyList(), due - 1)[0].kind)
    }

    @Test fun paidInstallmentAndPenaltySettled() {
        val l = loan(p = "5000", rate = "10", n = 1)
        val due = Calc.schedule(l)[0].due
        // จ่ายช้า 1 วัน: ค่าปรับ 110 + ค่างวด 5500
        val st = Calc.states(l, listOf(pay(1, "5610", "110", due + 1)), due + 5)[0]
        assertTrue(st.isPaid)
        assertEquals(0, st.daysOverdue)
        assertEquals(bd("110.00"), st.penaltyPaid)      // ค่าปรับที่เคยรับไว้ในรายการเก่ายังนับ
        assertEquals(bd("0.00"), st.penaltyDue)
        assertEquals(0, st.kind)
    }

    @Test fun partialPaymentLeavesRemainderWithoutPenalty() {
        val l = loan(p = "5000", rate = "10", n = 1)           // 5500
        val due = Calc.schedule(l)[0].due
        // วันที่ครบ+1 จ่ายค่างวด 2500 (ค่าปรับค้างถึงตอนนั้น 110 ยังไม่จ่าย) แล้วถึงครบ+3
        val st = Calc.states(l, listOf(pay(1, "2500", "0", due + 1)), due + 3)[0]
        assertEquals(bd("3000.00"), st.unpaid)
        assertTrue(st.partial)
        assertEquals(bd("0.00"), st.penaltyDue)
    }

    @Test fun voidedPaymentIsIgnored() {
        val l = loan(n = 1)
        val due = Calc.schedule(l)[0].due
        val p = pay(1, "7000", "0", due).copy(voided = true)
        assertEquals(Calc.schedule(l)[0].amount, Calc.states(l, listOf(p), due)[0].unpaid)
    }

    @Test fun summaryAndStats() {
        val l = loan(p = "5000", rate = "10", n = 2)           // 2 งวด งวดละ 2500 + 500 = 3000
        val sched = Calc.schedule(l)
        val pays = listOf(pay(1, "3000", "0", sched[0].due))
        val today = sched[1].due + 2
        val s = Calc.summary(l, pays, today)
        assertEquals(bd("6000.00"), s.total)
        assertEquals(bd("3000.00"), s.received)
        assertEquals(bd("3000.00"), s.outstanding)
        assertEquals(bd("3000.00"), s.overdueAmount)
        assertEquals(2, s.maxDaysOverdue)
        assertEquals(bd("2500.00"), s.principalOutstanding)
        val st = Calc.stats(listOf(l), pays, today)
        assertEquals(1, st.overdueCount)
        assertEquals(bd("5000.00"), st.lent)
        assertEquals(bd("1000.00"), st.interestExpected)
    }

    @Test fun riskLevels() {
        assertEquals(0, Calc.risk(0)); assertEquals(1, Calc.risk(1)); assertEquals(1, Calc.risk(7))
        assertEquals(2, Calc.risk(8)); assertEquals(2, Calc.risk(30)); assertEquals(3, Calc.risk(31))
    }

    @Test fun annualRateForLegalWarning() {
        assertEquals(0, bd("60").compareTo(Calc.annualPct(bd("5"), 0)))
        assertEquals(0, bd("51.4284").compareTo(Calc.annualPct(bd("1"), 1)))
    }

    @Test fun parseMoney() {
        assertEquals(bd("1234.50"), Calc.parseMoney("1,234.5"))
        assertEquals(null, Calc.parseMoney("abc"))
        assertEquals(null, Calc.parseMoney(""))
    }

    @Test fun jsonRoundTrip() {
        val l = loan(fee = "500")
        val l2 = Json.loanOf(Json.loan(l))
        assertEquals(l, l2)
        val p = pay(1, "123.45", "10.00", start)
        assertEquals(p, Json.paymentOf(Json.payment(p)))
        val c = Collateral("C1", "D1", "L1", "รถยนต์", "Altis", "1กก-1234", bd("450000"), "held", listOf("a.jpg", "b.jpg"), 5L)
        assertEquals(c, Json.collateralOf(Json.collateral(c)))
        val d = Debtor("D1", "สุภาวดี", "081", "addr", "1234567890123", "ค้าขาย", "30000", "", "", "p.jpg", 9L)
        assertEquals(d, Json.debtorOf(Json.debtor(d)))
    }

    @Test fun interestOnlyPrincipalAtEnd() {
        val l = loan(p = "10000", rate = "5", method = 2, n = 3)
        val sc = Calc.schedule(l)
        assertEquals(bd("500.00"), sc[0].amount); assertEquals(bd("500.00"), sc[1].amount)
        assertEquals(bd("10500.00"), sc[2].amount)
        assertEquals(bd("10000.00"), sc.fold(Calc.ZERO) { a, i -> a + i.principal })
    }

    @Test fun interestOnlyUpfrontDeduction() {
        val l = loan(p = "10000", rate = "5", method = 2, n = 3).copy(upfront = true)
        val sc = Calc.schedule(l)
        assertEquals(bd("0.00"), sc[0].amount); assertEquals(bd("500.00"), sc[1].amount)
        assertEquals(bd("500.00"), Calc.upfrontInterest(l)); assertEquals(bd("9500.00"), Calc.netDisbursed(l))
        assertEquals(bd("0.00"), Calc.upfrontInterest(l.copy(upfront = false)))
    }

    @Test fun dailyFrequency() {
        val l = loan(n = 3, freq = 2)
        val sc = Calc.schedule(l)
        assertEquals(start + 1, sc[0].due); assertEquals(start + 3, sc[2].due)
    }

    @Test fun capitalAvailable() {
        val list = listOf(CapitalEntry("1", 0L, bd("100000"), ""), CapitalEntry("2", 1L, bd("-10000"), ""), CapitalEntry("3", 2L, bd("5000.50"), ""))
        assertEquals(bd("95000.50"), Calc.capitalTotal(list))
        assertEquals(bd("85000.50"), Calc.available(Calc.capitalTotal(list), bd("10000")))
        assertEquals(bd("-10000.00"), Calc.available(Calc.ZERO, bd("10000")))
    }

    @Test fun capitalJsonRoundTrip() {
        val c = CapitalEntry("c1", 5L, bd("-1234.56"), "ถอน")
        assertEquals(c, Json.capitalOf(Json.capital(c)))
    }

    @Test fun profitInterestProRataAndUpfront() {
        val l = loan(p = "10000", rate = "5", method = 2, n = 3)            // 500,500,10500 ดอกงวดละ 500
        assertEquals(bd("0.00"), Calc.profitInterest(listOf(l), emptyList(), start + 400))
        val paid = listOf(pay(1, "500", "0", start + 30))
        assertEquals(bd("500.00"), Calc.profitInterest(listOf(l), paid, start + 400))
        val half = listOf(pay(3, "5250", "0", start + 100))                 // จ่ายครึ่งงวดสุดท้าย 10500 -> ดอก 250
        assertEquals(bd("250.00"), Calc.profitInterest(listOf(l), half, start + 400))
        val up = l.copy(upfront = true)                                     // หักดอกงวดแรก 500 ตอนปล่อย
        assertEquals(bd("500.00"), Calc.profitInterest(listOf(up), emptyList(), start + 400))
    }

    @Test fun profitRemainingAndCapitalKinds() {
        val l = loan(p = "10000", rate = "5", method = 2, n = 3)
        val list = listOf(CapitalEntry("1", 0L, bd("100000"), ""), CapitalEntry("2", 1L, bd("-200"), "", 1))
        assertEquals(bd("100000.00"), Calc.capitalTotal(list))
        assertEquals(bd("200.00"), Calc.profitWithdrawn(list))
        assertEquals(bd("300.00"), Calc.profitRemaining(listOf(l), listOf(pay(1, "500", "0", start + 30)), list))
    }

    @Test fun monthInterestSplit() {
        val l = loan(p = "10000", rate = "5", method = 2, n = 3)            // ครบ start+1,2,3 เดือน
        val today = Calc.schedule(l)[0].due
        assertEquals(bd("500.00"), Calc.monthInterest(listOf(l), emptyList(), today).pending)
        val m = Calc.monthInterest(listOf(l), listOf(pay(1, "500", "0", today)), today)
        assertEquals(bd("500.00"), m.collected); assertEquals(bd("0.00"), m.pending)
    }

    // ครบ 25 ต.ค. / 25 พ.ย. (งวดละ 500) / 25 ธ.ค. (10,500)
    @Test fun monthDuesIncludesArrearsFromEarlierMonths() {
        val l = loan(p = "10000", rate = "5", method = 2, n = 3)
        val nov = java.time.YearMonth.of(2025, 11)
        val today = LocalDate.of(2025, 11, 26).toEpochDay()
        val m = Calc.monthDues(listOf(l), emptyList(), nov, today).single()
        assertEquals(bd("500.00"), m.amount); assertEquals(bd("1000.00"), m.overdue)
        assertEquals(32, m.lateDays); assertTrue(!m.done)
        // จ่ายงวดเดือนนี้แล้วแต่ยังค้างเดือนก่อน: ยังไม่เรียบร้อย
        val late = Calc.monthDues(listOf(l), listOf(pay(2, "500", "0", today)), nov, today).single()
        assertEquals(bd("500.00"), late.paid); assertEquals(bd("500.00"), late.overdue); assertTrue(!late.done)
        val ok = Calc.monthDues(listOf(l), listOf(pay(1, "500", "0", today), pay(2, "500", "0", today)), nov, today).single()
        assertTrue(ok.done); assertEquals(bd("500.00"), ok.interestPaid)
        assertTrue(Calc.monthDues(listOf(l), emptyList(), java.time.YearMonth.of(2025, 9), start).isEmpty())
    }

    @Test fun monthDuesOtherMonthsShowOnlyTheirOwnArrears() {
        val l = loan(p = "10000", rate = "5", method = 2, n = 5)
        val today = LocalDate.of(2025, 12, 26).toEpochDay()   // ค้าง ต.ค. พ.ย. ธ.ค.
        assertEquals(bd("500.00"), Calc.monthDues(listOf(l), emptyList(), java.time.YearMonth.of(2025, 11), today).single().overdue)
        assertEquals(bd("1500.00"), Calc.monthDues(listOf(l), emptyList(), java.time.YearMonth.of(2025, 12), today).single().overdue)
        assertEquals(0, Calc.monthDues(listOf(l), emptyList(), java.time.YearMonth.of(2026, 1), today).single().overdue.signum())
    }

    @Test fun moneyReceivedThisMonthCountsEvenForOldInstallments() {
        val l = loan(p = "10000", rate = "5", method = 2, n = 5); val nov = java.time.YearMonth.of(2025, 11)
        val ps = listOf(pay(1, "500", "0", LocalDate.of(2025, 11, 26).toEpochDay()))   // งวด ต.ค. จ่ายใน พ.ย.
        assertEquals(bd("500.00"), Calc.receivedInMonth(ps, nov).setScale(2)); assertEquals(bd("500.00"), Calc.interestReceivedInMonth(listOf(l), ps, nov))
        assertEquals(0, Calc.receivedInMonth(ps, nov.minusMonths(1)).signum())
    }

    @Test fun openLoanPaidAheadKeepsMoneyInSchedule() {
        val l = loan(p = "10000", rate = "5", method = 2).copy(openEnded = true); val today = start + 1
        val ps = listOf(pay(1, "500", "0", today), pay(2, "500", "0", today), pay(3, "500", "0", today))
        val s = Calc.summary(l, ps, today)
        assertEquals(bd("1500.00"), s.received.setScale(2)); assertEquals(4, s.nextUnpaid!!.inst.no)
        assertEquals(bd("10000.00"), s.outstanding.setScale(2)); assertTrue(!s.closed)
    }

    @Test fun editedReceiptCannotExceedInstallment() {
        val l = loan(p = "10000", rate = "5", method = 2, n = 5)
        val a = pay(1, "300", "0", start + 30, "A"); val b = pay(1, "100", "0", start + 31, "B")
        assertEquals(bd("400.00"), Calc.roomFor(l, listOf(a, b), a, 1)!!.setScale(2)); assertEquals(bd("500.00"), Calc.roomFor(l, listOf(a, b), a, 2)!!.setScale(2))
        assertEquals(null, Calc.roomFor(l, listOf(a, b), a, 9))
    }

    @Test fun upfrontInterestWorksForFlatLoan() {
        val l = loan(p = "50000", rate = "5", method = 0, n = 10).copy(upfront = true)
        val st = Calc.schedule(l)
        assertEquals(bd("47500.00"), Calc.netDisbursed(l))
        assertEquals(bd("5000.00"), st[0].amount); assertEquals(bd("7500.00"), st[1].amount); assertEquals(bd("7500.00"), st[9].amount)
        assertEquals(bd("25000.00"), st.fold(Calc.ZERO) { a, i -> a + i.interest } + Calc.upfrontInterest(l))
        assertEquals(bd("50000.00"), Calc.netDisbursed(l.copy(upfront = false)))
    }

    @Test fun upfrontInterestWorksForReducingLoan() {
        val l = loan(p = "50000", rate = "5", method = 1, n = 10)
        val a = Calc.schedule(l); val b = Calc.schedule(l.copy(upfront = true))
        assertEquals(bd("2500.00"), a[0].interest); assertEquals(0, b[0].interest.signum())
        assertEquals(a.map { it.principal }, b.map { it.principal }); assertEquals(a.drop(1), b.drop(1))
        assertEquals(bd("50000.00"), b.fold(Calc.ZERO) { x, i -> x + i.principal })
    }

    @Test fun monthDuesPartialPaymentIsNotCollectedInterest() {
        val l = loan(p = "10000", rate = "5", method = 2, n = 3)
        val today = LocalDate.of(2025, 11, 20).toEpochDay()
        val m = Calc.monthDues(listOf(l), listOf(pay(1, "500", "0", start + 30), pay(2, "200", "0", today)), java.time.YearMonth.of(2025, 11), today).single()
        assertEquals(bd("200.00"), m.paid); assertEquals(bd("300.00"), m.unpaid)
        assertEquals(0, m.interestPaid.signum()); assertEquals(0, m.overdue.signum()); assertTrue(!m.done)
    }

    @Test fun monthDuesCoversWholeMonthForOpenEndedWeekly() {
        val l = loan(p = "10000", rate = "1", method = 2, freq = 1).copy(openEnded = true)
        val m = Calc.monthDues(listOf(l), emptyList(), java.time.YearMonth.of(2025, 10), LocalDate.of(2025, 10, 1).toEpochDay()).single()
        assertEquals(5, m.items.size); assertEquals(bd("500.00"), m.interest)   // 2 9 16 23 30 ต.ค.
        assertEquals(0, m.overdue.signum())
    }

    @Test fun monthlyRateConversion() {
        assertEquals(0, bd("0.1").compareTo(Calc.periodRate(bd("3"), 2)))
        assertEquals(0, bd("0.7").compareTo(Calc.periodRate(bd("3"), 1)))
        assertEquals(0, bd("3").compareTo(Calc.periodRate(bd("3"), 0)))
        assertEquals(0, bd("3").compareTo(Calc.monthlyRate(Calc.periodRate(bd("3"), 2), 2)))
        assertEquals(0, bd("3.5").compareTo(Calc.monthlyRate(Calc.periodRate(bd("3.5"), 2), 2)))
        assertEquals(0, bd("3").compareTo(Calc.monthlyRate(Calc.periodRate(bd("3"), 1), 1)))
    }

    @Test fun dailyInterestOnlyThreePercentMonth() {
        val l = loan(p = "10000", rate = Calc.periodRate(bd("3"), 2).toPlainString(), method = 2, n = 30, freq = 2)
        val sc = Calc.schedule(l)
        assertEquals(bd("10.00"), sc[0].amount)
        assertEquals(bd("300.00"), sc.fold(Calc.ZERO) { a, i -> a + i.interest })
        assertEquals(bd("10010.00"), sc[29].amount)
    }

    @Test fun demoDataIsTaggedAndHasEveryStatus() {
        val today = LocalDate.of(2026, 11, 28).toEpochDay()
        val d = Demo.build(today)
        assertTrue(d.debtors.all { it.id.startsWith("demo-") })
        assertTrue(d.loans.all { it.id.startsWith("demo-") && it.debtorId.startsWith("demo-") })
        assertTrue(d.payments.all { it.id.startsWith("demo-") && it.loanId.startsWith("demo-") })
        assertTrue(d.collaterals.all { it.id.startsWith("demo-") })
        assertTrue(d.capital.all { it.id.startsWith("demo-") })
        val sums = d.loans.map { Calc.summary(it, d.payments, today) }
        assertTrue(sums.any { it.closed })
        assertTrue(sums.any { s -> s.states.any { it.kind == 2 } })
        assertTrue(sums.any { s -> s.states.any { it.kind == 3 } })
        assertTrue(sums.any { s -> s.states.any { it.partial } })
        assertTrue(Calc.capitalTotal(d.capital) > sums.fold(Calc.ZERO) { a, s -> a + s.principalOutstanding })
    }

    @Test fun ledgerSplitsInAndOutAndSkipsVoided() {
        val l = loan(p = "10000", rate = "3", method = 2, n = 3).copy(upfront = true)
        val p1 = pay(2, "300", "0", start + 30)
        val p2 = pay(3, "999", "0", start + 60).copy(voided = true)
        val caps = listOf(CapitalEntry("c1", 1L, bd("50000"), "", 0), CapitalEntry("c2", 2L, bd("-1000"), "", 1))
        val led = Calc.ledger(listOf(l), listOf(p1, p2), caps)
        assertEquals(5, led.size)
        assertEquals(bd("50300.00"), Calc.ledgerIn(led))
        assertEquals(bd("10000.00") - bd("300.00") + bd("1000.00"), Calc.ledgerOut(led))
        assertEquals(setOf(0, 1, 2, 4), led.map { it.kind }.toSet())
    }

    @Test fun profitPerDebtorSumsToTotalAndEventsMatch() {
        val today = LocalDate.of(2026, 11, 28).toEpochDay()
        val d = Demo.build(today)
        val total = Calc.profitInterest(d.loans, d.payments, today)
        val byDebtor = d.debtors.fold(Calc.ZERO) { a, db -> a + d.loans.filter { it.debtorId == db.id }.fold(Calc.ZERO) { b, l -> b + Calc.profitOfLoan(l, d.payments) } }
        assertEquals(total, byDebtor)
        assertTrue(total.signum() > 0)
        d.loans.forEach { l -> assertEquals(Calc.profitOfLoan(l, d.payments), Calc.profitEvents(l, d.payments).fold(Calc.ZERO) { a, e -> a + e.amount }) }
    }

    @Test fun profitIgnoresVoidedAndCountsUpfrontOnLoanDay() {
        val l = loan(p = "10000", rate = "5", method = 2, n = 3).copy(upfront = true)
        val ev = Calc.profitEvents(l, listOf(pay(2, "500", "0", start + 60), pay(3, "999", "0", start + 90).copy(voided = true)))
        assertEquals(2, ev.size)
        assertEquals(start, ev[0].day); assertEquals(bd("500.00"), ev[0].amount)
        assertEquals(bd("500.00"), ev[1].amount)
    }

    @Test fun expensesReduceProfitOrCapitalAndShowInLedger() {
        val l = loan(p = "10000", rate = "5", method = 2, n = 3).copy(upfront = true)
        val pays = listOf(pay(2, "500", "0", start + 30))
        val caps = listOf(CapitalEntry("c1", 1L, bd("50000"), "", 0))
        val exps = listOf(
            Expense("e1", 10L, bd("200"), "ค่าน้ำมัน", "", 0),
            Expense("e2", 11L, bd("300"), "ค่าจ้าง", "", 1),
            Expense("e3", 12L, bd("999"), "อื่นๆ", "", 0, voided = true))
        assertEquals(bd("49700.00"), Calc.capitalTotal(caps, exps))
        assertEquals(bd("200.00"), Calc.profitWithdrawn(caps, exps))
        assertEquals(bd("800.00"), Calc.profitRemaining(listOf(l), pays, caps, exps))
        assertEquals(bd("500.00"), Calc.expenseSum(exps))
        val led = Calc.ledger(listOf(l), pays, caps, exps)
        assertEquals(3, led.count { it.kind == 5 })
        assertEquals(bd("10000.00") - bd("500.00") + bd("500"), Calc.ledgerOut(led))
        // ไม่ส่งรายจ่าย = ค่าเดิม
        assertEquals(bd("50000.00"), Calc.capitalTotal(caps))
    }

    private fun openLoan(upfront: Boolean = false) =
        Loan("L1", "D1", bd("10000"), bd("3"), 2, 0, 0, start, bd("0"), bd("0"), "", 0L, upfront, true)

    private fun ret(amount: String, day: Long, id: String = "R$day") =
        Payment(id, "L1", 0, bd(amount), bd("0"), LocalDate.ofEpochDay(day).atStartOfDay(ZoneId.systemDefault()).plusHours(12).toInstant().toEpochMilli(),
            "cash", "", "owner", "RC-R", false, true)

    @Test fun openEndedInterestEveryPeriodUntilPrincipalReturned() {
        val l = openLoan()
        val today = LocalDate.of(2026, 1, 1).toEpochDay()
        val sch = Calc.schedule(l, emptyList(), today)
        assertTrue(sch.size >= 4)
        sch.forEach { assertEquals(bd("300.00"), it.interest); assertEquals(bd("0"), it.principal.setScale(0)) }
        assertTrue(sch.last().due > today)
    }

    @Test fun openEndedPartialReturnLowersLaterInterest() {
        val l = openLoan()
        val r = ret("4000", LocalDate.of(2025, 10, 30).toEpochDay())
        val sch = Calc.schedule(l, listOf(r), LocalDate.of(2026, 1, 1).toEpochDay())
        assertEquals(bd("300.00"), sch[0].interest)
        assertEquals(bd("300.00"), sch[1].interest)
        assertEquals(bd("180.00"), sch[2].interest)
        assertEquals(bd("6000.00"), Calc.openLeft(l, listOf(r)))
    }

    @Test fun openEndedClosesOnlyWhenPrincipalGone() {
        val l = openLoan()
        val today = LocalDate.of(2026, 1, 1).toEpochDay()
        val r1 = ret("4000", LocalDate.of(2025, 10, 30).toEpochDay())
        assertEquals(null, Calc.closedDay(l, listOf(r1)))
        val r2 = ret("6000", LocalDate.of(2025, 11, 30).toEpochDay())
        assertEquals(LocalDate.of(2025, 11, 30).toEpochDay(), Calc.closedDay(l, listOf(r1, r2)))
        val sch = Calc.schedule(l, listOf(r1, r2), today)
        assertTrue(sch.last().due >= LocalDate.of(2025, 11, 30).toEpochDay())
        assertTrue(sch.size < 6)
    }

    @Test fun openEndedUpfrontFirstInterestIsZero() {
        val sch = Calc.schedule(openLoan(true), emptyList(), LocalDate.of(2026, 1, 1).toEpochDay())
        assertEquals(bd("0.00"), sch[0].interest)
        assertEquals(bd("300.00"), sch[1].interest)
    }

    @Test fun walletBalancesFollowLedgerAndTransfers() {
        val ws = listOf(Wallet("w-cash", "เงินสด", 0, "", "", 0L), Wallet("b1", "กสิกร", 1, "", "", 0L))
        val l = loan(p = "10000").copy(wallet = "b1")
        val caps = listOf(CapitalEntry("C1", 0L, bd("50000"), "", 0))
        val pays = listOf(pay(1, "1750", "0", start + 31).copy(wallet = "b1"))
        val exps = listOf(Expense("E1", 0L, bd("300"), "ค่าน้ำมัน", "", 0))
        val trs = listOf(Transfer("T1", 0L, "w-cash", "b1", bd("20000"), ""), Transfer("T2", 0L, "b1", "w-cash", bd("999"), "", voided = true))
        val led = Calc.ledger(listOf(l), pays, caps, exps)
        val m = Calc.walletBalances(ws, led, trs)
        assertEquals(bd("29700"), m["w-cash"]!!.setScale(0))
        assertEquals(bd("11750"), m["b1"]!!.setScale(0))
        val sumLed = led.filter { !it.voided }.fold(BigDecimal.ZERO) { a, i -> a + i.amount }
        assertEquals(sumLed.setScale(2), (m["w-cash"]!! + m["b1"]!!).setScale(2))
    }

    // ---------------------------------------------------------------- ปิดสัญญา
    private fun due(k: Int) = LocalDate.of(2025, 9, 25).plusMonths(k.toLong()).toEpochDay()
    private fun plan2pays(parts: List<Calc.ClosePart>, day: Long) = parts.mapIndexed { i, p ->
        if (p.principalPay) ret(p.amount.toPlainString(), day, "C$i") else pay(p.instNo, p.amount.toPlainString(), "0", day, "C$i")
    }

    @Test fun payoffEarlyDropsFutureInterest() {
        val l = loan()
        val pays = listOf(pay(1, "7000", "0", due(1)))
        val po = Calc.payoff(l, pays, due(2))
        assertEquals(bd("37000.00"), po.total)
        assertEquals(bd("35000.00"), po.principal)
        assertEquals(bd("2000.00"), po.interest)
        assertEquals(Calc.CLOSE_NO, po.parts.last().instNo)
    }

    @Test fun closeFullPaymentEndsLoanWithoutLoss() {
        val l0 = loan(); val day = due(2)
        val pays = listOf(pay(1, "7000", "0", due(1)))
        val all = pays + plan2pays(Calc.closePlan(l0, pays, day, bd("37000.00")), day)
        val l = l0.copy(closedDay = day)
        val s = Calc.summary(l, all, day + 30)
        assertTrue(s.closed)
        assertEquals(Calc.ZERO, s.outstanding)
        assertEquals(Calc.ZERO, s.principalOutstanding)
        assertEquals(Calc.ZERO, Calc.writeOffLoss(l, all))
        assertEquals(bd("4000.00"), Calc.profitOfLoan(l, all))
        assertEquals(bd("44000.00"), s.received)
    }

    @Test fun closeWriteDownCountsPrincipalLoss() {
        val l0 = loan(); val day = due(2)
        val pays = listOf(pay(1, "7000", "0", due(1)))
        val plan = Calc.closePlan(l0, pays, day, bd("20000"))
        assertEquals(bd("7000.00"), plan[0].amount)
        assertEquals(bd("13000.00"), plan[1].amount.setScale(2))
        val all = pays + plan2pays(plan, day)
        val l = l0.copy(closedDay = day, closeMode = 1)
        val s = Calc.summary(l, all, day + 30)
        assertTrue(s.closed)
        assertEquals(Calc.ZERO, s.outstanding)
        assertEquals(0, s.states.count { it.kind == 3 })
        assertEquals(bd("17000.00"), Calc.writeOffLoss(l, all))
        assertEquals(bd("-13000.00"), Calc.profitOfLoan(l, all))
    }

    @Test fun closeOpenEndedKeepsOnlyDueInterest() {
        val l0 = openLoan(); val day = LocalDate.of(2025, 12, 10).toEpochDay()
        val po = Calc.payoff(l0, emptyList(), day)
        assertEquals(bd("10600.00"), po.total)
        assertEquals(bd("10000.00"), po.principal)
        val all = plan2pays(Calc.closePlan(l0, emptyList(), day, po.total), day)
        val l = l0.copy(closedDay = day)
        val s = Calc.summary(l, all, LocalDate.of(2026, 3, 1).toEpochDay())
        assertEquals(2, s.states.size)
        assertTrue(s.closed)
        assertEquals(Calc.ZERO, s.outstanding)
        assertEquals(bd("600.00"), Calc.profitOfLoan(l, all))
    }

    @Test fun closeBeforeFirstDueIsPrincipalOnly() {
        val l = loan()
        val po = Calc.payoff(l, emptyList(), start + 5)
        assertEquals(bd("40000.00"), po.total)
        assertEquals(Calc.ZERO, po.interest)
    }

    @Test fun minCloseDayRespectsPrepaidInstallment() {
        val l = loan()
        val pays = listOf(pay(3, "7000", "0", due(1)))
        assertEquals(due(3), Calc.minCloseDay(l, pays))
        assertEquals(start, Calc.minCloseDay(l, emptyList()))
    }

    @Test fun overdueInterestCountsOnlyInterestOfLateInstallments() {
        val l = loan()
        val pays = listOf(pay(1, "3500", "0", due(1)))
        val s = Calc.summary(l, pays, due(2) + 1)
        // งวด 1 ค้างครึ่งหนึ่ง (ดอก 1000) + งวด 2 ค้างทั้งงวด (ดอก 2000)
        assertEquals(bd("3000.00"), Calc.overdueInterest(s))
    }
}
