package com.lambrk.android.core.network.dto

import kotlinx.serialization.Serializable

@Serializable
data class NodeStoryUserDto(val id: String, val username: String, val displayName: String? = null, val avatarUrl: String? = null)

@Serializable
data class NodeStoryTrayItemDto(
    val user: NodeStoryUserDto,
    val storyCount: Int = 0,
    val hasUnseen: Boolean = false,
    val latestAt: String? = null,
)

@Serializable
data class NodeStoryTrayDto(val items: List<NodeStoryTrayItemDto> = emptyList())

@Serializable
data class NodeStoryDto(
    val id: String,
    val mediaUrl: String,
    val mediaType: String = "IMAGE",
    val caption: String? = null,
    val durationMs: Int? = null,
    val createdAt: String? = null,
    val expiresAt: String? = null,
    val seen: Boolean = false,
    val viewCount: Int? = null,
    val user: NodeStoryUserDto? = null,
)

@Serializable
data class NodeStoryListDto(val stories: List<NodeStoryDto> = emptyList())
@Serializable
data class NodeStoryCreatedDto(val story: NodeStoryDto)

@Serializable
data class NodeStoryViewerDto(
    val id: String,
    val username: String,
    val displayName: String? = null,
    val viewedAt: String? = null,
    val avatarUrl: String? = null
)

@Serializable
data class NodeStoryViewersDto(val viewers: List<NodeStoryViewerDto> = emptyList())
@Serializable
class NodeEmptyDto
@Serializable
data class NodeStorySettingsDto(val audience: String = "EVERYONE", val closeFriends: List<NodeStoryUserDto> = emptyList())
@Serializable
data class NodeStoryAudienceDto(val audience: String)
@Serializable
data class NodeCloseFriendDto(val on: Boolean)
