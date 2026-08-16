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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CoverageMinRuleTest {

    @TempDir
    Path tempDir;

    private static Node node(String id) {
        return new Node(id, AgentType.TEST, Set.of(), List.of(), List.of(),
                new RetryPolicy(1, 0L, false), false, ImpactLevel.LOW);
    }

    private static PolicyRule rule(String reportPath, double threshold) {
        return new PolicyRule("CONV-005", "ENGINEERING_STANDARDS", "Line coverage must meet threshold",
                List.of(AgentType.TEST), "**/test/**", "COVERAGE_MIN", null, threshold, reportPath, "LINE",
                "BLOCK", Severity.BLOCK, "run tests or add coverage");
    }

    private Path jacocoReport(int covered, int missed) throws IOException {
        Path report = tempDir.resolve("jacocoTestReport.xml");
        Files.writeString(report, "<report name=\"test\">"
                + "<counter type=\"INSTRUCTION\" missed=\"1\" covered=\"1\"/>"
                + "<counter type=\"LINE\" missed=\"" + missed + "\" covered=\"" + covered + "\"/>"
                + "</report>");
        return report;
    }

    @Test
    void evaluate_whenReportIsMissing_blocksPerOnReportMissingPolicy() {
        PolicyRule rule = rule(tempDir.resolve("does-not-exist.xml").toString(), 0.80);
        AgentResult result = new AgentResult(true, List.of(), List.of(), List.of(), "");

        List<PolicyViolation> violations = new CoverageMinRule()
                .evaluate(rule, node("test"), new RunContext(Map.of(), List.of()), result);

        assertEquals(1, violations.size());
        assertEquals(Severity.BLOCK, violations.get(0).severity());
    }

    @Test
    void evaluate_whenCoverageIsAt85Percent_returnsNoViolation() throws IOException {
        Path report = jacocoReport(85, 15);
        PolicyRule rule = rule(report.toString(), 0.80);
        AgentResult result = new AgentResult(true, List.of(), List.of(), List.of(), "");

        List<PolicyViolation> violations = new CoverageMinRule()
                .evaluate(rule, node("test"), new RunContext(Map.of(), List.of()), result);

        assertTrue(violations.isEmpty());
    }

    @Test
    void evaluate_whenCoverageIsAt70Percent_returnsViolation() throws IOException {
        Path report = jacocoReport(70, 30);
        PolicyRule rule = rule(report.toString(), 0.80);
        AgentResult result = new AgentResult(true, List.of(), List.of(), List.of(), "");

        List<PolicyViolation> violations = new CoverageMinRule()
                .evaluate(rule, node("test"), new RunContext(Map.of(), List.of()), result);

        assertEquals(1, violations.size());
        assertEquals("CONV-005", violations.get(0).ruleId());
    }

    @Test
    void evaluate_whenReportPathHasModulePlaceholder_resolvesItToTheActualModule() {
        PolicyRule rule = rule("{module}/build/reports/jacoco/test/jacocoTestReport.xml", 0.80);
        AgentResult result = new AgentResult(true,
                List.of(new Artifact("test", "code", "target-app/src/test/java/FooTest.java", "hash")),
                List.of(), List.of(), "");

        List<PolicyViolation> violations = new CoverageMinRule()
                .evaluate(rule, node("test"), new RunContext(Map.of(), List.of()), result);

        assertEquals(1, violations.size());
        String message = violations.get(0).message();
        assertFalse(message.contains("{module}"), "message still has an unresolved placeholder: " + message);
        assertTrue(message.contains("target-app"), message);
        assertTrue(message.contains("jacocoTestReport.xml"), message);
    }
}
