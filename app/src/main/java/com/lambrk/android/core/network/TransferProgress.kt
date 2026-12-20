package com.lambrk.android.core.network

import okhttp3.Interceptor
import okhttp3.Response
import okhttp3.ResponseBody.Companion.asResponseBody
import okio.Buffer
import okio.ForwardingSource
import okio.buffer

/**
 * Put on a request as a tag to hear how much of the answer has arrived, from 0 to 1. It is counted below the
 * interceptors that keep or decrypt a file, which only hand it on once it is all there.
 */
class DownloadProgress(val report: (Float) -> Unit)

object ProgressInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val listener = chain.request().tag(DownloadProgress::class.java)
        val response = chain.proceed(chain.request())
        val body = response.body
        val total = body.contentLength()
        if (listener == null || !response.isSuccessful || total <= 0) return response
        val counted = object : ForwardingSource(body.source()) {
            var read = 0L
            var percent = -1
            override fun read(sink: Buffer, byteCount: Long): Long {
                val n = super.read(sink, byteCount)
                if (n > 0) {
                    read += n
                    val now = (read * 100 / total).toInt().coerceAtMost(100)
                    if (now != percent) {
                        percent = now
                        listener.report(now / 100f)
                    }
                }
                return n
            }
        }
        return response.newBuilder().body(counted.buffer().asResponseBody(body.contentType(), total)).build()
    }
}
