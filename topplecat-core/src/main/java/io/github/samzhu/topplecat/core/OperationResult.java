package io.github.samzhu.topplecat.core;

import java.util.Objects;

/** Immutable evidence for one mapped whole-key verification or executed operation check. */
public record OperationResult(
    String operationId,
    OperationResultKind kind,
    int checkIndex,
    String expectedKey,
    OperationResultStatus status,
    EvidenceValue left,
    EvidenceValue right,
    OperationDiagnostic diagnostic) {
  public OperationResult {
    operationId = Objects.requireNonNull(operationId, "operationId");
    if (operationId.isBlank()) {
      throw new ToppleCatException("Operation result requires an operation ID.");
    }
    kind = Objects.requireNonNull(kind, "kind");
    expectedKey = expectedKey == null ? "" : expectedKey;
    status = Objects.requireNonNull(status, "status");
    left = Objects.requireNonNull(left, "left");
    right = Objects.requireNonNull(right, "right");
    diagnostic = Objects.requireNonNull(diagnostic, "diagnostic");
    if (kind == OperationResultKind.EXPECTED && (checkIndex != -1 || expectedKey.isBlank())) {
      throw new ToppleCatException("Expected operation result requires an expected key.");
    }
    if (kind == OperationResultKind.CHECK && (checkIndex < 0 || !expectedKey.isEmpty())) {
      throw new ToppleCatException("Check operation result requires a check index.");
    }
    if (kind == OperationResultKind.EXPECTED && diagnostic != OperationDiagnostic.NONE) {
      throw new ToppleCatException("Expected operation result cannot have a check diagnostic.");
    }
    if (kind == OperationResultKind.CHECK) {
      boolean invalid = status == OperationResultStatus.INVALID;
      boolean hasDiagnostic = diagnostic != OperationDiagnostic.NONE;
      if (invalid != hasDiagnostic) {
        throw new ToppleCatException("Invalid operation checks require a typed diagnostic.");
      }
    }
  }
}
