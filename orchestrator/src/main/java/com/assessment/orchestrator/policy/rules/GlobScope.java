package com.assessment.orchestrator.policy.rules;

import com.assessment.orchestrator.state.Artifact;

import java.nio.file.FileSystems;
import java.nio.file.Path;
import java.util.List;

/** Applies a {@code policies.yaml} `scope` glob (java.nio glob syntax) against artifact paths. */
final class GlobScope {

    private GlobScope() {
    }

    static boolean matches(String scopeGlob, String path) {
        return FileSystems.getDefault().getPathMatcher("glob:" + scopeGlob).matches(Path.of(path));
    }

    static List<Artifact> scopedArtifacts(String scopeGlob, List<Artifact> artifacts) {
        return artifacts.stream().filter(artifact -> matches(scopeGlob, artifact.path())).toList();
    }
}
