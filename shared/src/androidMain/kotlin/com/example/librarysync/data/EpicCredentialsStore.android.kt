package com.example.librarysync.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * The client secret is sealed with a key that lives in the Android keystore, so the stored bytes
 * are useless without this device. Only the ciphertext is written to preferences; the plain secret
 * exists in memory while it is being saved or used to redeem a code.
 */
private class AndroidEpicCredentialStore(private val context: Context?) : EpicCredentialStore {

    private val prefs by lazy {
        context?.getSharedPreferences("library_sync_epic", Context.MODE_PRIVATE)
    }

    override fun saveSecret(secret: String) {
        val store = prefs ?: return
        store.edit().putString(KEY_SECRET, seal(secret)).apply()
    }

    override fun loadSecret(): String? {
        val store = prefs ?: return null
        val sealed = store.getString(KEY_SECRET, null) ?: return null
        return runCatching { open(sealed) }.getOrNull()
    }

    override fun clear() {
        prefs?.edit()?.clear()?.apply()
    }

    private fun key(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build(),
        )
        return generator.generateKey()
    }

    private fun seal(value: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val iv = cipher.iv
        val body = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(iv, Base64.NO_WRAP) + ":" +
            Base64.encodeToString(body, Base64.NO_WRAP)
    }

    private fun open(sealed: String): String {
        val iv = Base64.decode(sealed.substringBefore(':'), Base64.NO_WRAP)
        val body = Base64.decode(sealed.substringAfter(':'), Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
        return String(cipher.doFinal(body), Charsets.UTF_8)
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "librarysync.epic.credentials"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val KEY_SECRET = "epic_client_secret"
    }
}

actual fun createEpicCredentialStore(): EpicCredentialStore =
    AndroidEpicCredentialStore(AndroidAppContext.context)
