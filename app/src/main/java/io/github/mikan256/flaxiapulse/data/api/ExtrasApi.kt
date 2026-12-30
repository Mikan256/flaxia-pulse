package io.github.mikan256.flaxiapulse.data.api

import io.github.mikan256.flaxiapulse.BuildConfig
import kotlinx.serialization.encodeToString
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

suspend fun FlaxiaApi.getLinkPreview(url: String): LinkPreview {
    val target = urlBuilder("api", "link-preview")
        .addQueryParameter("url", url)
        .build()
    return decode(LinkPreview.serializer(), get(target))
}

suspend fun FlaxiaApi.reportPost(request: ReportRequest): ReportResponse {
    val payload = json.encodeToString(request)
    return decode(
        ReportResponse.serializer(),
        postJson(urlBuilder("api", "report").build(), payload),
    )
}

suspend fun FlaxiaApi.submitBugReport(input: BugReportInput): BugReportResponse {
    val builder = MultipartBody.Builder()
        .setType(MultipartBody.FORM)
        .addFormDataPart("feature", input.feature)
        .addFormDataPart("summary", input.summary)
        .addFormDataPart("details", input.details)
        .addFormDataPart("reproduction", input.reproduction)
        .addFormDataPart("language", input.language)
        .addFormDataPart("publicConfirmation", input.publicConfirmation.toString())
        .addFormDataPart("screenshotConsent", input.screenshotConsent.toString())
        .addFormDataPart("diagnosticsConsent", input.diagnosticsConsent.toString())
    val diagnostics = input.diagnostics
    if (input.diagnosticsConsent && diagnostics != null) {
        builder.addFormDataPart("diagnostics", diagnostics)
    }
    val screenshot = input.screenshot
    if (screenshot != null) {
        val filename = input.screenshotFilename?.takeIf { it.isNotBlank() } ?: "screenshot.png"
        val contentType = input.screenshotContentType?.takeIf { it.isNotBlank() } ?: "image/png"
        builder.addFormDataPart(
            "screenshot",
            filename,
            screenshot.toRequestBody(contentType.toMediaType()),
        )
    }
    val request = Request.Builder()
        .url(urlBuilder("api", "bug-reports").build())
        .header("User-Agent", "FlaxiaPulse/${BuildConfig.VERSION_NAME}")
        .header("Accept", "application/json")
        .post(builder.build())
        .build()
    return decode(BugReportResponse.serializer(), execute(request))
}

suspend fun FlaxiaApi.getAllStamps(): StampsResponse =
    decode(StampsResponse.serializer(), get(urlBuilder("api", "stamps", "all").build()))

suspend fun FlaxiaApi.getMyStamps(): StampsResponse =
    decode(StampsResponse.serializer(), get(urlBuilder("api", "stamps").build()))

suspend fun FlaxiaApi.createStamp(
    imageBytes: ByteArray,
    filename: String,
    contentType: String,
    name: String,
): CreateStampResponse {
    val multipart = MultipartBody.Builder()
        .setType(MultipartBody.FORM)
        .addFormDataPart("file", filename, imageBytes.toRequestBody(contentType.toMediaType()))
        .addFormDataPart("name", name)
        .build()
    val request = Request.Builder()
        .url(urlBuilder("api", "stamps").build())
        .header("User-Agent", "FlaxiaPulse/${BuildConfig.VERSION_NAME}")
        .header("Accept", "application/json")
        .post(multipart)
        .build()
    return decode(CreateStampResponse.serializer(), execute(request))
}

suspend fun FlaxiaApi.deleteStamp(id: String): DeleteStampResponse =
    decode(DeleteStampResponse.serializer(), delete(urlBuilder("api", "stamps", id).build()))
