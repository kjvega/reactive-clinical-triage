# ADR-0003: alertar al equipo médico por webhook

- **Estado:** aceptado
- **Fecha:** 2026-12-24

## Contexto

Cuando un paciente supera su tiempo máximo de espera, el equipo médico debe enterarse sin tener que
consultar el sistema. Una alerta perdida puede costar una vida; una repetida solo molesta.

## Decisión

1. La alerta se envía a un webhook con el formato `{"text": "..."}`, que aceptan los webhooks de Slack y
   otras herramientas de mensajería. La dirección se define en `ALERT_WEBHOOK_URL`.
2. Cada alerta se guarda en PostgreSQL antes de enviarse. Si el envío falla, se reintenta sin límite,
   con esperas que crecen de 30 segundos a 10 minutos.
3. `GET /triage/alertas` muestra las últimas 100 alertas y si se enviaron.
4. El mensaje incluye el nivel, la hora y el id del paciente, pero no su nombre ni datos clínicos,
   porque sale hacia un servicio externo.

## Alternativas descartadas

- **Correo:** suele leerse tarde y exige un proveedor de envío.
- **SMS o llamada:** es lo más visible, pero tiene costo por mensaje y requiere gestionar turnos. Es el
  siguiente paso natural para el nivel crítico.
- **Notificaciones en tiempo real por SSE o WebSocket:** necesitan una pantalla abierta, que hoy no
  existe.

## Consecuencias

- Un mensaje puede llegar dos veces si el proceso cae justo después de enviarlo. Se prefiere repetir a
  perder una alerta.
- Si no se configura el webhook, las alertas se guardan, pero nadie las recibe. El servicio lo advierte
  al arrancar.
- Nadie confirma que leyó la alerta. Si se necesita, habrá que añadir un acuse de recibo.
