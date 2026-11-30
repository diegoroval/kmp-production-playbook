# Cómo desarrollo con IA

Uso Claude Code a diario, con Spec-Driven Development (SDD). Hoy lo aplico en este repo y en un proyecto de salud real: llevar un portal web clínico (Next.js + Supabase) a apps Android e iOS con Kotlin Multiplatform y Compose Multiplatform.

La regla de fondo: **el agente escribe rápido, pero yo respondo por cada línea que entra.**

## El flujo

1. **Análisis.** Antes de pedir código, el agente inspecciona el sistema existente y escribe lo que encontró: rutas, datos, roles y dependencias. Yo lo leo y lo corrijo.
2. **Spec.** Un documento por funcionalidad: qué hace, para quién, qué queda fuera y las **preguntas abiertas**. Esa sección es la más importante (ver abajo).
3. **Plan.** Módulos, archivos y orden de trabajo. Si el plan no me convence, no hay código.
4. **Código en pasos chicos.** Un PR por cambio, con tests en el mismo PR.
5. **Revisión.** El agente hace una primera pasada con la [guía de code review](code-review.md); la aprobación es mía y la CI tiene que estar en verde.
6. **Traspaso.** Al cerrar una etapa, el agente deja un documento con qué cambió, dónde vive cada cosa y qué quedó pendiente. Sirve para la siguiente sesión y para cualquier persona que entre al proyecto.

## Lo que aprendí: el agente asume

El error más frecuente no fue código que no compila. Fueron **asunciones sobre cómo debía funcionar algo**, dichas con total seguridad.

Me di cuenta porque las asunciones quedaban escritas en los archivos de análisis y en las specs, antes de que existiera el código. Ahí las corregí: algunas revisando yo mismo el sistema existente y otras confirmándolas con el cliente. Si el agente hubiera ido directo al código, esas asunciones habrían terminado en producción como bugs de negocio, que son los más caros de encontrar.

Desde entonces:
- Toda spec cierra con **preguntas abiertas**. Si no tiene ninguna, desconfío.
- El agente no decide reglas de negocio; las propone y yo las confirmo.
- Una spec aprobada vale más que un prompt largo.

## Guardrails

- **Tests antes de tocar lógica existente.** En el portal clínico, antes de mover nada se escribieron tests de caracterización que fijan el comportamiento actual de la web. Cada refactor tenía que pasarlos sin tocar los snapshots. Así la web y las apps comparten la misma regla de negocio, no una copia.
- **La CI es la red.** Build, tests, detekt y revisión de dependencias en cada PR. Lo que la CI no puede verificar lo reviso yo.
- **Revisión humana obligatoria.** Ningún cambio entra sin que lo haya leído.
- **Versiones fijadas a propósito.** En el [tema 2](../temas/02-certificate-pinning.md) me quedé en Ktor 3.5.1, porque la 3.6 trae OkHttp 5.5 y exige compileSdk 37. Ese tipo de decisión queda escrita, no se deja al agente.

## Lo que nunca delego

- **Secretos:** llaves, tokens y credenciales no pasan por el chat ni por el contexto del agente.
- **Decisiones de seguridad:** qué se guarda en el dispositivo, cómo se valida un token y quién puede ver qué dato. El agente puede proponer; la decisión y el ADR son míos.
- **Datos sensibles:** en el proyecto de salud se trabaja con datos de prueba; los datos reales de pacientes no entran al contexto.
- **El merge.**

## Herramientas

| Para qué | Qué uso |
|---|---|
| Análisis, specs, plan y código (este repo y el proyecto de salud) | Claude Code |
| Planificación en otro proyecto | Claude Opus 5.5 |
| Implementación en ese mismo proyecto | Codex |

## Ejemplo en este repo

El [tema 2, certificate pinning](../temas/02-certificate-pinning.md), salió con este flujo: ADR primero ([0003](../adr/0003-pinning-con-ktor.md)), código común con `expect/actual` y tests de rotación contra un servidor TLS local. Todo entró en un solo PR revisado, con la CI en verde.
