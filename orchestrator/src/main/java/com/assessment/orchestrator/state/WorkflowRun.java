package com.assessment.orchestrator.state;

import com.assessment.orchestrator.graph.Dag;

import java.util.Map;

/**
 * DESIGN.md §2.2. Run state, derived by {@code StateFolder.fold} — never
 * mutated and persisted directly. Immutable: a new {@code WorkflowRun} is
 * produced by folding the journal, never mutated in place.
 */
public final class WorkflowRun {

    private final String runId;
    private final String scenarioId;
    private final RunStatus status;
    private final Dag graph;
    private final Map<String, NodeExecution> executions;
    private final RunContext context;

    public WorkflowRun(
            String runId, String scenarioId, RunStatus status, Dag graph,
            Map<String, NodeExecution> executions, RunContext context) {
        this.runId = runId;
        this.scenarioId = scenarioId;
        this.status = status;
        this.graph = graph;
        this.executions = Map.copyOf(executions);
        this.context = context;
    }

    public String runId() {
        return runId;
    }

    public String scenarioId() {
        return scenarioId;
    }

    public RunStatus status() {
        return status;
    }

    public Dag graph() {
        return graph;
    }

    public Map<String, NodeExecution> executions() {
        return executions;
    }

    public RunContext context() {
        return context;
    }
}
