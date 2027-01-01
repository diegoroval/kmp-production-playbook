package dev.playbook.auth

import io.ktor.client.HttpClient
import io.ktor.client.request.forms.submitForm
import io.ktor.client.statement.bodyAsText
import io.ktor.http.Parameters
import io.ktor.http.URLBuilder
import io.ktor.http.Url
import io.ktor.http.isSuccess
import io.ktor.http.parameters
import kotlin.coroutines.cancellation.CancellationException

/** Cliente público: no hay client_secret, porque en una app no se puede guardar. */
class OAuthConfig(
    val authorizationEndpoint: String,
    val tokenEndpoint: String,
    val clientId: String,
    val redirectUri: String,
    val scopes: List<String>,
) {
    init {
        require(authorizationEndpoint.startsWith("https://")) { "authorizationEndpoint debe ser https" }
        require(tokenEndpoint.startsWith("https://")) { "tokenEndpoint debe ser https" }
        require(clientId.isNotBlank()) { "falta clientId" }
    }
}

/** Lo que hay que guardar mientras el usuario está en el navegador: state y verifier. */
class AuthorizationRequest(val url: String, val state: String, val codeVerifier: String)

class OAuthException(message: String) : Exception(message)

private const val STATE_BYTES = 16

fun OAuthConfig.newAuthorizationRequest(): AuthorizationRequest {
    val verifier = Pkce.newVerifier()
    val state = base64Url(secureRandomBytes(STATE_BYTES))
    val url = URLBuilder(authorizationEndpoint).apply {
        parameters.append("response_type", "code")
        parameters.append("client_id", clientId)
        parameters.append("redirect_uri", redirectUri)
        parameters.append("scope", scopes.joinToString(" "))
        parameters.append("state", state)
        parameters.append("code_challenge", Pkce.challenge(verifier))
        parameters.append("code_challenge_method", "S256")
    }.buildString()
    return AuthorizationRequest(url, state, verifier)
}

/** Valida el redirect que abrió la app y devuelve el código de autorización. */
// @Throws para que Swift reciba un error y no un crash
@Throws(OAuthException::class)
fun AuthorizationRequest.codeFrom(callbackUri: String): String {
    val params = Url(callbackUri).parameters
    val error = params["error"]
    val code = params["code"]
    val problem = when {
        error != null -> "el servidor respondió $error: ${params["error_description"].orEmpty()}"
        // un state distinto es un redirect que no iniciamos nosotros (CSRF o login de otra sesión)
        params["state"] != state -> "state no coincide"
        code == null -> "el redirect no trae code"
        else -> return code
    }
    throw OAuthException(problem)
}

/** Cambia el código por tokens. Devuelve el JSON tal cual: se parsea con el serializer que ya use la app. */
@Throws(OAuthException::class, CancellationException::class)
suspend fun HttpClient.exchangeCode(config: OAuthConfig, request: AuthorizationRequest, code: String): String =
    postToken(
        config,
        parameters {
            append("grant_type", "authorization_code")
            append("code", code)
            append("redirect_uri", config.redirectUri)
            append("client_id", config.clientId)
            append("code_verifier", request.codeVerifier)
        },
    )

/** El refresh token sale de SecureStorage (tema 1), nunca de SharedPreferences ni UserDefaults. */
@Throws(OAuthException::class, CancellationException::class)
suspend fun HttpClient.refreshTokens(config: OAuthConfig, refreshToken: String): String =
    postToken(
        config,
        parameters {
            append("grant_type", "refresh_token")
            append("refresh_token", refreshToken)
            append("client_id", config.clientId)
        },
    )

private suspend fun HttpClient.postToken(config: OAuthConfig, form: Parameters): String {
    val response = submitForm(config.tokenEndpoint, form)
    val body = response.bodyAsText()
    if (!response.status.isSuccess()) throw OAuthException("token endpoint respondió ${response.status.value}: $body")
    return body
}
