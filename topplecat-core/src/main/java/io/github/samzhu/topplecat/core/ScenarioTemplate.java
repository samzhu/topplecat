package io.github.samzhu.topplecat.core;

import java.util.List;
import java.util.Objects;

/** Compiler-resolved shape of one {@code @ToppleAcceptanceTest} method. */
public record ScenarioTemplate(
    String scenarioId,
    String acceptanceTestMethodIdentity,
    SourceRef sourceRef,
    List<StepTemplate> steps,
    int scenarioParameterIndex,
    List<ScenarioStage> stageParameters) {
  public ScenarioTemplate {
    requireText(scenarioId, "scenarioId");
    requireText(acceptanceTestMethodIdentity, "acceptanceTestMethodIdentity");
    sourceRef = Objects.requireNonNull(sourceRef, "sourceRef");
    steps = List.copyOf(Objects.requireNonNull(steps, "steps"));
    stageParameters = List.copyOf(Objects.requireNonNull(stageParameters, "stageParameters"));
    if (steps.isEmpty()) {
      throw new ToppleCatException("Scenario " + scenarioId + " requires at least one Stage step.");
    }
    if (scenarioParameterIndex < 0) {
      throw new ToppleCatException("Scenario parameter index is invalid.");
    }
    if (stageParameters.isEmpty()) {
      throw new ToppleCatException("A Scenario template requires concrete Stage parameters.");
    }
  }

  private static void requireText(String value, String field) {
    if (value == null || value.isBlank()) {
      throw new ToppleCatException("Scenario " + field + " is required.");
    }
  }
}
