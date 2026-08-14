package com.assessment.orchestrator.agent;

import com.assessment.orchestrator.state.Artifact;
import com.assessment.orchestrator.state.Decision;

import java.util.List;

/** DESIGN.md §5. */
public record AgentResult(
        boolean success,
        List<Artifact> artifacts,
        List<Decision> decisions,
        List<String> ambiguities,
        String rawOutput
) {
}
