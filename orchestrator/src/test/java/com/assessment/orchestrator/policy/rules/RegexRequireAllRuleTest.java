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

class RegexRequireAllRuleTest {

    private static Node node(String id) {
        return new Node(id, AgentType.TEST, Set.of(), List.of(), List.of(),
                new RetryPolicy(1, 0L, false), false, ImpactLevel.LOW);
    }

    private static PolicyRule rule() {
        return new PolicyRule("CONV-004", "ENGINEERING_STANDARDS", "Test naming convention", List.of(AgentType.TEST),
                "**/test/**", "REGEX_REQUIRE_ALL", "(?m)^\\s*void\\s+\\w+_\\w+_\\w+\\s*\\(",
                null, null, null, null, Severity.BLOCK, "rename tests");
    }

    @Test
    void evaluate_whenFewerMatchesThanScopedArtifacts_returnsViolation() {
        AgentResult result = new AgentResult(true,
                List.of(new Artifact("test", "code", "target-app/test/FooTest.java", "h1"),
                        new Artifact("test", "code", "target-app/test/BarTest.java", "h2")),
                List.of(), List.of(),
                "void shorten_whenValid_returnsCode() {}\nvoid testSomething() {}");

        List<PolicyViolation> violations = new RegexRequireAllRule()
                .evaluate(rule(), node("test"), new RunContext(Map.of(), List.of()), result);

        assertEquals(1, violations.size());
        assertEquals("CONV-004", violations.get(0).ruleId());
    }

    @Test
    void evaluate_whenMatchesCoverEveryScopedArtifact_returnsNoViolation() {
        AgentResult result = new AgentResult(true,
                List.of(new Artifact("test", "code", "target-app/test/FooTest.java", "h1")),
                List.of(), List.of(),
                "void shorten_whenValid_returnsCode() {}");

        List<PolicyViolation> violations = new RegexRequireAllRule()
                .evaluate(rule(), node("test"), new RunContext(Map.of(), List.of()), result);

        assertTrue(violations.isEmpty());
    }
}
