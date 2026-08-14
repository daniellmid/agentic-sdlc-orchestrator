package com.assessment.orchestrator.policy.rules;

import com.assessment.orchestrator.agent.AgentResult;
import com.assessment.orchestrator.graph.Node;
import com.assessment.orchestrator.policy.PolicyRule;
import com.assessment.orchestrator.policy.PolicyViolation;
import com.assessment.orchestrator.state.Artifact;
import com.assessment.orchestrator.state.RunContext;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * REGEX_REQUIRE_ALL: every scoped artifact must contain a match of
 * {@code pattern}. {@link AgentResult} carries one {@code rawOutput} blob
 * per agent invocation rather than per-file content, so per-file matching
 * isn't directly representable; this is approximated by requiring at least
 * as many pattern matches in {@code rawOutput} as there are scoped
 * artifacts.
 */
public final class RegexRequireAllRule implements PolicyRuleEvaluator {

    @Override
    public List<PolicyViolation> evaluate(PolicyRule rule, Node node, RunContext priorContext, AgentResult result) {
        List<Artifact> scoped = GlobScope.scopedArtifacts(rule.scope(), result.artifacts());
        if (scoped.isEmpty()) {
            return List.of();
        }
        String content = result.rawOutput() == null ? "" : result.rawOutput();
        Matcher matcher = Pattern.compile(rule.pattern()).matcher(content);
        int matches = 0;
        while (matcher.find()) {
            matches++;
        }
        if (matches < scoped.size()) {
            return List.of(new PolicyViolation(rule.id(), rule.severity(),
                    rule.description() + " (only " + matches + " of " + scoped.size() + " expected matches found)",
                    scoped.get(0).path()));
        }
        return List.of();
    }
}
