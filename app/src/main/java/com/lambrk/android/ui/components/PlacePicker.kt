package com.lambrk.android.ui.components

import android.content.Context
import android.location.Geocoder
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.lambrk.android.core.location.DeviceLocation
import com.lambrk.android.domain.repository.UserRepository
import com.lambrk.android.ui.theme.Lambrk
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import javax.inject.Inject

/** How much of a place is kept: the whole of it, or only its state and country. */
enum class PlaceDetail { FULL, REGION }

private fun PlaceDetail.of(description: String): String =
    if (this == PlaceDetail.FULL) description
    else description.split(",").map { it.trim() }.filter { it.isNotEmpty() }.takeLast(2).joinToString(", ")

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
                .onSuccess { found -> _state.update { it.copy(places = found, searching = false, note = if (found.isEmpty()) "No places match" else null) } }
                .onFailure { _state.update { it.copy(searching = false, note = "Search is unavailable. You can use your current location.") } }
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
            _state.update { it.copy(locating = false, note = if (name.isNullOrBlank()) "Couldn't find your location. Check that location is turned on." else null) }
            if (!name.isNullOrBlank()) found(name)
        }
    }
}

/**
 * A field whose value is picked from a list of places or from the phone's location; nothing can be typed
 * into it.
 */
@Composable
fun PlaceField(
    label: String,
    value: String,
    onPick: (String) -> Unit,
    modifier: Modifier = Modifier,
    detail: PlaceDetail = PlaceDetail.FULL,
) {
    val c = Lambrk.colors
    var choosing by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier.fillMaxWidth().clip(shape).border(1.dp, c.border, shape)
            .clickable(onClickLabel = "Choose $label", role = Role.Button) { choosing = true }
            .padding(start = 16.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, color = c.muted, style = MaterialTheme.typography.labelSmall)
            Text(value.ifBlank { "Choose a place" }, color = if (value.isBlank()) c.muted else c.foreground, style = MaterialTheme.typography.bodyLarge)
        }
        if (value.isNotBlank()) {
            IconButton(onClick = { onPick("") }) { Icon(Fa.Close, "Remove $label", tint = c.muted, modifier = Modifier.size(14.dp)) }
        } else {
            Icon(Fa.MapPin, null, tint = c.muted, modifier = Modifier.padding(12.dp).size(16.dp))
        }
    }
    if (choosing) PlaceDialog(label, detail, onPick = { onPick(it); choosing = false }, onDismiss = { choosing = false })
}

@Composable
private fun PlaceDialog(label: String, detail: PlaceDetail, onPick: (String) -> Unit, onDismiss: () -> Unit, vm: PlacePickerViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val c = Lambrk.colors
    val context = LocalContext.current
    LaunchedEffect(Unit) { vm.reset() }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (DeviceLocation.allowed(context)) vm.locate(context, detail, onPick)
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(c.background).systemBarsPadding().imePadding()) {
            Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onDismiss) { Icon(Fa.Back, "Back", Modifier.size(20.dp)) }
                Text(label, style = MaterialTheme.typography.titleMedium, color = c.foreground)
            }
            OutlinedTextField(
                value = s.query,
                onValueChange = vm::search,
                placeholder = { Text("Search for a city or state") },
                leadingIcon = { Icon(Fa.Search, null, Modifier.size(16.dp)) },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            )
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 8.dp)) {
                item {
                    PlaceRow("Use my current location", busy = s.locating) {
                        if (DeviceLocation.allowed(context)) vm.locate(context, detail, onPick)
                        else permission.launch(DeviceLocation.PERMISSIONS)
                    }
                }
                if (s.searching) item { LoadingState() }
                items(s.places.map { detail.of(it) }.distinct()) { place -> PlaceRow(place) { onPick(place) } }
                s.note?.let { note -> item { Text(note, color = c.muted, modifier = Modifier.padding(16.dp)) } }
                // Google requires its name beside suggestions shown without a map.
                if (s.places.isNotEmpty()) item {
                    Text("Google Maps", style = MaterialTheme.typography.labelSmall, color = c.muted, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp))
                }
            }
        }
    }
}

@Composable
private fun PlaceRow(name: String, busy: Boolean = false, onClick: () -> Unit) {
    val c = Lambrk.colors
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        if (busy) CircularProgressIndicator(Modifier.size(16.dp), color = c.foreground, strokeWidth = 2.dp)
        else Icon(Fa.MapPin, null, tint = c.muted, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(12.dp))
        Text(name, color = c.foreground, style = MaterialTheme.typography.bodyLarge)
    }
}
