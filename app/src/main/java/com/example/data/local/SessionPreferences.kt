package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.MessageDigest

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "rijal_session_prefs")

data class TimeAnchor(
    val lastTrustedServerMs: Long = 0L,
    val lastTrustedElapsedMs: Long = 0L,
    val lastKnownWallMs: Long = 0L
)

data class SessionConfig(
    val rememberMe: Boolean = true,
    val localPasscodeEnabled: Boolean = false,
    val localPasscodeHash: String = "",
    val lastMobileNumber: String = "",
    val lastSyncedAtMs: Long = 0L
)

class SessionPreferences(private val context: Context) {

    private object Keys {
        val REMEMBER_ME = booleanPreferencesKey("remember_me")
        val LOCAL_PASSCODE_ENABLED = booleanPreferencesKey("local_passcode_enabled")
        val LOCAL_PASSCODE_HASH = stringPreferencesKey("local_passcode_hash")
        val LAST_MOBILE = stringPreferencesKey("last_mobile")
        val LAST_SYNCED_MS = longPreferencesKey("last_synced_ms")
        val TRUSTED_SERVER_MS = longPreferencesKey("trusted_server_ms")
        val TRUSTED_ELAPSED_MS = longPreferencesKey("trusted_elapsed_ms")
        val LAST_KNOWN_WALL_MS = longPreferencesKey("last_known_wall_ms")
    }

    val sessionConfigFlow: Flow<SessionConfig> = context.dataStore.data.map { prefs ->
        SessionConfig(
            rememberMe = prefs[Keys.REMEMBER_ME] ?: true,
            localPasscodeEnabled = prefs[Keys.LOCAL_PASSCODE_ENABLED] ?: false,
            localPasscodeHash = prefs[Keys.LOCAL_PASSCODE_HASH] ?: "",
            lastMobileNumber = prefs[Keys.LAST_MOBILE] ?: "",
            lastSyncedAtMs = prefs[Keys.LAST_SYNCED_MS] ?: 0L
        )
    }

    val timeAnchorFlow: Flow<TimeAnchor> = context.dataStore.data.map { prefs ->
        TimeAnchor(
            lastTrustedServerMs = prefs[Keys.TRUSTED_SERVER_MS] ?: 0L,
            lastTrustedElapsedMs = prefs[Keys.TRUSTED_ELAPSED_MS] ?: 0L,
            lastKnownWallMs = prefs[Keys.LAST_KNOWN_WALL_MS] ?: 0L
        )
    }

    suspend fun getTimeAnchor(): TimeAnchor = timeAnchorFlow.first()

    suspend fun getSessionConfig(): SessionConfig = sessionConfigFlow.first()

    suspend fun saveTimeAnchor(serverMs: Long, elapsedMs: Long, wallMs: Long) {
        context.dataStore.edit { prefs ->
            prefs[Keys.TRUSTED_SERVER_MS] = serverMs
            prefs[Keys.TRUSTED_ELAPSED_MS] = elapsedMs
            prefs[Keys.LAST_KNOWN_WALL_MS] = wallMs
            prefs[Keys.LAST_SYNCED_MS] = System.currentTimeMillis()
        }
    }

    suspend fun updateWallClockWatermark(wallMs: Long) {
        context.dataStore.edit { prefs ->
            val prev = prefs[Keys.LAST_KNOWN_WALL_MS] ?: 0L
            if (wallMs > prev) {
                prefs[Keys.LAST_KNOWN_WALL_MS] = wallMs
            }
        }
    }

    suspend fun saveLocalCredentials(mobileNumber: String, rawPasscode: String, rememberMe: Boolean) {
        val hash = if (rawPasscode.isNotBlank()) hashPasscode(mobileNumber, rawPasscode) else ""
        context.dataStore.edit { prefs ->
            prefs[Keys.REMEMBER_ME] = rememberMe
            prefs[Keys.LAST_MOBILE] = mobileNumber
            if (hash.isNotEmpty()) {
                prefs[Keys.LOCAL_PASSCODE_HASH] = hash
                prefs[Keys.LOCAL_PASSCODE_ENABLED] = true
            }
        }
    }

    suspend fun setRememberMe(rememberMe: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.REMEMBER_ME] = rememberMe
        }
    }

    suspend fun setLocalPasscodeEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LOCAL_PASSCODE_ENABLED] = enabled
        }
    }

    suspend fun verifyLocalPasscode(mobileNumber: String, rawPasscode: String): Boolean {
        val config = getSessionConfig()
        if (config.localPasscodeHash.isBlank()) return false
        return hashPasscode(mobileNumber, rawPasscode) == config.localPasscodeHash
    }

    suspend fun clearSessionOnFullLogout() {
        context.dataStore.edit { prefs ->
            prefs[Keys.REMEMBER_ME] = false
            prefs[Keys.LOCAL_PASSCODE_ENABLED] = false
            prefs[Keys.LOCAL_PASSCODE_HASH] = ""
        }
    }

    companion object {
        fun hashPasscode(mobileNumber: String, passcode: String): String {
            val normalized = mobileNumber.filter { it.isDigit() }
            val input = "RIJAL_UL_FAJAR:$normalized:$passcode"
            val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }
    }
}
