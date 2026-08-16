package com.assessment.orchestrator.cli;

import com.assessment.orchestrator.journal.AuditEvent;
import com.assessment.orchestrator.journal.EventType;
import com.assessment.orchestrator.journal.JournalReader;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MainTest {

    @Test
    void run_whenSubcommandIsUnknown_exitsNonZeroWithUsage() {
        ByteArrayOutputStream captured = new ByteArrayOutputStream();
        PrintStream out = new PrintStream(captured, true, StandardCharsets.UTF_8);

        int exitCode = Main.run(new String[]{"bogus"}, out);

        assertNotEquals(0, exitCode);
        assertTrue(captured.toString(StandardCharsets.UTF_8).toLowerCase().contains("usage"));
    }

    @Test
    void run_whenNoArgsGiven_exitsNonZeroWithUsage() {
        ByteArrayOutputStream captured = new ByteArrayOutputStream();
        PrintStream out = new PrintStream(captured, true, StandardCharsets.UTF_8);

        int exitCode = Main.run(new String[]{}, out);

        assertNotEquals(0, exitCode);
        assertTrue(captured.toString(StandardCharsets.UTF_8).toLowerCase().contains("usage"));
    }

    /**
     * Relies on ANTHROPIC_API_KEY being absent from the test process's
     * environment — the default for this repo (see .env, gitignored, never
     * loaded by Gradle). That absence is exactly the failure mode this test
     * targets: {@code ClaudeClient}'s constructor throwing before the run
     * ever reaches the executor.
     */
    @Test
    void run_whenClientConstructionFailsDueToMissingApiKey_journalsRunStartedThenRunFailed() throws IOException {
        ByteArrayOutputStream captured = new ByteArrayOutputStream();
        PrintStream out = new PrintStream(captured, true, StandardCharsets.UTF_8);

        int exitCode = Main.run(new String[]{"run", "--scenario", "greenfield"}, out);

        String stdout = captured.toString(StandardCharsets.UTF_8);
        Matcher matcher = Pattern.compile("Starting run (\\S+)").matcher(stdout);
        assertTrue(matcher.find(), "expected a 'Starting run <id>' line in stdout, got: " + stdout);
        String runId = matcher.group(1);
        Path runDir = Path.of("runs", runId);

        try {
            assertNotEquals(0, exitCode);

            List<AuditEvent> events = new JournalReader(runDir.resolve("run.jsonl")).readAll();

            assertEquals(2, events.size());
            assertEquals(EventType.RUN_STARTED, events.get(0).type());
            assertEquals(EventType.RUN_FAILED, events.get(1).type());
        } finally {
            deleteRecursively(runDir);
        }
    }

    private static void deleteRecursively(Path dir) throws IOException {
        if (!Files.exists(dir)) {
            return;
        }
        try (var paths = Files.walk(dir)) {
            paths.sorted(Comparator.reverseOrder())
                    .forEach(path -> {
                        try {
                            Files.delete(path);
                        } catch (IOException e) {
                            throw new UncheckedIOException(e);
                        }
                    });
        }
    }
}
