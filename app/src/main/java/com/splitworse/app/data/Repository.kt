package com.splitworse.app.data

import android.content.Context
import com.splitworse.app.domain.ExpenseData
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * The op log on disk: one op per line, append-only. Each line is encrypted with this phone's
 * [localKey] (lines from Phase 1 that are still plain JSON are read and then re-encrypted).
 */
class OpLog(private val file: File, private val localKey: ByteArray) {
    fun readAll(): List<Op> {
        if (!file.exists()) return emptyList()
        var hadPlain = false
        val ops = file.readLines().mapNotNull { line ->
            when {
                line.isBlank() -> null
                line.startsWith("{") -> { hadPlain = true; decode(line) }
                else -> runCatching { decode(String(Aes.open(localKey, line.unb64()))) }.getOrNull()
            }
        }
        if (hadPlain) rewrite(ops)
        return ops
    }

    private fun decode(json: String) = runCatching { OpJson.decodeFromString(Op.serializer(), json) }.getOrNull()
    private fun encode(op: Op) = Aes.seal(localKey, OpJson.encodeToString(Op.serializer(), op).toByteArray()).b64()

    fun append(ops: List<Op>) {
        if (ops.isEmpty()) return
        FileOutputStream(file, true).use { out ->
            out.write(ops.joinToString("") { encode(it) + "\n" }.toByteArray())
            out.fd.sync() // make sure it's really on disk before we show it as saved
        }
    }

    fun rewrite(ops: List<Op>) {
        val tmp = File(file.path + ".tmp")
        tmp.writeText(ops.joinToString("") { encode(it) + "\n" })
        tmp.renameTo(file)
    }

    companion object {
        /** Phase 1 used a random id for "you"; swap it for your account id before anything is uploaded. */
        fun migratePlainIds(file: File, oldId: String, newId: String) {
            if (!file.exists() || oldId == newId) return
            val lines = file.readLines()
            if (lines.none { it.startsWith("{") && it.contains(oldId) }) return
            file.writeText(lines.joinToString("") { (if (it.startsWith("{")) it.replace(oldId, newId) else it) + "\n" })
        }
    }
}

/** Who "you" are on this phone. Phase 2 links this to your Google account. */
class Profile(context: Context) {
    private val prefs = context.getSharedPreferences("profile", Context.MODE_PRIVATE)

    val userId: String = prefs.getString("userId", null) ?: newId().also { prefs.edit().putString("userId", it).apply() }
    val deviceId: String = prefs.getString("deviceId", null) ?: newId().also { prefs.edit().putString("deviceId", it).apply() }

    var name: String
        get() = prefs.getString("name", "").orEmpty()
        set(value) = prefs.edit().putString("name", value.trim()).apply()

    /** When you last opened the Activity screen (millis). */
    var activitySeenAt: Long
        get() = prefs.getLong("activitySeenAt", 0L)
        set(value) = prefs.edit().putLong("activitySeenAt", value).apply()

    /** Your UPI ID (shared, encrypted, with your groups). */
    var upi: String
        get() = prefs.getString("upi", "").orEmpty()
        set(value) = prefs.edit().putString("upi", value.trim()).apply()

    /** Whether the "allow background activity" tip was dismissed. */
    var batteryTipDismissed: Boolean
        get() = prefs.getBoolean("batteryTipDismissed", false)
        set(value) = prefs.edit().putBoolean("batteryTipDismissed", value).apply()
}

fun newId(): String = UUID.randomUUID().toString()

/**
 * The only way screens change data. Each action becomes an op, which is saved to the log
 * and applied to [state]. Screens just watch [state]. Ops from friends' phones arrive
 * through [receive]; our own new ops are handed to [onLocalOp] so Sync can upload them.
 */
class Repository(private val log: OpLog, val me: String, deviceId: String) {
    private val clock = HybridClock(deviceId)
    private val ops = log.readAll().sortedBy { it.clock }.toMutableList()
    private val known = ops.mapTo(HashSet()) { it.id }
    private val _state = MutableStateFlow(replay(ops))
    val state: StateFlow<AppState> = _state.asStateFlow()

    @Volatile
    var onLocalOp: ((Op) -> Unit)? = null

    init {
        ops.lastOrNull()?.let { clock.observe(it.clock) }
    }

    @Synchronized
    fun has(opId: String) = opId in known

    @Synchronized
    fun allOps(): List<Op> = ops.toList()

    @Synchronized
    private fun submit(groupId: String, body: OpBody) {
        val op = Op(id = newId(), groupId = groupId, author = me, clock = clock.next(), body = body)
        log.append(listOf(op))
        ops += op
        known += op.id
        _state.value = _state.value.apply(op) // our newest op is always last, so no full replay needed
        onLocalOp?.invoke(op)
    }

    /** Ops downloaded from Firestore (already decrypted and checked). */
    @Synchronized
    fun receive(incoming: List<Op>) {
        val fresh = incoming.filter { it.id !in known }.distinctBy { it.id }.sortedBy { it.clock }
        if (fresh.isEmpty()) return
        val last = ops.lastOrNull()?.clock
        log.append(fresh)
        fresh.forEach { known += it.id; clock.observe(it.clock) }
        ops += fresh
        if (last == null || fresh.first().clock > last) {
            _state.value = fresh.fold(_state.value) { s, op -> s.apply(op) }
        } else {
            ops.sortBy { it.clock } // an older op arrived late: rebuild everything in the right order
            _state.value = replay(ops)
        }
    }

    // Groups
    fun createGroup(name: String, type: String, myName: String, placeholders: List<String>): String {
        val id = newId()
        submit(id, OpBody.CreateGroup(name.trim(), type))
        submit(id, OpBody.AddMember(me, myName, isPlaceholder = false))
        placeholders.map { it.trim() }.filter { it.isNotEmpty() }.forEach { addPlaceholder(id, it) }
        return id
    }

    fun updateGroup(groupId: String, name: String, type: String, simplifyDebts: Boolean) =
        submit(groupId, OpBody.UpdateGroup(name.trim(), type, simplifyDebts))

    fun deleteGroup(groupId: String) = submit(groupId, OpBody.DeleteGroup)
    fun restoreGroup(groupId: String) = submit(groupId, OpBody.RestoreGroup)

    // Members
    fun addPlaceholder(groupId: String, name: String): String =
        newId().also { submit(groupId, OpBody.AddMember(it, name.trim(), isPlaceholder = true)) }

    fun renameMember(groupId: String, memberId: String, name: String) =
        submit(groupId, OpBody.RenameMember(memberId, name.trim()))

    fun removeMember(groupId: String, memberId: String) = submit(groupId, OpBody.RemoveMember(memberId))

    /** You joined via invite and you're new to the group. */
    fun joinAsNewMember(groupId: String, name: String) = submit(groupId, OpBody.AddMember(me, name.trim(), isPlaceholder = false))

    /** You joined via invite and you are one of the placeholders. */
    fun claimPlaceholder(groupId: String, placeholderId: String, name: String) =
        submit(groupId, OpBody.ClaimPlaceholder(placeholderId, name.trim()))

    // Expenses
    fun addExpense(groupId: String, data: ExpenseData): String =
        newId().also { submit(groupId, OpBody.AddExpense(it, data)) }

    fun editExpense(groupId: String, expenseId: String, data: ExpenseData) =
        submit(groupId, OpBody.EditExpense(expenseId, data))

    fun deleteExpense(groupId: String, expenseId: String) = submit(groupId, OpBody.DeleteExpense(expenseId))
    fun restoreExpense(groupId: String, expenseId: String) = submit(groupId, OpBody.RestoreExpense(expenseId))

    // Payments
    fun addPayment(groupId: String, from: String, to: String, amount: Long, epochDay: Long, note: String): String =
        newId().also { submit(groupId, OpBody.AddPayment(it, from, to, amount, epochDay, note.trim())) }

    fun deletePayment(groupId: String, paymentId: String) = submit(groupId, OpBody.DeletePayment(paymentId))
    fun restorePayment(groupId: String, paymentId: String) = submit(groupId, OpBody.RestorePayment(paymentId))

    fun setUpi(groupId: String, upi: String) = submit(groupId, OpBody.SetUpi(upi.trim()))

    /** Shares your UPI ID with every group you're in (skips groups where it's already current). */
    fun setUpiEverywhere(upi: String) {
        for (g in state.value.groups.values) {
            val m = g.members[me] ?: continue
            if (!m.removed && m.upi != upi.trim()) setUpi(g.id, upi)
        }
    }

    // Comments
    fun addComment(groupId: String, expenseId: String, text: String) =
        submit(groupId, OpBody.AddComment(newId(), expenseId, text.trim()))

    fun deleteComment(groupId: String, commentId: String) = submit(groupId, OpBody.DeleteComment(commentId))
}
