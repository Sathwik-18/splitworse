package com.splitworse.app

import com.splitworse.app.data.Clock
import com.splitworse.app.data.Op
import com.splitworse.app.data.OpBody
import com.splitworse.app.data.groupToCsv
import com.splitworse.app.data.replay
import com.splitworse.app.domain.ExpenseData
import com.splitworse.app.domain.SplitSpec
import com.splitworse.app.domain.isValidUpi
import com.splitworse.app.ui.byCategory
import com.splitworse.app.ui.overTime
import com.splitworse.app.ui.search
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class Phase4Test {
    private var tick = 0
    private fun op(body: OpBody, author: String = "me") =
        Op(id = "op${tick}", groupId = "g", author = author, clock = Clock(1000L + tick++, 0, author), body = body)

    private val day = LocalDate.of(2026, 12, 1).toEpochDay()
    private val ops = listOf(
        op(OpBody.CreateGroup("Goa, \"2026\"", "TRIP")),
        op(OpBody.AddMember("me", "Asha", false)),
        op(OpBody.AddMember("ravi", "Ravi", false), author = "ravi"),
        op(OpBody.SetUpi("ravi@okicici"), author = "ravi"),
        op(OpBody.AddExpense("e1", ExpenseData("Hotel, 2 nights", 300_000, day, "STAY", payers = mapOf("me" to 300_000L), split = SplitSpec.Equal(listOf("me", "ravi"))))),
        op(OpBody.AddExpense("e2", ExpenseData("Dinner", 90_050, day + 2, "FOOD", payers = mapOf("ravi" to 90_050L), split = SplitSpec.Equal(listOf("me", "ravi")))), author = "ravi"),
        op(OpBody.AddPayment("p1", "ravi", "me", 50_000, day + 3)),
    )
    private val g = replay(ops).groups.getValue("g")
    private val nameOf = { id: String -> if (id == "me") "You" else g.members[id]?.name ?: "?" }

    @Test fun upiIsSharedPerMemberAndValidated() {
        assertEquals("ravi@okicici", g.members.getValue("ravi").upi)
        assertEquals("", g.members.getValue("me").upi)
        assertTrue(isValidUpi("asha.k-99@okhdfcbank"))
        assertFalse(isValidUpi("asha"))
        assertFalse(isValidUpi("asha@"))
        assertFalse(isValidUpi("a b@upi"))
    }

    @Test fun csvHasEveryRowEscapingAndBalances() {
        val csv = groupToCsv(g, nameOf).trimEnd().split("\r\n")
        assertEquals("Date,Description,Category,Amount (INR),Paid by,You,Ravi", csv[0])
        assertEquals("2026-12-01,\"Hotel, 2 nights\",Stay,3000.00,You 3000.00,1500.00,-1500.00", csv[1])
        assertEquals("2026-12-03,Dinner,Food & drink,900.50,Ravi 900.50,-450.25,450.25", csv[2])
        assertEquals("2026-12-04,Payment: Ravi → You,Payment,500.00,Ravi,-500.00,500.00", csv[3])
        // You: +1500 −450.25 −500 = 549.75
        assertEquals(",\"Balance (+ gets back, − owes)\",,,,549.75,-549.75", csv[4])
    }

    @Test fun chartsData() {
        assertEquals(listOf(300_000L, 90_050L), g.byCategory().map { it.amount })
        val t = g.overTime()
        assertEquals(3, t.size) // 1st, 2nd (empty), 3rd Dec
        assertEquals(listOf(300_000L, 0L, 90_050L), t.map { it.amount })
    }

    @Test fun searchMatchesAllWordsAcrossFields() {
        val s = replay(ops)
        assertEquals(listOf("e1"), search(s, "hotel", "me").map { it.expense.id })
        assertEquals(listOf("e2"), search(s, "ravi dinner", "me").map { it.expense.id })
        assertEquals(listOf("e2"), search(s, "900.50", "me").map { it.expense.id })
        assertEquals(listOf("e2", "e1"), search(s, "goa", "me").map { it.expense.id }) // newest first
        assertTrue(search(s, "pizza", "me").isEmpty())
    }
}
