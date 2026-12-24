package com.vidacruz.triage.infrastructure.persistence;

import com.vidacruz.triage.application.PacienteRepository;
import com.vidacruz.triage.domain.Paciente;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;

@Repository
class PacienteR2dbcRepository implements PacienteRepository {

    private static final String INSERTAR = """
            INSERT INTO pacientes (
                id, nombre_completo, edad, frecuencia_cardiaca, presion_sistolica, presion_diastolica,
                spo2, temperatura, dolor, gcs, queja_principal, nivel, estado, fecha_registro,
                sla_vence_en, version)
            VALUES (
                :id, :nombreCompleto, :edad, :frecuenciaCardiaca, :presionSistolica, :presionDiastolica,
                :spo2, :temperatura, :dolor, :gcs, :quejaPrincipal, :nivel, :estado, :fechaRegistro,
                :slaVenceEn, :version)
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
                .bind("fechaRegistro", paciente.fechaRegistro())
                .bind("slaVenceEn", paciente.slaVenceEn())
                .bind("version", paciente.version())
                .then();
    }
}
