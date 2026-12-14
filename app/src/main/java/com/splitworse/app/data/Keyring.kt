package com.splitworse.app.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import java.io.File

@Serializable
data class GroupKey(val v: Int, val k: String) {
    val bytes: ByteArray get() = k.unb64()
}

@Serializable
data class KeyringData(
    val uid: String,
    val localKey: String,                    // encrypts the op log on this phone
    val passKey: String,                     // derived from your recovery passphrase
    val salt: String,
    val groups: Map<String, List<GroupKey>> = emptyMap(),
)

val GroupKeysSerializer = MapSerializer(String.serializer(), ListSerializer(GroupKey.serializer()))

/**
 * All secret keys on this phone, saved in one file that is itself locked by the
 * hardware-backed [DeviceKey]. Nothing in here ever leaves the phone unencrypted.
 */
class Keyring(private val file: File) {
    @Volatile
    var data: KeyringData? = load()
        private set

    private fun load(): KeyringData? = runCatching {
        if (!file.exists()) null
        else OpJson.decodeFromString(KeyringData.serializer(), String(DeviceKey.open(file.readBytes())))
    }.getOrNull()

    @Synchronized
    fun save(d: KeyringData) {
        val tmp = File(file.path + ".tmp")
        tmp.writeBytes(DeviceKey.seal(OpJson.encodeToString(KeyringData.serializer(), d).toByteArray()))
        tmp.renameTo(file)
        data = d
    }

    fun latest(groupId: String): GroupKey? = data?.groups?.get(groupId)?.maxByOrNull { it.v }
    fun key(groupId: String, version: Int): GroupKey? = data?.groups?.get(groupId)?.find { it.v == version }

    @Synchronized
    fun addGroupKey(groupId: String, key: GroupKey) {
        val d = data ?: return
        val existing = d.groups[groupId].orEmpty()
        if (existing.any { it.v == key.v }) return
        save(d.copy(groups = d.groups + (groupId to existing + key)))
    }

    @Synchronized
    fun mergeGroups(more: Map<String, List<GroupKey>>) {
        val d = data ?: return
        save(d.copy(groups = mergeKeyMaps(d.groups, more)))
    }

    @Synchronized
    fun removeGroup(groupId: String) {
        val d = data ?: return
        save(d.copy(groups = d.groups - groupId))
    }

    fun wipe() {
        file.delete()
        data = null
    }
}

fun mergeKeyMaps(a: Map<String, List<GroupKey>>, b: Map<String, List<GroupKey>>): Map<String, List<GroupKey>> =
    (a.keys + b.keys).associateWith { g -> (a[g].orEmpty() + b[g].orEmpty()).distinctBy { it.v }.sortedBy { it.v } }
