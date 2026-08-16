package com.assessment.orchestrator.llm;

/** DESIGN.md §5. */
public interface LlmClient {
    String complete(String system, String user);

    /**
     * {@code bypassCache}: true when the caller is retrying after a prior
     * attempt's response was judged a failure (by an exit gate or policy) —
     * a plain cache-hit path would replay that same failing response, and
     * the retry could never succeed. Implementations that don't cache (e.g.
     * {@code ClaudeClient}) can ignore it; this default just forwards to the
     * plain 2-arg call.
     */
    default String complete(String system, String user, boolean bypassCache) {
        return complete(system, user);
    }
}
