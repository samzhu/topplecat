package io.github.samzhu.topplecat.core;

import java.util.Objects;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/** One declared comparison between an observed operation value and a selected operand. */
public record OperationCheckTemplate(
    String operation,
    String field,
    OperationCheckOperator operator,
    String otherOperation,
    String otherField,
    String otherInput,
    String pattern,
    String patternInput,
    int flags,
    boolean negated) {
  public OperationCheckTemplate {
    requireText(operation, "operation");
    field = text(field);
    operator = Objects.requireNonNull(operator, "operator");
    otherOperation = text(otherOperation);
    otherField = text(otherField);
    otherInput = text(otherInput);
    pattern = text(pattern);
    patternInput = text(patternInput);
    if (!patternInput.isEmpty()) {
      requireText(patternInput, "patternInput");
    }
    if (!field.isEmpty() && !JsonPointerPath.isValid(field)) {
      throw new ToppleCatException("Operation check field JSON pointer is invalid");
    }
    if (!otherField.isEmpty() && !JsonPointerPath.isValid(otherField)) {
      throw new ToppleCatException("Operation check otherField JSON pointer is invalid");
    }
    if (!otherInput.isEmpty() && otherOperation.isEmpty()) {
      throw new ToppleCatException("Operation check otherInput requires otherOperation only");
    }
    if (!otherField.isEmpty() && otherOperation.isEmpty()) {
      throw new ToppleCatException("Operation check otherField requires otherOperation");
    }
    if (!otherInput.isEmpty() && !otherField.isEmpty()) {
      throw new ToppleCatException("Operation check cannot use both otherInput and otherField");
    }
    boolean regex =
        operator == OperationCheckOperator.MATCHES
            || operator == OperationCheckOperator.FIND
            || operator == OperationCheckOperator.LOOKING_AT;
    if (regex && !pattern.isEmpty() && !patternInput.isEmpty()) {
      throw new ToppleCatException(
          "Operation check cannot declare both a literal pattern and a pattern input");
    }
    if (!regex && (!patternInput.isEmpty() || !pattern.isEmpty() || flags != 0)) {
      throw new ToppleCatException("Operation check pattern is only valid for regex operators");
    }
    if (regex && (!otherOperation.isEmpty() || !otherInput.isEmpty() || !otherField.isEmpty())) {
      throw new ToppleCatException("Regex operation check cannot declare an equality operand");
    }
    boolean hasComparisonOperand = !otherOperation.isEmpty() || !otherInput.isEmpty();
    if (operator == OperationCheckOperator.NON_BLANK && hasComparisonOperand) {
      throw new ToppleCatException("NON_BLANK operation check cannot declare a comparison operand");
    }
    if (operator == OperationCheckOperator.EQUAL && !hasComparisonOperand) {
      throw new ToppleCatException("EQUAL operation check requires exactly one comparison operand");
    }
    if (operator != OperationCheckOperator.EQUAL && hasComparisonOperand) {
      throw new ToppleCatException("Only EQUAL operation checks can declare a comparison operand");
    }
    if (regex) {
      try {
        Pattern.compile(patternInput.isEmpty() ? pattern : "", flags);
      } catch (PatternSyntaxException exception) {
        throw new ToppleCatException("Regex syntax is invalid");
      } catch (IllegalArgumentException exception) {
        throw new ToppleCatException("Regex flags are invalid");
      }
    }
  }

  private static String text(String value) {
    return value == null ? "" : value;
  }

  private static void requireText(String value, String field) {
    if (value == null || value.isBlank()) {
      throw new ToppleCatException("Operation check " + field + " is required");
    }
  }
}
