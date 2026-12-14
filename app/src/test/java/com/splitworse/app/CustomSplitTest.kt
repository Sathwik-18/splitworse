package com.splitworse.app

import com.splitworse.app.data.OpJson
import com.splitworse.app.domain.SplitResult
import com.splitworse.app.domain.SplitSpec
import com.splitworse.app.domain.customShares
import com.splitworse.app.domain.computeShares
import com.splitworse.app.domain.remap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomSplitTest {
    private fun ok(r: SplitResult) = (r as SplitResult.Ok).shares
    private fun err(r: SplitResult) = (r as SplitResult.Error).message

    @Test fun fixedThenRestEqually() {
        // ₹1000: Ravi fixed ₹400, the other three split ₹600.
        val s = ok(customShares(100_000, mapOf("r" to 40_000), listOf("a", "b", "c")))
        assertEquals(mapOf("r" to 40_000L, "a" to 20_000L, "b" to 20_000L, "c" to 20_000L), s)
    }

    @Test fun fixedExtraPlusEqualShare() {
        // Ravi had ₹200 extra drinks; everyone (Ravi too) shares the rest.
        val s = ok(customShares(100_000, mapOf("r" to 20_000), listOf("r", "a", "b", "c")))
        assertEquals(40_000L, s["r"]); assertEquals(20_000L, s["a"])
        assertEquals(100_000L, s.values.sum())
    }

    @Test fun roundingStillAddsUp() {
        val s = ok(customShares(10_000, mapOf("x" to 1), listOf("a", "b", "c")))
        assertEquals(10_000L, s.values.sum())
    }

    @Test fun errors() {
        assertTrue(err(customShares(10_000, mapOf("a" to 20_000), listOf("b"))).contains("more than"))
        assertTrue(err(customShares(10_000, mapOf("a" to 5_000), emptyList())).contains("Pick who"))
        assertEquals(mapOf("a" to 10_000L), ok(customShares(10_000, mapOf("a" to 10_000), emptyList())))
    }

    @Test fun customSavedAsExactStaysReadableByOldClients() {
        val spec: SplitSpec = SplitSpec.Exact(mapOf("a" to 600L, "b" to 400L), mapOf("b" to 400L), listOf("a"))
        val json = OpJson.encodeToString(SplitSpec.serializer(), spec)
        // An old client only knows "amounts"; the extra keys are ignored.
        assertTrue(json.contains("\"amounts\""))
        val back = OpJson.decodeFromString(SplitSpec.serializer(), json) as SplitSpec.Exact
        assertEquals(spec, back)
        assertEquals(mapOf("a" to 600L, "b" to 400L), ok(back.computeShares(1000)))
        val remapped = back.remap { if (it == "b") "c" else it } as SplitSpec.Exact
        assertEquals(listOf("a"), remapped.rest); assertEquals(mapOf("c" to 400L), remapped.fixed)
    }
}

class CalcAndRoundTest {
    private fun c(s: String) = com.splitworse.app.domain.Calc.paise(s)

    @Test fun sums() {
        assertEquals(37_550L, c("250+80+45.5"))
        assertEquals(130_000L, c("1500-200"))
        assertEquals(9_950L, c("99,50"))
        assertEquals(11_824L, c("118.236"))
        assertEquals(48_095L, c("360.95+120"))
        assertEquals(null, c("5-10"))
        assertEquals(null, c("250+"))
        assertEquals(null, c("1.2.3"))
        assertEquals(25_000L, com.splitworse.app.domain.Calc.paise("250+", lenient = true))
        assertEquals("12+3", com.splitworse.app.domain.Calc.cleanInput("12×+3"))
        assertTrue(com.splitworse.app.domain.Calc.isExpression("2+2"))
        assertTrue(!com.splitworse.app.domain.Calc.isExpression("250.5"))
    }

    @Test fun restaurantExample() {
        // 5 friends, ₹2,600.50 bill. Everyone had biryani; four had a drink too; one didn't.
        // Tax + water is whatever's left, shared by all five, the non-drinker included.
        val items = mapOf(
            "a" to 36_095L + 12_000L, "b" to 36_095L + 12_000L, "c" to 36_095L + 12_000L,
            "d" to 36_095L + 12_000L, "e" to 36_095L,
        )
        val total = 260_050L
        val r = (customShares(total, items, listOf("a", "b", "c", "d", "e")) as SplitResult.Ok).shares
        val shared = total - items.values.sum() // tax + water = ₹316.70, ₹63.34 each
        assertEquals(total, r.values.sum())
        assertEquals(36_095L + shared / 5, r["e"])
        assertEquals(r["a"]!! - r["e"]!!, 12_000L) // the drinkers pay exactly the drink extra
    }

    @Test fun roundingGoesToPayer() {
        // ₹1000.50 over 3: 333.50, 333.50, 333.50 → 334 each = 1002 → payer takes −1.50.
        val raw = mapOf("p" to 33_350L, "a" to 33_350L, "b" to 33_350L)
        val r = com.splitworse.app.domain.roundShares(raw, 100_050, "p")
        assertEquals(mapOf("p" to 33_250L, "a" to 33_400L, "b" to 33_400L), r)
        assertEquals(100_050L, r.values.sum())
    }

    @Test fun roundingPayerOutsideSplit() {
        // Payer not in the split and the leftover is negative: the biggest share takes it.
        val raw = mapOf("a" to 4_975L, "b" to 4_975L)
        val r = com.splitworse.app.domain.roundShares(raw, 9_950, "p")
        assertEquals(9_950L, r.values.sum()); assertTrue(r.values.all { it >= 0 }); assertTrue("p" !in r)
        // Leftover positive: payer absorbs it as a tiny share.
        val r2 = com.splitworse.app.domain.roundShares(mapOf("a" to 5_025L, "b" to 5_025L), 10_050, "p")
        assertEquals(mapOf("a" to 5_000L, "b" to 5_000L, "p" to 50L), r2)
    }

    @Test fun roundedSpecSurvivesJsonAndRemap() {
        val base = SplitSpec.Equal(listOf("a", "b", "c"))
        val spec: SplitSpec = SplitSpec.Exact(mapOf("a" to 33_400L, "b" to 33_400L, "c" to 33_250L), base = base, exprs = mapOf("a" to "200+134"))
        val json = OpJson.encodeToString(SplitSpec.serializer(), spec)
        val back = OpJson.decodeFromString(SplitSpec.serializer(), json) as SplitSpec.Exact
        assertEquals(spec, back)
        val m = back.remap { if (it == "c") "z" else it } as SplitSpec.Exact
        assertEquals(SplitSpec.Equal(listOf("a", "b", "z")), m.base)
    }
}

class BillTest {
    @Test fun restaurantBill() {
        // 5 friends: biryani each, drinks for 4 (not e), GST + water for everyone.
        val all = listOf("a", "b", "c", "d", "e")
        val items = listOf(
            com.splitworse.app.domain.BillItem("Biryani", 5 * 36_095L, all),
            com.splitworse.app.domain.BillItem("Drinks", 48_000L, listOf("a", "b", "c", "d")),
            com.splitworse.app.domain.BillItem("GST", 9_025L, all),
            com.splitworse.app.domain.BillItem("Water", 4_000L, all),
        )
        val r = (com.splitworse.app.domain.billShares(items) as SplitResult.Ok).shares
        assertEquals(items.sumOf { it.amount }, r.values.sum())
        assertEquals(36_095L + 1_805L + 800L, r["e"])          // biryani + GST share + water share
        assertEquals(r["e"]!! + 12_000L, r["a"])               // drinkers pay ₹120 more
    }

    @Test fun billErrorsAndJson() {
        assertTrue((com.splitworse.app.domain.billShares(emptyList()) as SplitResult.Error).message.contains("Add an item"))
        assertTrue((com.splitworse.app.domain.billShares(listOf(com.splitworse.app.domain.BillItem("Tea", 100, emptyList()))) as SplitResult.Error).message.contains("Tea"))
        val spec: SplitSpec = SplitSpec.Exact(mapOf("a" to 150L, "b" to 50L), items = listOf(
            com.splitworse.app.domain.BillItem("Tea", 100, listOf("a", "b")), com.splitworse.app.domain.BillItem("Cake", 100, listOf("a"))))
        val back = OpJson.decodeFromString(SplitSpec.serializer(), OpJson.encodeToString(SplitSpec.serializer(), spec))
        assertEquals(spec, back)
        assertEquals(listOf("z", "b"), (back.remap { if (it == "a") "z" else it } as SplitSpec.Exact).items!![0].members)
    }
}
