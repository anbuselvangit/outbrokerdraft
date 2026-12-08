package com.example.data.local

import android.content.Context
import android.util.Base64
import com.google.crypto.tink.Aead
import com.google.crypto.tink.KeyTemplates
import com.google.crypto.tink.KeysetHandle
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.aead.AeadConfig
import com.google.crypto.tink.integration.android.AndroidKeysetManager
import java.nio.charset.StandardCharsets
import java.security.GeneralSecurityException

/**
 * Abstraction for authenticated encryption of persisted customer JWT/refresh tokens.
 */
interface TokenEncryptor {
    fun encrypt(plaintext: String): String
    fun decrypt(ciphertext: String): String?
}

/**
 * Google Tink AEAD (AES256-GCM) token encryptor backed by Android Keystore.
 * Replaces deprecated EncryptedSharedPreferences with a hardware-backed Keystore master key
 * wrapping a Tink keyset stored in private application preferences.
 */
class TinkAeadTokenEncryptor(
    private val aeadFactory: () -> Aead
) : TokenEncryptor {

    private val aead: Aead by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        ensureTinkRegistered()
        aeadFactory()
    }

    override fun encrypt(plaintext: String): String {
        val raw = plaintext.toByteArray(StandardCharsets.UTF_8)
        val encrypted = aead.encrypt(raw, ASSOCIATED_DATA)
        return CIPHERTEXT_PREFIX + Base64.encodeToString(encrypted, Base64.NO_WRAP)
    }

    override fun decrypt(ciphertext: String): String? {
        if (!ciphertext.startsWith(CIPHERTEXT_PREFIX)) {
            return null
        }
        return try {
            val encoded = ciphertext.removePrefix(CIPHERTEXT_PREFIX)
            val decoded = Base64.decode(encoded, Base64.NO_WRAP)
            val decrypted = aead.decrypt(decoded, ASSOCIATED_DATA)
            String(decrypted, StandardCharsets.UTF_8)
        } catch (_: GeneralSecurityException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    companion object {
        const val CIPHERTEXT_PREFIX = "enc:v1:"
        private const val KEYSET_NAME = "outbroker_session_aead_keyset"
        private const val PREF_FILE_NAME = "outbroker_tink_keyset_prefs"
        private const val MASTER_KEY_URI = "android-keystore://outbroker_token_master_key"
        private val ASSOCIATED_DATA = "outbroker-session-token-v1".toByteArray(StandardCharsets.UTF_8)

        @Volatile
        private var tinkRegistered = false

        private fun ensureTinkRegistered() {
            if (!tinkRegistered) {
                synchronized(this) {
                    if (!tinkRegistered) {
                        AeadConfig.register()
                        tinkRegistered = true
                    }
                }
            }
        }

        fun forAndroidKeystore(context: Context): TokenEncryptor {
            val appContext = context.applicationContext
            return TinkAeadTokenEncryptor {
                val handle = AndroidKeysetManager.Builder()
                    .withSharedPref(appContext, KEYSET_NAME, PREF_FILE_NAME)
                    .withKeyTemplate(KeyTemplates.get("AES256_GCM"))
                    .withMasterKeyUri(MASTER_KEY_URI)
                    .build()
                    .keysetHandle
                handle.getPrimitive(RegistryConfiguration.get(), Aead::class.java)
            }
        }

        fun forInMemoryTesting(): TokenEncryptor {
            return TinkAeadTokenEncryptor {
                val handle = KeysetHandle.generateNew(KeyTemplates.get("AES256_GCM"))
                handle.getPrimitive(RegistryConfiguration.get(), Aead::class.java)
            }
        }
    }
}
