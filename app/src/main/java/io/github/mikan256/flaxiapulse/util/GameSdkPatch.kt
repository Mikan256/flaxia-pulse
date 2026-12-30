package io.github.mikan256.flaxiapulse.util

private const val HARDCODED_GAME_ORIGIN = "https://flaxia.app"
private val HARDCODED_GAME_ORIGIN_REGEX =
    Regex("https://flaxia\\.app(?![A-Za-z0-9._/-])")

/**
 * Rewrites the upstream game SDK's hard-coded default parent origin so sandbox games running
 * inside the Android player (loader origin `https://sandbox.flaxia.app`) can exchange
 * `postMessage` frames with their parent.
 *
 * The SDK's default allowed origins are the root origin and its subdomain wildcard.
 * Replacing only the exact root origin literal leaves the subdomain wildcard intact (it does
 * not contain that literal because of the wildcard prefix).
 */
fun patchGameSdkForSandbox(
    js: String,
    sandboxOrigin: String = "https://sandbox.flaxia.app",
): String {
    val target = sandboxOrigin.trim().trimEnd('/')
    if (target.isEmpty() || target == HARDCODED_GAME_ORIGIN) return js
    if (!js.contains(HARDCODED_GAME_ORIGIN)) return js
    return HARDCODED_GAME_ORIGIN_REGEX.replace(js) { target }
}
