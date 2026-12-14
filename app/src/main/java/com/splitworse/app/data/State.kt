package com.splitworse.app.data

import com.splitworse.app.domain.Comment
import com.splitworse.app.domain.Expense
import com.splitworse.app.domain.Group
import com.splitworse.app.domain.GroupType
import com.splitworse.app.domain.Member
import com.splitworse.app.domain.Payment
import com.splitworse.app.domain.SplitResult
import com.splitworse.app.domain.ExpenseData
import com.splitworse.app.domain.computeShares
import com.splitworse.app.domain.remap
import com.splitworse.app.domain.remapKeys

data class AppState(val groups: Map<String, Group> = emptyMap())

fun replay(ops: List<Op>): AppState = ops.sortedBy { it.clock }.fold(AppState()) { s, op -> s.apply(op) }

/** Applies one op. Ops that don't make sense (unknown group, unknown expense) are ignored. */
fun AppState.apply(op: Op): AppState {
    val at = op.clock.millis
    val body = op.body
    if (body is OpBody.CreateGroup) {
        if (op.groupId in groups) return this
        val g = Group(op.groupId, body.name, GroupType.of(body.type), simplifyDebts = true, deleted = false, createdAt = at)
        return copy(groups = groups + (g.id to g))
    }
    val g = groups[op.groupId] ?: return this
    val updated: Group = when (body) {
        is OpBody.CreateGroup -> g
        is OpBody.UpdateGroup -> g.copy(name = body.name, type = GroupType.of(body.type), simplifyDebts = body.simplifyDebts)
        OpBody.DeleteGroup -> g.copy(deleted = true)
        OpBody.RestoreGroup -> g.copy(deleted = false)

        is OpBody.AddMember ->
            if (body.memberId in g.members || body.memberId in g.aliases) g
            else g.copy(members = g.members + (body.memberId to Member(body.memberId, body.name, body.isPlaceholder)))
        is OpBody.ClaimPlaceholder -> claim(g, body.placeholderId, op.author, body.name)
        is OpBody.RenameMember -> g.members[g.resolve(body.memberId)]?.let {
            g.copy(members = g.members + (it.id to it.copy(name = body.name)))
        } ?: g
        is OpBody.RemoveMember -> g.members[g.resolve(body.memberId)]?.let {
            g.copy(members = g.members + (it.id to it.copy(removed = true)))
        } ?: g

        is OpBody.AddExpense -> {
            val data = body.data.remap(g::resolve)
            if (body.expenseId in g.expenses) g
            else g.copy(expenses = g.expenses + (body.expenseId to Expense(
                id = body.expenseId,
                data = data,
                shares = sharesOf(data),
                deleted = false,
                createdBy = op.author,
                createdAt = at,
                updatedAt = at,
            )))
        }
        is OpBody.EditExpense -> g.expenses[body.expenseId]?.let {
            val data = body.data.remap(g::resolve)
            g.copy(expenses = g.expenses + (it.id to it.copy(data = data, shares = sharesOf(data), updatedAt = at)))
        } ?: g
        is OpBody.DeleteExpense -> g.expenses[body.expenseId]?.let {
            g.copy(expenses = g.expenses + (it.id to it.copy(deleted = true, updatedAt = at)))
        } ?: g
        is OpBody.RestoreExpense -> g.expenses[body.expenseId]?.let {
            g.copy(expenses = g.expenses + (it.id to it.copy(deleted = false, updatedAt = at)))
        } ?: g

        is OpBody.AddPayment -> {
            if (body.paymentId in g.payments) g
            else g.copy(payments = g.payments + (body.paymentId to Payment(
                body.paymentId, g.resolve(body.from), g.resolve(body.to), body.amount, body.epochDay, body.note,
                deleted = false, createdBy = op.author, createdAt = at,
            )))
        }
        is OpBody.DeletePayment -> g.payments[body.paymentId]?.let {
            g.copy(payments = g.payments + (it.id to it.copy(deleted = true)))
        } ?: g
        is OpBody.RestorePayment -> g.payments[body.paymentId]?.let {
            g.copy(payments = g.payments + (it.id to it.copy(deleted = false)))
        } ?: g

        is OpBody.SetUpi -> g.members[g.resolve(op.author)]?.let {
            g.copy(members = g.members + (it.id to it.copy(upi = body.upi.trim())))
        } ?: g

        is OpBody.AddComment ->
            if (body.commentId in g.comments || body.expenseId !in g.expenses) g
            else g.copy(comments = g.comments + (body.commentId to Comment(body.commentId, body.expenseId, op.author, body.text, at)))
        // Only the person who wrote a comment can delete it.
        is OpBody.DeleteComment -> g.comments[body.commentId]?.takeIf { it.author == op.author }?.let {
            g.copy(comments = g.comments + (it.id to it.copy(deleted = true)))
        } ?: g
    }
    return copy(groups = groups + (g.id to updated))
}

/**
 * The person who wrote the op takes over a placeholder: every expense and payment that
 * mentioned the placeholder now points at them, and later ops using the old id are redirected.
 */
private fun claim(g: Group, placeholderId: String, by: String, name: String): Group {
    val ph = g.members[placeholderId] ?: return g
    if (!ph.isPlaceholder || ph.removed || by in g.members) return g
    val f = { id: String -> if (id == placeholderId) by else id }
    return g.copy(
        members = g.members - placeholderId + (by to Member(by, name, isPlaceholder = false, upi = ph.upi)),
        aliases = g.aliases + (placeholderId to by),
        expenses = g.expenses.mapValues { (_, e) -> e.copy(data = e.data.remap(f), shares = e.shares.remapKeys(f)) },
        payments = g.payments.mapValues { (_, p) -> p.copy(from = f(p.from), to = f(p.to)) },
        comments = g.comments.mapValues { (_, c) -> c.copy(author = f(c.author)) },
    )
}

private fun ExpenseData.remap(f: (String) -> String) =
    copy(payers = payers.remapKeys(f), split = split.remap(f))

private fun sharesOf(data: ExpenseData): Map<String, Long> =
    when (val r = data.split.computeShares(data.amount)) {
        is SplitResult.Ok -> r.shares
        is SplitResult.Error -> emptyMap() // can't happen for ops made by this app; validated before saving
    }
