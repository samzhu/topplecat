package io.github.samzhu.topplecat.gradle;

import io.github.samzhu.topplecat.core.AcceptanceContract;
import io.github.samzhu.topplecat.core.CaseDefinition;
import io.github.samzhu.topplecat.core.CompilerPropertyDescriptor;
import io.github.samzhu.topplecat.core.CompilerScenarioDescriptor;
import io.github.samzhu.topplecat.core.ContractDefinition;
import io.github.samzhu.topplecat.core.OperationCheckTemplate;
import io.github.samzhu.topplecat.core.OperationInputBinding;
import io.github.samzhu.topplecat.core.OperationTemplate;
import io.github.samzhu.topplecat.core.PropertyDefinition;
import io.github.samzhu.topplecat.core.StepTemplate;
import io.github.samzhu.topplecat.core.ToppleCaseData;
import io.github.samzhu.topplecat.core.ToppleCatException;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Joins compiler-owned scenario shape with typed case data into the sole contract model. */
final class ContractDefinitionBuilder {
  private ContractDefinitionBuilder() {}

  static ContractDefinition build(
      List<CompilerScenarioDescriptor> descriptors, List<ToppleCaseData> cases) {
    return build(descriptors, List.of(), cases);
  }

  static ContractDefinition build(
      List<CompilerScenarioDescriptor> descriptors,
      List<CompilerPropertyDescriptor> propertyDescriptors,
      List<ToppleCaseData> cases) {
    Map<String, CompilerScenarioDescriptor> scenarios =
        descriptors.stream()
            .collect(
                Collectors.toMap(
                    CompilerScenarioDescriptor::acId,
                    descriptor -> descriptor,
                    (left, right) -> {
                      throw new ToppleCatException(
                          "Compiler descriptors contain duplicate AC "
                              + left.acId()
                              + ". Keep one @ToppleAcceptanceTest method per AC.");
                    }));
    for (ToppleCaseData testCase : cases) {
      if (!scenarios.containsKey(testCase.acId())) {
        throw new ToppleCatException(
            "Case "
                + testCase.caseId()
                + " in "
                + testCase.source()
                + " references AC "
                + testCase.acId()
                + ", but javac emitted no @ToppleAcceptanceTest descriptor. "
                + "Add a compilable @ToppleAcceptanceTest(\""
                + testCase.acId()
                + "\") method or correct the case acId.");
      }
    }
    for (CompilerPropertyDescriptor property : propertyDescriptors) {
      if (!scenarios.containsKey(property.acId())) {
        throw new ToppleCatException(
            "Property "
                + property.methodIdentity()
                + " references AC "
                + property.acId()
                + ", but javac emitted no @ToppleAcceptanceTest descriptor. Add the"
                + " acceptance method before review.");
      }
    }
    List<AcceptanceContract> contracts =
        descriptors.stream()
            .map(descriptor -> {
              List<ToppleCaseData> boundCases =
                  cases.stream()
                      .filter(testCase -> descriptor.acId().equals(testCase.acId()))
                      .toList();
              boundCases.forEach(testCase -> {
                for (StepTemplate step : descriptor.steps()) {
                  validateOperationRows(descriptor.acId(), step, testCase);
                  step.argumentBindings().stream()
                      .filter(binding -> !binding.jsonPointer().isBlank())
                      .filter(binding ->
                          testCase
                                  .inputs()
                                  .at(binding.jsonPointer().replaceFirst("^/inputs", ""))
                                  .isMissingNode()
                              && testCase
                                  .expected()
                                  .at(binding.jsonPointer().replaceFirst("^/expected", ""))
                                  .isMissingNode())
                      .findFirst()
                      .ifPresent(binding -> {
                        throw new ToppleCatException(
                            "Case "
                                + testCase.caseId()
                                + " in "
                                + testCase.source()
                                + " has no value at compiler binding "
                                + binding.jsonPointer()
                                + " for AC "
                                + descriptor.acId()
                                + ". Add that input/expected path or"
                                + " correct the Stage argument.");
                      });
                }
              });
              List<PropertyDefinition> properties =
                  propertyDefinitions(descriptor, propertyDescriptors);
              return new AcceptanceContract(
                  descriptor.acId(),
                  descriptor.title(),
                  descriptor.scenario(),
                  boundCases.stream()
                      .map(testCase ->
                          new CaseDefinition(
                              testCase.caseId(),
                              testCase.acId(),
                              testCase.visibility(),
                              testCase.inputs(),
                              testCase.expected()))
                      .toList(),
                  properties);
            })
            .toList();
    return ContractDefinition.withComputedDigest(contracts);
  }

  private static void validateOperationRows(
      String acId, StepTemplate step, ToppleCaseData testCase) {
    for (OperationTemplate operation : step.operations()) {
      for (OperationInputBinding input : operation.inputs()) {
        if (!input.jsonPointer().startsWith("/inputs/")
            || testCase
                .inputs()
                .at(input.jsonPointer().substring("/inputs".length()))
                .isMissingNode()) {
          throw missingOperationValue(
              testCase, acId, operation.id(), step, "input path " + input.jsonPointer());
        }
      }
      for (String expectedKey : operation.expected()) {
        if (!testCase.expected().has(expectedKey)) {
          throw missingOperationValue(
              testCase, acId, operation.id(), step, "whole expected key " + expectedKey);
        }
      }
    }
    for (OperationCheckTemplate check : step.checks()) {
      if (!check.patternInput().isEmpty() && !testCase.inputs().has(check.patternInput())) {
        throw missingOperationValue(
            testCase,
            acId,
            check.operation(),
            step,
            "top-level regex pattern input " + check.patternInput());
      }
    }
  }

  private static ToppleCatException missingOperationValue(
      ToppleCaseData testCase,
      String acId,
      String operationId,
      StepTemplate step,
      String requirement) {
    return new ToppleCatException(
        "Case "
            + testCase.caseId()
            + " in "
            + testCase.source()
            + " for AC "
            + acId
            + ", operation "
            + operationId
            + " at "
            + step.sourceRef().file()
            + ":"
            + step.sourceRef().line()
            + ":"
            + step.sourceRef().column()
            + " requires "
            + requirement
            + ", but the case row does not provide it.");
  }

  private static List<PropertyDefinition> propertyDefinitions(
      CompilerScenarioDescriptor descriptor, List<CompilerPropertyDescriptor> properties) {
    return properties.stream()
        .filter(property -> descriptor.acId().equals(property.acId()))
        .map(property ->
            new PropertyDefinition(
                property.acId(),
                property.methodIdentity(),
                property.title(),
                property.tries(),
                property.maxDiscards(),
                property.maxShrinks(),
                property.sourceRef(),
                property.sourceDigest()))
        .toList();
  }
}
