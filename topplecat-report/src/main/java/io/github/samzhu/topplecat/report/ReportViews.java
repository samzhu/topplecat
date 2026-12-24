package io.github.samzhu.topplecat.report;

import io.github.samzhu.topplecat.core.CaseVisibility;
import io.github.samzhu.topplecat.core.EvidenceGate;
import io.github.samzhu.topplecat.core.EvidenceVerdict;
import io.github.samzhu.topplecat.core.NarrativeStep;
import io.github.samzhu.topplecat.core.OperationTemplate;
import io.github.samzhu.topplecat.core.StepTemplate;
import io.github.samzhu.topplecat.core.ToppleCaseData;
import io.github.samzhu.topplecat.pitest.PitMutationAssessment;
import io.github.samzhu.topplecat.pitest.PitMutationAttribution;
import io.github.samzhu.topplecat.pitest.PitMutationEvidence;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import tools.jackson.databind.JsonNode;

/** Factories that enforce the information boundary before rendering begins. */
public final class ReportViews {
  private ReportViews() {}

  public static VerificationView verification(
      Map<String, String> titles,
      List<ToppleCaseData> cases,
      Map<String, CaseExecution> executions,
      Instant generatedAt) {
    return verification(titles, cases, executions, true, List.of(), generatedAt);
  }

  public static VerificationView verification(
      Map<String, String> titles,
      List<ToppleCaseData> cases,
      Map<String, CaseExecution> executions,
      boolean expectedConsumptionEnforced,
      List<EvidenceGate> gates,
      Instant generatedAt) {
    return verificationWithSources(
        titles,
        cases,
        executions,
        Map.of(),
        Map.of(),
        Map.of(),
        expectedConsumptionEnforced,
        gates,
        generatedAt,
        null,
        OperationNoteIndex.from(List.of()),
        Map.of());
  }

  /**
   * Builds the reviewer projection from compiler templates and an explicit delivery-scope
   * projection.
   */
  public static VerificationView verificationFromTemplates(
      Map<String, String> titles,
      List<ToppleCaseData> cases,
      Map<String, CaseExecution> executions,
      Map<String, List<StepTemplate>> scenarios,
      boolean expectedConsumptionEnforced,
      List<EvidenceGate> gates,
      Instant generatedAt,
      DeliveryScope deliveryScope,
      Map<String, Map<String, String>> stepMethodSources) {
    return verificationFromTemplates(
        titles,
        cases,
        executions,
        scenarios,
        expectedConsumptionEnforced,
        gates,
        generatedAt,
        deliveryScope,
        stepMethodSources,
        ApiDescriptionProjection.empty());
  }

  public static VerificationView verificationFromTemplates(
      Map<String, String> titles,
      List<ToppleCaseData> cases,
      Map<String, CaseExecution> executions,
      Map<String, List<StepTemplate>> scenarios,
      boolean expectedConsumptionEnforced,
      List<EvidenceGate> gates,
      Instant generatedAt,
      DeliveryScope deliveryScope,
      Map<String, Map<String, String>> stepMethodSources,
      ApiDescriptionProjection apiDescriptions) {
    ApiDescriptionProjection descriptions =
        apiDescriptions == null ? ApiDescriptionProjection.empty() : apiDescriptions;
    OperationNoteIndex noteIndex =
        OperationNoteIndex.from(
            descriptions.operationNotes().stream()
                .filter(note -> note.interfaceMethod() == null)
                .toList());
    Map<String, List<ScenarioStepProjection>> occurrences = new LinkedHashMap<>();
    Map<String, Map<String, String>> currentMethodSources = new LinkedHashMap<>();
    scenarios.forEach((acId, steps) -> {
      occurrences.put(acId, steps.stream().map(ScenarioStepProjection::from).toList());
      Map<String, String> sourcesForSteps = new LinkedHashMap<>();
      steps.forEach(step -> {
        String source = stepMethodSources.getOrDefault(acId, Map.of()).get(step.stepId());
        if (source != null) {
          sourcesForSteps.put(step.stepId(), source);
        }
      });
      if (!sourcesForSteps.isEmpty()) {
        currentMethodSources.put(acId, sourcesForSteps);
      }
    });
    return verificationWithSources(
        titles,
        cases,
        executions,
        occurrences,
        currentMethodSources,
        scenarios,
        expectedConsumptionEnforced,
        gates,
        generatedAt,
        deliveryScope,
        noteIndex,
        descriptions.queryFilesByAc());
  }

  private static VerificationView verificationWithSources(
      Map<String, String> titles,
      List<ToppleCaseData> cases,
      Map<String, CaseExecution> executions,
      Map<String, List<ScenarioStepProjection>> scenarioSteps,
      Map<String, Map<String, String>> stepMethodSources,
      Map<String, List<StepTemplate>> scenarioTemplates,
      boolean expectedConsumptionEnforced,
      List<EvidenceGate> gates,
      Instant generatedAt,
      DeliveryScope deliveryScope,
      OperationNoteIndex operationNotes,
      Map<String, QueryFileProjection> queryFiles) {
    Map<String, List<ToppleCaseData>> byAc = group(cases);
    List<VerificationAcceptanceCondition> acs = new ArrayList<>();
    for (Map.Entry<String, List<ToppleCaseData>> entry : byAc.entrySet()) {
      List<VerificationCase> rows =
          entry.getValue().stream()
              .map(row -> {
                CaseExecution execution =
                    executions.getOrDefault(row.caseId(), CaseExecution.notReported());
                Map<String, String> consumption = new LinkedHashMap<>();
                row.expected()
                    .propertyNames()
                    .forEach(key ->
                        consumption.put(
                            key, execution.expectedConsumption().getOrDefault(key, "UNKNOWN")));
                List<String> resolvedSentences =
                    ReviewScenarioResolver.resolve(
                            scenarioTemplates.getOrDefault(row.acId(), List.of()),
                            row.inputs(),
                            row.expected())
                        .stream()
                        .map(ScenarioStepProjection::sentence)
                        .toList();
                return new VerificationCase(
                    row.caseId(),
                    row.visibility(),
                    row.inputs(),
                    row.expected(),
                    execution.status(),
                    execution.narrativeRecorded(),
                    consumption,
                    execution.steps(),
                    execution.failure(),
                    resolvedSentences,
                    operationNotesForCase(
                        operationNotes,
                        row.acId(),
                        row.visibility(),
                        scenarioTemplates.getOrDefault(row.acId(), List.of()),
                        row.expected()));
              })
              .toList();
      CaseResultStatus status =
          rows.stream().map(VerificationCase::status).anyMatch(CaseResultStatus.FAIL::equals)
              ? CaseResultStatus.FAIL
              : rows.stream().map(VerificationCase::status).allMatch(CaseResultStatus.PASS::equals)
                  ? CaseResultStatus.PASS
                  : CaseResultStatus.NOT_REPORTED;
      acs.add(
          new VerificationAcceptanceCondition(
              entry.getKey(),
              title(titles, entry.getKey()),
              status,
              rows,
              scenarioSteps.getOrDefault(entry.getKey(), List.of()),
              stepMethodSources.getOrDefault(entry.getKey(), Map.of()),
              List.of(),
              List.of(),
              List.of(),
              queryFiles.getOrDefault(entry.getKey(), QueryFileProjection.empty())));
    }
    acs.sort(
        Comparator.comparing(
                (VerificationAcceptanceCondition ac) -> ac.status() != CaseResultStatus.FAIL)
            .thenComparing(VerificationAcceptanceCondition::acId));
    CaseResultStatus verdict = suiteVerdict(acs, gates);
    return new VerificationView(
        VerificationView.SCHEMA_VERSION,
        generatedAt,
        verdict,
        expectedConsumptionEnforced,
        gates,
        acs,
        deliveryScope,
        null,
        null,
        null);
  }

  /**
   * Joins independently collected Property execution evidence without placing it in case-row
   * models.
   */
  public static VerificationView withVerificationProperties(
      VerificationView view, Map<String, List<VerificationProperty>> properties) {
    List<VerificationAcceptanceCondition> acceptanceConditions =
        view.acceptanceConditions().stream()
            .map(ac -> {
              List<VerificationProperty> attached = properties.getOrDefault(ac.acId(), List.of());
              CaseResultStatus status =
                  attached.stream().anyMatch(property -> property.status().equals("FAIL"))
                      ? CaseResultStatus.FAIL
                      : ac.status() == CaseResultStatus.FAIL
                          ? CaseResultStatus.FAIL
                          : attached.stream()
                                      .anyMatch(property -> property.status().equals("INCOMPLETE"))
                                  || ac.status() == CaseResultStatus.NOT_REPORTED
                              ? CaseResultStatus.NOT_REPORTED
                              : CaseResultStatus.PASS;
              return new VerificationAcceptanceCondition(
                  ac.acId(),
                  ac.title(),
                  status,
                  ac.cases(),
                  ac.scenarioSteps(),
                  ac.stepMethodSources(),
                  attached,
                  ac.safeguards(),
                  ac.undetectedMutations(),
                  ac.mutationMissCounts(),
                  ac.queryFiles());
            })
            .sorted(
                Comparator.comparing((VerificationAcceptanceCondition ac) ->
                        ac.status() != CaseResultStatus.FAIL)
                    .thenComparing(VerificationAcceptanceCondition::acId))
            .toList();
    CaseResultStatus verdict = suiteVerdict(acceptanceConditions, view.gates());
    return new VerificationView(
        VerificationView.SCHEMA_VERSION,
        view.generatedAt(),
        verdict,
        view.expectedConsumptionEnforced(),
        view.gates(),
        acceptanceConditions,
        view.deliveryScope(),
        view.mutationAttribution(),
        view.mutationObservation(),
        view.run(),
        view.mutationSummary());
  }

  /** Adds reviewer-only raw PIT attribution after the mutation producer result is available. */
  public static VerificationView withMutationAttribution(
      VerificationView view, PitMutationAttribution mutationAttribution) {
    return withMutationAttribution(view, mutationAttribution, null);
  }

  /** Adds PIT evidence and its separate, allowlisted producer observation. */
  public static VerificationView withMutationAttribution(
      VerificationView view,
      PitMutationAttribution mutationAttribution,
      VerificationMutationObservation mutationObservation) {
    EvidenceVerdict mutationVerdict = gate(view.gates(), "MUTATION").verdict();
    if (gate(view.gates(), "CONTRACT_INTEGRITY").verdict() != EvidenceVerdict.PASS
        || mutationVerdict != EvidenceVerdict.INCOMPLETE) {
      mutationObservation = null;
    }
    VerificationView attached =
        new VerificationView(
            VerificationView.SCHEMA_VERSION,
            view.generatedAt(),
            view.verdict(),
            view.expectedConsumptionEnforced(),
            view.gates(),
            view.acceptanceConditions(),
            view.deliveryScope(),
            mutationAttribution,
            mutationObservation,
            view.run(),
            mutationSummary(view, mutationAttribution));
    return withAcSafeguards(attached);
  }

  /** Projects already-assessed safeguard evidence into the fixed order of every AC card. */
  private static VerificationView withAcSafeguards(VerificationView view) {
    Map<String, PitMutationAssessment> mutations =
        view.mutationAttribution() == null || view.mutationSummary() == null
            ? Map.of()
            : view.mutationAttribution().assessments().stream()
                .collect(
                    java.util.stream.Collectors.toMap(
                        PitMutationAssessment::acId, item -> item, (left, right) -> left));
    List<VerificationAcceptanceCondition> assessed =
        view.acceptanceConditions().stream()
            .map(ac ->
                assessAc(
                    ac,
                    view.gates(),
                    mutations.get(ac.acId()),
                    view.mutationSummary() == null ? null : view.mutationAttribution(),
                    view.mutationObservation()))
            .sorted(
                Comparator.comparing((VerificationAcceptanceCondition ac) ->
                        ac.status() == CaseResultStatus.PASS)
                    .thenComparing(ac -> ac.status() == CaseResultStatus.NOT_REPORTED)
                    .thenComparing(VerificationAcceptanceCondition::acId))
            .toList();
    return new VerificationView(
        VerificationView.SCHEMA_VERSION,
        view.generatedAt(),
        suiteVerdict(assessed, view.gates()),
        view.expectedConsumptionEnforced(),
        view.gates(),
        assessed,
        view.deliveryScope(),
        view.mutationAttribution(),
        view.mutationObservation(),
        view.run(),
        view.mutationSummary());
  }

  private static VerificationAcceptanceCondition assessAc(
      VerificationAcceptanceCondition ac,
      List<EvidenceGate> gates,
      PitMutationAssessment mutation,
      PitMutationAttribution mutationAttribution,
      VerificationMutationObservation mutationObservation) {
    List<VerificationMutationDetail> undetectedMutations =
        undetectedMutations(ac.acId(), mutationAttribution);
    List<VerificationSafeguard> safeguards =
        List.of(
            caseSafeguard(
                "PUBLIC_ACCEPTANCE",
                "JUNIT",
                ac.cases().stream()
                    .filter(testCase -> testCase.visibility() == CaseVisibility.PUBLIC)
                    .toList(),
                gates),
            caseSafeguard(
                "HIDDEN_TESTS",
                "REVIEWER_JUNIT",
                ac.cases().stream()
                    .filter(testCase -> testCase.visibility() == CaseVisibility.HIDDEN)
                    .toList(),
                gates),
            expectedSafeguard(ac, gates),
            propertySafeguard(ac, gates),
            mutationSafeguard(
                mutation, gate(gates, "MUTATION"), gate(gates, "JUNIT"), mutationObservation));
    CaseResultStatus status =
        safeguards.stream().anyMatch(item -> item.verdict() == EvidenceVerdict.FAIL)
            ? CaseResultStatus.FAIL
            : safeguards.stream().anyMatch(item -> item.verdict() == EvidenceVerdict.INCOMPLETE)
                ? CaseResultStatus.NOT_REPORTED
                : CaseResultStatus.PASS;
    return new VerificationAcceptanceCondition(
        ac.acId(),
        ac.title(),
        status,
        ac.cases(),
        ac.scenarioSteps(),
        ac.stepMethodSources(),
        ac.properties(),
        safeguards,
        undetectedMutations,
        mutationMissCounts(undetectedMutations),
        ac.queryFiles());
  }

  private static VerificationSafeguard caseSafeguard(
      String name, String gateName, List<VerificationCase> cases, List<EvidenceGate> gates) {
    EvidenceGate gate = gate(gates, gateName);
    if (cases.stream().anyMatch(item -> item.status() == CaseResultStatus.FAIL)) {
      return safeguard(
          name,
          EvidenceVerdict.FAIL,
          VerificationSafeguardOutcome.PROBLEM_FOUND,
          VerificationSafeguardReason.CASE_FAILED,
          "A case in this acceptance run failed.",
          gateName);
    }
    if (!cases.isEmpty()
        && cases.stream().allMatch(item -> item.status() == CaseResultStatus.PASS)) {
      if (name.equals("PUBLIC_ACCEPTANCE")
          && cases.stream().anyMatch(item -> !item.narrativeRecorded())) {
        return safeguard(
            name,
            EvidenceVerdict.INCOMPLETE,
            VerificationSafeguardOutcome.UNABLE_TO_ASSESS,
            VerificationSafeguardReason.NARRATIVE_RECORD_MISSING,
            "JUnit passed this public acceptance case, but this run's operation steps are missing.",
            gateName);
      }
      return safeguard(
          name,
          EvidenceVerdict.PASS,
          VerificationSafeguardOutcome.PASSED,
          VerificationSafeguardReason.ALL_CASES_PASSED,
          "All recorded cases passed.",
          gateName);
    }
    return absentSafeguard(
        name,
        gate,
        gateName,
        VerificationSafeguardReason.NO_CASE_EVIDENCE,
        "No current case evidence was recorded for this AC.");
  }

  private static VerificationSafeguard expectedSafeguard(
      VerificationAcceptanceCondition ac, List<EvidenceGate> gates) {
    EvidenceGate gate = gate(gates, "EXPECTED_CONSUMPTION");
    boolean hasExpected = ac.cases().stream().anyMatch(testCase -> !testCase.expected().isEmpty());
    boolean unverified =
        ac.cases().stream()
            .flatMap(testCase -> testCase.expectedConsumption().values().stream())
            .anyMatch(state -> !"ASSERTED".equals(state));
    boolean missing =
        ac.cases().stream()
            .flatMap(testCase -> testCase.expectedConsumption().values().stream())
            .anyMatch("UNKNOWN"::equals);
    if (missing) {
      return safeguard(
          "EXPECTED_RESULT_CHECK",
          EvidenceVerdict.INCOMPLETE,
          VerificationSafeguardOutcome.UNABLE_TO_ASSESS,
          VerificationSafeguardReason.EXPECTED_COMPARISON_MISSING,
          "The current run did not record an expected-result comparison for this AC.",
          "EXPECTED_CONSUMPTION");
    }
    if (unverified) {
      return safeguard(
          "EXPECTED_RESULT_CHECK",
          EvidenceVerdict.FAIL,
          VerificationSafeguardOutcome.PROBLEM_FOUND,
          VerificationSafeguardReason.EXPECTED_NOT_COMPARED,
          "An authored expected result was read or declared but not compared with the actual"
              + " result.",
          "EXPECTED_CONSUMPTION");
    }
    if (hasExpected && !ac.cases().isEmpty()) {
      return safeguard(
          "EXPECTED_RESULT_CHECK",
          EvidenceVerdict.PASS,
          VerificationSafeguardOutcome.COMPARISON_COMPLETED,
          VerificationSafeguardReason.EXPECTED_COMPARISON_COMPLETED,
          "Every authored expected result was compared with the program's actual result.",
          "EXPECTED_CONSUMPTION");
    }
    return absentSafeguard(
        "EXPECTED_RESULT_CHECK",
        gate,
        "EXPECTED_CONSUMPTION",
        VerificationSafeguardReason.NO_EXPECTED_RESULT,
        "This AC has no authored expected result to check.");
  }

  private static VerificationSafeguard propertySafeguard(
      VerificationAcceptanceCondition ac, List<EvidenceGate> gates) {
    EvidenceGate gate = gate(gates, "PROPERTY");
    if (ac.properties().stream().anyMatch(property -> "FAIL".equals(property.status()))) {
      return safeguard(
          "PROPERTY_BASED_TESTING",
          EvidenceVerdict.FAIL,
          VerificationSafeguardOutcome.PROBLEM_FOUND,
          VerificationSafeguardReason.PROPERTY_COUNTEREXAMPLE,
          "A generated input violated the authored Property rule.",
          "PROPERTY");
    }
    if (ac.properties().stream().anyMatch(property -> "INCOMPLETE".equals(property.status()))) {
      return safeguard(
          "PROPERTY_BASED_TESTING",
          EvidenceVerdict.INCOMPLETE,
          VerificationSafeguardOutcome.UNABLE_TO_ASSESS,
          VerificationSafeguardReason.PROPERTY_EVIDENCE_INCOMPLETE,
          "Property-Based Testing did not produce complete current-run evidence.",
          "PROPERTY");
    }
    if (!ac.properties().isEmpty()) {
      return safeguard(
          "PROPERTY_BASED_TESTING",
          EvidenceVerdict.PASS,
          VerificationSafeguardOutcome.PASSED,
          VerificationSafeguardReason.PROPERTY_COMPLETED,
          "All completed generated inputs satisfied the authored Property rule.",
          "PROPERTY");
    }
    return absentSafeguard(
        "PROPERTY_BASED_TESTING",
        gate,
        "PROPERTY",
        VerificationSafeguardReason.NO_PROPERTY,
        "This AC has no Property declaration in the current scope.");
  }

  private static VerificationSafeguard mutationSafeguard(
      PitMutationAssessment assessment,
      EvidenceGate gate,
      EvidenceGate publicAcceptanceGate,
      VerificationMutationObservation observation) {
    if (gate.verdict() == EvidenceVerdict.DISABLED
        || gate.verdict() == EvidenceVerdict.INCOMPLETE
        || gate.verdict() == EvidenceVerdict.NOT_APPLICABLE) {
      VerificationSafeguardReason unavailableReason =
          mutationUnavailableReason(gate, publicAcceptanceGate, observation);
      return absentSafeguard("MUTATION_TESTING", gate, "MUTATION", unavailableReason, "");
    }
    if (assessment == null) {
      return absentSafeguard(
          "MUTATION_TESTING",
          gate,
          "MUTATION",
          VerificationSafeguardReason.NO_MUTATION_ATTRIBUTED,
          "No mutation was exactly attributed to this AC in the current run.");
    }
    if (assessment.attributionGap()) {
      return safeguard(
          "MUTATION_TESTING",
          EvidenceVerdict.NOT_APPLICABLE,
          VerificationSafeguardOutcome.NOT_APPLICABLE,
          VerificationSafeguardReason.MUTATION_ATTRIBUTION_GAP,
          "No mutation was exactly attributed to this Acceptance Method in the current run.",
          "MUTATION");
    }
    if (assessment.killedByAcceptanceMethodMutantCount() < assessment.coveredMutantCount()) {
      return safeguard(
          "MUTATION_TESTING",
          EvidenceVerdict.FAIL,
          VerificationSafeguardOutcome.PROBLEM_FOUND,
          VerificationSafeguardReason.MUTATION_NOT_DETECTED,
          "This rule missed at least one change linked to its public acceptance method.",
          "MUTATION");
    }
    return safeguard(
        "MUTATION_TESTING",
        EvidenceVerdict.PASS,
        VerificationSafeguardOutcome.PASSED,
        VerificationSafeguardReason.MUTATION_DETECTED,
        "Every attributed altered program made this AC's public acceptance fail as expected.",
        "MUTATION");
  }

  private static VerificationSafeguardReason mutationUnavailableReason(
      EvidenceGate gate,
      EvidenceGate publicAcceptanceGate,
      VerificationMutationObservation observation) {
    if (gate.verdict() == EvidenceVerdict.INCOMPLETE
        && publicAcceptanceGate.verdict() == EvidenceVerdict.FAIL) {
      return VerificationSafeguardReason.MUTATION_BASELINE_FAILED;
    }
    if (gate.verdict() == EvidenceVerdict.INCOMPLETE && observation != null) {
      return switch (observation.kind()) {
        case PREPARATION_AMBIGUOUS_SELECTED_METHODS ->
            VerificationSafeguardReason.MUTATION_PREPARATION_AMBIGUOUS;
        case ORIGINAL_PROGRAM_COVERAGE_FAILED ->
            VerificationSafeguardReason.MUTATION_ORIGINAL_PROGRAM_FAILED;
        case COMPLETED_WITHOUT_MUTANTS -> VerificationSafeguardReason.MUTATION_NO_MUTANTS;
        case UNKNOWN -> VerificationSafeguardReason.MUTATION_EVIDENCE_UNAVAILABLE;
      };
    }
    return VerificationSafeguardReason.MUTATION_EVIDENCE_UNAVAILABLE;
  }

  private static List<VerificationMutationDetail> undetectedMutations(
      String acId, PitMutationAttribution attribution) {
    if (attribution == null) {
      return List.of();
    }
    List<VerificationMutationDetail> result = new ArrayList<>();
    List<PitMutationEvidence> mutations = attribution.mutations();
    for (int index = 0; index < mutations.size(); index++) {
      PitMutationEvidence mutation = mutations.get(index);
      if (!mutation.attributedAcceptanceConditionIds().contains(acId)
          || mutation.detectedAcceptanceConditionIds().contains(acId)) {
        continue;
      }
      Replacement replacement = replacement(mutation);
      result.add(
          new VerificationMutationDetail(
              index + 1,
              mutation.status(),
              mutation.detected(),
              mutation.mutatedClass(),
              mutation.sourceFile(),
              mutation.mutatedMethod(),
              mutation.methodDescription(),
              mutation.lineNumber(),
              mutation.block(),
              mutation.index(),
              mutation.description(),
              mutation.originalSourceLine(),
              replacement.before(),
              replacement.after(),
              mutationClassification(mutation, acId)));
    }
    return List.copyOf(result);
  }

  private static VerificationMutationClassification mutationClassification(
      PitMutationEvidence mutation, String acId) {
    if (mutation.status().equals("SURVIVED")) return VerificationMutationClassification.SURVIVED;
    if (mutation.status().equals("TIMED_OUT")) return VerificationMutationClassification.TIMED_OUT;
    if (mutation.status().equals("KILLED")) {
      return mutation.detectedAcceptanceConditionIds().stream().anyMatch(id -> !id.equals(acId))
          ? VerificationMutationClassification.KILLED_BY_OTHER_AC
          : VerificationMutationClassification.KILLED_WITHOUT_MATCHED_AC;
    }
    return VerificationMutationClassification.OTHER_STATUS;
  }

  private static List<VerificationMutationMissCount> mutationMissCounts(
      List<VerificationMutationDetail> details) {
    record Key(VerificationMutationClassification classification, String status) {}
    Map<Key, Integer> counts = new LinkedHashMap<>();
    for (VerificationMutationDetail detail : details) {
      Key key = new Key(detail.classification(), detail.pitStatus());
      counts.merge(key, 1, Integer::sum);
    }
    return counts.entrySet().stream()
        .map(entry ->
            new VerificationMutationMissCount(
                entry.getKey().classification(), entry.getKey().status(), entry.getValue()))
        .toList();
  }

  private static VerificationMutationSummary mutationSummary(
      VerificationView view, PitMutationAttribution attribution) {
    if (attribution == null
        || gate(view.gates(), "CONTRACT_INTEGRITY").verdict() != EvidenceVerdict.PASS
        || gate(view.gates(), "JUNIT").verdict() != EvidenceVerdict.PASS) {
      return null;
    }
    EvidenceVerdict verdict = gate(view.gates(), "MUTATION").verdict();
    if (verdict != EvidenceVerdict.PASS && verdict != EvidenceVerdict.FAIL) return null;
    if (attribution.producerMutationCount() == 0) return null;
    record StatusCounts(int total, int attributable, int missedByAtLeastOneAc) {
      StatusCounts add(boolean hasAttribution, boolean missed) {
        return new StatusCounts(
            total + 1,
            attributable + (hasAttribution ? 1 : 0),
            missedByAtLeastOneAc + (missed ? 1 : 0));
      }
    }
    Map<String, StatusCounts> statuses = new LinkedHashMap<>();
    for (String common : List.of("KILLED", "SURVIVED", "TIMED_OUT", "NO_COVERAGE")) {
      statuses.put(common, new StatusCounts(0, 0, 0));
    }
    int attributed = 0;
    int distinctMisses = 0;
    int acMisses = 0;
    for (PitMutationEvidence mutation : attribution.mutations()) {
      boolean hasAttribution = !mutation.attributedAcceptanceConditionIds().isEmpty();
      if (hasAttribution) {
        attributed++;
      }
      int misses =
          (int)
              mutation.attributedAcceptanceConditionIds().stream()
                  .filter(ac -> !mutation.detectedAcceptanceConditionIds().contains(ac))
                  .count();
      if (misses > 0) distinctMisses++;
      statuses.compute(
          mutation.status(),
          (ignored, counts) ->
              (counts == null ? new StatusCounts(0, 0, 0) : counts)
                  .add(hasAttribution, misses > 0));
      acMisses += misses;
    }
    List<VerificationPitStatusSummary> pitStatuses =
        statuses.entrySet().stream()
            .map(entry ->
                new VerificationPitStatusSummary(
                    entry.getKey(),
                    entry.getValue().total(),
                    entry.getValue().attributable(),
                    entry.getValue().missedByAtLeastOneAc()))
            .toList();
    return new VerificationMutationSummary(
        pitStatuses, attribution.producerMutationCount(), attributed, distinctMisses, acMisses);
  }

  /** Identifies only replacements supported by both the PIT description and the original line. */
  private static Replacement replacement(PitMutationEvidence mutation) {
    String sourceLine = mutation.originalSourceLine();
    if (sourceLine == null || sourceLine.isBlank()) {
      return Replacement.NONE;
    }
    String description = mutation.description().toLowerCase(Locale.ROOT);
    List<Replacement> candidates =
        List.of(
            new Replacement("+", "-", "addition with subtraction"),
            new Replacement("-", "+", "subtraction with addition"),
            new Replacement("*", "/", "multiplication with division"),
            new Replacement("/", "*", "division with multiplication"),
            new Replacement("%", "*", "modulus with multiplication"),
            new Replacement("<", ">", "less than with greater than"),
            new Replacement(">", "<", "greater than with less than"),
            new Replacement("<=", ">=", "less than or equal with greater than or equal"),
            new Replacement(">=", "<=", "greater than or equal with less than or equal"),
            new Replacement("==", "!=", "equality with inequality"),
            new Replacement("!=", "==", "inequality with equality"));
    return candidates.stream()
        .filter(candidate -> description.contains(candidate.descriptionPhrase()))
        .filter(candidate -> sourceLine.contains(candidate.before()))
        .findFirst()
        .orElseGet(() -> {
          String marker = "replaced return value with";
          int markerIndex = description.indexOf(marker);
          if (markerIndex >= 0 && sourceLine.stripLeading().startsWith("return")) {
            String after = mutation.description().substring(markerIndex + marker.length()).trim();
            return after.isBlank()
                ? Replacement.NONE
                : new Replacement("the original return value", after);
          }
          return Replacement.NONE;
        });
  }

  private record Replacement(String before, String after, String descriptionPhrase) {
    private static final Replacement NONE = new Replacement(null, null, "");

    private Replacement(String before, String after) {
      this(before, after, "");
    }
  }

  private static VerificationSafeguard safeguard(
      String name,
      EvidenceVerdict verdict,
      VerificationSafeguardOutcome outcome,
      VerificationSafeguardReason reason,
      String explanation,
      String technicalGate) {
    return new VerificationSafeguard(name, verdict, outcome, reason, explanation, technicalGate);
  }

  private static VerificationSafeguard absentSafeguard(
      String name,
      EvidenceGate gate,
      String technicalGate,
      VerificationSafeguardReason absentReason,
      String availableExplanation) {
    if (gate.verdict() == EvidenceVerdict.DISABLED
        || gate.verdict() == EvidenceVerdict.INCOMPLETE
        || gate.verdict() == EvidenceVerdict.NOT_APPLICABLE) {
      VerificationSafeguardOutcome outcome =
          gate.verdict() == EvidenceVerdict.DISABLED
              ? VerificationSafeguardOutcome.DISABLED
              : gate.verdict() == EvidenceVerdict.NOT_APPLICABLE
                  ? VerificationSafeguardOutcome.NOT_APPLICABLE
                  : VerificationSafeguardOutcome.UNABLE_TO_ASSESS;
      VerificationSafeguardReason presentationReason =
          switch (absentReason) {
            case MUTATION_BASELINE_FAILED,
                MUTATION_EVIDENCE_UNAVAILABLE,
                MUTATION_PREPARATION_AMBIGUOUS,
                MUTATION_ORIGINAL_PROGRAM_FAILED,
                MUTATION_NO_MUTANTS ->
                absentReason;
            default -> VerificationSafeguardReason.GATE_RECORDED;
          };
      return safeguard(
          name,
          gate.verdict(),
          outcome,
          presentationReason,
          presentationReason == VerificationSafeguardReason.GATE_RECORDED
              ? reason(gate)
              : availableExplanation,
          technicalGate);
    }
    return safeguard(
        name,
        EvidenceVerdict.NOT_APPLICABLE,
        VerificationSafeguardOutcome.NOT_APPLICABLE,
        absentReason,
        availableExplanation,
        technicalGate);
  }

  private static EvidenceGate gate(List<EvidenceGate> gates, String name) {
    return gates.stream()
        .filter(item -> name.equals(item.name()))
        .findFirst()
        .orElse(
            new EvidenceGate(
                name, EvidenceVerdict.INCOMPLETE, "Current-run evidence is unavailable."));
  }

  private static String reason(EvidenceGate gate) {
    return gate.reason() == null || gate.reason().isBlank()
        ? "Current-run evidence did not establish this safeguard."
        : gate.reason();
  }

  /** Adds run identity and counts after all case and Gate evidence is available. */
  public static VerificationView withRun(
      VerificationView view, String runId, Instant startedAt, Instant finishedAt) {
    int failedGates =
        (int) view.gates().stream().filter(gate -> gate.verdict() == EvidenceVerdict.FAIL).count();
    int incompleteGates =
        (int)
            view.gates().stream()
                .filter(gate -> gate.verdict() == EvidenceVerdict.INCOMPLETE)
                .count();
    int failedAcs =
        (int)
            view.acceptanceConditions().stream()
                .filter(ac -> ac.status() == CaseResultStatus.FAIL)
                .count();
    int failedCases =
        (int)
            view.acceptanceConditions().stream()
                .flatMap(ac -> ac.cases().stream())
                .filter(testCase -> testCase.status() == CaseResultStatus.FAIL)
                .count();
    int passedAcs =
        (int)
            view.acceptanceConditions().stream()
                .filter(ac -> ac.status() == CaseResultStatus.PASS)
                .count();
    int incompleteAcs =
        (int)
            view.acceptanceConditions().stream()
                .filter(ac -> ac.status() == CaseResultStatus.NOT_REPORTED)
                .count();
    List<VerificationCase> publicCases =
        view.acceptanceConditions().stream()
            .flatMap(ac -> ac.cases().stream())
            .filter(testCase -> testCase.visibility() == CaseVisibility.PUBLIC)
            .toList();
    int passedPublicCases =
        (int)
            publicCases.stream()
                .filter(testCase -> testCase.status() == CaseResultStatus.PASS)
                .count();
    EvidenceGate junit = gate(view.gates(), "JUNIT");
    boolean publicFailureWithoutFailedCase =
        junit.verdict() == EvidenceVerdict.FAIL
            && publicCases.stream()
                .noneMatch(testCase -> testCase.status() == CaseResultStatus.FAIL);
    return new VerificationView(
        VerificationView.SCHEMA_VERSION,
        view.generatedAt(),
        view.verdict(),
        view.expectedConsumptionEnforced(),
        view.gates(),
        view.acceptanceConditions(),
        view.deliveryScope(),
        view.mutationAttribution(),
        view.mutationObservation(),
        new VerificationRunSummary(
            runId,
            startedAt,
            finishedAt,
            failedGates,
            incompleteGates,
            failedAcs,
            failedCases,
            passedAcs,
            incompleteAcs,
            publicCases.size(),
            passedPublicCases,
            publicFailureWithoutFailedCase),
        view.mutationSummary());
  }

  private static CaseResultStatus suiteVerdict(
      List<VerificationAcceptanceCondition> acs, List<EvidenceGate> gates) {
    boolean failedGate = gates.stream().anyMatch(gate -> gate.verdict() == EvidenceVerdict.FAIL);
    boolean failedCase = acs.stream().anyMatch(ac -> ac.status() == CaseResultStatus.FAIL);
    if (failedGate || failedCase) {
      return CaseResultStatus.FAIL;
    }
    boolean incompleteGate =
        gates.stream()
            .anyMatch(gate ->
                gate.verdict() != EvidenceVerdict.PASS
                    && gate.verdict() != EvidenceVerdict.DISABLED
                    && gate.verdict() != EvidenceVerdict.NOT_APPLICABLE);
    boolean completeCases =
        !acs.isEmpty() && acs.stream().allMatch(ac -> ac.status() == CaseResultStatus.PASS);
    return !incompleteGate && completeCases ? CaseResultStatus.PASS : CaseResultStatus.NOT_REPORTED;
  }

  /** Builds the executable reviewer projection for one checked Java class. */
  public static ReviewView review(
      Map<String, String> titles,
      List<ToppleCaseData> cases,
      Map<String, ReviewMethod> methods,
      Map<String, List<StepTemplate>> templates,
      Instant generatedAt,
      DeliveryScope deliveryScope) {
    return review(
        titles,
        cases,
        methods,
        templates,
        generatedAt,
        deliveryScope,
        ApiDescriptionProjection.empty());
  }

  public static ReviewView review(
      Map<String, String> titles,
      List<ToppleCaseData> cases,
      Map<String, ReviewMethod> methods,
      Map<String, List<StepTemplate>> templates,
      Instant generatedAt,
      DeliveryScope deliveryScope,
      ApiDescriptionProjection apiDescriptions) {
    ApiDescriptionProjection descriptions =
        apiDescriptions == null ? ApiDescriptionProjection.empty() : apiDescriptions;
    OperationNoteIndex noteIndex = OperationNoteIndex.from(descriptions.operationNotes());
    Map<String, List<ToppleCaseData>> byAc = group(cases);
    java.util.LinkedHashSet<String> acIds = new java.util.LinkedHashSet<>();
    acIds.addAll(titles.keySet());
    acIds.addAll(byAc.keySet());
    acIds.addAll(methods.keySet());
    List<ReviewAcceptanceCondition> acceptanceConditions = new ArrayList<>();
    for (String acId : acIds) {
      List<ReviewCase> rows =
          byAc.getOrDefault(acId, List.of()).stream()
              .map(row ->
                  new ReviewCase(
                      row.visibility(),
                      row.caseId(),
                      row.inputs(),
                      row.expected(),
                      ReviewScenarioResolver.resolve(
                          templates.getOrDefault(acId, List.of()), row.inputs(), row.expected()),
                      operationNotesForCase(
                          noteIndex,
                          row.acId(),
                          row.visibility(),
                          templates.getOrDefault(acId, List.of()),
                          row.expected())))
              .toList();
      acceptanceConditions.add(
          new ReviewAcceptanceCondition(
              acId,
              title(titles, acId),
              rows,
              methods.getOrDefault(acId, new ReviewMethod(List.of(), "")),
              List.of(),
              descriptions.queryFilesByAc().getOrDefault(acId, QueryFileProjection.empty())));
    }
    return new ReviewView(
        ReviewView.SCHEMA_VERSION, generatedAt, acceptanceConditions, deliveryScope, List.of());
  }

  /** Adds static Property source cards to a reviewer-only review projection. */
  public static ReviewView withReviewProperties(
      ReviewView view, Map<String, List<ReviewProperty>> properties) {
    List<ReviewAcceptanceCondition> acceptanceConditions =
        view.acceptanceConditions().stream()
            .map(ac ->
                new ReviewAcceptanceCondition(
                    ac.acId(),
                    ac.title(),
                    ac.cases(),
                    ac.method(),
                    properties.getOrDefault(ac.acId(), List.of()),
                    ac.queryFiles()))
            .toList();
    return new ReviewView(
        ReviewView.SCHEMA_VERSION,
        view.generatedAt(),
        acceptanceConditions,
        view.deliveryScope(),
        view.contractQualityAdvisories());
  }

  /** Adds reviewer-only, non-blocking expected-output observations to Spec Review. */
  public static ReviewView withContractQualityAdvisories(
      ReviewView view, List<io.github.samzhu.topplecat.core.ContractQualityAdvisory> advisories) {
    return new ReviewView(
        ReviewView.SCHEMA_VERSION,
        view.generatedAt(),
        view.acceptanceConditions(),
        view.deliveryScope(),
        advisories);
  }

  private static List<ReviewCase.OperationNoteProjection> operationNotesForCase(
      OperationNoteIndex notes,
      String acId,
      CaseVisibility visibility,
      List<StepTemplate> scenario,
      JsonNode expected) {
    if (visibility != CaseVisibility.PUBLIC || notes.isEmpty()) {
      return List.of();
    }
    List<ReviewCase.OperationNoteProjection> projections = new ArrayList<>();
    for (int stepIndex = 0; stepIndex < scenario.size(); stepIndex++) {
      StepTemplate step = scenario.get(stepIndex);
      for (OperationTemplate operation : step.operations()) {
        OperationNote.Site site =
            new OperationNote.Site(acId, stepIndex, step.stepId(), operation.id());
        for (OperationNote note : notes.at(site)) {
          if (noteMatchesCase(note, operation, scenario, expected)) {
            projections.add(ReviewCase.OperationNoteProjection.from(note));
          }
        }
      }
    }
    return List.copyOf(projections);
  }

  private static boolean noteMatchesCase(
      OperationNote note,
      OperationTemplate operation,
      List<StepTemplate> scenario,
      JsonNode expected) {
    OperationNote.Slot slot = note.slot();
    if (slot instanceof OperationNote.Summary) return true;
    if (slot instanceof OperationNote.Input input) {
      return operation.inputs().contains(input.binding());
    }
    if (slot instanceof OperationNote.Expected value) {
      return operation.expected().contains(value.expectedKey())
          && !expected.path(value.expectedKey()).at(value.pointer()).isMissingNode();
    }
    OperationNote.Observed value = (OperationNote.Observed) slot;
    return scenario.stream()
        .flatMap(template -> template.checks().stream())
        .anyMatch(check ->
            (check.operation().equals(operation.id()) && check.field().equals(value.pointer()))
                || (check.otherOperation().equals(operation.id())
                    && check.otherField().equals(value.pointer())));
  }

  private record OperationNoteIndex(Map<OperationNote.Site, List<OperationNote>> bySite) {
    private static OperationNoteIndex from(List<OperationNote> notes) {
      Map<OperationNote.Site, List<OperationNote>> bySite = new LinkedHashMap<>();
      OperationNote.unambiguous(notes)
          .forEach(
              note -> bySite.computeIfAbsent(note.site(), ignored -> new ArrayList<>()).add(note));
      bySite.replaceAll((site, siteNotes) -> List.copyOf(siteNotes));
      return new OperationNoteIndex(Map.copyOf(bySite));
    }

    private List<OperationNote> at(OperationNote.Site site) {
      return bySite.getOrDefault(site, List.of());
    }

    private boolean isEmpty() {
      return bySite.isEmpty();
    }
  }

  private static Map<String, List<ToppleCaseData>> group(List<ToppleCaseData> cases) {
    Map<String, List<ToppleCaseData>> groups = new java.util.TreeMap<>();
    for (ToppleCaseData testCase : cases) {
      groups.computeIfAbsent(testCase.acId(), ignored -> new ArrayList<>()).add(testCase);
    }
    return groups;
  }

  private static String title(Map<String, String> titles, String acId) {
    return titles.getOrDefault(acId, acId);
  }

  /** Per-case test execution data available only to the reviewer projection. */
  public record CaseExecution(
      CaseResultStatus status,
      String failure,
      List<NarrativeStep> steps,
      boolean narrativeRecorded,
      Map<String, String> expectedConsumption) {
    public CaseExecution {
      steps = List.copyOf(steps == null ? List.of() : steps);
      expectedConsumption =
          Map.copyOf(expectedConsumption == null ? Map.of() : expectedConsumption);
    }

    public static CaseExecution notReported() {
      return new CaseExecution(CaseResultStatus.NOT_REPORTED, null, List.of(), false, Map.of());
    }
  }
}
