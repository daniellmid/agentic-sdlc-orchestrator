package com.assessment.orchestrator.journal;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class JournalReaderTest {

    @TempDir
    Path tempDir;

    @Test
    void readAll_whenFileHasEvents_returnsThemInSeqOrder() throws IOException {
        Path journal = tempDir.resolve("run.jsonl");
        Files.writeString(journal, String.join("\n",
                "{\"seq\":1,\"runId\":\"r1\",\"ts\":\"2026-08-13T00:00:00Z\",\"nodeId\":\"n1\",\"type\":\"RUN_STARTED\",\"attempt\":0,\"actor\":\"SYSTEM\",\"detail\":\"start\",\"payloadHash\":null}",
                "{\"seq\":2,\"runId\":\"r1\",\"ts\":\"2026-08-13T00:00:01Z\",\"nodeId\":\"n1\",\"type\":\"NODE_STARTED\",\"attempt\":1,\"actor\":\"AGENT\",\"detail\":\"go\",\"payloadHash\":null}"
        ) + "\n");

        JournalReader reader = new JournalReader(journal);
        List<AuditEvent> events = reader.readAll();

        assertEquals(2, events.size());
        assertEquals(1, events.get(0).seq());
        assertEquals(2, events.get(1).seq());
        assertEquals(EventType.RUN_STARTED, events.get(0).type());
        assertEquals(EventType.NODE_STARTED, events.get(1).type());
    }
}
