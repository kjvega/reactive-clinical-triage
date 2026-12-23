# VidaCruz: triaje clínico reactivo

Backend de triaje para urgencias con un asistente clínico basado en protocolos.

> **Estado:** base local ejecutable. Los servicios arrancan y exponen sus probes. Las reglas de
> triaje, los eventos, el asistente con IA y el despliegue en Azure aún no están implementados.

## Ejecutar en local

Requisito: Docker con Compose.

```bash
docker compose up --build -d --wait
```

| Servicio | Listo para recibir tráfico |
|---|---|
| Triage | http://localhost:8081/actuator/health/readiness |
| Asistente | http://localhost:8082/actuator/health/readiness |

PostgreSQL, Kafka y Redis no publican puertos, para no chocar con otros proyectos. Las credenciales
por defecto solo sirven en local; para cambiarlas, copia `.env.example` como `.env`.

`docker compose down` detiene todo y conserva los datos.

## Ejecutar las pruebas

Requisitos: JDK 21 y Docker en ejecución.

```bash
./mvnw -T2 verify        # Linux o macOS
.\mvnw.cmd -T2 verify    # Windows
```

## Estructura

```text
triage-service/      Registro, clasificación, SLA y alertas
asistente-service/   Consulta de protocolos y estado de urgencias
docs/adr/            Decisiones de arquitectura
```

## Salud

- **Liveness** no consulta dependencias: reiniciar el proceso no arregla una base de datos caída.
- **Readiness** comprueba PostgreSQL en Triage y Redis en Asistente.

## Tecnologías

Java 21, Spring Boot 3.5, WebFlux, R2DBC, PostgreSQL, Redis, Kafka, Testcontainers y Docker.

El soporte abierto de Spring Boot 3.5 terminó el 30 de junio de 2026. Antes de
llevar el sistema a producción hay que migrar a Boot 4 o contratar soporte comercial.

## Decisiones

- [ADR-0001: dos microservicios, con las alertas como módulo de triaje](docs/adr/0001-dos-microservicios-y-alertas-en-triage.md)
