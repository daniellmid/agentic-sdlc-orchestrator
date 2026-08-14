package com.assessment.orchestrator.cli;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;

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
}
