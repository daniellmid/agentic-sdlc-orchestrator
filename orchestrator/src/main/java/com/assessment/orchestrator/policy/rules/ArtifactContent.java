package com.assessment.orchestrator.policy.rules;

import com.assessment.orchestrator.OrchestrationException;
import com.assessment.orchestrator.state.Artifact;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Reads an artifact's actual file content off disk. {@code AgentResult.rawOutput}
 * is the raw JSON envelope the model returned — inside it, newlines in a
 * "content" field are JSON-escaped as literal {@code \n} characters, not real
 * line breaks, so a multiline regex with {@code (?m)^} anchors can never
 * match against it. The file on disk has real newlines; that's what content
 * rules must scan.
 */
final class ArtifactContent {

    private static final String TARGET_APP_PREFIX = "target-app/";

    private ArtifactContent() {
    }

    /** @return the artifact's file content, or {@code null} if nothing has been written there. */
    static String read(Path targetAppRoot, Artifact artifact) {
        String path = artifact.path();
        String relative = path.startsWith(TARGET_APP_PREFIX) ? path.substring(TARGET_APP_PREFIX.length()) : path;
        Path resolved = targetAppRoot.resolve(relative);
        if (!Files.exists(resolved)) {
            return null;
        }
        try {
            return Files.readString(resolved, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new OrchestrationException("Failed to read artifact content at " + resolved, e);
        }
    }
}
