package com.assessment.orchestrator.policy.rules;

import com.assessment.orchestrator.agent.AgentResult;
import com.assessment.orchestrator.graph.Node;
import com.assessment.orchestrator.policy.PolicyRule;
import com.assessment.orchestrator.policy.PolicyViolation;
import com.assessment.orchestrator.state.Artifact;
import com.assessment.orchestrator.state.RunContext;

import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;

/**
 * REGEX_REQUIRE: at least one in-scope file must contain a match of
 * {@code pattern}. Reads each in-scope artifact's file off disk — see
 * {@link ArtifactContent}. A file that hasn't been written yet can't satisfy
 * the requirement, same as one whose content simply lacks the pattern.
 */
public final class RegexRequireRule implements PolicyRuleEvaluator {

    private final Path generatedRoot;

    public RegexRequireRule(Path generatedRoot) {
        this.generatedRoot = generatedRoot;
    }

    @Override
    public List<PolicyViolation> evaluate(PolicyRule rule, Node node, RunContext priorContext, AgentResult result) {
        List<Artifact> scoped = GlobScope.scopedArtifacts(rule.scope(), result.artifacts());
        if (scoped.isEmpty()) {
            return List.of();
        }
        Pattern pattern = Pattern.compile(rule.pattern());
        boolean satisfied = scoped.stream()
                .map(artifact -> ArtifactContent.read(generatedRoot, artifact))
                .anyMatch(content -> content != null && pattern.matcher(content).find());
        if (!satisfied) {
            return List.of(new PolicyViolation(rule.id(), rule.severity(),
                    rule.description() + " (required pattern absent)", scoped.get(0).path()));
        }
        return List.of();
    }
}
