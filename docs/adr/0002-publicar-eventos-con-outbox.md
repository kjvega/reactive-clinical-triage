# ADR-0002: publicar eventos con outbox y Spring Kafka

- **Estado:** aceptado
- **Fecha:** 2026-12-24

## Contexto

Cada cambio de un paciente debe quedar en la base de datos y llegar a Kafka. Si se hicieran las dos
escrituras por separado, una caída entre ambas perdería el evento o anunciaría un cambio que nunca se
guardó. Además, una caída de Kafka no debe impedir que se registren pacientes.

## Decisión

1. El cambio, su auditoría y el mensaje se guardan en una sola transacción de PostgreSQL. El mensaje
   queda en la tabla `outbox`.
2. Una tarea periódica publica los mensajes pendientes, de uno en uno y por lotes limitados.
3. Un bloqueo de PostgreSQL permite que solo publique una réplica a la vez. Así se conserva el orden de
   los eventos de cada paciente.
4. Se usa Spring Kafka, con `Mono` en los bordes. El envío se ejecuta fuera del event loop porque puede
   bloquear mientras busca el broker.

## Alternativas descartadas

- **Publicar directamente desde la petición:** es más simple, pero puede perder eventos y hace que el
  triaje dependa de Kafka.
- **Reactor Kafka:** tiene una API reactiva completa, pero el proyecto fue archivado y ya no recibe
  correcciones.
- **Captura de cambios con Debezium:** evita la tarea periódica, pero añade otro componente que operar.

## Consecuencias

- Un evento puede publicarse dos veces si el proceso cae después de enviarlo y antes de marcarlo. Los
  consumidores deben descartar duplicados.
- Los eventos llegan con un pequeño retraso, determinado por el intervalo de la tarea.
- Si Kafka va lento o cae, los mensajes se acumulan en PostgreSQL y no en memoria.
- Publicar de uno en uno limita el rendimiento. Si no alcanzara, se podría repartir el trabajo por
  paciente entre varias réplicas.
- Los mensajes ya publicados permanecen en la tabla. Habrá que borrarlos periódicamente cuando crezca.
