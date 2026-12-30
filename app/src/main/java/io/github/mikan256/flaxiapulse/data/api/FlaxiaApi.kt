package io.github.mikan256.flaxiapulse.data.api

import io.github.mikan256.flaxiapulse.BuildConfig
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

suspend fun Call.await(): Response = suspendCancellableCoroutine { continuation ->
    continuation.invokeOnCancellation {
        try {
            cancel()
        } catch (_: Exception) {
            // Cancellation is best effort.
        }
    }
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) {
            if (!continuation.isCancelled) {
                continuation.resumeWithException(e)
            }
        }

        override fun onResponse(call: Call, response: Response) {
            if (continuation.isCancelled) {
                response.close()
            } else {
                continuation.resume(response)
            }
        }
    })
}

class FlaxiaApi(
    private val client: OkHttpClient,
    internal val json: Json = FlaxiaJson,
    private val userAgent: String = "FlaxiaPulse/${BuildConfig.VERSION_NAME}",
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    internal fun urlBuilder(vararg segments: String): HttpUrl.Builder =
        BASE_URL.toHttpUrl().newBuilder().apply {
            segments.forEach { addPathSegment(it) }
        }

    private fun Request.Builder.defaults(): Request.Builder = this
        .header("User-Agent", userAgent)
        .header("Accept", "application/json")

    internal suspend fun execute(request: Request): String = withContext(Dispatchers.IO) {
        val response = client.newCall(request).await()
        response.use { res ->
            val body = res.body.string()
            if (!res.isSuccessful) {
                throw parseApiError(res.code, body)
            }
            body
        }
    }

    internal suspend fun <T> decode(serializer: KSerializer<T>, text: String): T =
        withContext(Dispatchers.IO) {
            try {
                json.decodeFromString(serializer, text)
            } catch (e: SerializationException) {
                throw ApiException(0, null, "レスポンスの解析に失敗しました")
            } catch (e: IllegalArgumentException) {
                throw ApiException(0, null, "レスポンスの解析に失敗しました")
            }
        }

    private fun parseApiError(status: Int, body: String): ApiException {
        val parsed = runCatching {
            val obj = json.parseToJsonElement(body) as? JsonObject
            val error = (obj?.get("error") as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
            val code = (obj?.get("code") as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
            error to code
        }.getOrNull()
        val error = parsed?.first
        val code = parsed?.second ?: error
        return ApiException(status, code, error ?: "HTTP $status")
    }

    internal suspend fun get(url: HttpUrl): String =
        execute(Request.Builder().url(url).defaults().get().build())

    internal suspend fun postEmpty(url: HttpUrl): String =
        execute(Request.Builder().url(url).defaults().post(ByteArray(0).toRequestBody(null)).build())

    internal suspend fun delete(url: HttpUrl): String =
        execute(Request.Builder().url(url).defaults().delete().build())

    internal suspend fun postJson(url: HttpUrl, payload: String): String =
        execute(Request.Builder().url(url).defaults().post(payload.toRequestBody(jsonMediaType)).build())

    suspend fun downloadToFile(url: String, destination: File, maxBytes: Long) {
        val parsed = url.toHttpUrlOrNull()
            ?: throw ApiException(0, null, "ダウンロードURLが不正です")
        val request = Request.Builder()
            .url(parsed)
            .header("User-Agent", userAgent)
            .header("Accept", "*/*")
            .get()
            .build()
        withContext(Dispatchers.IO) {
            val response = client.newCall(request).await()
            response.use { res ->
                if (!res.isSuccessful) {
                    throw parseApiError(res.code, res.body.string())
                }
                val declaredLength = res.body.contentLength()
                if (declaredLength > maxBytes) {
                    throw downloadTooLarge()
                }
                val parent = destination.parentFile
                if (parent != null && !parent.exists() && !parent.mkdirs() && !parent.exists()) {
                    throw IOException("Failed to create download directory")
                }
                var total = 0L
                try {
                    res.body.byteStream().use { input ->
                        FileOutputStream(destination).use { output ->
                            val buffer = ByteArray(DOWNLOAD_BUFFER_BYTES)
                            while (true) {
                                ensureActive()
                                val read = input.read(buffer)
                                if (read < 0) break
                                if (read == 0) continue
                                total += read
                                if (total > maxBytes) {
                                    throw downloadTooLarge()
                                }
                                output.write(buffer, 0, read)
                            }
                        }
                    }
                } catch (e: Throwable) {
                    runCatching { destination.delete() }
                    throw e
                }
            }
        }
    }

    private fun downloadTooLarge(): ApiException =
        ApiException(413, "too_large", "ダウンロードサイズが上限を超えています")

    companion object {
        const val BASE_URL = "https://flaxia.app"
        private const val DOWNLOAD_BUFFER_BYTES = 64 * 1024
    }
}
