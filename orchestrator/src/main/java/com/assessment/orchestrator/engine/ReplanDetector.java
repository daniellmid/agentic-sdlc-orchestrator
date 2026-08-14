package com.assessment.orchestrator.engine;

import com.assessment.orchestrator.graph.Dag;
import com.assessment.orchestrator.graph.Node;
import com.assessment.orchestrator.journal.Actor;
import com.assessment.orchestrator.journal.EventType;
import com.assessment.orchestrator.journal.JournalWriter;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * DESIGN.md §3: for a node just PASSED, compares its output hash to the
 * prior run's hash for that node. If it changed, every transitively
 * dependent node is invalidated — its work was computed against an input
 * that no longer exists.
 */
public final class ReplanDetector {

    private final Dag dag;
    private final JournalWriter writer;

    public ReplanDetector(Dag dag, JournalWriter writer) {
        this.dag = dag;
        this.writer = writer;
    }

    /**
     * Compares {@code newOutputHash} against {@code priorOutputHashes.get(nodeId)}.
     * Unchanged (or no prior run for this node) is a no-op. On a change, emits
     * one {@code REPLAN_TRIGGERED} and one {@code NODE_MARKED_STALE} per
     * transitive downstream node, and returns that set of node ids.
     */
    public Set<String> detectAndMark(String runId, String nodeId, String newOutputHash,
                                      Map<String, String> priorOutputHashes) {
        String priorHash = priorOutputHashes.get(nodeId);
        if (priorHash == null || priorHash.equals(newOutputHash)) {
            return Set.of();
        }

        writer.append(runId, nodeId, EventType.REPLAN_TRIGGERED, 0, Actor.SYSTEM,
                "output hash changed for " + nodeId, null);

        Set<String> downstream = transitiveDownstream(nodeId);
        for (String downstreamId : downstream) {
            writer.append(runId, downstreamId, EventType.NODE_MARKED_STALE, 0, Actor.SYSTEM,
                    "invalidated by upstream change in " + nodeId, null);
        }
        return downstream;
    }

    private Set<String> transitiveDownstream(String nodeId) {
        Map<String, Set<String>> dependents = new HashMap<>();
        for (Node node : dag.nodes().values()) {
            for (String dep : node.dependsOn()) {
                dependents.computeIfAbsent(dep, id -> new HashSet<>()).add(node.id());
            }
        }

        Set<String> result = new LinkedHashSet<>();
        Deque<String> queue = new ArrayDeque<>(dependents.getOrDefault(nodeId, Set.of()));
        while (!queue.isEmpty()) {
            String next = queue.poll();
            if (result.add(next)) {
                queue.addAll(dependents.getOrDefault(next, Set.of()));
            }
        }
        return result;
    }
}
