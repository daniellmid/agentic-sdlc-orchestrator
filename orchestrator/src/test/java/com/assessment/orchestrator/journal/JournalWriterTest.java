package com.assessment.orchestrator.journal;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class JournalWriterTest {

    @TempDir
    Path tempDir;

    @Test
    void append_whenFileAlreadyHasEvents_doesNotTruncateExistingContent() throws IOException {
        Path journal = tempDir.resolve("run.jsonl");
        try (JournalWriter first = new JournalWriter(journal)) {
            first.append("r1", "n1", EventType.RUN_STARTED, 0, Actor.SYSTEM, "start", null);
        }

        try (JournalWriter second = new JournalWriter(journal)) {
            second.append("r1", "n2", EventType.NODE_STARTED, 1, Actor.AGENT, "go", null);
        }

        List<AuditEvent> events = new JournalReader(journal).readAll();
        assertEquals(2, events.size());
        assertEquals("n1", events.get(0).nodeId());
        assertEquals("n2", events.get(1).nodeId());
    }

    @Test
    void append_calledMultipleTimes_assignsMonotonicallyIncreasingSeq() throws IOException {
        Path journal = tempDir.resolve("run.jsonl");
        try (JournalWriter writer = new JournalWriter(journal)) {
            AuditEvent e1 = writer.append("r1", "n1", EventType.RUN_STARTED, 0, Actor.SYSTEM, "start", null);
            AuditEvent e2 = writer.append("r1", "n1", EventType.NODE_STARTED, 1, Actor.AGENT, "go", null);
            AuditEvent e3 = writer.append("r1", "n1", EventType.NODE_PASSED, 1, Actor.AGENT, "done", null);

            assertEquals(1L, e1.seq());
            assertEquals(2L, e2.seq());
            assertEquals(3L, e3.seq());
        }
    }
}
