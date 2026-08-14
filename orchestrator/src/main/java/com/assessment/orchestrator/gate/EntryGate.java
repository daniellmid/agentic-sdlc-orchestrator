package com.assessment.orchestrator.gate;

import com.assessment.orchestrator.graph.Node;
import com.assessment.orchestrator.state.RunContext;

/** DESIGN.md §4: verifies preconditions — every upstream dependency produced an artifact. */
public final class EntryGate implements Gate {

    public static final String RULE_ID = "ENTRY-ARTIFACTS-EXIST";

    @Override
    public GateResult check(Node node, RunContext ctx) {
        for (String depId : node.dependsOn()) {
            if (!ctx.artifacts().containsKey(depId)) {
                return new GateResult(false, RULE_ID,
                        "Missing required upstream artifact from node '" + depId + "'");
            }
        }
        return new GateResult(true, RULE_ID, "All required upstream artifacts present");
    }
}
