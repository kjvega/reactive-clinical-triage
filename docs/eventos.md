# Eventos de triaje

- **Topic:** `triaje.eventos`
- **Clave:** id del paciente. Todos sus eventos van a la misma partición y conservan el orden.
- **Formato:** JSON en UTF-8
- **Retención:** sin límite, para poder reconstruir desde cero las vistas de otros servicios

## Tipos

| `tipo` | Cuándo ocurre | `estado` |
|---|---|---|
| `paciente_registrado` | Se registra y clasifica al paciente | `REGISTRADO` |
| `paciente_escalado` | Superó su espera máxima; ocurre una sola vez | `REGISTRADO` |
| `paciente_en_consulta` | El paciente entra a consulta | `EN_CONSULTA` |
| `paciente_alta` | El paciente recibe el alta | `ALTA` |

## Cabecera

`correlationId` identifica la petición que causó el evento. Sirve para seguirla en los logs de todos los
servicios y puede faltar.

## Ejemplo

```json
{
  "versionEsquema": 1,
  "eventoId": "944bd327-1650-42e1-8a3b-a42958364cd8",
  "tipo": "paciente_registrado",
  "pacienteId": "33f967d4-8de9-4bf6-bdc1-335fa39eae76",
  "versionPaciente": 1,
  "nivel": "CRITICO",
  "estado": "REGISTRADO",
  "ocurridoEn": "2026-12-24T16:42:41.766213Z"
}
```

`versionPaciente` empieza en 1 y aumenta con cada cambio del paciente.

## Reglas para los consumidores

- **Descarta duplicados.** Un evento puede llegar más de una vez. Ignora los que tengan una
  `versionPaciente` menor o igual a la última procesada para ese paciente.
- **Ignora los campos que no conozcas.** Se pueden añadir campos sin cambiar `versionEsquema`, que solo
  aumenta cuando un cambio es incompatible.
- **No esperes datos personales.** El mensaje no incluye nombre, queja ni signos vitales.
