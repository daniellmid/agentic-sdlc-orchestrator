package com.assessment.orchestrator.state;

/** DESIGN.md §2.3. */
public record Artifact(String nodeId, String kind, String path, String contentHash) {
}
