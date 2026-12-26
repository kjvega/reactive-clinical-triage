package com.vidacruz.triage.application;

import com.vidacruz.triage.domain.ClinicalEvent;
import reactor.core.publisher.Mono;

public interface ClinicalEventRepository {

    /** Guarda la entrada de auditoría y deja el mensaje pendiente de publicar. */
    Mono<Void> save(ClinicalEvent event);
}
