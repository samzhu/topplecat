package io.github.samzhu.topplecat.gradle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.samzhu.topplecat.core.ArgumentBinding;
import io.github.samzhu.topplecat.core.CaseVisibility;
import io.github.samzhu.topplecat.core.CompilerPropertyDescriptor;
import io.github.samzhu.topplecat.core.CompilerScenarioDescriptor;
import io.github.samzhu.topplecat.core.OperationCheckOperator;
import io.github.samzhu.topplecat.core.OperationCheckTemplate;
import io.github.samzhu.topplecat.core.OperationInputBinding;
import io.github.samzhu.topplecat.core.OperationInputLocation;
import io.github.samzhu.topplecat.core.OperationTemplate;
import io.github.samzhu.topplecat.core.ScenarioStage;
import io.github.samzhu.topplecat.core.SourceRef;
import io.github.samzhu.topplecat.core.StepPhase;
import io.github.samzhu.topplecat.core.StepTemplate;
import io.github.samzhu.topplecat.core.StepToken;
import io.github.samzhu.topplecat.core.StepTokenKind;
import io.github.samzhu.topplecat.core.ToppleCaseData;
import io.github.samzhu.topplecat.core.ToppleCatException;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class ContractDefinitionBuilderTest {
  private static final JsonMapper JSON = JsonMapper.builder().build();

  @Test
  void rejectsDuplicateAcUnknownCaseAndUnresolvedCompiledBinding() throws Exception {
    CompilerScenarioDescriptor descriptor = descriptor("AC-ONE", "/inputs/cart/id");
    ToppleCaseData known = testCase("case-known", "AC-ONE", "{\"cart\":{\"id\":\"1\"}}");

    assertThrows(
        ToppleCatException.class,
        () -> ContractDefinitionBuilder.build(List.of(descriptor, descriptor), List.of(known)));
    assertThrows(
        ToppleCatException.class,
        () ->
            ContractDefinitionBuilder.build(
                List.of(descriptor), List.of(testCase("case-unknown", "AC-TWO", "{}"))));
    assertThrows(
        ToppleCatException.class,
        () ->
            ContractDefinitionBuilder.build(
                List.of(descriptor("AC-ONE", "/inputs/cart/missing")), List.of(known)));
  }

  @Test
  void rejectsThePreviousCompilerScenarioSchema() {
    SourceRef source = new SourceRef("Fixture.java", 1, 1);
    ToppleCatException failure =
        assertThrows(
            ToppleCatException.class,
            () ->
                new CompilerScenarioDescriptor(
                    "topplecat.compiler-scenario.v2",
                    "AC-ONE",
                    "One",
                    "one",
                    "fixture.Test",
                    "accepts",
                    "()V",
                    source,
                    List.of(),
                    1,
                    List.of(new ScenarioStage(2, "fixture.Stage"))));
    assertEquals(
        "Unsupported compiler scenario schema: topplecat.compiler-scenario.v2",
        failure.getMessage());
  }

  @Test
  void attachesPropertiesToTheirExistingCanonicalAcceptanceCondition() throws Exception {
    CompilerScenarioDescriptor scenario = descriptor("AC-ONE", "/inputs/cart/id");
    CompilerPropertyDescriptor property = property("AC-ONE", "keepsTotalStable");

    assertEquals(
        1,
        ContractDefinitionBuilder.build(
                List.of(scenario),
                List.of(property),
                List.of(testCase("case-known", "AC-ONE", "{\"cart\":{\"id\":\"1\"}}")))
            .acceptanceConditions()
            .getFirst()
            .properties()
            .size());
    assertThrows(
        ToppleCatException.class,
        () ->
            ContractDefinitionBuilder.build(
                List.of(scenario),
                List.of(property("AC-TWO", "unknown")),
                List.of(testCase("case-known", "AC-ONE", "{\"cart\":{\"id\":\"1\"}}"))));
  }

  @Test
  void validatesOperationInputsExpectedGroupsAndDynamicPatternsForEveryRow() throws Exception {
    CompilerScenarioDescriptor descriptor = operationDescriptor();
    ToppleCaseData valid = operationCase("public-valid", CaseVisibility.PUBLIC, true, true, true);
    var contract = ContractDefinitionBuilder.build(List.of(descriptor), List.of(valid));
    var step = contract.acceptanceConditions().getFirst().scenario().steps().getFirst();
    assertEquals("profile", step.operations().getFirst().id());
    assertEquals(
        "/inputs/username", step.operations().getFirst().inputs().getFirst().jsonPointer());
    assertEquals("accountPattern", step.checks().getFirst().patternInput());

    assertOperationFailure(
        descriptor,
        operationCase("hidden-no-input", CaseVisibility.HIDDEN, false, true, true),
        "input path /inputs/username");
    assertOperationFailure(
        descriptor,
        operationCase("hidden-no-expected", CaseVisibility.HIDDEN, true, false, true),
        "whole expected key profileResult");
    assertOperationFailure(
        descriptor,
        operationCase("hidden-no-pattern", CaseVisibility.HIDDEN, true, true, false),
        "top-level regex pattern input accountPattern");
  }

  @Test
  void rejectsOperationInputPointersOutsideTheInputsObject() throws Exception {
    CompilerScenarioDescriptor descriptor = operationDescriptor("/expected/username");
    ToppleCaseData deceptive =
        new ToppleCaseData(
            "deceptive-input",
            "AC-OPS",
            CaseVisibility.PUBLIC,
            JSON.readTree(
                "{\"expected\":{\"username\":\"bob\"},\"accountPattern\":\"acct-[a-z]+\"}"),
            JSON.readTree("{\"profileResult\":{\"status\":200}}"),
            Path.of("deceptive-input.json"));

    ToppleCatException exception =
        assertThrows(
            ToppleCatException.class,
            () -> ContractDefinitionBuilder.build(List.of(descriptor), List.of(deceptive)));

    assertTrue(exception.getMessage().contains("input path /expected/username"));
  }

  private static void assertOperationFailure(
      CompilerScenarioDescriptor descriptor, ToppleCaseData testCase, String requirement) {
    ToppleCatException exception =
        assertThrows(
            ToppleCatException.class,
            () -> ContractDefinitionBuilder.build(List.of(descriptor), List.of(testCase)));
    assertTrue(exception.getMessage().contains("AC-OPS"), exception.getMessage());
    assertTrue(exception.getMessage().contains("operation profile"), exception.getMessage());
    assertTrue(exception.getMessage().contains("Fixture.java:12:4"), exception.getMessage());
    assertTrue(exception.getMessage().contains(requirement), exception.getMessage());
    assertFalse(exception.getMessage().contains("synthetic-secret-value"), exception.getMessage());
  }

  private static CompilerScenarioDescriptor operationDescriptor() {
    return operationDescriptor("/inputs/username");
  }

  private static CompilerScenarioDescriptor operationDescriptor(String inputPointer) {
    StepTemplate step =
        new StepTemplate(
            "fixture.ProfileStage#loads()V",
            StepPhase.WHEN,
            List.of(new StepToken(StepTokenKind.PHASE, "WHEN")),
            List.of(),
            new SourceRef("Fixture.java", 12, 4),
            "fixture.ProfileStage",
            List.of(
                new OperationTemplate(
                    "profile",
                    "Identity provider",
                    "GET",
                    "/profile",
                    "",
                    "",
                    List.of("profileResult"),
                    List.of(
                        new OperationInputBinding(
                            "username", OperationInputLocation.QUERY, 0, inputPointer)))),
            List.of(
                new OperationCheckTemplate(
                    "profile",
                    "/userId",
                    OperationCheckOperator.MATCHES,
                    "",
                    "",
                    "",
                    "",
                    "accountPattern",
                    Pattern.CASE_INSENSITIVE,
                    false)));
    return new CompilerScenarioDescriptor(
        CompilerScenarioDescriptor.SCHEMA_VERSION,
        "AC-OPS",
        "AC-OPS",
        "fixture.ProfileStage#scenario",
        "fixture.ProfileAcceptance",
        "accepts",
        "(LToppleCase;)V",
        new SourceRef("Fixture.java", 1, 1),
        List.of(step),
        1,
        List.of(new ScenarioStage(2, "fixture.ProfileStage")));
  }

  private static ToppleCaseData operationCase(
      String id,
      CaseVisibility visibility,
      boolean hasUsername,
      boolean hasExpected,
      boolean hasPattern)
      throws Exception {
    String inputs =
        "{"
            + (hasUsername ? "\"username\":\"synthetic-secret-value\"" : "")
            + (hasUsername && hasPattern ? "," : "")
            + (hasPattern ? "\"accountPattern\":\"acct-[a-z]+\"" : "")
            + "}";
    String expected = hasExpected ? "{\"profileResult\":{\"status\":200}}" : "{\"other\":true}";
    return new ToppleCaseData(
        id,
        "AC-OPS",
        visibility,
        JSON.readTree(inputs),
        JSON.readTree(expected),
        Path.of(id + ".json"));
  }

  private static CompilerScenarioDescriptor descriptor(String acId, String pointer) {
    StepTemplate step =
        new StepTemplate(
            "fixture.Given#a_cart()V",
            StepPhase.GIVEN,
            List.of(
                new StepToken(StepTokenKind.PHASE, "GIVEN"),
                new StepToken(StepTokenKind.ARGUMENT, "0")),
            List.of(new ArgumentBinding(0, "cart", pointer)),
            new SourceRef("Fixture.java", 1, 1),
            "fixture.CartStage",
            List.of(),
            List.of());
    return new CompilerScenarioDescriptor(
        CompilerScenarioDescriptor.SCHEMA_VERSION,
        acId,
        acId,
        acId + "|scenario",
        "fixture.Test",
        "accepts",
        "(LToppleCase;)V",
        new SourceRef("Fixture.java", 1, 1),
        List.of(step),
        1,
        List.of(new ScenarioStage(2, "fixture.Stage")));
  }

  private static ToppleCaseData testCase(String caseId, String acId, String inputs)
      throws Exception {
    return new ToppleCaseData(
        caseId,
        acId,
        CaseVisibility.PUBLIC,
        JSON.readTree(inputs),
        JSON.readTree("{\"result\":true}"),
        Path.of(caseId + ".json"));
  }

  private static CompilerPropertyDescriptor property(String acId, String method) {
    return new CompilerPropertyDescriptor(
        CompilerPropertyDescriptor.SCHEMA_VERSION,
        acId,
        method,
        "fixture.PropertyTest",
        method,
        "(Lio/github/samzhu/topplecat/junit/property/PropertyTrials;)V",
        new SourceRef("PropertyTest.java", 10, 1),
        200,
        1_000,
        500,
        "a".repeat(64));
  }
}
