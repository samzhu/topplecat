package io.github.samzhu.topplecat.report;

/** Java-prepared per-AC count retaining the producer's original status. */
public record VerificationMutationMissCount(
    VerificationMutationClassification classification, String pitStatus, int count) {
  public VerificationMutationMissCount {
    if (classification == null || pitStatus == null || pitStatus.isBlank() || count < 1) {
      throw new IllegalArgumentException("Mutation miss count is incomplete.");
    }
  }
}
