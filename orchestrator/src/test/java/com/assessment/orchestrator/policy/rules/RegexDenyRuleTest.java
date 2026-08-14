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

class RegexDenyRuleTest {

    private static Node node(String id) {
        return new Node(id, AgentType.IMPLEMENTATION, Set.of(), List.of(), List.of(),
                new RetryPolicy(1, 0L, false), false, ImpactLevel.LOW);
    }

    private static PolicyRule denyRule(String scope, String pattern) {
        return new PolicyRule("SEC-001", "SECURITY", "No hardcoded credentials", List.of(AgentType.IMPLEMENTATION),
                scope, "REGEX_DENY", pattern, null, null, null, null, Severity.BLOCK, "remediate");
    }

    @Test
    void evaluate_whenContentMatchesDenyPattern_returnsViolation() {
        PolicyRule rule = denyRule("**/*.java", "password\\s*=\\s*\"[^\"]+\"");
        AgentResult result = new AgentResult(true,
                List.of(new Artifact("impl", "code", "target-app/src/Foo.java", "hash")),
                List.of(), List.of(), "String password = \"hunter2\";");

        List<PolicyViolation> violations = new RegexDenyRule()
                .evaluate(rule, node("impl"), new RunContext(Map.of(), List.of()), result);

        assertEquals(1, violations.size());
        assertEquals("SEC-001", violations.get(0).ruleId());
        assertEquals(Severity.BLOCK, violations.get(0).severity());
    }

    @Test
    void evaluate_whenNoArtifactMatchesScope_returnsNoViolation() {
        PolicyRule rule = denyRule("**/target-app/**", "password\\s*=\\s*\"[^\"]+\"");
        AgentResult result = new AgentResult(true,
                List.of(new Artifact("impl", "code", "orchestrator/src/Foo.java", "hash")),
                List.of(), List.of(), "String password = \"hunter2\";");

        List<PolicyViolation> violations = new RegexDenyRule()
                .evaluate(rule, node("impl"), new RunContext(Map.of(), List.of()), result);

        assertTrue(violations.isEmpty());
    }
}
