package com.splitworse.app.data

import com.splitworse.app.domain.Category
import com.splitworse.app.domain.ExpenseData
import com.splitworse.app.domain.SplitSpec
import java.time.LocalDate

/** Sample groups for the test-build demo mode (see SplitworseApp.startDemo). */
object DemoData {
    fun seed(repo: Repository) {
        val me = repo.me
        val today = LocalDate.now().toEpochDay()
        fun ids(g: String) = repo.state.value.groups[g]!!.members.keys.toList()
        fun idOf(g: String, name: String) = repo.state.value.groups[g]!!.members.values.first { it.name == name }.id
        fun spend(g: String, what: String, rupees: Long, cat: Category, payer: String, daysAgo: Long, notes: String = ""): String =
            repo.addExpense(g, ExpenseData(what, rupees * 100, today - daysAgo, cat.name, notes, mapOf(payer to rupees * 100), SplitSpec.Equal(ids(g))))

        val goa = repo.createGroup("Goa Trip", "TRIP", "Sam", listOf("Ravi", "Priya", "Arjun"))
        val ravi = idOf(goa, "Ravi"); val priya = idOf(goa, "Priya"); val arjun = idOf(goa, "Arjun")
        val dinner = spend(goa, "Beach shack dinner", 3240, Category.FOOD, me, 1, "Prawns + 2 rounds of drinks")
        spend(goa, "Cab to airport", 1450, Category.TRANSPORT, ravi, 2)
        spend(goa, "Hotel, 2 nights", 12800, Category.STAY, priya, 3)
        spend(goa, "Scuba diving", 6000, Category.ENTERTAINMENT, me, 3)
        spend(goa, "Scooter fuel", 600, Category.FUEL, arjun, 4)
        spend(goa, "Flights BLR–GOI", 18400, Category.TRAVEL, me, 35)
        repo.addPayment(goa, arjun, me, 100000, today, "via GPay")
        repo.addComment(goa, dinner, "Ravi skipped drinks, adjust later?")

        val flat = repo.createGroup("Flat 302", "HOME", "Sam", listOf("Karan"))
        val karan = idOf(flat, "Karan")
        spend(flat, "December rent", 24000, Category.RENT, me, 6)
        spend(flat, "Electricity bill", 2310, Category.UTILITIES, karan, 5)
        spend(flat, "Groceries", 1860, Category.GROCERIES, me, 2)
        spend(flat, "Pharmacy", 420, Category.HEALTH, karan, 9)

        val weekend = repo.createGroup("Weekend plans", "OTHER", "Sam", listOf("Meera", "Dev"))
        spend(weekend, "Movie tickets", 1200, Category.ENTERTAINMENT, idOf(weekend, "Meera"), 8)
        spend(weekend, "Shopping", 3600, Category.SHOPPING, me, 8)
    }
}
