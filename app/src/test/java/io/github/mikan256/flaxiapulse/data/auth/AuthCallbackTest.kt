package io.github.mikan256.flaxiapulse.data.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AuthCallbackTest {
    @Test
    fun parsesValidCallback() {
        val result = Pkce.parseAuthCallback("flaxia://auth/callback?code=abc&state=xyz")
        assertEquals(AuthCallback("abc", "xyz"), result)
    }

    @Test
    fun rejectsWrongSchemeHostPath() {
        assertNull(Pkce.parseAuthCallback("https://auth/callback?code=abc&state=xyz"))
        assertNull(Pkce.parseAuthCallback("flaxia://evil/callback?code=abc&state=xyz"))
        assertNull(Pkce.parseAuthCallback("flaxia://auth/other?code=abc&state=xyz"))
        assertNull(Pkce.parseAuthCallback("flaxia://auth/callback/extra?code=abc&state=xyz"))
    }

    @Test
    fun rejectsMissingOrBlankParams() {
        assertNull(Pkce.parseAuthCallback("flaxia://auth/callback?state=xyz"))
        assertNull(Pkce.parseAuthCallback("flaxia://auth/callback?code=abc"))
        assertNull(Pkce.parseAuthCallback("flaxia://auth/callback?code=&state=xyz"))
        assertNull(Pkce.parseAuthCallback("flaxia://auth/callback?code=abc&state="))
        assertNull(Pkce.parseAuthCallback("flaxia://auth/callback"))
        assertNull(Pkce.parseAuthCallback("not a url"))
    }

    @Test
    fun decodesUrlEncodedValues() {
        val result = Pkce.parseAuthCallback(
            "flaxia://auth/callback?code=a%2Bb%3Dc&state=x%20y%2Fz&extra=ignored",
        )
        assertEquals(AuthCallback("a+b=c", "x y/z"), result)
    }
}
