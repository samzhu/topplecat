package io.github.samzhu.topplecat.gradle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.samzhu.topplecat.core.Hashing;
import io.github.samzhu.topplecat.core.ReviewDocument;
import io.github.samzhu.topplecat.core.SourceRef;
import io.github.samzhu.topplecat.core.StepPhase;
import io.github.samzhu.topplecat.core.StepTemplate;
import io.github.samzhu.topplecat.core.StepToken;
import io.github.samzhu.topplecat.core.StepTokenKind;
import io.github.samzhu.topplecat.junit.CompilerReviewSources;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.json.JsonMapper;

class ToppleCatReportTaskSourceTest {
  private static final JsonMapper JSON = JsonMapper.builder().build();

  @TempDir Path tempDir;

  @Test
  void omitsMethodSourceWhenCompilerSourceDigestIsStale() throws Exception {
    String stepId = "example.ProfileStage#profile()V";
    Path source = tempDir.resolve("src/test/java/example/ProfileStage.java");
    Files.createDirectories(source.getParent());
    String checkedSource = "class ProfileStage { void profile() {} }";
    Files.writeString(source, checkedSource);
    Path compilerOutput = tempDir.resolve("compiler");
    Path descriptor = compilerOutput.resolve(CompilerReviewSources.RESOURCE);
    Files.createDirectories(descriptor.getParent());
    Files.writeString(
        descriptor,
        JSON.writeValueAsString(
            new CompilerReviewSources(
                "topplecat.compiler-review-sources.v3",
                Map.of(),
                Map.of(
                    stepId,
                    new CompilerReviewSources.MethodSource(
                        0, "void profile() {}", "", ReviewDocument.empty())),
                Map.of(
                    source.toAbsolutePath().normalize().toString(),
                    Hashing.sha256(Files.readAllBytes(source))))));
    StepTemplate step =
        new StepTemplate(
            stepId,
            StepPhase.THEN,
            List.of(
                new StepToken(StepTokenKind.PHASE, "THEN"),
                new StepToken(StepTokenKind.LITERAL, "the profile is checked")),
            List.of(),
            new SourceRef(source.toString(), 1, 1),
            "example.ProfileStage",
            List.of(),
            List.of());
    Map<String, List<StepTemplate>> scenarios = Map.of("AC-PROFILE", List.of(step));

    assertEquals(
        Map.of("AC-PROFILE", Map.of(stepId, "void profile() {}")),
        ToppleCatReportTask.currentStepMethodSources(compilerOutput, scenarios));

    Files.writeString(source, "class ProfileStage { void profile() { changed(); } }");

    assertTrue(ToppleCatReportTask.currentStepMethodSources(compilerOutput, scenarios).isEmpty());
  }
}
