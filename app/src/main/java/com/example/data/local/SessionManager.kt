package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.BuildConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.sessionDataStore by preferencesDataStore(name = "outbroker_session")

class SessionManager(private val context: Context) {
    companion object {
        private val KEY_ACTIVE_USER_ID = longPreferencesKey("active_user_id")
        private val KEY_BACKEND_BASE_URL = stringPreferencesKey("backend_base_url")
        private val KEY_CUSTOMER_ACCESS_TOKEN = stringPreferencesKey("customer_access_token")
        private val KEY_CUSTOMER_REFRESH_TOKEN = stringPreferencesKey("customer_refresh_token")
    }

    val activeUserIdFlow: Flow<Long?> = context.sessionDataStore.data.map { prefs ->
        prefs[KEY_ACTIVE_USER_ID]?.takeIf { it > 0L }
    }

    val backendBaseUrlFlow: Flow<String> = context.sessionDataStore.data.map { prefs ->
        prefs[KEY_BACKEND_BASE_URL]?.takeIf { it.isNotBlank() } ?: BuildConfig.OUTBROKER_API_BASE_URL
    }

    val accessTokenFlow: Flow<String?> = context.sessionDataStore.data.map { prefs ->
        prefs[KEY_CUSTOMER_ACCESS_TOKEN]?.takeIf { it.isNotBlank() }
    }

    val refreshTokenFlow: Flow<String?> = context.sessionDataStore.data.map { prefs ->
        prefs[KEY_CUSTOMER_REFRESH_TOKEN]?.takeIf { it.isNotBlank() }
    }

    suspend fun getBackendBaseUrl(): String = backendBaseUrlFlow.first()
    suspend fun getAccessToken(): String? = accessTokenFlow.first()
    suspend fun getRefreshToken(): String? = refreshTokenFlow.first()

    suspend fun saveBackendBaseUrl(baseUrl: String) {
        val cleaned = baseUrl.trim().ifBlank { BuildConfig.OUTBROKER_API_BASE_URL }
        context.sessionDataStore.edit { prefs ->
            prefs[KEY_BACKEND_BASE_URL] = cleaned
        }
    }

    suspend fun saveSession(userId: Long) {
        context.sessionDataStore.edit { prefs ->
            prefs[KEY_ACTIVE_USER_ID] = userId
        }
    }

    suspend fun saveBackendTokens(accessToken: String, refreshToken: String) {
        context.sessionDataStore.edit { prefs ->
            prefs[KEY_CUSTOMER_ACCESS_TOKEN] = accessToken
            prefs[KEY_CUSTOMER_REFRESH_TOKEN] = refreshToken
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
        }
    }
}
