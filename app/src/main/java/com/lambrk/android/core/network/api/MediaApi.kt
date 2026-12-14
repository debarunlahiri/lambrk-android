package com.lambrk.android.core.network.api

import com.lambrk.android.core.network.dto.*
import okhttp3.MultipartBody
import retrofit2.http.*

interface MediaApi {
    /** Single image/GIF, stored on the Node server's disk. */
    @Multipart
    @POST("api/media/upload")
    suspend fun upload(@Part image: MultipartBody.Part): Envelope<NodeMediaDto>
}
