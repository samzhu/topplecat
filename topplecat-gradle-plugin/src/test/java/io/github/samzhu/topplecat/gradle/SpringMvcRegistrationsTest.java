package io.github.samzhu.topplecat.gradle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.samzhu.topplecat.core.AcceptanceContract;
import io.github.samzhu.topplecat.core.CaseDefinition;
import io.github.samzhu.topplecat.core.CaseVisibility;
import io.github.samzhu.topplecat.core.ContractDefinition;
import io.github.samzhu.topplecat.core.ContractDefinitionJson;
import io.github.samzhu.topplecat.core.OperationTemplate;
import io.github.samzhu.topplecat.core.ScenarioStage;
import io.github.samzhu.topplecat.core.ScenarioTemplate;
import io.github.samzhu.topplecat.core.SelectedSpecScope;
import io.github.samzhu.topplecat.core.SelectedSpecScopeJson;
import io.github.samzhu.topplecat.core.SourceRef;
import io.github.samzhu.topplecat.core.StepPhase;
import io.github.samzhu.topplecat.core.StepTemplate;
import io.github.samzhu.topplecat.gradle.MvcObservation.Binding;
import io.github.samzhu.topplecat.report.OperationNote.Site;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.json.JsonMapper;

class SpringMvcRegistrationsTest {
  private static final String METHOD = "example.LoginTest#login()V";
  private static final String HANDLER = "example.Users#me()Lexample/Profile;";
  private static final Site BEFORE = new Site("AC-LOGIN", 0, "example.Stage#open()V", "before");
  private static final Site AFTER = new Site("AC-LOGIN", 0, "example.Stage#open()V", "after");
  private static final OperationTemplate GRAPHQL =
      new OperationTemplate(
          "query", "Profile", "POST", "/graphql", "", "application/json", List.of(), List.of());
  private static final ContractDefinition DEFINITION =
      ContractDefinition.withComputedDigest(
          List.of(
              contract("AC-LOGIN", List.of(get("before"), GRAPHQL, get("after"))),
              contract("AC-OTHER", List.of(get("other"))),
              contract("AC-GRAPHQL", List.of(GRAPHQL))));

  @TempDir Path run;

  @Test
  void onlySelectedPublicMvcOperationsReachTheTestWorker() throws Exception {
    Files.writeString(run.resolve("run-id"), "current");
    var file =
        Files.writeString(run.resolve("definition"), ContractDefinitionJson.write(DEFINITION));
    var scope = run.resolve("scope");
    Files.writeString(
        scope,
        SelectedSpecScopeJson.write(
            SelectedSpecScope.forTestClass("example.LoginTest", List.of("AC-GRAPHQL"))));
    assertFalse(SpringMvcRegistrations.prepare(run, file, scope.toString()));
    assertFalse(Files.exists(run.resolve(MvcObservation.PLAN_FILE)));

    Files.writeString(
        scope,
        SelectedSpecScopeJson.write(
            SelectedSpecScope.forTestClass("example.LoginTest", List.of("AC-LOGIN"))));
    assertTrue(SpringMvcRegistrations.prepare(run, file, scope.toString()));
    var json = Files.readString(run.resolve(MvcObservation.PLAN_FILE));
    var plan = JsonMapper.shared().readValue(json, MvcObservation.Plan.class);
    assertEquals(Set.of("AC-LOGIN"), plan.byAc().keySet());
    assertEquals(
        List.of("before", "after"),
        plan.byAc().get("AC-LOGIN").queries().stream()
            .map(MvcObservation.Query::operationId)
            .toList());
    assertFalse(json.contains("case-value"));
    assertFalse(json.contains("hidden-row"));
  }

  @Test
  void anUnavailableOutputDirectoryLeavesTheTestAndStaticReaderAlone() throws Exception {
    Path occupied = Files.writeString(run.resolve(MvcObservation.DIRECTORY), "occupied");
    observation("current", HANDLER).writeIfAvailable(run);
    assertEquals("occupied", Files.readString(occupied));
    assertTrue(read().isEmpty());
  }

  @Test
  void requiresEveryPublicInvocationToAgreeAtEachSite() throws Exception {
    observation("current", HANDLER).writeIfAvailable(run);
    assertTrue(read().isEmpty());
    observation("current", "example.Other#me()V").writeIfAvailable(run);
    assertEquals(Map.of(BEFORE, HANDLER, AFTER, ""), read());
    observation("current", HANDLER).writeIfAvailable(run);
    assertTrue(read().isEmpty());
  }

  @Test
  void rejectsStaleRunsAndPartialOrDuplicateBindings() throws Exception {
    observation("current", HANDLER).writeIfAvailable(run);
    var valid = observation("current", HANDLER);
    var first = valid.bindings().getFirst();
    for (var invalid :
        List.of(
            observation("previous", HANDLER),
            new MvcObservation("current", "old", "AC-LOGIN", METHOD, valid.bindings()),
            new MvcObservation(
                "current", valid.publicDigest(), "AC-LOGIN", "wrong", valid.bindings()),
            new MvcObservation("current", valid.publicDigest(), "AC-LOGIN", METHOD, List.of(first)),
            new MvcObservation(
                "current", valid.publicDigest(), "AC-LOGIN", METHOD, List.of(first, first)))) {
      var file = run.resolve(MvcObservation.DIRECTORY).resolve("row.json");
      Files.writeString(file, JsonMapper.shared().writeValueAsString(invalid));
      assertTrue(read().isEmpty());
      Files.writeString(file, JsonMapper.shared().writeValueAsString(valid));
      assertEquals(Map.of(BEFORE, HANDLER, AFTER, HANDLER), read());
    }
    var extra = run.resolve(MvcObservation.DIRECTORY).resolve("extra.json");
    Files.writeString(extra, "{");
    assertTrue(read().isEmpty());
    Files.writeString(extra, " ".repeat(MvcObservation.MAX_BYTES + 1));
    assertTrue(read().isEmpty());
  }

  private Map<Site, String> read() {
    return SpringMvcRegistrations.read(
        run, "current", DEFINITION, DEFINITION.acceptanceConditions());
  }

  private static MvcObservation observation(String run, String after) {
    return new MvcObservation(
        run,
        DEFINITION.publicDigest(),
        "AC-LOGIN",
        METHOD,
        List.of(new Binding(0, "before", HANDLER), new Binding(0, "after", after)));
  }

  private static OperationTemplate get(String id) {
    return new OperationTemplate(id, "Profile", "GET", "/api/me", "", "", List.of(), List.of());
  }

  private static AcceptanceContract contract(String ac, List<OperationTemplate> ops) {
    var source = new SourceRef("LoginTest.java", 1, 1);
    var step =
        new StepTemplate(
            BEFORE.stepId(),
            StepPhase.WHEN,
            List.of(),
            List.of(),
            source,
            "example.Stage",
            ops,
            List.of());
    var scenario =
        new ScenarioTemplate(
            ac, METHOD, source, List.of(step), 1, List.of(new ScenarioStage(2, "example.Stage")));
    var value = JsonMapper.shared().createObjectNode().put("name", "case-value");
    return new AcceptanceContract(
        ac,
        ac,
        scenario,
        List.of(
            new CaseDefinition("one", ac, CaseVisibility.PUBLIC, value, value),
            new CaseDefinition("two", ac, CaseVisibility.PUBLIC, value, value),
            new CaseDefinition("hidden-row", ac, CaseVisibility.HIDDEN, value, value)));
  }
}
