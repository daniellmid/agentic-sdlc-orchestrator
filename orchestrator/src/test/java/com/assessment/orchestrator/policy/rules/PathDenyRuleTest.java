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

class PathDenyRuleTest {

    private static Node node(String id) {
        return new Node(id, AgentType.IMPLEMENTATION, Set.of(), List.of(), List.of(),
                new RetryPolicy(1, 0L, false), false, ImpactLevel.LOW);
    }

    private static PolicyRule rule() {
        return new PolicyRule("CHG-002", "CHANGE_CONTROL", "Agents may not write outside generated/",
                List.of(AgentType.IMPLEMENTATION), "**", "PATH_DENY", "^(?!generated/).*",
                null, null, null, null, Severity.BLOCK, "constrain output path");
    }

    @Test
    void evaluate_whenArtifactPathIsOutsideGenerated_returnsViolation() {
        AgentResult result = new AgentResult(true,
                List.of(new Artifact("impl", "code", "target-app/src/main/java/Rogue.java", "hash")),
                List.of(), List.of(), "");

        List<PolicyViolation> violations = new PathDenyRule()
                .evaluate(rule(), node("impl"), new RunContext(Map.of(), List.of()), result);

        assertEquals(1, violations.size());
        assertEquals("CHG-002", violations.get(0).ruleId());
        assertEquals(Severity.BLOCK, violations.get(0).severity());
    }

    @Test
    void evaluate_whenArtifactPathIsInsideGenerated_returnsNoViolation() {
        AgentResult result = new AgentResult(true,
                List.of(new Artifact("impl", "code", "generated/src/Foo.java", "hash")),
                List.of(), List.of(), "");

        List<PolicyViolation> violations = new PathDenyRule()
                .evaluate(rule(), node("impl"), new RunContext(Map.of(), List.of()), result);

        assertTrue(violations.isEmpty());
    }
}
