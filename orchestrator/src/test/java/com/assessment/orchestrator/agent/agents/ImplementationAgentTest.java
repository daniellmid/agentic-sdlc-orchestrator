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

class ImplementationAgentTest {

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
        return new Node(id, AgentType.IMPLEMENTATION, dependsOn, List.of(), List.of(),
                new RetryPolicy(1, 0L, false), false, ImpactLevel.LOW);
    }

    @Test
    void execute_whenLlmReturnsWellFormedEnvelope_parsesIntoAgentResultAndWritesSourceUnderGenerated()
            throws IOException {
        Files.createDirectories(targetAppRoot.resolve("openapi"));
        Files.writeString(targetAppRoot.resolve("openapi/spec.yaml"), "openapi: 3.0.0");
        Artifact designArtifact = new Artifact("architecture", "openapi", "target-app/openapi/spec.yaml", "hash");
        RunContext ctx = new RunContext(Map.of("architecture", designArtifact), List.of());

        String json = """
                {
                  "artifacts": [{"path": "generated/src/main/java/com/assessment/urlshortener/service/UrlService.java", \
                "kind": "code", "content": "class UrlService {}"}],
                  "decisions": [{"question": "short code strategy", "choice": "SecureRandom Base62", \
                "rationale": "avoids enumeration", "derivedFrom": []}],
                  "ambiguities": []
                }
                """;
        ImplementationAgent agent = new ImplementationAgent(new StubLlmClient(json), targetAppRoot, generatedRoot);
        Node node = node("implementation", Set.of("architecture"));

        AgentResult result = agent.execute(node, ctx, 1, List.of(), "run-1");

        assertTrue(result.success());
        assertEquals(AgentType.IMPLEMENTATION, agent.type());
        assertEquals(1, result.artifacts().size());
        assertEquals("generated/run-1/src/main/java/com/assessment/urlshortener/service/UrlService.java",
                result.artifacts().get(0).path());
        assertTrue(Files.exists(generatedRoot.resolve(
                "run-1/src/main/java/com/assessment/urlshortener/service/UrlService.java")));
    }

    @Test
    void execute_whenTwoRunsUseTheSameScenario_writeToDifferentDirectoriesWithoutColliding() throws IOException {
        Files.createDirectories(targetAppRoot.resolve("openapi"));
        Files.writeString(targetAppRoot.resolve("openapi/spec.yaml"), "openapi: 3.0.0");
        Artifact designArtifact = new Artifact("architecture", "openapi", "target-app/openapi/spec.yaml", "hash");
        RunContext ctx = new RunContext(Map.of("architecture", designArtifact), List.of());
        String json = """
                {
                  "artifacts": [{"path": "generated/src/main/java/UrlService.java", \
                "kind": "code", "content": "class UrlService {}"}],
                  "decisions": [{"question": "short code strategy", "choice": "SecureRandom Base62", \
                "rationale": "avoids enumeration", "derivedFrom": []}],
                  "ambiguities": []
                }
                """;
        Node node = node("implementation", Set.of("architecture"));

        ImplementationAgent firstRunAgent =
                new ImplementationAgent(new StubLlmClient(json), targetAppRoot, generatedRoot);
        AgentResult firstResult = firstRunAgent.execute(node, ctx, 1, List.of(), "run-a");
        ImplementationAgent secondRunAgent =
                new ImplementationAgent(new StubLlmClient(json), targetAppRoot, generatedRoot);
        AgentResult secondResult = secondRunAgent.execute(node, ctx, 1, List.of(), "run-b");

        assertEquals("generated/run-a/src/main/java/UrlService.java", firstResult.artifacts().get(0).path());
        assertEquals("generated/run-b/src/main/java/UrlService.java", secondResult.artifacts().get(0).path());
        assertTrue(Files.exists(generatedRoot.resolve("run-a/src/main/java/UrlService.java")));
        assertTrue(Files.exists(generatedRoot.resolve("run-b/src/main/java/UrlService.java")));
    }
}
