package io.github.samzhu.topplecat.report;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.samzhu.topplecat.core.CaseVisibility;
import io.github.samzhu.topplecat.core.NarrativeStep;
import io.github.samzhu.topplecat.core.NarrativeStepStatus;
import io.github.samzhu.topplecat.core.OperationCheckOperator;
import io.github.samzhu.topplecat.core.OperationCheckTemplate;
import io.github.samzhu.topplecat.core.OperationInputBinding;
import io.github.samzhu.topplecat.core.OperationInputLocation;
import io.github.samzhu.topplecat.core.OperationTemplate;
import io.github.samzhu.topplecat.core.SourceRef;
import io.github.samzhu.topplecat.core.StepPhase;
import io.github.samzhu.topplecat.core.StepTemplate;
import io.github.samzhu.topplecat.core.StepToken;
import io.github.samzhu.topplecat.core.StepTokenKind;
import io.github.samzhu.topplecat.core.ToppleCaseData;
import java.lang.reflect.Modifier;
import java.lang.reflect.RecordComponent;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

class OperationNoteProjectionTest {
  private static final JsonMapper JSON = JsonMapper.builder().build();
  private static final String AC = "AC-WORKSPACE";
  private static final String CREATE_STEP = "sample.WorkspaceStage#create()V";
  private static final String CHECK_STEP = "sample.WorkspaceStage#check()V";

  @Test
  void projectsOnlyMatchingPublicCaseLocationsAndKeepsVerdictIndependent() throws Exception {
    var create =
        new OperationTemplate(
            "create",
            "Workspace",
            "POST",
            "/graphql",
            "",
            "application/json",
            List.of("create"),
            List.of(
                new OperationInputBinding(
                    "variables.title", OperationInputLocation.BODY, 0, "/inputs/title")));
    var duplicate =
        new OperationTemplate(
            "duplicate",
            "Workspace",
            "POST",
            "/graphql",
            "",
            "application/json",
            List.of("duplicate"),
            List.of());
    var crossCheck =
        new OperationCheckTemplate(
            "duplicate",
            "/data/created/role",
            OperationCheckOperator.EQUAL,
            "create",
            "/data/created/role",
            "",
            "",
            "",
            0,
            false);
    var scenarios =
        Map.of(
            AC,
            List.of(
                step(CREATE_STEP, create, List.of()),
                step(CHECK_STEP, duplicate, List.of(crossCheck))));
    var rows =
        List.of(
            row(
                AC,
                CaseVisibility.PUBLIC,
                "unique-name",
                "Garden",
                "{\"create\":{\"data\":{\"created\":{\"identifier\":\"w-2\",\"role\":\"MANAGER\"}}}}"),
            row(
                AC,
                CaseVisibility.PUBLIC,
                "duplicate-name",
                "Private",
                "{\"duplicate\":{\"data\":{\"created\":null}}}"),
            row(
                AC,
                CaseVisibility.HIDDEN,
                "reviewer-row",
                "Private",
                "{\"create\":{\"data\":{\"created\":{\"identifier\":\"hidden\"}}}}"),
            row(
                "AC-OTHER",
                CaseVisibility.PUBLIC,
                "other-ac",
                "Other",
                "{\"create\":{\"data\":{\"created\":{\"identifier\":\"other\"}}}}"));
    var notes =
        List.of(
            note(AC, 0, CREATE_STEP, "create", new OperationNote.Summary(), "Creates a workspace"),
            note(
                AC,
                0,
                CREATE_STEP,
                "create",
                new OperationNote.Input(create.inputs().getFirst()),
                "Workspace name"),
            note(
                AC,
                0,
                CREATE_STEP,
                "create",
                new OperationNote.Expected("create", "/data/created/identifier"),
                "Workspace identifier"),
            note(
                AC,
                0,
                CREATE_STEP,
                "create",
                new OperationNote.Expected("create", "/data/created"),
                "Created object"),
            note(
                AC,
                0,
                CREATE_STEP,
                "create",
                new OperationNote.Observed("/data/created/role"),
                "Current user's role"),
            note(
                AC,
                0,
                CREATE_STEP,
                "create",
                new OperationNote.Input(
                    new OperationInputBinding(
                        "variables.title", OperationInputLocation.HEADER, 1, "/inputs/title")),
                "Wrong input binding"),
            note(
                AC,
                1,
                CHECK_STEP,
                "duplicate",
                new OperationNote.Expected("duplicate", "/data/created"),
                "Duplicate result"),
            note(
                AC,
                1,
                CHECK_STEP,
                "duplicate",
                new OperationNote.Expected("duplicate", "/data/created/identifier"),
                "Must not appear after null"),
            note(
                "AC-OTHER", 0, CREATE_STEP, "create", new OperationNote.Summary(), "Other AC text"),
            note(
                AC,
                0,
                CREATE_STEP,
                "unrelated",
                new OperationNote.Summary(),
                "Unmatched operation"),
            note(AC, 0, CREATE_STEP, "create", new OperationNote.Summary(), "Conflicting summary"));
    var review =
        ReportViews.review(
            Map.of(),
            rows,
            Map.of(),
            scenarios,
            Instant.EPOCH,
            null,
            new ApiDescriptionProjection(notes, Map.of()));
    var reviewCases =
        review.acceptanceConditions().stream()
            .filter(ac -> ac.acId().equals(AC))
            .findFirst()
            .orElseThrow()
            .cases();

    assertEquals(
        List.of("INPUT", "EXPECTED", "EXPECTED", "OBSERVED"),
        reviewCases.getFirst().operationNotes().stream().map(n -> n.kind().name()).toList());
    assertTrue(
        reviewCases.getFirst().operationNotes().stream()
            .noneMatch(n -> n.text().equals("Must not appear after null")));
    assertTrue(
        reviewCases.getFirst().operationNotes().stream()
            .noneMatch(n -> n.text().equals("Duplicate result")));
    assertTrue(
        reviewCases.get(1).operationNotes().stream()
            .anyMatch(n -> n.text().equals("Duplicate result")));
    assertTrue(
        reviewCases.getFirst().operationNotes().stream()
            .anyMatch(n -> n.text().equals("Created object")));
    assertTrue(
        reviewCases.getFirst().operationNotes().stream()
            .noneMatch(n -> n.text().equals("Creates a workspace")));
    assertTrue(reviewCases.get(2).operationNotes().isEmpty());
    String reviewJson =
        ReportJson.writeJavaClassReview(
            new JavaClassReview(
                "sample.WorkspaceTest", "Workspace", "", review, Map.of(), Map.of()));
    assertEquals(
        review.acceptanceConditions().getFirst().cases(),
        ReportJson.readJavaClassReview(reviewJson)
            .view()
            .acceptanceConditions()
            .getFirst()
            .cases());
    assertFalse(reviewJson.contains("Other AC text"));
    assertFalse(reviewJson.contains("Wrong input binding"));
    var projectedIdentifier =
        reviewCases.getFirst().operationNotes().stream()
            .filter(note -> note.label().equals("/data/created/identifier"))
            .findFirst()
            .orElseThrow();
    assertEquals("create", projectedIdentifier.expectedKey());
    assertEquals(OperationNote.Origin.GRAPHQL, projectedIdentifier.origin());
    var projectedFields = JSON.valueToTree(projectedIdentifier);
    assertEquals(
        Set.of(
            "stepIndex", "stepId", "operationId", "kind", "label", "expectedKey", "origin", "text"),
        projectedFields.properties().stream()
            .map(Map.Entry::getKey)
            .collect(java.util.stream.Collectors.toSet()));
    assertTrue(ReviewCase.OperationNoteProjection.class.isRecord());
    assertFalse(Modifier.isPublic(ReviewCase.OperationNoteProjection.class.getModifiers()));
    assertEquals(
        List.of(
            "stepIndex",
            "stepId",
            "operationId",
            "kind",
            "label",
            "expectedKey",
            "origin",
            "text",
            "interfaceMethod"),
        Arrays.stream(ReviewCase.OperationNoteProjection.class.getRecordComponents())
            .map(RecordComponent::getName)
            .toList());
    assertEquals(0, ReviewCase.OperationNoteProjection.class.getConstructors().length);

    var verification =
        ReportViews.verificationFromTemplates(
            Map.of(),
            rows,
            Map.of(
                "unique-name",
                new ReportViews.CaseExecution(
                    CaseResultStatus.FAIL,
                    "role mismatch",
                    List.of(
                        new NarrativeStep(
                            CHECK_STEP,
                            "Then the workspace role is checked",
                            NarrativeStepStatus.FAIL,
                            1,
                            List.of(),
                            List.of(),
                            "role-mismatch",
                            List.of(),
                            List.of())),
                    true,
                    Map.of())),
            scenarios,
            true,
            List.of(),
            Instant.EPOCH,
            null,
            Map.of(),
            new ApiDescriptionProjection(notes, Map.of()));
    var failed =
        verification.acceptanceConditions().stream()
            .filter(ac -> ac.acId().equals(AC))
            .findFirst()
            .orElseThrow()
            .cases()
            .getFirst();
    assertEquals(CaseResultStatus.FAIL, failed.status());
    assertEquals(reviewCases.getFirst().operationNotes(), failed.operationNotes());
    var duplicateProjection =
        verification.acceptanceConditions().stream()
            .filter(ac -> ac.acId().equals(AC))
            .findFirst()
            .orElseThrow()
            .cases()
            .get(1)
            .operationNotes()
            .stream()
            .filter(note -> note.kind() == ReviewCase.OperationNoteProjection.Kind.EXPECTED)
            .findFirst()
            .orElseThrow();
    assertEquals("/data/created", duplicateProjection.label());
    assertEquals("duplicate", duplicateProjection.expectedKey());
    assertEquals(OperationNote.Origin.GRAPHQL, duplicateProjection.origin());
    String verificationJson = ReportJson.writeVerification(verification);
    assertTrue(verificationJson.contains("Workspace identifier"));
    assertEquals(verification, ReportJson.readVerification(verificationJson));
    assertThrows(
        JacksonException.class,
        () ->
            ReportJson.readVerification(
                verificationJson.replace("Workspace identifier", "<img src=x onerror=alert(1)>")));
  }

  @Test
  void refusesUnsafeTextAndWrongRoleBindings() {
    var site = new OperationNote.Site(AC, 0, CREATE_STEP, "create");
    assertTrue(
        OperationNote.create(
                site,
                new OperationNote.Summary(),
                OperationNote.Origin.OPENAPI,
                "<img src=x onerror=alert(1)>")
            .isEmpty());
    assertTrue(
        OperationNote.create(
                site,
                new OperationNote.Input(
                    new OperationInputBinding(
                        "variables.other", OperationInputLocation.BODY, 0, "/inputs/title")),
                OperationNote.Origin.GRAPHQL,
                "Wrong binding")
            .isPresent());
  }

  @Test
  void keepsDottedAndEscapedSlashExpectedPathsDistinct() throws Exception {
    var operation =
        new OperationTemplate(
            "create",
            "Workspace",
            "POST",
            "/graphql",
            "",
            "application/json",
            List.of("result"),
            List.of());
    var row =
        new ToppleCaseData(
            "paths",
            AC,
            CaseVisibility.PUBLIC,
            JSON.readTree("{}"),
            JSON.readTree("{\"result\":{\"a.b\":1,\"a\":{\"b\":3},\"a/b\":2}}"),
            Path.of("cases/workspace.yml"));
    var notes =
        List.of(
            note(
                AC,
                0,
                CREATE_STEP,
                "create",
                new OperationNote.Expected("result", "/a.b"),
                "Dotted key"),
            note(
                AC,
                0,
                CREATE_STEP,
                "create",
                new OperationNote.Expected("result", "/a/b"),
                "Nested key"),
            note(
                AC,
                0,
                CREATE_STEP,
                "create",
                new OperationNote.Expected("result", "/a~1b"),
                "Slash key"));

    var view =
        ReportViews.review(
            Map.of(),
            List.of(row),
            Map.of(),
            Map.of(AC, List.of(step(CREATE_STEP, operation, List.of()))),
            Instant.EPOCH,
            null,
            new ApiDescriptionProjection(notes, Map.of()));
    var projected = view.acceptanceConditions().getFirst().cases().getFirst().operationNotes();

    assertEquals(
        List.of("/a.b", "/a/b", "/a~1b"),
        projected.stream().map(ReviewCase.OperationNoteProjection::label).toList());
    assertEquals(
        List.of("Dotted key", "Nested key", "Slash key"),
        projected.stream().map(ReviewCase.OperationNoteProjection::text).toList());
  }

  @Test
  void bindsRepeatedStepOccurrences() throws Exception {
    var operation =
        new OperationTemplate(
            "profile", "Application", "GET", "/api/v1/me", "", "", List.of("profile"), List.of());
    var repeated =
        List.of(step(CREATE_STEP, operation, List.of()), step(CREATE_STEP, operation, List.of()));
    var row =
        row(
            AC,
            CaseVisibility.PUBLIC,
            "same-title",
            "Same title",
            "{\"profile\":{\"status\":200}}");
    var notes =
        List.of(
            note(AC, 0, CREATE_STEP, "profile", new OperationNote.Summary(), "Before login"),
            note(AC, 1, CREATE_STEP, "profile", new OperationNote.Summary(), "After login"),
            note(AC, 2, CREATE_STEP, "profile", new OperationNote.Summary(), "Stale occurrence"));

    var view =
        ReportViews.review(
            Map.of(),
            List.of(row),
            Map.of(),
            Map.of(AC, repeated),
            Instant.EPOCH,
            null,
            new ApiDescriptionProjection(notes, Map.of()));
    assertEquals(
        List.of("Before login", "After login"),
        view.acceptanceConditions().getFirst().cases().getFirst().operationNotes().stream()
            .map(ReviewCase.OperationNoteProjection::text)
            .toList());
  }

  private static OperationNote note(
      String acId,
      int stepIndex,
      String stepId,
      String operationId,
      OperationNote.Slot slot,
      String text) {
    return OperationNote.create(
            new OperationNote.Site(acId, stepIndex, stepId, operationId),
            slot,
            OperationNote.Origin.GRAPHQL,
            text)
        .orElseThrow();
  }

  private static StepTemplate step(
      String id, OperationTemplate operation, List<OperationCheckTemplate> checks) {
    return new StepTemplate(
        id,
        StepPhase.THEN,
        List.of(
            new StepToken(StepTokenKind.PHASE, "THEN"),
            new StepToken(StepTokenKind.LITERAL, "the workspace result is checked")),
        List.of(),
        new SourceRef("WorkspaceTest.java", 12, 5),
        "sample.WorkspaceStage",
        List.of(operation),
        checks);
  }

  private static ToppleCaseData row(
      String acId, CaseVisibility visibility, String caseId, String title, String expected)
      throws Exception {
    return new ToppleCaseData(
        caseId,
        acId,
        visibility,
        JSON.readTree("{\"title\":\"" + title + "\"}"),
        JSON.readTree(expected),
        Path.of("cases/workspace.yml"));
  }
}
