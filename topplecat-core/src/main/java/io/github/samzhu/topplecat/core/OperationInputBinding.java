package io.github.samzhu.topplecat.core;

import java.util.Objects;

/** A compiler-resolved Step parameter bound to a case input and operation location. */
public record OperationInputBinding(
    String name, OperationInputLocation in, int argumentIndex, String jsonPointer) {
  public OperationInputBinding {
    requireText(name, "name");
    in = Objects.requireNonNull(in, "in");
    if (argumentIndex < 0) {
      throw new ToppleCatException("Operation input argument index must not be negative.");
    }
    jsonPointer = jsonPointer == null ? "" : jsonPointer;
    if (!jsonPointer.isEmpty() && !JsonPointerPath.isValid(jsonPointer)) {
      throw new ToppleCatException("Operation input JSON pointer is invalid.");
    }
  }

  private static void requireText(String value, String field) {
    if (value == null || value.isBlank()) {
      throw new ToppleCatException("Operation input " + field + " is required.");
    }
  }
}
