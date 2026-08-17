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
 * REGEX_DENY: content matching {@code pattern} is forbidden within
 * {@code scope}. Reads each in-scope artifact's file off disk and checks it
 * individually — see {@link ArtifactContent}. A file that hasn't been
 * written yet has nothing to deny; it's skipped, not violated.
 */
public final class RegexDenyRule implements PolicyRuleEvaluator {

    private final Path generatedRoot;

    public RegexDenyRule(Path generatedRoot) {
        this.generatedRoot = generatedRoot;
    }

    @Override
    public List<PolicyViolation> evaluate(PolicyRule rule, Node node, RunContext priorContext, AgentResult result) {
        Pattern pattern = Pattern.compile(rule.pattern());
        for (Artifact artifact : GlobScope.scopedArtifacts(rule.scope(), result.artifacts())) {
            String content = ArtifactContent.read(generatedRoot, artifact);
            if (content != null && pattern.matcher(content).find()) {
                return List.of(new PolicyViolation(rule.id(), rule.severity(),
                        rule.description() + " (denied pattern matched in " + artifact.path() + ")",
                        artifact.path()));
            }
        }
        return List.of();
    }
}
