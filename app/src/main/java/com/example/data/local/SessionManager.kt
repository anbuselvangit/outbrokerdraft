package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.BuildConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.sessionDataStore by preferencesDataStore(name = "outbroker_session")

/**
 * Persists customer session state in DataStore with Google Tink AEAD (AES256-GCM) encryption
 * backed by Android Keystore for access and refresh tokens. Plaintext tokens are never written to disk.
 */
class SessionManager(
    private val context: Context,
    private val tokenEncryptor: TokenEncryptor = TinkAeadTokenEncryptor.forAndroidKeystore(context)
) {
    companion object {
        private val KEY_ACTIVE_USER_ID = longPreferencesKey("active_user_id")
        private val KEY_BACKEND_BASE_URL = stringPreferencesKey("backend_base_url")
        private val KEY_CUSTOMER_ACCESS_TOKEN = stringPreferencesKey("customer_access_token")
        private val KEY_CUSTOMER_REFRESH_TOKEN = stringPreferencesKey("customer_refresh_token")
        private val KEY_DEBUG_ADMIN_SANDBOX = booleanPreferencesKey("debug_admin_sandbox")
    }

    val activeUserIdFlow: Flow<Long?> = context.sessionDataStore.data.map { prefs ->
        prefs[KEY_ACTIVE_USER_ID]?.takeIf { it > 0L }
    }

    val isDebugAdminSandboxFlow: Flow<Boolean> = context.sessionDataStore.data.map { prefs ->
        BuildConfig.DEBUG && (prefs[KEY_DEBUG_ADMIN_SANDBOX] == true)
    }

    val backendBaseUrlFlow: Flow<String> = context.sessionDataStore.data.map { prefs ->
        prefs[KEY_BACKEND_BASE_URL]?.takeIf { it.isNotBlank() } ?: BuildConfig.OUTBROKER_API_BASE_URL
    }

    val accessTokenFlow: Flow<String?> = context.sessionDataStore.data.map { prefs ->
        prefs[KEY_CUSTOMER_ACCESS_TOKEN]
            ?.takeIf { it.isNotBlank() }
            ?.let { tokenEncryptor.decrypt(it) }
            ?.takeIf { it.isNotBlank() }
    }

    val refreshTokenFlow: Flow<String?> = context.sessionDataStore.data.map { prefs ->
        prefs[KEY_CUSTOMER_REFRESH_TOKEN]
            ?.takeIf { it.isNotBlank() }
            ?.let { tokenEncryptor.decrypt(it) }
            ?.takeIf { it.isNotBlank() }
    }

    suspend fun getBackendBaseUrl(): String = backendBaseUrlFlow.first()
    suspend fun getAccessToken(): String? = accessTokenFlow.first()
    suspend fun getRefreshToken(): String? = refreshTokenFlow.first()
    suspend fun isDebugAdminSandbox(): Boolean = isDebugAdminSandboxFlow.first()

    internal suspend fun getRawStoredAccessToken(): String? =
        context.sessionDataStore.data.map { it[KEY_CUSTOMER_ACCESS_TOKEN] }.first()

    internal suspend fun getRawStoredRefreshToken(): String? =
        context.sessionDataStore.data.map { it[KEY_CUSTOMER_REFRESH_TOKEN] }.first()

    internal suspend fun writeRawCorruptedAccessTokenForTesting(rawValue: String) {
        context.sessionDataStore.edit { prefs ->
            prefs[KEY_CUSTOMER_ACCESS_TOKEN] = rawValue
        }
    }

    suspend fun saveBackendBaseUrl(baseUrl: String) {
        val cleaned = baseUrl.trim().ifBlank { BuildConfig.OUTBROKER_API_BASE_URL }
        context.sessionDataStore.edit { prefs ->
            prefs[KEY_BACKEND_BASE_URL] = cleaned
        }
    }

    suspend fun saveSession(userId: Long, debugAdminSandbox: Boolean = false) {
        context.sessionDataStore.edit { prefs ->
            prefs[KEY_ACTIVE_USER_ID] = userId
            prefs[KEY_DEBUG_ADMIN_SANDBOX] = BuildConfig.DEBUG && debugAdminSandbox
        }
    }

    suspend fun saveBackendTokens(accessToken: String, refreshToken: String) {
        val encryptedAccess = tokenEncryptor.encrypt(accessToken)
        val encryptedRefresh = tokenEncryptor.encrypt(refreshToken)
        context.sessionDataStore.edit { prefs ->
            prefs[KEY_CUSTOMER_ACCESS_TOKEN] = encryptedAccess
            prefs[KEY_CUSTOMER_REFRESH_TOKEN] = encryptedRefresh
        }
    }

    suspend fun clearBackendTokens() {
        context.sessionDataStore.edit { prefs ->
            prefs.remove(KEY_CUSTOMER_ACCESS_TOKEN)
            prefs.remove(KEY_CUSTOMER_REFRESH_TOKEN)
        }
    }

    suspend fun clearSession() {
        context.sessionDataStore.edit { prefs ->
            prefs.remove(KEY_ACTIVE_USER_ID)
            prefs.remove(KEY_CUSTOMER_ACCESS_TOKEN)
            prefs.remove(KEY_CUSTOMER_REFRESH_TOKEN)
            prefs.remove(KEY_DEBUG_ADMIN_SANDBOX)
        }
    }
}
