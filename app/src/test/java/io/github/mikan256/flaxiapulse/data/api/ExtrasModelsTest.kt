package io.github.mikan256.flaxiapulse.data.api

import kotlinx.serialization.encodeToString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExtrasModelsTest {
    @Test
    fun parsesLinkPreview() {
        val preview = FlaxiaJson.decodeFromString<LinkPreview>(
            """{"title":"Example","description":"Desc","image":"https://img.example/a.png","siteName":"Example Site","url":"https://example.com/a"}""",
        )
        assertEquals("Example", preview.title)
        assertEquals("Desc", preview.description)
        assertEquals("https://img.example/a.png", preview.image)
        assertEquals("Example Site", preview.siteName)
        assertEquals("https://example.com/a", preview.url)
    }

    @Test
    fun linkPreviewDefaultsToEmptyStrings() {
        val preview = FlaxiaJson.decodeFromString<LinkPreview>("{}")
        assertEquals("", preview.title)
        assertEquals("", preview.description)
        assertEquals("", preview.image)
        assertEquals("", preview.siteName)
        assertEquals("", preview.url)
    }

    @Test
    fun parsesReportResponse() {
        val response = FlaxiaJson.decodeFromString<ReportResponse>(
            """{"success":true,"report_id":"r1"}""",
        )
        assertTrue(response.success)
        assertEquals("r1", response.reportId)

        val defaults = FlaxiaJson.decodeFromString<ReportResponse>("{}")
        assertFalse(defaults.success)
        assertNull(defaults.reportId)
    }

    @Test
    fun serializesReportRequestWithoutDmca() {
        val json = FlaxiaJson.encodeToString(
            ReportRequest(postId = "p1", category = ReportCategories.SPAM),
        )
        assertTrue(json.contains("\"post_id\":\"p1\""))
        assertTrue(json.contains("\"category\":\"spam\""))
        assertFalse(json.contains("\"dmca\""))
    }

    @Test
    fun serializesReportRequestWithDmca() {
        val request = ReportRequest(
            postId = "p2",
            category = ReportCategories.COPYRIGHT,
            dmca = DmcaInfo(
                workDescription = "My work",
                reporterEmail = "user@example.com",
                sworn = true,
            ),
        )
        val json = FlaxiaJson.encodeToString(request)
        assertTrue(json.contains("\"post_id\":\"p2\""))
        assertTrue(json.contains("\"category\":\"copyright\""))
        assertTrue(json.contains("\"work_description\":\"My work\""))
        assertTrue(json.contains("\"reporter_email\":\"user@example.com\""))
        assertTrue(json.contains("\"sworn\":true"))

        val decoded = FlaxiaJson.decodeFromString<ReportRequest>(json)
        assertEquals(request, decoded)
    }

    @Test
    fun reportCategoriesCoverServerValues() {
        assertEquals(
            listOf(
                "spam",
                "harassment",
                "inappropriate",
                "misinformation",
                "other",
                "hate_speech",
                "copyright",
                "csam",
                "malware",
                "privacy",
                "nsfw_untagged",
            ),
            ReportCategories.ALL,
        )
        assertEquals("hate_speech", ReportCategories.HATE_SPEECH)
        assertEquals("nsfw_untagged", ReportCategories.NSFW_UNTAGGED)
    }

    @Test
    fun parsesAllStampsResponse() {
        val response = FlaxiaJson.decodeFromString<StampsResponse>(
            """{"stamps":[{"id":"s1","name":":wave:","url":"/api/images/stamp/u1/x.png","user_id":"u1","username":"alice"}]}""",
        )
        assertEquals(1, response.stamps.size)
        val stamp = response.stamps[0]
        assertEquals("s1", stamp.id)
        assertEquals(":wave:", stamp.name)
        assertEquals("/api/images/stamp/u1/x.png", stamp.url)
        assertEquals("u1", stamp.userId)
        assertEquals("alice", stamp.username)
        assertNull(stamp.createdAt)
    }

    @Test
    fun parsesMyStampsResponse() {
        val response = FlaxiaJson.decodeFromString<StampsResponse>(
            """{"stamps":[{"id":"s2","name":":cat:","url":"/api/images/stamp/u1/y.png","created_at":"2026-01-01T00:00:00Z"}]}""",
        )
        assertEquals(1, response.stamps.size)
        val stamp = response.stamps[0]
        assertEquals("s2", stamp.id)
        assertEquals(":cat:", stamp.name)
        assertEquals("/api/images/stamp/u1/y.png", stamp.url)
        assertNull(stamp.userId)
        assertNull(stamp.username)
        assertEquals("2026-01-01T00:00:00Z", stamp.createdAt)
    }

    @Test
    fun parsesCreateAndDeleteStampResponses() {
        val created = FlaxiaJson.decodeFromString<CreateStampResponse>(
            """{"id":"s3","name":":new:","url":"/api/images/stamp/u1/z.png"}""",
        )
        assertEquals("s3", created.id)
        assertEquals(":new:", created.name)
        assertEquals("/api/images/stamp/u1/z.png", created.url)

        val deleted = FlaxiaJson.decodeFromString<DeleteStampResponse>("""{"deleted":true}""")
        assertTrue(deleted.deleted)
        assertFalse(FlaxiaJson.decodeFromString<DeleteStampResponse>("{}").deleted)
    }

    @Test
    fun parsesBugReportResponse() {
        val response = FlaxiaJson.decodeFromString<BugReportResponse>(
            """{"issueNumber":42,"issueUrl":"https://github.com/TeamFlaxia/flaxia/issues/42"}""",
        )
        assertTrue(response.success)
        assertEquals(42, response.issueNumber)
        assertEquals("https://github.com/TeamFlaxia/flaxia/issues/42", response.issueUrl)
        assertFalse(response.duplicate)

        val duplicate = FlaxiaJson.decodeFromString<BugReportResponse>(
            """{"issueNumber":7,"issueUrl":"https://github.com/TeamFlaxia/flaxia/issues/7","duplicate":true,"ignored":"x"}""",
        )
        assertEquals(7, duplicate.issueNumber)
        assertEquals("https://github.com/TeamFlaxia/flaxia/issues/7", duplicate.issueUrl)
        assertTrue(duplicate.duplicate)
    }
}
