package io.github.mikan256.flaxiapulse.util

import io.github.mikan256.flaxiapulse.data.api.Attachment

object MediaUrls {
    const val BASE_URL = "https://flaxia.app"
    const val DEFAULT_AVATAR_URL = "$BASE_URL/api/images/default-avatar"

    fun avatarUrl(avatarKey: String?): String =
        if (avatarKey.isNullOrBlank()) DEFAULT_AVATAR_URL
        else "$BASE_URL/api/images/$avatarKey"

    fun headerUrl(headerKey: String?): String? =
        headerKey?.takeIf { it.isNotBlank() }?.let { "$BASE_URL/api/images/$it" }

    fun attachmentUrl(attachment: Attachment): String? {
        val key = attachment.r2Key
        if (key.isBlank()) return null
        return when (attachment.kind.lowercase()) {
            "image" -> "$BASE_URL/api/images/$key"
            "audio" -> "$BASE_URL/api/audio/$key"
            "video" -> "$BASE_URL/api/video/$key"
            "document" -> "$BASE_URL/api/documents/$key"
            else -> null
        }
    }

    fun attachmentUrl(kind: String, r2Key: String): String? =
        attachmentUrl(Attachment(r2Key = r2Key, kind = kind))

    fun legacyGifUrl(gifKey: String): String? =
        gifKey.takeIf { it.isNotBlank() }?.let { "$BASE_URL/api/images/$it" }

    fun imageUrl(imageKey: String?): String? =
        imageKey?.takeIf { it.isNotBlank() }?.let { "$BASE_URL/api/images/$it" }

    fun thumbnailUrl(thumbnailKey: String?): String? =
        thumbnailKey?.takeIf { it.isNotBlank() }?.let { "$BASE_URL/api/images/$it" }

    fun resolveUrl(pathOrUrl: String?): String? {
        val value = pathOrUrl?.trim().orEmpty()
        if (value.isEmpty()) return null
        if (value.startsWith("http://") || value.startsWith("https://")) return value
        if (value.startsWith("//")) return "https:$value"
        return if (value.startsWith("/")) "$BASE_URL$value" else "$BASE_URL/$value"
    }

    fun attachmentLabel(kind: String): String = when (kind.lowercase()) {
        "audio" -> "音声"
        "video" -> "動画"
        "document" -> "ドキュメント"
        "image" -> "画像"
        else -> kind
    }
}
