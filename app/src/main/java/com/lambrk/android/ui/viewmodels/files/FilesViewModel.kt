package com.lambrk.android.ui.viewmodels.files

import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.viewModelScope
import com.lambrk.android.domain.model.AppFile
import com.lambrk.android.domain.model.FileStats
import com.lambrk.android.domain.repository.AuthRepository
import com.lambrk.android.domain.repository.FileRepository
import com.lambrk.android.ui.base.BaseViewModel
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.viewmodels.shared.*
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

val fileFilters = listOf(null to "All", "POST_IMAGE" to "Images", "POST_VIDEO" to "Videos", "AVATAR" to "Avatars")

data class FilesState(
    val filter: String? = null,
    val files: List<AppFile> = emptyList(),
    val stats: FileStats? = null,
    val page: Int = 0,
    val last: Boolean = false,
    val loading: Boolean = true,
    val uploading: Boolean = false,
    val error: String? = null,
)

@HiltViewModel
class FilesViewModel @Inject constructor(
    private val repo: FileRepository,
    authRepository: AuthRepository,
) : BaseViewModel(authRepository) {

    private val _state = MutableStateFlow(FilesState())
    val state: StateFlow<FilesState> = _state.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch { repo.stats().onSuccess { st -> _state.update { it.copy(stats = st) } } }
        load(reset = true)
    }

    fun setFilter(f: String?) {
        _state.update { it.copy(filter = f, files = emptyList(), loading = true) }; load(reset = true)
    }

    fun load(reset: Boolean = false) {
        val s = _state.value
        if (!reset && s.last) return
        val page = if (reset) 0 else s.page + 1
        viewModelScope.launch {
            repo.myFiles(s.filter, page)
                .onSuccess { p ->
                    _state.update {
                        it.copy(
                            files = if (reset) p.items else it.files + p.items,
                            page = page,
                            last = p.isLast,
                            loading = false,
                            error = null
                        )
                    }
                }
                .onFailure { e -> _state.update { it.copy(loading = false, error = e.message) } }
        }
    }

    fun upload(uris: List<Uri>, isVideo: Boolean) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _state.update { it.copy(uploading = true) }
            repo.upload(uris, if (isVideo) "POST_VIDEO" else "POST_IMAGE")
                .onSuccess { _state.update { it.copy(uploading = false) }; message("Uploaded ${uris.size} file(s)"); refresh() }
                .onFailure { e -> _state.update { it.copy(uploading = false) }; message(e.message ?: "Upload failed") }
        }
    }

    fun delete(f: AppFile) {
        viewModelScope.launch {
            repo.delete(f.id)
                .onSuccess { _state.update { s -> s.copy(files = s.files.filterNot { it.id == f.id }) }; message("File deleted") }
                .onFailure { message(it.message ?: "Couldn't delete file") }
        }
    }
}
