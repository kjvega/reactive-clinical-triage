package com.vidacruz.triage.application;

import com.vidacruz.triage.domain.EventoClinico;
import reactor.core.publisher.Mono;

public interface EventoClinicoRepository {

    /** Guarda la entrada de auditoría y deja el mensaje pendiente de publicar. */
    Mono<Void> guardar(EventoClinico evento);
}
