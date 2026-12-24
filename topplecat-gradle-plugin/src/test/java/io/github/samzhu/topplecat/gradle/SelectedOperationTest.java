package io.github.samzhu.topplecat.gradle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.samzhu.topplecat.core.AcceptanceContract;
import io.github.samzhu.topplecat.core.CaseDefinition;
import io.github.samzhu.topplecat.core.CaseVisibility;
import io.github.samzhu.topplecat.core.OperationCheckOperator;
import io.github.samzhu.topplecat.core.OperationCheckTemplate;
import io.github.samzhu.topplecat.core.OperationInputBinding;
import io.github.samzhu.topplecat.core.OperationInputLocation;
import io.github.samzhu.topplecat.core.OperationTemplate;
import io.github.samzhu.topplecat.core.ScenarioStage;
import io.github.samzhu.topplecat.core.ScenarioTemplate;
import io.github.samzhu.topplecat.core.SourceRef;
import io.github.samzhu.topplecat.core.StepPhase;
import io.github.samzhu.topplecat.core.StepTemplate;
import io.github.samzhu.topplecat.report.OperationNote.Expected;
import io.github.samzhu.topplecat.report.OperationNote.Input;
import io.github.samzhu.topplecat.report.OperationNote.Observed;
import io.github.samzhu.topplecat.report.OperationNote.Site;
import io.github.samzhu.topplecat.report.OperationNote.Slot;
import io.github.samzhu.topplecat.report.OperationNote.Summary;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class SelectedOperationTest {
  private static final JsonMapper JSON = JsonMapper.builder().build();

  @Test
  void selectsPublicAddressableSlotsAndResolvesCrossStepOperandsBySourceOperation()
      throws Exception {
    var profile =
        operation(
            "profile",
            List.of("profileResult"),
            List.of(
                new OperationInputBinding(
                    "username", OperationInputLocation.QUERY, 0, "/inputs/username")));
    var account = operation("account", List.of("accountResult"), List.of());
    var compare =
        new OperationCheckTemplate(
            "account",
            "/email",
            OperationCheckOperator.EQUAL,
            "profile",
            "/user/email",
            "",
            "",
            "",
            0,
            false);
    var first =
        contract(
            "AC-ONE",
            List.of(
                step("fixture.Stage#profile()V", List.of(profile), List.of()),
                step("fixture.Stage#account()V", List.of(account), List.of(compare))),
            List.of(
                caseRow(
                    "public-row",
                    "AC-ONE",
                    CaseVisibility.PUBLIC,
                    "{\"profileResult\":{\"user\":{\"email\":\"a@b.invalid\",\"a.b\":{\"~key/x\":1}},\"items\":[2,null]},\"accountResult\":{\"email\":\"a@b.invalid\"}}"),
                caseRow(
                    "hidden-row",
                    "AC-ONE",
                    CaseVisibility.HIDDEN,
                    "{\"profileResult\":{\"reviewerOnly\":true},\"accountResult\":{}}")));
    var duplicateId =
        contract(
            "AC-TWO",
            List.of(
                step(
                    "fixture.OtherStage#create()V",
                    List.of(operation("create", List.of("result"), List.of())),
                    List.of())),
            List.of(
                caseRow("other-row", "AC-TWO", CaseVisibility.PUBLIC, "{\"result\":{\"id\":2}}")));

    List<SelectedOperation> selected = SelectedOperation.from(List.of(first, duplicateId));

    assertEquals(3, selected.size());
    var selectedProfile = selected.get(0);
    var selectedAccount = selected.get(1);
    var selectedCreate = selected.get(2);
    assertEquals(
        new Site("AC-ONE", 0, "fixture.Stage#profile()V", "profile"), selectedProfile.site());
    assertEquals(
        new Site("AC-ONE", 1, "fixture.Stage#account()V", "account"), selectedAccount.site());
    assertEquals(
        new Site("AC-TWO", 0, "fixture.OtherStage#create()V", "create"), selectedCreate.site());
    assertTrue(selectedProfile.slots().contains(new Summary()));
    assertTrue(selectedProfile.slots().contains(new Input(profile.inputs().getFirst())));
    assertTrue(selectedProfile.slots().contains(new Expected("profileResult", "")));
    assertTrue(
        selectedProfile.slots().contains(new Expected("profileResult", "/user/a.b/~0key~1x")));
    assertTrue(selectedProfile.slots().contains(new Expected("profileResult", "/items/1")));
    assertTrue(selectedProfile.slots().contains(new Observed("/user/email")));
    assertTrue(selectedAccount.slots().contains(new Expected("accountResult", "/email")));
    assertTrue(selectedAccount.slots().contains(new Observed("/email")));
    assertTrue(selectedCreate.slots().contains(new Expected("result", "/id")));
    assertTrue(
        selectedProfile.slots().stream()
            .noneMatch(slot -> slot.equals(new Expected("profileResult", "/reviewerOnly"))));
    assertThrows(UnsupportedOperationException.class, () -> selectedProfile.slots().clear());
  }

  @Test
  void emptyInputProducesNoSelections() {
    assertEquals(List.of(), SelectedOperation.from(List.of()));
  }

  @Test
  void resolvesRootOperandsWithinTheirAcceptanceConditionAndRepeatedStepPositions()
      throws Exception {
    var first = operation("create", List.of("result"), List.of());
    var second = operation("readback", List.of("readback"), List.of());
    var rootComparison =
        new OperationCheckTemplate(
            "readback", "", OperationCheckOperator.EQUAL, "create", "", "", "", "", 0, false);
    var repeated =
        contract(
            "AC-ONE",
            List.of(
                step("fixture.Stage#call()V", List.of(first), List.of()),
                step("fixture.Stage#call()V", List.of(second), List.of(rootComparison))),
            List.of(
                caseRow(
                    "public",
                    "AC-ONE",
                    CaseVisibility.PUBLIC,
                    "{\"result\":null,\"readback\":{\"a.b\":1}}")));
    var otherAc =
        contract(
            "AC-TWO",
            List.of(step("fixture.Other#call()V", List.of(first), List.of())),
            List.of(caseRow("other", "AC-TWO", CaseVisibility.PUBLIC, "{\"result\":{\"id\":2}}")));

    List<SelectedOperation> selected = SelectedOperation.from(List.of(repeated, otherAc));

    assertEquals(3, selected.size());
    assertEquals(new Site("AC-ONE", 0, "fixture.Stage#call()V", "create"), selected.get(0).site());
    assertEquals(
        new Site("AC-ONE", 1, "fixture.Stage#call()V", "readback"), selected.get(1).site());
    assertEquals(new Site("AC-TWO", 0, "fixture.Other#call()V", "create"), selected.get(2).site());
    assertTrue(selected.get(0).slots().contains(new Expected("result", "")));
    assertTrue(selected.get(0).slots().contains(new Observed("")));
    assertTrue(selected.get(1).slots().contains(new Observed("")));
    assertTrue(selected.get(1).slots().contains(new Expected("readback", "/a.b")));
    assertTrue(selected.get(2).slots().contains(new Expected("result", "/id")));
    assertFalse(selected.get(2).slots().contains(new Observed("")));
  }

  @Test
  void keepsOperationsWhenTheOnlyCaseIsHiddenAndBoundsOptionalExpectedPaths() throws Exception {
    var hiddenOperation =
        operation(
            "create",
            List.of("result"),
            List.of(
                new OperationInputBinding("name", OperationInputLocation.BODY, 0, "/inputs/name")));
    var hiddenOnly =
        contract(
            "AC-HIDDEN",
            List.of(step("fixture.Stage#create()V", List.of(hiddenOperation), List.of())),
            List.of(
                caseRow(
                    "hidden",
                    "AC-HIDDEN",
                    CaseVisibility.HIDDEN,
                    "{\"result\":{\"reviewerOnly\":true}}")));
    SelectedOperation hiddenSelection = SelectedOperation.from(List.of(hiddenOnly)).getFirst();
    assertTrue(hiddenSelection.slots().contains(new Summary()));
    assertTrue(
        hiddenSelection
            .slots()
            .contains(
                new Input(
                    hiddenOnly
                        .scenario()
                        .steps()
                        .getFirst()
                        .operations()
                        .getFirst()
                        .inputs()
                        .getFirst())));
    assertFalse(hiddenSelection.slots().stream().anyMatch(Expected.class::isInstance));

    var large = JSON.createObjectNode();
    for (int index = 0; index < 5000; index++) large.put("field" + index, index);
    var largeExpected = JSON.createObjectNode().set("result", large);
    var bounded =
        contract(
            "AC-LARGE",
            List.of(
                step(
                    "fixture.Stage#create()V",
                    List.of(operation("create", List.of("result"), List.of())),
                    List.of())),
            List.of(caseRow("large", "AC-LARGE", CaseVisibility.PUBLIC, largeExpected)));
    Set<Slot> slots = SelectedOperation.from(List.of(bounded)).getFirst().slots();
    assertTrue(slots.stream().filter(Expected.class::isInstance).count() <= 4096);
    assertFalse(slots.contains(new Expected("result", "/field4999")));
    assertTrue(bounded.cases().getFirst().expected().get("result").has("field4999"));

    tools.jackson.databind.JsonNode deepValue = JSON.createObjectNode().put("leaf", true);
    for (int index = 0; index < 80; index++) {
      deepValue = JSON.createObjectNode().set("n", deepValue);
    }
    var deep =
        contract(
            "AC-DEEP",
            List.of(
                step(
                    "fixture.Stage#create()V",
                    List.of(operation("create", List.of("result"), List.of())),
                    List.of())),
            List.of(
                caseRow(
                    "deep",
                    "AC-DEEP",
                    CaseVisibility.PUBLIC,
                    JSON.createObjectNode().set("result", deepValue))));
    Set<Slot> deepSlots = SelectedOperation.from(List.of(deep)).getFirst().slots();
    assertFalse(deepSlots.contains(new Expected("result", "/" + "n/".repeat(80) + "leaf")));
  }

  private static OperationTemplate operation(
      String id, List<String> expected, List<OperationInputBinding> inputs) {
    return new OperationTemplate(
        id, "Workspace service", "POST", "/graphql", "", "application/json", expected, inputs);
  }

  private static StepTemplate step(
      String stepId, List<OperationTemplate> operations, List<OperationCheckTemplate> checks) {
    return new StepTemplate(
        stepId,
        StepPhase.WHEN,
        List.of(),
        List.of(),
        new SourceRef("AcceptanceTest.java", 10, 1),
        "fixture.Stage",
        operations,
        checks);
  }

  private static AcceptanceContract contract(
      String acId, List<StepTemplate> steps, List<CaseDefinition> cases) {
    return new AcceptanceContract(
        acId,
        acId + " title",
        new ScenarioTemplate(
            acId + "-scenario",
            "accepts()V",
            new SourceRef("AcceptanceTest.java", 1, 1),
            steps,
            1,
            List.of(new ScenarioStage(2, "fixture.Stage"))),
        cases);
  }

  private static CaseDefinition caseRow(
      String id, String acId, CaseVisibility visibility, String expected) throws Exception {
    return caseRow(id, acId, visibility, JSON.readTree(expected));
  }

  private static CaseDefinition caseRow(
      String id, String acId, CaseVisibility visibility, tools.jackson.databind.JsonNode expected)
      throws Exception {
    return new CaseDefinition(id, acId, visibility, JSON.readTree("{}"), expected);
  }
}
