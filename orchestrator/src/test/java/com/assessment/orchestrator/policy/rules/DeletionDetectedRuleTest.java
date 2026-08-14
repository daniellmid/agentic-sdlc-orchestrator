package com.assessment.orchestrator.policy.rules;

import com.assessment.orchestrator.agent.AgentResult;
import com.assessment.orchestrator.graph.AgentType;
import com.assessment.orchestrator.graph.ImpactLevel;
import com.assessment.orchestrator.graph.Node;
import com.assessment.orchestrator.graph.RetryPolicy;
import com.assessment.orchestrator.policy.PolicyRule;
import com.assessment.orchestrator.policy.PolicyViolation;
import com.assessment.orchestrator.policy.Severity;
import com.assessment.orchestrator.state.Artifact;
import com.assessment.orchestrator.state.RunContext;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DeletionDetectedRuleTest {

    private static Node node(String id) {
        return new Node(id, AgentType.TEST, Set.of(), List.of(), List.of(),
                new RetryPolicy(1, 0L, false), false, ImpactLevel.LOW);
    }

    private static PolicyRule rule() {
        return new PolicyRule("CHG-003", "CHANGE_CONTROL", "Removing an existing test is high-impact",
                List.of(AgentType.TEST), "**/test/**", "DELETION_DETECTED", null,
                null, null, null, null, Severity.REQUIRE_APPROVAL, "confirm test is obsolete");
    }

    @Test
    void evaluate_whenPriorTestArtifactIsMissingFromNewResult_returnsViolation() {
        RunContext prior = new RunContext(
                Map.of("test", new Artifact("test", "code", "target-app/test/FooTest.java", "old-hash")),
                List.of());
        AgentResult result = new AgentResult(true,
                List.of(new Artifact("test", "code", "target-app/test/BarTest.java", "new-hash")),
                List.of(), List.of(), "");

        List<PolicyViolation> violations = new DeletionDetectedRule()
                .evaluate(rule(), node("test"), prior, result);

        assertEquals(1, violations.size());
        assertEquals("CHG-003", violations.get(0).ruleId());
    }

    @Test
    void evaluate_whenPriorTestArtifactStillPresent_returnsNoViolation() {
        RunContext prior = new RunContext(
                Map.of("test", new Artifact("test", "code", "target-app/test/FooTest.java", "old-hash")),
                List.of());
        AgentResult result = new AgentResult(true,
                List.of(new Artifact("test", "code", "target-app/test/FooTest.java", "new-hash")),
                List.of(), List.of(), "");

        List<PolicyViolation> violations = new DeletionDetectedRule()
                .evaluate(rule(), node("test"), prior, result);

        assertTrue(violations.isEmpty());
    }
}
