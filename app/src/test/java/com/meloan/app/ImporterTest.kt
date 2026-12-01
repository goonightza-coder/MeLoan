package com.meloan.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate

class ImporterTest {
    private val today = LocalDate.of(2026, 12, 1).toEpochDay()

    @Test fun importBuildsConsistentData() {
        val r = Importer.build(0L)
        assertEquals(16, r.debtors.size); assertEquals(17, r.loans.size)
        assertTrue(r.loans.all { l -> r.debtors.any { it.id == l.debtorId } })
        assertTrue(r.payments.all { p -> r.loans.any { it.id == p.loanId } })
        assertEquals(r.payments.size, r.payments.map { it.receiptNo }.toSet().size)
        assertTrue(r.loans.all { it.openEnded && it.method == 2 && it.principal.signum() > 0 })
    }

    @Test fun overdueMatchesFileWhereFileGivesIt() {
        val r = Importer.build(0L)
        ImportData.expectedLate.lines().filter { it.isNotBlank() }.forEach { line ->
            val (id, late) = line.split("|")
            val l = r.loans.first { it.id == id }
            val s = Calc.summary(l, r.payments.filter { it.loanId == id }, today)
            assertEquals("overdue of $id", 0, BigDecimal(late).compareTo(s.overdueAmount))
        }
    }
}
