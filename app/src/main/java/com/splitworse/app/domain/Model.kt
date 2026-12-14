package com.splitworse.app.domain

import kotlinx.serialization.Serializable

/** What the user entered for an expense. Stored inside AddExpense / EditExpense ops. */
@Serializable
data class ExpenseData(
    val description: String,
    val amount: Long,                 // paise
    val epochDay: Long,               // LocalDate.toEpochDay()
    val category: String = Category.GENERAL.name,
    val notes: String = "",
    val payers: Map<String, Long>,    // memberId -> paise paid, adds up to amount
    val split: SplitSpec,
    /** What was typed for the total when it was a sum, e.g. "250+80+45.5". Shown on the details screen. */
    val amountExpr: String? = null,
)

data class Member(
    val id: String,
    val name: String,
    val isPlaceholder: Boolean,       // added by name, not on the app yet
    val removed: Boolean = false,
    val upi: String = "",
)

data class Expense(
    val id: String,
    val data: ExpenseData,
    val shares: Map<String, Long>,    // computed from data.split
    val deleted: Boolean,
    val createdBy: String,
    val createdAt: Long,              // millis
    val updatedAt: Long,
) {
    /** What this expense does to a member's balance: paid minus their share. */
    fun effectOn(memberId: String): Long = (data.payers[memberId] ?: 0L) - (shares[memberId] ?: 0L)
}

data class Payment(
    val id: String,
    val from: String,                 // who handed over the money
    val to: String,                   // who received it
    val amount: Long,
    val epochDay: Long,
    val note: String,
    val deleted: Boolean,
    val createdBy: String,
    val createdAt: Long,
)

data class Comment(
    val id: String,
    val expenseId: String,
    val author: String,
    val text: String,
    val createdAt: Long,
    val deleted: Boolean = false,
)

data class Group(
    val id: String,
    val name: String,
    val type: GroupType,
    val simplifyDebts: Boolean,
    val deleted: Boolean,
    val createdAt: Long,
    val members: Map<String, Member> = emptyMap(),
    val expenses: Map<String, Expense> = emptyMap(),
    val payments: Map<String, Payment> = emptyMap(),
    val aliases: Map<String, String> = emptyMap(), // claimed placeholder id -> real member id
    val comments: Map<String, Comment> = emptyMap(),
) {
    fun resolve(id: String): String = aliases[id] ?: id

    val activeMembers get() = members.values.filter { !it.removed }
    val activeExpenses get() = expenses.values.filter { !it.deleted }
    val activePayments get() = payments.values.filter { !it.deleted }

    fun commentsOn(expenseId: String) = comments.values.filter { it.expenseId == expenseId && !it.deleted }.sortedBy { it.createdAt }

    /** Net balance per member. Positive = gets money back, negative = owes. Adds up to 0. */
    fun nets(): Map<String, Long> = netBalances(activeExpenses, activePayments)

    /** Who should pay whom, following the group's "simplify debts" setting. */
    fun suggestedTransfers(): List<Transfer> =
        if (simplifyDebts) simplify(nets()) else pairwise(activeExpenses, activePayments)
}

/** Rough UPI ID check: "name@bank". */
fun isValidUpi(upi: String) = Regex("""[A-Za-z0-9._-]{2,256}@[A-Za-z][A-Za-z0-9]{1,63}""").matches(upi.trim())

enum class GroupType(val label: String, val emoji: String, val pickable: Boolean = true) {
    TRIP("Trip", "✈️"), HOME("Home", "🏠"), FRIENDS("Friends", "🤝"), PARTY("Party", "🎉"), WORK("Work", "💼"),
    OTHER("Other", "👥"),
    /** No longer offered for new groups; kept so groups made before 1.4 still show their icon. */
    COUPLE("Couple", "💑", pickable = false);

    companion object {
        fun of(name: String) = entries.find { it.name == name } ?: OTHER
        val choices get() = entries.filter { it.pickable }
    }
}

enum class Category(val label: String, val emoji: String) {
    GENERAL("General", "🧾"),
    FOOD("Food & drink", "🍽️"),
    GROCERIES("Groceries", "🛒"),
    TRANSPORT("Cabs & transport", "🚕"),
    FUEL("Fuel", "⛽"),
    TRAVEL("Flights & trains", "🚆"),
    STAY("Stay", "🏨"),
    ENTERTAINMENT("Entertainment", "🎉"),
    SHOPPING("Shopping", "🛍️"),
    RENT("Rent", "🏠"),
    UTILITIES("Bills & utilities", "💡"),
    HEALTH("Health", "💊");

    companion object {
        fun of(name: String) = entries.find { it.name == name } ?: GENERAL
    }
}
