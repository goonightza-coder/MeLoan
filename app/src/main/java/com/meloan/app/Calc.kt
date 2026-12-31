package com.meloan.app

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** การคำนวณเงินทั้งหมดใช้ BigDecimal ปัด half-up ที่ 2 ตำแหน่ง ห้ามใช้ Double กับเงิน */
object Calc {
    private val MC = MathContext(30, RoundingMode.HALF_UP)
    private val HUNDRED = BigDecimal(100)
    val ZERO: BigDecimal = BigDecimal.ZERO.setScale(2)
    /** เลขงวดพิเศษของ "เงินต้นที่เหลือตอนปิดสัญญาก่อนกำหนด" */
    const val CLOSE_NO = 999

    fun r2(x: BigDecimal): BigDecimal = x.setScale(2, RoundingMode.HALF_UP)

    data class Inst(val no: Int, val due: Long, val principal: BigDecimal, val interest: BigDecimal, val fee: BigDecimal) {
        val amount: BigDecimal get() = principal + interest + fee
    }

    fun dueDay(l: Loan, k: Int): Long {
        val s = LocalDate.ofEpochDay(l.startDay)
        return (when (l.freq) { 2 -> s.plusDays(k.toLong()); 1 -> s.plusWeeks(k.toLong()); else -> s.plusMonths(k.toLong()) }).toEpochDay()
    }

    /** ตารางงวด: งวดที่ 1 รวมค่าธรรมเนียมไว้ด้วย ผลรวมเงินต้นของทุกงวดเท่ากับเงินต้นเป๊ะ */
    /** รายการคืนต้นของสัญญาไม่กำหนดงวด */
    fun returnsOf(l: Loan, pays: List<Payment>): List<Payment> = pays.filter { it.loanId == l.id && !it.voided && it.principalPay }.sortedBy { it.at }
    fun principalReturned(l: Loan, pays: List<Payment>): BigDecimal = returnsOf(l, pays).fold(ZERO) { a, p -> a + p.amount }
    /** ต้นคงเหลือของสัญญาไม่กำหนดงวด */
    fun openLeft(l: Loan, pays: List<Payment>): BigDecimal = (r2(l.principal) - principalReturned(l, pays)).max(ZERO)
    /** วันที่คืนต้นครบ (null = ยังไม่ครบ) */
    fun closedDay(l: Loan, pays: List<Payment>): Long? {
        var left = r2(l.principal)
        for (p in returnsOf(l, pays)) { left -= p.amount; if (left.signum() <= 0) return dayOf(p.at) }
        return null
    }

    /** ตารางงวดของสัญญาไม่กำหนดงวด: ดอกแต่ละงวดคิดจากต้นคงเหลือ ณ ต้นงวด (การคืนต้นกลางงวดมีผลตั้งแต่งวดถัดไป)
     *  สร้างงวดไปจนถึงงวดถัดไปที่ยังไม่ถึงกำหนด (หรือจนถึงงวดที่คืนต้นครบ) */
    private fun openSchedule(l: Loan, pays: List<Payment>, today: Long): List<Inst> {
        val p = r2(l.principal)
        val r = l.ratePct.divide(HUNDRED, MC)
        val rets = returnsOf(l, pays)
        fun balanceAt(day: Long): BigDecimal = (p - rets.filter { dayOf(it.at) <= day }.fold(ZERO) { a, x -> a + x.amount }).max(ZERO)
        val end = closedDay(l, pays)
        var kMax = 1
        if (l.isClosed) { kMax = 0; while (dueDay(l, kMax + 1) <= l.closedDay && kMax < 4000) kMax++ }
        else if (end != null) { while (dueDay(l, kMax) < end && kMax < 4000) kMax++ }
        else { while (dueDay(l, kMax) <= today && kMax < 4000) kMax++ }
        // จ่ายล่วงหน้าไว้แล้ว: ตารางต้องยาวถึงงวดถัดจากงวดที่จ่าย เงินที่รับไว้จะได้ไม่หลุดจากยอด
        if (!l.isClosed && end == null) pays.filter { it.loanId == l.id && !it.voided && !it.principalPay && it.instNo != CLOSE_NO }.maxOfOrNull { it.instNo }?.let { if (it >= kMax) kMax = minOf(it + 1, 4000) }
        // งวดที่รับดอกที่พักไว้ต้องอยู่ในตาราง
        if (!l.isClosed) l.activePauses.maxOfOrNull { it.to + 1 }?.let { if (it > kMax) kMax = minOf(it, 4000) }
        val out = ArrayList<Inst>()
        for (k in 1..kMax) {
            val interest = if (k == 1 && l.upfront) ZERO else r2(balanceAt(dueDay(l, k - 1)).multiply(r, MC))
            out.add(Inst(k, dueDay(l, k), ZERO, interest, if (k == 1) r2(l.fee) else ZERO))
        }
        if (l.isClosed && kMax == 0 && l.fee.signum() > 0) out.add(Inst(CLOSE_NO, l.closedDay, ZERO, ZERO, r2(l.fee)))
        return applyPauses(l, out)
    }

    /** ใส่ผลการพักชำระลงตารางงวด: งวดที่พักเหลือเฉพาะค่าธรรมเนียม ต้นย้ายไปงวดถัดจากช่วงพัก ดอกย้ายไปด้วยถ้าพักแบบคิดดอก ไม่งั้นยกเว้น */
    fun applyPauses(l: Loan, list: List<Inst>): List<Inst> {
        val ps = l.activePauses
        if (ps.isEmpty()) return list
        val out = list.toMutableList()
        for (p in ps.sortedBy { it.from }) {
            var movP = ZERO; var movI = ZERO
            for (i in out.indices) {
                val x = out[i]
                if (x.no != CLOSE_NO && p.covers(x.no)) { movP += x.principal; if (p.withInterest) movI += x.interest; out[i] = x.copy(principal = ZERO, interest = ZERO) }
            }
            if (movP.signum() == 0 && movI.signum() == 0) continue
            val t = out.indexOfFirst { it.no > p.to && ps.none { q -> q.covers(it.no) } }
            if (t >= 0) out[t] = out[t].copy(principal = out[t].principal + movP, interest = out[t].interest + movI)
        }
        return out
    }

    /** งวดนี้อยู่ในช่วงพักชำระไหม */
    fun pauseOf(l: Loan, no: Int): LoanPause? = l.activePauses.firstOrNull { it.covers(no) }
    /** งวดที่รับยอดที่พักไว้ */
    fun pauseTarget(l: Loan, no: Int): LoanPause? = l.activePauses.firstOrNull { it.to + 1 == no }

    /** ตรวจก่อนพักชำระ คืนข้อความผิดพลาด (null = พักได้) */
    fun pauseError(l: Loan, pays: List<Payment>, from: Int, count: Int): String? {
        if (l.isClosed) return "สัญญาปิดแล้ว"
        if (count !in 1..24) return "พักได้ 1-24 งวด"
        if (from < 1) return "งวดไม่ถูกต้อง"
        if (!l.openEnded && from + count - 1 >= l.periods) return "ต้องเหลืออย่างน้อย 1 งวดหลังช่วงพัก"
        val range = from until from + count
        if (l.activePauses.any { p -> range.any { p.covers(it) || it == p.to + 1 } || p.covers(from + count) }) return "ซ้อนกับการพักชำระเดิม"
        val live = pays.filter { it.loanId == l.id && !it.voided && !it.principalPay }
        if (live.any { it.instNo in range }) return "มีการรับเงินในงวดที่จะพักแล้ว"
        return null
    }

    /** ยกเลิกการพักได้เมื่องวดที่รับยอดพักยังไม่มีการรับเงิน */
    fun canCancelPause(l: Loan, pays: List<Payment>, p: LoanPause): Boolean =
        !l.isClosed && pays.none { it.loanId == l.id && !it.voided && !it.principalPay && (it.instNo == p.to + 1 || p.covers(it.instNo)) }

    fun schedule(l: Loan, pays: List<Payment> = emptyList(), today: Long = today()): List<Inst> {
        if (l.openEnded) return openSchedule(l, pays, today)
        val full = applyPauses(l, fullSchedule(l))
        if (!l.isClosed) return full
        // ปิดก่อนกำหนด: เก็บงวดที่ครบไม่เกินวันปิด เงินต้นที่เหลือรวมเป็นงวดปิดสัญญา (ไม่มีดอก)
        val kept = full.filter { it.due <= l.closedDay }
        val rest = r2(l.principal) - kept.fold(ZERO) { a, i -> a + i.principal }
        val fee = if (kept.isEmpty()) r2(l.fee) else ZERO
        return if (rest.signum() > 0 || fee.signum() > 0) kept + Inst(CLOSE_NO, l.closedDay, rest.max(ZERO), ZERO, fee) else kept
    }

    private fun fullSchedule(l: Loan): List<Inst> {
        val n = l.periods.coerceAtLeast(1)
        val p = r2(l.principal)
        val r = l.ratePct.divide(HUNDRED, MC)
        val out = ArrayList<Inst>()
        var balance = p
        if (l.method == 2) {
            // จ่ายแต่ดอกทุกงวด คืนต้นทั้งหมดในงวดสุดท้าย ถ้าหักดอกล่วงหน้า งวดที่ 1 ไม่ต้องจ่ายดอกอีก
            val interestEach = r2(p.multiply(r, MC))
            for (k in 1..n) {
                val prin = if (k == n) p else ZERO
                val interest = if (k == 1 && l.upfront) ZERO else interestEach
                out.add(Inst(k, dueDay(l, k), prin, interest, if (k == 1) r2(l.fee) else ZERO))
            }
        } else if (l.method == 1 && r.signum() > 0) {
            val pow = BigDecimal.ONE.add(r).pow(n, MC)
            val pmt = r2(p.multiply(r, MC).divide(BigDecimal.ONE.subtract(BigDecimal.ONE.divide(pow, MC), MC), MC))
            for (k in 1..n) {
                val interest = r2(balance.multiply(r, MC))
                val prin = if (k == n) balance else (pmt - interest).min(balance)
                out.add(Inst(k, dueDay(l, k), prin, if (k == 1 && l.upfront) ZERO else interest, if (k == 1) r2(l.fee) else ZERO))
                balance -= prin
            }
        } else {
            val each = r2(p.divide(BigDecimal(n), MC))
            val interestEach = if (l.method == 1) ZERO else r2(p.multiply(r, MC))
            for (k in 1..n) {
                val prin = if (k == n) balance else each
                out.add(Inst(k, dueDay(l, k), prin, if (k == 1 && l.upfront) ZERO else interestEach, if (k == 1) r2(l.fee) else ZERO))
                balance -= prin
            }
        }
        return out
    }

    /** เงินทุนสุทธิ = เงินทุนที่ใส่/ถอน - รายจ่ายที่หักจากเงินทุน */
    fun capitalTotal(list: List<CapitalEntry>, exps: List<Expense> = emptyList()): BigDecimal =
        list.filter { it.kind == 0 }.fold(ZERO) { a, c -> a + c.amount } - expenseSum(exps.filter { it.from == 1 })
    /** กำไรที่ออกไปแล้ว (เป็นจำนวนบวก) = ถอนกำไร + รายจ่ายที่หักจากกำไร */
    fun profitWithdrawn(list: List<CapitalEntry>, exps: List<Expense> = emptyList()): BigDecimal =
        list.filter { it.kind == 1 }.fold(ZERO) { a, c -> a - c.amount } + expenseSum(exps.filter { it.from == 0 })

    /** ยอดรายจ่ายรวม (ไม่นับรายการที่ยกเลิก) */
    fun expenseSum(exps: List<Expense>): BigDecimal = exps.filter { !it.voided }.fold(ZERO) { a, e -> a + e.amount }
    fun expensesOfMonth(exps: List<Expense>, ym: java.time.YearMonth): List<Expense> =
        exps.filter { !it.voided && java.time.YearMonth.from(LocalDate.ofEpochDay(dayOf(it.at))) == ym }
    /** กำไรดอกเบี้ยที่เก็บได้ในเดือน ym (ก่อนหักรายจ่าย) */
    fun profitOfMonth(loans: List<Loan>, pays: List<Payment>, ym: java.time.YearMonth): BigDecimal =
        loans.flatMap { profitEvents(it, pays) }.filter { java.time.YearMonth.from(LocalDate.ofEpochDay(it.day)) == ym }.fold(ZERO) { a, e -> a + e.amount }

    /** กำไรดอกเบี้ยที่เก็บได้แล้ว = ดอกที่หักล่วงหน้าตอนปล่อย + ดอกในเงินงวดที่รับมา (แบ่งตามสัดส่วนของงวด) ไม่รวมค่าธรรมเนียมและค่าปรับ */
    class ProfitEvent(val day: Long, val amount: BigDecimal)

    /** รายการกำไรดอกเบี้ยของสัญญาเดียว: ดอกที่หักล่วงหน้า (วันปล่อย) + ดอกในเงินที่รับแต่ละครั้ง (แบ่งตามสัดส่วนของงวด) */
    fun profitEvents(l: Loan, pays: List<Payment>): List<ProfitEvent> {
        val ev = ArrayList<ProfitEvent>()
        val up = upfrontInterest(l)
        if (up.signum() > 0) ev.add(ProfitEvent(l.startDay, up))
        val live = pays.filter { it.loanId == l.id && !it.voided }
        schedule(l, pays).forEach { inst ->
            if (inst.amount.signum() > 0 && inst.interest.signum() > 0) {
                live.filter { it.instNo == inst.no }.forEach { p ->
                    val part = p.amount - p.penaltyPart
                    ev.add(ProfitEvent(dayOf(p.at), r2(part.multiply(inst.interest, MC).divide(inst.amount, MC))))
                }
            }
        }
        val loss = writeOffLoss(l, pays)
        if (loss.signum() > 0) ev.add(ProfitEvent(l.closedDay, loss.negate()))
        return ev.sortedBy { it.day }
    }

    fun profitOfLoan(l: Loan, pays: List<Payment>): BigDecimal = profitEvents(l, pays).fold(ZERO) { a, e -> a + e.amount }

    @Suppress("UNUSED_PARAMETER")
    fun profitInterest(loans: List<Loan>, pays: List<Payment>, today: Long = today()): BigDecimal =
        loans.fold(ZERO) { acc, l -> acc + profitOfLoan(l, pays) }

    fun profitRemaining(loans: List<Loan>, pays: List<Payment>, list: List<CapitalEntry>, exps: List<Expense> = emptyList()): BigDecimal =
        profitInterest(loans, pays) - profitWithdrawn(list, exps)

    class MonthInterest(val collected: BigDecimal, val pending: BigDecimal) { val total: BigDecimal get() = collected + pending }
    /** ดอกเบี้ยของงวดที่ครบกำหนดในเดือนของ today: เก็บแล้ว = งวดที่จ่ายครบ, ยังไม่ได้เก็บ = งวดที่ยังไม่ครบ (จ่ายบางส่วนนับเป็นยังไม่ได้เก็บ) */
    fun monthInterest(loans: List<Loan>, pays: List<Payment>, today: Long = today()): MonthInterest {
        val m = java.time.YearMonth.from(LocalDate.ofEpochDay(today))
        var got = ZERO; var left = ZERO
        loans.forEach { l ->
            states(l, pays, today).forEach { s ->
                if (java.time.YearMonth.from(LocalDate.ofEpochDay(s.inst.due)) == m) { if (s.isPaid) got += s.inst.interest else left += s.inst.interest }
            }
        }
        return MonthInterest(got, left)
    }

    /** เงินที่รับจริงในเดือน ym (ทุกใบเสร็จที่ไม่ยกเลิก ไม่ว่าจะตัดงวดเก่าหรือใหม่) */
    fun receivedInMonth(pays: List<Payment>, ym: java.time.YearMonth): BigDecimal =
        pays.filter { !it.voided && java.time.YearMonth.from(LocalDate.ofEpochDay(dayOf(it.at))) == ym }.fold(ZERO) { a, p -> a + p.amount }

    /** ส่วนที่เป็นดอกเบี้ยของเงินงวดที่รับจริงในเดือน ym (ไม่รวมดอกที่หักตอนปล่อย) */
    fun interestReceivedInMonth(loans: List<Loan>, pays: List<Payment>, ym: java.time.YearMonth): BigDecimal {
        val inMonth = pays.filter { !it.voided && !it.principalPay && java.time.YearMonth.from(LocalDate.ofEpochDay(dayOf(it.at))) == ym }.groupBy { it.loanId }
        return loans.fold(ZERO) { a, l ->
            val mine = inMonth[l.id] ?: return@fold a
            val byNo = schedule(l, pays).associateBy { it.no }
            a + mine.fold(ZERO) { b, p -> val i = byNo[p.instNo]
                b + if (i == null || i.amount.signum() <= 0) ZERO else r2((p.amount - p.penaltyPart).multiply(i.interest, MC).divide(i.amount, MC)) }
        }
    }

    /** ใบเสร็จ p ใส่ยอดในงวด instNo ได้สูงสุดเท่าไร (หักที่ใบอื่นจ่ายไปแล้ว)  null = ไม่มีงวดนี้ */
    fun roomFor(l: Loan, pays: List<Payment>, p: Payment, instNo: Int): BigDecimal? {
        val others = pays.filter { it.id != p.id }
        if (p.principalPay) return openLeft(l, others)
        val inst = schedule(l, pays).firstOrNull { it.no == instNo } ?: return null
        return (inst.amount - others.filter { it.loanId == l.id && !it.voided && !it.principalPay && it.instNo == instNo }.fold(ZERO) { a, x -> a + x.amount - x.penaltyPart }).max(ZERO) + p.penaltyPart
    }

    /** สิ่งที่ต้องเก็บของหนึ่งสัญญาในเดือนหนึ่ง: งวดที่ครบกำหนดในเดือนนั้น และยอดที่เลยกำหนดแล้วทั้งหมด (รวมที่ค้างมาจากเดือนก่อน) */
    class MonthDue(val loan: Loan, val items: List<InstState>, val overdue: BigDecimal, val lateSince: Long?, val today: Long) {
        val amount: BigDecimal get() = items.fold(ZERO) { a, s -> a + s.inst.amount }
        val paid: BigDecimal get() = items.fold(ZERO) { a, s -> a + s.paidInst.min(s.inst.amount) }
        val unpaid: BigDecimal get() = items.fold(ZERO) { a, s -> a + s.unpaid }
        val interest: BigDecimal get() = items.fold(ZERO) { a, s -> a + s.inst.interest }
        /** ดอกของงวดที่จ่ายครบแล้ว (จ่ายบางส่วนยังไม่นับ เหมือน monthInterest) */
        val interestPaid: BigDecimal get() = items.filter { it.isPaid }.fold(ZERO) { a, s -> a + s.inst.interest }
        val lateDays: Int get() = lateSince?.let { (today - it).toInt() } ?: 0
        val done: Boolean get() = overdue.signum() == 0 && items.all { it.isPaid }
        val nextDue: Long? get() = items.firstOrNull { !it.isPaid }?.inst?.due
    }

    /** สัญญาที่ต้องเก็บเงินในเดือน ym: มีงวดครบกำหนดในเดือนนั้น หรือยังค้างอยู่ งวดที่พัก (ยอด 0) และงวดที่ยกให้ตอนปิดสัญญาไม่นับ */
    fun monthDues(loans: List<Loan>, pays: List<Payment>, ym: java.time.YearMonth, today: Long = today()): List<MonthDue> {
        // เดือนปัจจุบันรวมยอดค้างทุกเดือนก่อนหน้า ส่วนเดือนอื่นดูเฉพาะงวดของเดือนนั้น
        val isNow = ym == java.time.YearMonth.from(LocalDate.ofEpochDay(today))
        val horizon = maxOf(today, ym.atEndOfMonth().toEpochDay())   // สัญญาไม่กำหนดงวดสร้างตารางถึงวันนี้เท่านั้น จึงต้องมองถึงสิ้นเดือน
        return loans.mapNotNull { l ->
            val st = states(l, pays, horizon)
            val items = st.filter { it.inst.amount.signum() > 0 && java.time.YearMonth.from(LocalDate.ofEpochDay(it.inst.due)) == ym && !(it.waived && it.paidInst < it.inst.amount) }
            val late = st.filter { !it.isPaid && it.inst.due < today && (isNow || java.time.YearMonth.from(LocalDate.ofEpochDay(it.inst.due)) == ym) }
            if (items.isEmpty() && late.isEmpty()) null
            else MonthDue(l, items, late.fold(ZERO) { a, s -> a + s.unpaid }, late.minOfOrNull { it.inst.due }, today)
        }
    }

    /** วงเงินคงเหลือสำหรับปล่อย = เงินทุนทั้งหมด - เงินต้นที่ปล่อยอยู่และยังไม่ได้คืน (ดอกเบี้ยและค่าปรับที่ได้รับถือเป็นกำไร ไม่นับรวม) */
    fun available(capital: BigDecimal, principalLeft: BigDecimal): BigDecimal = capital - principalLeft

    fun today(): Long = LocalDate.now().toEpochDay()
    fun dayOf(millis: Long): Long = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()

    class InstState(val loan: Loan, val inst: Inst, val paidInst: BigDecimal, val penaltyPaid: BigDecimal, val penaltyAccrued: BigDecimal, val today: Long, val waived: Boolean = false) {
        val unpaid: BigDecimal get() = if (waived) ZERO else (inst.amount - paidInst).max(ZERO)
        val isPaid: Boolean get() = unpaid.signum() <= 0
        val daysOverdue: Int get() = if (isPaid) 0 else (today - inst.due).toInt().coerceAtLeast(0)
        val penaltyDue: BigDecimal get() = (penaltyAccrued - penaltyPaid).max(ZERO)
        /** 0 จ่ายแล้ว  1 ยังไม่ถึงกำหนด  2 ครบกำหนดวันนี้  3 เกินกำหนด */
        val kind: Int get() = when { isPaid -> 0; inst.due > today -> 1; inst.due == today -> 2; else -> 3 }
        val partial: Boolean get() = !isPaid && paidInst.signum() > 0
    }

    /** ปิดค่าปรับแล้วตั้งแต่รุ่น 1.6: ไม่คิดค่าปรับใหม่เลย (pct = 0) แต่ยังนับค่าปรับที่เคยรับไปแล้วในรายการเก่า (penaltyPart) เพื่อไม่ให้ตัวเลขย้อนหลังเปลี่ยน */
    /** waive = true: สัญญาที่ปิดแล้ว ยอดที่ยังค้างถือว่ายกให้ (unpaid = 0) */
    fun states(l: Loan, pays: List<Payment>, today: Long = today(), waive: Boolean = l.isClosed): List<InstState> {
        val live = pays.filter { it.loanId == l.id && !it.voided }
        val pct = ZERO
        return schedule(l, pays, today).map { inst ->
            val mine = live.filter { it.instNo == inst.no }.sortedBy { it.at }
            var bal = inst.amount
            var prev = inst.due
            var accrued = ZERO
            var paid = ZERO
            var penPaid = ZERO
            for (p in mine) {
                val day = dayOf(p.at)
                val days = (day - maxOf(inst.due, prev)).coerceAtLeast(0)
                if (days > 0 && bal.signum() > 0) accrued += r2(bal.multiply(pct, MC).multiply(BigDecimal(days)))
                val part = p.amount - p.penaltyPart
                bal = (bal - part).max(ZERO); paid += part; penPaid += p.penaltyPart
                prev = maxOf(prev, day)
            }
            if (bal.signum() > 0) {
                val days = (today - maxOf(inst.due, prev)).coerceAtLeast(0)
                if (days > 0) accrued += r2(bal.multiply(pct, MC).multiply(BigDecimal(days)))
            }
            InstState(l, inst, paid, penPaid, accrued, today, waive)
        }
    }

    class LoanSummary(val loan: Loan, val states: List<InstState>, val openLeft: BigDecimal? = null) {
        val total: BigDecimal get() = states.fold(ZERO) { a, s -> a + s.inst.amount }
        val interestTotal: BigDecimal get() = states.fold(ZERO) { a, s -> a + s.inst.interest }
        val received: BigDecimal get() = states.fold(ZERO) { a, s -> a + s.paidInst }
        val penaltyReceived: BigDecimal get() = states.fold(ZERO) { a, s -> a + s.penaltyPaid }
        val outstanding: BigDecimal get() = if (openLeft != null) openLeft + states.filter { it.kind == 2 || it.kind == 3 }.fold(ZERO) { a, s -> a + s.unpaid } else states.fold(ZERO) { a, s -> a + s.unpaid }
        val overdueAmount: BigDecimal get() = states.filter { it.kind == 3 }.fold(ZERO) { a, s -> a + s.unpaid }
        val dueTodayAmount: BigDecimal get() = states.filter { it.kind == 2 }.fold(ZERO) { a, s -> a + s.unpaid }
        val penaltyDue: BigDecimal get() = states.fold(ZERO) { a, s -> a + s.penaltyDue }
        val maxDaysOverdue: Int get() = states.maxOfOrNull { it.daysOverdue } ?: 0
        val closed: Boolean get() = states.all { it.isPaid && it.penaltyDue.signum() == 0 } && (openLeft == null || openLeft.signum() == 0)
        /** เงินต้นที่ยังไม่ได้รับคืน แบ่งตามสัดส่วนเงินต้นของแต่ละงวด */
        val principalOutstanding: BigDecimal get() = if (openLeft != null) openLeft else states.fold(ZERO) { a, s ->
            val part = if (s.inst.amount.signum() > 0) r2(s.unpaid.multiply(s.inst.principal, MC).divide(s.inst.amount, MC)) else ZERO
            a + part
        }
        val nextUnpaid: InstState? get() = states.firstOrNull { !it.isPaid }
    }

    fun summary(l: Loan, pays: List<Payment>, today: Long = today()) =
        LoanSummary(l, states(l, pays, today), if (l.openEnded) (if (l.isClosed) ZERO else openLeft(l, pays)) else null)

    /** ดอกเบี้ยที่ค้าง = ส่วนดอกของงวดที่เลยกำหนดแล้วยังไม่ได้จ่าย (ไม่รวมเงินต้นและค่าปรับ) */
    fun overdueInterest(s: LoanSummary): BigDecimal = s.states.filter { it.kind == 3 && it.inst.amount.signum() > 0 }.fold(ZERO) { a, st ->
        a + r2(st.unpaid.multiply(st.inst.interest, MC).divide(st.inst.amount, MC))
    }

    // ---------------------------------------------------------------- ปิดสัญญา / ยกเลิก
    fun hasLivePayments(l: Loan, pays: List<Payment>): Boolean = pays.any { it.loanId == l.id && !it.voided }

    /** ส่วนของยอดปิดสัญญา: งวดที่ค้าง (instNo) หรือคืนต้น (principalPay) พร้อมส่วนที่เป็นเงินต้น */
    class ClosePart(val instNo: Int, val amount: BigDecimal, val principalPay: Boolean, val principal: BigDecimal)
    class Payoff(val parts: List<ClosePart>) {
        val total: BigDecimal get() = parts.fold(ZERO) { a, p -> a + p.amount }
        val principal: BigDecimal get() = parts.fold(ZERO) { a, p -> a + p.principal }
        val interest: BigDecimal get() = total - principal
    }

    /** ยอดปิดสัญญา ณ วันที่ day = เงินต้นที่เหลือ + งวดที่ครบกำหนดแล้วแต่ยังไม่จ่าย (งวดหลังวันปิดไม่คิดดอก) */
    fun payoff(l: Loan, pays: List<Payment>, day: Long): Payoff {
        val lc = l.copy(closedDay = day)
        val parts = ArrayList<ClosePart>()
        states(lc, pays, day, waive = false).filter { !it.isPaid }.sortedWith(compareBy({ it.inst.due }, { it.inst.no })).forEach { s ->
            val prin = if (s.inst.amount.signum() > 0) r2(s.unpaid.multiply(s.inst.principal, MC).divide(s.inst.amount, MC)) else ZERO
            parts.add(ClosePart(s.inst.no, s.unpaid, false, prin))
        }
        if (l.openEnded) { val left = openLeft(l, pays); if (left.signum() > 0) parts.add(ClosePart(0, left, true, left)) }
        return Payoff(parts)
    }

    /** แบ่งเงินที่รับตอนปิดลงแต่ละส่วน เรียงจากงวดเก่าสุด เงินต้นท้ายสุด */
    fun closePlan(l: Loan, pays: List<Payment>, day: Long, amount: BigDecimal): List<ClosePart> {
        var left = amount; val out = ArrayList<ClosePart>()
        for (p in payoff(l, pays, day).parts) {
            if (left.signum() <= 0) break
            val part = left.min(p.amount)
            out.add(ClosePart(p.instNo, part, p.principalPay, if (p.amount.signum() > 0) r2(part.multiply(p.principal, MC).divide(p.amount, MC)) else ZERO))
            left -= part
        }
        return out
    }

    /** วันปิดที่เร็วที่สุด: ไม่ก่อนวันเริ่ม ไม่ก่อนวันรับเงินครั้งล่าสุด และไม่ก่อนวันครบของงวดที่มีการจ่ายไว้แล้ว (กันเงินที่รับไว้หลุดจากงวด) */
    fun minCloseDay(l: Loan, pays: List<Payment>): Long {
        val live = pays.filter { it.loanId == l.id && !it.voided }
        val paidNos = live.filter { !it.principalPay }.map { it.instNo }.toSet()
        val open = l.copy(closedDay = -1L)
        val lastDue = schedule(open, pays, today()).filter { it.no in paidNos }.maxOfOrNull { it.due } ?: l.startDay
        val lastPay = live.maxOfOrNull { dayOf(it.at) } ?: l.startDay
        return maxOf(l.startDay, lastDue, lastPay)
    }

    /** เงินต้นที่ยกให้ตอนปิดสัญญา (ขาดทุน หักจากกำไร) */
    fun writeOffLoss(l: Loan, pays: List<Payment>): BigDecimal {
        if (!l.isClosed) return ZERO
        if (l.openEnded) return openLeft(l, pays)
        return states(l, pays, l.closedDay, waive = false).fold(ZERO) { a, s ->
            a + if (s.inst.amount.signum() > 0) r2(s.unpaid.multiply(s.inst.principal, MC).divide(s.inst.amount, MC)) else ZERO
        }
    }

    class Stats(val lent: BigDecimal, val principalLeft: BigDecimal, val interestExpected: BigDecimal, val total: BigDecimal,
                val received: BigDecimal, val outstanding: BigDecimal, val overdue: BigDecimal, val dueToday: BigDecimal,
                val dueTodayCount: Int, val overdueCount: Int, val penaltyReceived: BigDecimal, val penaltyDue: BigDecimal, val loanCount: Int)

    fun stats(loans: List<Loan>, pays: List<Payment>, today: Long = today()): Stats {
        val sums = loans.map { summary(it, pays, today) }
        fun sum(f: (LoanSummary) -> BigDecimal) = sums.fold(ZERO) { a, s -> a + f(s) }
        fun byDebtor(f: (InstState) -> Boolean): Int = sums.flatMap { it.states }.filter(f).map { it.loan.debtorId }.toSet().size
        return Stats(
            lent = loans.fold(ZERO) { a, l -> a + r2(l.principal) }, principalLeft = sum { it.principalOutstanding },
            interestExpected = sum { it.interestTotal }, total = sum { it.total }, received = sum { it.received },
            outstanding = sum { it.outstanding }, overdue = sum { it.overdueAmount }, dueToday = sum { it.dueTodayAmount },
            dueTodayCount = byDebtor { it.kind == 2 }, overdueCount = byDebtor { it.kind == 3 },
            penaltyReceived = sum { it.penaltyReceived }, penaltyDue = sum { it.penaltyDue }, loanCount = loans.size)
    }

    /** ระดับความเสี่ยงของลูกหนี้จากจำนวนวันที่ค้างนานสุด: 0 ปกติ  1 เฝ้าระวัง (1-7)  2 ค้างนาน (8-30)  3 เสี่ยงสูง (>30) */
    fun risk(maxDays: Int): Int = when { maxDays <= 0 -> 0; maxDays <= 7 -> 1; maxDays <= 30 -> 2; else -> 3 }

    /** ดอกเบี้ยเทียบเป็นต่อปี (ต่อเดือน x12, ต่อสัปดาห์ x52) ใช้เตือนเรื่องเพดานตามกฎหมาย */
    /** อัตราที่ผู้ใช้กรอกเป็น % ต่อเดือนเสมอ แปลงเป็นอัตราต่องวดตามความถี่ (1 เดือน = 30 วัน): รายวัน = เดือน/30, รายสัปดาห์ = เดือน x 7/30 */
    fun periodRate(monthly: BigDecimal, freq: Int): BigDecimal = when (freq) {
        2 -> monthly.divide(BigDecimal(30), 8, RoundingMode.HALF_UP)
        1 -> monthly.multiply(BigDecimal(7)).divide(BigDecimal(30), 8, RoundingMode.HALF_UP)
        else -> monthly
    }
    /** แปลงอัตราต่องวดที่เก็บในสัญญา กลับเป็น % ต่อเดือน (ใช้แสดงผล) */
    fun monthlyRate(ratePct: BigDecimal, freq: Int): BigDecimal = when (freq) {
        2 -> ratePct.multiply(BigDecimal(30))
        1 -> ratePct.multiply(BigDecimal(30)).divide(BigDecimal(7), 8, RoundingMode.HALF_UP)
        else -> ratePct
    }.setScale(4, RoundingMode.HALF_UP).stripTrailingZeros()
    fun annualPct(ratePct: BigDecimal, freq: Int): BigDecimal = monthlyRate(ratePct, freq).multiply(BigDecimal(12))
    /** ดอกที่หักจากยอดที่ให้ยืมตั้งแต่วันปล่อย (ทุกแบบการผ่อน ตั้งแต่รุ่น 6.0) */
    fun upfrontInterest(l: Loan): BigDecimal = if (l.upfront) r2(r2(l.principal).multiply(l.ratePct.divide(HUNDRED, MC), MC)) else ZERO
    /** ดอกต่องวดจากต้นเต็ม (ใช้แสดงตัวอย่างของสัญญาไม่กำหนดงวด) */
    fun periodInterest(l: Loan): BigDecimal = r2(r2(l.principal).multiply(l.ratePct.divide(HUNDRED, MC), MC))
    fun netDisbursed(l: Loan): BigDecimal = r2(l.principal) - upfrontInterest(l)
    val LEGAL_ANNUAL_CAP: BigDecimal = BigDecimal(15)

    fun parseMoney(s: String): BigDecimal? = s.replace(",", "").trim().takeIf { it.isNotEmpty() }?.let { runCatching { r2(BigDecimal(it)) }.getOrNull() }

    /** สมุดเงินเข้า-ออก: kind 0 รับชำระ, 1 เพิ่มเงินทุน (เข้า) / 2 ปล่อยกู้, 3 ถอนเงินทุน, 4 ถอนกำไร, 5 รายจ่าย (ออก)  amount เป็นบวกเมื่อเข้า ลบเมื่อออก */
    class LedgerItem(val at: Long, val kind: Int, val amount: BigDecimal, val voided: Boolean, val loanId: String?, val payId: String?, val ref: String, val note: String, val wallet: String = "") {
        val day: Long get() = dayOf(at)
        val isIn: Boolean get() = amount.signum() > 0
    }

    private fun noonOf(day: Long): Long = LocalDate.ofEpochDay(day).atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    fun ledger(loans: List<Loan>, pays: List<Payment>, caps: List<CapitalEntry>, exps: List<Expense> = emptyList()): List<LedgerItem> {
        val out = ArrayList<LedgerItem>()
        loans.forEach { out.add(LedgerItem(noonOf(it.startDay), 2, netDisbursed(it).negate(), false, it.id, null, it.id, it.note, it.wallet)) }
        pays.forEach { out.add(LedgerItem(it.at, 0, it.amount, it.voided, it.loanId, it.id, it.receiptNo, if (it.principalPay) "คืนต้น" else "งวด ${it.instNo}", it.wallet)) }
        exps.forEach { out.add(LedgerItem(it.at, 5, it.amount.negate(), it.voided, null, null, it.id, it.cat + if (it.note.isBlank()) "" else " · " + it.note, it.wallet)) }
        caps.forEach { out.add(LedgerItem(it.at, when { it.kind == 1 -> 4; it.amount.signum() >= 0 -> 1; else -> 3 }, it.amount, false, null, null, it.id, it.note, it.wallet)) }
        return out.sortedByDescending { it.at }
    }

    /** ยอดเงินในแต่ละกระเป๋า = เงินเข้า-ออกจริง (ledger) + โอนเข้า - โอนออก  wallet "" หรือไม่รู้จัก = กระเป๋าหลัก (ตัวแรก) */
    fun walletBalances(wallets: List<Wallet>, led: List<LedgerItem>, trs: List<Transfer>): Map<String, BigDecimal> {
        if (wallets.isEmpty()) return emptyMap()
        val ids = wallets.map { it.id }.toSet(); val main = wallets.first().id
        fun key(w: String) = if (w in ids) w else main
        val m = LinkedHashMap<String, BigDecimal>(); wallets.forEach { m[it.id] = ZERO }
        led.filter { !it.voided }.forEach { val k = key(it.wallet); m[k] = m[k]!! + it.amount }
        trs.filter { !it.voided }.forEach { val f = key(it.from); val t = key(it.to); m[f] = m[f]!! - it.amount; m[t] = m[t]!! + it.amount }
        return m
    }
    fun walletKey(wallets: List<Wallet>, w: String): String = if (wallets.any { it.id == w }) w else wallets.firstOrNull()?.id ?: w

    /** ยอดรวมเงินเข้า/ออกของรายการที่ส่งมา (ไม่นับรายการที่ยกเลิก) */
    fun ledgerIn(list: List<LedgerItem>): BigDecimal = list.filter { !it.voided && it.amount.signum() > 0 }.fold(ZERO) { a, i -> a + i.amount }
    fun ledgerOut(list: List<LedgerItem>): BigDecimal = list.filter { !it.voided && it.amount.signum() < 0 }.fold(ZERO) { a, i -> a - i.amount }
}
