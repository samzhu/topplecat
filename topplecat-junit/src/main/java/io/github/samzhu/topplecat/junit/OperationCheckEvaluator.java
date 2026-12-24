package io.github.samzhu.topplecat.junit;

import io.github.samzhu.topplecat.core.EvidenceValue;
import io.github.samzhu.topplecat.core.JsonContractComparison;
import io.github.samzhu.topplecat.core.OperationCheckOperator;
import io.github.samzhu.topplecat.core.OperationCheckTemplate;
import io.github.samzhu.topplecat.core.OperationDiagnostic;
import io.github.samzhu.topplecat.core.OperationInputLocation;
import io.github.samzhu.topplecat.core.OperationResult;
import io.github.samzhu.topplecat.core.OperationResultKind;
import io.github.samzhu.topplecat.core.OperationResultStatus;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.JsonNodeFactory;

/** Evaluates one compiled check against detached values owned by its active case. */
final class OperationCheckEvaluator {
  record Operand(boolean present, JsonNode value, String... contexts) {
    Operand {
      value = value == null ? JsonNodeFactory.instance.nullNode() : value.deepCopy();
      contexts = contexts == null ? new String[0] : contexts.clone();
    }

    EvidenceValue evidence() {
      return present ? EvidenceValue.present(value, contexts) : EvidenceValue.missing();
    }
  }

  record BoundInput(JsonNode value, OperationInputLocation location, String jsonPointer) {
    BoundInput {
      value = Objects.requireNonNull(value, "value").deepCopy();
      location = Objects.requireNonNull(location, "location");
      jsonPointer = jsonPointer == null ? "" : jsonPointer;
    }

    String operationContext(String operationId, String inputName) {
      return "/operations/"
          + escape(operationId)
          + "/"
          + location.name().toLowerCase()
          + "/"
          + escape(inputName);
    }
  }

  record Inputs(
      Map<String, JsonNode> observations,
      Map<InputKey, BoundInput> operationInputs,
      Map<String, JsonNode> caseInputs) {
    Inputs {
      observations = Map.copyOf(observations);
      operationInputs = Map.copyOf(operationInputs);
      caseInputs = Map.copyOf(caseInputs);
    }
  }

  record InputKey(String operationId, String inputName) {
    InputKey {
      Objects.requireNonNull(operationId, "operationId");
      Objects.requireNonNull(inputName, "inputName");
    }
  }

  private OperationCheckEvaluator() {}

  static OperationResult evaluate(int checkIndex, OperationCheckTemplate check, Inputs inputs) {
    Operand left = operationValue(inputs.observations(), check.operation(), check.field());
    Operand right = null;
    OperationDiagnostic diagnostic = OperationDiagnostic.NONE;
    boolean passed = false;

    if (check.operator() == OperationCheckOperator.EQUAL) {
      right =
          check.otherInput().isEmpty()
              ? operationValue(inputs.observations(), check.otherOperation(), check.otherField())
              : inputValue(inputs, check.otherOperation(), check.otherInput());
    } else if (check.operator() == OperationCheckOperator.MATCHES
        || check.operator() == OperationCheckOperator.FIND
        || check.operator() == OperationCheckOperator.LOOKING_AT) {
      right = patternValue(inputs, check);
    }

    if (!left.present()) {
      diagnostic = OperationDiagnostic.OBSERVED_OPERAND_MISSING;
    } else if (check.operator() == OperationCheckOperator.EQUAL) {
      if (!right.present()) {
        diagnostic = OperationDiagnostic.COMPARISON_OPERAND_MISSING;
      } else {
        passed = JsonContractComparison.equivalent(left.value(), right.value());
      }
    } else if (check.operator() == OperationCheckOperator.NON_BLANK) {
      if (!left.value().isTextual()) {
        diagnostic = OperationDiagnostic.NON_BLANK_OPERAND_NOT_STRING;
      } else {
        passed = !left.value().textValue().isBlank();
      }
    } else if (!right.present()) {
      diagnostic = OperationDiagnostic.PATTERN_INPUT_MISSING;
    } else if (!left.value().isTextual()) {
      diagnostic = OperationDiagnostic.REGEX_OPERAND_NOT_STRING;
    } else if (!right.value().isTextual()) {
      diagnostic = OperationDiagnostic.PATTERN_NOT_STRING;
    } else {
      try {
        var matcher =
            Pattern.compile(right.value().textValue(), check.flags())
                .matcher(left.value().textValue());
        passed =
            switch (check.operator()) {
              case MATCHES -> matcher.matches();
              case FIND -> matcher.find();
              case LOOKING_AT -> matcher.lookingAt();
              default -> throw new IllegalStateException("Unsupported regex operator.");
            };
      } catch (PatternSyntaxException exception) {
        diagnostic = OperationDiagnostic.INVALID_REGEX_SYNTAX;
      } catch (IllegalArgumentException exception) {
        diagnostic = OperationDiagnostic.INVALID_REGEX_FLAGS;
      }
    }

    OperationResultStatus status =
        diagnostic == OperationDiagnostic.NONE
            ? outcome(check.negated(), passed)
                ? OperationResultStatus.PASSED
                : OperationResultStatus.FAILED
            : OperationResultStatus.INVALID;
    return new OperationResult(
        check.operation(),
        OperationResultKind.CHECK,
        checkIndex,
        "",
        status,
        left.evidence(),
        right == null ? EvidenceValue.missing() : right.evidence(),
        diagnostic);
  }

  private static Operand patternValue(Inputs inputs, OperationCheckTemplate check) {
    if (check.patternInput().isEmpty()) {
      return new Operand(
          true,
          JsonNodeFactory.instance.stringNode(check.pattern()),
          "/operations/" + escape(check.operation()) + "/pattern");
    }
    JsonNode value = inputs.caseInputs().get(check.patternInput());
    return new Operand(
        inputs.caseInputs().containsKey(check.patternInput()),
        value,
        "/inputs/" + escape(check.patternInput()));
  }

  private static Operand operationValue(
      Map<String, JsonNode> observations, String operation, String pointer) {
    JsonNode root = observations.get(operation);
    String context = "/operations/" + escape(operation);
    if (root == null) {
      return new Operand(false, null, context + pointer);
    }
    if (pointer == null || pointer.isEmpty()) {
      return new Operand(true, root, context);
    }
    JsonNode value = root.at(pointer);
    return new Operand(value != null && !value.isMissingNode(), value, context + pointer);
  }

  private static Operand inputValue(Inputs inputs, String operation, String input) {
    InputKey key = new InputKey(operation, input);
    BoundInput bound = inputs.operationInputs().get(key);
    if (bound == null) {
      return new Operand(
          false, null, "/operations/" + escape(operation) + "/input/" + escape(input));
    }
    String sourceContext = bound.jsonPointer().isEmpty() ? "" : bound.jsonPointer();
    return new Operand(
        true, bound.value(), bound.operationContext(operation, input), sourceContext);
  }

  private static boolean outcome(boolean negated, boolean matched) {
    return negated ? !matched : matched;
  }

  private static String escape(String value) {
    return value.replace("~", "~0").replace("/", "~1");
  }
}
