package com.assessment.orchestrator.agent;

import com.assessment.orchestrator.graph.AgentType;
import com.assessment.orchestrator.graph.Node;
import com.assessment.orchestrator.state.RunContext;

/** DESIGN.md §5. Interface only — implementations (RequirementsAgent, etc.) are out of scope here. */
public interface Agent {
    AgentType type();

    /**
     * @param attempt 1-based attempt number for this node, as tracked by the
     *                executor's retry loop. Implementations backed by a
     *                cached LLM client use {@code attempt > 1} to bypass the
     *                cache — a retry must not replay a previously-failed
     *                response.
     */
    AgentResult execute(Node node, RunContext ctx, int attempt);
}
