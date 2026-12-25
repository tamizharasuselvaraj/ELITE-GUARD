package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.pendingInviteDataStore by preferencesDataStore(name = "elite_guard_pending_invite")

/**
 * Persists a pending deep-link invitation token locally across authentication and onboarding
 * so the user automatically returns to the invitation acceptance screen after signing in.
 */
class PendingInviteStore(private val context: Context) {

    val pendingTokenFlow: Flow<String?> = context.pendingInviteDataStore.data.map { prefs ->
        prefs[KEY_PENDING_TOKEN]?.takeIf { it.isNotBlank() }
    }

    suspend fun savePendingToken(rawToken: String) {
        context.pendingInviteDataStore.edit { prefs ->
            prefs[KEY_PENDING_TOKEN] = rawToken.trim()
        }
    }

    suspend fun clearPendingToken() {
        context.pendingInviteDataStore.edit { prefs ->
            prefs.remove(KEY_PENDING_TOKEN)
        }
    }

    private companion object {
        val KEY_PENDING_TOKEN = stringPreferencesKey("pending_invite_token")
    }
}
