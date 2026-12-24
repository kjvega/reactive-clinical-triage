# ADR-0006: mantener Spring Boot 3.5 y actualizar sus dependencias

- **Estado:** aceptado
- **Fecha:** 2026-12-24

## Contexto

El proyecto usa Spring Boot 3. Su última versión abierta es la 3.5.16, porque el soporte gratuito terminó
el 30 de junio de 2026. Desde entonces se han publicado vulnerabilidades en Spring y en librerías que Boot
incluye.

## Decisión

1. Se fijan versiones corregidas, compatibles con Boot 3.5, de Netty, Jackson, Log4j, el driver JDBC de
   PostgreSQL, LZ4, Snappy y Guava.
2. Se excluye el cliente de chat de Spring AI, que no se usa y añade una versión vulnerable del SDK de MCP.
3. Se aceptan por ahora las que solo se corrigen en versiones mayores, porque el sistema no usa las
   funciones afectadas:

| Componente | Función afectada | Por qué no aplica |
|---|---|---|
| Spring WebFlux y Web | Endpoints funcionales, SSE con vistas, WebSocket, Jetty y errores en HTML | Solo hay controladores JSON sobre Netty |
| Spring Beans | Nombres de propiedades enviados por el usuario | Los datos llegan en JSON o como parámetros fijos |
| Spring Boot | `EndpointRequest` y `PathRequest` | La seguridad usa rutas explícitas y deniega el resto |
| Spring Security | `ELRequestMatcher` y comparaciones de texto | La API key se compara en tiempo constante |
| Reactor | `bufferTimeout` y `windowTimeout` | No se usan |
| Kafka | Memoria del broker al leer peticiones | El broker solo es accesible dentro del clúster |

## Consecuencias

- Es una revisión del 24 de diciembre de 2026, hecha con la base de datos OSV. Hay que repetirla.
- Antes de usar el sistema con pacientes reales hay que migrar a Boot 4, junto con Spring AI 2, o contratar
  soporte comercial.
