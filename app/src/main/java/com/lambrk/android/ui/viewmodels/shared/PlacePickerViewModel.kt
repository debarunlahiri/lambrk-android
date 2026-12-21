package com.lambrk.android.ui.viewmodels.shared

import android.content.Context
import android.location.Geocoder
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lambrk.android.core.location.DeviceLocation
import com.lambrk.android.domain.repository.UserRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** How much of a place is kept: the whole of it, or only its state and country. */
enum class PlaceDetail { FULL, REGION }

data class PlaceSearch(
    val query: String = "",
    val places: List<String> = emptyList(),
    val searching: Boolean = false,
    val locating: Boolean = false,
    val note: String? = null,
)

@HiltViewModel
class PlacePickerViewModel @Inject constructor(private val users: UserRepository) : ViewModel() {
    private val _state = MutableStateFlow(PlaceSearch())
    val state = _state.asStateFlow()
    private var job: Job? = null

    fun reset() {
        job?.cancel()
        _state.value = PlaceSearch()
    }

    /** Suggestions follow once the typing pauses. What is typed is only ever a search, never the answer. */
    fun search(value: String) {
        job?.cancel()
        val query = value.take(100)
        _state.update { it.copy(query = query, places = emptyList(), note = null, searching = query.trim().length >= 2) }
        if (query.trim().length < 2) return
        job = viewModelScope.launch {
            delay(300)
            users.places(query.trim())
                .onSuccess { found ->
                    _state.update {
                        it.copy(
                            places = found,
                            searching = false,
                            note = if (found.isEmpty()) "No places match" else null
                        )
                    }
                }
                .onFailure {
                    _state.update {
                        it.copy(
                            searching = false,
                            note = "Search is unavailable. You can use your current location."
                        )
                    }
                }
        }
    }

    /** The town, state and country the phone is in now. */
    fun locate(context: Context, detail: PlaceDetail, found: (String) -> Unit) {
        if (_state.value.locating) return
        _state.update { it.copy(locating = true, note = null) }
        viewModelScope.launch {
            val here = DeviceLocation.current(context)
            val name = here?.let {
                withContext(Dispatchers.IO) {
                    runCatching {
                        @Suppress("DEPRECATION")
                        val address = Geocoder(context, Locale.getDefault()).getFromLocation(it.latitude, it.longitude, 1)?.firstOrNull()
                        listOfNotNull(
                            address?.locality.takeIf { detail == PlaceDetail.FULL },
                            address?.adminArea,
                            address?.countryName,
                        ).distinct().joinToString(", ")
                    }.getOrNull()
                }
            }
            _state.update {
                it.copy(
                    locating = false,
                    note = if (name.isNullOrBlank()) "Couldn't find your location. Check that location is turned on." else null
                )
            }
            if (!name.isNullOrBlank()) found(name)
        }
    }
}
