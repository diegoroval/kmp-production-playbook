package dev.playbook.auth

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals

class PkceTest {
    @Test
    fun challengeCoincideConElEjemploDelRfc7636() {
        // RFC 7636, apéndice B
        assertEquals(
            "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM",
            Pkce.challenge("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"),
        )
    }

    @Test
    fun verifierNuevoEnCadaLoginYConLargoValido() {
        val a = Pkce.newVerifier()
        assertEquals(43, a.length)
        assertNotEquals(a, Pkce.newVerifier())
        Pkce.challenge(a)
    }

    @Test
    fun rechazaVerifierCorto() {
        assertFailsWith<IllegalArgumentException> { Pkce.challenge("corto") }
    }
}
