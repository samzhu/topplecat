package io.github.samzhu.topplecat.report;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Reviewer-only outcome summary for an acceptance condition. */
public record VerificationAcceptanceCondition(
    String acId,
    String title,
    CaseResultStatus status,
    List<VerificationCase> cases,
    List<ScenarioStepProjection> scenarioSteps,
    Map<String, String> stepMethodSources,
    List<VerificationProperty> properties,
    List<VerificationSafeguard> safeguards,
    List<VerificationMutationDetail> undetectedMutations,
    List<VerificationMutationMissCount> mutationMissCounts,
    QueryFileProjection queryFiles) {
  public VerificationAcceptanceCondition(
      String acId,
      String title,
      CaseResultStatus status,
      List<VerificationCase> cases,
      List<ScenarioStepProjection> scenarioSteps,
      Map<String, String> stepMethodSources,
      List<VerificationProperty> properties,
      List<VerificationSafeguard> safeguards,
      List<VerificationMutationDetail> undetectedMutations) {
    this(
        acId,
        title,
        status,
        cases,
        scenarioSteps,
        stepMethodSources,
        properties,
        safeguards,
        undetectedMutations,
        List.of(),
        QueryFileProjection.empty());
  }

  public VerificationAcceptanceCondition(
      String acId,
      String title,
      CaseResultStatus status,
      List<VerificationCase> cases,
      List<ScenarioStepProjection> scenarioSteps,
      Map<String, String> stepMethodSources,
      List<VerificationProperty> properties,
      List<VerificationSafeguard> safeguards,
      List<VerificationMutationDetail> undetectedMutations,
      QueryFileProjection queryFiles) {
    this(
        acId,
        title,
        status,
        cases,
        scenarioSteps,
        stepMethodSources,
        properties,
        safeguards,
        undetectedMutations,
        List.of(),
        queryFiles);
  }

  public VerificationAcceptanceCondition {
    cases = List.copyOf(cases);
    scenarioSteps = List.copyOf(Objects.requireNonNull(scenarioSteps, "scenarioSteps"));
    int scenarioLength = scenarioSteps.size();
    if (cases.stream()
        .anyMatch(testCase -> testCase.scenarioSentences().size() != scenarioLength)) {
      throw new IllegalArgumentException(
          "Verification case sentences must align with the admitted Scenario.");
    }
    stepMethodSources =
        Collections.unmodifiableMap(
            new LinkedHashMap<>(stepMethodSources == null ? Map.of() : stepMethodSources));
    properties = List.copyOf(properties == null ? List.of() : properties);
    safeguards = List.copyOf(safeguards == null ? List.of() : safeguards);
    undetectedMutations =
        List.copyOf(undetectedMutations == null ? List.of() : undetectedMutations);
    mutationMissCounts = List.copyOf(mutationMissCounts == null ? List.of() : mutationMissCounts);
    queryFiles = queryFiles == null ? QueryFileProjection.empty() : queryFiles;
  }
}
