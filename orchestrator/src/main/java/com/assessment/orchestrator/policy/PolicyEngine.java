package com.assessment.orchestrator.policy;

import com.assessment.orchestrator.OrchestrationException;
import com.assessment.orchestrator.agent.AgentResult;
import com.assessment.orchestrator.graph.AgentType;
import com.assessment.orchestrator.graph.Node;
import com.assessment.orchestrator.policy.rules.CoverageMinRule;
import com.assessment.orchestrator.policy.rules.DeletionDetectedRule;
import com.assessment.orchestrator.policy.rules.PathDenyRule;
import com.assessment.orchestrator.policy.rules.PathTouchedRule;
import com.assessment.orchestrator.policy.rules.PolicyRuleEvaluator;
import com.assessment.orchestrator.policy.rules.RegexDenyRule;
import com.assessment.orchestrator.policy.rules.RegexRequireAllRule;
import com.assessment.orchestrator.policy.rules.RegexRequireRule;
import com.assessment.orchestrator.state.RunContext;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Loads {@code policies.yaml} as data and evaluates applicable rules against
 * an agent's output. Rule dispatch is by the YAML {@code type} string, via
 * {@link #EVALUATORS} — adding a rule with an existing {@code type} requires
 * no code change, only a new YAML entry.
 *
 * <p>Production loading is classpath-based ({@link #loadFromClasspath}) —
 * cwd-relative filesystem paths broke as soon as the {@code run} task's
 * working directory changed. {@link #loadFromYaml(Path)} remains for tests,
 * which want to point at an arbitrary fixture file on disk.
 */
public final class PolicyEngine {

    private static final String CLASSPATH_RESOURCE = "/policies.yaml";

    private static final Map<String, PolicyRuleEvaluator> EVALUATORS = Map.of(
            "REGEX_DENY", new RegexDenyRule(),
            "REGEX_REQUIRE", new RegexRequireRule(),
            "REGEX_REQUIRE_ALL", new RegexRequireAllRule(),
            "PATH_TOUCHED", new PathTouchedRule(),
            "PATH_DENY", new PathDenyRule(),
            "DELETION_DETECTED", new DeletionDetectedRule(),
            "COVERAGE_MIN", new CoverageMinRule()
    );

    private final List<PolicyRule> rules;

    public PolicyEngine(List<PolicyRule> rules) {
        this.rules = List.copyOf(rules);
        for (PolicyRule rule : this.rules) {
            if (!EVALUATORS.containsKey(rule.type())) {
                throw new OrchestrationException(
                        "Unknown policy rule type '" + rule.type() + "' for rule " + rule.id()
                                + " — config must fail loudly at load, not silently skip the rule.");
            }
        }
    }

    /** Production path — loads {@code /policies.yaml} from the classpath. */
    public static PolicyEngine loadFromClasspath() {
        try (InputStream in = PolicyEngine.class.getResourceAsStream(CLASSPATH_RESOURCE)) {
            if (in == null) {
                throw new OrchestrationException("Policy resource not found on classpath: " + CLASSPATH_RESOURCE);
            }
            return parse(in);
        } catch (IOException e) {
            throw new OrchestrationException("Failed to load policy rules from classpath " + CLASSPATH_RESOURCE, e);
        }
    }

    /** Test seam — loads a policies.yaml file directly from the filesystem. */
    public static PolicyEngine loadFromYaml(Path yamlPath) {
        try (InputStream in = Files.newInputStream(yamlPath)) {
            return parse(in);
        } catch (IOException e) {
            throw new OrchestrationException("Failed to load policy rules from " + yamlPath, e);
        }
    }

    private static PolicyEngine parse(InputStream in) {
        Yaml yaml = new Yaml();
        Map<String, Object> root = yaml.load(in);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> rawRules = (List<Map<String, Object>>) root.get("rules");
        List<PolicyRule> rules = new ArrayList<>();
        for (Map<String, Object> raw : rawRules) {
            rules.add(parseRule(raw));
        }
        return new PolicyEngine(rules);
    }

    @SuppressWarnings("unchecked")
    private static PolicyRule parseRule(Map<String, Object> raw) {
        List<String> appliesToRaw = (List<String>) raw.get("appliesTo");
        List<AgentType> appliesTo = appliesToRaw == null ? List.of()
                : appliesToRaw.stream().map(AgentType::valueOf).toList();
        Object thresholdRaw = raw.get("threshold");
        Double threshold = thresholdRaw == null ? null : ((Number) thresholdRaw).doubleValue();
        String severityRaw = (String) raw.get("severity");
        return new PolicyRule(
                (String) raw.get("id"),
                (String) raw.get("category"),
                (String) raw.get("description"),
                appliesTo,
                (String) raw.get("scope"),
                (String) raw.get("type"),
                (String) raw.get("pattern"),
                threshold,
                (String) raw.get("reportPath"),
                (String) raw.get("counter"),
                (String) raw.get("onReportMissing"),
                severityRaw == null ? null : Severity.valueOf(severityRaw),
                (String) raw.get("remediation")
        );
    }

    public List<PolicyRule> rules() {
        return rules;
    }

    public List<PolicyViolation> evaluate(Node node, RunContext priorContext, AgentResult result) {
        List<PolicyViolation> violations = new ArrayList<>();
        for (PolicyRule rule : rules) {
            if (!rule.appliesTo().contains(node.type())) {
                continue;
            }
            violations.addAll(EVALUATORS.get(rule.type()).evaluate(rule, node, priorContext, result));
        }
        return violations;
    }
}
