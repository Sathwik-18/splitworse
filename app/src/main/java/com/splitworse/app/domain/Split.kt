package com.splitworse.app.domain

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * How an expense is divided. We store what the user typed (the "spec"), not the result,
 * and every phone computes the same shares from it with [computeShares].
 * Keys are member ids.
 */
@Serializable
sealed interface SplitSpec {
    /** Same amount for everyone listed. */
    @Serializable @SerialName("equal")
    data class Equal(val members: List<String>) : SplitSpec

    /**
     * Exact paise per person; must add up to the total.
     * When made with the "Custom" split, [fixed] and [rest] remember what was typed
     * (fixed amounts, and who shares what's left equally) so the form can reopen it the
     * same way. Older app versions ignore these two and just read [amounts].
     */
    @Serializable @SerialName("exact")
    data class Exact(
        val amounts: Map<String, Long>,
        val fixed: Map<String, Long>? = null,
        val rest: List<String>? = null,
        /** Sums typed per person (e.g. "250+80"), so everyone can see how a number was made. */
        val exprs: Map<String, String>? = null,
        /**
         * Set when "Round to whole ₹" was on: the split as entered, before rounding.
         * [amounts] holds the rounded result, which is what every phone (old ones too) uses.
         */
        val base: SplitSpec? = null,
        /** Set for an itemised bill: each line and who shared it. [amounts] holds each person's total. */
        val items: List<BillItem>? = null,
    ) : SplitSpec

    /** Percentages in basis points (100% = 10000), so 33.33% is exact. Must add up to 100%. */
    @Serializable @SerialName("percent")
    data class Percent(val basisPoints: Map<String, Long>) : SplitSpec

    /** Ratios like 2:1:1. */
    @Serializable @SerialName("shares")
    data class Shares(val shares: Map<String, Long>) : SplitSpec

    /** Everyone listed splits (total - all adjustments) equally, then gets their own adjustment on top. */
    @Serializable @SerialName("adjust")
    data class Adjust(val adjustments: Map<String, Long>) : SplitSpec
}

/** Same split with member ids swapped (used when a placeholder is claimed). */
fun SplitSpec.remap(f: (String) -> String): SplitSpec = when (this) {
    is SplitSpec.Equal -> SplitSpec.Equal(members.map(f).distinct())
    is SplitSpec.Exact -> SplitSpec.Exact(
        amounts.remapKeys(f), fixed?.remapKeys(f), rest?.map(f)?.distinct(),
        exprs?.entries?.associate { (k, v) -> f(k) to v }, base?.remap(f),
        items?.map { it.copy(members = it.members.map(f).distinct()) },
    )
    is SplitSpec.Percent -> SplitSpec.Percent(basisPoints.remapKeys(f))
    is SplitSpec.Shares -> SplitSpec.Shares(shares.remapKeys(f))
    is SplitSpec.Adjust -> SplitSpec.Adjust(adjustments.remapKeys(f))
}

/** Renames keys; if two keys become the same, their values are added together. */
fun Map<String, Long>.remapKeys(f: (String) -> String): Map<String, Long> {
    val out = LinkedHashMap<String, Long>()
    for ((k, v) in this) out[f(k)] = (out[f(k)] ?: 0L) + v
    return out
}

sealed interface SplitResult {
    data class Ok(val shares: Map<String, Long>) : SplitResult
    data class Error(val message: String) : SplitResult
}

/** Works out each person's share in paise. Shares always add up to exactly [total]. */
fun SplitSpec.computeShares(total: Long): SplitResult {
    if (total <= 0) return SplitResult.Error("Enter an amount")
    return when (this) {
        is SplitSpec.Equal ->
            if (members.isEmpty()) SplitResult.Error("Pick at least one person")
            else ok(distribute(total, members.distinct().associateWith { 1L }))

        is SplitSpec.Exact -> {
            if (amounts.values.any { it < 0 }) return SplitResult.Error("Amounts can't be negative")
            val diff = total - amounts.values.sum()
            when {
                diff > 0 -> SplitResult.Error("${Money.format(diff)} left to assign")
                diff < 0 -> SplitResult.Error("${Money.format(-diff)} more than the total")
                else -> ok(amounts)
            }
        }

        is SplitSpec.Percent -> {
            if (basisPoints.values.any { it < 0 }) return SplitResult.Error("Percentages can't be negative")
            val sum = basisPoints.values.sum()
            if (sum != 10_000L) SplitResult.Error("Adds up to ${Money.plain(sum)}%, needs to be 100%")
            else ok(distribute(total, basisPoints))
        }

        is SplitSpec.Shares -> {
            if (shares.values.any { it < 0 }) return SplitResult.Error("Shares can't be negative")
            if (shares.values.sum() == 0L) SplitResult.Error("Give at least one person a share")
            else ok(distribute(total, shares))
        }

        is SplitSpec.Adjust -> {
            if (adjustments.isEmpty()) return SplitResult.Error("Pick at least one person")
            val rest = total - adjustments.values.sum()
            if (rest < 0) return SplitResult.Error("Adjustments are more than the total")
            val base = distribute(rest, adjustments.keys.associateWith { 1L })
            val result = adjustments.mapValues { (id, adj) -> base.getValue(id) + adj }
            if (result.values.any { it < 0 }) SplitResult.Error("Someone's share would go below ₹0")
            else ok(result)
        }
    }
}

private fun ok(shares: Map<String, Long>) = SplitResult.Ok(shares.filterValues { it != 0L })

/**
 * Splits [total] paise in proportion to [weights]. Leftover paise from rounding go one each
 * to the people with the largest rounding loss (ties broken by id), so the result is the
 * same on every phone and adds up exactly. Example: 100 over 3 equal weights -> 34, 33, 33.
 */
fun distribute(total: Long, weights: Map<String, Long>): Map<String, Long> {
    val ids = weights.keys.sorted()
    val sumW = weights.values.sum()
    if (sumW == 0L) return ids.associateWith { 0L }
    val base = HashMap<String, Long>()
    val remainder = HashMap<String, Long>()
    for (id in ids) {
        val exact = total * weights.getValue(id)
        base[id] = exact / sumW
        remainder[id] = exact % sumW
    }
    var leftover = total - base.values.sum()
    for (id in ids.sortedWith(compareByDescending<String> { remainder.getValue(it) }.thenBy { it })) {
        if (leftover == 0L) break
        base[id] = base.getValue(id) + 1
        leftover--
    }
    return ids.associateWith { base.getValue(it) }
}

/**
 * The "Custom" split: people in [fixed] pay that amount, and whatever is left of [total]
 * is split equally among [rest]. Someone can be in both (a fixed extra plus an equal share).
 */
fun customShares(total: Long, fixed: Map<String, Long>, rest: Collection<String>): SplitResult {
    if (total <= 0) return SplitResult.Error("Enter an amount")
    if (fixed.values.any { it < 0 }) return SplitResult.Error("Amounts can't be negative")
    val left = total - fixed.values.sum()
    if (left < 0) return SplitResult.Error("${Money.format(-left)} more than the total")
    if (left > 0 && rest.isEmpty()) return SplitResult.Error("${Money.format(left)} left. Pick who splits it")
    val equal = if (rest.isEmpty()) emptyMap() else distribute(left, rest.distinct().associateWith { 1L })
    val out = LinkedHashMap<String, Long>()
    for ((id, v) in fixed) out[id] = v
    for ((id, v) in equal) out[id] = (out[id] ?: 0L) + v
    return ok(out)
}

/** One line on an itemised bill ("Biryani ₹360.95", "GST ₹96.50") and who shares it. */
@Serializable
data class BillItem(val name: String, val amount: Long, val members: List<String>)

/**
 * Each person's total for an itemised bill: every line is split equally between the people
 * on it (paise spread the same way as everywhere else), then added up per person.
 */
fun billShares(items: List<BillItem>): SplitResult {
    if (items.isEmpty()) return SplitResult.Error("Add an item")
    val out = LinkedHashMap<String, Long>()
    for (item in items) {
        val label = item.name.ifBlank { "an item" }
        if (item.amount <= 0) return SplitResult.Error("Add a price for $label")
        if (item.members.isEmpty()) return SplitResult.Error("Pick who shared $label")
        for ((id, v) in distribute(item.amount, item.members.distinct().associateWith { 1L })) out[id] = (out[id] ?: 0L) + v
    }
    return ok(out)
}
