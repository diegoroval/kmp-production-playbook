package dev.playbook.auth

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpStatusCode
import io.ktor.http.Url
import io.ktor.http.parseQueryString
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

class OAuthTest {
    private val config = OAuthConfig(
        authorizationEndpoint = "https://auth.example.com/authorize",
        tokenEndpoint = "https://auth.example.com/token",
        clientId = "app-movil",
        redirectUri = "https://app.example.com/callback",
        scopes = listOf("openid", "offline_access"),
    )

    @Test
    fun urlDeAutorizacionLlevaChallengeS256YState() {
        val request = config.newAuthorizationRequest()
        val params = Url(request.url).parameters
        assertEquals("code", params["response_type"])
        assertEquals("S256", params["code_challenge_method"])
        assertEquals(Pkce.challenge(request.codeVerifier), params["code_challenge"])
        assertEquals(request.state, params["state"])
        assertEquals("openid offline_access", params["scope"])
        // el verifier nunca viaja en la URL
        assertFalse(request.url.contains(request.codeVerifier))
    }

    @Test
    fun callbackValidoDevuelveElCodigo() {
        val request = config.newAuthorizationRequest()
        assertEquals("abc", request.codeFrom("https://app.example.com/callback?code=abc&state=${request.state}"))
    }

    @Test
    fun callbackConOtroStateSeRechaza() {
        val request = config.newAuthorizationRequest()
        assertFailsWith<OAuthException> { request.codeFrom("https://app.example.com/callback?code=abc&state=otro") }
    }

    @Test
    fun callbackConErrorSeRechaza() {
        val request = config.newAuthorizationRequest()
        assertFailsWith<OAuthException> {
            request.codeFrom("https://app.example.com/callback?error=access_denied&state=${request.state}")
        }
    }

    @Test
    fun endpointsSinHttpsSeRechazan() {
        assertFailsWith<IllegalArgumentException> {
            OAuthConfig("http://auth.example.com/authorize", config.tokenEndpoint, "app", "app://cb", emptyList())
        }
    }

    @Test
    fun intercambioMandaElVerifierYNingunSecreto() = runTest {
        var form = emptyMap<String, List<String>>()
        val client = HttpClient(MockEngine { req ->
            form = parseQueryString(req.body.toByteArray().decodeToString()).entries().associate { it.key to it.value }
            respond("""{"access_token":"a","refresh_token":"r"}""")
        })
        val request = config.newAuthorizationRequest()

        val body = client.exchangeCode(config, request, "abc")

        assertEquals("""{"access_token":"a","refresh_token":"r"}""", body)
        assertEquals(listOf("authorization_code"), form["grant_type"])
        assertEquals(listOf(request.codeVerifier), form["code_verifier"])
        assertFalse("client_secret" in form)
    }

    @Test
    fun errorDelTokenEndpointLanzaExcepcion() = runTest {
        val client = HttpClient(MockEngine { respond("""{"error":"invalid_grant"}""", HttpStatusCode.BadRequest) })
        assertFailsWith<OAuthException> { client.refreshTokens(config, "r") }
    }
}
