package com.splitworse.app.data

import com.splitworse.app.domain.ExpenseData
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Every change anyone makes is one Op. Ops are never edited or deleted, only added.
 * The app's state (groups, balances...) is rebuilt by replaying all ops in [clock] order.
 * In Phase 2 these same ops get encrypted and synced between phones.
 */
@Serializable
data class Op(
    val v: Int = 1,              // format version, lets old phones recognise newer ops later
    val id: String,
    val groupId: String,
    val author: String,          // member id of whoever made the change
    val clock: Clock,
    val body: OpBody,
)

/**
 * Hybrid logical clock: wall time plus a counter plus the device id.
 * Gives every op a unique, total order even if two phones act in the same millisecond.
 */
@Serializable
data class Clock(val millis: Long, val counter: Int, val device: String) : Comparable<Clock> {
    override fun compareTo(other: Clock) =
        compareValuesBy(this, other, { it.millis }, { it.counter }, { it.device })
}

class HybridClock(private val device: String) {
    private var last = Clock(0, 0, device)

    @Synchronized
    fun next(now: Long = System.currentTimeMillis()): Clock {
        last = if (now > last.millis) Clock(now, 0, device) else Clock(last.millis, last.counter + 1, device)
        return last
    }

    /** Called with ops from other phones so our next clock is always later. */
    @Synchronized
    fun observe(seen: Clock) {
        if (seen > last) last = Clock(seen.millis, seen.counter, device)
    }
}

@Serializable
sealed interface OpBody {
    @Serializable @SerialName("group.create")
    data class CreateGroup(val name: String, val type: String) : OpBody

    @Serializable @SerialName("group.update")
    data class UpdateGroup(val name: String, val type: String, val simplifyDebts: Boolean) : OpBody

    @Serializable @SerialName("group.delete")
    data object DeleteGroup : OpBody

    @Serializable @SerialName("group.restore")
    data object RestoreGroup : OpBody

    @Serializable @SerialName("member.add")
    data class AddMember(val memberId: String, val name: String, val isPlaceholder: Boolean) : OpBody

    @Serializable @SerialName("member.rename")
    data class RenameMember(val memberId: String, val name: String) : OpBody

    /** A friend who joined takes over a placeholder ("Ravi") added before they had the app. */
    @Serializable @SerialName("member.claim")
    data class ClaimPlaceholder(val placeholderId: String, val name: String) : OpBody

    @Serializable @SerialName("member.remove")
    data class RemoveMember(val memberId: String) : OpBody

    @Serializable @SerialName("expense.add")
    data class AddExpense(val expenseId: String, val data: ExpenseData) : OpBody

    @Serializable @SerialName("expense.edit")
    data class EditExpense(val expenseId: String, val data: ExpenseData) : OpBody

    @Serializable @SerialName("expense.delete")
    data class DeleteExpense(val expenseId: String) : OpBody

    @Serializable @SerialName("expense.restore")
    data class RestoreExpense(val expenseId: String) : OpBody

    @Serializable @SerialName("payment.add")
    data class AddPayment(
        val paymentId: String,
        val from: String,
        val to: String,
        val amount: Long,
        val epochDay: Long,
        val note: String = "",
    ) : OpBody

    @Serializable @SerialName("payment.delete")
    data class DeletePayment(val paymentId: String) : OpBody

    @Serializable @SerialName("payment.restore")
    data class RestorePayment(val paymentId: String) : OpBody

    /** The author's UPI ID for this group, so others can pay them in one tap. Empty = removed. */
    @Serializable @SerialName("member.upi")
    data class SetUpi(val upi: String) : OpBody

    @Serializable @SerialName("comment.add")
    data class AddComment(val commentId: String, val expenseId: String, val text: String) : OpBody

    @Serializable @SerialName("comment.delete")
    data class DeleteComment(val commentId: String) : OpBody
}

val OpJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    classDiscriminator = "t"
}
