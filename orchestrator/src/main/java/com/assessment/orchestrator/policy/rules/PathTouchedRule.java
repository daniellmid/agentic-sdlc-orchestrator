package com.assessment.orchestrator.policy.rules;

import com.assessment.orchestrator.agent.AgentResult;
import com.assessment.orchestrator.graph.Node;
import com.assessment.orchestrator.policy.PolicyRule;
import com.assessment.orchestrator.policy.PolicyViolation;
import com.assessment.orchestrator.state.Artifact;
import com.assessment.orchestrator.state.RunContext;

import java.util.List;

/** PATH_TOUCHED: fires whenever any produced artifact falls under {@code scope}. */
public final class PathTouchedRule implements PolicyRuleEvaluator {

    @Override
    public List<PolicyViolation> evaluate(PolicyRule rule, Node node, RunContext priorContext, AgentResult result) {
        List<Artifact> scoped = GlobScope.scopedArtifacts(rule.scope(), result.artifacts());
        if (scoped.isEmpty()) {
            return List.of();
        }
        return List.of(new PolicyViolation(rule.id(), rule.severity(),
                rule.description() + " (touched " + scoped.get(0).path() + ")", scoped.get(0).path()));
    }
}
