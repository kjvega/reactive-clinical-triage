# ADR-0005: responder 503 si falla el modelo de lenguaje

- **Estado:** aceptado
- **Fecha:** 2026-12-24

## Contexto

Gemini es un servicio externo que puede fallar, tardar o agotar su cuota. Decir que no existe un protocolo
cuando en realidad no se pudo consultar sería un error clínico.

## Decisión

| Situación | Respuesta |
|---|---|
| Ningún protocolo cubre la pregunta, según la búsqueda o según Gemini | `200` con un aviso fijo y `fuentes` vacío |
| Gemini falla, tarda demasiado o hay demasiadas consultas a la vez | `503` con `LLM_NO_DISPONIBLE` |
| Los protocolos todavía no están indexados | `503` con `LLM_NO_DISPONIBLE` |
| La respuesta no se puede verificar tras dos intentos | `503` con `RESPUESTA_NO_VERIFICABLE` |

- Cada llamada a Gemini tiene un límite de 10 segundos.
- Tras un 50 % de fallos en las últimas 10 llamadas, con un mínimo de 5, un circuit breaker deja de llamar
  durante 30 segundos. Hay uno para el chat y otro para los embeddings, porque tienen cuotas distintas.
- Se permiten 8 llamadas a la vez. El resto se rechaza de inmediato, sin acumularse en memoria.

## Alternativas descartadas

- **Mostrar los fragmentos encontrados sin el modelo:** buscar también necesita a Gemini, y un fragmento
  suelto podría no responder a la pregunta.
- **Reintentar las llamadas fallidas:** alarga la espera y gasta cuota cuando el servicio ya está mal.

## Consecuencias

- El estado de urgencias sigue funcionando sin Gemini, y Triage no depende del asistente.
- El servicio arranca aunque falte la clave de Gemini; solo las consultas responden `503`.
