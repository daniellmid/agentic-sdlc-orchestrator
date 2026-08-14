package com.assessment.orchestrator.gate;

import com.assessment.orchestrator.graph.Node;
import com.assessment.orchestrator.state.RunContext;

/** DESIGN.md §4: verifies output quality at the floor level — the node actually produced an artifact. */
public final class ExitGate implements Gate {

    public static final String RULE_ID = "EXIT-ARTIFACT-PRODUCED";

    @Override
    public GateResult check(Node node, RunContext ctx) {
        if (!ctx.artifacts().containsKey(node.id())) {
            return new GateResult(false, RULE_ID, "Node produced no artifact");
        }
        return new GateResult(true, RULE_ID, "Node produced an artifact");
    }
}
