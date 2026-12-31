package io.github.mikan256.flaxiapulse.util

import java.net.URLDecoder
import java.nio.charset.StandardCharsets

const val SANDBOX_GAME_LOADER_ORIGIN = "https://sandbox.flaxia.app"
const val GAME_LOADER_CONTENT_SECURITY_POLICY =
    "default-src 'none'; script-src 'self'; style-src 'self'; worker-src 'self'; " +
        "connect-src 'self'; frame-src 'self' https://sandbox.flaxia.app; " +
        "base-uri 'none'; form-action 'none'"
// game-shell.html runs inside an opaque-origin sandboxed iframe and receives the extracted game
// document via document.write(). It needs the same CSP semantics as the upstream sandbox copy
// (sandboxed execution, inline/eval scripts, blob: assets) instead of the strict loader CSP.
const val GAME_SHELL_CONTENT_SECURITY_POLICY =
    "sandbox allow-scripts allow-pointer-lock; default-src 'none'; " +
        "script-src 'self' blob: 'unsafe-inline' 'unsafe-eval'; " +
        "style-src blob: 'unsafe-inline'; img-src blob: data:; media-src blob: data:; " +
        "font-src blob: data:; connect-src blob: data:; worker-src blob:; frame-src 'none'; " +
        "base-uri 'none'; form-action 'none'; frame-ancestors 'self' https://flaxia.app"
const val GAME_LOADER_HTML_CACHE_TTL_MS = 300_000L
const val GAME_LOADER_STATIC_CACHE_TTL_MS = 1_800_000L
const val GAME_LOADER_MAX_RESPONSE_BYTES = 16 * 1024 * 1024
const val GAME_LOADER_CACHE_MAX_ENTRIES = 64
const val GAME_LOADER_CACHE_MAX_TOTAL_BYTES = 64 * 1024 * 1024

private const val PROXY_HOST = "flaxia.app"
private const val PROXY_SCHEME = "https"
private const val LOADER_PREFIX = "/game-loader/"
private const val LOADER_PLAYER_PATH = "/game-loader/player"
private const val GAME_SHELL_HTML_PATH = "/game-loader/game-shell.html"
private const val DEFAULT_CONTENT_TYPE = "application/octet-stream"
private val PERCENT_ESCAPE_REGEX = Regex("%[0-9A-Fa-f]{2}")
private val FORBIDDEN_DECODED_SEGMENT_CHARS = charArrayOf('/', '\\', '?', '#', ';')

fun isGameLoaderContentLengthAllowed(
    contentLength: Long,
    maxBytes: Int = GAME_LOADER_MAX_RESPONSE_BYTES,
): Boolean = contentLength < 0 || contentLength <= maxBytes.toLong()

/**
 * Returns true only for literal GET requests to `https://flaxia.app` (default port) for loader
 * assets under `/game-loader/` or the two sandbox SDK scripts (`/sdk/game.js`,
 * `/sdk/multiplayer.js`). Requests to `sandbox.flaxia.app` are current-origin sandbox assets and
 * are not proxied.
 */
fun isGameLoaderProxyRequest(
    method: String?,
    scheme: String?,
    host: String?,
    port: Int,
    pathAndQuery: String?,
): Boolean {
    if (method != "GET") return false
    if (scheme == null || !scheme.equals(PROXY_SCHEME, ignoreCase = true)) return false
    if (port != -1 && port != 443) return false
    if (host == null || !host.equals(PROXY_HOST, ignoreCase = true)) return false
    if (pathAndQuery == null) return false
    return isGameLoaderProxyPath(pathAndQuery)
}

fun isGameLoaderProxyTarget(method: String, host: String, path: String): Boolean =
    isGameLoaderProxyRequest(method, PROXY_SCHEME, host, -1, path)

fun isGameLoaderProxyPath(pathAndQuery: String): Boolean {
    val normalized = normalizeProxyPathAndQuery(pathAndQuery) ?: return false
    val path = normalized.substringBefore('?')
    if (path == "/sdk/game.js" || path == "/sdk/multiplayer.js") return true
    return path.startsWith(LOADER_PREFIX) && path.length > LOADER_PREFIX.length
}

fun upstreamGameLoaderUrl(pathAndQuery: String): String? {
    if (!isGameLoaderProxyPath(pathAndQuery)) return null
    return SANDBOX_GAME_LOADER_ORIGIN + pathAndQuery
}

fun isGameLoaderHtml(pathAndQuery: String): Boolean {
    val path = pathAndQuery.substringBefore('?').lowercase()
    return path == LOADER_PLAYER_PATH || path.endsWith(".html") || path.endsWith(".htm")
}

fun isGameShellHtml(pathAndQuery: String): Boolean =
    pathAndQuery.substringBefore('?').lowercase() == GAME_SHELL_HTML_PATH

fun gameLoaderContentType(pathAndQuery: String): String {
    if (isGameLoaderHtml(pathAndQuery)) return "text/html; charset=utf-8"
    val path = pathAndQuery.substringBefore('?')
    val name = path.substringAfterLast('/')
    val dot = name.lastIndexOf('.')
    val extension = if (dot > 0 && dot < name.length - 1) name.substring(dot + 1).lowercase() else ""
    return when (extension) {
        "js", "mjs" -> "application/javascript; charset=utf-8"
        "css" -> "text/css; charset=utf-8"
        "json" -> "application/json"
        "svg" -> "image/svg+xml"
        "wasm" -> "application/wasm"
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "gif" -> "image/gif"
        "webp" -> "image/webp"
        "ico" -> "image/x-icon"
        "txt" -> "text/plain; charset=utf-8"
        else -> DEFAULT_CONTENT_TYPE
    }
}

fun gameLoaderProxyResponseHeaders(pathAndQuery: String): Map<String, String> {
    val headers = linkedMapOf(
        "Content-Type" to gameLoaderContentType(pathAndQuery),
        "Cache-Control" to "no-cache",
        "X-Content-Type-Options" to "nosniff",
        // Mirrors the upstream sandbox loader responses: game-shell.html is loaded from an
        // opaque-origin sandboxed iframe, so its module scripts and assets need CORS.
        "Access-Control-Allow-Origin" to "*",
        "Cross-Origin-Resource-Policy" to "cross-origin",
    )
    when {
        isGameShellHtml(pathAndQuery) ->
            headers["Content-Security-Policy"] = GAME_SHELL_CONTENT_SECURITY_POLICY
        isGameLoaderHtml(pathAndQuery) ->
            headers["Content-Security-Policy"] = GAME_LOADER_CONTENT_SECURITY_POLICY
    }
    return headers
}

fun gameLoaderCacheTtlMs(pathAndQuery: String): Long =
    if (isGameLoaderHtml(pathAndQuery)) GAME_LOADER_HTML_CACHE_TTL_MS else GAME_LOADER_STATIC_CACHE_TTL_MS

fun gameLoaderAllowsStaleFallback(pathAndQuery: String): Boolean = !isGameLoaderHtml(pathAndQuery)

private fun normalizeProxyPathAndQuery(raw: String): String? {
    if (raw.isEmpty() || raw[0] != '/') return null
    if (raw.any { it <= ' ' || it == '\u007f' || it == '\\' || it == '#' || it == ';' }) return null
    val queryIndex = raw.indexOf('?')
    val path = if (queryIndex >= 0) raw.substring(0, queryIndex) else raw
    val query = if (queryIndex >= 0) raw.substring(queryIndex) else ""
    if (path.contains("//")) return null
    for (segment in path.substring(1).split('/')) {
        if (segment.isEmpty()) return null
        val decoded = decodePathSegment(segment) ?: return null
        if (decoded == "." || decoded == "..") return null
        if (decoded.any { it <= ' ' || it == '\u007f' }) return null
        if (decoded.any { it in FORBIDDEN_DECODED_SEGMENT_CHARS }) return null
    }
    return path + query
}

private fun decodePathSegment(segment: String): String? {
    var current = segment.replace("+", "%2B")
    repeat(5) {
        val decoded = try {
            URLDecoder.decode(current, StandardCharsets.UTF_8.name())
        } catch (_: IllegalArgumentException) {
            return null
        }
        if (decoded == current) {
            return if (PERCENT_ESCAPE_REGEX.containsMatchIn(current)) null else current
        }
        current = decoded
    }
    return if (PERCENT_ESCAPE_REGEX.containsMatchIn(current)) null else current
}
