package com.assessment.orchestrator.graph;

import com.assessment.orchestrator.OrchestrationException;

import java.util.Map;
import java.util.Set;

/** DESIGN.md §2.1. */
public record Dag(String scenarioId, Map<String, Node> nodes) {

    private enum Mark { VISITING, DONE }

    /**
     * Fails fast at load. Depth-first search marking nodes VISITING while on
     * the current path; hitting a VISITING node again means a cycle.
     */
    public void validateAcyclic() {
        Map<String, Mark> marks = new java.util.HashMap<>();
        for (String nodeId : nodes.keySet()) {
            if (!marks.containsKey(nodeId)) {
                visit(nodeId, marks);
            }
        }
    }

    private void visit(String nodeId, Map<String, Mark> marks) {
        marks.put(nodeId, Mark.VISITING);
        Node node = nodes.get(nodeId);
        if (node != null) {
            for (String dep : node.dependsOn()) {
                Mark depMark = marks.get(dep);
                if (depMark == Mark.VISITING) {
                    throw new OrchestrationException(
                            "Cycle detected in DAG '" + scenarioId + "' involving node '" + dep + "'");
                }
                if (depMark == null) {
                    visit(dep, marks);
                }
            }
        }
        marks.put(nodeId, Mark.DONE);
    }

    /**
     * Groups nodes into batches runnable in parallel: level 0 has no
     * dependencies, level N depends only on nodes in levels &lt; N.
     */
    public java.util.List<Set<String>> executionLevels() {
        Map<String, Integer> levelOf = new java.util.HashMap<>();
        for (String nodeId : nodes.keySet()) {
            assignLevel(nodeId, levelOf);
        }

        int maxLevel = levelOf.values().stream().mapToInt(Integer::intValue).max().orElse(-1);
        java.util.List<Set<String>> levels = new java.util.ArrayList<>();
        for (int i = 0; i <= maxLevel; i++) {
            levels.add(new java.util.HashSet<>());
        }
        levelOf.forEach((nodeId, level) -> levels.get(level).add(nodeId));
        return levels;
    }

    private int assignLevel(String nodeId, Map<String, Integer> levelOf) {
        Integer known = levelOf.get(nodeId);
        if (known != null) {
            return known;
        }
        Node node = nodes.get(nodeId);
        int level = 0;
        if (node != null) {
            for (String dep : node.dependsOn()) {
                level = Math.max(level, assignLevel(dep, levelOf) + 1);
            }
        }
        levelOf.put(nodeId, level);
        return level;
    }
}
