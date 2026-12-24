package io.github.samzhu.topplecat.report;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.github.samzhu.topplecat.core.CaseVisibility;
import java.util.List;
import java.util.Objects;
import tools.jackson.databind.JsonNode;

/** Reviewer-only authoring row with no execution result. */
public record ReviewCase(
    CaseVisibility visibility,
    String caseId,
    JsonNode inputs,
    JsonNode expected,
    List<ScenarioStepProjection> scenario,
    List<ReviewCase.OperationNoteProjection> operationNotes) {
  public ReviewCase {
    inputs = inputs.deepCopy();
    expected = expected.deepCopy();
    scenario = List.copyOf(Objects.requireNonNull(scenario, "scenario"));
    operationNotes = List.copyOf(Objects.requireNonNull(operationNotes, "operationNotes"));
  }

  public ReviewCase(
      CaseVisibility visibility,
      String caseId,
      JsonNode inputs,
      JsonNode expected,
      List<ScenarioStepProjection> scenario) {
    this(visibility, caseId, inputs, expected, scenario, List.of());
  }

  record OperationNoteProjection(
      int stepIndex,
      String stepId,
      String operationId,
      Kind kind,
      String label,
      String expectedKey,
      OperationNote.Origin origin,
      String text,
      @JsonInclude(JsonInclude.Include.NON_NULL) String interfaceMethod) {
    OperationNoteProjection {
      OperationNote.requireSafeText(text);
      OperationNote.requireInterfaceMethod(origin, interfaceMethod);
    }

    static OperationNoteProjection from(OperationNote note) {
      return switch (note.slot()) {
        case OperationNote.Summary ignored -> from(note, Kind.SUMMARY, "", null);
        case OperationNote.Input input -> from(note, Kind.INPUT, input.binding().name(), null);
        case OperationNote.Expected expected ->
            from(note, Kind.EXPECTED, expected.pointer(), expected.expectedKey());
        case OperationNote.Observed observed -> from(note, Kind.OBSERVED, observed.pointer(), null);
      };
    }

    private static OperationNoteProjection from(
        OperationNote note, Kind kind, String label, String expectedKey) {
      OperationNote.Site site = note.site();
      return new OperationNoteProjection(
          site.stepIndex(),
          site.stepId(),
          site.operationId(),
          kind,
          label,
          expectedKey,
          note.origin(),
          note.text(),
          note.interfaceMethod());
    }

    enum Kind {
      SUMMARY,
      INPUT,
      EXPECTED,
      OBSERVED
    }
  }
}
