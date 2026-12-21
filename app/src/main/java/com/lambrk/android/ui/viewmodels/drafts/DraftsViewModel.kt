package com.lambrk.android.ui.viewmodels.drafts

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import com.lambrk.android.core.upload.Draft
import com.lambrk.android.core.upload.UploadManager
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.viewmodels.shared.*
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class DraftsViewModel @Inject constructor(private val uploads: UploadManager) : ViewModel() {
    val drafts = uploads.draftList
    val active = uploads.active
    fun retry(id: String) = uploads.retry(id)
    fun discard(id: String) = uploads.discard(id)
    fun thumbnail(d: Draft) = uploads.thumbnail(d)
}
