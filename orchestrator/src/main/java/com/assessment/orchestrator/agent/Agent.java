package com.assessment.orchestrator.agent;

import com.assessment.orchestrator.graph.AgentType;
import com.assessment.orchestrator.graph.Node;
import com.assessment.orchestrator.state.RunContext;

/** DESIGN.md §5. Interface only — implementations (RequirementsAgent, etc.) are out of scope here. */
public interface Agent {
    AgentType type();

    AgentResult execute(Node node, RunContext ctx);
}
