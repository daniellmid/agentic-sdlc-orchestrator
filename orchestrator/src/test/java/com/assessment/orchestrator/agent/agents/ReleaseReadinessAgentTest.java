package com.assessment.orchestrator.agent.agents;

import com.assessment.orchestrator.agent.AgentResult;
import com.assessment.orchestrator.graph.AgentType;
import com.assessment.orchestrator.graph.ImpactLevel;
import com.assessment.orchestrator.graph.Node;
import com.assessment.orchestrator.graph.RetryPolicy;
import com.assessment.orchestrator.llm.LlmClient;
import com.assessment.orchestrator.state.Artifact;
import com.assessment.orchestrator.state.RunContext;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReleaseReadinessAgentTest {

    @TempDir
    Path targetAppRoot;

    @TempDir
    Path generatedRoot;

    private static final class StubLlmClient implements LlmClient {
        private final String response;

        StubLlmClient(String response) {
            this.response = response;
        }

        @Override
        public String complete(String system, String user) {
            return response;
        }
    }

    private static Node node(String id, Set<String> dependsOn) {
        return new Node(id, AgentType.RELEASE_READINESS, dependsOn, List.of(), List.of(),
                new RetryPolicy(1, 0L, false), false, ImpactLevel.LOW);
    }

    @Test
    void execute_whenLlmReturnsWellFormedEnvelope_parsesIntoAgentResultAndWritesReadmeUnderGenerated()
            throws IOException {
        Files.createDirectories(generatedRoot.resolve("run-1/src/main/java"));
        Files.writeString(generatedRoot.resolve("run-1/src/main/java/UrlService.java"), "class UrlService {}");
        Artifact sourceArtifact =
                new Artifact("implementation", "code", "generated/run-1/src/main/java/UrlService.java", "hash");
        RunContext ctx = new RunContext(Map.of("implementation", sourceArtifact), List.of());

        String json = """
                {
                  "artifacts": [{"path": "generated/README.md", "kind": "docs", "content": "# URL Shortener"}],
                  "decisions": [{"question": "release blockers", "choice": "none outstanding", \
                "rationale": "all gates passed", "derivedFrom": []}],
                  "ambiguities": []
                }
                """;
        ReleaseReadinessAgent agent =
                new ReleaseReadinessAgent(new StubLlmClient(json), targetAppRoot, generatedRoot);
        Node node = node("release-readiness", Set.of("implementation"));

        AgentResult result = agent.execute(node, ctx, 1, List.of(), "run-1");

        assertTrue(result.success());
        assertEquals(AgentType.RELEASE_READINESS, agent.type());
        assertEquals(1, result.artifacts().size());
        assertEquals("generated/run-1/README.md", result.artifacts().get(0).path());
        assertTrue(Files.exists(generatedRoot.resolve("run-1/README.md")));
    }
}
