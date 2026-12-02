package com.apkforge.v6

import com.apkforge.v6.domain.ai.OpenRouterAuth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenRouterAuthTest {
    @Test
    fun challengeMatchesRfc7636Vector() {
        // Test vector from RFC 7636 appendix B
        assertEquals(
            "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM",
            OpenRouterAuth.challenge("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk")
        )
    }

    @Test
    fun verifierIsValidAndRandom() {
        val a = OpenRouterAuth.newVerifier()
        val b = OpenRouterAuth.newVerifier()
        assertTrue(a.length in 43..128)
        assertTrue(a.matches(Regex("[A-Za-z0-9_-]+")))
        assertTrue(a != b)
    }

    @Test
    fun authUrlCarriesChallenge() {
        val url = OpenRouterAuth.authUrl("abc")
        assertTrue(url.startsWith("https://openrouter.ai/auth?"))
        assertTrue(url.contains("code_challenge=abc"))
        assertTrue(url.contains("code_challenge_method=S256"))
    }
}
