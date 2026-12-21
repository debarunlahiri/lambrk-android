package com.lambrk.android.ui.viewmodels.analytics

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.lambrk.android.core.common.safeCall
import com.lambrk.android.core.network.api.AnalyticsApi
import com.lambrk.android.core.network.api.ReportDto
import com.lambrk.android.core.network.api.VideoApi
import com.lambrk.android.core.network.api.VideoStatsDto
import com.lambrk.android.core.network.dto.require
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.navigation.AnalyticsRoute
import com.lambrk.android.ui.viewmodels.shared.*
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AnalyticsState(
    val loading: Boolean = true,
    val error: String? = null,
    val report: ReportDto? = null,
    /** How far people watched; only on one video's page. */
    val video: VideoStatsDto? = null,
)

@HiltViewModel
class AnalyticsViewModel @Inject constructor(savedState: SavedStateHandle, private val api: AnalyticsApi, private val videos: VideoApi) :
    ViewModel() {
    val postId = savedState.toRoute<AnalyticsRoute>().postId
    private val _state = MutableStateFlow(AnalyticsState())
    val state = _state.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            val result = safeCall { if (postId.isEmpty()) api.report().require() else api.postReport(postId).require() }
            _state.value = result.fold(
                onSuccess = { report ->
                    val video = if (report.items.singleOrNull()?.kind == "VIDEO" && postId.isNotEmpty()) {
                        safeCall { videos.stats(postId).require() }.getOrNull()
                    } else null
                    AnalyticsState(loading = false, report = report, video = video)
                },
                onFailure = { AnalyticsState(loading = false, error = it.message) },
            )
        }
    }
}
