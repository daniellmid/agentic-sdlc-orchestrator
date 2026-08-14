package com.assessment.orchestrator.graph;

import java.util.List;
import java.util.Set;

/**
 * DESIGN.md §2.1, with one deviation from the spec text: {@code entryGates}/
 * {@code exitGates} are {@code List<Gate>} there, but {@code gate/} is a
 * separate package not built alongside {@code graph/}. Node is graph
 * structure deserialized from scenario YAML; gate behavior is resolved at
 * execution time by a registry in {@code engine/} from these ids. This keeps
 * {@code graph/} dependency-free on the rest of the orchestrator.
 */
public record Node(
        String id,
        AgentType type,
        Set<String> dependsOn,
        List<String> entryGateIds,
        List<String> exitGateIds,
        RetryPolicy retryPolicy,
        boolean requiresApproval,
        ImpactLevel impactLevel
) {
}
