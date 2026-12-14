package com.lambrk.android.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.lambrk.android.core.network.dto.AuthResponseDto
import com.lambrk.android.core.network.dto.UserDto
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

private val Context.sessionStore: DataStore<Preferences> by preferencesDataStore(name = "lambrk_session")

data class Session(
    val accessToken: String,
    val refreshToken: String,
    val expiresAtMillis: Long,
    val user: UserDto,
)

/**
 * Single source of truth for the signed-in session. Persists to DataStore and keeps an
 * in-memory copy so OkHttp interceptors can read the token without suspending.
 */
@Singleton
class SessionManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val json: Json,
    private val accounts: AccountStore,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _session = MutableStateFlow<Session?>(null)
    val session: StateFlow<Session?> = _session.asStateFlow()

    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    init {
        scope.launch {
            _session.value = read()
            _loaded.value = true
        }
    }

    val accessToken: String? get() = _session.value?.accessToken ?: runBlocking { read()?.accessToken }
    val refreshToken: String? get() = _session.value?.refreshToken ?: runBlocking { read()?.refreshToken }
    val currentUser: UserDto? get() = _session.value?.user

    /** The signed-in user even right after a cold start. Blocks: not for the main thread. */
    fun storedUserId(): String? = _session.value?.user?.id ?: runBlocking { read()?.user?.id }

    suspend fun save(auth: AuthResponseDto) {
        val s = Session(
            accessToken = auth.accessToken,
            refreshToken = auth.refreshToken,
            expiresAtMillis = System.currentTimeMillis() + auth.expiresIn * 1000,
            user = auth.user,
        )
        accounts.update(s.user.id) { it.copy(user = s.user, accessToken = s.accessToken, refreshToken = s.refreshToken) }
        context.sessionStore.edit {
            it[KEY_ACCESS] = s.accessToken
            it[KEY_REFRESH] = s.refreshToken
            it[KEY_EXPIRES] = s.expiresAtMillis
            it[KEY_USER] = json.encodeToString(UserDto.serializer(), s.user)
        }
        _session.value = s
    }

    /** Blocking variant used from OkHttp's Authenticator thread. */
    fun saveBlocking(auth: AuthResponseDto) = runBlocking { save(auth) }

    suspend fun updateUser(user: UserDto) {
        val current = _session.value ?: return
        accounts.update(user.id) { it.copy(user = user) }
        context.sessionStore.edit { it[KEY_USER] = json.encodeToString(UserDto.serializer(), user) }
        _session.value = current.copy(user = user)
    }

    suspend fun clear() {
        context.sessionStore.edit { it.clear() }
        _session.value = null
    }

    fun clearBlocking() = runBlocking { clear() }

    private suspend fun read(): Session? {
        val prefs = context.sessionStore.data.first()
        val access = prefs[KEY_ACCESS] ?: return null
        val refresh = prefs[KEY_REFRESH] ?: return null
        val user = prefs[KEY_USER]?.let { runCatching { json.decodeFromString(UserDto.serializer(), it) }.getOrNull() }
            ?: return null
        return Session(access, refresh, prefs[KEY_EXPIRES] ?: 0L, user)
    }

    private companion object {
        val KEY_ACCESS = stringPreferencesKey("access_token")
        val KEY_REFRESH = stringPreferencesKey("refresh_token")
        val KEY_EXPIRES = longPreferencesKey("expires_at")
        val KEY_USER = stringPreferencesKey("user_json")
    }
}
