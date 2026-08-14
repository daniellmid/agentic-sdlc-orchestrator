package com.assessment.orchestrator.agent;

import com.assessment.orchestrator.journal.AuditEvent;
import com.assessment.orchestrator.journal.EventType;
import com.assessment.orchestrator.journal.JournalReader;
import com.assessment.orchestrator.journal.JournalWriter;
import com.assessment.orchestrator.llm.LlmCallListener;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JournalingLlmCallListenerTest {

    @TempDir
    Path tempDir;

    @Test
    void onFallback_whenCalled_writesLlmFallbackEventWithWarnSeverity() throws IOException {
        Path journalPath = tempDir.resolve("run.jsonl");
        try (JournalWriter writer = new JournalWriter(journalPath)) {
            LlmCallListener listener = new JournalingLlmCallListener(writer, "r1");

            listener.onFallback("abc123", 3, "connection refused");
        }

        List<AuditEvent> events = new JournalReader(journalPath).readAll();
        assertEquals(1, events.size());
        AuditEvent event = events.get(0);
        assertEquals(EventType.LLM_FALLBACK, event.type());
        assertEquals(3, event.attempt());
        assertTrue(event.detail().contains("WARN"));
        assertTrue(event.detail().contains("abc123"));
    }

    @Test
    void onCacheHitAndOnFreshCall_whenCalled_writeNoAuditEvents() throws IOException {
        Path journalPath = tempDir.resolve("run.jsonl");
        try (JournalWriter writer = new JournalWriter(journalPath)) {
            LlmCallListener listener = new JournalingLlmCallListener(writer, "r1");

            listener.onCacheHit("abc123");
            listener.onFreshCall("abc123", 42L);
        }

        List<AuditEvent> events = new JournalReader(journalPath).readAll();
        assertEquals(0, events.size());
    }
}
