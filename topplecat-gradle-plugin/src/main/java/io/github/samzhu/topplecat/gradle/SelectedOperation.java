package io.github.samzhu.topplecat.gradle;

import io.github.samzhu.topplecat.core.AcceptanceContract;
import io.github.samzhu.topplecat.core.CaseDefinition;
import io.github.samzhu.topplecat.core.CaseVisibility;
import io.github.samzhu.topplecat.core.OperationCheckTemplate;
import io.github.samzhu.topplecat.core.OperationTemplate;
import io.github.samzhu.topplecat.core.StepTemplate;
import io.github.samzhu.topplecat.report.OperationNote.Expected;
import io.github.samzhu.topplecat.report.OperationNote.Input;
import io.github.samzhu.topplecat.report.OperationNote.Observed;
import io.github.samzhu.topplecat.report.OperationNote.Site;
import io.github.samzhu.topplecat.report.OperationNote.Slot;
import io.github.samzhu.topplecat.report.OperationNote.Summary;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import tools.jackson.databind.JsonNode;

record SelectedOperation(Site site, OperationTemplate operation, Set<Slot> slots) {
  private static final int MAX_EXPECTED_DEPTH = 64;
  private static final int MAX_EXPECTED_NODES = 4096;

  SelectedOperation {
    site = Objects.requireNonNull(site, "site");
    operation = Objects.requireNonNull(operation, "operation");
    LinkedHashSet<Slot> copy = new LinkedHashSet<>(Objects.requireNonNull(slots, "slots"));
    if (copy.contains(null)) throw new NullPointerException("slots contains null");
    slots = Collections.unmodifiableSet(copy);
  }

  static List<SelectedOperation> from(List<AcceptanceContract> contracts) {
    Objects.requireNonNull(contracts, "contracts");
    Map<Site, Selection> selections = new LinkedHashMap<>();
    Map<OperationKey, List<Selection>> operationsById = new LinkedHashMap<>();

    for (AcceptanceContract contract : contracts) {
      Objects.requireNonNull(contract, "contract");
      Set<String> expectedKeys = new LinkedHashSet<>();
      List<StepTemplate> steps = contract.scenario().steps();
      for (int stepIndex = 0; stepIndex < steps.size(); stepIndex++) {
        StepTemplate step = steps.get(stepIndex);
        for (OperationTemplate operation : step.operations()) {
          expectedKeys.addAll(operation.expected());
          Site site = new Site(contract.acId(), stepIndex, step.stepId(), operation.id());
          Selection selection =
              selections.computeIfAbsent(site, ignored -> new Selection(site, operation));
          selection.slots.add(new Summary());
          operation.inputs().forEach(binding -> selection.slots.add(new Input(binding)));
          operationsById
              .computeIfAbsent(
                  new OperationKey(contract.acId(), operation.id()), ignored -> new ArrayList<>())
              .add(selection);
        }
      }

      for (CaseDefinition testCase : contract.cases()) {
        if (testCase.visibility() != CaseVisibility.PUBLIC) continue;
        Map<String, Set<String>> expectedPointers =
            expectedPointers(testCase.expected(), expectedKeys);
        for (int stepIndex = 0; stepIndex < steps.size(); stepIndex++) {
          StepTemplate step = steps.get(stepIndex);
          for (OperationTemplate operation : step.operations()) {
            Site site = new Site(contract.acId(), stepIndex, step.stepId(), operation.id());
            Selection selection = selections.get(site);
            for (String expectedKey : operation.expected()) {
              for (String pointer : expectedPointers.getOrDefault(expectedKey, Set.of())) {
                selection.slots.add(new Expected(expectedKey, pointer));
              }
            }
          }
        }
      }
    }

    for (AcceptanceContract contract : contracts) {
      for (StepTemplate step : contract.scenario().steps()) {
        for (OperationCheckTemplate check : step.checks()) {
          addObserved(operationsById, contract.acId(), check.operation(), check.field());
          if (!check.otherInput().isEmpty()) continue;
          if (!check.otherOperation().isEmpty()) {
            addObserved(
                operationsById, contract.acId(), check.otherOperation(), check.otherField());
          }
        }
      }
    }

    return selections.values().stream()
        .map(selection ->
            new SelectedOperation(selection.site, selection.operation, selection.slots))
        .toList();
  }

  private static Map<String, Set<String>> expectedPointers(
      JsonNode expected, Set<String> expectedKeys) {
    Map<String, Set<String>> pointers = new LinkedHashMap<>();
    TraversalLimit limit = new TraversalLimit();
    for (String key : expectedKeys) {
      JsonNode value = expected.get(key);
      if (value == null || limit.exhausted) continue;
      Set<String> paths = new LinkedHashSet<>();
      collectExpectedPaths(value, "", 0, limit, paths);
      if (!paths.isEmpty()) pointers.put(key, paths);
    }
    return pointers;
  }

  private static void collectExpectedPaths(
      JsonNode value, String pointer, int depth, TraversalLimit limit, Set<String> paths) {
    if (depth > MAX_EXPECTED_DEPTH || limit.nodes >= MAX_EXPECTED_NODES) {
      limit.exhausted = true;
      return;
    }
    limit.nodes++;
    paths.add(pointer);
    if (value.isObject()) {
      for (var entry : value.properties()) {
        if (limit.exhausted || limit.nodes >= MAX_EXPECTED_NODES) {
          limit.exhausted = true;
          break;
        }
        collectExpectedPaths(
            entry.getValue(), appendPointer(pointer, entry.getKey()), depth + 1, limit, paths);
      }
    } else if (value.isArray()) {
      for (int index = 0; index < value.size() && !limit.exhausted; index++) {
        collectExpectedPaths(
            value.get(index),
            appendPointer(pointer, Integer.toString(index)),
            depth + 1,
            limit,
            paths);
      }
    }
  }

  private static void addObserved(
      Map<OperationKey, List<Selection>> operationsById,
      String acId,
      String operationId,
      String pointer) {
    if (operationId == null || operationId.isBlank() || pointer == null) return;
    List<Selection> matches = operationsById.get(new OperationKey(acId, operationId));
    if (matches != null && matches.size() == 1) matches.getFirst().slots.add(new Observed(pointer));
  }

  private static String appendPointer(String pointer, String segment) {
    return pointer + "/" + segment.replace("~", "~0").replace("/", "~1");
  }

  private record OperationKey(String acId, String operationId) {}

  private static final class TraversalLimit {
    private int nodes;
    private boolean exhausted;
  }

  private static final class Selection {
    private final Site site;
    private final OperationTemplate operation;
    private final Set<Slot> slots = new LinkedHashSet<>();

    private Selection(Site site, OperationTemplate operation) {
      this.site = site;
      this.operation = operation;
    }
  }
}
