package com.lambrk.android.data.remote

import com.lambrk.android.core.config.AppConfig
import com.lambrk.android.core.network.dto.*
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

/*
 * Converts Node backend payloads into the app's existing DTOs, so the mappers,
 * Room cache and session storage stay unchanged.
 */

/** Media is stored on the Node server and returned as "/uploads/..."; make it absolute. */
fun absoluteUrl(url: String?): String? = when {
    url.isNullOrBlank() -> null
    url.startsWith("http://") || url.startsWith("https://") -> url
    else -> AppConfig.apiBaseUrl.trimEnd('/') + "/" + url.trimStart('/')
}

/** 1 / -1 / "upvote" / "downvote" → "UPVOTE" / "DOWNVOTE" (understood by Vote.from). */
fun JsonElement?.toVoteString(): String? {
    val p = this as? JsonPrimitive ?: return null
    p.intOrNull?.let {
        return when {
            it > 0 -> "UPVOTE"; it < 0 -> "DOWNVOTE"; else -> null
        }
    }
    return when (p.content.lowercase()) {
        "upvote", "like" -> "UPVOTE"
        "downvote", "dislike" -> "DOWNVOTE"
        else -> null
    }
}

fun NodeUserDto.toLegacy() = UserDto(
    id = id,
    username = username,
    displayName = displayName?.takeIf { it.isNotBlank() } ?: username,
    bio = bio,
    location = location,
    website = website,
    avatarUrl = absoluteUrl(avatarUrl),
    headerImageUrl = absoluteUrl(coverUrl),
    karma = karma,
    createdAt = createdAt,
    postCount = postCount,
    followerCount = followerCount,
    followingCount = followingCount,
    followedByCurrentUser = isFollowedByMe,
    followRequested = followRequested,
    privateAccount = privateAccount,
    canShowFollowButton = canShowFollowButton,
    canViewFollowerList = canViewFollowerList,
    canViewFollowingList = canViewFollowingList,
    messageButtonEnabled = messageButtonEnabled,
    // The Node backend has follows but no friend requests.
    canShowAddFriendButton = false,
)

fun NodeAuthDto.toLegacy() = AuthResponseDto(
    accessToken = accessToken,
    refreshToken = refreshToken,
    expiresIn = 15 * 60,
    user = user.toLegacy(),
)

fun NodeCommunityDto.toLegacy() = CommunityDto(
    id = id,
    name = name,
    title = displayName ?: name,
    description = description,
    iconImageUrl = absoluteUrl(iconUrl),
    headerImageUrl = absoluteUrl(bannerUrl),
    sidebarText = rules,
    isPublic = isPublic,
    isRestricted = isRestricted,
    isOver18 = isOver18,
    createdBy = creator?.toLegacy(),
    createdAt = createdAt,
    memberCount = memberCount,
    isUserSubscribed = isUserSubscribed,
)

fun NodePostDto.toLegacy() = PostDto(
    id = id,
    shortCode = shortCode,
    viewCount = viewCount,
    title = title,
    categoryName = category?.name,
    tags = tags,
    content = caption.orEmpty(),
    thumbnailUrl = absoluteUrl(thumbnailUrl),
    score = netScore,
    likeCount = upvotes,
    dislikeCount = downvotes,
    commentCount = commentCount,
    author = user.toLegacy(),
    community = community?.toLegacy(),
    media = listOfNotNull(
        absoluteUrl(videoUrl)?.let { url ->
            PostMediaDto(
                url = url,
                // The cover frame doubles as the poster image.
                thumbnailUrl = absoluteUrl(imageUrl) ?: absoluteUrl(thumbnailUrl),
                type = "VIDEO",
                mimeType = "video/mp4",
                altText = altText,
            )
        } ?: absoluteUrl(imageUrl)?.let { url ->
            PostMediaDto(
                url = url,
                thumbnailUrl = absoluteUrl(thumbnailUrl),
                type = "IMAGE",
                mimeType = if (isGif) "image/gif" else "image/jpeg",
                altText = altText,
            )
        }
    ) + extraMedia.mapNotNull { extra ->
        absoluteUrl(extra.url)?.let { url ->
            PostMediaDto(
                url = url,
                thumbnailUrl = absoluteUrl(extra.thumbnailUrl),
                type = if (extra.mediaType == "VIDEO") "VIDEO" else "IMAGE",
                mimeType = when (extra.mediaType) {
                    "VIDEO" -> "video/mp4"
                    "GIF" -> "image/gif"
                    else -> "image/jpeg"
                },
                altText = altText,
            )
        }
    },
    createdAt = createdAt,
    userVote = userVote.toVoteString(),
    userSaved = isSaved,
    isLoopMix = isLoopMix && videoUrl != null,
)

fun NodeCommentDto.toLegacy(replies: List<CommentDto>? = null) = CommentDto(
    id = id,
    content = content,
    isDeleted = isDeleted,
    score = netScore,
    likeCount = upvotes,
    dislikeCount = downvotes,
    replyCount = replies?.size ?: 0,
    depthLevel = depth,
    author = user.toLegacy(),
    postId = postId,
    parentId = parentId,
    replies = replies,
    createdAt = createdAt,
    userVote = userVote.toVoteString(),
)

/** The API returns a flat list; nest direct replies under their parent (one level, like the UI). */
fun List<NodeCommentDto>.toThreaded(): List<CommentDto> {
    val byParent = filter { it.parentId != null }.groupBy { it.parentId }
    val ids = map { it.id }.toSet()
    return filter { it.parentId == null || it.parentId !in ids }
        .map { top -> top.toLegacy(byParent[top.id].orEmpty().map { it.toLegacy() }) }
}

fun NodeNotificationDto.toLegacy() = NotificationDto(
    id = id,
    type = type.uppercase(),
    title = when (type) {
        "comment_reply" -> "New reply"
        "post_comment" -> "New comment"
        "post_like", "comment_like" -> "New like"
        "post_mention", "comment_mention" -> "You were mentioned"
        "user_follow" -> "New follower"
        "follow_request" -> "Follow request"
        "follow_approved" -> "Request accepted"
        "group_added" -> "New group"
        "group_renamed", "group_icon" -> "Group updated"
        "group_admin", "group_admin_removed" -> "Group admin"
        "group_removed" -> "Removed from group"
        "group_vote" -> "Group vote"
        "group_mention" -> "You were mentioned"
        "group_join_request" -> "Join request"
        "group_join_approved" -> "Request approved"
        else -> type.replace('_', ' ').replaceFirstChar { it.uppercase() }
    },
    message = content,
    relatedPostId = postId,
    relatedCommentId = commentId,
    // Only a follow opens the person; the others open what they did it to.
    relatedUsername = actorUsername.takeIf { type == "user_follow" || type == "follow_approved" },
    conversationId = conversationId,
    actorUsername = actorUsername,
    actorAvatarUrl = absoluteUrl(actorAvatarUrl),
    relatedCommentPreview = preview,
    imageUrl = absoluteUrl(imageUrl),
    context = context,
    isRead = isRead,
    createdAt = createdAt,
)
