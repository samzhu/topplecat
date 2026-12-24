package io.github.samzhu.topplecat.report;

/** Reader category for one attributed mutation this AC did not detect. */
public enum VerificationMutationClassification {
  SURVIVED,
  KILLED_BY_OTHER_AC,
  KILLED_WITHOUT_MATCHED_AC,
  TIMED_OUT,
  OTHER_STATUS
}
