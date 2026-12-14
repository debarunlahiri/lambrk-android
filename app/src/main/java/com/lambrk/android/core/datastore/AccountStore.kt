package com.lambrk.android.core.datastore

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.edit
import com.lambrk.android.core.network.dto.UserDto
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

/** A login the user chose to keep on this device. A null [refreshToken] means it must sign in again. */
@Serializable
data class StoredAccount(
    val user: UserDto,
    val accessToken: String? = null,
    val refreshToken: String? = null,
)

/**
 * Saved logins for one-tap sign in. Only refresh and access tokens are kept, never passwords,
 * encrypted with a key that stays inside the Android Keystore.
 */
@Singleton
class AccountStore @Inject constructor(
    @ApplicationContext context: Context,
    private val json: Json,
) {
    private val prefs = context.getSharedPreferences("lambrk_accounts", Context.MODE_PRIVATE)
    private val serializer = ListSerializer(StoredAccount.serializer())

    private val _accounts = MutableStateFlow(load())
    val accounts: StateFlow<List<StoredAccount>> = _accounts.asStateFlow()

    /** Users who answered "Not now" to saving their login, so they aren't asked again. */
    private val _declined = MutableStateFlow(prefs.getStringSet(KEY_DECLINED, null).orEmpty().toSet())
    val declined: StateFlow<Set<String>> = _declined.asStateFlow()

    fun find(userId: String): StoredAccount? = _accounts.value.firstOrNull { it.user.id == userId }

    @Synchronized
    fun save(account: StoredAccount) {
        val list = _accounts.value
        val index = list.indexOfFirst { it.user.id == account.user.id }
        write(if (index < 0) list + account else list.toMutableList().also { it[index] = account })
        setDeclined(account.user.id, false)
    }

    /** Keeps a saved login's profile and tokens current; does nothing for accounts that aren't saved. */
    @Synchronized
    fun update(userId: String, change: (StoredAccount) -> StoredAccount) {
        if (find(userId) == null) return
        write(_accounts.value.map { if (it.user.id == userId) change(it) else it })
    }

    /** The server rejected this login: keep the account listed but require a fresh sign in. */
    fun expire(userId: String) = update(userId) { it.copy(accessToken = null, refreshToken = null) }

    @Synchronized
    fun remove(userId: String) = write(_accounts.value.filterNot { it.user.id == userId })

    @Synchronized
    fun setDeclined(userId: String, declined: Boolean) {
        val next = if (declined) _declined.value + userId else _declined.value - userId
        prefs.edit { putStringSet(KEY_DECLINED, next) }
        _declined.value = next
    }

    private fun write(list: List<StoredAccount>) {
        // If encryption fails the list still works for this run; nothing is ever written in plain text.
        runCatching { encrypt(json.encodeToString(serializer, list)) }
            .onSuccess { data -> prefs.edit { putString(KEY_ACCOUNTS, data) } }
        _accounts.value = list
    }

    private fun load(): List<StoredAccount> {
        val data = prefs.getString(KEY_ACCOUNTS, null) ?: return emptyList()
        return runCatching { json.decodeFromString(serializer, decrypt(data)) }.getOrDefault(emptyList())
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (store.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE).apply {
            init(
                KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build(),
            )
        }.generateKey()
    }

    private fun encrypt(plain: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, key()) }
        return Base64.encodeToString(cipher.iv + cipher.doFinal(plain.toByteArray()), Base64.NO_WRAP)
    }

    private fun decrypt(data: String): String {
        val bytes = Base64.decode(data, Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORMATION).apply {
            init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, IV_SIZE))
        }
        return String(cipher.doFinal(bytes, IV_SIZE, bytes.size - IV_SIZE))
    }

    private companion object {
        const val KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "lambrk_accounts"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_SIZE = 12
        const val KEY_ACCOUNTS = "accounts"
        const val KEY_DECLINED = "declined"
    }
}
