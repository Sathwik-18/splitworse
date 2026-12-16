package com.splitworse.app

import com.splitworse.app.domain.Expense
import com.splitworse.app.domain.ExpenseData
import com.splitworse.app.domain.Group
import com.splitworse.app.domain.GroupType
import com.splitworse.app.domain.HistoryItem
import com.splitworse.app.domain.Member
import com.splitworse.app.domain.SplitResult
import com.splitworse.app.domain.SplitSpec
import com.splitworse.app.domain.computeShares
import com.splitworse.app.domain.history
import com.splitworse.app.domain.people
import org.junit.Assert.assertEquals
import org.junit.Test

class PeopleTest {
    private fun exp(id: String, amount: Long, payer: String, among: List<String>) = Expense(
        id, ExpenseData(id, amount, 0, payers = mapOf(payer to amount), split = SplitSpec.Equal(among)),
        (SplitSpec.Equal(among).computeShares(amount) as SplitResult.Ok).shares, false, payer, 0, 0,
    )

    private fun group(id: String, members: List<Member>, vararg es: Expense) = Group(
        id, id, GroupType.TRIP, simplifyDebts = false, deleted = false, createdAt = 0,
        members = members.associateBy { it.id }, expenses = es.associateBy { it.id },
    )

    @Test fun addsUpAcrossGroupsAndMergesPlaceholdersByName() {
        val me = Member("me", "Sai", false)
        val ravi = Member("ravi", "Ravi", false)
        // Goa: I pay 900 for me, Ravi, and placeholder Arjun → Ravi owes 300, Arjun owes 300.
        val goa = group("goa", listOf(me, ravi, Member("ph1", "Arjun", true)), exp("hotel", 900, "me", listOf("me", "ravi", "ph1")))
        // Flat: Ravi pays 200 for me and him → I owe Ravi 100. Arjun again as a different placeholder id.
        val flat = group(
            "flat", listOf(me, ravi, Member("ph2", "arjun ", true)),
            exp("milk", 200, "ravi", listOf("me", "ravi")), exp("cab", 100, "me", listOf("me", "ph2")),
        )
        val ps = people(listOf(goa, flat), "me").associateBy { it.name.trim() }
        assertEquals(200L, ps.getValue("Ravi").net)          // 300 − 100
        assertEquals(2, ps.getValue("Ravi").groups.size)
        assertEquals(350L, ps.getValue("Arjun").net)         // 300 + 50, merged by name
        assertEquals(false, ps.getValue("Arjun").onApp)

        val shared = history(listOf(goa, flat), "me", mapOf("goa" to "ravi", "flat" to "ravi"))
        assertEquals(listOf("hotel", "milk"), shared.map { (it as HistoryItem.Exp).expense.id }.sorted())
        val mine = history(listOf(goa, flat), "me", mapOf("goa" to "me", "flat" to "me"))
        assertEquals(3, mine.size)
    }
}
