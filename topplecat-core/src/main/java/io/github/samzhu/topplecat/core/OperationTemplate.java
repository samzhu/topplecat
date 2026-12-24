package io.github.samzhu.topplecat.core;

import java.util.List;
import java.util.Objects;

/** One author-declared operation attached to a compiler-resolved Scenario Step. */
public record OperationTemplate(
    String id,
    String target,
    String method,
    String uri,
    String uriFrom,
    String contentType,
    List<String> expected,
    List<OperationInputBinding> inputs) {
  public OperationTemplate {
    requireText(id, "id");
    target = text(target);
    method = text(method);
    uri = text(uri);
    uriFrom = text(uriFrom);
    contentType = text(contentType);
    if (!uri.isEmpty() && !uriFrom.isEmpty()) {
      throw new ToppleCatException("Operation " + id + " cannot declare both uri and uriFrom.");
    }
    expected = List.copyOf(Objects.requireNonNull(expected, "expected"));
    inputs = List.copyOf(Objects.requireNonNull(inputs, "inputs"));
    if (expected.stream().anyMatch(value -> value == null || value.isBlank())) {
      throw new ToppleCatException("Operation " + id + " has a blank expected key.");
    }
    if (expected.stream().distinct().count() != expected.size()) {
      throw new ToppleCatException("Operation " + id + " repeats an expected key.");
    }
    if (inputs.stream().map(OperationInputBinding::name).distinct().count() != inputs.size()) {
      throw new ToppleCatException("Operation " + id + " repeats an input name.");
    }
  }

  private static String text(String value) {
    return value == null ? "" : value;
  }

  private static void requireText(String value, String field) {
    if (value == null || value.isBlank()) {
      throw new ToppleCatException("Operation " + field + " is required.");
    }
  }
}
