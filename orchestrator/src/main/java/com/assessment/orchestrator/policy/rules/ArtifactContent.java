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
 * policies.yaml's {@code appliesTo}), which live under {@code generated/<runId>/}
 * — a run-artifact directory outside the real {@code target-app/} build, so
 * incomplete generation can never break it, scoped by run so two runs of the
 * same scenario never collide. {@code generatedRoot} here is that run-scoped
 * directory (e.g. {@code generated/<runId>}), matching how {@code PolicyEngine}
 * is constructed fresh per run — see {@code Main.executeRun}. An artifact's
 * declared path carries the full {@code generated/<runId>/} prefix (written
 * that way by {@code AbstractLlmAgent}); since {@code generatedRoot}'s own
 * file name is that same {@code runId} by construction, stripping it
 * alongside the literal {@code generated/} prefix — or just the bare prefix,
 * for artifacts that predate per-run scoping — always lands on the right
 * file.
 */
final class ArtifactContent {

    private static final String GENERATED_PREFIX = "generated/";

    private ArtifactContent() {
    }

    /** @return the artifact's file content, or {@code null} if nothing has been written there. */
    static String read(Path generatedRoot, Artifact artifact) {
        String path = artifact.path();
        String runScopedPrefix = GENERATED_PREFIX + generatedRoot.getFileName() + "/";
        String relative;
        if (path.startsWith(runScopedPrefix)) {
            relative = path.substring(runScopedPrefix.length());
        } else if (path.startsWith(GENERATED_PREFIX)) {
            relative = path.substring(GENERATED_PREFIX.length());
        } else {
            relative = path;
        }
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
