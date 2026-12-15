package com.ironlog.app.data.coach

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Where the user's Gemini API key is kept. [read] gives null when there is no usable key. */
interface ApiKeyStore {
    fun read(): String?
    fun write(key: String?)
}

interface KeyCipher {
    fun encrypt(plain: ByteArray): ByteArray
    fun decrypt(data: ByteArray): ByteArray
}

/**
 * The preferences file that holds the encrypted key. backup_rules.xml and data_extraction_rules.xml
 * keep it out of cloud backup and device transfer; it is never part of the backup zip.
 */
const val COACH_SECRET_PREFS = "coach_secret"

private const val KeyAlias = "ironlog_coach_key"
private const val Transformation = "AES/GCM/NoPadding"
private const val IvBytes = 12
private const val TagBits = 128
private const val AesBits = 256

/** AES-GCM with a key that never leaves the Android Keystore. The IV is stored in front of the data. */
class KeystoreKeyCipher : KeyCipher {
    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(KeyAlias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(KeyAlias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(AesBits)
                .build(),
        )
        return generator.generateKey()
    }

    override fun encrypt(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(Transformation).apply { init(Cipher.ENCRYPT_MODE, key()) }
        return cipher.iv + cipher.doFinal(plain)
    }

    override fun decrypt(data: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(Transformation).apply {
            init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TagBits, data, 0, IvBytes))
        }
        return cipher.doFinal(data, IvBytes, data.size - IvBytes)
    }
}

class EncryptedApiKeyStore(private val prefs: SharedPreferences, private val cipher: KeyCipher) : ApiKeyStore {
    override fun read(): String? {
        val stored = prefs.getString(Entry, null) ?: return null
        return try {
            String(cipher.decrypt(Base64.decode(stored, Base64.NO_WRAP)), Charsets.UTF_8)
        } catch (e: Exception) {
            // Any failure means there is no usable key: the Keystore key is gone after a restore or a
            // move to a new phone, or the value is damaged. Forget it so the app asks for a new one.
            prefs.edit().remove(Entry).apply()
            null
        }
    }

    override fun write(key: String?) {
        val edit = prefs.edit()
        if (key == null) edit.remove(Entry)
        else edit.putString(Entry, Base64.encodeToString(cipher.encrypt(key.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP))
        edit.apply()
    }

    companion object {
        private const val Entry = "gemini_api_key"

        fun create(context: Context): EncryptedApiKeyStore =
            EncryptedApiKeyStore(context.getSharedPreferences(COACH_SECRET_PREFS, Context.MODE_PRIVATE), KeystoreKeyCipher())
    }
}
