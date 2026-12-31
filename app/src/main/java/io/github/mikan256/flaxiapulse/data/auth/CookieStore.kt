package io.github.mikan256.flaxiapulse.data.auth

import android.content.Context
import android.content.SharedPreferences
import io.github.mikan256.flaxiapulse.data.api.FlaxiaJson
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.encodeToString
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl

@Serializable
private data class StoredCookie(
    val name: String,
    val value: String,
    val domain: String,
    val path: String = "/",
    val expiresAt: Long,
    val secure: Boolean = false,
    val httpOnly: Boolean = false,
    val hostOnly: Boolean = true,
)

/**
 * OkHttp CookieJar backed by app-private SharedPreferences.
 * Cookies never leave the app private storage and are never logged.
 */
class CookieStore(context: Context) : CookieJar {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val lock = Any()
    private val cookies: MutableList<StoredCookie> = load()

    private fun load(): MutableList<StoredCookie> {
        val raw = prefs.getString(KEY_COOKIES, null) ?: return mutableListOf()
        return runCatching {
            FlaxiaJson.decodeFromString(ListSerializer(StoredCookie.serializer()), raw).toMutableList()
        }.getOrDefault(mutableListOf())
    }

    private fun persist() {
        prefs.edit()
            .putString(KEY_COOKIES, FlaxiaJson.encodeToString(ListSerializer(StoredCookie.serializer()), cookies.toList()))
            .apply()
    }

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (cookies.isEmpty()) return
        val requestHost = url.host
        if (requestHost.isBlank() || !isAllowedCookieHost(requestHost)) return
        synchronized(lock) {
            val now = System.currentTimeMillis()
            val current = this.cookies
            current.removeAll { it.expiresAt <= now }
            for (cookie in cookies) {
                val rawDomain = cookie.domain.ifBlank { url.host }
                val domain = rawDomain.removePrefix(".").lowercase()
                if (domain.isBlank()) continue
                val path = cookie.path.ifBlank { "/" }
                current.removeAll {
                    it.name == cookie.name &&
                        it.domain == domain &&
                        it.path == path
                }
                if (cookie.expiresAt > now) {
                    current.add(
                        StoredCookie(
                            name = cookie.name,
                            value = cookie.value,
                            domain = domain,
                            path = path,
                            expiresAt = cookie.expiresAt,
                            secure = cookie.secure,
                            httpOnly = cookie.httpOnly,
                            hostOnly = cookie.hostOnly,
                        ),
                    )
                }
            }
            persist()
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val now = System.currentTimeMillis()
        val host = url.host.lowercase()
        val path = url.encodedPath.ifBlank { "/" }
        val isHttps = url.isHttps
        synchronized(lock) {
            val matching = cookies.filter { cookie ->
                cookie.expiresAt > now &&
                    (!cookie.secure || isHttps) &&
                    domainMatches(host, cookie.domain, cookie.hostOnly) &&
                    pathMatches(path, cookie.path)
            }
            return matching.mapNotNull { it.toCookie() }
        }
    }

    fun clear() {
        synchronized(lock) {
            cookies.clear()
            prefs.edit().remove(KEY_COOKIES).apply()
        }
    }

    fun hasSession(): Boolean {
        val now = System.currentTimeMillis()
        synchronized(lock) {
            return cookies.any { cookie ->
                cookie.name == "session" &&
                    cookie.value.isNotBlank() &&
                    cookie.expiresAt > now &&
                    domainMatches(SESSION_HOST, cookie.domain, cookie.hostOnly)
            }
        }
    }

    /**
     * Returns the current session cookie value for flaxia.app, if any.
     * Intended only for syncing authenticated web views; never log the value.
     */
    fun sessionCookieValue(): String? {
        val now = System.currentTimeMillis()
        synchronized(lock) {
            return cookies.firstOrNull { cookie ->
                cookie.name == "session" &&
                    cookie.value.isNotBlank() &&
                    cookie.expiresAt > now &&
                    domainMatches(SESSION_HOST, cookie.domain, cookie.hostOnly)
            }?.value
        }
    }

    private fun domainMatches(host: String, domain: String, hostOnly: Boolean): Boolean {
        if (host == domain) return true
        if (hostOnly) return false
        return host.endsWith(".$domain")
    }

    private fun pathMatches(requestPath: String, cookiePath: String): Boolean {
        if (cookiePath == "/") return true
        if (requestPath == cookiePath) return true
        if (requestPath.startsWith(cookiePath)) {
            return cookiePath.endsWith("/") || requestPath.getOrNull(cookiePath.length) == '/'
        }
        return false
    }

    private fun StoredCookie.toCookie(): Cookie? = runCatching {
        val builder = Cookie.Builder()
            .name(name)
            .value(value)
            .path(path)
            .expiresAt(expiresAt)
        if (hostOnly) {
            builder.hostOnlyDomain(domain)
        } else {
            builder.domain(domain)
        }
        if (secure) builder.secure()
        if (httpOnly) builder.httpOnly()
        builder.build()
    }.getOrNull()

    companion object {
        private const val PREFS_NAME = "flaxia_cookies"
        private const val KEY_COOKIES = "cookies"
        private const val SESSION_HOST = "flaxia.app"
        private const val ALLOWED_COOKIE_HOST_SUFFIX = ".flaxia.app"

        internal fun isAllowedCookieHost(host: String): Boolean {
            val lower = host.lowercase()
            return lower == SESSION_HOST || lower.endsWith(ALLOWED_COOKIE_HOST_SUFFIX)
        }
    }
}
