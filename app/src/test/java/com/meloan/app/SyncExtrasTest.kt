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

    @Test fun offlineReceiptNumbersStayUnique() {
        val a = Codec.nextReceipt(listOf("RC-2569-0007"), 2569, "K3P"); assertEquals("RC-2569-0008-K3P", a)
        assertEquals("RC-2569-0009", Codec.nextReceipt(listOf("RC-2569-0007", a), 2569))
    }

    @Test fun promiseDateSurvivesJson() {
        val l = Loan("L1", "D1", BigDecimal("10000"), BigDecimal("5"), 0, 10, 0, 20356L, BigDecimal.ZERO, BigDecimal.ZERO, "", 0L)
        assertTrue(!Json.loan(l).has("promiseAt")); assertEquals(l, Json.loanOf(Json.loan(l)))
        val p = l.copy(upfront = true, promiseDay = 20400L, promiseAt = 99L)
        assertEquals(p, Json.loanOf(Json.loan(p)))
    }
}
