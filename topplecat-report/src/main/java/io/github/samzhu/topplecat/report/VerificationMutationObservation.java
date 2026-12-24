package io.github.samzhu.topplecat.report;

/** Safe, current-run facts about the managed PIT producer, separate from the Mutation Gate. */
public record VerificationMutationObservation(Kind kind, Integer failedTestCount) {
  public enum Kind {
    UNKNOWN,
    PREPARATION_AMBIGUOUS_SELECTED_METHODS,
    ORIGINAL_PROGRAM_COVERAGE_FAILED,
    COMPLETED_WITHOUT_MUTANTS
  }

  public VerificationMutationObservation {
    if (kind == null) {
      throw new IllegalArgumentException("Mutation observation kind is required.");
    }
    if (kind == Kind.ORIGINAL_PROGRAM_COVERAGE_FAILED) {
      if (failedTestCount != null && failedTestCount < 1) {
        throw new IllegalArgumentException("Failed PIT test count must be positive.");
      }
    } else if (failedTestCount != null) {
      throw new IllegalArgumentException("A failed test count requires a coverage failure.");
    }
  }

  public static VerificationMutationObservation unknown() {
    return new VerificationMutationObservation(Kind.UNKNOWN, null);
  }
}
