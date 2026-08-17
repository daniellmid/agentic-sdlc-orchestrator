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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TestAgentTest {

    @TempDir
    Path targetAppRoot;

    @TempDir
    Path generatedRoot;

    private static final class StubLlmClient implements LlmClient {
        private final String response;
        String lastSystem;
        String lastUser;

        StubLlmClient(String response) {
            this.response = response;
        }

        @Override
        public String complete(String system, String user) {
            this.lastSystem = system;
            this.lastUser = user;
            return response;
        }
    }

    private static Node node(String id, Set<String> dependsOn) {
        return new Node(id, AgentType.TEST, dependsOn, List.of(), List.of(),
                new RetryPolicy(1, 0L, false), false, ImpactLevel.LOW);
    }

    @Test
    void execute_whenLlmReturnsWellFormedEnvelope_parsesIntoAgentResultAndWritesTestUnderGenerated()
            throws IOException {
        Files.createDirectories(generatedRoot.resolve("run-1/src/main/java"));
        Files.writeString(generatedRoot.resolve("run-1/src/main/java/UrlService.java"), "class UrlService {}");
        Artifact sourceArtifact =
                new Artifact("implementation", "code", "generated/run-1/src/main/java/UrlService.java", "hash");
        RunContext ctx = new RunContext(Map.of("implementation", sourceArtifact), List.of());

        String json = """
                {
                  "artifacts": [{"path": "generated/src/test/java/com/assessment/urlshortener/service/UrlServiceTest.java", \
                "kind": "test", "content": "class UrlServiceTest { void shorten_whenUrlIsValid_returnsCode() {} }"}],
                  "decisions": [{"question": "test framework", "choice": "JUnit 5 + Mockito", \
                "rationale": "house convention", "derivedFrom": []}],
                  "ambiguities": []
                }
                """;
        TestAgent agent = new TestAgent(new StubLlmClient(json), targetAppRoot, generatedRoot);
        Node node = node("test", Set.of("implementation"));

        AgentResult result = agent.execute(node, ctx, 1, List.of(), "run-1");

        assertTrue(result.success());
        assertEquals(AgentType.TEST, agent.type());
        assertEquals(1, result.artifacts().size());
        assertTrue(Files.exists(generatedRoot.resolve(
                "run-1/src/test/java/com/assessment/urlshortener/service/UrlServiceTest.java")));
    }

    @Test
    void execute_whenRetryingWithPriorViolations_includesThemInTheUserTurn() {
        StubLlmClient llm = new StubLlmClient("{\"artifacts\": [], \"decisions\": [], \"ambiguities\": []}");
        TestAgent agent = new TestAgent(llm, targetAppRoot, generatedRoot);
        Node node = node("test", Set.of());
        String violationMessage = "CONV-004: test methods must be named methodName_stateUnderTest_expectedBehavior";

        agent.execute(node, new RunContext(Map.of(), List.of()), 2, List.of(violationMessage), "run-1");

        assertFalse(llm.lastSystem.contains(violationMessage));
        assertTrue(llm.lastUser.contains(violationMessage));
        assertTrue(llm.lastUser.contains("previous attempt was rejected"));
    }
}
