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

class RegexRequireAllRuleTest {

    @TempDir
    Path targetAppRoot;

    private static Node node(String id) {
        return new Node(id, AgentType.TEST, Set.of(), List.of(), List.of(),
                new RetryPolicy(1, 0L, false), false, ImpactLevel.LOW);
    }

    private static PolicyRule rule() {
        return new PolicyRule("CONV-004", "ENGINEERING_STANDARDS", "Test naming convention", List.of(AgentType.TEST),
                "**/test/**", "REGEX_REQUIRE_ALL", "(?m)^\\s*void\\s+\\w+_\\w+_\\w+\\s*\\(",
                null, null, null, null, Severity.BLOCK, "rename tests");
    }

    private static PolicyRule conv004Rule() {
        return new PolicyRule("CONV-004", "ENGINEERING_STANDARDS", "Test naming convention", List.of(AgentType.TEST),
                "**/test/**/*.java", "REGEX_REQUIRE_ALL",
                "(?m)^\\s*(public\\s+)?void\\s+\\w+_\\w+_\\w+\\s*\\(",
                null, null, null, null, Severity.BLOCK, "rename tests");
    }

    private void writeFile(String relativePath, String content) throws IOException {
        Path resolved = targetAppRoot.resolve(relativePath);
        Files.createDirectories(resolved.getParent());
        Files.writeString(resolved, content);
    }

    @Test
    void evaluate_whenFewerMatchesThanScopedArtifacts_returnsViolation() throws IOException {
        writeFile("test/FooTest.java", "void shorten_whenValid_returnsCode() {}\n");
        writeFile("test/BarTest.java", "void testSomething() {}\n");
        AgentResult result = new AgentResult(true,
                List.of(new Artifact("test", "code", "target-app/test/FooTest.java", "h1"),
                        new Artifact("test", "code", "target-app/test/BarTest.java", "h2")),
                List.of(), List.of(), "rawOutput is irrelevant now");

        List<PolicyViolation> violations = new RegexRequireAllRule(targetAppRoot)
                .evaluate(rule(), node("test"), new RunContext(Map.of(), List.of()), result);

        assertEquals(1, violations.size());
        assertEquals("CONV-004", violations.get(0).ruleId());
    }

    @Test
    void evaluate_whenMatchesCoverEveryScopedArtifact_returnsNoViolation() throws IOException {
        writeFile("test/FooTest.java", "void shorten_whenValid_returnsCode() {}\n");
        AgentResult result = new AgentResult(true,
                List.of(new Artifact("test", "code", "target-app/test/FooTest.java", "h1")),
                List.of(), List.of(), "rawOutput is irrelevant now");

        List<PolicyViolation> violations = new RegexRequireAllRule(targetAppRoot)
                .evaluate(rule(), node("test"), new RunContext(Map.of(), List.of()), result);

        assertTrue(violations.isEmpty());
    }

    @Test
    void evaluate_whenArtifactWrittenWithRealNewlinesAndCompliantName_passesConv004() throws IOException {
        String javaSource = """
                package com.assessment.urlshortener.service;

                import org.junit.jupiter.api.Test;

                class UrlShortenerServiceTest {

                    @Test
                    void shorten_whenUrlIsMalformed_throwsApplicationException() {
                        // real newlines, not literal \\n escapes
                    }
                }
                """;
        writeFile("src/test/java/com/assessment/urlshortener/service/UrlShortenerServiceTest.java", javaSource);
        AgentResult result = new AgentResult(true,
                List.of(new Artifact("test", "code",
                        "target-app/src/test/java/com/assessment/urlshortener/service/UrlShortenerServiceTest.java",
                        "h1")),
                List.of(), List.of(), "{\\\"artifacts\\\":[]}");

        List<PolicyViolation> violations = new RegexRequireAllRule(targetAppRoot)
                .evaluate(conv004Rule(), node("test"), new RunContext(Map.of(), List.of()), result);

        assertTrue(violations.isEmpty());
    }

    @Test
    void evaluate_whenArtifactHasNonCompliantMethodName_failsConv004NamingTheFile() throws IOException {
        String javaSource = """
                package com.assessment.urlshortener.service;

                import org.junit.jupiter.api.Test;

                class UrlShortenerServiceTest {

                    @Test
                    void testShortenMalformedUrl() {
                        // does not follow methodName_stateUnderTest_expectedBehavior
                    }
                }
                """;
        String relativePath = "src/test/java/com/assessment/urlshortener/service/UrlShortenerServiceTest.java";
        writeFile(relativePath, javaSource);
        String artifactPath = "target-app/" + relativePath;
        AgentResult result = new AgentResult(true,
                List.of(new Artifact("test", "code", artifactPath, "h1")),
                List.of(), List.of(), "{\\\"artifacts\\\":[]}");

        List<PolicyViolation> violations = new RegexRequireAllRule(targetAppRoot)
                .evaluate(conv004Rule(), node("test"), new RunContext(Map.of(), List.of()), result);

        assertEquals(1, violations.size());
        assertEquals("CONV-004", violations.get(0).ruleId());
        assertTrue(violations.get(0).message().contains(artifactPath));
    }
}
