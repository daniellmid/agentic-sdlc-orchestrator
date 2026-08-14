package com.assessment.orchestrator.policy.rules;

import com.assessment.orchestrator.agent.AgentResult;
import com.assessment.orchestrator.graph.Node;
import com.assessment.orchestrator.policy.PolicyRule;
import com.assessment.orchestrator.policy.PolicyViolation;
import com.assessment.orchestrator.state.Artifact;
import com.assessment.orchestrator.state.RunContext;

import java.util.List;
import java.util.regex.Pattern;

/**
 * PATH_DENY: {@code pattern} is a regex checked against each scoped
 * artifact's <em>path</em>, not its content — a match denies. E.g. CHG-002's
 * {@code ^(?!target-app/).*} matches any path outside {@code target-app/}.
 */
public final class PathDenyRule implements PolicyRuleEvaluator {

    @Override
    public List<PolicyViolation> evaluate(PolicyRule rule, Node node, RunContext priorContext, AgentResult result) {
        Pattern pattern = Pattern.compile(rule.pattern());
        for (Artifact artifact : GlobScope.scopedArtifacts(rule.scope(), result.artifacts())) {
            if (pattern.matcher(artifact.path()).matches()) {
                return List.of(new PolicyViolation(rule.id(), rule.severity(),
                        rule.description() + " (path denied: " + artifact.path() + ")", artifact.path()));
            }
        }
        return List.of();
    }
}
