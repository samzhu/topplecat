package io.github.samzhu.topplecat.core;

import java.util.List;
import java.util.Objects;
import tools.jackson.databind.JsonNode;

/** One compiled Stage identity and its runtime result for a single Topple case. */
public record NarrativeStep(
    String stepId,
    String sentence,
    NarrativeStepStatus status,
    long durationNanos,
    List<JsonNode> actualArguments,
    List<AttachmentRef> attachments,
    String failureRef,
    List<ExpectedActualComparison> comparisons,
    List<OperationResult> operationResults) {
  public NarrativeStep {
    stepId = stepId == null ? "" : stepId;
    sentence = sentence == null ? "" : EvidenceSafety.safeText(sentence);
    status = status == null ? NarrativeStepStatus.SKIPPED : status;
    durationNanos = Math.max(0, durationNanos);
    actualArguments =
        List.copyOf(
            actualArguments == null
                ? List.of()
                : actualArguments.stream().map(EvidenceSafety::safeProjection).toList());
    comparisons =
        List.copyOf(
            comparisons == null
                ? List.of()
                : comparisons.stream().map(NarrativeStep::safeComparison).toList());
    attachments = List.copyOf(attachments == null ? List.of() : attachments);
    failureRef = failureRef == null ? "" : EvidenceSafety.safeText(failureRef);
    operationResults = List.copyOf(Objects.requireNonNull(operationResults, "operationResults"));
  }

  private static ExpectedActualComparison safeComparison(ExpectedActualComparison comparison) {
    return new ExpectedActualComparison(
        comparison.expectedKey(),
        comparison.differences().stream()
            .map(difference ->
                new ExpectedActualDifference(
                    EvidenceSafety.safeText(difference.path()),
                    difference.kind(),
                    EvidenceSafety.safeProjection(difference.expected()),
                    EvidenceSafety.safeProjection(difference.actual())))
            .toList());
  }
}
