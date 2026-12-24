package io.github.samzhu.topplecat.junit;

import io.github.samzhu.topplecat.core.CaseVisibility;
import io.github.samzhu.topplecat.core.EvidenceSafety;
import io.github.samzhu.topplecat.core.EvidenceValue;
import io.github.samzhu.topplecat.core.ExpectedActualComparison;
import io.github.samzhu.topplecat.core.JsonContractComparison;
import io.github.samzhu.topplecat.core.OperationDiagnostic;
import io.github.samzhu.topplecat.core.OperationResult;
import io.github.samzhu.topplecat.core.OperationResultKind;
import io.github.samzhu.topplecat.core.OperationResultStatus;
import io.github.samzhu.topplecat.core.ToppleCaseData;
import io.github.samzhu.topplecat.core.ToppleCatException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** A typed, one-row input/expected contract injected into an AC-bound JUnit test. */
public final class ToppleCase {
  private static final JsonMapper JSON = JsonMapper.builder().build();

  private final ToppleCaseData data;
  private final Map<String, ExpectedConsumption> consumption = new LinkedHashMap<>();
  private Consumer<ExpectedActualComparison> comparisonRecorder = ignored -> {};
  private Consumer<OperationResult> operationResultRecorder = ignored -> {};
  private BiConsumer<String, String> expectedOperationGuard = (ignoredKey, ignoredOperation) -> {};
  private Map<String, String> operationByExpected = Map.of();

  public ToppleCase(ToppleCaseData data) {
    this.data = data;
    data.expected()
        .propertyNames()
        .forEach(key -> consumption.put(key, ExpectedConsumption.UNTOUCHED));
  }

  public String caseId() {
    return data.caseId();
  }

  public String acId() {
    return data.acId();
  }

  public boolean hidden() {
    return data.visibility() == CaseVisibility.HIDDEN;
  }

  /** Visibility of this row for report-boundary decisions. */
  public CaseVisibility visibility() {
    return data.visibility();
  }

  public JsonNode inputs() {
    return data.inputs().deepCopy();
  }

  public JsonNode expected() {
    return data.expected().deepCopy();
  }

  public <T> T input(String key, Class<T> type) {
    return convert("input", data.inputs(), key, type);
  }

  public <T> T input(String key, TypeReference<T> type) {
    return convert("input", data.inputs(), key, type);
  }

  /** Reads an expected value but does not fulfil its verification obligation. */
  public <T> T expected(String key, Class<T> type) {
    markRead(key);
    return convert("expected", data.expected(), key, type);
  }

  /** Reads an expected value but does not fulfil its verification obligation. */
  public <T> T expected(String key, TypeReference<T> type) {
    markRead(key);
    return convert("expected", data.expected(), key, type);
  }

  /** Deeply compares an actual value with a declared {@code expected.<key>} contract. */
  public void verify(String key, Object actual) {
    JsonNode expected = value("expected", data.expected(), key);
    JsonNode actualNode;
    try {
      actualNode = actual instanceof JsonNode node ? node : JSON.valueToTree(actual);
    } catch (RuntimeException exception) {
      throw new ToppleCatException(
          "Topple case " + caseId() + " cannot serialize actual for expected." + key + ".");
    }
    String operationId = operationByExpected.get(key);
    if (operationId != null) {
      expectedOperationGuard.accept(key, operationId);
    }
    boolean matches = JsonContractEquality.equivalent(expected, actualNode);
    consumption.put(key, ExpectedConsumption.ASSERTED);
    if (operationId != null) {
      operationResultRecorder.accept(
          new OperationResult(
              operationId,
              OperationResultKind.EXPECTED,
              -1,
              key,
              matches ? OperationResultStatus.PASSED : OperationResultStatus.FAILED,
              EvidenceValue.present(
                  actualNode, expectedContext(operationId, key), expectedContext("", key)),
              EvidenceValue.present(
                  expected, expectedContext(operationId, key), expectedContext("", key)),
              OperationDiagnostic.NONE));
    }
    if (!matches) {
      comparisonRecorder.accept(JsonContractComparison.compare(key, expected, actualNode));
      throw new AssertionError(
          "Topple case "
              + caseId()
              + " expected."
              + key
              + " did not match actual. "
              + "Expected "
              + safeValueForKey(operationId, key, expected)
              + " but was "
              + safeValueForKey(operationId, key, actualNode)
              + ".");
    }
  }

  public Map<String, ExpectedConsumption> expectedConsumption() {
    return Map.copyOf(consumption);
  }

  String firstUnassertedExpectedKey() {
    return consumption.entrySet().stream()
        .filter(entry -> entry.getValue() != ExpectedConsumption.ASSERTED)
        .map(Map.Entry::getKey)
        .findFirst()
        .orElse(null);
  }

  /** Binds reviewer-only mismatch diagnostics to the active compiler-described Scenario Step. */
  void bindRuntimeEvidence(
      Consumer<ExpectedActualComparison> comparisons,
      Consumer<OperationResult> operationResults,
      Map<String, String> expectedOperations,
      BiConsumer<String, String> expectedGuard) {
    comparisonRecorder = comparisons == null ? ignored -> {} : comparisons;
    operationResultRecorder = operationResults == null ? ignored -> {} : operationResults;
    expectedOperationGuard =
        expectedGuard == null ? (ignoredKey, ignoredOperation) -> {} : expectedGuard;
    operationByExpected = Map.copyOf(expectedOperations == null ? Map.of() : expectedOperations);
  }

  Map<String, JsonNode> inputSnapshots() {
    Map<String, JsonNode> values = new LinkedHashMap<>();
    data.inputs()
        .properties()
        .forEach(entry -> values.put(entry.getKey(), entry.getValue().deepCopy()));
    return Map.copyOf(values);
  }

  private <T> T convert(String side, JsonNode payload, String key, Class<T> type) {
    try {
      return JSON.treeToValue(value(side, payload, key), type);
    } catch (RuntimeException exception) {
      throw conversionFailure(side, key, type.getTypeName(), exception);
    }
  }

  private static JsonNode safeValueForKey(String operationId, String key, JsonNode value) {
    return safeEvidenceValue(operationId, key, value);
  }

  private static JsonNode safeEvidenceValue(String operationId, String key, JsonNode value) {
    return EvidenceValue.present(value, expectedContext(operationId, key), expectedContext("", key))
        .value();
  }

  private static String expectedContext(String operationId, String key) {
    String prefix =
        operationId == null || operationId.isEmpty()
            ? "/expected"
            : "/operations/" + escape(operationId) + "/expected";
    return prefix + "/" + escape(key);
  }

  private static String escape(String value) {
    return value.replace("~", "~0").replace("/", "~1");
  }

  private <T> T convert(String side, JsonNode payload, String key, TypeReference<T> type) {
    try {
      return JSON.treeToValue(value(side, payload, key), type);
    } catch (RuntimeException exception) {
      throw conversionFailure(side, key, type.getType().getTypeName(), exception);
    }
  }

  private JsonNode value(String side, JsonNode payload, String key) {
    if (key == null || key.isBlank()) {
      throw new ToppleCatException("Topple case " + caseId() + " " + side + " key is required.");
    }
    JsonNode value = payload.get(key);
    if (value == null) {
      throw new ToppleCatException("Topple case " + caseId() + " has no " + side + "." + key + ".");
    }
    return value;
  }

  private void markRead(String key) {
    value("expected", data.expected(), key);
    consumption.computeIfPresent(
        key,
        (ignored, state) ->
            state == ExpectedConsumption.ASSERTED ? state : ExpectedConsumption.READ);
  }

  private ToppleCatException conversionFailure(
      String side, String key, String type, RuntimeException exception) {
    return new ToppleCatException(
        "Topple case "
            + caseId()
            + " cannot deserialize "
            + side
            + "."
            + key
            + " as "
            + type
            + ": "
            + EvidenceSafety.safeText(exception.getMessage()));
  }

  @Override
  public String toString() {
    return "[case:" + caseId() + "]";
  }
}
