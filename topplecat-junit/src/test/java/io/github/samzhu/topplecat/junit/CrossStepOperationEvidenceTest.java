package io.github.samzhu.topplecat.junit;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.samzhu.topplecat.core.CaseVisibility;
import io.github.samzhu.topplecat.core.NarrativeExecution;
import io.github.samzhu.topplecat.core.NarrativeStepStatus;
import io.github.samzhu.topplecat.core.OperationCheckOperator;
import io.github.samzhu.topplecat.core.OperationCheckTemplate;
import io.github.samzhu.topplecat.core.OperationInputBinding;
import io.github.samzhu.topplecat.core.OperationInputLocation;
import io.github.samzhu.topplecat.core.OperationResultStatus;
import io.github.samzhu.topplecat.core.OperationTemplate;
import io.github.samzhu.topplecat.core.ScenarioStage;
import io.github.samzhu.topplecat.core.ScenarioTemplate;
import io.github.samzhu.topplecat.core.SourceRef;
import io.github.samzhu.topplecat.core.StepPhase;
import io.github.samzhu.topplecat.core.StepTemplate;
import io.github.samzhu.topplecat.core.StepToken;
import io.github.samzhu.topplecat.core.StepTokenKind;
import io.github.samzhu.topplecat.core.ToppleCaseData;
import io.github.samzhu.topplecat.core.ToppleCatException;
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.json.JsonMapper;

class CrossStepOperationEvidenceTest {
  private static final JsonMapper JSON = JsonMapper.builder().build();

  @TempDir Path tempDir;

  @Test
  void oneCaseCanCompareFormProfileAndDatabaseEvidenceAcrossSteps() throws Exception {
    String property = ToppleJunit.NARRATIVE_EVENTS_FILE_PROPERTY;
    String previous = System.getProperty(property);
    try {
      ToppleScenarioSession bob = session();
      ToppleScenarioSession alice = session();
      IdentityStage bobStage = bob.stage(2, IdentityStage.class);
      IdentityStage aliceStage = alice.stage(2, IdentityStage.class);
      Path bobEvidence = tempDir.resolve("bob.jsonl");
      Path aliceEvidence = tempDir.resolve("alice.jsonl");

      System.setProperty(property, bobEvidence.toString());
      bob.bindCase(caseData("bob", "bob"));
      System.setProperty(property, aliceEvidence.toString());
      alice.bindCase(caseData("alice", "alice"));

      System.setProperty(property, bobEvidence.toString());
      bob.scenario().when(bobStage).submits("bob");
      System.setProperty(property, aliceEvidence.toString());
      alice.scenario().when(aliceStage).submits("alice");

      bobStage.profile = profile("acct-bob", "bob@example.invalid");
      System.setProperty(property, bobEvidence.toString());
      bob.scenario().and(bobStage).observes_profile();
      aliceStage.profile = profile("acct-alice", "alice@example.invalid");
      System.setProperty(property, aliceEvidence.toString());
      alice.scenario().and(aliceStage).observes_profile();

      bobStage.account = account("acct-bob", "bob@example.invalid");
      System.setProperty(property, bobEvidence.toString());
      bob.scenario().and(bobStage).reads_account();
      aliceStage.account = account("acct-alice", "alice@example.invalid");
      System.setProperty(property, aliceEvidence.toString());
      alice.scenario().and(aliceStage).reads_account();

      System.setProperty(property, bobEvidence.toString());
      assertDoesNotThrow(() -> bob.scenario().then(bobStage).checks_identity());
      bob.finish();
      System.setProperty(property, aliceEvidence.toString());
      assertDoesNotThrow(() -> alice.scenario().then(aliceStage).checks_identity());
      alice.finish();

      NarrativeExecution bobRun =
          JSON.readValue(Files.readString(bobEvidence).trim(), NarrativeExecution.class);
      NarrativeExecution aliceRun =
          JSON.readValue(Files.readString(aliceEvidence).trim(), NarrativeExecution.class);
      assertEquals("bob", bobRun.caseId());
      assertEquals("alice", aliceRun.caseId());
      assertEquals(4, bobRun.steps().size());
      assertEquals(5, bobRun.steps().getLast().operationResults().size());
      assertTrue(
          bobRun.steps().getLast().operationResults().stream()
              .allMatch(result -> result.status() == OperationResultStatus.PASSED));
      assertTrue(
          aliceRun.steps().getLast().operationResults().stream()
              .allMatch(result -> result.status() == OperationResultStatus.PASSED));
      assertEquals(
          "acct-bob",
          bobRun.steps().getLast().operationResults().get(0).left().value().textValue());
      assertEquals(
          "bob", bobRun.steps().getLast().operationResults().get(2).right().value().textValue());
      assertEquals(
          "acct-alice",
          aliceRun.steps().getLast().operationResults().get(0).left().value().textValue());
      assertEquals(
          "alice",
          aliceRun.steps().getLast().operationResults().get(2).right().value().textValue());
      bob.close();
      alice.close();
    } finally {
      if (previous == null) {
        System.clearProperty(property);
      } else {
        System.setProperty(property, previous);
      }
    }
  }

  @Test
  void mismatchAtTheFinalCrossStepComparisonRecordsBothOperandsAndStops() throws Exception {
    String property = ToppleJunit.NARRATIVE_EVENTS_FILE_PROPERTY;
    String previous = System.getProperty(property);
    Path evidence = tempDir.resolve("mismatch.jsonl");
    try {
      System.setProperty(property, evidence.toString());
      ToppleScenarioSession session = session();
      IdentityStage stage = session.stage(2, IdentityStage.class);
      ToppleCase testCase = caseData("bob-mismatch", "bob");
      session.bindCase(testCase);
      session.scenario().when(stage).submits(testCase.input("username", String.class));
      stage.profile = profile("acct-bob", "bob@example.invalid");
      session.scenario().and(stage).observes_profile();
      stage.account = account("acct-other", "bob@example.invalid");
      session.scenario().and(stage).reads_account();

      AssertionError failure =
          assertThrows(
              AssertionError.class, () -> session.scenario().then(stage).checks_identity());
      session.finishWithEvidence(failure, Map.of());

      NarrativeExecution run =
          JSON.readValue(Files.readString(evidence).trim(), NarrativeExecution.class);
      var results = run.steps().getLast().operationResults();
      assertEquals(NarrativeStepStatus.FAIL, run.steps().getLast().status());
      assertEquals(5, results.size());
      assertEquals(OperationResultStatus.PASSED, results.get(2).status());
      assertEquals(OperationResultStatus.PASSED, results.get(3).status());
      assertEquals(OperationResultStatus.FAILED, results.getLast().status());
      assertEquals("acct-bob", results.getLast().left().value().textValue());
      assertEquals("acct-other", results.getLast().right().value().textValue());
      session.close();
    } finally {
      if (previous == null) {
        System.clearProperty(property);
      } else {
        System.setProperty(property, previous);
      }
    }
  }

  @Test
  void caughtOperationCheckFailureStillFailsTheScenario() {
    ToppleScenarioSession session = session();
    IdentityStage stage = session.stage(2, IdentityStage.class);
    ToppleCase testCase = caseData("caught-mismatch", "bob");
    session.bindCase(testCase);
    session.scenario().when(stage).submits(testCase.input("username", String.class));
    stage.profile = profile("acct-bob", "bob@example.invalid");
    session.scenario().and(stage).observes_profile();
    stage.account = account("acct-other", "bob@example.invalid");
    session.scenario().and(stage).reads_account();

    assertThrows(
        AssertionError.class,
        () -> {
          try {
            session.scenario().then(stage).checks_identity();
          } catch (AssertionError ignored) {
          }
          session.finish();
        });
    session.close();
  }

  @Test
  void observationCanOnlyNameAnOperationOnTheActiveStep() {
    ToppleScenarioSession session = session();
    IdentityStage stage = session.stage(2, IdentityStage.class);
    session.bindCase(caseData("wrong-operation", "bob"));
    stage.observeWrongOperation = true;

    ToppleCatException failure =
        assertThrows(ToppleCatException.class, () -> session.scenario().when(stage).submits("bob"));
    assertTrue(failure.getMessage().contains("names no operation declared by the active Step"));
    session.close();
  }

  private static ToppleScenarioSession session() {
    Class<IdentityStage> stage = IdentityStage.class;
    List<StepTemplate> steps =
        List.of(
            step(
                stage,
                StepPhase.WHEN,
                "submits",
                new Class<?>[] {String.class},
                List.of(
                    operation(
                        "form",
                        List.of(
                            new OperationInputBinding(
                                "username", OperationInputLocation.FORM, 0, "")))),
                List.of()),
            step(
                stage,
                StepPhase.AND,
                "observes_profile",
                new Class<?>[0],
                List.of(
                    new OperationTemplate(
                        "profile", "", "", "", "", "", List.of("profileHttp"), List.of())),
                List.of()),
            step(
                stage,
                StepPhase.AND,
                "reads_account",
                new Class<?>[0],
                List.of(operation("account", List.of())),
                List.of()),
            step(
                stage,
                StepPhase.THEN,
                "checks_identity",
                new Class<?>[0],
                List.of(),
                List.of(
                    check(
                        "profile",
                        "/userId",
                        OperationCheckOperator.NON_BLANK,
                        "",
                        "",
                        "",
                        "",
                        false),
                    check(
                        "profile",
                        "/userId",
                        OperationCheckOperator.MATCHES,
                        "",
                        "",
                        "",
                        "acct-[a-z]+",
                        false),
                    check(
                        "profile",
                        "/userId",
                        OperationCheckOperator.EQUAL,
                        "form",
                        "",
                        "username",
                        "",
                        true),
                    check(
                        "profile",
                        "/email",
                        OperationCheckOperator.EQUAL,
                        "account",
                        "/user_account/email",
                        "",
                        "",
                        false),
                    check(
                        "profile",
                        "/userId",
                        OperationCheckOperator.EQUAL,
                        "account",
                        "/user_account/user_id",
                        "",
                        "",
                        false))));
    ScenarioTemplate descriptor =
        new ScenarioTemplate(
            "AC-CROSS-STEP|fixture#method(LToppleCase;)V",
            "fixture#method(LToppleCase;)V",
            new SourceRef("CrossStepOperationEvidenceTest.java", 1, 1),
            steps,
            1,
            List.of(new ScenarioStage(2, stage.getName())));
    return new ToppleScenarioSession(descriptor, new StageProxyFactory());
  }

  private static OperationTemplate operation(String id, List<OperationInputBinding> inputs) {
    return new OperationTemplate(id, "", "", "", "", "", List.of(), inputs);
  }

  private static OperationCheckTemplate check(
      String operation,
      String field,
      OperationCheckOperator operator,
      String otherOperation,
      String otherField,
      String otherInput,
      String pattern,
      boolean negated) {
    return new OperationCheckTemplate(
        operation,
        field,
        operator,
        otherOperation,
        otherField,
        otherInput,
        pattern,
        "",
        0,
        negated);
  }

  private static StepTemplate step(
      Class<?> stage,
      StepPhase phase,
      String methodName,
      Class<?>[] parameters,
      List<OperationTemplate> operations,
      List<OperationCheckTemplate> checks) {
    Method method;
    try {
      method = stage.getDeclaredMethod(methodName, parameters);
    } catch (ReflectiveOperationException exception) {
      throw new AssertionError(exception);
    }
    String descriptor =
        MethodType.methodType(method.getReturnType(), method.getParameterTypes())
            .descriptorString();
    return new StepTemplate(
        stage.getName() + "#" + methodName + descriptor,
        phase,
        List.of(
            new StepToken(StepTokenKind.PHASE, phase.name()),
            new StepToken(StepTokenKind.LITERAL, methodName)),
        List.of(),
        new SourceRef("CrossStepOperationEvidenceTest.java", 1, 1),
        stage.getName(),
        operations,
        checks);
  }

  private static ToppleCase caseData(String id, String username) {
    return new ToppleCase(
        new ToppleCaseData(
            id,
            "AC-CROSS-STEP",
            CaseVisibility.PUBLIC,
            JSON.valueToTree(Map.of("username", username)),
            JSON.valueToTree(Map.of("profileHttp", Map.of("status", 200))),
            Path.of("CrossStepOperationEvidenceTest.json")));
  }

  private static Map<String, Object> profile(String userId, String email) {
    Map<String, Object> profile =
        new java.util.LinkedHashMap<>(Map.of("userId", userId, "email", email));
    return profile;
  }

  private static Map<String, Object> account(String userId, String email) {
    return Map.of("user_account", Map.of("user_id", userId, "email", email));
  }

  static class IdentityStage extends ToppleStage {
    Map<String, Object> profile;
    Map<String, Object> account;
    boolean observeWrongOperation;

    void submits(String username) {
      if (observeWrongOperation) {
        step().observe("profile", Map.of("userId", "acct-bob"));
      }
    }

    void observes_profile() {
      step().observe("profile", profile);
      profile.put("userId", "mutated-after-observe");
    }

    void reads_account() {
      step().observe("account", account);
    }

    void checks_identity() {}
  }
}
