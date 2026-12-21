package com.lambrk.android.ui.components.analytics

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lambrk.android.ui.components.PillChip
import com.lambrk.android.ui.components.PlaceField
import com.lambrk.android.ui.theme.Lambrk
import com.lambrk.android.ui.viewmodels.analytics.AboutYouViewModel
import com.lambrk.android.ui.viewmodels.shared.PlaceDetail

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
            PlaceField(
                "State or region",
                about.region.orEmpty(),
                { vm.edit(about.copy(region = it.take(60))) },
                detail = PlaceDetail.REGION
            )
            Button(onClick = vm::save, enabled = !s.saving) { Text("Save") }
        }
        s.note?.let { Text(it, color = c.muted, style = MaterialTheme.typography.bodySmall) }
    }
}
