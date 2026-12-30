package io.github.mikan256.flaxiapulse.data.auth

import okhttp3.HttpUrl.Companion.toHttpUrl
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

data class AuthCallback(
    val code: String,
    val state: String,
)

object Pkce {
    private const val AUTH_BASE_URL = "https://auth.flaxia.app/login"
    private const val RETURN_URI = "flaxia://auth/callback"
    private const val TOKEN_BYTES = 32

    private val random = SecureRandom()
    private val encoder: Base64.Encoder = Base64.getUrlEncoder().withoutPadding()
    private val decoder: Base64.Decoder = Base64.getUrlDecoder()

    fun randomToken(byteCount: Int = TOKEN_BYTES): String {
        val bytes = ByteArray(byteCount)
        random.nextBytes(bytes)
        return encoder.encodeToString(bytes)
    }

    fun generateVerifier(): String = randomToken()

    fun generateState(): String = randomToken()

    fun challengeFor(verifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(verifier.toByteArray(StandardCharsets.US_ASCII))
        return encoder.encodeToString(digest)
    }

    fun buildLoginUrl(
        challenge: String,
        state: String,
        register: Boolean = false,
        darkTheme: Boolean = false,
        lang: String = "ja",
    ): String {
        val builder = AUTH_BASE_URL.toHttpUrl().newBuilder()
            .addQueryParameter("code_challenge", challenge)
            .addQueryParameter("state", state)
            .addQueryParameter("return_uri", RETURN_URI)
            .addQueryParameter("lang", lang)
            .addQueryParameter("theme", if (darkTheme) "dark" else "light")
        if (register) {
            builder.addQueryParameter("mode", "register")
        }
        return builder.build().toString()
    }

    fun parseAuthCallback(rawUrl: String): AuthCallback? {
        val uri = try {
            URI(rawUrl)
        } catch (_: Exception) {
            return null
        }
        if (!uri.scheme.equals("flaxia", ignoreCase = true)) return null
        if (!uri.host.equals("auth", ignoreCase = true)) return null
        if (uri.path != "/callback") return null

        val query = uri.rawQuery ?: return null
        val params = HashMap<String, String>()
        for (part in query.split('&')) {
            if (part.isEmpty()) continue
            val idx = part.indexOf('=')
            val rawKey = if (idx >= 0) part.substring(0, idx) else part
            val rawValue = if (idx >= 0) part.substring(idx + 1) else ""
            val key = decodeComponent(rawKey)
            val value = decodeComponent(rawValue)
            params[key] = value
        }
        val code = params["code"]?.takeIf { it.isNotBlank() } ?: return null
        val state = params["state"]?.takeIf { it.isNotBlank() } ?: return null
        return AuthCallback(code = code, state = state)
    }

    private fun decodeComponent(value: String): String = try {
        URLDecoder.decode(value, Charsets.UTF_8.name())
    } catch (_: Exception) {
        value
    }
}
