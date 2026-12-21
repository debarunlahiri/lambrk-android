package com.lambrk.android.ui.viewmodels.messages

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lambrk.android.domain.model.Community
import com.lambrk.android.domain.repository.CommunityRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** [communities] is null while loading. */
data class GroupCommunityState(val communities: List<Community>? = null, val error: String? = null)

@HiltViewModel
class GroupCommunityViewModel @Inject constructor(
    private val repo: CommunityRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(GroupCommunityState())
    val state = _state.asStateFlow()

    fun load() {
        _state.value = GroupCommunityState()
        viewModelScope.launch {
            repo.ownedCommunities()
                .onSuccess { _state.value = GroupCommunityState(communities = it) }
                .onFailure { _state.value = GroupCommunityState(error = it.message ?: "Couldn't load your communities") }
        }
    }
}
