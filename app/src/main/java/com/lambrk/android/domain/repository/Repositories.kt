package com.lambrk.android.domain.repository

import android.net.Uri
import com.lambrk.android.domain.model.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

interface AuthRepository {
    val currentUser: StateFlow<User?>
    val isReady: StateFlow<Boolean>
    suspend fun login(username: String, password: String): Result<User>
    suspend fun register(username: String, email: String, password: String, displayName: String, bio: String = ""): Result<User>
    suspend fun checkUsername(username: String): Result<UsernameCheck>
    suspend fun signInWithGoogle(idToken: String): Result<User>
    suspend fun refreshMe(): Result<User>
    /** Signs out. A saved login stays usable for one-tap sign in unless [forget] is true. */
    suspend fun logout(forget: Boolean = false)
    /** Logins kept on this device. */
    val savedAccounts: StateFlow<List<SavedAccount>>
    /** The signed-in user to ask "Save login info?", or null when there is nothing to ask. */
    val savePrompt: Flow<User?>
    fun saveCurrentAccount()
    fun declineSaveAccount()
    /** One-tap sign in to a saved account. */
    suspend fun switchAccount(userId: String): Result<User>
    /** Forgets a saved login. The signed-in account stays signed in. */
    suspend fun removeAccount(userId: String)
    /** Set right after a new account is created; the setup screen shows it, then calls [finishSetup]. */
    val pendingSetup: StateFlow<AccountSetup?>
    suspend fun changeUsernamePassword(currentPassword: String?, newPassword: String): Result<Unit>
    fun finishSetup()
}

interface PostRepository {
    fun observeFeed(type: FeedType): Flow<List<Post>>
    suspend fun refreshFeed(type: FeedType): Result<Unit>
    suspend fun getPost(id: String): Result<Post>
    suspend fun createPost(content: String, communityId: String?, media: List<Uri>, loopMix: Boolean = false, onProgress: ((Float) -> Unit)? = null): Result<Post>
    suspend fun deletePost(id: String): Result<Unit>
    suspend fun report(postId: String, reason: String): Result<Unit>
    /** Sends the vote and updates every cached copy optimistically. Returns the updated post. */
    suspend fun vote(post: Post, vote: Vote): Result<Post>
    suspend fun setBookmarked(post: Post, bookmarked: Boolean): Result<Post>
    suspend fun bookmarks(page: Int): Result<PagedList<Post>>
    suspend fun communityPosts(communityId: String, page: Int): Result<PagedList<Post>>
    suspend fun userPosts(userId: String, page: Int): Result<PagedList<Post>>
    suspend fun userLoopMixes(userId: String, page: Int): Result<PagedList<Post>>
    /** Recent posts whose caption mentions @[username]. */
    suspend fun mentions(username: String): Result<List<Post>>
    suspend fun mediaPosts(type: String, page: Int): Result<PagedList<Post>>
    suspend fun related(postId: String): Result<List<Post>>
    suspend fun recordView(postId: String)
    suspend fun recordWatch(postId: String, watchedMs: Long, durationMs: Long?)
    suspend fun notInterested(postId: String)
}

interface CommentRepository {
    suspend fun comments(postId: String, page: Int): Result<PagedList<Comment>>
    suspend fun create(postId: String, content: String, parentId: String?): Result<Comment>
    suspend fun vote(commentId: String, vote: Vote): Result<Unit>
    suspend fun delete(commentId: String): Result<Unit>
}

interface CommunityRepository {
    suspend fun trending(page: Int = 0): Result<PagedList<Community>>
    suspend fun all(page: Int = 0): Result<PagedList<Community>>
    suspend fun search(query: String): Result<List<Community>>
    suspend fun byName(name: String): Result<Community>
    suspend fun create(
        name: String, title: String, description: String, sidebarText: String,
        isPublic: Boolean, isRestricted: Boolean, isOver18: Boolean, categoryIds: List<String>,
        icon: Uri?, banner: Uri?,
    ): Result<Community>
    suspend fun update(
        communityId: String, title: String, description: String, sidebarText: String,
        isPublic: Boolean, isRestricted: Boolean, isOver18: Boolean,
    ): Result<Community>
    suspend fun uploadImages(communityId: String, icon: Uri?, banner: Uri?): Result<Unit>
    suspend fun setSubscribed(communityId: String, subscribed: Boolean): Result<Unit>
    suspend fun mySubscriptions(): Result<List<Community>>
    suspend fun categories(): Result<List<Category>>
}

interface UserRepository {
    suspend fun byUsername(username: String): Result<User>
    /** Names of places matching [query], for the profile location. */
    suspend fun places(query: String): Result<List<String>>
    suspend fun updateProfile(displayName: String, bio: String?, location: String?, website: String?, avatar: Uri?, header: Uri?): Result<User>
    suspend fun setFollowing(userId: String, follow: Boolean): Result<Unit>
    suspend fun sendFriendRequest(userId: String): Result<Unit>
    suspend fun cancelFriendRequest(userId: String): Result<Unit>
    suspend fun respondFriendRequest(userId: String, accept: Boolean): Result<Unit>
    suspend fun removeFriend(userId: String): Result<Unit>
    suspend fun followers(userId: String, page: Int): Result<PagedList<User>>
    suspend fun following(userId: String, page: Int): Result<PagedList<User>>
    suspend fun friends(userId: String, page: Int): Result<PagedList<User>>
    suspend fun privacy(): Result<PrivacySettings>
    suspend fun updatePrivacy(field: String, value: Boolean): Result<PrivacySettings>
    suspend fun deleteAccount(): Result<Unit>
}

interface NotificationRepository {
    suspend fun list(page: Int, unreadOnly: Boolean): Result<PagedList<AppNotification>>
    suspend fun markRead(id: String): Result<Unit>
    suspend fun markAllRead(): Result<Unit>
    suspend fun delete(id: String): Result<Unit>
    suspend fun deleteAll(): Result<Unit>
}

interface MessageRepository {
    fun observeConversations(): Flow<List<Conversation>>
    suspend fun refreshConversations(): Result<List<Conversation>>
    /** Followers, following and past chats in one list, most interaction first. */
    suspend fun people(): Result<List<Contact>>
    /** Opens (or starts) the one-to-one chat with [username]. */
    suspend fun open(username: String): Result<Conversation>
    suspend fun conversation(conversationId: String): Result<Conversation>
    suspend fun createGroup(usernames: List<String>): Result<Conversation>
    suspend fun leaveGroup(conversationId: String): Result<Unit>
    /** A blank [title] goes back to listing the members. */
    suspend fun renameGroup(conversationId: String, title: String): Result<Conversation>
    suspend fun setGroupIcon(conversationId: String, uri: Uri): Result<Conversation>
    /** Only admins may call this. */
    suspend fun setGroupAdmin(conversationId: String, userId: String, admin: Boolean): Result<Conversation>
    /** Older history, page by page, newest first. */
    suspend fun messages(conversationId: String, page: Int): Result<PagedList<ChatMessage>>
    /** The newest messages, for polling; doesn't disturb paging. */
    suspend fun latest(conversationId: String): Result<ChatUpdate>
    suspend fun setTyping(conversationId: String, typing: Boolean)
    suspend fun send(conversationId: String, content: String, replyToId: String? = null): Result<ChatMessage>
    suspend fun edit(messageId: String, content: String): Result<Unit>
    /** Removes the message for the signed-in user only. */
    suspend fun hide(messageId: String): Result<Unit>
    /** A null [emoji] takes the reaction back. */
    suspend fun react(messageId: String, emoji: String?): Result<Unit>
    suspend fun forward(messageId: String, conversationIds: List<String>): Result<Unit>
    /** Sends a photo, GIF, video or document; [onProgress] goes from 0 to 1. */
    suspend fun sendFile(conversationId: String, uri: Uri, onProgress: (Float) -> Unit): Result<ChatMessage>
    /** [liveMinutes] null sends the spot as it is now. */
    suspend fun sendLocation(conversationId: String, latitude: Double, longitude: Double, liveMinutes: Int?): Result<ChatMessage>
    /** Fails with status 410 once the share has ended. */
    suspend fun moveLiveLocation(messageId: String, latitude: Double, longitude: Double): Result<Unit>
    suspend fun stopLiveLocation(messageId: String): Result<Unit>
    /** Downloads an attachment into the app's cache. */
    suspend fun download(message: ChatMessage): Result<java.io.File>
    /** Recent photos, GIFs, videos and documents. */
    suspend fun sharedMedia(conversationId: String): Result<List<ChatMessage>>
    suspend fun setMuted(conversationId: String, muted: Boolean): Result<Unit>
    /** Hides the history for the signed-in user only. */
    suspend fun clearHistory(conversationId: String): Result<Unit>
    suspend fun markRead(conversationId: String)
    suspend fun delete(messageId: String): Result<Unit>
}

interface SearchRepository {
    val recentSearches: Flow<List<String>>
    /** [remember] adds the query to recent searches; pass false while the person is still typing. */
    suspend fun search(query: String, type: String, remember: Boolean = true): Result<SearchResults>
    suspend fun suggestions(query: String): Result<List<String>>
    suspend fun removeRecent(query: String)
    suspend fun clearRecent()
}

interface DiscoverRepository {
    suspend fun trendingPosts(): Result<List<Post>>
    suspend fun recommendedPosts(): Result<List<Post>>
    suspend fun recommendedCommunities(): Result<List<Community>>
    suspend fun discoverFeed(): Result<List<Post>>
}

interface FileRepository {
    suspend fun upload(uris: List<Uri>, type: String): Result<List<AppFile>>
    suspend fun myFiles(type: String?, page: Int): Result<PagedList<AppFile>>
    suspend fun stats(): Result<FileStats>
    suspend fun delete(id: String): Result<Unit>
}
