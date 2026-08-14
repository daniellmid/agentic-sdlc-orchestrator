package com.assessment.orchestrator.journal;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.assessment.orchestrator.OrchestrationException;

import java.io.BufferedWriter;
import java.io.Closeable;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Appends {@link AuditEvent}s to {@code run.jsonl}, one JSON object per line.
 * Opens with {@code CREATE} + {@code APPEND} only — never {@code TRUNCATE_EXISTING}.
 * The journal is append-only; nothing rewrites it.
 */
public final class JournalWriter implements Closeable {

    private final Path path;
    private final ObjectMapper mapper;
    private final BufferedWriter out;
    private final AtomicLong seq;

    public JournalWriter(Path path) {
        this.path = path;
        this.mapper = JournalJson.newMapper();
        this.seq = new AtomicLong(lastSeq(path));
        try {
            this.out = Files.newBufferedWriter(
                    path,
                    StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE,
                    StandardOpenOption.APPEND);
        } catch (IOException e) {
            throw new OrchestrationException("Failed to open journal at " + path, e);
        }
    }

    private static long lastSeq(Path path) {
        return new JournalReader(path).readAll().stream()
                .mapToLong(AuditEvent::seq)
                .max()
                .orElse(0L);
    }

    /** Assigns the next monotonic seq, appends the event as one JSON line, and returns it. */
    public synchronized AuditEvent append(
            String runId, String nodeId, EventType type, int attempt, Actor actor,
            String detail, String payloadHash) {
        AuditEvent event = new AuditEvent(
                seq.incrementAndGet(), runId, Instant.now(), nodeId, type, attempt, actor, detail, payloadHash);
        try {
            out.write(mapper.writeValueAsString(event));
            out.newLine();
            out.flush();
        } catch (IOException e) {
            throw new OrchestrationException("Failed to append to journal at " + path, e);
        }
        return event;
    }

    @Override
    public synchronized void close() throws IOException {
        out.close();
    }
}
