package io.github.mikan256.flaxiapulse.data.auth

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PkceTest {
    @Test
    fun rfc7636VectorChallenge() {
        val verifier = "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"
        assertEquals("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM", Pkce.challengeFor(verifier))
    }

    @Test
    fun generatedVerifierFormatAndUniqueness() {
        val urlSafe = Regex("^[A-Za-z0-9_-]{43}$")
        val first = Pkce.generateVerifier()
        val second = Pkce.generateVerifier()
        assertEquals(43, first.length)
        assertTrue(urlSafe.matches(first))
        assertTrue(urlSafe.matches(second))
        assertNotEquals(first, second)
        assertEquals(43, Pkce.generateState().length)
        assertTrue(urlSafe.matches(Pkce.generateState()))
    }

    @Test
    fun loginUrlContainsExpectedParameters() {
        val url = Pkce.buildLoginUrl(
            challenge = "challenge-value",
            state = "state-value",
            register = false,
            darkTheme = true,
        ).toHttpUrl()

        assertEquals("https", url.scheme)
        assertEquals("auth.flaxia.app", url.host)
        assertEquals("/login", url.encodedPath)
        assertEquals("challenge-value", url.queryParameter("code_challenge"))
        assertEquals("state-value", url.queryParameter("state"))
        assertEquals("flaxia://auth/callback", url.queryParameter("return_uri"))
        assertEquals("ja", url.queryParameter("lang"))
        assertEquals("dark", url.queryParameter("theme"))
        assertNull(url.queryParameter("mode"))
    }

    @Test
    fun loginUrlRegisterAndLightTheme() {
        val url = Pkce.buildLoginUrl(
            challenge = "c",
            state = "s",
            register = true,
            darkTheme = false,
        ).toHttpUrl()
        assertEquals("register", url.queryParameter("mode"))
        assertEquals("light", url.queryParameter("theme"))
        assertEquals("ja", url.queryParameter("lang"))
    }
}
