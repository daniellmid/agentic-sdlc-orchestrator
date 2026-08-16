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

class TestAgentTest {

    @TempDir
    Path targetAppRoot;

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
        return new Node(id, AgentType.TEST, dependsOn, List.of(), List.of(),
                new RetryPolicy(1, 0L, false), false, ImpactLevel.LOW);
    }

    @Test
    void execute_whenLlmReturnsWellFormedEnvelope_parsesIntoAgentResultAndWritesTestUnderTargetApp()
            throws IOException {
        Files.createDirectories(targetAppRoot.resolve("src/main/java"));
        Files.writeString(targetAppRoot.resolve("src/main/java/UrlService.java"), "class UrlService {}");
        Artifact sourceArtifact =
                new Artifact("implementation", "code", "target-app/src/main/java/UrlService.java", "hash");
        RunContext ctx = new RunContext(Map.of("implementation", sourceArtifact), List.of());

        String json = """
                {
                  "artifacts": [{"path": "target-app/src/test/java/com/assessment/urlshortener/service/UrlServiceTest.java", \
                "kind": "test", "content": "class UrlServiceTest { void shorten_whenUrlIsValid_returnsCode() {} }"}],
                  "decisions": [{"question": "test framework", "choice": "JUnit 5 + Mockito", \
                "rationale": "house convention", "derivedFrom": []}],
                  "ambiguities": []
                }
                """;
        TestAgent agent = new TestAgent(new StubLlmClient(json), targetAppRoot);
        Node node = node("test", Set.of("implementation"));

        AgentResult result = agent.execute(node, ctx, 1);

        assertTrue(result.success());
        assertEquals(AgentType.TEST, agent.type());
        assertEquals(1, result.artifacts().size());
        assertTrue(Files.exists(targetAppRoot.resolve(
                "src/test/java/com/assessment/urlshortener/service/UrlServiceTest.java")));
    }
}
