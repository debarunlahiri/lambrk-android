package com.lambrk.android.domain.repository

import android.net.Uri
import com.lambrk.android.domain.model.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

interface AuthRepository {
    val currentUser: StateFlow<User?>
    val isReady: StateFlow<Boolean>

    /** [identifier] is a username or an email address. Fails with code EMAIL_NOT_VERIFIED when a code must be entered first. */
    suspend fun login(identifier: String, password: String): Result<User>

    /** Creates the account and emails a code. Nobody is signed in until [verifyEmail] succeeds. */
    suspend fun register(username: String, email: String, password: String, displayName: String, dateOfBirth: String): Result<CodeSent>

    /** Enters the emailed code. True when that signed the person in (a brand-new account); false when they should sign in again. */
    suspend fun verifyEmail(identifier: String, code: String): Result<Boolean>
    suspend fun resendCode(identifier: String): Result<CodeSent>

    /** For an old account with no email that is out of time: proves the password, then emails a code to [email]. */
    suspend fun addEmail(identifier: String, password: String, email: String): Result<CodeSent>

    /** The signed-in account's email state; null when signed out or not loaded yet. */
    val emailStatus: StateFlow<EmailVerification?>

    /** Signed in: emails a code to [email], or to the address on file when null. */
    suspend fun requestEmailCode(email: String?): Result<CodeSent>
    suspend fun confirmEmailCode(code: String): Result<Unit>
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
}

interface PostRepository {
    fun observeFeed(type: FeedType): Flow<List<Post>>
    suspend fun refreshFeed(type: FeedType): Result<Unit>
    suspend fun getPost(id: String): Result<Post>

    /** A one-line summary of a long post, or null when it has none. */
    suspend fun summary(id: String): Result<String?>
    suspend fun createPost(
        content: String,
        communityId: String?,
        media: List<Uri>,
        loopMix: Boolean = false,
        onProgress: ((Float) -> Unit)? = null,
        video: VideoDetails? = null
    ): Result<Post>
    /** What a video can be filed under, as the server lists them. */
    /** Videos related to [postId], best first. */
    suspend fun upNext(postId: String, offset: Int): Result<PagedList<Post>>
    suspend fun videoCategories(): Result<List<VideoCategory>>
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
    suspend fun comments(postId: String, page: Int, sort: String = "new"): Result<PagedList<Comment>>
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

    /** The communities the signed-in user created, and so is admin of. */
    suspend fun ownedCommunities(): Result<List<Community>>
    suspend fun categories(): Result<List<Category>>
}

interface UserRepository {
    suspend fun byUsername(username: String): Result<User>

    /** Names of places matching [query], for the profile location. */
    suspend fun places(query: String): Result<List<String>>
    suspend fun updateProfile(
        displayName: String,
        bio: String?,
        location: String?,
        website: String?,
        avatar: Uri?,
        header: Uri?,
        username: String? = null
    ): Result<User>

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

    /** Queues the account itself for a moderator. */
    suspend fun report(userId: String, reason: String): Result<Unit>

    /** [kind] is "hide", "mute", "restrict" or "block". */
    suspend fun restrict(userId: String, kind: String, on: Boolean): Result<Unit>
    suspend fun restrictions(): Result<List<com.lambrk.android.domain.model.Restriction>>

    /** [kind] is "hidden", "not_interested" or "fewer". */
    suspend fun postFeedback(postId: String, kind: String): Result<Unit>
    suspend fun followRequests(): Result<List<User>>
    suspend fun answerFollowRequest(userId: String, approve: Boolean): Result<Unit>
    suspend fun deleteAccount(): Result<Unit>
}

interface NotificationRepository {
    suspend fun list(page: Int, unreadOnly: Boolean): Result<PagedList<AppNotification>>
    suspend fun markRead(id: String): Result<Unit>
    suspend fun markAllRead(): Result<Unit>

    /** Resets the badge count only; the notifications stay unread. */
    suspend fun markSeen(): Result<Unit>
    suspend fun delete(id: String): Result<Unit>
    suspend fun deleteAll(): Result<Unit>
}

/** [basic] means the user is out of AI replies for the month, so the screen should write simple ones itself. */
data class ChatSuggestions(val messageId: String?, val replies: List<String>, val basic: Boolean = false)

interface MessageRepository {
    /** True while what's shown is the copy saved on the phone, because the server can't be reached. */
    val offline: kotlinx.coroutines.flow.StateFlow<Boolean>

    fun observeConversations(): Flow<List<Conversation>>

    /** Reply suggestions for the newest message of a one-to-one chat: that message's id and the replies. */
    suspend fun suggestions(conversationId: String): Result<ChatSuggestions>
    suspend fun aiUsage(): Result<AiUsage>

    /** One line about the last [count] unread messages, or null when there are too few or the AI is off. */
    suspend fun catchUp(conversationId: String, count: Int): Result<String?>

    /** Turns AI suggested replies on or off for this account. */
    suspend fun setAiReplies(enabled: Boolean): Result<AiUsage>

    /** [feature]: summaries, catchup, search or recommendations. */
    suspend fun setAiFeature(feature: String, enabled: Boolean): Result<AiUsage>

    /** Chat id -> usernames typing there right now. */
    suspend fun typingNow(): Result<Map<String, List<String>>>
    suspend fun refreshConversations(): Result<List<Conversation>>

    /** Followers, following and past chats in one list, most interaction first. */
    suspend fun people(): Result<List<Contact>>

    /** Opens (or starts) the one-to-one chat with [username]. */
    suspend fun open(username: String): Result<Conversation>
    suspend fun conversation(conversationId: String): Result<Conversation>

    /** With a [communityId] the group is listed there, needs a [title], and may start with no one else. */
    suspend fun createGroup(usernames: List<String>, title: String? = null, communityId: String? = null): Result<Conversation>
    suspend fun leaveGroup(conversationId: String): Result<Unit>

    /** A blank [title] goes back to listing the members. */
    suspend fun renameGroup(conversationId: String, title: String): Result<Conversation>
    suspend fun setGroupIcon(conversationId: String, uri: Uri): Result<Conversation>

    /** Only admins may call this. */
    suspend fun setGroupAdmin(conversationId: String, userId: String, admin: Boolean): Result<Conversation>

    /** Only admins may call this. */
    suspend fun addMembers(conversationId: String, usernames: List<String>): Result<Conversation>

    /** Only admins may call this, and never on the group's creator. */
    suspend fun removeMember(conversationId: String, userId: String): Result<Conversation>
    suspend fun voteToRemoveCreator(conversationId: String, remove: Boolean): Result<Conversation>

    /** Null when the page has nothing to show. */
    suspend fun linkPreview(url: String): Result<WebPreview?>

    /** Only group admins may call this; a null [communityId] takes the group off its community. */
    suspend fun setGroupCommunity(conversationId: String, communityId: String?): Result<Conversation>

    /** The groups of a community the signed-in user has joined. */
    suspend fun communityGroups(communityId: String): Result<List<CommunityGroup>>

    /** Only the community's admin may call this. */
    suspend fun removeCommunityGroup(communityId: String, conversationId: String): Result<Unit>

    /** Asks to join; an admin of the group answers. */
    suspend fun joinGroup(conversationId: String): Result<Unit>
    suspend fun cancelJoinRequest(conversationId: String): Result<Unit>

    /** Only group admins may call these two. */
    suspend fun joinRequests(conversationId: String): Result<List<User>>
    suspend fun answerJoinRequest(conversationId: String, userId: String, approve: Boolean): Result<Conversation>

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
    suspend fun forward(messages: List<ChatMessage>, conversationIds: List<String>): Result<Unit>

    /** Sends a photo, GIF, video or document; [onProgress] goes from 0 to 1. */
    suspend fun sendFile(conversationId: String, uri: Uri, caption: String, onProgress: (Float) -> Unit): Result<ChatMessage>

    /** [liveMinutes] null sends the spot as it is now. */
    suspend fun sendLocation(conversationId: String, latitude: Double, longitude: Double, liveMinutes: Int?): Result<ChatMessage>
    /** Fails with status 410 once the share has ended. */
    /** Live locations as they move, pushed by the server. */
    val liveMoves: Flow<com.lambrk.android.domain.model.LiveMove>
    suspend fun moveLiveLocation(messageId: String, latitude: Double, longitude: Double, speed: Float?): Result<Unit>
    suspend fun stopLiveLocation(messageId: String): Result<Unit>

    /** One message as it is now. */
    suspend fun message(messageId: String): Result<ChatMessage>

    /** Downloads an attachment into the app's cache. */
    suspend fun download(message: ChatMessage, onProgress: (Float) -> Unit = {}): Result<java.io.File>

    /** Recent photos, GIFs, videos and documents. */
    suspend fun sharedMedia(conversationId: String): Result<List<ChatMessage>>

    /** A null [hours] mutes until it is turned back on. */
    suspend fun setMuted(conversationId: String, muted: Boolean, hours: Int? = null): Result<Unit>

    /** [withMessages] sends the latest messages of an encrypted chat, which the server can't read, to the moderators. */
    suspend fun reportChat(conversationId: String, reason: String, withMessages: Boolean = false, blockGroup: Boolean = false): Result<Unit>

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
