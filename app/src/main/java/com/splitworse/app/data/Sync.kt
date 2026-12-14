package com.splitworse.app.data

import android.content.Context
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.Serializable
import java.io.File
import java.util.Base64
import java.util.Date
import java.util.concurrent.Executors

/** What's inside an invite code / QR. The key never goes to Firebase. */
@Serializable
data class Invite(val g: String, val i: String, val v: Int, val k: String, val n: String) {
    fun encode(): String =
        PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(OpJson.encodeToString(serializer(), this).toByteArray())

    companion object {
        private const val PREFIX = "SW1."

        /** Accepts the bare code or a whole WhatsApp message containing it. */
        fun parse(text: String): Invite? {
            val code = Regex("""SW1\.[A-Za-z0-9_-]+""").find(text)?.value ?: return null
            return runCatching {
                OpJson.decodeFromString(serializer(), String(Base64.getUrlDecoder().decode(code.removePrefix(PREFIX))))
            }.getOrNull()
        }
    }
}

class InviteException(message: String) : Exception(message)

/**
 * Moves ops between this phone and Firestore.
 *
 *  Upload: every local op is encrypted with its group's key and written to groups/{g}/ops/{id}.
 *  Download: a live listener per group fetches ops newer than the last one seen, decrypts
 *  them and hands them to the repository.
 *
 * All upload work runs one at a time, in order, on a single background thread.
 */
class Sync(
    context: Context,
    private val db: FirebaseFirestore,
    private val uid: String,
    private val keyring: Keyring,
    private val backup: Backup,
    private val repo: Repository,
    /** Called with friends' new ops (for notifications). */
    private val onRemoteOps: (List<Op>) -> Unit = {},
) {
    private val serial = Dispatchers.IO.limitedParallelism(1)
    private val scope = CoroutineScope(SupervisorJob() + serial)
    private val listenerThread = Executors.newSingleThreadExecutor()
    private val listeners = HashMap<String, ListenerRegistration>()
    private val prefs = context.getSharedPreferences("sync", Context.MODE_PRIVATE)
    private val pushedFile = File(context.filesDir, "pushed.txt")
    private val pushed = HashSet<String>().apply { if (pushedFile.exists()) addAll(pushedFile.readLines()) }

    private val _problem = MutableStateFlow<String?>(null)
    /** A short message when something is wrong (shown as a banner), otherwise null. */
    val problem: StateFlow<String?> = _problem

    private fun group(g: String) = db.collection("groups").document(g)

    fun start() {
        repo.onLocalOp = { op -> scope.launch { push(op) } }
        keyring.data?.groups?.keys?.forEach(::listen)
        scope.launch {
            // Upload anything not yet uploaded: Phase 1 groups, or ops made while the app was closed mid-upload.
            repo.allOps().filter { it.id !in pushed }.forEach { push(it) }
        }
    }

    fun stop() {
        repo.onLocalOp = null
        listeners.values.forEach { it.remove() }
        listeners.clear()
        scope.cancel()
        listenerThread.shutdown()
    }

    // ---------------- Upload ----------------

    /** Gives a group created on this phone its key and registers it in Firestore. */
    private suspend fun ensureCloud(groupId: String): GroupKey {
        keyring.latest(groupId)?.let { return it }
        val key = GroupKey(1, Aes.newKey().b64())
        keyring.addGroupKey(groupId, key)
        db.batch()
            .set(group(groupId), mapOf("createdBy" to uid, "createdAt" to FieldValue.serverTimestamp(), "keyVersion" to 1))
            .set(group(groupId).collection("members").document(uid), mapOf("joinedAt" to FieldValue.serverTimestamp()))
            .commit() // queued offline if needed; Firestore sends writes in order, so ops below follow it
            .addOnFailureListener { report("Couldn't register a group: ${it.message}") }
        scope.launch { runCatching { backup.push() }.onFailure { report("Couldn't back up keys: ${it.message}") } }
        listen(groupId)
        return key
    }

    private suspend fun push(op: Op) {
        if (op.id in pushed) return
        val key = ensureCloud(op.groupId)
        val sealed = Aes.seal(key.bytes, OpJson.encodeToString(Op.serializer(), op).toByteArray(), aad(op.groupId, op.id, key.v))
        val ref = group(op.groupId).collection("ops").document(op.id)
        ref.set(mapOf("a" to uid, "kv" to key.v, "c" to sealed.b64(), "t" to FieldValue.serverTimestamp()))
            .addOnSuccessListener { markPushed(op.id) }
            .also {
                // Removing someone (or leaving) also revokes their access to the group's data.
                // Placeholders have no membership doc; deleting a missing doc is harmless.
                val body = op.body
                if (body is OpBody.RemoveMember) {
                    val target = repo.state.value.groups[op.groupId]?.resolve(body.memberId) ?: body.memberId
                    group(op.groupId).collection("members").document(target).delete()
                        .addOnFailureListener { report("Couldn't remove access: ${it.message}") }
                    if (target == uid) stopListening(op.groupId)
                }
            }
            .addOnFailureListener { e ->
                // Ops can't be overwritten, so "permission denied" usually means it's already there.
                ref.get().addOnSuccessListener { if (it.exists()) markPushed(op.id) else report("Upload failed: ${e.message}") }
            }
    }

    @Synchronized
    private fun markPushed(id: String) {
        if (pushed.add(id)) pushedFile.appendText(id + "\n")
    }

    // ---------------- Download ----------------

    @Synchronized
    fun listen(groupId: String) {
        if (groupId in listeners) return
        markFirstSync(groupId)
        listeners[groupId] = opsSince(groupId)
            .addSnapshotListener(listenerThread) { snap, err ->
                if (err != null) {
                    if (err.code != FirebaseFirestoreException.Code.PERMISSION_DENIED) report("Sync paused: ${err.message}")
                    return@addSnapshotListener
                }
                snap ?: return@addSnapshotListener
                process(groupId, snap.documentChanges.filter { it.type == DocumentChange.Type.ADDED }.map { it.document })
            }
    }

    /** One-off download for every group (used by the background check). */
    suspend fun fetchOnce() {
        val groups = keyring.data?.groups?.keys.orEmpty()
        for (g in groups) {
            markFirstSync(g)
            val docs = try {
                opsSince(g).get().await().documents
            } catch (e: FirebaseFirestoreException) {
                if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) continue else throw e
            }
            listenerThread.submit { process(g, docs) }.get()
        }
    }

    private fun opsSince(groupId: String) =
        group(groupId).collection("ops").whereGreaterThanOrEqualTo("t", lastSeen(groupId)).orderBy("t")

    /** Decrypts new docs, adds them to the repository and raises notifications. Runs on [listenerThread]. */
    private fun process(groupId: String, docs: List<DocumentSnapshot>) {
        val ops = docs
            .filter { !repo.has(it.id) }
            .mapNotNull { decrypt(groupId, it.id, it.getString("a"), it.getLong("kv"), it.getString("c")) }
        repo.receive(ops)
        ops.forEach { markPushed(it.id) }
        docs.filter { !it.metadata.hasPendingWrites() }.mapNotNull { it.getTimestamp("t") }.maxOrNull()
            ?.let { saveLastSeen(groupId, it) }
        if (ops.isNotEmpty()) {
            _problem.value = null
            // Don't notify about history downloaded when you first join or restore a group.
            val firstSync = prefs.getLong("first.$groupId", 0L)
            onRemoteOps(ops.filter { it.author != uid && it.clock.millis > firstSync })
        }
    }

    private fun markFirstSync(groupId: String) {
        if (!prefs.contains("first.$groupId")) prefs.edit().putLong("first.$groupId", System.currentTimeMillis()).apply()
    }

    /** Decrypts and checks one downloaded op. Anything that doesn't check out is skipped. */
    private fun decrypt(groupId: String, docId: String, author: String?, kv: Long?, c: String?): Op? {
        if (author == null || kv == null || c == null) return null
        val key = keyring.key(groupId, kv.toInt()) ?: return null
        return runCatching {
            val op = OpJson.decodeFromString(Op.serializer(), String(Aes.open(key.bytes, c.unb64(), aad(groupId, docId, kv.toInt()))))
            op.takeIf { it.id == docId && it.groupId == groupId && it.author == author }
        }.getOrNull()
    }

    private fun lastSeen(g: String): Timestamp {
        val s = prefs.getString("seen.$g", null)?.split(":") ?: return Timestamp(0, 0)
        return Timestamp(s[0].toLong(), s[1].toInt())
    }

    private fun saveLastSeen(g: String, t: Timestamp) {
        if (t > lastSeen(g)) prefs.edit().putString("seen.$g", "${t.seconds}:${t.nanoseconds}").apply()
    }

    @Synchronized
    private fun stopListening(groupId: String) {
        listeners.remove(groupId)?.remove()
    }

    // ---------------- Invites ----------------

    /** Creates a 7-day invite and returns the code to share. Needs internet. */
    suspend fun createInvite(groupId: String, groupName: String): String {
        val key = scopeAwait { ensureCloud(groupId) }
        val inviteId = newId()
        val expires = Timestamp(Date(System.currentTimeMillis() + 7L * 24 * 3600 * 1000))
        group(groupId).collection("invites").document(inviteId)
            .set(mapOf("createdBy" to uid, "expiresAt" to expires)).await()
        return Invite(groupId, inviteId, key.v, key.k, groupName).encode()
    }

    /** Joins a group from an invite. Throws [InviteException] with a friendly message on failure. */
    suspend fun join(invite: Invite) {
        val memberDoc = group(invite.g).collection("members").document(uid)
        // Already a member (e.g. rejoining after a lost passphrase)? Members can read their own doc.
        val already = runCatching { memberDoc.get().await().exists() }.getOrDefault(false)
        try {
            if (!already) memberDoc.set(mapOf("joinedAt" to FieldValue.serverTimestamp(), "inviteId" to invite.i)).await()
        } catch (e: FirebaseFirestoreException) {
            if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                throw InviteException("This invite has expired or isn't valid. Ask for a new one.")
            }
            throw InviteException("Couldn't join: ${e.message}")
        }
        keyring.addGroupKey(invite.g, GroupKey(invite.v, invite.k))
        runCatching { backup.push() }.onFailure { report("Couldn't back up keys: ${it.message}") }
        listen(invite.g)
    }

    private suspend fun <T> scopeAwait(block: suspend () -> T): T =
        kotlinx.coroutines.withContext(serial) { block() }

    private fun report(msg: String) {
        _problem.value = msg
    }

    private fun aad(groupId: String, opId: String, v: Int) = "op:$groupId:$opId:$v"
}
