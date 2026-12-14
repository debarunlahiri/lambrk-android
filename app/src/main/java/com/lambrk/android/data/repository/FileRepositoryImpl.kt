package com.lambrk.android.data.repository

import android.net.Uri
import com.lambrk.android.core.common.AppException
import com.lambrk.android.core.common.safeCall
import com.lambrk.android.core.network.api.MediaApi
import com.lambrk.android.core.network.dto.require
import com.lambrk.android.data.remote.UriUploader
import com.lambrk.android.data.remote.absoluteUrl
import com.lambrk.android.domain.model.AppFile
import com.lambrk.android.domain.model.FileStats
import com.lambrk.android.domain.model.PagedList
import com.lambrk.android.domain.repository.FileRepository
import javax.inject.Inject
import javax.inject.Singleton

/** Uploads go to the Node server's disk via /api/media/upload. There's no file library to list. */
@Singleton
class FileRepositoryImpl @Inject constructor(
    private val api: MediaApi,
    private val uploader: UriUploader,
) : FileRepository {

    override suspend fun upload(uris: List<Uri>, type: String) = safeCall {
        uris.map { uri ->
            val media = api.upload(uploader.part("image", uri)).require()
            AppFile(
                id = media.url,
                name = uploader.displayName(uri),
                url = absoluteUrl(media.url) ?: media.url,
                thumbnailUrl = absoluteUrl(media.thumbnailUrl),
                type = if (media.isGif) "GIF" else "IMAGE",
                mimeType = uploader.mimeType(uri),
                size = media.fileSize,
                uploadedAt = null,
            )
        }
    }

    override suspend fun myFiles(type: String?, page: Int): Result<PagedList<AppFile>> =
        Result.success(PagedList(emptyList(), page, isLast = true))

    override suspend fun stats(): Result<FileStats> = Result.success(FileStats(0, 0, 0, 0))

    override suspend fun delete(id: String): Result<Unit> = unsupported("Deleting files isn't available yet")
}

private fun <T> unsupported(message: String): Result<T> = Result.failure(AppException(message))
