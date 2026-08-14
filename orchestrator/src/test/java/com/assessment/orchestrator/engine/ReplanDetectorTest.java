package com.assessment.orchestrator.engine;

import com.assessment.orchestrator.graph.AgentType;
import com.assessment.orchestrator.graph.Dag;
import com.assessment.orchestrator.graph.ImpactLevel;
import com.assessment.orchestrator.graph.Node;
import com.assessment.orchestrator.graph.RetryPolicy;
import com.assessment.orchestrator.journal.AuditEvent;
import com.assessment.orchestrator.journal.EventType;
import com.assessment.orchestrator.journal.JournalReader;
import com.assessment.orchestrator.journal.JournalWriter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReplanDetectorTest {

    @TempDir
    Path tempDir;

    private static Node node(String id, Set<String> dependsOn) {
        return new Node(id, AgentType.IMPLEMENTATION, dependsOn, List.of(), List.of(),
                new RetryPolicy(1, 0L, false), false, ImpactLevel.LOW);
    }

    @Test
    void detectAndMark_whenOutputHashChanged_marksTransitiveDownstreamNodesStale() throws IOException {
        Dag dag = new Dag("s", Map.of(
                "a", node("a", Set.of()),
                "b", node("b", Set.of("a")),
                "c", node("c", Set.of("b")),
                "d", node("d", Set.of())
        ));
        Path journalPath = tempDir.resolve("run.jsonl");

        Set<String> stale;
        try (JournalWriter writer = new JournalWriter(journalPath)) {
            ReplanDetector detector = new ReplanDetector(dag, writer);
            stale = detector.detectAndMark("r1", "a", "new-hash", Map.of("a", "old-hash"));
        }

        assertEquals(Set.of("b", "c"), stale);

        List<AuditEvent> events = new JournalReader(journalPath).readAll();
        assertEquals(1, events.stream().filter(e -> e.type() == EventType.REPLAN_TRIGGERED).count());
        long staleEvents = events.stream().filter(e -> e.type() == EventType.NODE_MARKED_STALE).count();
        assertEquals(2, staleEvents);
        assertTrue(events.stream().anyMatch(e -> e.type() == EventType.NODE_MARKED_STALE && "b".equals(e.nodeId())));
        assertTrue(events.stream().anyMatch(e -> e.type() == EventType.NODE_MARKED_STALE && "c".equals(e.nodeId())));
        assertTrue(events.stream().noneMatch(e -> e.type() == EventType.NODE_MARKED_STALE && "d".equals(e.nodeId())));
    }

    @Test
    void detectAndMark_whenOutputHashUnchanged_doesNothing() throws IOException {
        Dag dag = new Dag("s", Map.of(
                "a", node("a", Set.of()),
                "b", node("b", Set.of("a"))
        ));
        Path journalPath = tempDir.resolve("run.jsonl");

        Set<String> stale;
        try (JournalWriter writer = new JournalWriter(journalPath)) {
            ReplanDetector detector = new ReplanDetector(dag, writer);
            stale = detector.detectAndMark("r1", "a", "same-hash", Map.of("a", "same-hash"));
        }

        assertEquals(Set.of(), stale);
        List<AuditEvent> events = new JournalReader(journalPath).readAll();
        assertEquals(0, events.size());
    }
}
