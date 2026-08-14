package com.assessment.orchestrator.policy.rules;

import com.assessment.orchestrator.agent.AgentResult;
import com.assessment.orchestrator.graph.Node;
import com.assessment.orchestrator.policy.PolicyRule;
import com.assessment.orchestrator.policy.PolicyViolation;
import com.assessment.orchestrator.state.RunContext;

import java.util.List;

/**
 * One implementation per {@code policies.yaml} {@code type} value. Adding a
 * rule to the YAML with an existing {@code type} requires no new class —
 * {@link com.assessment.orchestrator.policy.PolicyEngine} dispatches by
 * {@code type} string to a shared evaluator instance.
 */
public interface PolicyRuleEvaluator {

    /**
     * @param priorContext the {@code RunContext} as it stood before this
     *                      node's attempt — used by rules that compare
     *                      against previous output (e.g. deletion detection).
     */
    List<PolicyViolation> evaluate(PolicyRule rule, Node node, RunContext priorContext, AgentResult result);
}
