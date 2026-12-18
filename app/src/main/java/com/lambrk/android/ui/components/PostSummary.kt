package com.lambrk.android.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.lambrk.android.core.ai.AiFeatureStore
import com.lambrk.android.domain.repository.PostRepository
import com.lambrk.android.ui.theme.Lambrk
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** A post's summary: asked for once, then kept while the screen lives. */
sealed interface SummaryState {
    data object Loading : SummaryState
    data class Done(val text: String) : SummaryState
    data object Unavailable : SummaryState
}

@HiltViewModel
class PostSummaryViewModel @Inject constructor(private val posts: PostRepository, aiFeatures: AiFeatureStore) : ViewModel() {
    /** Summaries can be switched off in Settings > AI features. */
    val enabled: StateFlow<com.lambrk.android.domain.model.AiFeatures> = aiFeatures.flags

    private val _states = MutableStateFlow<Map<String, SummaryState>>(emptyMap())
    val states: StateFlow<Map<String, SummaryState>> = _states.asStateFlow()

    fun ask(postId: String) {
        if (_states.value[postId] is SummaryState.Loading) return
        _states.update { it + (postId to SummaryState.Loading) }
        viewModelScope.launch {
            val line = posts.summary(postId).getOrNull()
            _states.update { it + (postId to (line?.let(SummaryState::Done) ?: SummaryState.Unavailable)) }
        }
    }
}

/** Posts with at least this much text offer a summary. Matches the server's minimum. */
const val SUMMARY_MIN_CHARS = 280

/** "Summarize" under a long post; a one-line summary once tapped. */
@Composable
fun PostSummary(postId: String, modifier: Modifier = Modifier, vm: PostSummaryViewModel = hiltViewModel()) {
    val c = Lambrk.colors
    val states by vm.states.collectAsStateWithLifecycle()
    val features by vm.enabled.collectAsStateWithLifecycle()
    if (!features.summaries) return
    var shown by remember(postId) { mutableStateOf(true) }
    val state = states[postId]
    Column(modifier.padding(top = 6.dp)) {
        when {
            state is SummaryState.Done && shown -> {
                val shape = RoundedCornerShape(12.dp)
                Row(Modifier.fillMaxWidth().clip(shape).background(c.surface).border(1.dp, c.border, shape).padding(10.dp), verticalAlignment = Alignment.Top) {
                    Icon(Fa.Sparkle, null, tint = c.accent, modifier = Modifier.padding(top = 2.dp).size(14.dp))
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(state.text, style = MaterialTheme.typography.bodyMedium)
                        Text("Hide", style = MaterialTheme.typography.labelMedium, color = c.muted, modifier = Modifier.padding(top = 4.dp).clickable { shown = false })
                    }
                }
            }
            state is SummaryState.Loading -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text("Summarizing…", style = MaterialTheme.typography.labelMedium, color = c.muted)
            }
            else -> Row(Modifier.clickable { shown = true; vm.ask(postId) }, verticalAlignment = Alignment.CenterVertically) {
                Icon(Fa.Sparkle, null, tint = c.accent, modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    if (state is SummaryState.Unavailable) "Summary unavailable. Try again" else "Summarize",
                    style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = c.accent,
                )
            }
        }
    }
}
