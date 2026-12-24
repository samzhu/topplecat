package io.github.samzhu.topplecat.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

class ContractDefinitionJsonTest {
  private static final JsonMapper JSON = JsonMapper.builder().build();

  @Test
  void scenarioModelsRejectLegacySentinelWithCurrentSchema() throws Exception {
    CompilerScenarioDescriptor valid =
        new CompilerScenarioDescriptor(
            CompilerScenarioDescriptor.SCHEMA_VERSION,
            "AC-INVALID",
            "Invalid scenario",
            "scenario",
            "fixture.Test",
            "accepts",
            "(LToppleCase;)V",
            new SourceRef("Fixture.java", 1, 1),
            List.of(stepWithOperation("GET")),
            1,
            List.of(new ScenarioStage(2, "fixture.Stage")));
    ObjectNode invalid = JSON.valueToTree(valid);
    invalid.put("scenarioParameterIndex", -1);
    invalid.set("stageParameters", JSON.createArrayNode());

    assertThrows(
        RuntimeException.class,
        () -> CompilerScenarioDescriptorJson.read(JSON.writeValueAsString(invalid)));
    assertThrows(
        ToppleCatException.class,
        () ->
            new ScenarioTemplate(
                "scenario",
                "fixture.Test#accepts()V",
                new SourceRef("Fixture.java", 1, 1),
                List.of(stepWithOperation("GET")),
                -1,
                List.of()));
  }

  @Test
  void canonicalDigestIgnoresSourceCoordinatesAndDiscoveryOrderButChangesForContractContent()
      throws Exception {
    ContractDefinition first =
        definition("Title", "/inputs/cart/id", "customer-1", "Fixture.java", 1);
    ContractDefinition reorderedAndReformatted =
        definition("Title", "/inputs/cart/id", "customer-1", "Renamed.java", 99);
    ContractDefinition changedTemplate =
        definition("Changed title", "/inputs/cart/id", "customer-1", "Fixture.java", 1);
    ContractDefinition changedBinding =
        definition("Title", "/inputs/cart/customerId", "customer-1", "Fixture.java", 1);
    ContractDefinition changedCase =
        definition("Title", "/inputs/cart/id", "customer-2", "Fixture.java", 1);

    assertEquals(first.digest(), reorderedAndReformatted.digest());
    assertNotEquals(first.digest(), changedTemplate.digest());
    assertNotEquals(first.digest(), changedBinding.digest());
    assertNotEquals(first.digest(), changedCase.digest());
  }

  @Test
  void jsonRoundTripsAndUnknownSchemaFailsClosed() throws Exception {
    ContractDefinition definition =
        definition("Title", "/inputs/cart/id", "customer-1", "Fixture.java", 1);

    assertEquals(definition, ContractDefinitionJson.read(ContractDefinitionJson.write(definition)));
    ToppleCatException failure =
        assertThrows(
            ToppleCatException.class,
            () ->
                ContractDefinitionJson.read(
                    """
                    {"schemaVersion":"topplecat.contract-definition.v3","digest":"abc","acceptanceConditions":[]}
                    """));
    assertEquals(
        "Unsupported contract-definition schema: topplecat.contract-definition.v3",
        failure.getMessage());
  }

  @Test
  void serializationMasksCredentialRowsButKeepsDigestsFromRawValues() throws Exception {
    ContractDefinition first = credentialDefinition("public-one", "hidden-one");
    ContractDefinition changedPublic = credentialDefinition("public-two", "hidden-one");
    ContractDefinition changedHidden = credentialDefinition("public-one", "hidden-two");
    String firstJson = ContractDefinitionJson.write(first);
    String changedPublicJson = ContractDefinitionJson.write(changedPublic);
    String changedHiddenJson = ContractDefinitionJson.write(changedHidden);

    assertEquals(caseProjection(firstJson), caseProjection(changedPublicJson));
    assertEquals(caseProjection(firstJson), caseProjection(changedHiddenJson));
    assertNotEquals(first.digest(), changedPublic.digest());
    assertNotEquals(first.publicDigest(), changedPublic.publicDigest());
    assertEquals(first.publicDigest(), changedHidden.publicDigest());
    assertNotEquals(first.digest(), changedHidden.digest());
    assertEquals(first.digest(), ContractDefinitionJson.read(firstJson).digest());
    assertEquals(first.publicDigest(), ContractDefinitionJson.read(firstJson).publicDigest());
    assertEquals(
        first.acceptanceConditions().getFirst().properties(),
        ContractDefinitionJson.read(firstJson).acceptanceConditions().getFirst().properties());
    for (var marker :
        List.of(
            Map.entry("password", "public-one"),
            Map.entry("password", "hidden-one"),
            Map.entry("cookie", "cookie-value"),
            Map.entry("apiKey", "api-value"),
            Map.entry("oauth code", "oauth-code"),
            Map.entry("callback", "callback-value"))) {
      assertFalse(
          firstJson.contains(marker.getValue()), "unredacted credential class " + marker.getKey());
    }
    assertTrue(firstJson.contains("ordinary state"));
    assertTrue(firstJson.contains("problem.code"));
    assertTrue(firstJson.contains("ordinary-code"));
    assertTrue(firstJson.contains("[REDACTED]"));
  }

  @Test
  void keepsAuthoredCaseOrderInProjectionWithoutChangingCanonicalDigest() throws Exception {
    ContractDefinition authored =
        definition("Title", "/inputs/cart/id", "customer-1", "Fixture.java", 1);
    ContractDefinition reversed =
        definition("Title", "/inputs/cart/id", "customer-1", "Fixture.java", 1, true);

    assertEquals(authored.digest(), reversed.digest());
    assertEquals(List.of("case-z", "case-a"), caseIds(authored));
    assertEquals(List.of("case-a", "case-z"), caseIds(reversed));
    assertEquals(reversed, ContractDefinitionJson.read(ContractDefinitionJson.write(reversed)));
  }

  @Test
  void operationDeclarationsChangeTheCheckedDigest() throws Exception {
    StepTemplate withGet = stepWithOperation("GET");
    StepTemplate withPost = stepWithOperation("POST");

    ContractDefinition first = definitionWithStep(withGet);
    ContractDefinition changed = definitionWithStep(withPost);
    ContractDefinition changedCheck = definitionWithStep(stepWithRegexCheck());

    assertNotEquals(first.digest(), changed.digest());
    assertNotEquals(first.digest(), changedCheck.digest());
    assertEquals(first, ContractDefinitionJson.read(ContractDefinitionJson.write(first)));
  }

  @Test
  void preservesDecimalValuesWhenReadingContractAndDigestingCaseRows() throws Exception {
    String source =
        ContractDefinitionJson.write(
            definition("Title", "/inputs/cart/id", "customer-1", "Fixture.java", 1));
    ContractDefinition first =
        ContractDefinitionJson.read(
            source.replaceAll(
                "\"receipt\"\\s*:\\s*true", "\"receipt\":{\"amount\":123.456789012345678901}"));
    ContractDefinition adjacent =
        ContractDefinitionJson.read(
            source.replaceAll(
                "\"receipt\"\\s*:\\s*true", "\"receipt\":{\"amount\":123.456789012345678902}"));

    assertEquals(
        0,
        first
            .acceptanceConditions()
            .getFirst()
            .cases()
            .getFirst()
            .expected()
            .get("receipt")
            .get("amount")
            .decimalValue()
            .compareTo(new java.math.BigDecimal("123.456789012345678901")));
    ContractDefinition recomputedFirst =
        ContractDefinition.withComputedDigest(first.acceptanceConditions());
    ContractDefinition recomputedAdjacent =
        ContractDefinition.withComputedDigest(adjacent.acceptanceConditions());
    assertEquals(
        recomputedFirst.digest(),
        ContractDefinition.withComputedDigest(
                ContractDefinitionJson.read(ContractDefinitionJson.write(recomputedFirst))
                    .acceptanceConditions())
            .digest());
    assertNotEquals(recomputedFirst.digest(), recomputedAdjacent.digest());
    assertNotEquals(ContractDefinitionJson.write(first), ContractDefinitionJson.write(adjacent));
  }

  @Test
  void currentStepJsonRequiresOperationsAndChecks() throws Exception {
    ContractDefinition definition =
        definition("Title", "/inputs/cart/id", "customer-1", "Fixture.java", 1);
    JsonNode source = JSON.readTree(ContractDefinitionJson.write(definition));
    ObjectNode step = firstStep(source);

    step.remove("operations");
    assertThrows(
        RuntimeException.class, () -> ContractDefinitionJson.read(JSON.writeValueAsString(source)));

    step.putArray("operations");
    step.remove("checks");
    assertThrows(
        RuntimeException.class, () -> ContractDefinitionJson.read(JSON.writeValueAsString(source)));
  }

  private static ObjectNode firstStep(JsonNode source) {
    return (ObjectNode)
        source.path("acceptanceConditions").get(0).path("scenario").path("steps").get(0);
  }

  @Test
  void rejectsTemplatePlaceholdersWithoutMatchingStructuredBindings() {
    assertThrows(
        ToppleCatException.class,
        () ->
            new StepTemplate(
                "fixture.Stage#step()V",
                StepPhase.GIVEN,
                List.of(new StepToken(StepTokenKind.ARGUMENT, "1")),
                List.of(new ArgumentBinding(0, "value", "/inputs/value")),
                new SourceRef("Fixture.java", 1, 1),
                "",
                List.of(),
                List.of()));
  }

  private static ContractDefinition definition(
      String title, String binding, String customer, String file, long line) throws Exception {
    return definition(title, binding, customer, file, line, false);
  }

  private static ContractDefinition definition(
      String title, String binding, String customer, String file, long line, boolean reverseCases)
      throws Exception {
    StepTemplate step =
        new StepTemplate(
            "fixture.Given#a_cart(Lfixture/Cart;)Lfixture/Given;",
            StepPhase.GIVEN,
            List.of(
                new StepToken(StepTokenKind.PHASE, "GIVEN"),
                new StepToken(StepTokenKind.LITERAL, "prepare "),
                new StepToken(StepTokenKind.ARGUMENT, "0")),
            List.of(new ArgumentBinding(0, "customerId", binding)),
            new SourceRef(file, line, 1),
            "",
            List.of(),
            List.of());
    CaseDefinition later =
        new CaseDefinition(
            "case-z",
            "AC-DEFINITION",
            CaseVisibility.PUBLIC,
            JSON.readTree("{\"cart\":{\"id\":\"" + customer + "\"}}"),
            JSON.readTree("{\"receipt\":true}"));
    CaseDefinition earlier =
        new CaseDefinition(
            "case-a",
            "AC-DEFINITION",
            CaseVisibility.HIDDEN,
            JSON.readTree("{\"cart\":{\"id\":\"" + customer + "\"}}"),
            JSON.readTree("{\"receipt\":true}"));
    return ContractDefinition.withComputedDigest(
        List.of(
            new AcceptanceContract(
                "AC-DEFINITION",
                title,
                new ScenarioTemplate(
                    "AC-DEFINITION|fixture.Test#accepts(LToppleCase;)V",
                    "fixture.Test#accepts(LToppleCase;)V",
                    new SourceRef(file, line, 1),
                    List.of(step),
                    1,
                    List.of(new ScenarioStage(2, "fixture.Stage"))),
                reverseCases ? List.of(earlier, later) : List.of(later, earlier))));
  }

  private static List<String> caseIds(ContractDefinition definition) {
    return definition.acceptanceConditions().getFirst().cases().stream()
        .map(CaseDefinition::caseId)
        .toList();
  }

  private static StepTemplate stepWithOperation(String method) {
    return new StepTemplate(
        "fixture.Given#request()V",
        StepPhase.WHEN,
        List.of(new StepToken(StepTokenKind.PHASE, "WHEN")),
        List.of(),
        new SourceRef("Fixture.java", 1, 1),
        "fixture.Given",
        List.of(
            new OperationTemplate(
                "profile",
                "Application",
                method,
                "/api/me",
                "",
                "",
                List.of("profileHttp"),
                List.of())),
        List.of(
            new OperationCheckTemplate(
                "profile",
                "/status",
                OperationCheckOperator.NON_BLANK,
                "",
                "",
                "",
                "",
                "",
                0,
                false)));
  }

  private static StepTemplate stepWithRegexCheck() {
    StepTemplate step = stepWithOperation("GET");
    return new StepTemplate(
        step.stepId(),
        step.phase(),
        step.tokens(),
        step.argumentBindings(),
        step.sourceRef(),
        step.stageBinaryName(),
        step.operations(),
        List.of(
            new OperationCheckTemplate(
                "profile",
                "/status",
                OperationCheckOperator.MATCHES,
                "",
                "",
                "",
                "acct-[a-z]+",
                "",
                0,
                false)));
  }

  private static ContractDefinition definitionWithStep(StepTemplate step) throws Exception {
    CaseDefinition testCase =
        new CaseDefinition(
            "case-a",
            "AC-DEFINITION",
            CaseVisibility.PUBLIC,
            JSON.readTree("{}"),
            JSON.readTree("{\"profileHttp\":{\"status\":200}}"));
    CaseDefinition hiddenCase =
        new CaseDefinition(
            "hidden-case-b",
            "AC-DEFINITION",
            CaseVisibility.HIDDEN,
            JSON.readTree("{}"),
            JSON.readTree("{\"profileHttp\":{\"status\":200}}"));
    return ContractDefinition.withComputedDigest(
        List.of(
            new AcceptanceContract(
                "AC-DEFINITION",
                "Title",
                new ScenarioTemplate(
                    "scenario",
                    "fixture.Test#accepts()V",
                    new SourceRef("Fixture.java", 1, 1),
                    List.of(step),
                    1,
                    List.of(new ScenarioStage(2, "fixture.Stage"))),
                List.of(testCase, hiddenCase))));
  }

  private static ContractDefinition credentialDefinition(
      String publicPassword, String hiddenPassword) throws Exception {
    CaseDefinition publicCase =
        new CaseDefinition(
            "public",
            "AC-CREDENTIALS",
            CaseVisibility.PUBLIC,
            JSON.readTree("{\"password\":\"" + publicPassword + "\",\"state\":\"ordinary state\"}"),
            JSON.readTree(
                "{\"cookie\":\"cookie-value\",\"problem.code\":\"ordinary-code\",\"apiKey\":\"api-value\"}"));
    CaseDefinition hiddenCase =
        new CaseDefinition(
            "hidden",
            "AC-CREDENTIALS",
            CaseVisibility.HIDDEN,
            JSON.readTree("{\"password\":\"" + hiddenPassword + "\"}"),
            JSON.readTree(
                "{\"oauth\":{\"code\":\"oauth-code\",\"redirect_uri\":\"https://idp.invalid/callback?code=callback-value\"}}"));
    return ContractDefinition.withComputedDigest(
        List.of(
            new AcceptanceContract(
                "AC-CREDENTIALS",
                "Credentials",
                new ScenarioTemplate(
                    "scenario",
                    "fixture.Test#accepts()V",
                    new SourceRef("Fixture.java", 1, 1),
                    List.of(stepWithOperation("GET")),
                    1,
                    List.of(new ScenarioStage(2, "fixture.Stage"))),
                List.of(publicCase, hiddenCase),
                List.of(
                    new PropertyDefinition(
                        "AC-CREDENTIALS",
                        "fixture.Test#property()V",
                        "credential property",
                        3,
                        2,
                        1,
                        new SourceRef("Fixture.java", 2, 1),
                        "0".repeat(64))))));
  }

  private static JsonNode caseProjection(String source) throws Exception {
    return JSON.readTree(source).path("acceptanceConditions").get(0).path("cases");
  }
}
