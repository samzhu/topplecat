package io.github.samzhu.topplecat.report;

import java.util.List;

/** Compact reader summary projected from a complete current PIT attribution matrix. */
public record VerificationMutationSummary(
    List<VerificationPitStatusSummary> pitStatuses,
    int producerRecordCount,
    int attributedRecordCount,
    int distinctRecordsMissedByAnyAc,
    int totalAcMisses) {
  public VerificationMutationSummary {
    pitStatuses = List.copyOf(pitStatuses);
    if (producerRecordCount < 0
        || attributedRecordCount < 0
        || distinctRecordsMissedByAnyAc < 0
        || totalAcMisses < 0) {
      throw new IllegalArgumentException("Mutation summary counts must not be negative.");
    }
  }
}
