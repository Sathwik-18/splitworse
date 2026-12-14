package com.splitworse.app.data

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

class WrongPassphraseException : Exception("That recovery passphrase doesn't match.")

/**
 * Your group keys, locked with your recovery passphrase, stored at users/{uid} in Firestore.
 * This is what lets a new phone get your groups back. Firebase only ever sees the locked blob.
 */
class Backup(private val db: FirebaseFirestore, private val keyring: Keyring) {

    private fun doc(uid: String) = db.collection("users").document(uid)
    private fun aad(uid: String) = "splitworse-backup:$uid"

    /** true = a backup exists (so this is a returning user who should enter their passphrase). */
    suspend fun exists(uid: String): Boolean = doc(uid).get().await().contains("blob")

    /**
     * Sets up a new passphrase (first time, or "forgot passphrase"). Keeps any group keys
     * already on this phone. Creates the local keyring if needed.
     */
    suspend fun create(uid: String, passphrase: String) = withContext(Dispatchers.Default) {
        val salt = randomBytes(16)
        val passKey = Passphrase.deriveKey(passphrase, salt)
        val current = keyring.data?.takeIf { it.uid == uid }
        val d = KeyringData(
            uid = uid,
            localKey = current?.localKey ?: Aes.newKey().b64(),
            passKey = passKey.b64(),
            salt = salt.b64(),
            groups = current?.groups.orEmpty(),
        )
        write(uid, d)
        keyring.save(d)
    }

    /** Returning user on a new phone: unlock the backup with the passphrase. */
    suspend fun restore(uid: String, passphrase: String) = withContext(Dispatchers.Default) {
        val snap = doc(uid).get().await()
        val salt = snap.getString("salt")!!.unb64()
        val passKey = Passphrase.deriveKey(passphrase, salt)
        val groups = try {
            OpJson.decodeFromString(GroupKeysSerializer, String(Aes.open(passKey, snap.getString("blob")!!.unb64(), aad(uid))))
        } catch (e: Exception) {
            throw WrongPassphraseException()
        }
        val current = keyring.data?.takeIf { it.uid == uid }
        keyring.save(
            KeyringData(
                uid = uid,
                localKey = current?.localKey ?: Aes.newKey().b64(),
                passKey = passKey.b64(),
                salt = salt.b64(),
                groups = mergeKeyMaps(current?.groups.orEmpty(), groups),
            ),
        )
    }

    /**
     * Uploads the current group keys. Merges with what's already in the cloud first, so two
     * phones on the same account never wipe each other's keys.
     */
    suspend fun push() {
        val d = keyring.data ?: return
        val passKey = d.passKey.unb64()
        db.runTransaction { tx ->
            val snap = tx.get(doc(d.uid))
            val cloud = runCatching {
                if (snap.getString("salt") != d.salt) emptyMap() // passphrase was reset elsewhere; ours wins
                else OpJson.decodeFromString(GroupKeysSerializer, String(Aes.open(passKey, snap.getString("blob")!!.unb64(), aad(d.uid))))
            }.getOrDefault(emptyMap())
            val merged = mergeKeyMaps(cloud, d.groups)
            tx.set(doc(d.uid), backupFields(d.uid, d.salt, passKey, merged))
            null
        }.await()
    }

    private suspend fun write(uid: String, d: KeyringData) {
        doc(uid).set(backupFields(uid, d.salt, d.passKey.unb64(), d.groups)).await()
    }

    private fun backupFields(uid: String, salt: String, passKey: ByteArray, groups: Map<String, List<GroupKey>>) = mapOf(
        "v" to 1,
        "kdf" to Passphrase.KDF,
        "salt" to salt,
        "blob" to Aes.seal(passKey, OpJson.encodeToString(GroupKeysSerializer, groups).toByteArray(), aad(uid)).b64(),
        "updatedAt" to FieldValue.serverTimestamp(),
    )
}
