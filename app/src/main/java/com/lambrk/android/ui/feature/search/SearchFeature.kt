package com.lambrk.android.ui.feature.search

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.lambrk.android.domain.model.Post
import com.lambrk.android.domain.model.SearchResults
import com.lambrk.android.domain.repository.AuthRepository
import com.lambrk.android.domain.repository.PostRepository
import com.lambrk.android.domain.repository.SearchRepository
import com.lambrk.android.ui.base.CollectEvents
import com.lambrk.android.ui.base.PostsViewModel
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.navigation.AppNavigator
import com.lambrk.android.ui.navigation.SearchRoute
import com.lambrk.android.ui.theme.Lambrk
import com.lambrk.android.ui.util.timeAgo
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

val searchTabs = listOf("all" to "All", "users" to "People", "posts" to "Posts", "loopmix" to "LoopMix", "communities" to "Communities", "comments" to "Comments")

data class SearchState(
    val query: String = "",
    val type: String = "all",
    val loading: Boolean = false,
    val error: String? = null,
    val results: SearchResults? = null,
    val suggestions: List<String> = emptyList(),
)

@HiltViewModel
class SearchViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val searchRepository: SearchRepository,
    postRepository: PostRepository,
    authRepository: AuthRepository,
) : PostsViewModel(postRepository, authRepository) {

    private val _state = MutableStateFlow(SearchState(query = savedStateHandle.toRoute<SearchRoute>().query))
    val state: StateFlow<SearchState> = _state.asStateFlow()
    val recent: StateFlow<List<String>> = searchRepository.recentSearches.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    private var suggestJob: Job? = null

    init { if (_state.value.query.isNotBlank()) search() }

    fun onQuery(q: String) {
        _state.update { it.copy(query = q) }
        suggestJob?.cancel()
        if (q.length < 2) { _state.update { it.copy(suggestions = emptyList()) }; return }
        suggestJob = viewModelScope.launch {
            delay(250)
            searchRepository.suggestions(q).onSuccess { s -> _state.update { it.copy(suggestions = s.take(6)) } }
        }
    }

    fun selectType(t: String) { _state.update { it.copy(type = t) }; if (_state.value.results != null) search() }

    fun search(query: String = _state.value.query) {
        if (query.isBlank()) return
        suggestJob?.cancel()
        viewModelScope.launch {
            _state.update { it.copy(query = query, loading = true, error = null, suggestions = emptyList()) }
            searchRepository.search(query, _state.value.type)
                .onSuccess { r -> _state.update { it.copy(loading = false, results = r) } }
                .onFailure { e -> _state.update { it.copy(loading = false, error = e.message) } }
        }
    }

    fun clear() = _state.update { SearchState(type = it.type) }
    fun removeRecent(q: String) { viewModelScope.launch { searchRepository.removeRecent(q) } }
    fun clearRecent() { viewModelScope.launch { searchRepository.clearRecent() } }

    override fun replacePost(post: Post) = _state.update { s ->
        s.copy(results = s.results?.let { r -> r.copy(posts = r.posts.map { if (it.id == post.id) post else it }) })
    }
    override fun removePost(postId: String) = _state.update { s ->
        s.copy(results = s.results?.let { r -> r.copy(posts = r.posts.filterNot { it.id == postId }) })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(nav: AppNavigator, vm: SearchViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val recent by vm.recent.collectAsStateWithLifecycle()
    val me by vm.currentUserId.collectAsStateWithLifecycle()
    val c = Lambrk.colors
    CollectEvents(vm.events, nav)
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (s.query.isBlank()) focus.requestFocus() }

    Scaffold(
        topBar = {
            Row(Modifier.statusBarsPadding().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = nav::back) { Icon(Fa.Back, "Back") }
                OutlinedTextField(
                    value = s.query, onValueChange = vm::onQuery, placeholder = { Text("Search Lambrk", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingIcon = { Icon(Fa.Search, null) },
                    trailingIcon = { if (s.query.isNotEmpty()) IconButton(onClick = vm::clear) { Icon(Fa.Close, "Clear") } },
                    singleLine = true, shape = RoundedCornerShape(24.dp),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { vm.search() }),
                    modifier = Modifier.weight(1f).focusRequester(focus),
                )
            }
        },
    ) { padding ->
        val selectedTab = searchTabs.indexOfFirst { it.first == s.type }.coerceAtLeast(0)
        Column(Modifier.padding(padding)) {
            ScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 12.dp, containerColor = c.background) {
                searchTabs.forEach { (key, label) -> Tab(selected = s.type == key, onClick = { vm.selectType(key) }, text = { Text(label) }) }
            }
            SlidingTabContent(selectedIndex = selectedTab) {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 8.dp, bottom = 96.dp)) {
                    if (s.suggestions.isNotEmpty()) {
                        items(s.suggestions) { sug ->
                            ListItem(headlineContent = { Text(sug) }, leadingContent = { Icon(Fa.Search, null) }, modifier = Modifier.clickable { vm.search(sug) })
                        }
                    }
                    val r = s.results
                    when {
                        s.loading -> item { LoadingState() }
                        s.error != null -> item { ErrorState(s.error!!, { vm.search() }) }
                        r == null -> {
                            if (recent.isNotEmpty()) {
                                item {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        SectionTitle("Recent searches", Modifier.weight(1f))
                                        TextButton(onClick = vm::clearRecent) { Text("Clear") }
                                    }
                                }
                                items(recent) { q ->
                                    ListItem(
                                        headlineContent = { Text(q) }, leadingContent = { Icon(Fa.History, null) },
                                        trailingContent = { IconButton(onClick = { vm.removeRecent(q) }) { Icon(Fa.Close, "Remove") } },
                                        modifier = Modifier.clickable { vm.search(q) },
                                    )
                                }
                            } else item { EmptyState("What are you curious about?", "Find posts, people and communities. Type something to start exploring", EmptyArt.Search) }
                        }
                        else -> searchResults(r, s.query, nav, me, nav.postActions(vm))
                    }
                }
            }
        }
    }
}

/** The results themselves, shared by Search and Explore. */
fun LazyListScope.searchResults(
    r: SearchResults,
    query: String,
    nav: AppNavigator,
    me: String?,
    actions: PostActions,
) {
    if (r.posts.isEmpty() && r.users.isEmpty() && r.communities.isEmpty() && r.comments.isEmpty()) {
        item { EmptyState("No luck with \"$query\"", "Try different keywords, or something shorter", EmptyArt.Search) }
        return
    }
    if (r.users.isNotEmpty()) {
        item { SectionTitle("People") }
        items(r.users, key = { "u" + it.id }) { u -> Box(Modifier.animateItem()) { UserRow(u, { nav.user(u.username) }) } }
    }
    if (r.communities.isNotEmpty()) {
        item { SectionTitle("Communities") }
        items(r.communities, key = { "c" + it.id }) { cm -> Box(Modifier.animateItem()) { CommunityRow(cm, { nav.community(cm.name) }) } }
    }
    val (loops, posts) = r.posts.partition { it.isLoopMix }
    listOf("LoopMix" to loops, "Posts" to posts).forEach { (title, list) ->
        if (list.isNotEmpty()) {
            item { SectionTitle(title) }
            items(list, key = { "p" + it.id }) { p -> PostCard(p, me, actions, Modifier.animateItem()) }
        }
    }
    if (r.comments.isNotEmpty()) {
        item { SectionTitle("Comments") }
        items(r.comments, key = { "m" + it.id }) { cm ->
            ListItem(
                headlineContent = { Text(cm.content, maxLines = 3) },
                supportingContent = { Text("@${cm.author.username} · ${timeAgo(cm.createdAt)}", color = Lambrk.colors.muted) },
                leadingContent = { UserAvatar(cm.author, 32.dp, Modifier.clip(CircleShape).clickable { nav.user(cm.author.username) }) },
                modifier = Modifier.clickable { cm.postId?.let(nav::post) },
            )
        }
    }
}
