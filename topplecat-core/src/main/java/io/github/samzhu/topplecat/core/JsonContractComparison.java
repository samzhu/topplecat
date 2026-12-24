package io.github.samzhu.topplecat.core;

import java.util.ArrayList;
import java.util.List;
import tools.jackson.databind.JsonNode;

/**
 * Builds reviewer diagnostics from the same mathematical JSON equality used by typed case rows.
 *
 * <p>Paths begin with {@code expected.&lt;key&gt;}; object fields use a dot when safe and bracket
 * notation otherwise, while arrays always use indexed paths.
 */
public final class JsonContractComparison {
  private JsonContractComparison() {}

  public static ExpectedActualComparison compare(
      String expectedKey, JsonNode expected, JsonNode actual) {
    List<ExpectedActualDifference> differences = new ArrayList<>();
    compareAt(ComparisonPath.root(expectedKey), expected, actual, differences);
    return new ExpectedActualComparison(expectedKey, differences);
  }

  /** Preserves existing JSON numeric semantics: 200, 200.0, and 200.00 are equal. */
  public static boolean equivalent(JsonNode expected, JsonNode actual) {
    if (expected == actual) {
      return true;
    }
    if (expected == null || actual == null) {
      return false;
    }
    if (expected.isNumber() && actual.isNumber()) {
      return expected.decimalValue().compareTo(actual.decimalValue()) == 0;
    }
    if (expected.isObject() && actual.isObject()) {
      if (expected.size() != actual.size()) {
        return false;
      }
      for (String name : expected.propertyNames()) {
        if (!equivalent(expected.get(name), actual.get(name))) {
          return false;
        }
      }
      return true;
    }
    if (expected.isArray() && actual.isArray()) {
      if (expected.size() != actual.size()) {
        return false;
      }
      for (int index = 0; index < expected.size(); index++) {
        if (!equivalent(expected.get(index), actual.get(index))) {
          return false;
        }
      }
      return true;
    }
    return expected.equals(actual);
  }

  private static void compareAt(
      ComparisonPath path,
      JsonNode expected,
      JsonNode actual,
      List<ExpectedActualDifference> differences) {
    if (expected == null) {
      differences.add(
          path.difference(ExpectedActualDifference.Kind.UNEXPECTED_ACTUAL, null, actual));
      return;
    }
    if (actual == null) {
      differences.add(
          path.difference(ExpectedActualDifference.Kind.MISSING_EXPECTED, expected, null));
      return;
    }
    if (expected.isObject() && actual.isObject()) {
      expected.propertyNames().stream()
          .sorted()
          .forEach(name ->
              compareAt(path.field(name), expected.get(name), actual.get(name), differences));
      actual.propertyNames().stream()
          .filter(name -> expected.get(name) == null)
          .sorted()
          .forEach(name -> compareAt(path.field(name), null, actual.get(name), differences));
      return;
    }
    if (expected.isArray() && actual.isArray()) {
      int common = Math.min(expected.size(), actual.size());
      for (int index = 0; index < common; index++) {
        compareAt(path.index(index), expected.get(index), actual.get(index), differences);
      }
      for (int index = common; index < expected.size(); index++) {
        compareAt(path.index(index), expected.get(index), null, differences);
      }
      for (int index = common; index < actual.size(); index++) {
        compareAt(path.index(index), null, actual.get(index), differences);
      }
      return;
    }
    if (!equivalent(expected, actual)) {
      differences.add(path.difference(ExpectedActualDifference.Kind.CHANGED, expected, actual));
    }
  }

  private static String pointerSegment(String value) {
    return value == null ? "" : value.replace("~", "~0").replace("/", "~1");
  }

  private static String fieldPath(String field) {
    if (field != null && field.matches("[A-Za-z_$][A-Za-z0-9_$-]*")) {
      return field;
    }
    String escaped = field == null ? "" : field.replace("\\", "\\\\").replace("'", "\\'");
    return "['" + escaped + "']";
  }

  private record ComparisonPath(String display, String pointer) {
    private static ComparisonPath root(String expectedKey) {
      return new ComparisonPath(
          "expected." + fieldPath(expectedKey), "/expected/" + pointerSegment(expectedKey));
    }

    private ComparisonPath field(String name) {
      return new ComparisonPath(
          display + "." + fieldPath(name), pointer + "/" + pointerSegment(name));
    }

    private ComparisonPath index(int index) {
      return new ComparisonPath(display + "[" + index + "]", pointer + "/" + index);
    }

    private ExpectedActualDifference difference(
        ExpectedActualDifference.Kind kind, JsonNode expected, JsonNode actual) {
      return new ExpectedActualDifference(display, kind, project(expected), project(actual));
    }

    private JsonNode project(JsonNode value) {
      if (value == null || value.isNull()) {
        return value == null ? null : value.deepCopy();
      }
      return EvidenceSafety.project(value, pointer);
    }
  }
}
