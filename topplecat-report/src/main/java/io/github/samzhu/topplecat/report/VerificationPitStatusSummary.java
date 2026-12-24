package io.github.samzhu.topplecat.report;

/** Producer counts for one original PIT status, joined by status regardless of detected flag. */
public record VerificationPitStatusSummary(
    String status, int total, int attributable, int missedByAtLeastOneAc) {
  public VerificationPitStatusSummary {
    if (status == null
        || status.isBlank()
        || total < 0
        || attributable < 0
        || missedByAtLeastOneAc < 0
        || attributable > total
        || missedByAtLeastOneAc > attributable) {
      throw new IllegalArgumentException("PIT status summary counts are invalid.");
    }
  }
}
