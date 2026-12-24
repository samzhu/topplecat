package io.github.samzhu.topplecat.gradle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import io.github.samzhu.topplecat.pitest.PitMutationAttribution;
import io.github.samzhu.topplecat.pitest.ToppleCatManagedMutationProfile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ToppleCatReportTaskMutationEvidenceTest {
  private static final String RUN_ID = "00000000-0000-0000-0000-000000000001";

  @TempDir Path tempDir;

  @Test
  void reportsMatrixOnlyWhenCurrentMutationTaskCompletedAndPolicyAllowsIt() throws Exception {
    Path run = tempDir.resolve("runs/current");
    Path results = tempDir.resolve("mutation-results.json");
    Files.writeString(results, MutationGateResults.write(emptyMatrix()));

    assertNull(ToppleCatReportTask.currentMutationAttribution(run, results, true, true));
    assertNull(ToppleCatReportTask.currentMutationAttribution(run, results, false, true));
    assertNull(ToppleCatReportTask.currentMutationAttribution(run, results, true, false));

    ManagedPitObservation.writeOriginalCoverageFailure(
        ManagedPitObservation.pathForReportDirectory(run.resolve("pit")), RUN_ID, 1);
    ManagedPitObservation observation = ManagedPitObservation.read(run, RUN_ID);
    assertEquals(ManagedPitObservation.State.ORIGINAL_PROGRAM_COVERAGE_FAILED, observation.state());

    VerificationRunArtifacts.markCompleted(run, VerificationRunArtifacts.MUTATION);
    PitMutationAttribution attribution =
        ToppleCatReportTask.currentMutationAttribution(run, results, true, true);
    assertNotNull(attribution);
    assertEquals(0, attribution.producerMutationCount());
  }

  private static MutationGateResults emptyMatrix() {
    return new MutationGateResults(
        MutationGateResults.SCHEMA_VERSION,
        ToppleCatManagedMutationProfile.PIT_VERSION,
        ToppleCatManagedMutationProfile.PROFILE_ID,
        ToppleCatManagedMutationProfile.operatorIds(),
        0,
        0,
        0,
        List.of(),
        List.of(),
        List.of(),
        List.of(),
        List.of());
  }
}
