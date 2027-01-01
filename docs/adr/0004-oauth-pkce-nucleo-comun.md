# ADR-0004: Núcleo común propio para OAuth2 + PKCE

- **Fecha:** 2027-01-01
- **Estado:** Aceptado

## Contexto
La app necesita login con un servidor OAuth2 en Android e iOS. Como cliente público no puede guardar un `client_secret`, así que el flujo tiene que ser código de autorización con PKCE, abriendo el navegador del sistema (RFC 8252). La lógica del flujo (generar el verifier, armar la URL, validar el callback, intercambiar el código) es la misma en las dos plataformas; lo único nativo es abrir el navegador.

## Opciones consideradas
1. **Núcleo común propio:** PKCE, `state` y llamadas al token endpoint en `commonMain` con Ktor, y solo SHA-256 y números aleatorios por plataforma. El navegador lo abre la app.
2. **AppAuth-Android + AppAuth-iOS:** las librerías de referencia de la OpenID Foundation. Completas (discovery, `id_token`, logout), pero son dos, nativas, sin código común.
3. **SDK del proveedor:** lo más simple si ya hay proveedor, pero ata la app a él.
4. **Login en un WebView propio:** descartado. La app ve la contraseña y muchos proveedores lo bloquean.

## Decisión
Opción 1. Son unas 100 líneas comunes, probadas en JVM y en Apple con el ejemplo del RFC 7636, sin dependencias nuevas en producción (Ktor ya está desde el tema 2). La criptografía es de la plataforma: `SecureRandom`/`MessageDigest` y `SecRandomCopyBytes`/`CC_SHA256`.

El módulo no ofrece el método `plain` ni un campo para `client_secret`, y exige `https` en los endpoints.

## Consecuencias
- **Positivas:**
  - Un solo flujo para las dos plataformas, probado en CI.
  - Sin dependencias nuevas en producción (solo `ktor-client-mock` y `kotlinx-coroutines-test` para tests).
  - El refresh token se guarda con el `SecureStorage` del tema 1.
- **Negativas y costos que se aceptan:**
  - No valida el `id_token` de OIDC ni hace discovery.
  - Devuelve el JSON del token endpoint sin parsear: cada app lo parsea con su serializer.
  - Abrir Custom Tabs o `ASWebAuthenticationSession` queda en cada app; el tema trae el ejemplo, no el código.
- **Cuándo revisar esta decisión:**
  - Si la app necesita OIDC completo (validar `id_token`, logout): pasar a AppAuth o sumar una librería JOSE.
  - Si se elige un proveedor con SDK mobile: usar el SDK.
