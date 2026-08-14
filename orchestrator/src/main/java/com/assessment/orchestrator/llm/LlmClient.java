package com.assessment.orchestrator.llm;

/** DESIGN.md §5. */
public interface LlmClient {
    String complete(String system, String user);
}
