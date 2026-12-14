package com.splitworse.app

import com.splitworse.app.data.Clock
import com.splitworse.app.data.Op
import com.splitworse.app.data.OpBody
import com.splitworse.app.data.OpJson
import com.splitworse.app.data.replay
import com.splitworse.app.domain.Expense
import com.splitworse.app.domain.ExpenseData
import com.splitworse.app.domain.Money
import com.splitworse.app.domain.Payment
import com.splitworse.app.domain.SplitResult
import com.splitworse.app.domain.SplitSpec
import com.splitworse.app.domain.computeShares
import com.splitworse.app.domain.distribute
import com.splitworse.app.domain.netBalances
import com.splitworse.app.domain.pairwise
import com.splitworse.app.domain.simplify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MoneyLogicTest {

    private fun ok(r: SplitResult) = (r as SplitResult.Ok).shares
    private fun err(r: SplitResult) = (r as SplitResult.Error).message

    // ---- Money formatting / parsing ----

    @Test fun formatsIndianGrouping() {
        assertEquals("₹0", Money.format(0))
        assertEquals("₹999", Money.format(99_900))
        assertEquals("₹1,200", Money.format(120_000))
        assertEquals("₹12,34,567.89", Money.format(123_456_789))
        assertEquals("-₹5.05", Money.format(-505))
    }

    @Test fun parsesInput() {
        assertEquals(120_050L, Money.parse("1,200.5"))
        assertEquals(1250L, Money.parse("₹ 12.50"))
        assertEquals(500L, Money.parse("5"))
        assertEquals(556L, Money.parse("5.555"))
        assertEquals(11824L, Money.parse("118.236"))
        assertEquals(50L, Money.parse(".5"))
        assertNull(Money.parse("."))
        assertEquals("99.50", Money.cleanInput("99,50"))
        assertEquals("1.25", Money.cleanInput("1.2.5"))
        assertEquals("12", Money.cleanInput("₹1-2"))
        assertNull(Money.parse("abc"))
        assertNull(Money.parse(""))
        assertNull(Money.parse("-5"))
        assertEquals(-50L, Money.parseSigned("-0.5"))
        assertEquals("-0.50", Money.plain(-50))
        assertEquals("12", Money.plain(1200))
    }

    // ---- Splits ----

    @Test fun equalSplitGivesLeftoverPaiseDeterministically() {
        val s = ok(SplitSpec.Equal(listOf("c", "a", "b")).computeShares(10_000))
        assertEquals(10_000L, s.values.sum())
        assertEquals(mapOf("a" to 3334L, "b" to 3333L, "c" to 3333L), s)
    }

    @Test fun distributeAlwaysAddsUp() {
        for (total in listOf(1L, 7L, 99L, 100L, 12_345L, 999_999L)) {
            val d = distribute(total, mapOf("a" to 3L, "b" to 7L, "c" to 11L))
            assertEquals(total, d.values.sum())
        }
    }

    @Test fun exactSplitMustAddUp() {
        assertEquals("₹1 left to assign", err(SplitSpec.Exact(mapOf("a" to 500L, "b" to 400L)).computeShares(1_000)))
        assertEquals("₹1 more than the total", err(SplitSpec.Exact(mapOf("a" to 600L, "b" to 500L)).computeShares(1_000)))
        assertEquals(mapOf("a" to 600L, "b" to 400L), ok(SplitSpec.Exact(mapOf("a" to 600L, "b" to 400L)).computeShares(1_000)))
    }

    @Test fun percentSplit() {
        val s = ok(SplitSpec.Percent(mapOf("a" to 5_000L, "b" to 3_333L, "c" to 1_667L)).computeShares(10_000))
        assertEquals(10_000L, s.values.sum())
        assertEquals(5_000L, s["a"])
        assertTrue(err(SplitSpec.Percent(mapOf("a" to 5_000L)).computeShares(10_000)).contains("50%"))
    }

    @Test fun sharesSplit() {
        val s = ok(SplitSpec.Shares(mapOf("a" to 2L, "b" to 1L, "c" to 1L)).computeShares(1_000))
        assertEquals(mapOf("a" to 500L, "b" to 250L, "c" to 250L), s)
    }

    @Test fun adjustSplit() {
        // ₹1000, A had ₹200 extra drinks: the other ₹800 split 4 ways, A pays 200 + 200
        val s = ok(SplitSpec.Adjust(mapOf("a" to 20_000L, "b" to 0L, "c" to 0L, "d" to 0L)).computeShares(100_000))
        assertEquals(mapOf("a" to 40_000L, "b" to 20_000L, "c" to 20_000L, "d" to 20_000L), s)
        assertTrue(err(SplitSpec.Adjust(mapOf("a" to 200_000L)).computeShares(100_000)).contains("more than"))
    }

    // ---- Balances ----

    private fun expense(id: String, amount: Long, payers: Map<String, Long>, split: SplitSpec) = Expense(
        id, ExpenseData(id, amount, 0, payers = payers, split = split),
        ok(split.computeShares(amount)), deleted = false, createdBy = "a", createdAt = 0, updatedAt = 0,
    )

    @Test fun tripScenario() {
        // A pays ₹3000 hotel for A,B,C. B pays ₹600 cab for A,B,C. C pays ₹900 dinner for B,C.
        val es = listOf(
            expense("hotel", 300_000, mapOf("a" to 300_000L), SplitSpec.Equal(listOf("a", "b", "c"))),
            expense("cab", 60_000, mapOf("b" to 60_000L), SplitSpec.Equal(listOf("a", "b", "c"))),
            expense("dinner", 90_000, mapOf("c" to 90_000L), SplitSpec.Equal(listOf("b", "c"))),
        )
        val nets = netBalances(es, emptyList())
        assertEquals(0L, nets.values.sum())
        assertEquals(mapOf("a" to 180_000L, "b" to -105_000L, "c" to -75_000L), nets)

        val t = simplify(nets)
        assertEquals(2, t.size)
        assertEquals(t.sumOf { it.amount }, 180_000L)
        assertTrue(t.all { it.to == "a" })

        // After B pays A ₹1050, B is square.
        val after = netBalances(es, listOf(Payment("p", "b", "a", 105_000, 0, "", false, "b", 0)))
        assertEquals(0L, after["b"])
        assertEquals(75_000L, after["a"])
    }

    @Test fun pairwiseMatchesNets() {
        val es = listOf(
            expense("x", 900, mapOf("a" to 900L), SplitSpec.Equal(listOf("a", "b", "c"))),
            expense("y", 600, mapOf("b" to 600L), SplitSpec.Equal(listOf("a", "c"))),
        )
        val pays = listOf(Payment("p", "c", "a", 100, 0, "", false, "c", 0))
        val nets = netBalances(es, pays)
        val fromPairs = HashMap<String, Long>()
        for (t in pairwise(es, pays)) {
            fromPairs[t.from] = (fromPairs[t.from] ?: 0) - t.amount
            fromPairs[t.to] = (fromPairs[t.to] ?: 0) + t.amount
        }
        assertEquals(nets.filterValues { it != 0L }, fromPairs.filterValues { it != 0L })
    }

    @Test fun multiplePayers() {
        val e = expense("x", 1_000, mapOf("a" to 600L, "b" to 400L), SplitSpec.Equal(listOf("a", "b", "c", "d")))
        assertEquals(mapOf("a" to 350L, "b" to 150L, "c" to -250L, "d" to -250L), netBalances(listOf(e), emptyList()))
    }

    // ---- Op log replay ----

    private var tick = 0
    private fun op(body: OpBody, g: String = "g") = Op(id = "op${tick}", groupId = g, author = "a", clock = Clock(1000L + tick++, 0, "d"), body = body)

    @Test fun replayEditDeleteRestoreAndOrder() {
        val data = ExpenseData("Cab", 600, 0, payers = mapOf("a" to 600L), split = SplitSpec.Equal(listOf("a", "b")))
        val ops = listOf(
            op(OpBody.CreateGroup("Goa", "TRIP")),
            op(OpBody.AddMember("a", "Asha", false)),
            op(OpBody.AddMember("b", "Ravi", true)),
            op(OpBody.AddExpense("e1", data)),
            op(OpBody.EditExpense("e1", data.copy(amount = 1_000, payers = mapOf("a" to 1_000L)))),
            op(OpBody.DeleteExpense("e1")),
            op(OpBody.RestoreExpense("e1")),
        )
        // Replay must give the same result regardless of the order ops arrive in.
        for (list in listOf(ops, ops.reversed(), ops.shuffled())) {
            val g = replay(list).groups.getValue("g")
            val e = g.expenses.getValue("e1")
            assertEquals(1_000L, e.data.amount)
            assertEquals(false, e.deleted)
            assertEquals(mapOf("a" to 500L, "b" to -500L), g.nets())
        }
    }

    @Test fun opsSurviveJsonRoundTrip() {
        val o = op(OpBody.AddExpense("e", ExpenseData("x", 100, 5, payers = mapOf("a" to 100L), split = SplitSpec.Percent(mapOf("a" to 10_000L)))))
        val text = OpJson.encodeToString(Op.serializer(), o)
        assertEquals(o, OpJson.decodeFromString(Op.serializer(), text))
        assertEquals(OpBody.DeleteGroup, OpJson.decodeFromString(Op.serializer(), OpJson.encodeToString(Op.serializer(), op(OpBody.DeleteGroup))).body)
    }
}
