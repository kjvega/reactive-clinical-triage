package com.vidacruz.triage.infrastructure.persistence;

import com.vidacruz.triage.application.PacienteRepository;
import com.vidacruz.triage.domain.DatosIngreso;
import com.vidacruz.triage.domain.EstadoPaciente;
import com.vidacruz.triage.domain.NivelTriaje;
import com.vidacruz.triage.domain.Paciente;
import com.vidacruz.triage.domain.SignosVitales;
import io.r2dbc.spi.Readable;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;

@Repository
class PacienteR2dbcRepository implements PacienteRepository {

    private static final String INSERTAR = """
            INSERT INTO pacientes (
                id, nombre_completo, edad, frecuencia_cardiaca, presion_sistolica, presion_diastolica,
                spo2, temperatura, dolor, gcs, queja_principal, nivel, estado, estado_desde, escalado,
                fecha_registro, sla_vence_en, version)
            VALUES (
                :id, :nombreCompleto, :edad, :frecuenciaCardiaca, :presionSistolica, :presionDiastolica,
                :spo2, :temperatura, :dolor, :gcs, :quejaPrincipal, :nivel, :estado, :estadoDesde, :escalado,
                :fechaRegistro, :slaVenceEn, :version)
            """;

    private static final String BUSCAR = "SELECT * FROM pacientes WHERE id = :id";

    private static final String ACTUALIZAR_ESTADO = """
            UPDATE pacientes SET estado = :estado, estado_desde = :estadoDesde, version = :version
            WHERE id = :id
            """;

    private final DatabaseClient baseDatos;

    PacienteR2dbcRepository(DatabaseClient baseDatos) {
        this.baseDatos = baseDatos;
    }

    @Override
    public Mono<Void> insertar(Paciente paciente) {
        var ingreso = paciente.ingreso();
        var signos = ingreso.signos();
        return baseDatos.sql(INSERTAR)
                .bind("id", paciente.id())
                .bind("nombreCompleto", ingreso.nombreCompleto())
                .bind("edad", ingreso.edad())
                .bind("frecuenciaCardiaca", signos.frecuenciaCardiaca())
                .bind("presionSistolica", signos.presionSistolica())
                .bind("presionDiastolica", signos.presionDiastolica())
                .bind("spo2", signos.spo2())
                .bind("temperatura", signos.temperatura())
                .bind("dolor", signos.dolor())
                .bind("gcs", signos.gcs())
                .bind("quejaPrincipal", ingreso.quejaPrincipal())
                .bind("nivel", paciente.nivel().name())
                .bind("estado", paciente.estado().name())
                .bind("estadoDesde", paciente.estadoDesde())
                .bind("escalado", paciente.escalado())
                .bind("fechaRegistro", paciente.fechaRegistro())
                .bind("slaVenceEn", paciente.slaVenceEn())
                .bind("version", paciente.version())
                .then();
    }

    @Override
    public Mono<Paciente> buscar(UUID id) {
        return consultar(BUSCAR, id);
    }

    @Override
    public Mono<Paciente> buscarYBloquear(UUID id) {
        return consultar(BUSCAR + " FOR UPDATE", id);
    }

    @Override
    public Mono<Void> actualizarEstado(Paciente paciente) {
        return baseDatos.sql(ACTUALIZAR_ESTADO)
                .bind("id", paciente.id())
                .bind("estado", paciente.estado().name())
                .bind("estadoDesde", paciente.estadoDesde())
                .bind("version", paciente.version())
                .then();
    }

    private Mono<Paciente> consultar(String consulta, UUID id) {
        return baseDatos.sql(consulta).bind("id", id).map(PacienteR2dbcRepository::aPaciente).one();
    }

    private static Paciente aPaciente(Readable fila) {
        var signos = new SignosVitales(
                fila.get("frecuencia_cardiaca", Integer.class),
                fila.get("presion_sistolica", Integer.class),
                fila.get("presion_diastolica", Integer.class),
                fila.get("spo2", Integer.class),
                fila.get("temperatura", BigDecimal.class),
                fila.get("dolor", Integer.class),
                fila.get("gcs", Integer.class));
        var ingreso = new DatosIngreso(
                fila.get("nombre_completo", String.class),
                fila.get("edad", Integer.class),
                signos,
                fila.get("queja_principal", String.class));
        return new Paciente(
                fila.get("id", UUID.class),
                ingreso,
                NivelTriaje.valueOf(fila.get("nivel", String.class)),
                EstadoPaciente.valueOf(fila.get("estado", String.class)),
                fila.get("estado_desde", Instant.class),
                fila.get("escalado", Boolean.class),
                fila.get("fecha_registro", Instant.class),
                fila.get("sla_vence_en", Instant.class),
                fila.get("version", Long.class));
    }
}
