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
| Gemini falla también tras las medidas de abajo, tarda demasiado o hay demasiadas consultas a la vez | `503` con `LLM_NO_DISPONIBLE` |
| Los protocolos todavía no están indexados | `503` con `LLM_NO_DISPONIBLE` |
| La respuesta no se puede verificar tras dos intentos | `503` con `RESPUESTA_NO_VERIFICABLE` |

- Cada llamada a Gemini tiene un límite de 10 segundos.
- Si Gemini responde con un error 5xx, se repite la llamada una vez a los 300 ms. Los demás fallos no se
  repiten: insistir tras una espera larga o una cuota agotada solo empeora la situación.
- Si el modelo principal (`gemini-3.5-flash-lite`) sigue fallando, se pregunta a otro
  (`gemini-3.1-flash-lite`), con capacidad y cuota propias. Sus respuestas pasan la misma verificación de citas.
- La búsqueda no tiene modelo de respaldo, porque los vectores de dos modelos no se pueden comparar.
- Tras un 50 % de fallos en las últimas 10 llamadas, con un mínimo de 5, un circuit breaker deja de llamar
  durante 30 segundos. Hay uno para cada modelo, porque tienen cuotas distintas.
- Se permiten 8 llamadas a la vez. El resto se rechaza de inmediato, sin acumularse en memoria.

## Alternativas descartadas

- **Mostrar los fragmentos encontrados sin el modelo:** buscar también necesita a Gemini, y un fragmento
  suelto podría no responder a la pregunta.
- **Reintentar más veces:** alarga la espera y gasta cuota cuando el servicio ya está mal.
- **No reintentar nunca:** se probó primero, pero los picos de demanda de Gemini dejaban sin respuesta muchas
  consultas que un segundo intento o el otro modelo sí resuelven.

## Consecuencias

- En el peor caso, si el modelo principal agota su tiempo, la consulta espera también al de respaldo.
- El estado de urgencias sigue funcionando sin Gemini, y Triage no depende del asistente.
- El servicio arranca aunque falte la clave de Gemini; solo las consultas responden `503`.
