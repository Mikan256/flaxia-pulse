package io.github.mikan256.flaxiapulse.crowd

import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Base64
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.contentOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CrowdMinimalBootstrapTest {
    @Test
    fun pinnedConstantsMatchUpstream0117() {
        assertEquals("https://flaxia.app/?crowd_bg=minimal", CROWD_MINIMAL_TARGET_URL)
        assertEquals("https://flaxia.app/", CROWD_FALLBACK_URL)
        assertEquals("0.11.7", CROWD_NODE_VERSION)
        assertEquals("/crowd/v0.11.7-0/index.js", CROWD_NODE_ENTRY)
        assertEquals("https://crowd.flaxia.app", CROWD_ORCHESTRATOR_URL)
        assertEquals("flaxia", CROWD_SITE_ID)
        assertEquals(
            listOf(
                "ai-inference",
                "vector-embed",
                "nudenet",
                "cc-extract",
                "embed-gemma",
                "theia-inference",
            ),
            CROWD_SITE_CAPABILITIES,
        )
    }

    @Test
    fun pinnedTheiaAdapterPinsMatchUpstream0117() {
        val expectedSha = mapOf(
            "e0" to "1e39d820cd7a31632792eb39e299ed086d76a1d7d3c82d9b68376ddb65d310ba",
            "e1" to "14e0b274b796d2b8d3174bb40cd892992baa24dd55c69707e0024096828c90f3",
            "e2" to "33415d6880f8fa92db515bd7c899137f2786e237eabaca5436804e0b7562d776",
            "e3" to "fd1b849f70ac965434c3651146e4455e353255ec7beec0757ec073bfb7c89cf7",
            "e4" to "c494940c63877cbe4c794c29d7ef578b234ca9af14f7ed66f010db4308c32abc",
            "e5" to "b8fab9c20cef91c9555f4f2625d36708e4bfd3b5e9a2dbdb194d1f52d91e9e92",
            "e6" to "4d36a4ba3d5866fd70c5ce15300ad7eaa4e0b223e855bb318d105db360a1f323",
            "e7" to "671d26fdec21d120ffe01907752474a93b10dac97c9a1cb96ff9ac71c959906c",
        )
        assertEquals(expectedSha.keys.toList(), CROWD_THEIA_ADAPTER_PINS.keys.toList())
        val revision = "0573fcc9a8a6820201184983cb65aeee530e0440"
        for ((id, expected) in expectedSha) {
            val pin = CROWD_THEIA_ADAPTER_PINS.getValue(id)
            assertEquals(
                "https://huggingface.co/RemydreScarlet/theia-lora-adapters/resolve/$revision/theia-$id-zero-f32.gguf",
                pin.url,
            )
            assertEquals(expected, pin.sha256)
            assertEquals(80_767_200L, pin.maxBytes)
            assertEquals(revision, pin.revision)
        }
    }

    @Test
    fun minimalRequestPredicateAcceptsOnlyExactTarget() {
        assertTrue(
            isCrowdMinimalBootstrapRequest(
                method = "GET",
                scheme = "https",
                host = "flaxia.app",
                port = -1,
                path = "/",
                query = "crowd_bg=minimal",
            ),
        )
        assertTrue(
            isCrowdMinimalBootstrapRequest(
                method = "GET",
                scheme = "HTTPS",
                host = "FLAXIA.APP",
                port = 443,
                path = "/",
                query = "crowd_bg=minimal",
            ),
        )

        // Method must be literal uppercase GET.
        assertFalse(isCrowdMinimalBootstrapRequest("get", "https", "flaxia.app", -1, "/", "crowd_bg=minimal"))
        assertFalse(isCrowdMinimalBootstrapRequest("GET ", "https", "flaxia.app", -1, "/", "crowd_bg=minimal"))
        assertFalse(isCrowdMinimalBootstrapRequest("post", "https", "flaxia.app", -1, "/", "crowd_bg=minimal"))
        assertFalse(isCrowdMinimalBootstrapRequest(null, "https", "flaxia.app", -1, "/", "crowd_bg=minimal"))
        assertFalse(isCrowdMinimalBootstrapRequest("", "https", "flaxia.app", -1, "/", "crowd_bg=minimal"))

        // Scheme, host, and port are fail-closed.
        assertFalse(isCrowdMinimalBootstrapRequest("GET", "http", "flaxia.app", -1, "/", "crowd_bg=minimal"))
        assertFalse(isCrowdMinimalBootstrapRequest("GET", null, "flaxia.app", -1, "/", "crowd_bg=minimal"))
        assertFalse(isCrowdMinimalBootstrapRequest("GET", "", "flaxia.app", -1, "/", "crowd_bg=minimal"))
        assertFalse(isCrowdMinimalBootstrapRequest("GET", "https", "www.flaxia.app", -1, "/", "crowd_bg=minimal"))
        assertFalse(isCrowdMinimalBootstrapRequest("GET", "https", "flaxia.app.evil.example", -1, "/", "crowd_bg=minimal"))
        assertFalse(isCrowdMinimalBootstrapRequest("GET", "https", "evilflaxia.app", -1, "/", "crowd_bg=minimal"))
        assertFalse(isCrowdMinimalBootstrapRequest("GET", "https", null, -1, "/", "crowd_bg=minimal"))
        assertFalse(isCrowdMinimalBootstrapRequest("GET", "https", "", -1, "/", "crowd_bg=minimal"))
        assertFalse(isCrowdMinimalBootstrapRequest("GET", "https", "flaxia.app", 80, "/", "crowd_bg=minimal"))
        assertFalse(isCrowdMinimalBootstrapRequest("GET", "https", "flaxia.app", 8443, "/", "crowd_bg=minimal"))
        assertFalse(isCrowdMinimalBootstrapRequest("GET", "https", "flaxia.app", 0, "/", "crowd_bg=minimal"))

        // Path must be exactly "/".
        assertFalse(isCrowdMinimalBootstrapRequest("GET", "https", "flaxia.app", -1, null, "crowd_bg=minimal"))
        assertFalse(isCrowdMinimalBootstrapRequest("GET", "https", "flaxia.app", -1, "", "crowd_bg=minimal"))
        assertFalse(isCrowdMinimalBootstrapRequest("GET", "https", "flaxia.app", -1, "/home", "crowd_bg=minimal"))
        assertFalse(isCrowdMinimalBootstrapRequest("GET", "https", "flaxia.app", -1, "//", "crowd_bg=minimal"))
        assertFalse(isCrowdMinimalBootstrapRequest("GET", "https", "flaxia.app", -1, "/../", "crowd_bg=minimal"))
        assertFalse(isCrowdMinimalBootstrapRequest("GET", "https", "flaxia.app", -1, "/%2e%2e/", "crowd_bg=minimal"))
        assertFalse(isCrowdMinimalBootstrapRequest("GET", "https", "flaxia.app", -1, "/?crowd_bg=minimal", "crowd_bg=minimal"))

        // Query must be exactly "crowd_bg=minimal" with no extras or fragments.
        assertFalse(isCrowdMinimalBootstrapRequest("GET", "https", "flaxia.app", -1, "/", null))
        assertFalse(isCrowdMinimalBootstrapRequest("GET", "https", "flaxia.app", -1, "/", ""))
        assertFalse(isCrowdMinimalBootstrapRequest("GET", "https", "flaxia.app", -1, "/", "crowd_bg=minimal&x=1"))
        assertFalse(isCrowdMinimalBootstrapRequest("GET", "https", "flaxia.app", -1, "/", "crowd_bg=minimal&"))
        assertFalse(isCrowdMinimalBootstrapRequest("GET", "https", "flaxia.app", -1, "/", "crowd_bg=minimal#frag"))
        assertFalse(isCrowdMinimalBootstrapRequest("GET", "https", "flaxia.app", -1, "/", "crowd_bg=minimal#"))
        assertFalse(isCrowdMinimalBootstrapRequest("GET", "https", "flaxia.app", -1, "/", "crowd_bg=MINIMAL"))
        assertFalse(isCrowdMinimalBootstrapRequest("GET", "https", "flaxia.app", -1, "/", "?crowd_bg=minimal"))
        assertFalse(isCrowdMinimalBootstrapRequest("GET", "https", "flaxia.app", -1, "/", "crowd_bg=minimal%20"))
    }

    @Test
    fun backgroundResourceBlockingSkipsNonessentialAssetsOnly() {
        val blocked = listOf(
            "png", "jpg", "jpeg", "webp", "gif", "svg", "ico", "bmp", "avif",
            "woff", "woff2", "ttf", "otf", "eot",
            "mp4", "webm", "mov", "m4v", "mp3", "wav", "ogg", "m4a", "aac", "flac",
        )
        for (extension in blocked) {
            assertTrue("expected .$extension to be blocked", shouldBlockCrowdBackgroundResource("/assets/file.$extension"))
            assertTrue("expected uppercase .$extension to be blocked", shouldBlockCrowdBackgroundResource("/assets/file.${extension.uppercase()}"))
            assertTrue("expected query to be ignored for .$extension", shouldBlockCrowdBackgroundResource("/assets/file.$extension?v=1&x=.js"))
        }

        assertTrue(shouldBlockCrowdBackgroundResource("/img/photo.PNG?size=large"))
        assertTrue(shouldBlockCrowdBackgroundResource("/assets/banner.webp#fragment"))

        assertFalse(shouldBlockCrowdBackgroundResource(null))
        assertFalse(shouldBlockCrowdBackgroundResource(""))
        assertFalse(shouldBlockCrowdBackgroundResource("   "))
        assertFalse(shouldBlockCrowdBackgroundResource("/"))
        assertFalse(shouldBlockCrowdBackgroundResource("/assets/"))
        assertFalse(shouldBlockCrowdBackgroundResource("/assets/noext"))
        assertFalse(shouldBlockCrowdBackgroundResource("/assets/trailing."))
        assertFalse(shouldBlockCrowdBackgroundResource("/assets/app.js"))
        assertFalse(shouldBlockCrowdBackgroundResource("/assets/module.mjs"))
        assertFalse(shouldBlockCrowdBackgroundResource("/assets/app.js?v=image.png"))
        assertFalse(shouldBlockCrowdBackgroundResource("/assets/wasm.wasm"))
        assertFalse(shouldBlockCrowdBackgroundResource("/assets/style.css"))
        assertFalse(shouldBlockCrowdBackgroundResource("/assets/data.json"))
        assertFalse(shouldBlockCrowdBackgroundResource("/index.html"))
        assertFalse(shouldBlockCrowdBackgroundResource("/crowd/v0.11.7-0/index.js"))
        assertFalse(shouldBlockCrowdBackgroundResource("/crowd/v0.11.7-0/assets/icon.png"))
        assertFalse(shouldBlockCrowdBackgroundResource("/api/images/avatar.png"))
        assertFalse(shouldBlockCrowdBackgroundResource("/CROWD/v0.11.7-0/assets/icon.png"))
        assertFalse(shouldBlockCrowdBackgroundResource("/API/files/clip.mp4"))
    }

    @Test
    fun htmlContainsMinimalModuleBootstrapAndPinnedConfig() {
        val html = buildCrowdMinimalBootstrapHtml()
        assertTrue(html.startsWith("<!doctype html>\n"))
        assertTrue(html.contains("<meta charset=\"utf-8\">"))
        assertTrue(html.contains("<title>Flaxia Crowd</title>"))
        assertEquals(1, html.split("<script").size - 1)
        assertEquals(1, html.split("</script>").size - 1)
        assertTrue(html.contains("<script type=\"module\">"))

        val script = extractScript(html)
        assertTrue(script.contains("const nodeEntry = \"/crowd/v0.11.7-0/index.js\";"))
        assertTrue(script.contains("await import(nodeEntry)"))
        assertFalse(script.contains("nodeEntry === \"http"))

        val consentIndex = script.indexOf("await mod.initFlaxiaNodeConsent();")
        val hostManagedIndex = script.indexOf("mod.setFlaxiaNodeHostManagedConsent(true);")
        val initIndex = script.indexOf("mod.initFlaxiaNode(config);")
        assertTrue(consentIndex >= 0)
        assertTrue(hostManagedIndex > consentIndex)
        assertTrue(initIndex > hostManagedIndex)

        assertTrue(script.contains("onConsentRequired: () => {}"))
        assertTrue(script.contains("fileSourceOrigins: [window.location.origin]"))
        assertTrue(script.contains("ccRangeOrigins: [window.location.origin]"))
        assertTrue(script.contains("window.location.replace(fallbackUrl)"))
        assertTrue(script.contains("const fallbackUrl = \"https://flaxia.app/\";"))
        assertTrue(script.contains("https://flaxia.app/"))
        assertTrue(script.contains("catch (error)"))
        assertTrue(
            script.contains(
                "console.error(\"[flaxia-crowd] minimal bootstrap failed; falling back to the app shell\");",
            ),
        )
        assertFalse(script.contains("console.error(\"[flaxia-crowd] minimal bootstrap failed; falling back to the app shell\", error)"))

        val config = Json.parseToJsonElement(extractPinnedConfig(script)).jsonObject
        assertEquals("https://crowd.flaxia.app", config.getValue("orchestratorUrl").jsonPrimitive.content)
        assertEquals("flaxia", config.getValue("siteId").jsonPrimitive.content)
        val consent = config.getValue("consent").jsonObject
        assertEquals("Flaxia", consent.getValue("brandName").jsonPrimitive.content)
        assertEquals("bottom-right", consent.getValue("position").jsonPrimitive.content)
        assertEquals(
            CROWD_SITE_CAPABILITIES,
            config.getValue("capabilities").jsonArray.map { it.jsonPrimitive.content },
        )
        val pins = config.getValue("theiaAdapterPins").jsonObject
        assertEquals(CROWD_THEIA_ADAPTER_PINS.keys.toList(), pins.keys.toList())
        for ((id, expected) in CROWD_THEIA_ADAPTER_PINS) {
            val actual = pins.getValue(id).jsonObject
            assertEquals(expected.url, actual.getValue("url").jsonPrimitive.content)
            assertEquals(expected.sha256, actual.getValue("sha256").jsonPrimitive.content)
            assertEquals(expected.maxBytes, actual.getValue("maxBytes").jsonPrimitive.long)
            assertEquals(expected.revision, actual.getValue("revision").jsonPrimitive.contentOrNull)
        }
    }

    @Test
    fun inlineScriptEscapingPreventsElementTerminationAndPreservesJson() {
        val raw = "{\"url\":\"https://example.test/</script><img src=\\\"x\\\">\",\"line\":\"a\u2028b\u2029c\"}"
        val escaped = escapeJsonForInlineScript(raw)
        assertFalse(escaped.contains("<"))
        assertFalse(escaped.contains("</script>"))
        assertFalse(escaped.contains("\u2028"))
        assertFalse(escaped.contains("\u2029"))
        val parsed = Json.parseToJsonElement(escaped).jsonObject
        assertEquals("https://example.test/</script><img src=\"x\">", parsed.getValue("url").jsonPrimitive.content)
        assertEquals("a\u2028b\u2029c", parsed.getValue("line").jsonPrimitive.content)
    }

    @Test
    fun cspAllowsOnlyMinimalBootstrapRequirements() {
        val csp = crowdMinimalCsp()
        httpSecurityDirective(csp, "default-src") { assertEquals("default-src 'none'", it) }
        httpSecurityDirective(csp, "worker-src") { assertEquals("worker-src 'self' blob:", it) }
        httpSecurityDirective(csp, "img-src") { assertEquals("img-src 'self' data: blob:", it) }
        httpSecurityDirective(csp, "media-src") { assertEquals("media-src 'self' blob:", it) }
        httpSecurityDirective(csp, "style-src") { assertEquals("style-src 'self' 'unsafe-inline'", it) }
        httpSecurityDirective(csp, "frame-src") { assertEquals("frame-src 'none'", it) }
        httpSecurityDirective(csp, "base-uri") { assertEquals("base-uri 'none'", it) }
        httpSecurityDirective(csp, "form-action") { assertEquals("form-action 'none'", it) }
        assertTrue(csp.contains("default-src 'none'"))
        assertTrue(csp.contains("script-src 'self' 'wasm-unsafe-eval' blob:"))
        assertFalse(csp.contains("'unsafe-eval'"))
        assertTrue(csp.contains("worker-src 'self' blob:"))
        assertTrue(csp.contains("connect-src 'self' https://crowd.flaxia.app wss://crowd.flaxia.app"))
        assertTrue(csp.contains("https://huggingface.co"))
        assertTrue(csp.contains("https://*.huggingface.co"))
        assertTrue(csp.contains("https://cdn-lfs.huggingface.co"))
        assertTrue(csp.contains("https://*.hf.co"))
        assertTrue(csp.contains("img-src 'self' data: blob:"))
        assertTrue(csp.contains("media-src 'self' blob:"))
        assertTrue(csp.contains("style-src 'self' 'unsafe-inline'"))
        assertTrue(csp.contains("frame-src 'none'"))
        assertTrue(csp.contains("base-uri 'none'"))
        assertTrue(csp.contains("form-action 'none'"))

        val script = extractScript(buildCrowdMinimalBootstrapHtml())
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(script.toByteArray(StandardCharsets.UTF_8))
        val expectedHash = "sha256-" + Base64.getEncoder().encodeToString(digest)
        val expectedScriptSrc = "script-src 'self' 'wasm-unsafe-eval' blob: '$expectedHash'"
        httpSecurityDirective(csp, "script-src") { assertEquals(expectedScriptSrc, it) }
        assertFalse(scriptSrcDirective(csp).contains("'unsafe-inline'"))
    }

    @Test
    fun inlineScriptEscapesAllInterpolatedLiterals() {
        val html = buildCrowdMinimalBootstrapHtml()
        val script = extractScript(html)
        val escapedFallback = escapeJsonForInlineScript(JsonPrimitive(CROWD_FALLBACK_URL).toString())
        val escapedEntry = escapeJsonForInlineScript(JsonPrimitive(CROWD_NODE_ENTRY).toString())
        assertTrue(script.contains("const fallbackUrl = $escapedFallback;"))
        assertTrue(script.contains("const nodeEntry = $escapedEntry;"))
        assertTrue(html.contains("/crowd/v0.11.7-0/index.js"))
        // Interpolated literals must never introduce raw "<" or line separators into the script.
        assertFalse(script.contains("<"))
        assertFalse(script.contains("\u2028"))
        assertFalse(script.contains("\u2029"))
    }

    private fun scriptSrcDirective(csp: String): String =
        csp.split(';')
            .map { it.trim() }
            .first { it.startsWith("script-src ") }

    private inline fun httpSecurityDirective(csp: String, name: String, assertDirective: (String) -> Unit) {
        val matches = csp.split(';').map { it.trim() }.filter { it.startsWith("$name ") }
        assertEquals("expected exactly one $name directive in: $csp", 1, matches.size)
        assertDirective(matches.single())
    }

    @Test
    fun responseHeadersDescribeMinimalHtmlAndCsp() {
        val headers = crowdMinimalResponseHeaders()
        assertEquals("text/html; charset=utf-8", headers["Content-Type"])
        assertEquals("no-store", headers["Cache-Control"])
        assertEquals("nosniff", headers["X-Content-Type-Options"])
        assertEquals(crowdMinimalCsp(), headers["Content-Security-Policy"])
        assertEquals(4, headers.size)
    }

    private fun extractScript(html: String): String =
        html.substringAfter("<script type=\"module\">").substringBefore("</script>")

    private fun extractPinnedConfig(script: String): String =
        script.substringAfter("const pinnedConfig = ").substringBefore(";\n(async () => {")
}
