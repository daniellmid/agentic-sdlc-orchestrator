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
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RegexDenyRuleTest {

    @TempDir
    Path targetAppRoot;

    private static Node node(String id) {
        return new Node(id, AgentType.IMPLEMENTATION, Set.of(), List.of(), List.of(),
                new RetryPolicy(1, 0L, false), false, ImpactLevel.LOW);
    }

    private static PolicyRule denyRule(String scope, String pattern) {
        return new PolicyRule("SEC-001", "SECURITY", "No hardcoded credentials", List.of(AgentType.IMPLEMENTATION),
                scope, "REGEX_DENY", pattern, null, null, null, null, Severity.BLOCK, "remediate");
    }

    private void writeFile(String relativePath, String content) throws IOException {
        Path resolved = targetAppRoot.resolve(relativePath);
        Files.createDirectories(resolved.getParent());
        Files.writeString(resolved, content);
    }

    @Test
    void evaluate_whenContentMatchesDenyPattern_returnsViolation() throws IOException {
        writeFile("src/Foo.java", "String password = \"hunter2\";\n");
        PolicyRule rule = denyRule("**/*.java", "password\\s*=\\s*\"[^\"]+\"");
        AgentResult result = new AgentResult(true,
                List.of(new Artifact("impl", "code", "target-app/src/Foo.java", "hash")),
                List.of(), List.of(), "rawOutput is irrelevant now");

        List<PolicyViolation> violations = new RegexDenyRule(targetAppRoot)
                .evaluate(rule, node("impl"), new RunContext(Map.of(), List.of()), result);

        assertEquals(1, violations.size());
        assertEquals("SEC-001", violations.get(0).ruleId());
        assertEquals(Severity.BLOCK, violations.get(0).severity());
    }

    @Test
    void evaluate_whenNoArtifactMatchesScope_returnsNoViolation() throws IOException {
        writeFile("src/Foo.java", "String password = \"hunter2\";\n");
        PolicyRule rule = denyRule("**/target-app/**", "password\\s*=\\s*\"[^\"]+\"");
        AgentResult result = new AgentResult(true,
                List.of(new Artifact("impl", "code", "orchestrator/src/Foo.java", "hash")),
                List.of(), List.of(), "rawOutput is irrelevant now");

        List<PolicyViolation> violations = new RegexDenyRule(targetAppRoot)
                .evaluate(rule, node("impl"), new RunContext(Map.of(), List.of()), result);

        assertTrue(violations.isEmpty());
    }
}
