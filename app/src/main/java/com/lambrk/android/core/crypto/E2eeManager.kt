package com.lambrk.android.core.crypto

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.lambrk.android.BuildConfig
import com.lambrk.android.core.common.AppException
import com.lambrk.android.core.network.api.EncryptRequest
import com.lambrk.android.core.datastore.SessionManager
import com.lambrk.android.core.network.api.E2eeApi
import com.lambrk.android.core.network.api.E2eeChatDto
import com.lambrk.android.core.network.api.MyKeyDto
import com.lambrk.android.core.network.api.SetKeyRequest
import com.lambrk.android.core.network.dto.require
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import retrofit2.HttpException
import java.security.KeyStore
import java.security.PrivateKey
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

/** A message opened for reading. */
data class Opened(val payload: Payload)

/**
 * This phone's keys and everyone else's. The private key is kept locked by the Android Keystore, so the
 * stored copy is useless off this phone.
 */
@Singleton
class E2eeManager @Inject constructor(
    @ApplicationContext context: Context,
    private val api: E2eeApi,
    private val session: SessionManager,
) {
    private class Identity(val private: PrivateKey, val privateBytes: ByteArray, val public: String)

    private val prefs = context.getSharedPreferences("lambrk_e2ee", Context.MODE_PRIVATE)
    private val identities = ConcurrentHashMap<String, Identity>()
    private val opened = ConcurrentHashMap<String, Opened>()
    private val lock = Mutex()

    private val me: String get() = session.currentUser?.id ?: throw AppException("Please sign in to continue.")

    /**
     * Encryption is on by default, so an account that has no key yet gets one quietly, kept on this phone
     * only; a PIN backup can be added later. An account that already has a key elsewhere is left alone:
     * making another would cut that phone off, so the person chooses in Chat info.
     */
    suspend fun ensureKey() {
        val userId = session.currentUser?.id ?: return
        lock.withLock {
            val mine = identity(userId)
            val server = serverKey()
            when {
                server.publicKey != null -> Unit
                mine == null -> create(null)
                else -> api.setKey(keyRequest(mine.public, null))
            }
        }
    }

    /** This phone's public key, if it has one for the signed-in account. */
    fun myPublicKey(): String? = session.currentUser?.id?.let { identity(it)?.public }

    suspend fun serverKey(): MyKeyDto = api.myKey().require()

    /** Makes a new key, keeping a PIN-locked copy on the server when [pin] is given. */
    suspend fun create(pin: String?) {
        val pair = E2eeCrypto.newKeyPair()
        val public = E2eeCrypto.encode(pair.public.encoded)
        val private = pair.private.encoded
        api.setKey(keyRequest(public, pin?.let { E2eeCrypto.lock(private, it) }))
        save(me, private, public)
    }

    /** Brings the key back from the server copy. */
    suspend fun restore(pin: String) {
        val kept = serverKey()
        val backup = kept.backup ?: throw AppException("There is no backup to restore.")
        val private = E2eeCrypto.unlock(backup, pin) ?: throw AppException("That PIN isn't right. Please try again.")
        save(me, private, kept.publicKey.orEmpty())
    }

    /** Adds, changes or (with null) removes the server copy of this phone's key. */
    suspend fun setBackup(pin: String?) {
        val identity = identity(me) ?: throw AppException("Set up encryption on this phone first.")
        api.setKey(keyRequest(identity.public, pin?.let { E2eeCrypto.lock(identity.privateBytes, it) }))
    }

    private fun keyRequest(publicKey: String, backup: String?) = SetKeyRequest(publicKey, backup, DEVICE, OS, BuildConfig.VERSION_NAME)

    /** Switches a chat's encryption on or off. */
    suspend fun setEncrypted(conversationId: String, on: Boolean) {
        api.setEncrypted(conversationId, EncryptRequest(on, DEVICE, OS, BuildConfig.VERSION_NAME)).require()
    }

    /** The chat's encryption state; a server without encryption counts as not encrypted. */
    suspend fun chat(conversationId: String): E2eeChatDto = try {
        api.chat(conversationId).require()
    } catch (e: HttpException) {
        if (e.code() == 404) E2eeChatDto() else throw e
    }

    /**
     * Takes each member's current key as it is, as WhatsApp does: nothing to approve, and sending carries on.
     * Returns those whose key has changed and whose new code hasn't been looked at yet.
     */
    fun noteKeys(chat: E2eeChatDto): List<String> {
        val mine = me
        return chat.members.filter { member ->
            val key = member.publicKey
            if (member.userId == mine || key == null) return@filter false
            val known = prefs.getString("current_${mine}_${member.userId}", null)
            if (known != key) {
                prefs.edit()
                    .putString("current_${mine}_${member.userId}", key)
                    .putBoolean("changed_${mine}_${member.userId}", known != null)
                    .apply()
            }
            prefs.getBoolean("changed_${mine}_${member.userId}", false)
        }.map { it.userId }
    }

    /** The notice about a new code has been seen. */
    fun dismissChange(userId: String) = prefs.edit().remove("changed_${me}_$userId").apply()

    /** Locks [payload] for everyone in the chat. */
    fun seal(conversationId: String, chat: E2eeChatDto, payload: Payload): String {
        val mine = me
        val identity = identity(mine) ?: throw AppException("Set up encryption for this chat in Chat info to send messages.")
        noteKeys(chat)
        chat.members.firstOrNull { it.publicKey == null }?.let {
            throw AppException("${it.name} hasn't set up encryption yet.")
        }
        val recipients = chat.members.associate { it.userId to it.publicKey!! } + (mine to identity.public)
        return E2eeCrypto.seal(payload, "$conversationId|$mine", identity.private, identity.public, recipients)
    }

    /** Null when this phone can't read it. */
    fun open(conversationId: String, senderId: String, message: String): Opened? {
        val mine = session.currentUser?.id ?: return null
        val cacheKey = "$mine|$conversationId|$senderId|${message.hashCode()}|${message.length}"
        opened[cacheKey]?.let { return it }
        val identity = identity(mine) ?: return null
        val payload = E2eeCrypto.open(message, "$conversationId|$senderId", mine, identity.private) ?: return null
        return Opened(payload).also {
            if (opened.size > 1_000) opened.clear()
            opened[cacheKey] = it
        }
    }

    private fun identity(userId: String): Identity? = identities[userId] ?: runCatching {
        val public = prefs.getString("public_$userId", null) ?: return null
        val (iv, locked) = prefs.getString("private_$userId", null)?.split(":") ?: return null
        val private = Cipher.getInstance("AES/GCM/NoPadding").run {
            init(Cipher.DECRYPT_MODE, keystoreKey(), GCMParameterSpec(128, E2eeCrypto.decode(iv)))
            doFinal(E2eeCrypto.decode(locked))
        }
        Identity(E2eeCrypto.privateKey(private), private, public).also { identities[userId] = it }
        // A copy restored from a phone backup can't be opened: the Keystore stayed behind.
    }.getOrNull()

    private fun save(userId: String, private: ByteArray, public: String) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, keystoreKey()) }
        val locked = "${E2eeCrypto.encode(cipher.iv)}:${E2eeCrypto.encode(cipher.doFinal(private))}"
        prefs.edit().putString("private_$userId", locked).putString("public_$userId", public).apply()
        identities.remove(userId)
        opened.clear()
    }

    private fun keystoreKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build(),
            )
            generateKey()
        }
    }

    private companion object {
        const val ALIAS = "lambrk_e2ee"
        val DEVICE get() = "${Build.MANUFACTURER} ${Build.MODEL}"
        val OS get() = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
    }
}
