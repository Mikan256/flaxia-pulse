package io.github.mikan256.flaxiapulse.data.api

import kotlinx.serialization.encodeToString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UserProfileModelsTest {
    @Test
    fun parsesProfileUpdateResponse() {
        val response = FlaxiaJson.decodeFromString<UserResponse>(PROFILE_UPDATE_JSON)
        val user = response.user
        assertEquals("u1", user.id)
        assertEquals("alice", user.username)
        assertEquals("Alice", user.displayName)
        assertEquals("updated bio", user.bio)
        assertEquals("avatars/u1.png", user.avatarKey)
        assertEquals("Pioneer", user.titleName)
        assertEquals("パイオニア", user.titleNameJa)
        assertEquals("desc", user.titleDescription)
        assertEquals("説明", user.titleDescriptionJa)
        assertEquals("icon.png", user.titleIcon)
    }

    @Test
    fun parsesAvatarUploadResponse() {
        val success = FlaxiaJson.decodeFromString<AvatarUploadResponse>(
            """{"success":true,"avatar_key":"avatars/u1.png"}""",
        )
        assertTrue(success.success)
        assertEquals("avatars/u1.png", success.avatarKey)

        val failure = FlaxiaJson.decodeFromString<AvatarUploadResponse>("""{"success":false}""")
        assertFalse(failure.success)
        assertNull(failure.avatarKey)
    }

    @Test
    fun serializesUpdateProfileRequestWithEmptyBio() {
        val json = FlaxiaJson.encodeToString(UpdateProfileRequest(displayName = "Alice", bio = ""))
        assertTrue(json.contains("\"display_name\":\"Alice\""))
        assertTrue(json.contains("\"bio\":\"\""))
    }

    @Test
    fun serializesUpdateProfileRequest() {
        val json = FlaxiaJson.encodeToString(UpdateProfileRequest(displayName = "Alice", bio = "hi"))
        assertTrue(json.contains("\"display_name\":\"Alice\""))
        assertTrue(json.contains("\"bio\":\"hi\""))
    }

    companion object {
        private val PROFILE_UPDATE_JSON = """
            {
              "user": {
                "id": "u1",
                "username": "alice",
                "display_name": "Alice",
                "bio": "updated bio",
                "avatar_key": "avatars/u1.png",
                "title_name": "Pioneer",
                "title_name_ja": "パイオニア",
                "title_description": "desc",
                "title_description_ja": "説明",
                "title_icon": "icon.png"
              }
            }
        """.trimIndent()
    }
}
