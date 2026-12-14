package com.splitworse.app.domain

/** "from" should pay "to" this many paise. */
data class Transfer(val from: String, val to: String, val amount: Long)

/** Positive = this person gets money back. Negative = they owe. Always adds up to 0. */
fun netBalances(expenses: Collection<Expense>, payments: Collection<Payment>): Map<String, Long> {
    val net = HashMap<String, Long>()
    for (e in expenses) {
        for ((id, paid) in e.data.payers) net[id] = (net[id] ?: 0) + paid
        for ((id, share) in e.shares) net[id] = (net[id] ?: 0) - share
    }
    for (p in payments) {
        // Paying someone back raises your balance and lowers theirs.
        net[p.from] = (net[p.from] ?: 0) + p.amount
        net[p.to] = (net[p.to] ?: 0) - p.amount
    }
    return net
}

/**
 * Fewest payments that settle everyone: repeatedly match whoever owes the most with whoever
 * is owed the most. Gives at most (people - 1) payments. Ties are broken by id so every phone
 * suggests the same thing.
 */
fun simplify(nets: Map<String, Long>): List<Transfer> {
    val owes = nets.filterValues { it < 0 }.mapValues { -it.value }.toMutableMap()
    val owed = nets.filterValues { it > 0 }.toMutableMap()
    val order = compareByDescending<Map.Entry<String, Long>> { it.value }.thenBy { it.key }
    val result = mutableListOf<Transfer>()
    while (owes.isNotEmpty() && owed.isNotEmpty()) {
        val d = owes.entries.sortedWith(order).first()
        val c = owed.entries.sortedWith(order).first()
        val x = minOf(d.value, c.value)
        result += Transfer(d.key, c.key, x)
        if (d.value == x) owes.remove(d.key) else owes[d.key] = d.value - x
        if (c.value == x) owed.remove(c.key) else owed[c.key] = c.value - x
    }
    return result
}

/**
 * Without simplifying: who owes whom based on who actually paid for them.
 * Each expense creates debts from the people who owe to the people who paid,
 * payments cancel debts, and each pair is netted to one direction.
 */
fun pairwise(expenses: Collection<Expense>, payments: Collection<Payment>): List<Transfer> {
    val owe = HashMap<Pair<String, String>, Long>() // (debtor, creditor) -> paise
    fun add(from: String, to: String, x: Long) {
        owe[from to to] = (owe[from to to] ?: 0) + x
    }
    for (e in expenses) {
        val ids = e.data.payers.keys + e.shares.keys
        for (t in simplify(ids.associateWith { e.effectOn(it) })) add(t.from, t.to, t.amount)
    }
    for (p in payments) add(p.to, p.from, p.amount) // a payment from A to B is like B now owing A

    val people = owe.keys.flatMap { listOf(it.first, it.second) }.toSortedSet()
    val result = mutableListOf<Transfer>()
    for (a in people) for (b in people) {
        if (a >= b) continue
        val d = (owe[a to b] ?: 0) - (owe[b to a] ?: 0)
        if (d > 0) result += Transfer(a, b, d) else if (d < 0) result += Transfer(b, a, -d)
    }
    return result.sortedByDescending { it.amount }
}

/** One line of "show the math": how an expense or payment moved a member's balance. */
data class LedgerLine(val title: String, val epochDay: Long, val delta: Long)

fun Group.ledgerFor(memberId: String, nameOf: (String) -> String): List<LedgerLine> {
    val lines = mutableListOf<LedgerLine>()
    for (e in activeExpenses) {
        val d = e.effectOn(memberId)
        if (d != 0L) lines += LedgerLine(e.data.description, e.data.epochDay, d)
    }
    for (p in activePayments) {
        if (p.from == memberId) lines += LedgerLine("Paid ${nameOf(p.to)}", p.epochDay, p.amount)
        if (p.to == memberId) lines += LedgerLine("Received from ${nameOf(p.from)}", p.epochDay, -p.amount)
    }
    return lines.sortedByDescending { it.epochDay }
}
