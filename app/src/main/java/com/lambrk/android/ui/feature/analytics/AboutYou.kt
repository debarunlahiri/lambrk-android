package com.lambrk.android.ui.feature.analytics

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.lambrk.android.core.common.safeCall
import com.lambrk.android.core.network.api.AboutDto
import com.lambrk.android.core.network.api.AnalyticsApi
import com.lambrk.android.core.network.dto.require
import com.lambrk.android.ui.components.PillChip
import com.lambrk.android.ui.components.PlaceDetail
import com.lambrk.android.ui.components.PlaceField
import com.lambrk.android.ui.theme.Lambrk
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AboutState(
    /** Null until read. */
    val about: AboutDto? = null,
    val saving: Boolean = false,
    /** How the last save went, or why nothing could be read. */
    val note: String? = null,
)

@HiltViewModel
class AboutYouViewModel @Inject constructor(private val api: AnalyticsApi) : ViewModel() {
    private val _state = MutableStateFlow(AboutState())
    val state = _state.asStateFlow()

    init {
        viewModelScope.launch {
            safeCall { api.about().require() }
                .onSuccess { found -> _state.update { it.copy(about = found) } }
                .onFailure { e -> _state.update { it.copy(note = e.message) } }
        }
    }

    fun edit(about: AboutDto) = _state.update { it.copy(about = about, note = null) }

    fun save() {
        val about = _state.value.about ?: return
        _state.update { it.copy(saving = true, note = null) }
        viewModelScope.launch {
            safeCall { api.saveAbout(about).require() }
                .onSuccess { saved -> _state.update { AboutState(about = saved, note = "Saved") } }
                .onFailure { e -> _state.update { it.copy(saving = false, note = e.message ?: "Couldn't save") } }
        }
    }
}

private val GENDERS = listOf("WOMAN" to "Woman", "MAN" to "Man", "NONBINARY" to "Non-binary", null to "Prefer not to say")

/** Optional details that are only ever added up in creators' audience totals. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AboutYouSettings(vm: AboutYouViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val c = Lambrk.colors
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Audience totals", fontWeight = FontWeight.Bold)
        Text(
            "Optional. Never shown on your profile: creators only see totals, once enough people have watched.",
            color = c.muted, style = MaterialTheme.typography.bodySmall,
        )
        val about = s.about
        if (about != null) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                GENDERS.forEach { (value, label) -> PillChip(label, about.gender == value, { vm.edit(about.copy(gender = value)) }) }
            }
            PlaceField("State or region", about.region.orEmpty(), { vm.edit(about.copy(region = it.take(60))) }, detail = PlaceDetail.REGION)
            Button(onClick = vm::save, enabled = !s.saving) { Text("Save") }
        }
        s.note?.let { Text(it, color = c.muted, style = MaterialTheme.typography.bodySmall) }
    }
}
