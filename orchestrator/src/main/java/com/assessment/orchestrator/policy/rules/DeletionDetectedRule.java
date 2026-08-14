package com.assessment.orchestrator.policy.rules;

import com.assessment.orchestrator.agent.AgentResult;
import com.assessment.orchestrator.graph.Node;
import com.assessment.orchestrator.policy.PolicyRule;
import com.assessment.orchestrator.policy.PolicyViolation;
import com.assessment.orchestrator.state.Artifact;
import com.assessment.orchestrator.state.RunContext;

import java.util.List;

/**
 * DELETION_DETECTED: fires when this node previously produced an artifact
 * under {@code scope} that the new result no longer includes.
 *
 * <p>{@link RunContext#artifacts()} holds one artifact per node id, not a
 * full file tree, so this detects "this node's tracked output path changed
 * or disappeared" rather than a general file-system diff — the data model
 * doesn't carry enough history for the latter.
 */
public final class DeletionDetectedRule implements PolicyRuleEvaluator {

    @Override
    public List<PolicyViolation> evaluate(PolicyRule rule, Node node, RunContext priorContext, AgentResult result) {
        Artifact prior = priorContext.artifacts().get(node.id());
        if (prior == null || !GlobScope.matches(rule.scope(), prior.path())) {
            return List.of();
        }
        boolean stillPresent = result.artifacts().stream().anyMatch(a -> a.path().equals(prior.path()));
        if (!stillPresent) {
            return List.of(new PolicyViolation(rule.id(), rule.severity(),
                    rule.description() + " (removed: " + prior.path() + ")", prior.path()));
        }
        return List.of();
    }
}
