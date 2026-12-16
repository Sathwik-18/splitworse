package com.splitworse.app.domain

/**
 * Everyone you share a group with, added up across all your groups.
 *
 * Real people keep one id everywhere, so they merge automatically. People added by name only
 * (placeholders) get a different id in every group, so they are matched by name instead.
 */
data class PersonGroup(val group: Group, val memberId: String, val net: Long) // net > 0: they owe you

data class PersonSummary(
    val key: String,
    val name: String,
    val onApp: Boolean,
    val groups: List<PersonGroup>,
) {
    /** Positive: they owe you overall. Negative: you owe them. */
    val net: Long get() = groups.sumOf { it.net }
}

fun personKey(m: Member): String = if (m.isPlaceholder) "name:" + m.name.trim().lowercase() else m.id

/** What [them] owes [me] in this group, following the group's own "who pays whom" suggestions. */
fun netBetween(transfers: List<Transfer>, me: String, them: String): Long =
    transfers.sumOf { t ->
        when {
            t.from == them && t.to == me -> t.amount
            t.from == me && t.to == them -> -t.amount
            else -> 0L
        }
    }

/** Groups you're in (not deleted, not removed from). */
fun myGroups(groups: Collection<Group>, me: String): List<Group> =
    groups.filter { !it.deleted && it.members[me]?.removed == false }

fun people(groups: Collection<Group>, me: String): List<PersonSummary> {
    val byKey = LinkedHashMap<String, MutableList<Pair<Member, PersonGroup>>>()
    for (g in myGroups(groups, me)) {
        val transfers = g.suggestedTransfers()
        for (m in g.members.values) {
            if (m.id == me || m.id in g.aliases) continue
            val net = netBetween(transfers, me, m.id)
            // Someone removed from a group only matters there if money is still open.
            if (m.removed && net == 0L) continue
            byKey.getOrPut(personKey(m)) { mutableListOf() } += m to PersonGroup(g, m.id, net)
        }
    }
    return byKey.map { (key, list) ->
        val real = list.firstOrNull { !it.first.isPlaceholder }?.first
        PersonSummary(
            key = key,
            name = (real ?: list.first().first).name,
            onApp = real != null,
            groups = list.map { it.second }.sortedByDescending { kotlin.math.abs(it.net) },
        )
    }.sortedWith(compareByDescending<PersonSummary> { kotlin.math.abs(it.net) }.thenBy { it.name.lowercase() })
}

/** One row of someone's history: an expense or a payment, in a group. */
sealed class HistoryItem(val group: Group, val epochDay: Long, val createdAt: Long) {
    class Exp(group: Group, val expense: Expense) : HistoryItem(group, expense.data.epochDay, expense.createdAt)
    class Pay(group: Group, val payment: Payment) : HistoryItem(group, payment.epochDay, payment.createdAt)
}

private fun Expense.involves(id: String) = id in data.payers || (shares[id] ?: 0L) != 0L

/**
 * History for a person. For [me] alone it's everything you're part of; for someone else it's
 * what the two of you share: expenses you're both in, and payments between you.
 */
fun history(groups: Collection<Group>, me: String, ids: Map<String, String>): List<HistoryItem> {
    val out = mutableListOf<HistoryItem>()
    for (g in myGroups(groups, me)) {
        val them = ids[g.id] ?: continue
        for (e in g.activeExpenses) if (e.involves(them) && (them == me || e.involves(me))) out += HistoryItem.Exp(g, e)
        for (p in g.activePayments) {
            val ok = if (them == me) p.from == me || p.to == me
            else (p.from == me && p.to == them) || (p.from == them && p.to == me)
            if (ok) out += HistoryItem.Pay(g, p)
        }
    }
    return out.sortedWith(compareByDescending<HistoryItem> { it.epochDay }.thenByDescending { it.createdAt })
}
