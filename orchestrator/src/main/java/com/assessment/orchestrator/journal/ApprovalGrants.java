package com.assessment.orchestrator.journal;

import java.util.Set;

/**
 * Which approval requests have been granted, split by scope. Node-level
 * ({@code Node.requiresApproval}, checked before a node ever runs) and
 * policy-triggered (a REQUIRE_APPROVAL rule, evaluated after each attempt)
 * answer different questions and must never satisfy each other — granting
 * one silently clearing the other is exactly the bug this type exists to
 * prevent.
 */
public record ApprovalGrants(Set<String> nodeScope, Set<PolicyGrant> policyScope) {

    public record PolicyGrant(String nodeId, String ruleId) {
    }

    public boolean isNodeApproved(String nodeId) {
        return nodeScope.contains(nodeId);
    }

    public boolean isPolicyApproved(String nodeId, String ruleId) {
        return policyScope.contains(new PolicyGrant(nodeId, ruleId));
    }
}
