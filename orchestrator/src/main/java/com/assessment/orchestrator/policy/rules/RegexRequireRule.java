package com.assessment.orchestrator.policy.rules;

import com.assessment.orchestrator.agent.AgentResult;
import com.assessment.orchestrator.graph.Node;
import com.assessment.orchestrator.policy.PolicyRule;
import com.assessment.orchestrator.policy.PolicyViolation;
import com.assessment.orchestrator.state.Artifact;
import com.assessment.orchestrator.state.RunContext;

import java.util.List;
import java.util.regex.Pattern;

/** REGEX_REQUIRE: content within {@code scope} must contain a match of {@code pattern}. */
public final class RegexRequireRule implements PolicyRuleEvaluator {

    @Override
    public List<PolicyViolation> evaluate(PolicyRule rule, Node node, RunContext priorContext, AgentResult result) {
        List<Artifact> scoped = GlobScope.scopedArtifacts(rule.scope(), result.artifacts());
        if (scoped.isEmpty()) {
            return List.of();
        }
        String content = result.rawOutput() == null ? "" : result.rawOutput();
        if (!Pattern.compile(rule.pattern()).matcher(content).find()) {
            return List.of(new PolicyViolation(rule.id(), rule.severity(),
                    rule.description() + " (required pattern absent)", scoped.get(0).path()));
        }
        return List.of();
    }
}
