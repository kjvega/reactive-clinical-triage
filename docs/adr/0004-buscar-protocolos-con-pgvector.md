# ADR-0004: buscar protocolos con pgvector y verificar cada cita

- **Estado:** aceptado
- **Fecha:** 2026-12-24

## Contexto

El asistente responde preguntas de personal clínico con un conjunto pequeño de protocolos. Una respuesta
inventada puede causar daño, así que cada afirmación debe poder comprobarse en un protocolo.

## Decisión

1. Los protocolos están en `corpus.json` y se dividen por sección, que es la unidad que se cita.
2. Sus embeddings se guardan en PostgreSQL con pgvector, en una base de datos propia del asistente. Solo se
   recalculan las secciones que cambian.
3. La búsqueda usa R2DBC. El almacén de pgvector que incluye Spring AI usa JDBC, que bloquea.
4. Si ninguna sección supera la similitud mínima, se responde que no existe un protocolo, sin llamar al
   modelo.
5. Si hay secciones, Gemini devuelve afirmaciones con su fuente y una cita literal. El servidor rechaza la
   respuesta completa si una fuente no se recuperó, si una cita no es literal o si una cifra no está en su
   cita. El servidor construye la lista de fuentes, no el modelo.

## Alternativas descartadas

- **Índice en memoria:** basta para siete secciones, pero gastaría cuota de Gemini en cada arranque.
- **Redis como almacén vectorial:** exige módulos adicionales y mezclaría datos permanentes con una vista
  que se puede reconstruir.
- **Confiar en las instrucciones del modelo:** reducen las respuestas inventadas, pero no las impiden.

## Consecuencias

- Una afirmación puede interpretar mal una cita correcta, y esta comprobación no lo detecta. Tampoco
  comprueba cifras escritas con palabras. Por eso cada afirmación muestra su protocolo y sección.
- La similitud mínima (`SEARCH_MIN_SIMILARITY`) es 0.66. Se midió con 15 preguntas y `gemini-embedding-001`:
  las 8 cubiertas por un protocolo obtuvieron 0.74 o más, y las 7 ajenas, 0.65 o menos. Se eligió un valor
  cercano a las ajenas porque negar un protocolo que existe es el error más grave, y Gemini todavía puede
  descartar las que pasen. Hay que medirla de nuevo al cambiar de modelo o ampliar los protocolos.
- La búsqueda compara todas las secciones. Con miles, habría que añadir un índice HNSW.
