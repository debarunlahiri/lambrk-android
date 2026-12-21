package com.lambrk.android.ui.viewmodels.post

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.lambrk.android.core.common.safeCall
import com.lambrk.android.core.network.dto.require
import com.lambrk.android.domain.model.Comment
import com.lambrk.android.domain.model.Post
import com.lambrk.android.domain.model.User
import com.lambrk.android.domain.model.Vote
import com.lambrk.android.domain.repository.AuthRepository
import com.lambrk.android.domain.repository.CommentRepository
import com.lambrk.android.domain.repository.PostRepository
import com.lambrk.android.domain.repository.UserRepository
import com.lambrk.android.ui.base.PostsViewModel
import com.lambrk.android.ui.base.UiEvent
import com.lambrk.android.ui.navigation.HomeRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** How the comments are ordered; [query] is what the server calls it. */
enum class CommentSort(val label: String, val query: String) { RECENT("Recent", "new"), POPULAR("Most popular", "top") }

data class PostDetailState(
    val post: Post? = null,
    val loading: Boolean = true,
    val error: String? = null,
    val comments: List<Comment> = emptyList(),
    val commentsPage: Int = 0,
    val commentsLast: Boolean = false,
    val commentsLoading: Boolean = false,
    val draft: String = "",
    val replyTo: Comment? = null,
    val sending: Boolean = false,
    val related: List<Post> = emptyList(),
    val sort: CommentSort = CommentSort.RECENT,
    /** The author's profile, for the follower count and follow button on the video page. */
    val author: User? = null,
    val following: Boolean = false,
    /** Videos related to the one on the video page. */
    val upNext: List<Post> = emptyList(),
    val upNextLoading: Boolean = false,
    val upNextLast: Boolean = false,
    /** How far the server's list has been read; repeats are dropped from [upNext], so not its size. */
    val upNextOffset: Int = 0,
    /** The most liked comments, shown one at a time above the list. */
    val topComments: List<Comment> = emptyList(),
)

@HiltViewModel
class PostDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    postRepository: PostRepository,
    private val commentRepository: CommentRepository,
    authRepository: AuthRepository,
    private val userRepository: UserRepository,
    private val videoApi: com.lambrk.android.core.network.api.VideoApi,
) : PostsViewModel(postRepository, authRepository) {

    // Both the post page and the video page are reached with a postId.
    // A short link brings a share code here; the post's real id replaces it once it has loaded.
    private var postId: String = checkNotNull(savedStateHandle["postId"])

    /** Where the video page's player had got to. */
    var resumeAt: Long = savedStateHandle["startMs"] ?: 0L

    /** Only the video page's route has a start position. */
    private val videoPage = savedStateHandle.contains("startMs")
    private var commentsJob: Job? = null
    private val _state = MutableStateFlow(PostDetailState())
    val state: StateFlow<PostDetailState> = _state.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            // Where this account stopped last time, on whichever phone. Asked first, so the player starts there.
            if (resumeAt == 0L && videoPage && isLoggedIn) {
                safeCall { videoApi.progress(postId).require() }.onSuccess { resumeAt = it.positionMs }
            }
            postRepository.getPost(postId)
                .onSuccess { p ->
                    postId = p.id
                    _state.update { it.copy(post = p, loading = false) }
                    postRepository.recordView(postId)
                    loadComments(reset = true)
                    postRepository.related(postId).onSuccess { r -> _state.update { it.copy(related = r) } }
                }
                .onFailure { e -> _state.update { it.copy(loading = false, error = e.message) } }
        }
    }

    fun loadComments(reset: Boolean = false) {
        val s = _state.value
        if (s.commentsLoading || (!reset && s.commentsLast)) return
        val page = if (reset) 0 else s.commentsPage + 1
        commentsJob?.cancel()
        commentsJob = viewModelScope.launch {
            _state.update { it.copy(commentsLoading = true) }
            commentRepository.comments(postId, page, s.sort.query)
                .onSuccess { p ->
                    _state.update {
                        it.copy(
                            comments = if (reset) p.items else it.comments + p.items,
                            commentsPage = page, commentsLast = p.isLast, commentsLoading = false,
                        )
                    }
                }
                .onFailure { e -> _state.update { it.copy(commentsLoading = false) }; message(e.message ?: "Couldn't load comments") }
        }
    }

    fun loadAuthor() {
        val username = _state.value.post?.author?.username ?: return
        viewModelScope.launch {
            userRepository.byUsername(username).onSuccess { u -> _state.update { it.copy(author = u) } }
        }
    }

    /** The next page of related videos; called again as the list nears its end. */
    fun loadUpNext() {
        val s = _state.value
        if (s.upNextLoading || s.upNextLast) return
        _state.update { it.copy(upNextLoading = true) }
        viewModelScope.launch {
            postRepository.upNext(postId, s.upNextOffset)
                .onSuccess { page ->
                    _state.update {
                        it.copy(
                            upNext = (it.upNext + page.items).distinctBy { video -> video.id },
                            upNextOffset = it.upNextOffset + page.items.size,
                            upNextLast = page.isLast || page.items.isEmpty(), upNextLoading = false,
                        )
                    }
                }
                // Scrolling again tries again; the end screen still offers to replay.
                .onFailure { _state.update { it.copy(upNextLoading = false) } }
        }
    }

    fun loadTopComments() {
        viewModelScope.launch {
            commentRepository.comments(postId, 0, CommentSort.POPULAR.query)
                .onSuccess { page -> _state.update { it.copy(topComments = page.items.filterNot { c -> c.isDeleted }.take(5)) } }
        }
    }

    fun toggleFollow() = requireLogin("follow people") {
        val u = _state.value.author ?: return@requireLogin
        if (_state.value.following) return@requireLogin
        // Tapping "Requested" takes the request back.
        val target = !(u.isFollowedByMe || u.followRequested)
        viewModelScope.launch {
            _state.update { it.copy(following = true) }
            userRepository.setFollowing(u.id, target)
                .onSuccess {
                    val updated = when {
                        // A private account has to say yes first.
                        target && u.isPrivate -> u.copy(followRequested = true)
                        target -> u.copy(isFollowedByMe = true, followerCount = u.followerCount?.plus(1))
                        else -> u.copy(
                            isFollowedByMe = false, followRequested = false,
                            followerCount = u.followerCount?.minus(if (u.isFollowedByMe) 1 else 0),
                        )
                    }
                    _state.update { it.copy(author = updated, following = false) }
                }
                .onFailure { e -> _state.update { it.copy(following = false) }; message(e.message ?: "Something went wrong") }
        }
    }

    fun setSort(sort: CommentSort) {
        if (sort == _state.value.sort) return
        // The old order's request must not land in the new list.
        commentsJob?.cancel()
        _state.update { it.copy(sort = sort, comments = emptyList(), commentsLoading = false, commentsLast = false) }
        loadComments(reset = true)
    }

    fun onDraft(v: String) = _state.update { it.copy(draft = v) }
    fun replyTo(c: Comment?) = _state.update { it.copy(replyTo = c) }

    fun sendComment() = requireLogin("comment") {
        val s = _state.value
        if (s.draft.isBlank() || s.sending) return@requireLogin
        viewModelScope.launch {
            _state.update { it.copy(sending = true) }
            commentRepository.create(postId, s.draft, s.replyTo?.id)
                .onSuccess { c ->
                    _state.update { st ->
                        val parent = st.replyTo
                        val comments = if (parent == null) listOf(c) + st.comments
                        else st.comments.map { insertReply(it, parent.id, c) }
                        st.copy(
                            comments = comments, draft = "", replyTo = null, sending = false,
                            post = st.post?.let { p -> p.copy(commentCount = p.commentCount + 1) },
                        )
                    }
                }
                .onFailure { e -> _state.update { it.copy(sending = false) }; message(e.message ?: "Couldn't post comment") }
        }
    }

    fun voteComment(comment: Comment, vote: Vote) = requireLogin("vote on comments") {
        val newVote = if (comment.userVote == vote) Vote.NONE else vote
        var likes = comment.likeCount - (if (comment.userVote == Vote.LIKE) 1 else 0) + (if (newVote == Vote.LIKE) 1 else 0)
        var dislikes = comment.dislikeCount - (if (comment.userVote == Vote.DISLIKE) 1 else 0) + (if (newVote == Vote.DISLIKE) 1 else 0)
        likes = likes.coerceAtLeast(0); dislikes = dislikes.coerceAtLeast(0)
        val updated = comment.copy(userVote = newVote, likeCount = likes, dislikeCount = dislikes)
        replaceComment(updated)
        viewModelScope.launch {
            commentRepository.vote(comment.id, vote).onFailure { replaceComment(comment); message(it.message ?: "Couldn't vote") }
        }
    }

    fun deleteComment(comment: Comment) {
        viewModelScope.launch {
            commentRepository.delete(comment.id)
                .onSuccess { _state.update { st -> st.copy(comments = st.comments.mapNotNull { removeComment(it, comment.id) }) } }
                .onFailure { message(it.message ?: "Couldn't delete comment") }
        }
    }

    override fun replacePost(post: Post) {
        _state.update { st ->
            st.copy(
                post = if (st.post?.id == post.id) post else st.post,
                related = st.related.map { if (it.id == post.id) post else it },
            )
        }
    }

    override fun removePost(postId: String) {
        if (postId == this.postId) emit(UiEvent.Navigate(HomeRoute))
        else _state.update { st -> st.copy(related = st.related.filterNot { it.id == postId }) }
    }

    private fun replaceComment(c: Comment) =
        _state.update { st -> st.copy(comments = st.comments.map { replaceIn(it, c) }) }

    private fun replaceIn(node: Comment, c: Comment): Comment =
        if (node.id == c.id) c else node.copy(replies = node.replies.map { replaceIn(it, c) })

    private fun insertReply(node: Comment, parentId: String, reply: Comment): Comment =
        if (node.id == parentId) node.copy(replies = node.replies + reply, replyCount = node.replyCount + 1)
        else node.copy(replies = node.replies.map { insertReply(it, parentId, reply) })

    private fun removeComment(node: Comment, id: String): Comment? =
        if (node.id == id) null else node.copy(replies = node.replies.mapNotNull { removeComment(it, id) })
}
