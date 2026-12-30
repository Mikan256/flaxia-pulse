package io.github.mikan256.flaxiapulse.data.repository

import io.github.mikan256.flaxiapulse.data.api.BugReportInput
import io.github.mikan256.flaxiapulse.data.api.BugReportResponse
import io.github.mikan256.flaxiapulse.data.api.CreateStampResponse
import io.github.mikan256.flaxiapulse.data.api.DeleteStampResponse
import io.github.mikan256.flaxiapulse.data.api.FlaxiaApi
import io.github.mikan256.flaxiapulse.data.api.LinkPreview
import io.github.mikan256.flaxiapulse.data.api.ReportRequest
import io.github.mikan256.flaxiapulse.data.api.ReportResponse
import io.github.mikan256.flaxiapulse.data.api.StampsResponse
import io.github.mikan256.flaxiapulse.data.api.createStamp
import io.github.mikan256.flaxiapulse.data.api.deleteStamp
import io.github.mikan256.flaxiapulse.data.api.getAllStamps
import io.github.mikan256.flaxiapulse.data.api.getLinkPreview
import io.github.mikan256.flaxiapulse.data.api.getMyStamps
import io.github.mikan256.flaxiapulse.data.api.reportPost
import io.github.mikan256.flaxiapulse.data.api.submitBugReport
import io.github.mikan256.flaxiapulse.data.auth.AuthManager

class ExtrasRepository(
    private val api: FlaxiaApi,
    private val authManager: AuthManager,
) {
    suspend fun getLinkPreview(url: String): LinkPreview =
        authedCall(authManager) { api.getLinkPreview(url) }

    suspend fun reportPost(request: ReportRequest): ReportResponse =
        authedCall(authManager) { api.reportPost(request) }

    suspend fun submitBugReport(input: BugReportInput): BugReportResponse =
        authedCall(authManager) { api.submitBugReport(input) }

    suspend fun getAllStamps(): StampsResponse = api.getAllStamps()

    suspend fun getMyStamps(): StampsResponse =
        authedCall(authManager) { api.getMyStamps() }

    suspend fun createStamp(
        imageBytes: ByteArray,
        filename: String,
        contentType: String,
        name: String,
    ): CreateStampResponse =
        authedCall(authManager) { api.createStamp(imageBytes, filename, contentType, name) }

    suspend fun deleteStamp(id: String): DeleteStampResponse =
        authedCall(authManager) { api.deleteStamp(id) }
}
