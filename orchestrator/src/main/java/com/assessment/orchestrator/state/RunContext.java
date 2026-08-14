package com.assessment.orchestrator.state;

import java.util.List;
import java.util.Map;

/**
 * DESIGN.md §2.3. Cross-stage context and decision lineage. Immutable: a new
 * {@code RunContext} is produced wherever the context changes, never mutated
 * in place.
 */
public final class RunContext {

    private final Map<String, Artifact> artifacts;
    private final List<Decision> decisions;

    public RunContext(Map<String, Artifact> artifacts, List<Decision> decisions) {
        this.artifacts = Map.copyOf(artifacts);
        this.decisions = List.copyOf(decisions);
    }

    public Map<String, Artifact> artifacts() {
        return artifacts;
    }

    public List<Decision> decisions() {
        return decisions;
    }
}
