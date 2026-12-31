package io.github.mikan256.flaxiapulse.data.auth

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CookieStoreDomainTest {
    @Test
    fun allowsOnlyFlaxiaRootAndSubdomains() {
        assertTrue(CookieStore.isAllowedCookieHost("flaxia.app"))
        assertTrue(CookieStore.isAllowedCookieHost("auth.flaxia.app"))
        assertTrue(CookieStore.isAllowedCookieHost("FLAXIA.APP"))
        assertTrue(CookieStore.isAllowedCookieHost("Auth.Flaxia.App"))

        assertFalse(CookieStore.isAllowedCookieHost("evilflaxia.app"))
        assertFalse(CookieStore.isAllowedCookieHost("flaxia.app.evil.com"))
        assertFalse(CookieStore.isAllowedCookieHost("evil.com"))
        assertFalse(CookieStore.isAllowedCookieHost(""))
        assertFalse(CookieStore.isAllowedCookieHost("   "))
    }
}
