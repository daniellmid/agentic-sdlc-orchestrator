package com.assessment.orchestrator.policy;

import com.assessment.orchestrator.OrchestrationException;
import com.assessment.orchestrator.agent.AgentResult;
import com.assessment.orchestrator.graph.AgentType;
import com.assessment.orchestrator.graph.ImpactLevel;
import com.assessment.orchestrator.graph.Node;
import com.assessment.orchestrator.graph.RetryPolicy;
import com.assessment.orchestrator.state.Artifact;
import com.assessment.orchestrator.state.RunContext;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PolicyEngineTest {

    private static final Path POLICIES_YAML =
            Path.of("src", "main", "resources", "policies.yaml");

    @TempDir
    Path targetAppRoot;

    private static Node node(String id) {
        return new Node(id, AgentType.IMPLEMENTATION, Set.of(), List.of(), List.of(),
                new RetryPolicy(1, 0L, false), false, ImpactLevel.LOW);
    }

    @Test
    void evaluate_whenRuleScopedToTargetApp_doesNotFireOnOrchestratorSource() {
        PolicyEngine engine = PolicyEngine.loadFromYaml(POLICIES_YAML, targetAppRoot);
        AgentResult result = new AgentResult(true,
                List.of(new Artifact("impl", "code",
                        "orchestrator/src/main/java/com/assessment/orchestrator/engine/Foo.java", "hash")),
                List.of(), List.of(),
                "class Foo { void save() { /* no DestinationValidator here */ } }");

        List<PolicyViolation> violations = engine.evaluate(node("impl"), new RunContext(Map.of(), List.of()), result);

        assertTrue(violations.stream().noneMatch(v -> v.ruleId().equals("SEC-004")));
    }

    @Test
    void constructor_whenRuleTypeIsUnknown_throwsOrchestrationException() {
        PolicyRule bogus = new PolicyRule("BOGUS-001", "SECURITY", "unknown type", List.of(AgentType.IMPLEMENTATION),
                "**/*.java", "NOT_A_REAL_TYPE", null, null, null, null, null, Severity.BLOCK, "n/a");

        assertThrows(OrchestrationException.class, () -> new PolicyEngine(List.of(bogus)));
    }

    @Test
    void evaluate_whenNewRuleIsAddedToRuleSet_firesWithoutCodeChange() throws IOException {
        PolicyEngine baseline = PolicyEngine.loadFromYaml(POLICIES_YAML, targetAppRoot);
        PolicyRule custom = new PolicyRule("CUSTOM-001", "ENGINEERING_STANDARDS", "No TODO markers",
                List.of(AgentType.IMPLEMENTATION), "**/*.java", "REGEX_DENY", "TODO",
                null, null, null, null, Severity.WARN, "remove the TODO");
        List<PolicyRule> combined = new ArrayList<>(baseline.rules());
        combined.add(custom);
        PolicyEngine engine = new PolicyEngine(combined, targetAppRoot);

        Path artifactFile = targetAppRoot.resolve("src/main/java/Foo.java");
        Files.createDirectories(artifactFile.getParent());
        Files.writeString(artifactFile, "// TODO: finish this later\n");
        AgentResult result = new AgentResult(true,
                List.of(new Artifact("impl", "code", "target-app/src/main/java/Foo.java", "hash")),
                List.of(), List.of(), "rawOutput is irrelevant now");

        List<PolicyViolation> violations = engine.evaluate(node("impl"), new RunContext(Map.of(), List.of()), result);

        assertTrue(violations.stream().anyMatch(v -> v.ruleId().equals("CUSTOM-001")));
    }
}
