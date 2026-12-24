package io.github.samzhu.topplecat.core;

import java.util.Objects;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.JsonNodeFactory;

/** One detached JSON value and whether its source was present. */
public record EvidenceValue(boolean present, JsonNode value) {
  public EvidenceValue {
    value = EvidenceSafety.safeProjection(Objects.requireNonNull(value, "value"));
    if (!present && !value.isNull()) {
      throw new ToppleCatException("A missing evidence value must use a JSON null placeholder.");
    }
  }

  public static EvidenceValue present(JsonNode value, String... contexts) {
    return new EvidenceValue(true, safeValue(value, contexts));
  }

  public static EvidenceValue missing() {
    return new EvidenceValue(false, JsonNodeFactory.instance.nullNode());
  }

  private static JsonNode safeValue(JsonNode value, String... contexts) {
    JsonNode safe = Objects.requireNonNull(value, "value").deepCopy();
    if (contexts == null) {
      return EvidenceSafety.safeProjection(safe);
    }
    for (String context : contexts) {
      if (context == null || context.isEmpty()) {
        safe = EvidenceSafety.safeProjection(safe);
      } else {
        safe =
            JsonPointerPath.isValid(context)
                ? EvidenceSafety.project(safe, context)
                : EvidenceSafety.safeProjection(safe);
      }
    }
    return safe;
  }
}
