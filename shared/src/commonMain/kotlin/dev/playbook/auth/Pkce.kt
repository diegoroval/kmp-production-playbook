package dev.playbook.auth

import kotlin.io.encoding.Base64

/** PKCE (RFC 7636): el secreto se crea en cada login y se descarta al terminar. */
object Pkce {
    private val VERIFIER = Regex("^[A-Za-z0-9\\-._~]{43,128}$")
    private const val VERIFIER_BYTES = 32

    /** 32 bytes aleatorios en base64url: 43 caracteres, el mínimo del RFC. */
    fun newVerifier(): String = base64Url(secureRandomBytes(VERIFIER_BYTES))

    /** Método S256. `plain` no se ofrece: manda el secreto tal cual en la URL. */
    fun challenge(verifier: String): String {
        require(VERIFIER.matches(verifier)) { "code_verifier inválido (RFC 7636 §4.1)" }
        return base64Url(sha256(verifier.encodeToByteArray()))
    }
}

internal fun base64Url(bytes: ByteArray): String =
    Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT).encode(bytes)

internal expect fun secureRandomBytes(size: Int): ByteArray

internal expect fun sha256(data: ByteArray): ByteArray
