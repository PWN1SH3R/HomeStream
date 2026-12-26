package com.homestream.app.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "settings")

data class Credentials(val server: String, val user: String, val password: String)

/** Remembers the server login between launches. The password is encrypted with the Keystore. */
class SettingsStore(private val context: Context) {

    private val kServer = stringPreferencesKey("server")
    private val kUser = stringPreferencesKey("user")
    private val kPassword = stringPreferencesKey("password")

    val credentials: Flow<Credentials?> = context.dataStore.data.map { prefs ->
        val server = prefs[kServer]
        val user = prefs[kUser]
        val password = prefs[kPassword]?.let(Secrets::open)
        if (server.isNullOrBlank() || user.isNullOrBlank() || password == null) {
            null
        } else {
            Credentials(server, user, password)
        }
    }

    suspend fun save(credentials: Credentials) {
        context.dataStore.edit { prefs ->
            prefs[kServer] = credentials.server
            prefs[kUser] = credentials.user
            prefs[kPassword] = Secrets.seal(credentials.password)
        }
    }

    suspend fun clear() {
        context.dataStore.edit { it.clear() }
    }
}
