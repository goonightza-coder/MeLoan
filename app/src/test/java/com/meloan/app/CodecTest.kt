package com.meloan.app

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class CodecTest {
    private val loan = Loan("L1", "D1", BigDecimal("20000"), BigDecimal("5"), 2, 6, 0, 20000L, BigDecimal.ZERO, BigDecimal.ZERO, "โน้ต", 7L,
        pauses = listOf(LoanPause("p", 2, 2, true, "ร้านปิด", 5L, "นภธร")))

    @Test fun mapRoundTripKeepsData() {
        val j = Json.loan(loan)
        val m = Codec.toMap(j)
        assertTrue(m["pauses"] is List<*>)
        assertEquals(loan, Json.loanOf(Codec.toJson(m)))
        val a = AuditEntry(9L, "เกด", "แก้", "loan", "edit", listOf(AuditDetail("ดอก", "3%", "5%"), AuditDetail("ยอด", "฿ 1")), "L1")
        assertEquals(a, Json.auditOf(Codec.toJson(Codec.toMap(Json.audit(a)))))
    }

    @Test fun canonIgnoresKeyOrderAndIntWidth() {
        val a = JSONObject().put("b", 1).put("a", "x")
        val b = JSONObject().put("a", "x").put("b", 1L)
        assertEquals(Codec.canon(a), Codec.canon(b))
        assertEquals(Codec.canon(Json.loan(loan)), Codec.canon(Codec.toJson(Codec.toMap(Json.loan(loan)))))
        assertNotEquals(Codec.canon(Json.loan(loan)), Codec.canon(Json.loan(loan.copy(note = "x"))))
    }

    @Test fun inviteCodes() {
        val c = Codec.newInviteCode(java.util.Random(1))
        assertEquals(8, c.length)
        assertEquals(c, Codec.normCode(Codec.showCode(c).lowercase() + " "))
        assertTrue(Codec.normCode("k7m2-qx9p").length == 8)
    }

    @Test fun receiptNumbersUseMax() {
        assertEquals("RC-2569-0001", Codec.nextReceipt(emptyList(), 2569))
        assertEquals("RC-2569-0008", Codec.nextReceipt(listOf("RC-2569-0002", "RC-2569-0007", "IM-0100", "RC-2568-0999"), 2569))
    }

    @Test fun auditIdsAreStable() {
        val a = AuditEntry(9L, "เกด", "แก้", ref = "L1")
        assertEquals(Codec.auditId(a), Codec.auditId(a.copy()))
        assertNotEquals(Codec.auditId(a), Codec.auditId(a.copy(at = 10L)))
    }
}
