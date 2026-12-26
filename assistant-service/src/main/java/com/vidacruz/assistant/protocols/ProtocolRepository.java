package com.vidacruz.assistant.protocols;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;

/** Usa R2DBC porque el almacén de pgvector que trae Spring AI depende de JDBC, que es bloqueante. */
@Repository
class ProtocolRepository {

    private final DatabaseClient database;

    ProtocolRepository(DatabaseClient database) {
        this.database = database;
    }

    Mono<Set<String>> fingerprints() {
        return database.sql("SELECT fingerprint FROM protocol_sections")
                .mapValue(String.class)
                .all()
                .collect(Collectors.toSet());
    }

    Mono<Void> save(ProtocolSection section, String fingerprint, float[] embedding) {
        return database.sql("""
                        INSERT INTO protocol_sections (protocol, section, title, content, fingerprint, embedding)
                        VALUES (:protocol, :section, :title, :content, :fingerprint, CAST(:embedding AS vector))
                        ON CONFLICT (protocol, section) DO UPDATE
                        SET title = excluded.title, content = excluded.content,
                            fingerprint = excluded.fingerprint, embedding = excluded.embedding
                        """)
                .bind("protocol", section.protocol())
                .bind("section", section.section())
                .bind("title", section.title())
                .bind("content", section.content())
                .bind("fingerprint", fingerprint)
                .bind("embedding", Arrays.toString(embedding))
                .then();
    }

    Mono<Void> deleteAllExcept(Set<String> fingerprints) {
        return database.sql("DELETE FROM protocol_sections WHERE fingerprint NOT IN (:fingerprints)")
                .bind("fingerprints", fingerprints)
                .then();
    }

    /** Búsqueda exacta por similitud coseno: un índice aproximado solo compensa con miles de secciones. */
    Mono<List<ProtocolSection>> findSimilar(float[] question, double minSimilarity, int limit) {
        return database.sql("""
                        SELECT protocol, title, section, content
                        FROM (SELECT *, 1 - (embedding <=> CAST(:question AS vector)) AS similarity
                              FROM protocol_sections) AS compared
                        WHERE similarity >= :minSimilarity
                        ORDER BY similarity DESC
                        LIMIT :limit
                        """)
                .bind("question", Arrays.toString(question))
                .bind("minSimilarity", minSimilarity)
                .bind("limit", limit)
                .mapProperties(ProtocolSection.class)
                .all()
                .collectList();
    }
}
