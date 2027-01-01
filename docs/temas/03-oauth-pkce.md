# Tema 3 · Autenticación OAuth2 + PKCE

Código: [`Pkce`](../../shared/src/commonMain/kotlin/dev/playbook/auth/Pkce.kt) ·
[flujo OAuth](../../shared/src/commonMain/kotlin/dev/playbook/auth/OAuth.kt) ·
[Android/JVM](../../shared/src/okhttpMain/kotlin/dev/playbook/auth/Crypto.okhttp.kt) ·
[iOS](../../shared/src/appleMain/kotlin/dev/playbook/auth/Crypto.apple.kt) ·
[ADR-0004](../adr/0004-oauth-pkce-nucleo-comun.md)

## 1. Qué problema resuelve y por qué importa
Una app mobile no puede guardar un secreto. Todo lo que va dentro del APK o del IPA se puede extraer, así que un `client_secret` de OAuth en el código ya es público.

Sin secreto, el código de autorización queda expuesto: en el redirect viaja por la URL y otra app registrada con el mismo esquema (`miapp://`) puede interceptarlo y cambiarlo por tokens.

PKCE (RFC 7636) resuelve esto con un secreto de un solo uso:
1. En cada login la app genera un valor aleatorio, el `code_verifier`, y al pedir la autorización manda solo su hash, el `code_challenge`.
2. Al cambiar el código por el token, manda el `code_verifier` original.
3. El servidor compara los dos. Quien interceptó el código no tiene el verifier, y el código no le sirve.

No hay nada fijo que robar: el secreto se crea y se descarta en cada login. Es lo que pide el RFC 8252 (OAuth para apps nativas) y MASVS-AUTH de OWASP.

## 2. Cuándo sí hace sentido
- La app tiene cuentas de usuario y un servidor de identidad propio o de terceros (Keycloak, Azure AD, Cognito, Okta) que habla OAuth2/OIDC.
- Varias apps o clientes web comparten el mismo login (SSO).
- El proveedor no trae un SDK mobile, o no quieres depender de él.

## 3. Cuándo no es necesario
- La app no tiene cuentas de usuario.
- Tu proveedor de identidad ya trae un SDK que hace PKCE y abre el navegador del sistema (Firebase Auth, Auth0, MSAL). Úsalo.
- Login propio con usuario y contraseña contra tu backend, sin terceros. Ahí el problema es otro (y OAuth2 ya no recomienda el grant de password).

## 4. Alternativas
| Opción | Cuándo elegirla | Por qué no aquí |
|---|---|---|
| SDK del proveedor (Firebase, Auth0, MSAL) | Ya usas ese proveedor | Te ata a él; el tema es el caso genérico |
| AppAuth-Android + AppAuth-iOS | Necesitas OIDC completo: discovery, validar el `id_token`, logout | Dos librerías nativas, una por plataforma, y sin código común |
| Login en un WebView propio | Nunca | La app ve la contraseña, el usuario no sabe dónde escribe y Google y muchos proveedores lo bloquean |
| `client_secret` en la app | Nunca | Es público en cuanto publicas el APK |
| **Núcleo común propio (esta guía)** | App KMP que solo necesita el flujo de código + PKCE | — |

## 5. Implementación paso a paso
**Común (`OAuth.kt`):**
1. `OAuthConfig` con los endpoints (solo `https`), el `clientId` y el `redirectUri`. No hay campo para `client_secret`.
2. `newAuthorizationRequest()` genera el verifier, el challenge (S256) y un `state` aleatorio, y arma la URL. Guarda `state` y `codeVerifier` mientras el usuario está en el navegador.
3. Cuando el redirect vuelve a la app, `codeFrom(uri)` rechaza un `error`, un `state` distinto (un redirect que no iniciaste) o la falta de `code`.
4. `exchangeCode()` manda el código y el verifier al token endpoint. Devuelve el JSON tal cual: se parsea con el serializer que ya use la app.
5. El refresh token va a `SecureStorage` ([tema 1](01-almacenamiento-seguro.md)). `refreshTokens()` lo usa para renovar la sesión.

**Por plataforma:** solo dos funciones, números aleatorios seguros y SHA-256. En Android/JVM son `SecureRandom` y `MessageDigest`; en iOS, `SecRandomCopyBytes` y `CC_SHA256`. Nada de criptografía propia.

**Abrir el navegador del sistema (en la app, no en el módulo):**
- **Android:** Custom Tabs (`androidx.browser`). El redirect vuelve por un App Link (`https://`, verificado con `assetlinks.json`) o por un esquema propio en un `intent-filter`.
  ```kotlin
  CustomTabsIntent.Builder().build().launchUrl(context, Uri.parse(request.url))
  ```
- **iOS:** `ASWebAuthenticationSession`. Recibe el callback directamente, sin pasar por el `AppDelegate`.
  ```swift
  let session = ASWebAuthenticationSession(url: URL(string: request.url)!, callbackURLScheme: "miapp") { url, error in
      guard let url, let code = try? request.codeFrom(callbackUri: url.absoluteString) else { return }
      // siguiente paso: exchangeCode con el mismo request
  }
  session.presentationContextProvider = self
  session.start()
  ```

Con un App Link o un Universal Link (`https://`) ninguna otra app puede reclamar el redirect. Con un esquema propio sí puede, y ahí PKCE es lo que evita que el código le sirva.

**Pendiente para producción:**
- Si el proveedor es OIDC, validar el `id_token` (firma, `iss`, `aud`, `exp`, `nonce`). Para eso conviene AppAuth o una librería JOSE.
- Renovar el access token antes de que venza, y un solo refresh a la vez si varias llamadas fallan con 401 al mismo tiempo.
- Rotación de refresh tokens: si el servidor devuelve uno nuevo en cada refresh, reemplazar el guardado.

## 6. Cómo probarlo
| Plataforma | Test | Qué demuestra |
|---|---|---|
| Común | [`PkceTest`](../../shared/src/commonTest/kotlin/dev/playbook/auth/PkceTest.kt) | El challenge coincide con el ejemplo del RFC 7636 (apéndice B) en JVM y en Apple, y cada login usa un verifier nuevo |
| Común | [`OAuthTest`](../../shared/src/commonTest/kotlin/dev/playbook/auth/OAuthTest.kt), con `MockEngine` de Ktor | La URL lleva S256 y `state` pero nunca el verifier; el callback rechaza `state` distinto y errores; el intercambio manda el verifier y ningún secreto |

Los tests comunes corren en JVM y en el simulador de iOS, así que cubren las dos implementaciones de SHA-256 y números aleatorios.

**Verificación manual:** con un proxy (Proxyman, mitmproxy o Charles), confirma que la URL de autorización lleva `code_challenge` y que solo la llamada al token endpoint lleva `code_verifier`.

## 7. Decisión
[ADR-0004: núcleo común propio para OAuth2 + PKCE](../adr/0004-oauth-pkce-nucleo-comun.md)
