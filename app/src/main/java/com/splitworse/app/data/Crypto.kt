package com.splitworse.app.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.lambdapioneer.argon2kt.Argon2Kt
import com.lambdapioneer.argon2kt.Argon2Mode
import java.security.KeyStore
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

private val random = SecureRandom()

fun randomBytes(n: Int): ByteArray = ByteArray(n).also(random::nextBytes)
fun ByteArray.b64(): String = Base64.getEncoder().encodeToString(this)
fun String.unb64(): ByteArray = Base64.getDecoder().decode(this)

/**
 * AES-256-GCM: encrypts and also detects tampering. Output = 12-byte random nonce + ciphertext.
 * [aad] is extra data that isn't encrypted but must match on decrypt (we bind each op to its
 * group and id, so an encrypted op can't be copied into another group).
 */
object Aes {
    fun newKey(): ByteArray = randomBytes(32)

    fun seal(key: ByteArray, plain: ByteArray, aad: String? = null): ByteArray {
        val iv = randomBytes(12)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
        aad?.let { c.updateAAD(it.toByteArray()) }
        return iv + c.doFinal(plain)
    }

    /** Throws if the key is wrong or the data was changed. */
    fun open(key: ByteArray, sealed: ByteArray, aad: String? = null): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, sealed, 0, 12))
        aad?.let { c.updateAAD(it.toByteArray()) }
        return c.doFinal(sealed, 12, sealed.size - 12)
    }
}

/**
 * A key that lives in the phone's secure hardware (Android Keystore) and can never be copied
 * off the phone. Used to lock the keyring file on disk.
 */
object DeviceKey {
    private const val ALIAS = "splitworse.device.v1"

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return gen.generateKey()
    }

    fun seal(plain: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key()) // Keystore picks the nonce itself
        return c.iv + c.doFinal(plain)
    }

    fun open(sealed: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, sealed, 0, 12))
        return c.doFinal(sealed, 12, sealed.size - 12)
    }
}

/**
 * Turns your recovery passphrase into a key with Argon2id. It's deliberately slow and
 * memory-hungry (~1 second, 64 MB) so guessing passphrases is impractical.
 */
object Passphrase {
    const val KDF = "argon2id-m65536-t3-p1"
    const val MIN_LENGTH = 12

    fun deriveKey(passphrase: String, salt: ByteArray): ByteArray =
        Argon2Kt().hash(
            mode = Argon2Mode.ARGON2_ID,
            password = passphrase.trim().toByteArray(),
            salt = salt,
            tCostInIterations = 3,
            mCostInKibibyte = 65536,
            parallelism = 1,
            hashLengthInBytes = 32,
        ).rawHashAsByteArray()

    /** A random recovery code like "K7QM-2XRD-PVHA-9TNE-WCJ4" (100 bits, no look-alike letters). */
    fun generate(): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789" // 32 chars: no I, O, 0, 1
        return (1..5).joinToString("-") { (1..4).map { alphabet[random.nextInt(32)] }.joinToString("") }
    }
}
