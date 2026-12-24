package com.vidacruz.triage.application;

import com.vidacruz.triage.domain.ClinicalEvent;
import reactor.core.publisher.Mono;

public interface ClinicalEventRepository {

    /** Stores the audit entry and leaves the message pending to be published. */
    Mono<Void> save(ClinicalEvent event);
}
