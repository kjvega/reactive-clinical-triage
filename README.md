# VidaCruz: triaje clínico reactivo

Backend de triaje para urgencias con un asistente clínico basado en protocolos.

## Arquitectura

```mermaid
flowchart LR
    client([Cliente]) -->|HTTPS| gateway[Caddy]
    gateway -->|/triage| triage[Triage]
    gateway -->|/asistente| assistant[Asistente]
    triage -->|R2DBC| triagedb[(PostgreSQL<br/>triage)]
    triage -->|outbox| kafka{{Kafka<br/>triaje.eventos}}
    kafka -->|alertas| triage
    triage -->|webhook| team([Equipo médico])
    kafka --> assistant
    assistant -->|estado de urgencias| redis[(Redis)]
    assistant -->|protocolos| vectors[(PostgreSQL<br/>pgvector)]
    assistant -->|circuit breaker| gemini[Gemini]
```

Son dos microservicios que solo se comunican por eventos: Triage sigue funcionando aunque fallen el
asistente, Gemini o Kafka. Dentro de Triage, el dominio no depende de Spring ni de la base de datos. En
local no hay Caddy: cada servicio publica su puerto.

## Ejecutar en local

Requisito: Docker con Compose.

```bash
docker compose up --build -d --wait
```

| Servicio | Listo para recibir tráfico |
|---|---|
| Triage | http://localhost:8081/actuator/health/readiness |
| Asistente | http://localhost:8082/actuator/health/readiness |

Las credenciales por defecto solo sirven en local; para cambiarlas, copia `.env.example` como `.env`. Los
puertos publicados solo aceptan conexiones desde el mismo equipo. Kafka y Redis no publican ninguno.

`docker compose down` detiene todo y conserva los datos.

## Probar desde el navegador

| Servicio | Local | Azure |
|---|---|---|
| Triage | <http://localhost:8081/triage/docs> | <https://vidacruzleagrmx6kqjk6.westus2.cloudapp.azure.com/triage/docs> |
| Asistente | <http://localhost:8082/asistente/docs> | <https://vidacruzleagrmx6kqjk6.westus2.cloudapp.azure.com/asistente/docs> |

Swagger UI muestra cada operación con un ejemplo. Pulsa **Authorize**, escribe la API key del servicio y usa
**Try it out**. La documentación es pública; las operaciones exigen la clave.

## Ver la base de datos

Con cualquier cliente de PostgreSQL, conéctate a `localhost`, puerto `15432` (`POSTGRES_PORT`), base de
datos `triage`, usuario `triage` y contraseña `local-development-only`. Los protocolos están en la base de
datos `assistant`, con el usuario `assistant` y la misma contraseña. También desde la terminal:

```bash
docker compose exec postgres psql -U triage -d triage
```

## Autenticación

Todas las rutas, salvo las de salud y la documentación, exigen la cabecera `X-API-Key`. Cada servicio tiene su propia clave,
de al menos 16 caracteres: `TRIAGE_API_KEY` y `ASSISTANT_API_KEY`. En local, por defecto ambas son
`local-development-only`.

Se eligió una API key porque los clientes son sistemas internos, no personas que inician sesión. Si se
necesita saber qué usuario hizo cada cambio, habrá que pasar a JWT.

## Registrar un paciente

```bash
curl -X POST http://localhost:8081/triage/pacientes \
  -H "X-API-Key: local-development-only" -H "Content-Type: application/json" \
  -d '{"nombreCompleto":"Ana Ruiz","edad":54,"frecuenciaCardiaca":130,"presionSistolica":180,
       "presionDiastolica":110,"spo2":97,"temperatura":36.8,"dolor":8,"gcs":15,
       "quejaPrincipal":"Dolor en el pecho"}'
```

Devuelve `201` con el nivel asignado y su tiempo máximo de espera. Si un dato es inválido, devuelve
`400` e indica cada campo en `errores`.

| Nivel | Se asigna si se cumple alguna condición | Espera máxima |
|---|---|---|
| `CRITICO` | FC < 40 o > 120, SpO2 < 90, sistólica < 90, GCS ≤ 8 | 5 min |
| `URGENTE` | SpO2 90-93, sistólica 90-100, temperatura ≥ 38.5, GCS 9-13 | 10 min |
| `URGENTE_2` | FC 90-120, temperatura de 38.0 a menos de 38.5, dolor ≥ 7 | 30 min |
| `NO_URGENTE` | Ninguna de las anteriores | 60 min |
| `NO_URGENTE_2` | Ninguna de las anteriores y la queja es un trámite administrativo | 120 min |

La espera máxima se cambia por variable de entorno, por ejemplo `SLA_CRITICO=30s`. Se fija al
registrar al paciente: un cambio posterior no afecta a quienes ya esperan.

El paciente, su auditoría y el mensaje pendiente de publicar se guardan en una sola transacción. La
base de datos rechaza cualquier intento de modificar o borrar la auditoría.

## Consultar y cambiar el estado

| Operación | Resultado |
|---|---|
| `GET /triage/pacientes/{id}` | Datos completos, estado, si fue escalado y segundos en el estado actual |
| `PATCH /triage/pacientes/{id}/estado` con `{"estado": "EN_CONSULTA"}` | Paciente actualizado |

Cambios permitidos: `REGISTRADO → EN_CONSULTA`, `REGISTRADO → ALTA` y `EN_CONSULTA → ALTA`. Cualquier
otro devuelve `409`, incluso repetir el estado actual. Un paciente inexistente devuelve `404`.

Si la base de datos no está disponible, la API responde `503`. Si Kafka no está disponible, la API sigue
funcionando y los eventos se publican cuando se recupera.

## Escalamiento y alertas

Cada 10 segundos (`ESCALATION_INTERVAL`) se buscan los pacientes que superaron su espera máxima sin entrar
a consulta. Cada uno se escala una sola vez: se marca, se audita y se publica `paciente_escalado`.

La alerta se envía al webhook definido en `ALERT_WEBHOOK_URL` y se reintenta si falla.
`GET /triage/alertas` muestra las últimas. En local las recibe un servicio de prueba:

```bash
SLA_CRITICO=5s ESCALATION_INTERVAL=2s docker compose up -d --wait   # para no esperar 5 minutos
docker compose logs -f alert-webhook
```

## Estado de urgencias

`GET /asistente/estado-urgencias` devuelve cuántos pacientes activos hay por nivel. El asistente lo calcula
con los eventos de Kafka y lo guarda en Redis, sin llamar a Triage. Si Redis pierde sus datos, basta con
reiniciar el asistente: vuelve a leer todos los eventos y reconstruye la vista.

## Reporte de operación

```bash
curl -H "X-API-Key: local-development-only" \
  "http://localhost:8081/triage/reportes/operacion?desde=2026-12-24&hasta=2026-12-24"
```

Agrupa a los pacientes por la hora en que se registraron. Para cada hora devuelve el total, el conteo por
nivel, y el promedio y el percentil 95 de la espera hasta la primera consulta, en minutos. PostgreSQL hace
todos los cálculos.

- `desde` y `hasta` aceptan fechas o fechas con hora en ISO 8601, en UTC si no indican zona. `hasta` es
  exclusivo, salvo si es una fecha sin hora: entonces incluye ese día completo.
- Las horas sin pacientes no aparecen. La espera es `null` si nadie registrado en esa hora entró a consulta.

## Consultar protocolos

Necesita una clave de Gemini, que se obtiene en [Google AI Studio](https://aistudio.google.com/apikey) y se
define como `GEMINI_API_KEY` en `.env`. Sin ella, el resto del sistema funciona.

```bash
curl -X POST http://localhost:8082/asistente/consulta \
  -H "X-API-Key: local-development-only" -H "Content-Type: application/json" \
  -d '{"pregunta":"¿Cuándo se administra el primer antibiótico en sepsis?"}'
```

La respuesta incluye en `fuentes` el protocolo y la sección de cada afirmación. El servidor comprueba que
las citas sean literales antes de responder.

| Situación | Respuesta |
|---|---|
| Ningún protocolo cubre la pregunta | `200`, aviso fijo y `fuentes` vacío |
| Gemini no está disponible, tampoco con el modelo de respaldo | `503` con `codigo` `LLM_NO_DISPONIBLE` |
| La respuesta no se puede verificar | `503` con `codigo` `RESPUESTA_NO_VERIFICABLE` |

**No incluyas datos de pacientes en las preguntas:** se envían a Google, que en el nivel gratuito puede
usarlas para mejorar sus productos.

## Despliegue en Azure

URL pública: <https://vidacruzleagrmx6kqjk6.westus2.cloudapp.azure.com>

`infra/main.bicep` define el clúster AKS y el registro de imágenes; `infra/k8s` contiene los manifests.
Cada microservicio tiene su propio Deployment, Service y probes. Caddy es la única entrada pública y
gestiona el certificado HTTPS. Con `az login` hecho y Docker en marcha:

```bash
./infra/deploy.sh
```

El script se puede repetir: actualiza la versión y conserva los datos y las claves. Genera las claves de
API la primera vez y las guarda como secretos de Kubernetes. Para leer la de Triage:

```bash
export KUBECONFIG=~/.kube/vidacruz-aks
kubectl get secret triage-secrets -o jsonpath='{.data.TRIAGE_API_KEY}' | base64 -d
```

Para activar las consultas de protocolos, ejecuta `GEMINI_API_KEY=... ./infra/deploy.sh` una vez.

La clave del asistente es `ASSISTANT_API_KEY`, en `assistant-secrets`. PostgreSQL, Kafka y Redis se ejecutan en
el clúster con una sola réplica para reducir el coste; en producción convendría usar servicios
gestionados. Para borrarlo todo y dejar de pagar: `az group delete --name vidacruz-rg`.

## Eventos

El contrato de los mensajes está en [docs/eventos.md](docs/eventos.md).

## Ejecutar las pruebas

Requisitos: JDK 21 y Docker en ejecución.

```bash
./mvnw -T2 verify        # Linux o macOS
.\mvnw.cmd -T2 verify    # Windows
```

BlockHound vigila todas las pruebas: si algo bloquea un hilo reactivo, la prueba falla.

## Estructura

```text
triage-service/      Registro, clasificación, SLA, alertas y reporte
assistant-service/   Consulta de protocolos y estado de urgencias
infra/               Bicep, manifests de Kubernetes y script de despliegue
docs/adr/            Decisiones de arquitectura
```

## Convención de idioma

El código, la base de datos y la configuración están en inglés; los comentarios y la documentación, en
español. El contrato público también está en español: rutas, campos JSON, estados, niveles, eventos y mensajes
al usuario. En el código, `@JsonProperty` une cada variable en inglés con su campo JSON. Los valores de los
estados y los niveles (`EN_CONSULTA`, `CRITICO`) se escriben igual en el código, la base de datos y el JSON.

Las migraciones SQL ya aplicadas conservan sus comentarios en inglés, porque Flyway rechaza cualquier cambio
en ellas.

## Salud

- **Liveness** no consulta dependencias: reiniciar el proceso no arregla una base de datos caída.
- **Readiness** comprueba PostgreSQL en Triage y Redis en Asistente.

## Observabilidad

- **Logs:** en JSON, con un `correlationId` que une la petición HTTP, su evento de Kafka y lo que hace el
  otro servicio. El cliente puede enviarlo en `X-Correlation-Id`; si no, se genera. Siempre se devuelve en
  la respuesta.
- **Métricas:** `/actuator/prometheus` en cada servicio, con la API key. No es accesible desde internet.

| Métrica | Mide |
|---|---|
| `triage_patients_classified_total` | Pacientes registrados, por nivel |
| `triage_patients_escalated_total` | Pacientes escalados, por nivel |
| `assistant_llm_latency_seconds` | Duración de las llamadas a Gemini, por operación y resultado |
| `resilience4j_circuitbreaker_state` | Estado de cada circuit breaker |

## Tecnologías

Java 21, Spring Boot 3.5, WebFlux, R2DBC, PostgreSQL con pgvector, Redis, Kafka, Spring AI, Gemini,
Resilience4j, Micrometer, OpenAPI, Testcontainers y Docker.

El soporte abierto de Spring Boot 3.5 terminó el 30 de junio de 2026. El
[ADR-0006](docs/adr/0006-mantener-spring-boot-3.md) explica qué se actualizó por separado y qué riesgo queda.

## Supuestos

- **Trámites administrativos:** la queja debe coincidir por completo con la lista, sin importar tildes ni
  mayúsculas. Buscar solo la palabra bajaría la prioridad de quejas como «reacción a la vacunación».
- **Escalado es una marca, no un estado:** el paciente sigue en `REGISTRADO` y puede entrar a consulta.
- **El nivel no cambia:** se asigna al registrar al paciente. Una reevaluación sería otro registro.
- **Repetir el estado actual es un error `409`**, no una operación sin efecto.
- **Horas en UTC,** también en el reporte.
- **Un solo tipo de cliente:** no hay roles, así que cualquier cliente con la clave puede usar todas las
  operaciones de su servicio.

## Decisiones

- [ADR-0001: dos microservicios, con las alertas como módulo de triaje](docs/adr/0001-dos-microservicios-y-alertas-en-triage.md)
- [ADR-0002: publicar eventos con outbox y Spring Kafka](docs/adr/0002-publicar-eventos-con-outbox.md)
- [ADR-0003: alertar al equipo médico por webhook](docs/adr/0003-alertas-por-webhook.md)
- [ADR-0004: buscar protocolos con pgvector y verificar cada cita](docs/adr/0004-buscar-protocolos-con-pgvector.md)
- [ADR-0005: responder 503 si falla el modelo de lenguaje](docs/adr/0005-responder-503-si-falla-el-modelo.md)
- [ADR-0006: mantener Spring Boot 3.5 y actualizar sus dependencias](docs/adr/0006-mantener-spring-boot-3.md)
