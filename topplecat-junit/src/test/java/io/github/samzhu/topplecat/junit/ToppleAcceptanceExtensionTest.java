package io.github.samzhu.topplecat.junit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.samzhu.topplecat.core.AcceptanceContract;
import io.github.samzhu.topplecat.core.ArgumentBinding;
import io.github.samzhu.topplecat.core.CaseVisibility;
import io.github.samzhu.topplecat.core.ContractDefinition;
import io.github.samzhu.topplecat.core.ContractDefinitionJson;
import io.github.samzhu.topplecat.core.ExpectedConsumptionExecution;
import io.github.samzhu.topplecat.core.NarrativeExecution;
import io.github.samzhu.topplecat.core.NarrativeStepStatus;
import io.github.samzhu.topplecat.core.OperationCheckOperator;
import io.github.samzhu.topplecat.core.OperationCheckTemplate;
import io.github.samzhu.topplecat.core.OperationDiagnostic;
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
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ConditionEvaluationResult;
import org.junit.jupiter.api.extension.ExecutionCondition;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.ParameterContext;
import org.junit.jupiter.api.extension.ParameterResolver;
import org.junit.jupiter.api.io.TempDir;
import org.junit.platform.engine.discovery.DiscoverySelectors;
import org.junit.platform.launcher.Launcher;
import org.junit.platform.launcher.LauncherDiscoveryRequest;
import org.junit.platform.launcher.core.LauncherDiscoveryRequestBuilder;
import org.junit.platform.launcher.core.LauncherFactory;
import org.junit.platform.launcher.listeners.SummaryGeneratingListener;
import tools.jackson.databind.json.JsonMapper;

class ToppleAcceptanceExtensionTest {
  private static final String FIXTURE_RUN = "topplecat.fixtureRun";
  private static final JsonMapper JSON = JsonMapper.builder().build();

  @TempDir Path tempDir;

  @Test
  void failsAOtherwiseSuccessfulTestWhenExpectedValueWasNotVerified() throws Exception {
    Path cases = tempDir.resolve("cases.json");
    Files.writeString(
        cases,
        """
        [{"caseId":"coupon-public-500","acId":"AC-CART-COUPON",
          "inputs":{"subtotal":500},"expected":{"discount":100}}]
        """);
    String previous = System.getProperty(ToppleJunit.PUBLIC_CASE_SOURCES_PROPERTY);
    String previousDefinition = System.getProperty(ToppleJunit.CONTRACT_DEFINITION_FILE_PROPERTY);
    Path definition = tempDir.resolve("hollow-definition.json");
    Files.writeString(definition, ContractDefinitionJson.write(hollowDefinition()));
    try {
      System.setProperty(ToppleJunit.PUBLIC_CASE_SOURCES_PROPERTY, cases.toString());
      System.setProperty(ToppleJunit.CONTRACT_DEFINITION_FILE_PROPERTY, definition.toString());
      SummaryGeneratingListener summary = new SummaryGeneratingListener();
      LauncherDiscoveryRequest request =
          LauncherDiscoveryRequestBuilder.request()
              .selectors(DiscoverySelectors.selectClass(HollowFixture.class))
              .configurationParameter(FIXTURE_RUN, "true")
              .build();
      Launcher launcher = LauncherFactory.create();
      launcher.execute(request, summary);

      assertEquals(1, summary.getSummary().getTestsFailedCount());
      assertEquals(
          true,
          summary
              .getSummary()
              .getFailures()
              .getFirst()
              .getException()
              .getMessage()
              .contains("expected.discount was declared by AC-CART-COUPON but never verified"));
    } finally {
      if (previous == null) {
        System.clearProperty(ToppleJunit.PUBLIC_CASE_SOURCES_PROPERTY);
      } else {
        System.setProperty(ToppleJunit.PUBLIC_CASE_SOURCES_PROPERTY, previous);
      }
      restore(ToppleJunit.CONTRACT_DEFINITION_FILE_PROPERTY, previousDefinition);
    }
  }

  @Test
  void failsAReadOnlyExpectedValueWhenEnforcementIsEnabled() throws Exception {
    Path cases = tempDir.resolve("cases.json");
    Files.writeString(
        cases,
        """
        [{"caseId":"coupon-public-500","acId":"AC-CART-COUPON",
          "inputs":{"subtotal":500},"expected":{"discount":100}}]
        """);
    String previous = System.getProperty(ToppleJunit.PUBLIC_CASE_SOURCES_PROPERTY);
    String previousDefinition = System.getProperty(ToppleJunit.CONTRACT_DEFINITION_FILE_PROPERTY);
    Path definition = tempDir.resolve("read-only-definition.json");
    Files.writeString(definition, ContractDefinitionJson.write(readOnlyDefinition()));
    try {
      System.setProperty(ToppleJunit.PUBLIC_CASE_SOURCES_PROPERTY, cases.toString());
      System.setProperty(ToppleJunit.CONTRACT_DEFINITION_FILE_PROPERTY, definition.toString());
      SummaryGeneratingListener summary = new SummaryGeneratingListener();
      LauncherDiscoveryRequest request =
          LauncherDiscoveryRequestBuilder.request()
              .selectors(DiscoverySelectors.selectClass(ReadOnlyFixture.class))
              .configurationParameter(FIXTURE_RUN, "true")
              .build();
      Launcher launcher = LauncherFactory.create();
      launcher.execute(request, summary);

      assertEquals(1, summary.getSummary().getTestsFailedCount());
      String message = summary.getSummary().getFailures().getFirst().getException().getMessage();
      assertEquals(true, message.contains("expected.discount"));
      assertEquals(true, message.contains("Call c.verify(\"discount\", actual)."));
    } finally {
      if (previous == null) {
        System.clearProperty(ToppleJunit.PUBLIC_CASE_SOURCES_PROPERTY);
      } else {
        System.setProperty(ToppleJunit.PUBLIC_CASE_SOURCES_PROPERTY, previous);
      }
      restore(ToppleJunit.CONTRACT_DEFINITION_FILE_PROPERTY, previousDefinition);
    }
  }

  @Test
  void resolvesHumanTitlesInDeclaredOrder() throws Exception {
    Method display = TitleFixture.class.getDeclaredMethod("displayTitle");
    Method named = TitleFixture.class.getDeclaredMethod("namedTitle");
    Method derived = TitleFixture.class.getDeclaredMethod("derivedFromMethodName");

    assertEquals("Readable title", ToppleTitleResolver.title(display));
    assertEquals("Fallback title", ToppleTitleResolver.title(named));
    assertEquals("derived From Method Name", ToppleTitleResolver.title(derived));
  }

  @Test
  void narrativeKeepsCompilerSentenceSeparateFromStructuredArgumentsAndNeverUsesToString()
      throws Exception {
    Path narrativeSidecar = tempDir.resolve("structured-narrative.jsonl");
    String previousNarrative = System.getProperty(ToppleJunit.NARRATIVE_EVENTS_FILE_PROPERTY);
    try {
      System.setProperty(ToppleJunit.NARRATIVE_EVENTS_FILE_PROPERTY, narrativeSidecar.toString());
      StepTemplate step =
          new StepTemplate(
              "example.CheckoutStage#request(Ljava/lang/Object;)V",
              StepPhase.GIVEN,
              List.of(
                  new StepToken(StepTokenKind.PHASE, "GIVEN"),
                  new StepToken(StepTokenKind.LITERAL, "a checkout request for "),
                  new StepToken(StepTokenKind.ARGUMENT, "0")),
              List.of(new ArgumentBinding(0, "cart", "/inputs/cart")),
              new SourceRef("ToppleAcceptanceExtensionTest.java", 1, 1),
              "",
              List.of(),
              List.of());
      ScenarioTemplate scenario =
          new ScenarioTemplate(
              "AC-NARRATIVE|example.Contract#checkout()V",
              "example.Contract#checkout()V",
              new SourceRef("ToppleAcceptanceExtensionTest.java", 1, 1),
              List.of(step),
              1,
              List.of(new ScenarioStage(2, "example.CheckoutStage")));
      ToppleCase testCase =
          new ToppleCase(
              new ToppleCaseData(
                  "narrative-case",
                  "AC-NARRATIVE",
                  CaseVisibility.HIDDEN,
                  JSON.readTree("{}"),
                  JSON.readTree("{\"unused\":true}"),
                  Path.of("cases.json")));
      CheckoutRequest request =
          new CheckoutRequest(
              new SensitiveParameter("coupon-visible"), List.of(new NestedLine("sku-1", 2)));
      ToppleNarrative.Session session = ToppleNarrative.startScenario(testCase, scenario);

      List<tools.jackson.databind.JsonNode> displayed =
          ToppleScenarioSession.captureArguments(
                  new Object[] {request, new int[] {3, 5}, null, 7}, step)
              .displayed();
      session.beginScenarioStep(step.stepId(), displayed, step);
      session.finishScenarioStep(null);
      session.finishScenario(null, Map.of());

      NarrativeExecution narrative =
          JSON.readValue(Files.readString(narrativeSidecar).trim(), NarrativeExecution.class);
      assertEquals("Given a checkout request for <cart>", narrative.steps().getFirst().sentence());
      assertFalse(
          narrative.steps().getFirst().sentence().contains("DO-NOT-SHOW-SENSITIVE-TOSTRING"));
      assertEquals(4, narrative.steps().getFirst().actualArguments().size());
      assertEquals(
          "coupon-visible",
          narrative
              .steps()
              .getFirst()
              .actualArguments()
              .getFirst()
              .get("coupon")
              .get("code")
              .asText());
      assertEquals(5, narrative.steps().getFirst().actualArguments().get(1).get(1).asInt());
      assertTrue(narrative.steps().getFirst().actualArguments().get(2).isNull());
      assertEquals(7, narrative.steps().getFirst().actualArguments().get(3).asInt());
    } finally {
      restore(ToppleJunit.NARRATIVE_EVENTS_FILE_PROPERTY, previousNarrative);
    }
  }

  @Test
  void projectsRuntimeArgumentsByEscapedAndNestedCompilerInputPointers() throws Exception {
    StepTemplate step =
        new StepTemplate(
            "example.SecurityStage#observes(Ljava/lang/String;)V",
            StepPhase.WHEN,
            List.of(
                new StepToken(StepTokenKind.PHASE, "WHEN"),
                new StepToken(StepTokenKind.LITERAL, "uses "),
                new StepToken(StepTokenKind.ARGUMENT, "0"),
                new StepToken(StepTokenKind.LITERAL, ", "),
                new StepToken(StepTokenKind.ARGUMENT, "1"),
                new StepToken(StepTokenKind.LITERAL, ", "),
                new StepToken(StepTokenKind.ARGUMENT, "2"),
                new StepToken(StepTokenKind.LITERAL, ", "),
                new StepToken(StepTokenKind.ARGUMENT, "3"),
                new StepToken(StepTokenKind.LITERAL, ", and "),
                new StepToken(StepTokenKind.ARGUMENT, "4")),
            List.of(
                new ArgumentBinding(0, "bearer", "/inputs/bearer"),
                new ArgumentBinding(1, "api/key", "/inputs/api~1key"),
                new ArgumentBinding(2, "oauth.code", "/inputs/oauth/code"),
                new ArgumentBinding(3, "account.code", "/inputs/account/code"),
                new ArgumentBinding(4, "username", "/inputs/username")),
            new SourceRef("ToppleAcceptanceExtensionTest.java", 1, 1),
            "example.SecurityStage",
            List.of(),
            List.of());

    ToppleScenarioSession.CapturedArguments captured =
        ToppleScenarioSession.captureArguments(
            new Object[] {
              "standalone-bearer-sentinel",
              "escaped-api-key-sentinel",
              "nested-oauth-code-sentinel",
              "ordinary-business-code",
              "runtime-username"
            },
            step);

    assertEquals(
        List.of(
            "standalone-bearer-sentinel",
            "escaped-api-key-sentinel",
            "nested-oauth-code-sentinel",
            "ordinary-business-code",
            "runtime-username"),
        captured.raw().stream().map(node -> node.asString()).toList());
    assertEquals(
        List.of(
            "[REDACTED]", "[REDACTED]", "[REDACTED]", "ordinary-business-code", "runtime-username"),
        captured.displayed().stream().map(node -> node.asString()).toList());
    assertEquals(
        "When uses <bearer>, <api/key>, <oauth.code>, <account.code>, and <username>",
        io.github.samzhu.topplecat.core.ScenarioTemplateRenderer.template(step));
  }

  @Test
  void resolvesCompilerApprovedScenarioAndStageParametersForTheActualJUnitInvocation()
      throws Exception {
    Path cases = tempDir.resolve("new-scenario-cases.json");
    Files.writeString(
        cases,
        """
        [{"caseId":"new-scenario-public","acId":"AC-NEW-RUNTIME",
          "inputs":{"value":"prepared","username":"bob","auth":{"accessToken":"runtime-secret"}},
          "expected":{"result":{"userId":"acct-runtimeuser","access_token":"runtime-secret"}}}]
        """);
    String previous = System.getProperty(ToppleJunit.PUBLIC_CASE_SOURCES_PROPERTY);
    String previousDefinition = System.getProperty(ToppleJunit.CONTRACT_DEFINITION_FILE_PROPERTY);
    String previousNarrative = System.getProperty(ToppleJunit.NARRATIVE_EVENTS_FILE_PROPERTY);
    String previousConsumption =
        System.getProperty(ToppleJunit.EXPECTED_CONSUMPTION_EVENTS_FILE_PROPERTY);
    String previousAttachments = System.getProperty(ToppleJunit.ATTACHMENTS_DIRECTORY_PROPERTY);
    Path definition = tempDir.resolve("new-scenario-definition.json");
    Path narrativeSidecar = tempDir.resolve("new-scenario-narrative.jsonl");
    Path consumptionSidecar = tempDir.resolve("new-scenario-consumption.jsonl");
    Path attachments = tempDir.resolve("new-scenario-attachments");
    Files.writeString(definition, ContractDefinitionJson.write(newScenarioDefinition()));
    NewScenarioFixture.stageClass = null;
    NewScenarioFixture.observedValue = null;
    NewScenarioFixture.suppliedUsername = "runtimeuser";
    NewScenarioFixture.readbackId = "acct-runtimeuser";
    try {
      System.setProperty(ToppleJunit.PUBLIC_CASE_SOURCES_PROPERTY, cases.toString());
      System.setProperty(ToppleJunit.CONTRACT_DEFINITION_FILE_PROPERTY, definition.toString());
      System.setProperty(ToppleJunit.NARRATIVE_EVENTS_FILE_PROPERTY, narrativeSidecar.toString());
      System.setProperty(
          ToppleJunit.EXPECTED_CONSUMPTION_EVENTS_FILE_PROPERTY, consumptionSidecar.toString());
      System.setProperty(ToppleJunit.ATTACHMENTS_DIRECTORY_PROPERTY, attachments.toString());
      SummaryGeneratingListener summary = new SummaryGeneratingListener();
      LauncherDiscoveryRequest request =
          LauncherDiscoveryRequestBuilder.request()
              .selectors(DiscoverySelectors.selectClass(NewScenarioFixture.class))
              .configurationParameter(FIXTURE_RUN, "true")
              .build();
      LauncherFactory.create().execute(request, summary);

      assertEquals(
          1,
          summary.getSummary().getTestsSucceededCount(),
          summary.getSummary().getFailures().toString());
      assertEquals("prepared", NewScenarioFixture.observedValue);
      assertNotEquals(NewScenarioFixture.RuntimeStage.class, NewScenarioFixture.stageClass);
      NarrativeExecution narrative =
          JSON.readValue(Files.readString(narrativeSidecar).trim(), NarrativeExecution.class);
      assertEquals(newScenarioDefinition().digest(), narrative.definitionDigest());
      assertEquals(
          List.of(
              NewScenarioFixture.RuntimeStage.class.getName() + "#prepares(Ljava/lang/String;)V",
              NewScenarioFixture.RuntimeStage.class.getName()
                  + "#observes(Ljava/lang/String;Lio/github/samzhu/topplecat/junit/ToppleAcceptanceExtensionTest$NewScenarioFixture$Auth;)V",
              NewScenarioFixture.RuntimeStage.class.getName()
                  + "#verifies(Lio/github/samzhu/topplecat/junit/ToppleCase;)V"),
          narrative.steps().stream().map(step -> step.stepId()).toList());
      assertEquals(
          List.of(NarrativeStepStatus.PASS, NarrativeStepStatus.PASS, NarrativeStepStatus.PASS),
          narrative.steps().stream().map(step -> step.status()).toList());
      assertEquals(1, narrative.steps().getFirst().attachments().size());
      assertEquals(List.of(), narrative.steps().getFirst().operationResults());
      assertEquals("[REDACTED]", narrative.steps().get(1).actualArguments().get(1).asString());
      assertEquals("runtimeuser", narrative.steps().get(1).actualArguments().getFirst().asString());
      assertEquals(
          "When submits <username> with <auth.accessToken>", narrative.steps().get(1).sentence());
      assertFalse(Files.readString(narrativeSidecar).contains("runtime-secret"));
      assertEquals(
          List.of(
              OperationResultStatus.PASSED,
              OperationResultStatus.PASSED,
              OperationResultStatus.PASSED,
              OperationResultStatus.PASSED,
              OperationResultStatus.PASSED),
          narrative.steps().get(1).operationResults().stream()
              .map(result -> result.status())
              .toList());
      assertEquals("profile", narrative.steps().get(2).operationResults().getFirst().operationId());
      assertEquals("result", narrative.steps().get(2).operationResults().getFirst().expectedKey());
      assertEquals(
          OperationDiagnostic.NONE,
          narrative.steps().get(2).operationResults().getFirst().diagnostic());
      assertEquals(
          OperationResultStatus.PASSED,
          narrative.steps().get(2).operationResults().getFirst().status());
      assertEquals("prepared", narrative.steps().getFirst().attachments().getFirst().title());
      assertEquals(
          "prepared\n",
          Files.readString(
              attachments.resolve(
                  Path.of(narrative.steps().getFirst().attachments().getFirst().relativePath())
                      .getFileName())));
      ExpectedConsumptionExecution consumption =
          JSON.readValue(
              Files.readString(consumptionSidecar).trim(), ExpectedConsumptionExecution.class);
      assertEquals("ASSERTED", consumption.expectedConsumption().get("result"));
    } finally {
      if (previous == null) {
        System.clearProperty(ToppleJunit.PUBLIC_CASE_SOURCES_PROPERTY);
      } else {
        System.setProperty(ToppleJunit.PUBLIC_CASE_SOURCES_PROPERTY, previous);
      }
      if (previousDefinition == null) {
        System.clearProperty(ToppleJunit.CONTRACT_DEFINITION_FILE_PROPERTY);
      } else {
        System.setProperty(ToppleJunit.CONTRACT_DEFINITION_FILE_PROPERTY, previousDefinition);
      }
      restore(ToppleJunit.NARRATIVE_EVENTS_FILE_PROPERTY, previousNarrative);
      restore(ToppleJunit.EXPECTED_CONSUMPTION_EVENTS_FILE_PROPERTY, previousConsumption);
      restore(ToppleJunit.ATTACHMENTS_DIRECTORY_PROPERTY, previousAttachments);
      NewScenarioFixture.suppliedUsername = null;
    }
  }

  @Test
  void recordsPassingChecksAndAttributesWrongReadbackIdBeforeFailing() throws Exception {
    Path cases = tempDir.resolve("operation-cases.json");
    Files.writeString(
        cases,
        """
        [{"caseId":"operation-failure","acId":"AC-NEW-RUNTIME",
          "inputs":{"value":"prepared","username":"bob","auth":{"accessToken":"runtime-secret"}},
          "expected":{"result":{"userId":"acct-bob","access_token":"runtime-secret"}}}]
        """);
    String previousCases = System.getProperty(ToppleJunit.PUBLIC_CASE_SOURCES_PROPERTY);
    String previousDefinition = System.getProperty(ToppleJunit.CONTRACT_DEFINITION_FILE_PROPERTY);
    String previousNarrative = System.getProperty(ToppleJunit.NARRATIVE_EVENTS_FILE_PROPERTY);
    String previousConsumption =
        System.getProperty(ToppleJunit.EXPECTED_CONSUMPTION_EVENTS_FILE_PROPERTY);
    String previousAttachments = System.getProperty(ToppleJunit.ATTACHMENTS_DIRECTORY_PROPERTY);
    Path definition = tempDir.resolve("operation-definition.json");
    Path narrativeSidecar = tempDir.resolve("operation-narrative.jsonl");
    Path consumptionSidecar = tempDir.resolve("operation-consumption.jsonl");
    Files.writeString(definition, ContractDefinitionJson.write(newScenarioDefinition()));
    NewScenarioFixture.readbackId = "acct-other";
    try {
      System.setProperty(ToppleJunit.PUBLIC_CASE_SOURCES_PROPERTY, cases.toString());
      System.setProperty(ToppleJunit.CONTRACT_DEFINITION_FILE_PROPERTY, definition.toString());
      System.setProperty(ToppleJunit.NARRATIVE_EVENTS_FILE_PROPERTY, narrativeSidecar.toString());
      System.setProperty(
          ToppleJunit.EXPECTED_CONSUMPTION_EVENTS_FILE_PROPERTY, consumptionSidecar.toString());
      System.setProperty(ToppleJunit.ATTACHMENTS_DIRECTORY_PROPERTY, tempDir.toString());
      SummaryGeneratingListener summary = new SummaryGeneratingListener();
      LauncherDiscoveryRequest request =
          LauncherDiscoveryRequestBuilder.request()
              .selectors(DiscoverySelectors.selectClass(NewScenarioFixture.class))
              .configurationParameter(FIXTURE_RUN, "true")
              .build();
      LauncherFactory.create().execute(request, summary);

      assertEquals(1, summary.getSummary().getTestsFailedCount());
      String junitFailure =
          summary.getSummary().getFailures().getFirst().getException().getMessage();
      assertFalse(junitFailure.contains("runtime-secret"));
      assertFalse(Files.readString(narrativeSidecar).contains("runtime-secret"));
      NarrativeExecution narrative =
          JSON.readValue(Files.readString(narrativeSidecar).trim(), NarrativeExecution.class);
      var results = narrative.steps().get(1).operationResults();
      assertEquals(
          List.of(
              OperationResultStatus.PASSED,
              OperationResultStatus.PASSED,
              OperationResultStatus.PASSED,
              OperationResultStatus.PASSED,
              OperationResultStatus.FAILED),
          results.stream().map(result -> result.status()).toList());
      assertEquals("profile", results.getLast().operationId());
      assertTrue(results.getLast().left().present());
      assertTrue(results.getLast().right().present());
      assertEquals("acct-bob", results.getLast().left().value().asString());
      assertEquals("acct-other", results.getLast().right().value().asString());
      ExpectedConsumptionExecution consumption =
          JSON.readValue(
              Files.readString(consumptionSidecar).trim(), ExpectedConsumptionExecution.class);
      assertEquals("UNTOUCHED", consumption.expectedConsumption().get("result"));
    } finally {
      restore(ToppleJunit.PUBLIC_CASE_SOURCES_PROPERTY, previousCases);
      restore(ToppleJunit.CONTRACT_DEFINITION_FILE_PROPERTY, previousDefinition);
      restore(ToppleJunit.NARRATIVE_EVENTS_FILE_PROPERTY, previousNarrative);
      restore(ToppleJunit.EXPECTED_CONSUMPTION_EVENTS_FILE_PROPERTY, previousConsumption);
      restore(ToppleJunit.ATTACHMENTS_DIRECTORY_PROPERTY, previousAttachments);
    }
  }

  @Test
  void keepsOperationObservationsSeparateAcrossCaseRows() throws Exception {
    Path cases = tempDir.resolve("operation-case-rows.json");
    Files.writeString(
        cases,
        """
        [
          {"caseId":"operation-bob","acId":"AC-NEW-RUNTIME",
           "inputs":{"value":"prepared","username":"bob","auth":{"accessToken":"bob-secret"}},
           "expected":{"result":{"userId":"acct-bob","access_token":"bob-secret"}}},
          {"caseId":"operation-alice","acId":"AC-NEW-RUNTIME",
           "inputs":{"value":"prepared","username":"alice","auth":{"accessToken":"alice-secret"}},
           "expected":{"result":{"userId":"acct-alice","access_token":"alice-secret"}}}
        ]
        """);
    String previousCases = System.getProperty(ToppleJunit.PUBLIC_CASE_SOURCES_PROPERTY);
    String previousDefinition = System.getProperty(ToppleJunit.CONTRACT_DEFINITION_FILE_PROPERTY);
    String previousNarrative = System.getProperty(ToppleJunit.NARRATIVE_EVENTS_FILE_PROPERTY);
    String previousAttachments = System.getProperty(ToppleJunit.ATTACHMENTS_DIRECTORY_PROPERTY);
    Path definition = tempDir.resolve("operation-case-definition.json");
    Path narrativeSidecar = tempDir.resolve("operation-case-narrative.jsonl");
    Files.writeString(definition, ContractDefinitionJson.write(newScenarioDefinition()));
    NewScenarioFixture.readbackId = null;
    try {
      System.setProperty(ToppleJunit.PUBLIC_CASE_SOURCES_PROPERTY, cases.toString());
      System.setProperty(ToppleJunit.CONTRACT_DEFINITION_FILE_PROPERTY, definition.toString());
      System.setProperty(ToppleJunit.NARRATIVE_EVENTS_FILE_PROPERTY, narrativeSidecar.toString());
      System.setProperty(ToppleJunit.ATTACHMENTS_DIRECTORY_PROPERTY, tempDir.toString());
      SummaryGeneratingListener summary = new SummaryGeneratingListener();
      LauncherDiscoveryRequest request =
          LauncherDiscoveryRequestBuilder.request()
              .selectors(DiscoverySelectors.selectClass(NewScenarioFixture.class))
              .configurationParameter(FIXTURE_RUN, "true")
              .build();
      LauncherFactory.create().execute(request, summary);

      assertEquals(2, summary.getSummary().getTestsSucceededCount());
      List<NarrativeExecution> executions =
          Files.readAllLines(narrativeSidecar).stream()
              .map(line -> {
                try {
                  return JSON.readValue(line, NarrativeExecution.class);
                } catch (Exception exception) {
                  throw new AssertionError("Narrative event was not valid JSON.");
                }
              })
              .toList();
      assertEquals(
          Map.of("operation-bob", "acct-bob", "operation-alice", "acct-alice"),
          executions.stream()
              .collect(
                  java.util.stream.Collectors.toMap(
                      NarrativeExecution::caseId,
                      execution ->
                          execution
                              .steps()
                              .get(2)
                              .operationResults()
                              .get(0)
                              .left()
                              .value()
                              .get("userId")
                              .asString())));
      String sidecar = Files.readString(narrativeSidecar);
      assertFalse(sidecar.contains("bob-secret"));
      assertFalse(sidecar.contains("alice-secret"));
    } finally {
      restore(ToppleJunit.PUBLIC_CASE_SOURCES_PROPERTY, previousCases);
      restore(ToppleJunit.CONTRACT_DEFINITION_FILE_PROPERTY, previousDefinition);
      restore(ToppleJunit.NARRATIVE_EVENTS_FILE_PROPERTY, previousNarrative);
      restore(ToppleJunit.ATTACHMENTS_DIRECTORY_PROPERTY, previousAttachments);
    }
  }

  @Test
  void missingScenarioStepsWriteSkippedNarrativeEvidenceBeforeTheInvocationFails()
      throws Exception {
    Path cases = tempDir.resolve("missing-scenario-cases.json");
    Files.writeString(
        cases,
        """
        [{"caseId":"missing-scenario-public","acId":"AC-MISSING-SCENARIO",
          "inputs":{"value":"prepared"},"expected":{"result":"prepared"}}]
        """);
    String previousCases = System.getProperty(ToppleJunit.PUBLIC_CASE_SOURCES_PROPERTY);
    String previousDefinition = System.getProperty(ToppleJunit.CONTRACT_DEFINITION_FILE_PROPERTY);
    String previousNarrative = System.getProperty(ToppleJunit.NARRATIVE_EVENTS_FILE_PROPERTY);
    Path definition = tempDir.resolve("missing-scenario-definition.json");
    Path narrativeSidecar = tempDir.resolve("missing-scenario-narrative.jsonl");
    Files.writeString(definition, ContractDefinitionJson.write(missingScenarioDefinition()));
    try {
      System.setProperty(ToppleJunit.PUBLIC_CASE_SOURCES_PROPERTY, cases.toString());
      System.setProperty(ToppleJunit.CONTRACT_DEFINITION_FILE_PROPERTY, definition.toString());
      System.setProperty(ToppleJunit.NARRATIVE_EVENTS_FILE_PROPERTY, narrativeSidecar.toString());
      SummaryGeneratingListener summary = new SummaryGeneratingListener();
      LauncherDiscoveryRequest request =
          LauncherDiscoveryRequestBuilder.request()
              .selectors(DiscoverySelectors.selectClass(MissingScenarioFixture.class))
              .configurationParameter(FIXTURE_RUN, "true")
              .build();

      LauncherFactory.create().execute(request, summary);

      assertEquals(1, summary.getSummary().getTestsFailedCount());
      assertEquals(
          "The Scenario executed 2 of 3 compiler-described Steps.",
          summary.getSummary().getFailures().getFirst().getException().getMessage());
      NarrativeExecution narrative =
          JSON.readValue(Files.readString(narrativeSidecar).trim(), NarrativeExecution.class);
      assertEquals(
          List.of(NarrativeStepStatus.PASS, NarrativeStepStatus.PASS, NarrativeStepStatus.SKIPPED),
          narrative.steps().stream().map(step -> step.status()).toList());
      assertEquals(
          MissingScenarioFixture.RuntimeStage.class.getName() + "#confirms()V",
          narrative.steps().get(2).stepId());
    } finally {
      restore(ToppleJunit.PUBLIC_CASE_SOURCES_PROPERTY, previousCases);
      restore(ToppleJunit.CONTRACT_DEFINITION_FILE_PROPERTY, previousDefinition);
      restore(ToppleJunit.NARRATIVE_EVENTS_FILE_PROPERTY, previousNarrative);
    }
  }

  @Test
  void conflictingScenarioResolverFailsBeforeTheAcceptanceBodyRuns() throws Exception {
    Path cases = tempDir.resolve("resolver-conflict-cases.json");
    Files.writeString(
        cases,
        """
        [{"caseId":"resolver-conflict-public","acId":"AC-RESOLVER-CONFLICT",
          "inputs":{},"expected":{"result":"ok"}}]
        """);
    String previousCases = System.getProperty(ToppleJunit.PUBLIC_CASE_SOURCES_PROPERTY);
    String previousDefinition = System.getProperty(ToppleJunit.CONTRACT_DEFINITION_FILE_PROPERTY);
    Path definition = tempDir.resolve("resolver-conflict-definition.json");
    Files.writeString(definition, ContractDefinitionJson.write(resolverConflictDefinition()));
    ResolverConflictFixture.bodyRan = false;
    try {
      System.setProperty(ToppleJunit.PUBLIC_CASE_SOURCES_PROPERTY, cases.toString());
      System.setProperty(ToppleJunit.CONTRACT_DEFINITION_FILE_PROPERTY, definition.toString());
      SummaryGeneratingListener summary = new SummaryGeneratingListener();
      LauncherDiscoveryRequest request =
          LauncherDiscoveryRequestBuilder.request()
              .selectors(DiscoverySelectors.selectClass(ResolverConflictFixture.class))
              .configurationParameter(FIXTURE_RUN, "true")
              .build();

      LauncherFactory.create().execute(request, summary);

      assertEquals(1, summary.getSummary().getTestsFailedCount());
      assertEquals(false, ResolverConflictFixture.bodyRan);
      assertEquals(
          true,
          summary
              .getSummary()
              .getFailures()
              .getFirst()
              .getException()
              .getMessage()
              .contains("multiple competing ParameterResolvers"));
    } finally {
      restore(ToppleJunit.PUBLIC_CASE_SOURCES_PROPERTY, previousCases);
      restore(ToppleJunit.CONTRACT_DEFINITION_FILE_PROPERTY, previousDefinition);
    }
  }

  static final class FixtureOnlyCondition implements ExecutionCondition {
    @Override
    public ConditionEvaluationResult evaluateExecutionCondition(ExtensionContext context) {
      return context
          .getConfigurationParameter(FIXTURE_RUN)
          .filter("true"::equals)
          .map(value -> ConditionEvaluationResult.enabled("launcher fixture"))
          .orElseGet(() -> ConditionEvaluationResult.disabled("nested fixture"));
    }
  }

  @ExtendWith(FixtureOnlyCondition.class)
  static final class HollowFixture {
    @ToppleAcceptanceTest("AC-CART-COUPON")
    void acceptsTheCaseButNeverVerifiesIt(
        ToppleCase ignored, ToppleScenario scenario, HollowStage stage) {
      scenario.then(stage).leaves_the_contract_unverified(ignored);
    }

    static class HollowStage extends ToppleStage {
      void leaves_the_contract_unverified(ToppleCase ignored) {}
    }
  }

  @ExtendWith(FixtureOnlyCondition.class)
  static final class ReadOnlyFixture {
    @ToppleAcceptanceTest("AC-CART-COUPON")
    void readsExpectedButNeverVerifiesIt(ToppleCase c, ToppleScenario scenario, ReadStage stage) {
      scenario.then(stage).reads_the_expected_value(c);
    }

    static class ReadStage extends ToppleStage {
      void reads_the_expected_value(ToppleCase c) {
        c.expected("discount", Integer.class);
      }
    }
  }

  @ExtendWith(FixtureOnlyCondition.class)
  static final class NewScenarioFixture {
    static Class<?> stageClass;
    static String observedValue;
    static String suppliedUsername;
    static String readbackId;

    @ToppleAcceptanceTest("AC-NEW-RUNTIME")
    void executesOneCompilerDescribedScenario(
        ToppleCase c, ToppleScenario scenario, RuntimeStage stage) {
      scenario.given(stage).prepares(c.input("value", String.class));
      scenario
          .when(stage)
          .observes(
              suppliedUsername == null ? c.input("username", String.class) : suppliedUsername,
              c.input("auth", Auth.class));
      scenario.then(stage).verifies(c);
    }

    static class RuntimeStage extends ToppleStage {
      private String value;
      private Map<String, Object> profile;

      void prepares(String value) {
        this.value = value;
        stageClass = getClass();
        step().attach(ToppleAttachment.text("prepared", value + System.lineSeparator()));
      }

      void observes(String username, Auth auth) {
        observedValue = value;
        String userId = "acct-" + username;
        profile = Map.of("userId", userId, "access_token", auth.accessToken());
        step().observe("profile", profile);
        step().observe("readback", Map.of("userId", readbackId == null ? userId : readbackId));
      }

      void verifies(ToppleCase c) {
        c.verify("result", profile);
      }
    }

    record Auth(String accessToken) {}
  }

  record CheckoutRequest(SensitiveParameter coupon, List<NestedLine> lines) {}

  record NestedLine(String sku, int quantity) {}

  record SensitiveParameter(String code) {
    @Override
    public String toString() {
      return "DO-NOT-SHOW-SENSITIVE-TOSTRING";
    }
  }

  @ExtendWith(FixtureOnlyCondition.class)
  static final class MissingScenarioFixture {
    @ToppleAcceptanceTest("AC-MISSING-SCENARIO")
    void executesOnlyTheDescriptorPrefix(
        ToppleCase c, ToppleScenario scenario, RuntimeStage stage) {
      scenario.given(stage).prepares(c.input("value", String.class));
      scenario.when(stage).matches(c);
    }

    static class RuntimeStage extends ToppleStage {
      private String value;

      void prepares(String value) {
        this.value = value;
      }

      void matches(ToppleCase c) {
        c.verify("result", value);
      }

      void confirms() {}
    }
  }

  @ExtendWith({FixtureOnlyCondition.class, CompetingScenarioResolver.class})
  static final class ResolverConflictFixture {
    static boolean bodyRan;

    @ToppleAcceptanceTest("AC-RESOLVER-CONFLICT")
    void mustNotRun(ToppleCase ignored, ToppleScenario scenario, RuntimeStage stage) {
      bodyRan = true;
    }

    static class RuntimeStage extends ToppleStage {
      void prepares() {}
    }
  }

  static final class CompetingScenarioResolver implements ParameterResolver {
    @Override
    public boolean supportsParameter(ParameterContext parameter, ExtensionContext context) {
      return parameter.getParameter().getType() == ToppleScenario.class;
    }

    @Override
    public Object resolveParameter(ParameterContext parameter, ExtensionContext context) {
      throw new AssertionError("JUnit should reject the competing resolver before resolution.");
    }
  }

  static final class TitleFixture {
    @Test
    @DisplayName("Readable title")
    void displayTitle() {}

    @Test
    @DisplayName("Fallback title")
    void namedTitle() {}

    @Test
    void derivedFromMethodName() {}
  }

  private static ContractDefinition newScenarioDefinition() {
    Method method;
    try {
      method =
          NewScenarioFixture.class.getDeclaredMethod(
              "executesOneCompilerDescribedScenario",
              ToppleCase.class,
              ToppleScenario.class,
              NewScenarioFixture.RuntimeStage.class);
    } catch (ReflectiveOperationException exception) {
      throw new AssertionError(exception);
    }
    String identity =
        method.getDeclaringClass().getName()
            + "#"
            + method.getName()
            + MethodType.methodType(method.getReturnType(), method.getParameterTypes())
                .descriptorString();
    String stage = NewScenarioFixture.RuntimeStage.class.getName();
    ScenarioTemplate scenario =
        new ScenarioTemplate(
            "AC-NEW-RUNTIME|" + identity,
            identity,
            new SourceRef("ToppleAcceptanceExtensionTest.java", 1, 1),
            List.of(
                new StepTemplate(
                    stage + "#prepares(Ljava/lang/String;)V",
                    StepPhase.GIVEN,
                    List.of(new StepToken(StepTokenKind.PHASE, "GIVEN")),
                    List.of(),
                    new SourceRef("ToppleAcceptanceExtensionTest.java", 1, 1),
                    stage,
                    List.of(),
                    List.of()),
                new StepTemplate(
                    stage
                        + "#observes(Ljava/lang/String;Lio/github/samzhu/topplecat/junit/ToppleAcceptanceExtensionTest$NewScenarioFixture$Auth;)V",
                    StepPhase.WHEN,
                    List.of(
                        new StepToken(StepTokenKind.PHASE, "WHEN"),
                        new StepToken(StepTokenKind.LITERAL, "submits "),
                        new StepToken(StepTokenKind.ARGUMENT, "0"),
                        new StepToken(StepTokenKind.LITERAL, " with "),
                        new StepToken(StepTokenKind.ARGUMENT, "1")),
                    List.of(
                        new ArgumentBinding(0, "username", "/inputs/username"),
                        new ArgumentBinding(1, "auth.accessToken", "/inputs/auth/accessToken")),
                    new SourceRef("ToppleAcceptanceExtensionTest.java", 1, 1),
                    stage,
                    List.of(
                        new OperationTemplate(
                            "form",
                            "identity provider",
                            "POST",
                            "",
                            "",
                            "application/x-www-form-urlencoded",
                            List.of(),
                            List.of(
                                new OperationInputBinding(
                                    "username", OperationInputLocation.FORM, 0, ""))),
                        new OperationTemplate(
                            "profile",
                            "identity provider",
                            "GET",
                            "/profile",
                            "",
                            "application/json",
                            List.of("result"),
                            List.of()),
                        new OperationTemplate(
                            "readback",
                            "account store",
                            "LOOKUP",
                            "",
                            "",
                            "",
                            List.of(),
                            List.of(
                                new OperationInputBinding(
                                    "username",
                                    OperationInputLocation.ARGUMENT,
                                    0,
                                    "/inputs/username")))),
                    List.of(
                        new OperationCheckTemplate(
                            "profile",
                            "/userId",
                            OperationCheckOperator.NON_BLANK,
                            "",
                            "",
                            "",
                            "",
                            "",
                            0,
                            false),
                        new OperationCheckTemplate(
                            "profile",
                            "/userId",
                            OperationCheckOperator.EQUAL,
                            "form",
                            "",
                            "username",
                            "",
                            "",
                            0,
                            true),
                        new OperationCheckTemplate(
                            "profile",
                            "/userId",
                            OperationCheckOperator.MATCHES,
                            "",
                            "",
                            "",
                            "acct-[a-z]+",
                            "",
                            0,
                            false),
                        new OperationCheckTemplate(
                            "profile",
                            "/userId",
                            OperationCheckOperator.EQUAL,
                            "readback",
                            "",
                            "username",
                            "",
                            "",
                            0,
                            true),
                        new OperationCheckTemplate(
                            "profile",
                            "/userId",
                            OperationCheckOperator.EQUAL,
                            "readback",
                            "/userId",
                            "",
                            "",
                            "",
                            0,
                            false))),
                new StepTemplate(
                    stage + "#verifies(Lio/github/samzhu/topplecat/junit/ToppleCase;)V",
                    StepPhase.THEN,
                    List.of(new StepToken(StepTokenKind.PHASE, "THEN")),
                    List.of(),
                    new SourceRef("ToppleAcceptanceExtensionTest.java", 1, 1),
                    stage,
                    List.of(),
                    List.of())),
            1,
            List.of(new ScenarioStage(2, stage)));
    return ContractDefinition.withComputedDigest(
        List.of(new AcceptanceContract("AC-NEW-RUNTIME", "New runtime", scenario, List.of())));
  }

  private static ContractDefinition hollowDefinition() {
    return oneStepDefinition(
        HollowFixture.class,
        "acceptsTheCaseButNeverVerifiesIt",
        HollowFixture.HollowStage.class,
        "leaves_the_contract_unverified(Lio/github/samzhu/topplecat/junit/ToppleCase;)V");
  }

  private static ContractDefinition readOnlyDefinition() {
    return oneStepDefinition(
        ReadOnlyFixture.class,
        "readsExpectedButNeverVerifiesIt",
        ReadOnlyFixture.ReadStage.class,
        "reads_the_expected_value(Lio/github/samzhu/topplecat/junit/ToppleCase;)V");
  }

  private static ContractDefinition oneStepDefinition(
      Class<?> fixture,
      String methodName,
      Class<? extends ToppleStage> stageType,
      String stageMethod) {
    try {
      Method method =
          fixture.getDeclaredMethod(methodName, ToppleCase.class, ToppleScenario.class, stageType);
      String identity = methodIdentity(method);
      String stage = stageType.getName();
      ScenarioTemplate scenario =
          new ScenarioTemplate(
              "AC-CART-COUPON|" + identity,
              identity,
              new SourceRef("ToppleAcceptanceExtensionTest.java", 1, 1),
              List.of(step(stage, stageMethod, StepPhase.THEN)),
              1,
              List.of(new ScenarioStage(2, stage)));
      return ContractDefinition.withComputedDigest(
          List.of(
              new AcceptanceContract(
                  "AC-CART-COUPON", "Expected consumption", scenario, List.of())));
    } catch (ReflectiveOperationException exception) {
      throw new AssertionError(exception);
    }
  }

  private static ContractDefinition missingScenarioDefinition() {
    Method method;
    try {
      method =
          MissingScenarioFixture.class.getDeclaredMethod(
              "executesOnlyTheDescriptorPrefix",
              ToppleCase.class,
              ToppleScenario.class,
              MissingScenarioFixture.RuntimeStage.class);
    } catch (ReflectiveOperationException exception) {
      throw new AssertionError(exception);
    }
    String identity = methodIdentity(method);
    String stage = MissingScenarioFixture.RuntimeStage.class.getName();
    ScenarioTemplate scenario =
        new ScenarioTemplate(
            "AC-MISSING-SCENARIO|" + identity,
            identity,
            new SourceRef("ToppleAcceptanceExtensionTest.java", 1, 1),
            List.of(
                step(stage, "prepares(Ljava/lang/String;)V", StepPhase.GIVEN),
                step(
                    stage,
                    "matches(Lio/github/samzhu/topplecat/junit/ToppleCase;)V",
                    StepPhase.WHEN),
                step(stage, "confirms()V", StepPhase.THEN)),
            1,
            List.of(new ScenarioStage(2, stage)));
    return ContractDefinition.withComputedDigest(
        List.of(
            new AcceptanceContract(
                "AC-MISSING-SCENARIO", "Missing Scenario", scenario, List.of())));
  }

  private static ContractDefinition resolverConflictDefinition() {
    Method method;
    try {
      method =
          ResolverConflictFixture.class.getDeclaredMethod(
              "mustNotRun",
              ToppleCase.class,
              ToppleScenario.class,
              ResolverConflictFixture.RuntimeStage.class);
    } catch (ReflectiveOperationException exception) {
      throw new AssertionError(exception);
    }
    String identity = methodIdentity(method);
    String stage = ResolverConflictFixture.RuntimeStage.class.getName();
    ScenarioTemplate scenario =
        new ScenarioTemplate(
            "AC-RESOLVER-CONFLICT|" + identity,
            identity,
            new SourceRef("ToppleAcceptanceExtensionTest.java", 1, 1),
            List.of(step(stage, "prepares()V", StepPhase.GIVEN)),
            1,
            List.of(new ScenarioStage(2, stage)));
    return ContractDefinition.withComputedDigest(
        List.of(
            new AcceptanceContract(
                "AC-RESOLVER-CONFLICT", "Resolver conflict", scenario, List.of())));
  }

  private static String methodIdentity(Method method) {
    return method.getDeclaringClass().getName()
        + "#"
        + method.getName()
        + MethodType.methodType(method.getReturnType(), method.getParameterTypes())
            .descriptorString();
  }

  private static StepTemplate step(String stage, String methodDescriptor, StepPhase phase) {
    String methodName = methodDescriptor.substring(0, methodDescriptor.indexOf('('));
    return new StepTemplate(
        stage + "#" + methodDescriptor,
        phase,
        List.of(
            new StepToken(StepTokenKind.PHASE, phase.name()),
            new StepToken(StepTokenKind.LITERAL, methodName)),
        List.of(),
        new SourceRef("ToppleAcceptanceExtensionTest.java", 1, 1),
        stage,
        List.of(),
        List.of());
  }

  private static void restore(String property, String value) {
    if (value == null) {
      System.clearProperty(property);
    } else {
      System.setProperty(property, value);
    }
  }
}
