package io.github.mikan256.flaxiapulse.crowd

import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Base64
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * Helpers for the minimal same-origin Crowd bootstrap page served to the background WebView.
 *
 * The pinned values below mirror upstream `src/lib/crowd-node.ts` and `shared/crowd-node.ts` at
 * `@flaxia/node` 0.11.7. They must be synced when upstream Crowd updates; any failure in the
 * minimal bootstrap redirects to [CROWD_FALLBACK_URL] (the full SPA) so a stale pin cannot brick
 * the background service.
 */
const val CROWD_MINIMAL_TARGET_URL = "https://flaxia.app/?crowd_bg=minimal"
const val CROWD_FALLBACK_URL = "https://flaxia.app/"
const val CROWD_NODE_VERSION = "0.11.7"
const val CROWD_NODE_ENTRY = "/crowd/v0.11.7-0/index.js"

/** Upstream `DEFAULT_CROWD_ORCHESTRATOR_URL`. */
const val CROWD_ORCHESTRATOR_URL = "https://crowd.flaxia.app"

/** Upstream `CROWD_SITE_ID`. */
const val CROWD_SITE_ID = "flaxia"

/** Upstream `CROWD_SITE_CAPABILITIES` (order preserved). */
val CROWD_SITE_CAPABILITIES: List<String> = listOf(
    "ai-inference",
    "vector-embed",
    "nudenet",
    "cc-extract",
    "embed-gemma",
    "theia-inference",
)

/** Pinned Theia LoRA adapter entry matching upstream `TheiaAdapterPin`. */
data class CrowdTheiaAdapterPin(
    val url: String,
    val sha256: String,
    val maxBytes: Long,
    val revision: String?,
)

/**
 * Upstream `CROWD_THEIA_ADAPTER_PINS` (eight all-zero Theia LoRA experts e0..e7) pinned to
 * `@flaxia/node` 0.11.7.
 */
val CROWD_THEIA_ADAPTER_PINS: Map<String, CrowdTheiaAdapterPin> = linkedMapOf(
    "e0" to CrowdTheiaAdapterPin(
        url = "https://huggingface.co/RemydreScarlet/theia-lora-adapters/resolve/0573fcc9a8a6820201184983cb65aeee530e0440/theia-e0-zero-f32.gguf",
        sha256 = "1e39d820cd7a31632792eb39e299ed086d76a1d7d3c82d9b68376ddb65d310ba",
        maxBytes = 80_767_200L,
        revision = "0573fcc9a8a6820201184983cb65aeee530e0440",
    ),
    "e1" to CrowdTheiaAdapterPin(
        url = "https://huggingface.co/RemydreScarlet/theia-lora-adapters/resolve/0573fcc9a8a6820201184983cb65aeee530e0440/theia-e1-zero-f32.gguf",
        sha256 = "14e0b274b796d2b8d3174bb40cd892992baa24dd55c69707e0024096828c90f3",
        maxBytes = 80_767_200L,
        revision = "0573fcc9a8a6820201184983cb65aeee530e0440",
    ),
    "e2" to CrowdTheiaAdapterPin(
        url = "https://huggingface.co/RemydreScarlet/theia-lora-adapters/resolve/0573fcc9a8a6820201184983cb65aeee530e0440/theia-e2-zero-f32.gguf",
        sha256 = "33415d6880f8fa92db515bd7c899137f2786e237eabaca5436804e0b7562d776",
        maxBytes = 80_767_200L,
        revision = "0573fcc9a8a6820201184983cb65aeee530e0440",
    ),
    "e3" to CrowdTheiaAdapterPin(
        url = "https://huggingface.co/RemydreScarlet/theia-lora-adapters/resolve/0573fcc9a8a6820201184983cb65aeee530e0440/theia-e3-zero-f32.gguf",
        sha256 = "fd1b849f70ac965434c3651146e4455e353255ec7beec0757ec073bfb7c89cf7",
        maxBytes = 80_767_200L,
        revision = "0573fcc9a8a6820201184983cb65aeee530e0440",
    ),
    "e4" to CrowdTheiaAdapterPin(
        url = "https://huggingface.co/RemydreScarlet/theia-lora-adapters/resolve/0573fcc9a8a6820201184983cb65aeee530e0440/theia-e4-zero-f32.gguf",
        sha256 = "c494940c63877cbe4c794c29d7ef578b234ca9af14f7ed66f010db4308c32abc",
        maxBytes = 80_767_200L,
        revision = "0573fcc9a8a6820201184983cb65aeee530e0440",
    ),
    "e5" to CrowdTheiaAdapterPin(
        url = "https://huggingface.co/RemydreScarlet/theia-lora-adapters/resolve/0573fcc9a8a6820201184983cb65aeee530e0440/theia-e5-zero-f32.gguf",
        sha256 = "b8fab9c20cef91c9555f4f2625d36708e4bfd3b5e9a2dbdb194d1f52d91e9e92",
        maxBytes = 80_767_200L,
        revision = "0573fcc9a8a6820201184983cb65aeee530e0440",
    ),
    "e6" to CrowdTheiaAdapterPin(
        url = "https://huggingface.co/RemydreScarlet/theia-lora-adapters/resolve/0573fcc9a8a6820201184983cb65aeee530e0440/theia-e6-zero-f32.gguf",
        sha256 = "4d36a4ba3d5866fd70c5ce15300ad7eaa4e0b223e855bb318d105db360a1f323",
        maxBytes = 80_767_200L,
        revision = "0573fcc9a8a6820201184983cb65aeee530e0440",
    ),
    "e7" to CrowdTheiaAdapterPin(
        url = "https://huggingface.co/RemydreScarlet/theia-lora-adapters/resolve/0573fcc9a8a6820201184983cb65aeee530e0440/theia-e7-zero-f32.gguf",
        sha256 = "671d26fdec21d120ffe01907752474a93b10dac97c9a1cb96ff9ac71c959906c",
        maxBytes = 80_767_200L,
        revision = "0573fcc9a8a6820201184983cb65aeee530e0440",
    ),
)

/**
 * Fail-closed match for the literal main-frame GET of [CROWD_MINIMAL_TARGET_URL].
 *
 * Pass `WebResourceRequest` URL components (`method`, `scheme`, `host`, `port`, `encodedPath`,
 * `encodedQuery` or equivalent). Only literal `GET`, `https`, host `flaxia.app`, default port
 * (`-1` / `443`), path `/`, and query exactly `crowd_bg=minimal` match. Null/blank values,
 * lowercase `get`, extra query parameters, fragments passed as part of the query, and traversal
 * paths are rejected. URL fragments are not sent in HTTP requests and are intentionally not
 * represented here; callers should intercept only this exact URL.
 */
fun isCrowdMinimalBootstrapRequest(
    method: String?,
    scheme: String?,
    host: String?,
    port: Int,
    path: String?,
    query: String?,
): Boolean {
    if (method != "GET") return false
    if (scheme == null || !scheme.equals("https", ignoreCase = true)) return false
    if (host == null || !host.equals("flaxia.app", ignoreCase = true)) return false
    if (port != -1 && port != 443) return false
    if (path != "/") return false
    if (query != "crowd_bg=minimal") return false
    return true
}

private val BLOCKED_CROWD_BACKGROUND_EXTENSIONS: Set<String> = setOf(
    // Images
    "png", "jpg", "jpeg", "webp", "gif", "svg", "ico", "bmp", "avif",
    // Fonts
    "woff", "woff2", "ttf", "otf", "eot",
    // Media
    "mp4", "webm", "mov", "m4v", "mp3", "wav", "ogg", "m4a", "aac", "flac",
)

/**
 * Whether the background Crowd WebView should abort a request for [pathAndQuery] because it is a
 * nonessential image, font, or media asset. Query/fragment suffixes are ignored and matching is
 * case-insensitive. Returns false for null/blank input. Assets under `/crowd/` and `/api/` are
 * never blocked, and scripts/wasm/css/json/html are never in the blocked extension set.
 */
fun shouldBlockCrowdBackgroundResource(pathAndQuery: String?): Boolean {
    if (pathAndQuery.isNullOrBlank()) return false
    val path = pathAndQuery.substringBefore('?').substringBefore('#')
    val lowerPath = path.lowercase()
    if (lowerPath.startsWith("/crowd/") || lowerPath.startsWith("/api/")) return false
    val lastSegment = lowerPath.substringAfterLast('/')
    val dot = lastSegment.lastIndexOf('.')
    if (dot < 0 || dot >= lastSegment.lastIndex) return false
    val extension = lastSegment.substring(dot + 1)
    return extension in BLOCKED_CROWD_BACKGROUND_EXTENSIONS
}

private fun buildCrowdMinimalConfigJson(): String =
    buildJsonObject {
        put("orchestratorUrl", JsonPrimitive(CROWD_ORCHESTRATOR_URL))
        put("siteId", JsonPrimitive(CROWD_SITE_ID))
        putJsonObject("consent") {
            put("brandName", JsonPrimitive("Flaxia"))
            put("position", JsonPrimitive("bottom-right"))
        }
        putJsonArray("capabilities") {
            CROWD_SITE_CAPABILITIES.forEach { add(JsonPrimitive(it)) }
        }
        putJsonObject("theiaAdapterPins") {
            CROWD_THEIA_ADAPTER_PINS.forEach { (id, pin) ->
                putJsonObject(id) {
                    put("url", JsonPrimitive(pin.url))
                    put("sha256", JsonPrimitive(pin.sha256))
                    put("maxBytes", JsonPrimitive(pin.maxBytes))
                    pin.revision?.let { put("revision", JsonPrimitive(it)) }
                }
            }
        }
    }.toString()

/**
 * Escapes `<` and the JavaScript line separators inside JSON so it can be embedded safely in an
 * inline `<script>` without terminating the element or breaking string literals. The escaped JSON
 * remains valid and parses back to the same value.
 */
internal fun escapeJsonForInlineScript(rawJson: String): String =
    rawJson
        .replace("<", "\\u003c")
        .replace("\u2028", "\\u2028")
        .replace("\u2029", "\\u2029")

private val crowdMinimalScript: String by lazy {
    val configJson = escapeJsonForInlineScript(buildCrowdMinimalConfigJson())
    val fallbackLiteral = escapeJsonForInlineScript(JsonPrimitive(CROWD_FALLBACK_URL).toString())
    val entryLiteral = escapeJsonForInlineScript(JsonPrimitive(CROWD_NODE_ENTRY).toString())
    """
const fallbackUrl = $fallbackLiteral;
const nodeEntry = $entryLiteral;
const pinnedConfig = $configJson;
(async () => {
  try {
    const mod = await import(nodeEntry);
    if (
      !mod ||
      typeof mod.initFlaxiaNodeConsent !== "function" ||
      typeof mod.setFlaxiaNodeHostManagedConsent !== "function" ||
      typeof mod.initFlaxiaNode !== "function"
    ) {
      throw new Error("Crowd node module is missing required exports");
    }
    await mod.initFlaxiaNodeConsent();
    mod.setFlaxiaNodeHostManagedConsent(true);
    const config = Object.assign({}, pinnedConfig, {
      consent: Object.assign({}, pinnedConfig.consent, {
        onConsentRequired: () => {},
      }),
      fileSourceOrigins: [window.location.origin],
      ccRangeOrigins: [window.location.origin],
    });
    const controller = mod.initFlaxiaNode(config);
    if (!controller || typeof controller.getConsentState !== "function") {
      throw new Error("Crowd node controller is unavailable");
    }
  } catch (error) {
    console.error("[flaxia-crowd] minimal bootstrap failed; falling back to the app shell");
    window.location.replace(fallbackUrl);
  }
})();
""".trimIndent()
}

private val crowdMinimalScriptHash: String by lazy {
    val digest = MessageDigest.getInstance("SHA-256")
        .digest(crowdMinimalScript.toByteArray(StandardCharsets.UTF_8))
    "sha256-" + Base64.getEncoder().encodeToString(digest)
}

/**
 * Minimal same-origin HTML page that loads the pinned `@flaxia/node` entry, verifies persisted
 * consent, opts into host-managed consent (so no built-in banner is rendered), and initializes the
 * node. `initFlaxiaNode` auto-starts the node when persisted consent is `granted`; no separate
 * `start()` call is needed. Any import/init error redirects to [CROWD_FALLBACK_URL].
 */
fun buildCrowdMinimalBootstrapHtml(): String = buildString {
    appendLine("<!doctype html>")
    appendLine("<html lang=\"en\">")
    appendLine("<head>")
    appendLine("<meta charset=\"utf-8\">")
    appendLine("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">")
    appendLine("<title>Flaxia Crowd</title>")
    appendLine("</head>")
    appendLine("<body>")
    append("<script type=\"module\">")
    append(crowdMinimalScript)
    appendLine("</script>")
    appendLine("</body>")
    appendLine("</html>")
}

/**
 * Content-Security-Policy for [buildCrowdMinimalBootstrapHtml]. The inline module script is allowed
 * by its SHA-256 hash; WASM compilation needs `'wasm-unsafe-eval'`; model downloads from the pinned
 * Hugging Face URLs (and their CDN redirects) plus the Crowd orchestrator and WebSocket are allowed
 * in `connect-src`.
 */
fun crowdMinimalCsp(): String =
    "default-src 'none'; " +
        "script-src 'self' 'wasm-unsafe-eval' blob: '$crowdMinimalScriptHash'; " +
        "worker-src 'self' blob:; " +
        "connect-src 'self' https://crowd.flaxia.app wss://crowd.flaxia.app " +
        "https://huggingface.co https://*.huggingface.co https://cdn-lfs.huggingface.co https://*.hf.co " +
        "blob: data:; " +
        "img-src 'self' data: blob:; " +
        "media-src 'self' blob:; " +
        "style-src 'self' 'unsafe-inline'; " +
        "font-src 'self' data:; " +
        "frame-src 'none'; object-src 'none'; base-uri 'none'; form-action 'none'"

/** Response headers for the intercepted minimal bootstrap page. */
fun crowdMinimalResponseHeaders(): Map<String, String> = linkedMapOf(
    "Content-Type" to "text/html; charset=utf-8",
    "Cache-Control" to "no-store",
    "X-Content-Type-Options" to "nosniff",
    "Content-Security-Policy" to crowdMinimalCsp(),
)
