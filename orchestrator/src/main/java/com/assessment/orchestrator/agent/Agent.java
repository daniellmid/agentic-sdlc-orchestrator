package com.assessment.orchestrator.agent;

import com.assessment.orchestrator.graph.AgentType;
import com.assessment.orchestrator.graph.Node;
import com.assessment.orchestrator.state.RunContext;

import java.util.List;

/** DESIGN.md §5. Interface only — implementations (RequirementsAgent, etc.) are out of scope here. */
public interface Agent {
    AgentType type();

    /**
     * @param attempt                1-based attempt number for this node, as
     *                                tracked by the executor's retry loop.
     *                                Implementations backed by a cached LLM
     *                                client use {@code attempt > 1} to
     *                                bypass the cache — a retry must not
     *                                replay a previously-failed response.
     * @param priorViolationMessages policy violation messages from the
     *                                immediately preceding failed attempt on
     *                                this same node (empty on the first
     *                                attempt, or if that attempt failed for
     *                                a reason other than a policy BLOCK).
     *                                Lets a retry correct the specific
     *                                thing it was rejected for, rather than
     *                                repeating the same mistake.
     * @param runId                  the current run's id, exactly as the
     *                                {@code Executor} that is driving this
     *                                call already has it — never reconstructed
     *                                or inferred. Implementations that write
     *                                artifacts scope their output beneath it
     *                                (e.g. {@code generated/<runId>/}) so two
     *                                runs of the same scenario never collide.
     */
    AgentResult execute(Node node, RunContext ctx, int attempt, List<String> priorViolationMessages, String runId);
}
