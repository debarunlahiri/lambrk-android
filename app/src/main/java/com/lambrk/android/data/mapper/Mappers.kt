package com.lambrk.android.data.mapper

import com.lambrk.android.core.network.dto.*
import com.lambrk.android.domain.model.*

fun UserDto.toDomain() = User(
    id = id,
    username = username,
    displayName = displayName?.takeIf { it.isNotBlank() } ?: username,
    bio = bio,
    location = location,
    website = website,
    avatarUrl = avatarUrl,
    headerImageUrl = headerImageUrl,
    isVerified = isVerified,
    karma = karma,
    createdAt = createdAt,
    followerCount = followerCount,
    followingCount = followingCount,
    friendCount = friendCount,
    isFollowedByMe = followedByCurrentUser == true,
    isFriend = friend == true,
    friendshipStatus = friendshipStatus,
    isPrivate = privateAccount == true,
    followRequested = followRequested,
    canShowFollowButton = canShowFollowButton ?: true,
    canShowAddFriendButton = canShowAddFriendButton ?: true,
    canViewFollowerList = canViewFollowerList ?: true,
    canViewFollowingList = canViewFollowingList ?: true,
    messageButtonEnabled = messageButtonEnabled ?: true,
    postCount = postCount,
)

fun CategoryDto.toDomain() = Category(id, name, description, color, communityCount)

fun CommunityDto.toDomain() = Community(
    id = id,
    name = name,
    title = title?.takeIf { it.isNotBlank() } ?: name,
    description = description,
    sidebarText = sidebarText,
    iconUrl = iconImageUrl,
    headerUrl = headerImageUrl,
    memberCount = subscriberCount ?: memberCount ?: 0,
    activeUserCount = activeUserCount ?: 0,
    isOver18 = isOver18 == true,
    isSubscribed = isUserSubscribed == true,
    isModerator = isUserModerator == true,
    isPublic = isPublic != false,
    isRestricted = isRestricted == true,
    creatorId = createdBy?.id,
    categories = categories.orEmpty().map { it.toDomain() },
    createdAt = createdAt,
)

fun PostMediaDto.toDomain(): Media {
    val mime = mimeType.orEmpty()
    val isVideo =
        mime.startsWith("video/") || type.equals("VIDEO", true) || type.equals("POST_VIDEO", true)
    return Media(
        url = url,
        thumbnailUrl = thumbnailUrl,
        isVideo = isVideo,
        isGif = mime == "image/gif"
    )
}

fun PostDto.toDomain() = Post(
    id = id,
    title = title,
    content = content,
    author = author.toDomain(),
    community = community?.toDomain(),
    media = media.orEmpty().map { it.toDomain() },
    likeCount = likeCount,
    dislikeCount = dislikeCount,
    commentCount = commentCount,
    viewCount = viewCount,
    score = score,
    isOver18 = isOver18,
    isSpoiler = isSpoiler,
    isStickied = isStickied,
    flairText = flairText,
    createdAt = createdAt,
    userVote = Vote.from(userVote),
    isBookmarked = userSaved == true,
    isLoopMix = isLoopMix,
    categoryName = categoryName,
    shortCode = shortCode,
    tags = tags,
)

fun CommentDto.toDomain(): Comment = Comment(
    id = id,
    content = content,
    author = author.toDomain(),
    postId = postId,
    parentId = parentId,
    likeCount = likeCount,
    dislikeCount = dislikeCount,
    replyCount = replyCount,
    replies = replies.orEmpty().map { it.toDomain() },
    createdAt = createdAt,
    userVote = Vote.from(userVote),
    isDeleted = isDeleted,
)

fun NotificationDto.toDomain() = AppNotification(
    id = id,
    type = type,
    title = title.orEmpty(),
    message = message.orEmpty(),
    relatedPostId = relatedPostId,
    relatedUsername = relatedUsername,
    preview = relatedCommentPreview ?: relatedPostTitle,
    isRead = isRead,
    createdAt = createdAt,
    conversationId = conversationId,
    actorUsername = actorUsername,
    actorAvatarUrl = actorAvatarUrl,
    imageUrl = imageUrl,
    context = context,
)

fun ChatMessageDto.toDomain() = ChatMessage(
    id = id,
    conversationId = conversationId,
    senderUsername = senderUsername,
    senderAvatarUrl = senderAvatarUrl,
    content = if (isDeleted) "This message was deleted" else content.orEmpty(),
    attachmentUrl = attachmentUrl,
    isRead = isRead,
    isDeleted = isDeleted,
    createdAt = createdAt,
)

fun FileDto.toDomain() = AppFile(
    id = fileId,
    name = originalFileName ?: fileName ?: fileId,
    url = fileUrl,
    thumbnailUrl = thumbnailUrl,
    type = type,
    mimeType = mimeType,
    size = fileSize,
    uploadedAt = uploadedAt,
)

fun FileStatsDto.toDomain() = FileStats(totalFiles, totalSize, imageCount, videoCount)

fun PrivacySettingsDto.toDomain() = PrivacySettings(
    privateAccount, hideFollowerCount, hideFollowerList, hideFollowingCount, hideFollowingList,
    hideAddFriendButton, hideFollowButton, hideFromMutualList, messageButtonEnabled,
)

fun <T, R> PageDto<T>.toPaged(page: Int, map: (T) -> R) =
    PagedList(content.map(map), page, isLast || content.isEmpty())
