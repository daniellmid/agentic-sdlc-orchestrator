package com.assessment.orchestrator.gate;

import com.assessment.orchestrator.graph.Node;
import com.assessment.orchestrator.state.RunContext;

/** DESIGN.md §4. Interface only — EntryGate/ExitGate/ApprovalGate implementations are out of scope here. */
public interface Gate {
    GateResult check(Node node, RunContext ctx);
}
