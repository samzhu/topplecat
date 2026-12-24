package io.github.samzhu.topplecat.core;

public enum OperationDiagnostic {
  NONE(""),
  OBSERVED_OPERAND_MISSING("Observed operand is missing."),
  COMPARISON_OPERAND_MISSING("Comparison operand is missing."),
  NON_BLANK_OPERAND_NOT_STRING("NON_BLANK operand must be a JSON string."),
  PATTERN_INPUT_MISSING("Regex pattern input is missing."),
  REGEX_OPERAND_NOT_STRING("Regex operand must be a JSON string."),
  PATTERN_NOT_STRING("Regex pattern must be a JSON string."),
  INVALID_REGEX_SYNTAX("Regex syntax is invalid."),
  INVALID_REGEX_FLAGS("Regex flags are invalid.");

  private final String safeMessage;

  OperationDiagnostic(String safeMessage) {
    this.safeMessage = safeMessage;
  }

  public String safeMessage() {
    return safeMessage;
  }
}
