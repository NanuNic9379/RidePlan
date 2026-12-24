package io.github.nanunic9379.rideplan

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.security.keystore.StrongBoxUnavailableException
import io.github.nanunic9379.rideplan.social.KeyVault
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * The Nostr secret key of the rider on this phone (#95). It is wrapped with AES-GCM by a key that
 * never leaves the Android Keystore (StrongBox when the phone has it, else the TEE). Only the
 * wrapped blob (12-byte IV + ciphertext) is written, to `files/keys/`, which both backup rule
 * files exclude. Nothing here logs or returns key material other than [load].
 */
class AndroidKeyVault(context: Context) : KeyVault {
    // Lazy: MainActivity builds this before attachBaseContext, when applicationContext is still null.
    private val dir by lazy { File(context.applicationContext.filesDir, DIR) }
    private val blob by lazy { File(dir, FILE) }

    override fun exists(): Boolean = blob.isFile

    override fun load(): ByteArray? = try {
        val data = blob.takeIf { it.isFile }?.readBytes()
        if (data == null || data.size <= IV_BYTES) null
        else {
            val cipher = Cipher.getInstance(TRANSFORM)
            cipher.init(Cipher.DECRYPT_MODE, wrappingKey(create = false) ?: return null, GCMParameterSpec(TAG_BITS, data, 0, IV_BYTES))
            cipher.doFinal(data, IV_BYTES, data.size - IV_BYTES)
        }
    } catch (_: Exception) {
        null
    }

    override fun save(secret: ByteArray) {
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.ENCRYPT_MODE, checkNotNull(wrappingKey(create = true)))
        val wrapped = cipher.iv + cipher.doFinal(secret)
        check(dir.isDirectory || dir.mkdirs())
        io.github.nanunic9379.rideplan.profile.DurableFile(blob, keepBackup = true).write(wrapped)
    }

    /**
     * "Delete all data": like [delete], but a failure is thrown, so the wipe keeps its marker and tries again. A phone with
     * no Keystore entry has nothing to remove.
     */
    fun wipe() {
        io.github.nanunic9379.rideplan.profile.DurableFile(blob, keepBackup = true).delete()
        check(!blob.exists()) { "key file not removed" }
        val ks = keyStore()
        if (ks.containsAlias(ALIAS)) ks.deleteEntry(ALIAS)
    }

    override fun delete() {
        io.github.nanunic9379.rideplan.profile.DurableFile(blob, keepBackup = true).delete()
        runCatching { keyStore().deleteEntry(ALIAS) }
    }

    private fun keyStore(): KeyStore = KeyStore.getInstance(PROVIDER).apply { load(null) }

    private fun wrappingKey(create: Boolean): SecretKey? {
        val ks = keyStore()
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        if (!create) return null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                return generate(strongBox = true)
            } catch (_: StrongBoxUnavailableException) {
                // No StrongBox on this phone: the TEE key below is used.
            }
        }
        return generate(strongBox = false)
    }

    private fun generate(strongBox: Boolean): SecretKey {
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .apply { if (strongBox && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) setIsStrongBoxBacked(true) }
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER).apply { init(spec) }.generateKey()
    }

    private companion object {
        const val PROVIDER = "AndroidKeyStore"
        const val ALIAS = "rideplan_nostr_key_wrap"
        const val TRANSFORM = "AES/GCM/NoPadding"
        const val DIR = "keys"
        const val FILE = "nostr.key"
        const val IV_BYTES = 12
        const val TAG_BITS = 128
    }
}
