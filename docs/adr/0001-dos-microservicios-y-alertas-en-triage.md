# ADR-0001: dos microservicios, con las alertas como módulo de triaje

- **Estado:** aceptado. La implementación de las alertas está pendiente.
- **Fecha:** 2026-12-23

## Contexto

El sistema tiene dos capacidades con necesidades distintas. El triaje es crítico: debe registrar y
clasificar pacientes en todo momento. El asistente clínico depende de un proveedor externo de IA que
puede fallar o responder lento, y esa falla no debe afectar al triaje.

Además, el equipo médico debe recibir una alerta cuando un paciente supera su tiempo máximo de espera.

## Decisión

1. Habrá dos microservicios en un monorepo: `triage-service` y `asistente-service`. Cada uno tiene
   sus datos y se despliega por separado.
2. Se integran solo mediante el topic `triaje.eventos`. No comparten una librería de modelos: el
   contrato es el mensaje documentado.
3. Las alertas serán un módulo dentro de `triage-service`. Consumirán `paciente_escalado` desde Kafka
   con su propio grupo de consumidores y tendrán su propia tabla. El módulo no usará clases
   internas del resto del triaje.

## Por qué no separar las alertas todavía

- Hay un solo canal y un solo tipo de alerta. Otro servicio añadiría despliegue, configuración y
  monitoreo sin una ventaja actual.
- Consumir desde Kafka ya aísla los fallos: si el webhook no responde, el registro y el escalamiento
  continúan.
- Al depender solo del evento, extraer el módulo no exigirá cambiar la lógica de triaje.

## Cuándo se separarían

Cuando ocurra al menos una de estas condiciones:

- se necesiten varios canales, turnos de guardia o reglas de enrutamiento;
- otro equipo sea responsable de las notificaciones;
- las alertas necesiten escalar, desplegarse o garantizar disponibilidad de forma independiente;
- otros sistemas, además del triaje, tengan que enviar alertas.

## Consecuencias

- Las alertas comparten proceso y recursos con el triaje. Un fallo grave del proceso afecta a ambos.
- Los modelos del evento se repiten en cada consumidor. A cambio, los servicios evolucionan y se
  despliegan sin coordinar versiones de una librería.
