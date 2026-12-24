package io.github.samzhu.topplecat.report;

import io.github.samzhu.topplecat.core.ArgumentBinding;
import io.github.samzhu.topplecat.core.OperationCheckTemplate;
import io.github.samzhu.topplecat.core.OperationTemplate;
import io.github.samzhu.topplecat.core.ScenarioTemplateRenderer;
import io.github.samzhu.topplecat.core.SourceRef;
import io.github.samzhu.topplecat.core.StepPhase;
import io.github.samzhu.topplecat.core.StepTemplate;
import java.util.List;
import java.util.Objects;

/** One authored Step occurrence projected with its compiler-resolved declarations. */
public record ScenarioStepProjection(
    StepPhase phase,
    String sentence,
    String stepId,
    List<String> argumentPointers,
    SourceRef sourceRef,
    List<OperationTemplate> operations,
    List<OperationCheckTemplate> checks) {
  public ScenarioStepProjection {
    phase = Objects.requireNonNull(phase, "phase");
    sentence = Objects.requireNonNull(sentence, "sentence");
    stepId = Objects.requireNonNull(stepId, "stepId");
    argumentPointers = List.copyOf(argumentPointers == null ? List.of() : argumentPointers);
    sourceRef = Objects.requireNonNull(sourceRef, "sourceRef");
    operations = List.copyOf(Objects.requireNonNull(operations, "operations"));
    checks = List.copyOf(Objects.requireNonNull(checks, "checks"));
  }

  static ScenarioStepProjection from(StepTemplate template, List<String> argumentPointers) {
    return new ScenarioStepProjection(
        template.phase(),
        ScenarioTemplateRenderer.renderSentence(
            template,
            template.argumentBindings().stream()
                .map(binding -> "<" + binding.displayName() + ">")
                .toList()),
        template.stepId(),
        argumentPointers,
        template.sourceRef(),
        template.operations(),
        template.checks());
  }

  static ScenarioStepProjection from(StepTemplate template) {
    return from(
        template,
        template.argumentBindings().stream()
            .map(ArgumentBinding::jsonPointer)
            .filter(pointer -> !pointer.isBlank())
            .distinct()
            .toList());
  }
}
