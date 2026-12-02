package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.sessionDataStore by preferencesDataStore(name = "outbroker_session")

class SessionManager(private val context: Context) {
    companion object {
        private val KEY_ACTIVE_USER_ID = longPreferencesKey("active_user_id")
    }

    val activeUserIdFlow: Flow<Long?> = context.sessionDataStore.data.map { prefs ->
        prefs[KEY_ACTIVE_USER_ID]?.takeIf { it > 0L }
    }

    suspend fun saveSession(userId: Long) {
        context.sessionDataStore.edit { prefs ->
            prefs[KEY_ACTIVE_USER_ID] = userId
        }
    }

    suspend fun clearSession() {
        context.sessionDataStore.edit { prefs ->
            prefs.remove(KEY_ACTIVE_USER_ID)
        }
    }
}
