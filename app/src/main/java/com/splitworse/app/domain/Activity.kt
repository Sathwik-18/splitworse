package com.splitworse.app.domain

import com.splitworse.app.data.Op
import com.splitworse.app.data.OpBody

/** One line in the activity feed (and in notifications). */
data class Activity(
    val opId: String,
    val groupId: String,
    val groupName: String,
    val author: String,
    val millis: Long,
    val emoji: String,
    val text: String,
    val expenseId: String? = null,
)

/**
 * Turns an op into a sentence like "Ravi added "Dinner" (₹1,200) · you owe ₹400".
 * Uses the group's current state for names, so renamed people show their new name.
 * Returns null for ops not worth showing.
 */
fun describe(op: Op, g: Group, me: String): Activity? {
    fun name(id: String) = g.resolve(id).let { if (it == me) "You" else g.members[it]?.name ?: "Someone" }
    fun desc(expenseId: String) = g.expenses[expenseId]?.data?.description?.let { "\"$it\"" } ?: "an expense"
    val who = name(op.author)

    var emoji = g.type.emoji
    var expenseId: String? = null
    val text: String = when (val b = op.body) {
        is OpBody.CreateGroup -> "$who created the group"
        is OpBody.UpdateGroup -> "$who changed the group settings"
        OpBody.DeleteGroup -> "$who deleted the group"
        OpBody.RestoreGroup -> "$who restored the group"
        is OpBody.AddMember -> if (b.isPlaceholder) "$who added ${b.name}" else "$who joined the group"
        is OpBody.ClaimPlaceholder -> "$who joined the group"
        is OpBody.RenameMember -> if (g.resolve(b.memberId) == g.resolve(op.author)) "$who changed their name to ${b.name}"
            else "$who renamed someone to ${b.name}"
        is OpBody.RemoveMember -> if (g.resolve(b.memberId) == g.resolve(op.author)) "$who left the group"
            else "$who removed ${name(b.memberId)}"
        is OpBody.AddExpense -> {
            emoji = Category.of(b.data.category).emoji
            expenseId = b.expenseId
            val effect = g.expenses[b.expenseId]?.effectOn(me) ?: 0L
            val yours = when {
                effect < 0 -> " · you owe ${Money.format(-effect)}"
                effect > 0 && g.resolve(op.author) != me -> " · you get back ${Money.format(effect)}"
                else -> ""
            }
            "$who added \"${b.data.description}\" (${Money.format(b.data.amount)})$yours"
        }
        is OpBody.EditExpense -> { expenseId = b.expenseId; emoji = "✏️"; "$who edited ${desc(b.expenseId)}" }
        is OpBody.DeleteExpense -> { expenseId = b.expenseId; emoji = "🗑️"; "$who deleted ${desc(b.expenseId)}" }
        is OpBody.RestoreExpense -> { expenseId = b.expenseId; emoji = "↩️"; "$who restored ${desc(b.expenseId)}" }
        is OpBody.AddPayment -> {
            emoji = "💸"
            val by = if (g.resolve(op.author) != g.resolve(b.from)) " (recorded by $who)" else ""
            "${name(b.from)} paid ${name(b.to)} ${Money.format(b.amount)}$by"
        }
        is OpBody.DeletePayment -> { emoji = "🗑️"; "$who deleted a payment" }
        is OpBody.RestorePayment -> { emoji = "↩️"; "$who restored a payment" }
        is OpBody.AddComment -> {
            emoji = "💬"
            expenseId = b.expenseId
            "$who commented on ${desc(b.expenseId)}: \"${b.text.take(80)}\""
        }
        is OpBody.DeleteComment -> return null
        is OpBody.SetUpi -> return null
    }
    return Activity(op.id, g.id, g.name, g.resolve(op.author), op.clock.millis, emoji, text, expenseId)
}
