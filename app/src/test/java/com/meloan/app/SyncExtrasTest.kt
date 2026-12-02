package com.meloan.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class SyncExtrasTest {
    @Test fun duplicateReceiptsFound() {
        assertEquals(listOf("RC-2569-0003"), Codec.duplicateReceipts(listOf("RC-2569-0001", "RC-2569-0003", "", "", "RC-2569-0003", "IM-0001")))
        assertTrue(Codec.duplicateReceipts(listOf("RC-2569-0001", "RC-2569-0002")).isEmpty())
    }

    @Test fun septExpensesMatchExcel() {
        val e = ImportSept.build()
        assertEquals(15, e.size)
        assertEquals(0, BigDecimal("24543").compareTo(e.fold(BigDecimal.ZERO) { a, x -> a + x.amount }))
        assertEquals(e.size, e.map { it.id }.toSet().size)
        assertTrue(e.all { it.id.startsWith("imp-E") && it.from == 0 && !it.voided })
        assertEquals(4, e.count { it.cat == "รายสัปดาห์แม่" })
        assertEquals(3, e.count { it.cat == "ดอกเบี้ยจ่าย" })
        assertEquals(2, e.count { it.cat == "หนี้สิน" })
        assertEquals("ค่าน้ำมัน", ImportSept.catOf("ค่าน้ำมันโดม"))
        assertEquals("ค่าอาหาร", ImportSept.catOf("ค่ากินลุงเก่ง"))
        assertEquals("อื่นๆ", ImportSept.catOf("A4"))
        val d = java.time.Instant.ofEpochMilli(e.first().at).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
        assertEquals(java.time.LocalDate.of(2026, 9, 1), d)
    }
}
