package com.lambrk.android.core.crypto

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okio.ByteString.Companion.decodeBase64
import okio.ByteString.Companion.toByteString
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.PublicKey
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** What an encrypted message says once opened: the words, how to open an attachment, or a shared place. */
@Serializable
data class Payload(val t: String = "", val f: FilePayload? = null, val g: GeoPayload? = null)

@Serializable
data class GeoPayload(val lat: Double, val lon: Double, val s: Float? = null)

@Serializable
data class FilePayload(val name: String, val mime: String, val key: String, val iv: String, val size: Long, val w: Int = 0, val h: Int = 0)

@Serializable
private data class Wrapped(val iv: String, val k: String)

@Serializable
private data class Envelope(val v: Int, val from: String, val iv: String, val ct: String, val keys: Map<String, Wrapped>)

@Serializable
private data class Backup(val salt: String, val iv: String, val data: String, val rounds: Int)

/**
 * The encryption itself, with nothing of Android in it. Each message gets its own AES-256-GCM key, which is
 * locked once per member with a key agreed between the sender's and that member's P-256 keys (ECDH + HKDF).
 */
object E2eeCrypto {
    const val PREFIX = "e2ee1:"
    private const val BACKUP_ROUNDS = 310_000
    private val json = Json { ignoreUnknownKeys = true }
    private val random = SecureRandom()

    fun newKeyPair(): KeyPair =
        KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1"), random) }.generateKeyPair()

    fun encode(bytes: ByteArray): String = bytes.toByteString().base64()
    fun decode(text: String): ByteArray = requireNotNull(text.decodeBase64()) { "Not base64" }.toByteArray()

    fun publicKey(text: String): PublicKey = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(decode(text)))
    fun privateKey(bytes: ByteArray): PrivateKey = KeyFactory.getInstance("EC").generatePrivate(PKCS8EncodedKeySpec(bytes))

    fun randomBytes(size: Int) = ByteArray(size).also(random::nextBytes)

    fun encrypt(key: ByteArray, iv: ByteArray, data: ByteArray, aad: String = ""): ByteArray = gcm(Cipher.ENCRYPT_MODE, key, iv, data, aad)

    /** Throws if the data, the key or [aad] is not what it was encrypted with. */
    fun decrypt(key: ByteArray, iv: ByteArray, data: ByteArray, aad: String = ""): ByteArray = gcm(Cipher.DECRYPT_MODE, key, iv, data, aad)

    private fun gcm(mode: Int, key: ByteArray, iv: ByteArray, data: ByteArray, aad: String): ByteArray =
        Cipher.getInstance("AES/GCM/NoPadding").run {
            init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
            if (aad.isNotEmpty()) updateAAD(aad.toByteArray())
            doFinal(data)
        }

    private fun hmac(key: ByteArray): Mac = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(key, "HmacSHA256")) }

    private fun wrappingKey(mine: PrivateKey, theirs: String, info: String): ByteArray {
        val shared = KeyAgreement.getInstance("ECDH").run {
            init(mine)
            doPhase(publicKey(theirs), true)
            generateSecret()
        }
        val extracted = hmac(ByteArray(32)).doFinal(shared)
        return hmac(extracted).doFinal(info.toByteArray() + 1.toByte())
    }

    /**
     * [context] names the chat and the sender, so the server can't pass a message off as coming from
     * someone else or belonging elsewhere. [recipients] is every member's public key by user id.
     */
    fun seal(payload: Payload, context: String, mine: PrivateKey, myPublic: String, recipients: Map<String, String>): String {
        val key = randomBytes(32)
        val iv = randomBytes(12)
        val body = encrypt(key, iv, json.encodeToString(payload).toByteArray(), context)
        val keys = recipients.mapValues { (userId, theirs) ->
            val wrapIv = randomBytes(12)
            Wrapped(encode(wrapIv), encode(encrypt(wrappingKey(mine, theirs, "lambrk|$context|$userId"), wrapIv, key)))
        }
        return PREFIX + json.encodeToString(Envelope(1, myPublic, encode(iv), encode(body), keys))
    }

    /** The public key a message says it was sent with. */
    fun senderKey(message: String): String? = runCatching { envelope(message).from }.getOrNull()

    /** Null when it wasn't locked for this person and key, or has been altered. */
    fun open(message: String, context: String, userId: String, mine: PrivateKey): Payload? = runCatching {
        val envelope = envelope(message)
        val wrapped = envelope.keys.getValue(userId)
        val key = decrypt(wrappingKey(mine, envelope.from, "lambrk|$context|$userId"), decode(wrapped.iv), decode(wrapped.k))
        json.decodeFromString<Payload>(decrypt(key, decode(envelope.iv), decode(envelope.ct), context).decodeToString())
    }.getOrNull()

    private fun envelope(message: String) = json.decodeFromString<Envelope>(message.removePrefix(PREFIX))

    /** PBKDF2-HMAC-SHA256, written out because older phones don't provide it. */
    private fun stretch(pin: String, salt: ByteArray, rounds: Int): ByteArray {
        val mac = hmac(pin.toByteArray())
        var block = mac.doFinal(salt + byteArrayOf(0, 0, 0, 1))
        val result = block.copyOf()
        repeat(rounds - 1) {
            block = mac.doFinal(block)
            for (i in result.indices) result[i] = (result[i].toInt() xor block[i].toInt()).toByte()
        }
        return result
    }

    /** The private key locked with a PIN, safe to store on the server. */
    fun lock(privateKey: ByteArray, pin: String): String {
        val salt = randomBytes(16)
        val iv = randomBytes(12)
        val data = encrypt(stretch(pin, salt, BACKUP_ROUNDS), iv, privateKey)
        return json.encodeToString(Backup(encode(salt), encode(iv), encode(data), BACKUP_ROUNDS))
    }

    /** Null for a wrong PIN. */
    fun unlock(backup: String, pin: String): ByteArray? = runCatching {
        val b = json.decodeFromString<Backup>(backup)
        decrypt(stretch(pin, decode(b.salt), b.rounds), decode(b.iv), decode(b.data))
    }.getOrNull()

    /** A number two people can compare, the same on both phones. */
    fun safetyCode(one: String, two: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(listOf(one, two).sorted().joinToString("|").toByteArray())
        return (0 until 6).joinToString(" ") { i ->
            val n = (0 until 3).fold(0) { acc, j -> (acc shl 8) or (digest[i * 3 + j].toInt() and 0xFF) }
            "%05d".format(n % 100_000)
        }
    }
}
