package com.lambrk.android.ui.feature.post

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.lambrk.android.domain.model.Comment
import com.lambrk.android.domain.model.Post
import com.lambrk.android.domain.model.Vote
import com.lambrk.android.domain.repository.AuthRepository
import com.lambrk.android.domain.repository.CommentRepository
import com.lambrk.android.domain.repository.PostRepository
import com.lambrk.android.ui.base.PostsViewModel
import com.lambrk.android.ui.base.UiEvent
import com.lambrk.android.ui.navigation.HomeRoute
import com.lambrk.android.ui.navigation.PostRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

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
)

@HiltViewModel
class PostDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    postRepository: PostRepository,
    private val commentRepository: CommentRepository,
    authRepository: AuthRepository,
) : PostsViewModel(postRepository, authRepository) {

    private val postId = savedStateHandle.toRoute<PostRoute>().postId
    private val _state = MutableStateFlow(PostDetailState())
    val state: StateFlow<PostDetailState> = _state.asStateFlow()

    init { load() }

    fun load() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            postRepository.getPost(postId)
                .onSuccess { p ->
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
        viewModelScope.launch {
            _state.update { it.copy(commentsLoading = true) }
            commentRepository.comments(postId, page)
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
