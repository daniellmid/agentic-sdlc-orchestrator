package com.assessment.orchestrator.gate;

import com.assessment.orchestrator.graph.Node;
import com.assessment.orchestrator.state.RunContext;

/**
 * DESIGN.md §4: an unconditional human checkpoint. Unlike {@code Node.requiresApproval}
 * (checked directly by the executor before a node runs), this is a
 * gate-based way to force a checkpoint at entry or exit — always blocks,
 * declaratively, wherever a scenario author lists its id.
 */
public final class ApprovalGate implements Gate {

    public static final String RULE_ID = "APPROVAL-GATE";

    @Override
    public GateResult check(Node node, RunContext ctx) {
        return new GateResult(false, RULE_ID, "Human approval required before proceeding");
    }
}
