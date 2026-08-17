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
 *
 * <p>Content rules only ever apply to IMPLEMENTATION/TEST artifacts (see
 * policies.yaml's {@code appliesTo}), which live under {@code generated/} —
 * a run-artifact directory outside the real {@code target-app/} build, so
 * incomplete generation can never break it.
 */
final class ArtifactContent {

    private static final String GENERATED_PREFIX = "generated/";

    private ArtifactContent() {
    }

    /** @return the artifact's file content, or {@code null} if nothing has been written there. */
    static String read(Path generatedRoot, Artifact artifact) {
        String path = artifact.path();
        String relative = path.startsWith(GENERATED_PREFIX) ? path.substring(GENERATED_PREFIX.length()) : path;
        Path resolved = generatedRoot.resolve(relative);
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
