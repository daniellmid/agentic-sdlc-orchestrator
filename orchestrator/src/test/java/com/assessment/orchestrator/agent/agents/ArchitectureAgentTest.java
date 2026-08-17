package com.assessment.orchestrator.agent.agents;

import com.assessment.orchestrator.OrchestrationException;
import com.assessment.orchestrator.agent.AgentResult;
import com.assessment.orchestrator.graph.AgentType;
import com.assessment.orchestrator.graph.ImpactLevel;
import com.assessment.orchestrator.graph.Node;
import com.assessment.orchestrator.graph.RetryPolicy;
import com.assessment.orchestrator.llm.LlmClient;
import com.assessment.orchestrator.state.Artifact;
import com.assessment.orchestrator.state.Decision;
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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ArchitectureAgentTest {

    @TempDir
    Path targetAppRoot;

    @TempDir
    Path generatedRoot;

    private static final class CapturingLlmClient implements LlmClient {
        String lastUser;
        private final String response;

        CapturingLlmClient(String response) {
            this.response = response;
        }

        @Override
        public String complete(String system, String user) {
            this.lastUser = user;
            return response;
        }
    }

    private static Node node(String id, Set<String> dependsOn) {
        return new Node(id, AgentType.ARCHITECTURE, dependsOn, List.of(), List.of(),
                new RetryPolicy(1, 0L, false), false, ImpactLevel.LOW);
    }

    private RunContext seededContext() throws IOException {
        Files.createDirectories(generatedRoot.resolve("run-1/docs"));
        Files.writeString(generatedRoot.resolve("run-1/docs/requirements.md"), "Shorten URLs. Redirect. Stats.");
        Artifact requirementsArtifact =
                new Artifact("requirements", "spec", "generated/run-1/docs/requirements.md", "hash");
        Decision upstreamDecision = new Decision("requirements-decision-0", "requirements",
                "scope", "shorten+redirect+stats", "matches brief", List.of());
        return new RunContext(Map.of("requirements", requirementsArtifact), List.of(upstreamDecision));
    }

    @Test
    void execute_whenLlmReturnsWellFormedEnvelope_parsesIntoAgentResult() throws IOException {
        String json = """
                {
                  "artifacts": [{"path": "generated/openapi.yaml", "kind": "openapi", "content": "openapi: 3.0.0"}],
                  "decisions": [{"question": "key encoding", "choice": "Base62", "rationale": "natural key", \
                "derivedFrom": ["requirements-decision-0"]}],
                  "ambiguities": []
                }
                """;
        CapturingLlmClient llm = new CapturingLlmClient(json);
        ArchitectureAgent agent = new ArchitectureAgent(llm, targetAppRoot, generatedRoot);
        Node node = node("architecture", Set.of("requirements"));

        AgentResult result = agent.execute(node, seededContext(), 1, List.of(), "run-1");

        assertTrue(result.success());
        assertEquals(AgentType.ARCHITECTURE, agent.type());
        assertEquals(1, result.artifacts().size());
        assertEquals("generated/run-1/openapi.yaml", result.artifacts().get(0).path());
        assertTrue(Files.exists(generatedRoot.resolve("run-1/openapi.yaml")));
    }

    @Test
    void execute_whenLlmReturnsMalformedJson_throwsOrchestrationException() throws IOException {
        CapturingLlmClient llm = new CapturingLlmClient("{not valid json");
        ArchitectureAgent agent = new ArchitectureAgent(llm, targetAppRoot, generatedRoot);
        Node node = node("architecture", Set.of("requirements"));
        RunContext ctx = seededContext();

        assertThrows(OrchestrationException.class, () -> agent.execute(node, ctx, 1, List.of(), "run-1"));
    }

    @Test
    void execute_whenBuildingOnUpstreamDecision_recordsDerivedFromPointingAtUpstreamId() throws IOException {
        String json = """
                {
                  "artifacts": [{"path": "generated/openapi.yaml", "kind": "openapi", "content": "openapi: 3.0.0"}],
                  "decisions": [{"question": "key encoding", "choice": "Base62", "rationale": "natural key per scope", \
                "derivedFrom": ["requirements-decision-0"]}],
                  "ambiguities": []
                }
                """;
        CapturingLlmClient llm = new CapturingLlmClient(json);
        ArchitectureAgent agent = new ArchitectureAgent(llm, targetAppRoot, generatedRoot);
        Node node = node("architecture", Set.of("requirements"));
        RunContext ctx = seededContext();

        AgentResult result = agent.execute(node, ctx, 1, List.of(), "run-1");

        assertEquals(1, result.decisions().size());
        Decision decision = result.decisions().get(0);
        assertEquals(List.of("requirements-decision-0"), decision.derivedFrom());
        assertTrue(llm.lastUser.contains("requirements-decision-0"));
    }
}
