package com.assessment.orchestrator.journal;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.assessment.orchestrator.OrchestrationException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Streams {@link AuditEvent}s from {@code run.jsonl} in seq order. */
public final class JournalReader {

    private final Path path;
    private final ObjectMapper mapper;

    public JournalReader(Path path) {
        this.path = path;
        this.mapper = JournalJson.newMapper();
    }

    /** Returns all events in the file, in the order they appear (append order == seq order). */
    public List<AuditEvent> readAll() {
        if (!Files.exists(path)) {
            return List.of();
        }
        List<AuditEvent> events = new ArrayList<>();
        try {
            for (String line : Files.readAllLines(path)) {
                if (line.isBlank()) {
                    continue;
                }
                events.add(mapper.readValue(line, AuditEvent.class));
            }
        } catch (IOException e) {
            throw new OrchestrationException("Failed to read journal at " + path, e);
        }
        return events;
    }
}
