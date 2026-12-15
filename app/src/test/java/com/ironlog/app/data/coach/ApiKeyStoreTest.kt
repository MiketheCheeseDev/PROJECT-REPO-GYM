package com.ironlog.app.data.coach

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class ApiKeyStoreTest {
    private val prefs = ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("coach_secret_test", Context.MODE_PRIVATE)

    /** Stands in for the Keystore cipher, which Robolectric does not have. */
    private class XorCipher : KeyCipher {
        override fun encrypt(plain: ByteArray) = plain.map { (it.toInt() xor 0x5A).toByte() }.toByteArray()
        override fun decrypt(data: ByteArray) = encrypt(data)
    }

    private class BrokenCipher : KeyCipher {
        override fun encrypt(plain: ByteArray) = plain
        override fun decrypt(data: ByteArray): ByteArray = throw java.security.GeneralSecurityException("key gone")
    }

    @Test fun writeThenReadRoundTrips() {
        val store = EncryptedApiKeyStore(prefs, XorCipher())
        store.write("AIza-secret")
        assertEquals("AIza-secret", store.read())
        // What is stored is not the key itself.
        assertFalse(prefs.all.values.any { it.toString().contains("AIza-secret") })
    }

    @Test fun writeNullRemoves() {
        val store = EncryptedApiKeyStore(prefs, XorCipher())
        store.write("abc")
        store.write(null)
        assertNull(store.read())
        assertEquals(0, prefs.all.size)
    }

    @Test fun readReturnsNullWhenStoredKeyCannotBeDecrypted() {
        EncryptedApiKeyStore(prefs, XorCipher()).write("abc")
        assertNull(EncryptedApiKeyStore(prefs, BrokenCipher()).read())
    }
}
