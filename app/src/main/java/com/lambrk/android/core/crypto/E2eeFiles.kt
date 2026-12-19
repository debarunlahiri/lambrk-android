package com.lambrk.android.core.crypto

import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import java.io.IOException
import java.security.GeneralSecurityException
import java.util.concurrent.ConcurrentHashMap

/**
 * Opens encrypted attachments as they arrive, so pictures, downloads and players see an ordinary file.
 * The keys come from the messages themselves and are only ever held in memory.
 */
object E2eeFiles : Interceptor {
    private class Lock(val key: ByteArray, val iv: ByteArray, val mime: String)

    private val locks = ConcurrentHashMap<String, Lock>()

    fun remember(messageId: String, file: FilePayload) {
        locks[messageId] = Lock(E2eeCrypto.decode(file.key), E2eeCrypto.decode(file.iv), file.mime)
    }

    fun forgetAll() = locks.clear()

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val path = request.url.encodedPath
        val lock = if ("/api/conversations/files/" in path) locks[path.substringAfterLast('/')] else null
        if (lock == null) return chain.proceed(request)
        // Only the whole file can be checked and opened, never a slice of it.
        val response = chain.proceed(request.newBuilder().removeHeader("Range").build())
        if (!response.isSuccessful) return response
        // Only an IOException is safe to throw from here; anything else takes the app down.
        val plain = try {
            E2eeCrypto.decrypt(lock.key, lock.iv, response.body.bytes())
        } catch (e: GeneralSecurityException) {
            throw IOException("Couldn't open the encrypted file", e)
        }
        return response.newBuilder()
            .removeHeader("Content-Length")
            .header("Content-Type", lock.mime)
            .body(plain.toResponseBody(lock.mime.toMediaTypeOrNull()))
            .build()
    }
}
