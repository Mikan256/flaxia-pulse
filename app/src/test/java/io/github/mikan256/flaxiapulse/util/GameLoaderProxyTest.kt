package io.github.mikan256.flaxiapulse.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameLoaderProxyTest {
    @Test
    fun allowsLoaderAndSdkPathsOnFlaxiaHostWithGet() {
        val allowed = listOf(
            "/game-loader/player",
            "/game-loader/prototype.js",
            "/game-loader/generated/unzip-worker.js",
            "/game-loader/player?post=abc123&runtime=2",
            "/sdk/game.js",
            "/sdk/multiplayer.js",
        )
        allowed.forEach { path ->
            assertTrue("expected proxy target: $path", isGameLoaderProxyTarget("GET", "flaxia.app", path))
            assertTrue(
                "expected proxy request: $path",
                isGameLoaderProxyRequest("GET", "https", "flaxia.app", -1, path),
            )
            assertTrue(
                "expected proxy request on 443: $path",
                isGameLoaderProxyRequest("GET", "https", "flaxia.app", 443, path),
            )
        }
    }

    @Test
    fun rejectsNonGetLowercaseGetOtherHostsAndUnsupportedPaths() {
        val rejected = listOf(
            Triple("POST", "flaxia.app", "/game-loader/player"),
            Triple("HEAD", "flaxia.app", "/sdk/game.js"),
            Triple("get", "flaxia.app", "/game-loader/player"),
            Triple("GET", "sandbox.flaxia.app", "/game-loader/player"),
            Triple("GET", "www.flaxia.app", "/game-loader/player"),
            Triple("GET", "evil.flaxia.app", "/game-loader/player"),
            Triple("GET", "flaxia.app", "/api/wvfs-zip/abc"),
            Triple("GET", "flaxia.app", "/api/posts"),
            Triple("GET", "flaxia.app", "/sdk/other.js"),
            Triple("GET", "flaxia.app", "/game-loader"),
            Triple("GET", "flaxia.app", "/game-loader/"),
            Triple("GET", "flaxia.app", "/game-loader//prototype.js"),
        )
        rejected.forEach { (method, host, path) ->
            assertFalse("unexpected proxy target: $method $host $path", isGameLoaderProxyTarget(method, host, path))
        }
    }

    @Test
    fun rejectsNonHttpsNonDefaultPortsAndMissingOrLowercaseMethod() {
        assertFalse(isGameLoaderProxyRequest(null, "https", "flaxia.app", -1, "/game-loader/player"))
        assertFalse(isGameLoaderProxyRequest("", "https", "flaxia.app", -1, "/game-loader/player"))
        assertFalse(isGameLoaderProxyRequest("get", "https", "flaxia.app", -1, "/game-loader/player"))
        assertFalse(isGameLoaderProxyRequest("GET", "http", "flaxia.app", -1, "/game-loader/player"))
        assertFalse(isGameLoaderProxyRequest("GET", "ftp", "flaxia.app", -1, "/game-loader/player"))
        assertFalse(isGameLoaderProxyRequest("GET", null, "flaxia.app", -1, "/game-loader/player"))
        assertFalse(isGameLoaderProxyRequest("GET", "https", "flaxia.app", 80, "/game-loader/player"))
        assertFalse(isGameLoaderProxyRequest("GET", "https", "flaxia.app", 8443, "/game-loader/player"))
        assertFalse(isGameLoaderProxyRequest("GET", "https", null, -1, "/game-loader/player"))
        assertFalse(isGameLoaderProxyRequest("GET", "https", "flaxia.app", -1, null))
        assertTrue(isGameLoaderProxyRequest("GET", "https", "flaxia.app", -1, "/game-loader/player"))
        assertTrue(isGameLoaderProxyRequest("GET", "https", "flaxia.app", 443, "/game-loader/player"))
    }

    @Test
    fun rejectsTraversalEncodedTraversalBackslashAndControlChars() {
        val rejected = listOf(
            "/game-loader/../api/x",
            "/game-loader/%2e%2e/api",
            "/game-loader/%2E%2E/api",
            "/game-loader/%252e%252e/api",
            "/game-loader/..%2fapi",
            "/game-loader/..%5capi",
            "/game-loader/./prototype.js",
            "/game-loader/..\\api",
            "/game-loader/bad\u0000.js",
            "/game-loader/bad%00.js",
            "/game-loader/prototype.js#frag",
            "/game-loader/prototype.js?x=a b",
            "/game-loader/..;/x",
            "/game-loader/..%3b/x",
            "/game-loader/prototype.js;v=1",
            "/game-loader/player%3Fpost=1",
            "/game-loader/player%23frag",
            "/game-loader/%2525252e%2525252e/api",
            "/game-loader/%252525252e%252525252e/api",
            "/game-loader/%2e%2e%2fapi",
            "/game-loader/%2e%2e%5capi",
            "game-loader/player",
        )
        rejected.forEach { path ->
            assertFalse("expected rejection: $path", isGameLoaderProxyTarget("GET", "flaxia.app", path))
            assertNull("expected rejected upstream url: $path", upstreamGameLoaderUrl(path))
        }
    }

    @Test
    fun mapsUpstreamUrlAndPreservesQuery() {
        assertEquals(
            "https://sandbox.flaxia.app/game-loader/player?post=abc&runtime=2",
            upstreamGameLoaderUrl("/game-loader/player?post=abc&runtime=2"),
        )
        assertEquals(
            "https://sandbox.flaxia.app/sdk/game.js",
            upstreamGameLoaderUrl("/sdk/game.js"),
        )
        assertNull(upstreamGameLoaderUrl("/api/wvfs-zip/abc"))
        assertNull(upstreamGameLoaderUrl("/sdk/other.js"))
        assertNull(upstreamGameLoaderUrl("/game-loader/../api/x"))
        assertNull(upstreamGameLoaderUrl("/game-loader/%2e%2e/api"))
        assertNull(upstreamGameLoaderUrl("/game-loader/..\\api"))
        assertNull(upstreamGameLoaderUrl("https://sandbox.flaxia.app/sdk/game.js"))
        assertEquals(
            "https://sandbox.flaxia.app/game-loader/player?post=abc&q=%E3%81%BF%E3%81%8B%E3%82%93",
            upstreamGameLoaderUrl("/game-loader/player?post=abc&q=%E3%81%BF%E3%81%8B%E3%82%93"),
        )
    }

    @Test
    fun gameShellHtmlGetsRuntimeCspWhileTopLevelLoaderKeepsStrictCsp() {
        assertTrue(isGameShellHtml("/game-loader/game-shell.html"))
        assertTrue(isGameShellHtml("/game-loader/game-shell.html?x=1"))
        assertTrue(isGameShellHtml("/game-loader/GAME-SHELL.HTML"))
        assertTrue(isGameShellHtml("/game-loader/Game-Shell.Html?post=1"))
        assertFalse(isGameShellHtml("/game-loader/player"))
        assertFalse(isGameShellHtml("/game-loader/player?post=1"))
        assertTrue(isGameLoaderHtml("/game-loader/game-shell.html"))
        assertTrue(isGameLoaderHtml("/game-loader/GAME-SHELL.HTML"))

        val shellHeaders = gameLoaderProxyResponseHeaders("/game-loader/game-shell.html")
        assertEquals("text/html; charset=utf-8", shellHeaders["Content-Type"])
        val shellCsp = shellHeaders["Content-Security-Policy"]!!
        assertTrue(shellCsp.startsWith("sandbox allow-scripts allow-pointer-lock;"))
        assertTrue(shellCsp.contains("script-src 'self' blob: 'unsafe-inline' 'unsafe-eval'"))
        assertTrue(shellCsp.contains("style-src blob: 'unsafe-inline'"))
        assertTrue(shellCsp.contains("frame-src 'none'"))
        assertTrue(shellCsp.contains("frame-ancestors 'self' https://flaxia.app"))
        assertEquals("*", shellHeaders["Access-Control-Allow-Origin"])
        assertEquals("cross-origin", shellHeaders["Cross-Origin-Resource-Policy"])

        val loaderHeaders = gameLoaderProxyResponseHeaders("/game-loader/player?post=1")
        assertEquals(GAME_LOADER_CONTENT_SECURITY_POLICY, loaderHeaders["Content-Security-Policy"])
        assertFalse(loaderHeaders["Content-Security-Policy"]!!.contains("unsafe-inline"))
        assertFalse(loaderHeaders["Content-Security-Policy"]!!.contains("unsafe-eval"))
        assertEquals(
            GAME_SHELL_CONTENT_SECURITY_POLICY,
            gameLoaderProxyResponseHeaders("/game-loader/GAME-SHELL.HTML?post=1")["Content-Security-Policy"],
        )
    }

    @Test
    fun detectsLoaderHtmlDocuments() {
        assertTrue(isGameLoaderHtml("/game-loader/player"))
        assertTrue(isGameLoaderHtml("/game-loader/player?post=123"))
        assertTrue(isGameLoaderHtml("/game-loader/index.html"))
        assertTrue(isGameLoaderHtml("/game-loader/frame.HTM"))
        assertFalse(isGameLoaderHtml("/game-loader/prototype.js"))
        assertFalse(isGameLoaderHtml("/sdk/game.js"))
    }

    @Test
    fun mapsContentTypesForSafeAssets() {
        assertEquals("text/html; charset=utf-8", gameLoaderContentType("/game-loader/player"))
        assertEquals("application/javascript; charset=utf-8", gameLoaderContentType("/game-loader/prototype.js?post=1"))
        assertEquals("application/javascript; charset=utf-8", gameLoaderContentType("/sdk/multiplayer.js"))
        assertEquals("application/javascript; charset=utf-8", gameLoaderContentType("/game-loader/mod.mjs"))
        assertEquals("text/css; charset=utf-8", gameLoaderContentType("/game-loader/prototype.css"))
        assertEquals("application/json", gameLoaderContentType("/game-loader/data.json"))
        assertEquals("image/svg+xml", gameLoaderContentType("/game-loader/icon.svg"))
        assertEquals("application/wasm", gameLoaderContentType("/game-loader/core.wasm"))
        assertEquals("image/png", gameLoaderContentType("/game-loader/icon.png"))
        assertEquals("application/octet-stream", gameLoaderContentType("/game-loader/unknown.bin"))
        assertEquals("application/octet-stream", gameLoaderContentType("/game-loader/noextension"))
    }

    @Test
    fun addsCspOnlyForLoaderHtmlAndStripsUpstreamRestrictedHeaders() {
        val htmlHeaders = gameLoaderProxyResponseHeaders("/game-loader/player?post=1")
        assertEquals("text/html; charset=utf-8", htmlHeaders["Content-Type"])
        assertEquals(
            "default-src 'none'; script-src 'self'; style-src 'self'; worker-src 'self'; " +
                "connect-src 'self'; frame-src 'self' https://sandbox.flaxia.app; " +
                "base-uri 'none'; form-action 'none'",
            htmlHeaders["Content-Security-Policy"],
        )
        assertTrue(htmlHeaders["Content-Security-Policy"]!!.contains("frame-src 'self' https://sandbox.flaxia.app"))
        assertEquals("no-cache", htmlHeaders["Cache-Control"])

        val jsHeaders = gameLoaderProxyResponseHeaders("/game-loader/prototype.js")
        assertEquals("application/javascript; charset=utf-8", jsHeaders["Content-Type"])
        assertFalse(jsHeaders.containsKey("Content-Security-Policy"))
        assertEquals("*", jsHeaders["Access-Control-Allow-Origin"])
        assertEquals("cross-origin", jsHeaders["Cross-Origin-Resource-Policy"])
        assertEquals("*", htmlHeaders["Access-Control-Allow-Origin"])
        assertEquals("cross-origin", htmlHeaders["Cross-Origin-Resource-Policy"])
        assertFalse(htmlHeaders.containsKey("Set-Cookie"))
    }

    @Test
    fun enforcesPerEntryBodyLimitAndPositiveCacheBudgets() {
        assertTrue(GAME_LOADER_MAX_RESPONSE_BYTES > 0)
        assertTrue(GAME_LOADER_CACHE_MAX_ENTRIES > 0)
        assertTrue(GAME_LOADER_CACHE_MAX_TOTAL_BYTES >= GAME_LOADER_MAX_RESPONSE_BYTES)
        assertTrue(isGameLoaderContentLengthAllowed(-1L))
        assertTrue(isGameLoaderContentLengthAllowed(0L))
        assertTrue(isGameLoaderContentLengthAllowed(GAME_LOADER_MAX_RESPONSE_BYTES.toLong()))
        assertFalse(isGameLoaderContentLengthAllowed(GAME_LOADER_MAX_RESPONSE_BYTES.toLong() + 1L))
        assertFalse(isGameLoaderContentLengthAllowed(GAME_LOADER_MAX_RESPONSE_BYTES.toLong() + 1L, GAME_LOADER_MAX_RESPONSE_BYTES))
    }

    @Test
    fun allowsLoaderPlayerWithCacheBustingVersionQuery() {
        val path = "/game-loader/player?post=abc123&v=2.0.1"
        assertTrue(isGameLoaderProxyTarget("GET", "flaxia.app", path))
        assertTrue(isGameLoaderProxyRequest("GET", "https", "flaxia.app", 443, path))
        assertEquals(
            "https://sandbox.flaxia.app/game-loader/player?post=abc123&v=2.0.1",
            upstreamGameLoaderUrl(path),
        )
    }

    @Test
    fun returnsCacheTtlsAndStaleFallbackPolicy() {
        assertEquals(300_000L, GAME_LOADER_HTML_CACHE_TTL_MS)
        assertEquals(1_800_000L, GAME_LOADER_STATIC_CACHE_TTL_MS)
        assertEquals(300_000L, gameLoaderCacheTtlMs("/game-loader/player"))
        assertEquals(300_000L, gameLoaderCacheTtlMs("/game-loader/player?post=1"))
        assertEquals(1_800_000L, gameLoaderCacheTtlMs("/game-loader/prototype.js"))
        assertEquals(1_800_000L, gameLoaderCacheTtlMs("/sdk/game.js"))
        assertFalse(gameLoaderAllowsStaleFallback("/game-loader/player"))
        assertTrue(gameLoaderAllowsStaleFallback("/game-loader/prototype.js"))
        assertTrue(gameLoaderAllowsStaleFallback("/sdk/multiplayer.js"))
    }
}
