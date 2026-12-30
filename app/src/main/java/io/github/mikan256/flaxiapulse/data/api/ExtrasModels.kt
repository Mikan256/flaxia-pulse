package io.github.mikan256.flaxiapulse.data.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class LinkPreview(
    val title: String = "",
    val description: String = "",
    val image: String = "",
    val siteName: String = "",
    val url: String = "",
)

@Serializable
data class DmcaInfo(
    @SerialName("work_description") val workDescription: String,
    @SerialName("reporter_email") val reporterEmail: String,
    val sworn: Boolean,
)

@Serializable
data class ReportRequest(
    @SerialName("post_id") val postId: String,
    val category: String,
    val dmca: DmcaInfo? = null,
)

@Serializable
data class ReportResponse(
    val success: Boolean = false,
    @SerialName("report_id") val reportId: String? = null,
)

object ReportCategories {
    const val SPAM = "spam"
    const val HARASSMENT = "harassment"
    const val INAPPROPRIATE = "inappropriate"
    const val MISINFORMATION = "misinformation"
    const val OTHER = "other"
    const val HATE_SPEECH = "hate_speech"
    const val COPYRIGHT = "copyright"
    const val CSAM = "csam"
    const val MALWARE = "malware"
    const val PRIVACY = "privacy"
    const val NSFW_UNTAGGED = "nsfw_untagged"

    val ALL = listOf(
        SPAM,
        HARASSMENT,
        INAPPROPRIATE,
        MISINFORMATION,
        OTHER,
        HATE_SPEECH,
        COPYRIGHT,
        CSAM,
        MALWARE,
        PRIVACY,
        NSFW_UNTAGGED,
    )
}

@Serializable
data class Stamp(
    val id: String = "",
    val name: String = "",
    val url: String = "",
    @SerialName("user_id") val userId: String? = null,
    val username: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
)

@Serializable
data class StampsResponse(
    val stamps: List<Stamp> = emptyList(),
)

@Serializable
data class CreateStampResponse(
    val id: String = "",
    val name: String = "",
    val url: String = "",
)

@Serializable
data class DeleteStampResponse(
    val deleted: Boolean = false,
)

class BugReportInput(
    val feature: String = "",
    val summary: String,
    val details: String,
    val reproduction: String = "",
    val language: String = "ja",
    val publicConfirmation: Boolean = true,
    val screenshot: ByteArray? = null,
    val screenshotFilename: String? = null,
    val screenshotContentType: String? = null,
    val screenshotConsent: Boolean = false,
    val diagnosticsConsent: Boolean = false,
    val diagnostics: String? = null,
)

/**
 * Upstream `/api/bug-reports` returns `{ "issueNumber", "issueUrl" }` on 201 and adds
 * `"duplicate": true` for a cached duplicate response (200). `success` is not sent by
 * the server and defaults to true.
 */
@Serializable
data class BugReportResponse(
    val success: Boolean = true,
    val issueNumber: Int? = null,
    val issueUrl: String? = null,
    val duplicate: Boolean = false,
)
