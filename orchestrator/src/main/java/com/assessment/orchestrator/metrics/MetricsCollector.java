package com.assessment.orchestrator.metrics;

import com.assessment.orchestrator.journal.AuditEvent;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * DESIGN.md §6. Folds a journal into {@link RunMetrics} — pure aggregation,
 * no side effects.
 *
 * <p>{@code mttr} pairs each {@code NODE_FAILED} with the next
 * {@code NODE_PASSED} for the same node id. If a node fails more than once
 * before it eventually passes, only the most recent unresolved failure is
 * paired — earlier failures superseded by a retry aren't a completed
 * recovery cycle on their own.
 */
public final class MetricsCollector {

    public RunMetrics collect(List<AuditEvent> events) {
        int nodePassed = 0;
        int nodeFailed = 0;
        int retryCount = 0;
        int rollbackCount = 0;
        int approvalCount = 0;
        int policyViolations = 0;
        Instant runStarted = null;
        Instant runCompleted = null;
        Instant pendingApprovalRequestedAt = null;
        Duration approvalWait = Duration.ZERO;
        Map<String, Instant> unresolvedFailureAt = new HashMap<>();
        List<Duration> mttrSamples = new ArrayList<>();

        for (AuditEvent event : events) {
            switch (event.type()) {
                case RUN_STARTED -> runStarted = event.ts();
                case RUN_COMPLETED -> runCompleted = event.ts();
                case NODE_PASSED -> {
                    nodePassed++;
                    Instant failedAt = unresolvedFailureAt.remove(event.nodeId());
                    if (failedAt != null) {
                        mttrSamples.add(Duration.between(failedAt, event.ts()));
                    }
                }
                case NODE_FAILED -> {
                    nodeFailed++;
                    unresolvedFailureAt.put(event.nodeId(), event.ts());
                }
                case RETRY_SCHEDULED -> retryCount++;
                case ROLLBACK_COMPLETED -> rollbackCount++;
                case POLICY_VIOLATION -> policyViolations++;
                case APPROVAL_REQUESTED -> {
                    approvalCount++;
                    pendingApprovalRequestedAt = event.ts();
                }
                case APPROVAL_GRANTED, APPROVAL_DENIED -> {
                    if (pendingApprovalRequestedAt != null) {
                        approvalWait = approvalWait.plus(Duration.between(pendingApprovalRequestedAt, event.ts()));
                        pendingApprovalRequestedAt = null;
                    }
                }
                default -> {
                    // GATE_*, DECISION_RECORDED, REPLAN_TRIGGERED, NODE_MARKED_STALE, SAFE_STOP,
                    // RUN_FAILED, LLM_FALLBACK, NODE_READY, NODE_STARTED: no metric derives from these.
                }
            }
        }

        double successRate = (nodePassed + nodeFailed) == 0
                ? 0.0
                : (double) nodePassed / (nodePassed + nodeFailed);
        Duration mttr = mttrSamples.isEmpty()
                ? Duration.ZERO
                : mttrSamples.stream().reduce(Duration.ZERO, Duration::plus).dividedBy(mttrSamples.size());
        Duration endToEndLatency = (runStarted != null && runCompleted != null)
                ? Duration.between(runStarted, runCompleted).minus(approvalWait)
                : Duration.ZERO;

        return new RunMetrics(successRate, retryCount, rollbackCount, mttr, endToEndLatency, approvalCount,
                policyViolations);
    }
}
