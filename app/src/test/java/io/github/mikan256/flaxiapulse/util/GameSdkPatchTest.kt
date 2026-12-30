package io.github.mikan256.flaxiapulse.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GameSdkPatchTest {
    @Test
    fun rewritesDefaultOriginLiteralsAndKeepsWildcard() {
        val sdk = "this.allowedOrigins=e.allowedOrigins||[`https://flaxia.app`,`https://*.flaxia.app`]," +
            "this.targetOrigin=this.allowedOrigins[0];" +
            "window.parent.postMessage(e,`https://flaxia.app`);"

        val patched = patchGameSdkForSandbox(sdk)

        assertTrue(patched.contains("[`https://sandbox.flaxia.app`,`https://*.flaxia.app`]"))
        assertTrue(patched.contains("postMessage(e,`https://sandbox.flaxia.app`)"))
        assertFalse(patched.contains("`https://flaxia.app`"))
        assertTrue(patched.contains("https://*.flaxia.app"))
    }

    @Test
    fun supportsCustomSandboxOriginAndTrimsTrailingSlash() {
        val sdk = "DEFAULT_ALLOWED_ORIGINS=['https://flaxia.app','https://*.flaxia.app']"

        val patched = patchGameSdkForSandbox(sdk, " https://staging-sandbox.flaxia.app/ ")

        assertEquals(
            "DEFAULT_ALLOWED_ORIGINS=['https://staging-sandbox.flaxia.app','https://*.flaxia.app']",
            patched,
        )
    }

    @Test
    fun leavesUnrelatedOrBlankInputUnchanged() {
        val unrelated = "console.log('no origins here');"
        assertEquals(unrelated, patchGameSdkForSandbox(unrelated))
        assertEquals(unrelated, patchGameSdkForSandbox(unrelated, " "))
        assertEquals(unrelated, patchGameSdkForSandbox(unrelated, "https://flaxia.app"))
        assertEquals("", patchGameSdkForSandbox(""))
    }

    @Test
    fun preservesOriginStringsInsideUrlPathsAndSubdomains() {
        val sdk = "allowedOrigins=[`https://flaxia.app`,`https://*.flaxia.app`];" +
            "fetch(`https://flaxia.app/api/ws/multiplayer`);" +
            "api='https://flaxia.app/sdk/game.js';" +
            "other='https://flaxia.app.evil.example';" +
            "dash='https://flaxia.app-foo';" +
            "under='https://flaxia.app_bar';"

        val patched = patchGameSdkForSandbox(sdk)

        assertTrue(patched.contains("[`https://sandbox.flaxia.app`,`https://*.flaxia.app`]"))
        assertTrue(patched.contains("https://flaxia.app/api/ws/multiplayer"))
        assertTrue(patched.contains("https://flaxia.app/sdk/game.js"))
        assertTrue(patched.contains("https://flaxia.app.evil.example"))
        assertTrue(patched.contains("https://flaxia.app-foo"))
        assertTrue(patched.contains("https://flaxia.app_bar"))
        assertTrue(patched.contains("https://*.flaxia.app"))
    }

    @Test
    fun patchIsIdempotent() {
        val sdk = "allowedOrigins=[`https://flaxia.app`,`https://*.flaxia.app`];targetOrigin=allowedOrigins[0];"

        val once = patchGameSdkForSandbox(sdk)
        val twice = patchGameSdkForSandbox(once)

        assertEquals(once, twice)
        assertTrue(once.contains("`https://sandbox.flaxia.app`"))
        assertFalse(once.contains("`https://flaxia.app`"))
    }
}
