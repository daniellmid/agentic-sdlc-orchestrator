package com.assessment.orchestrator.agent.agents;

import com.assessment.orchestrator.OrchestrationException;
import com.assessment.orchestrator.agent.Agent;
import com.assessment.orchestrator.agent.AgentResult;
import com.assessment.orchestrator.graph.Node;
import com.assessment.orchestrator.llm.LlmClient;
import com.assessment.orchestrator.llm.PromptSanitizer;
import com.assessment.orchestrator.state.Artifact;
import com.assessment.orchestrator.state.Decision;
import com.assessment.orchestrator.state.RunContext;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.List;

/**
 * Shared plumbing for the five DESIGN.md §5 agents: build a system prompt
 * describing the agent's role and output contract, sanitize upstream text
 * into the user turn only, call the model, strip markdown fences, and parse
 * the JSON envelope into an {@link AgentResult}. Concrete agents supply the
 * role-specific system prompt and (for {@code RequirementsAgent} only) the
 * raw input text; every other agent's input is its upstream nodes' artifact
 * content, resolved through {@code node.dependsOn()} against
 * {@code RunContext.artifacts()}.
 *
 * <p>Artifact paths in the JSON envelope are expected as full repo-relative
 * paths, matching what policy rules like CHG-002 check. Two roots exist:
 * {@code target-app/} for documentation-only artifacts (Requirements,
 * Architecture, ReleaseReadiness) and {@code generated/} for compiled
 * source (Implementation, Test) — {@code generated/} is a run artifact
 * directory, never wired into the Gradle build, so an incomplete or
 * inconsistent generation can never break {@code target-app/}'s real
 * compile. Each concrete agent declares which root it writes to via
 * {@code writesToGenerated}; reads resolve either prefix generically, since
 * an agent may depend on artifacts from either kind of upstream node (e.g.
 * ReleaseReadiness reads Implementation's {@code generated/} source but
 * writes its own README under {@code target-app/}). Resolution strips the
 * matching prefix and resolves the remainder against the corresponding
 * root, with a containment check against path traversal, since the content
 * being written originates from an LLM response.
 */
abstract class AbstractLlmAgent implements Agent {

    private static final String TARGET_APP_PREFIX = "target-app/";
    private static final String GENERATED_PREFIX = "generated/";

    // A truncated response broke JSON parsing on the first live run (ArchitectureAgent,
    // cut off mid-object). Keeping output small is cheaper insurance than raising
    // max_tokens alone — a 8192-token cap still truncates an agent determined to write
    // an exhaustive artifact.
    private static final String OUTPUT_DISCIPLINE = """
            Keep your response concise. Cap each artifact at roughly 100 lines — prefer a
            focused, high-signal artifact over an exhaustive one. Return at most 2 artifacts.
            """;

    private static final String TARGET_STACK = """
            The target application is Java 17 with Spring Boot 3.x, Gradle, and H2. Do not
            propose or discuss other languages, frameworks, or stacks.
            """;

    private static final String JSON_CONTRACT_TEMPLATE = """
            Respond with ONLY a single JSON object — no prose, no markdown fences — of this exact shape:
            {
              "artifacts": [{"path": "%1$s...", "kind": "...", "content": "..."}],
              "decisions": [{"question": "...", "choice": "...", "rationale": "...", "derivedFrom": ["..."]}],
              "ambiguities": ["..."]
            }
            Every artifact path must be under %1$s. Include at least one decision with a rationale.
            When a decision builds on an upstream decision cited below, list its decisionId in derivedFrom.
            """;

    private final LlmClient llmClient;
    private final Path targetAppRoot;
    private final Path generatedRoot;
    private final String outputPrefix;
    private final Path outputRoot;
    private final ObjectMapper mapper = new ObjectMapper();

    /**
     * @param writesToGenerated true for Implementation/Test, whose artifacts are
     *                          compiled source and must land in {@code generated/},
     *                          never in the real {@code target-app/} build tree;
     *                          false for Requirements/Architecture/ReleaseReadiness,
     *                          whose documentation artifacts stay under {@code target-app/}.
     */
    protected AbstractLlmAgent(LlmClient llmClient, Path targetAppRoot, Path generatedRoot,
                                boolean writesToGenerated) {
        this.llmClient = llmClient;
        this.targetAppRoot = targetAppRoot;
        this.generatedRoot = generatedRoot;
        this.outputPrefix = writesToGenerated ? GENERATED_PREFIX : TARGET_APP_PREFIX;
        this.outputRoot = writesToGenerated ? generatedRoot : targetAppRoot;
    }

    /** Role description only — {@link #JSON_CONTRACT} is appended automatically. */
    protected abstract String rolePrompt();

    /**
     * The untrusted text for the user turn. Default: every {@code node.dependsOn()}
     * artifact's file content, plus a summary of upstream decisions the model
     * can cite in {@code derivedFrom}. {@code RequirementsAgent} overrides this
     * with its constructor-injected raw requirement text.
     */
    protected String inputText(Node node, RunContext ctx) {
        StringBuilder text = new StringBuilder();
        for (String depId : node.dependsOn()) {
            Artifact artifact = ctx.artifacts().get(depId);
            if (artifact == null) {
                continue;
            }
            text.append("=== ").append(depId).append(" (").append(artifact.path()).append(") ===\n")
                    .append(readArtifact(artifact)).append("\n\n");
        }
        if (!ctx.decisions().isEmpty()) {
            text.append("=== Upstream decisions (cite by decisionId in derivedFrom) ===\n");
            for (Decision decision : ctx.decisions()) {
                text.append(decision.decisionId()).append(": ").append(decision.question())
                        .append(" -> ").append(decision.choice()).append("\n");
            }
        }
        return text.toString();
    }

    @Override
    public final AgentResult execute(Node node, RunContext ctx, int attempt, List<String> priorViolationMessages) {
        String system = rolePrompt() + "\n\n" + TARGET_STACK + "\n\n" + OUTPUT_DISCIPLINE + "\n\n" + jsonContract();
        String input = inputText(node, ctx);
        if (!priorViolationMessages.isEmpty()) {
            input += "\n\n" + correctionBlock(priorViolationMessages);
        }
        String user = PromptSanitizer.delimitUserContent(input);
        // A retry (attempt > 1) bypasses the cache — replaying a previously-failed
        // response would make the retry unwinnable.
        String rawOutput = llmClient.complete(system, user, attempt > 1);
        return parseEnvelope(node, rawOutput);
    }

    private String jsonContract() {
        return JSON_CONTRACT_TEMPLATE.formatted(outputPrefix);
    }

    private static String correctionBlock(List<String> priorViolationMessages) {
        StringBuilder block = new StringBuilder(
                "=== Your previous attempt was rejected for these policy violations — fix them ===\n");
        for (String message : priorViolationMessages) {
            block.append("- ").append(message).append('\n');
        }
        return block.toString();
    }

    private AgentResult parseEnvelope(Node node, String rawOutput) {
        JsonNode root;
        try {
            root = mapper.readTree(stripMarkdownFences(rawOutput));
        } catch (IOException e) {
            throw new OrchestrationException(
                    "Malformed JSON envelope from LLM for node " + node.id() + ": " + rawOutput, e);
        }

        List<Artifact> artifacts = new ArrayList<>();
        for (JsonNode artifactNode : root.path("artifacts")) {
            artifacts.add(writeArtifact(node, artifactNode));
        }

        List<Decision> decisions = new ArrayList<>();
        int index = 0;
        for (JsonNode decisionNode : root.path("decisions")) {
            List<String> derivedFrom = new ArrayList<>();
            for (JsonNode ref : decisionNode.path("derivedFrom")) {
                derivedFrom.add(ref.asText());
            }
            decisions.add(new Decision(
                    node.id() + "-decision-" + index,
                    node.id(),
                    decisionNode.path("question").asText(),
                    decisionNode.path("choice").asText(),
                    decisionNode.path("rationale").asText(),
                    derivedFrom));
            index++;
        }

        List<String> ambiguities = new ArrayList<>();
        for (JsonNode ambiguityNode : root.path("ambiguities")) {
            ambiguities.add(ambiguityNode.asText());
        }

        return new AgentResult(true, artifacts, decisions, ambiguities, rawOutput);
    }

    private Artifact writeArtifact(Node node, JsonNode artifactNode) {
        String path = artifactNode.path("path").asText();
        String kind = artifactNode.path("kind").asText();
        String content = artifactNode.path("content").asText();

        String relative = path.startsWith(outputPrefix) ? path.substring(outputPrefix.length()) : path;
        Path resolved = outputRoot.resolve(relative).normalize();
        if (!resolved.startsWith(outputRoot.normalize())) {
            throw new OrchestrationException("Artifact path escapes " + outputPrefix + ": " + path);
        }
        try {
            Files.createDirectories(resolved.getParent());
            Files.writeString(resolved, content, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new OrchestrationException("Failed to write artifact " + path, e);
        }

        return new Artifact(node.id(), kind, path, sha256Hex(content));
    }

    private String readArtifact(Artifact artifact) {
        String path = artifact.path();
        Path root;
        String relative;
        if (path.startsWith(GENERATED_PREFIX)) {
            root = generatedRoot;
            relative = path.substring(GENERATED_PREFIX.length());
        } else if (path.startsWith(TARGET_APP_PREFIX)) {
            root = targetAppRoot;
            relative = path.substring(TARGET_APP_PREFIX.length());
        } else {
            root = targetAppRoot;
            relative = path;
        }
        try {
            return Files.readString(root.resolve(relative), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new OrchestrationException("Failed to read upstream artifact " + path, e);
        }
    }

    private static String stripMarkdownFences(String raw) {
        String trimmed = raw.trim();
        if (trimmed.startsWith("```")) {
            int firstNewline = trimmed.indexOf('\n');
            int lastFence = trimmed.lastIndexOf("```");
            if (firstNewline != -1 && lastFence > firstNewline) {
                return trimmed.substring(firstNewline + 1, lastFence).trim();
            }
        }
        return trimmed;
    }

    private static String sha256Hex(String content) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(content.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new OrchestrationException("SHA-256 is not available", e);
        }
    }
}
