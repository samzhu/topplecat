package io.github.samzhu.topplecat.report;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.samzhu.topplecat.core.ArgumentBinding;
import io.github.samzhu.topplecat.core.CaseVisibility;
import io.github.samzhu.topplecat.core.EvidenceGate;
import io.github.samzhu.topplecat.core.EvidenceVerdict;
import io.github.samzhu.topplecat.core.ExpectedActualComparison;
import io.github.samzhu.topplecat.core.ExpectedActualDifference;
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
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.json.JsonMapper;

class ReportViewsTest {
  private static final JsonMapper JSON = JsonMapper.builder().build();
  private static final Instant NOW = Instant.parse("2026-08-01T00:00:00Z");

  @Test
  void scenarioProjectionsRequireExplicitEmptyCollections() {
    SourceRef source = new SourceRef("Fixture.java", 1, 1);
    assertThrows(
        NullPointerException.class,
        () ->
            new ScenarioStepProjection(
                StepPhase.GIVEN,
                "Given a request",
                "fixture.Stage#request()V",
                List.of(),
                source,
                null,
                List.of()));
    assertThrows(
        NullPointerException.class,
        () ->
            new ScenarioStepProjection(
                StepPhase.GIVEN,
                "Given a request",
                "fixture.Stage#request()V",
                List.of(),
                source,
                List.of(),
                null));
    assertThrows(
        NullPointerException.class,
        () ->
            new VerificationAcceptanceCondition(
                "AC-ONE",
                "One",
                CaseResultStatus.PASS,
                List.of(),
                null,
                Map.of(),
                List.of(),
                List.of(),
                List.of()));
    assertThrows(
        NullPointerException.class,
        () ->
            new ReviewCase(
                CaseVisibility.PUBLIC, "case-a", JSON.readTree("{}"), JSON.readTree("{}"), null));
  }

  @Test
  void reportViewsRejectTheirPreviousSchemaVersions() {
    assertThrows(
        IllegalArgumentException.class,
        () -> new ReviewView("topplecat.review-view.v9", NOW, List.of(), null, List.of()));
    assertThrows(
        IllegalArgumentException.class,
        () ->
            new VerificationView(
                "topplecat.verification-view.v10",
                NOW,
                CaseResultStatus.PASS,
                true,
                List.of(),
                List.of(),
                null,
                null,
                null,
                null));
  }

  @Test
  void projectsConfirmedPitCoverageFailureAsItsOwnTypedMutationReason() {
    ToppleCaseData row =
        new ToppleCaseData(
            "workspace-created",
            "AC-WORKSPACE",
            CaseVisibility.PUBLIC,
            JSON.readTree("{}"),
            JSON.readTree("{\"created\":true}"),
            Path.of("cases.json"));
    VerificationView view =
        ReportViews.verification(
            Map.of(),
            List.of(row),
            Map.of(
                "workspace-created",
                new ReportViews.CaseExecution(
                    CaseResultStatus.PASS, null, List.of(), true, Map.of())),
            true,
            List.of(
                new EvidenceGate("CONTRACT_INTEGRITY", EvidenceVerdict.PASS, null),
                new EvidenceGate("JUNIT", EvidenceVerdict.PASS, null),
                new EvidenceGate("REVIEWER_JUNIT", EvidenceVerdict.PASS, null),
                new EvidenceGate("EXPECTED_CONSUMPTION", EvidenceVerdict.PASS, null),
                new EvidenceGate("PROPERTY", EvidenceVerdict.NOT_APPLICABLE, null),
                new EvidenceGate("MUTATION", EvidenceVerdict.INCOMPLETE, "PIT coverage failed.")),
            NOW);
    view =
        ReportViews.withMutationAttribution(
            view,
            null,
            new VerificationMutationObservation(
                VerificationMutationObservation.Kind.ORIGINAL_PROGRAM_COVERAGE_FAILED, 1));

    VerificationSafeguard mutation =
        view.acceptanceConditions().getFirst().safeguards().stream()
            .filter(item -> item.name().equals("MUTATION_TESTING"))
            .findFirst()
            .orElseThrow();
    assertEquals(VerificationSafeguardReason.MUTATION_ORIGINAL_PROGRAM_FAILED, mutation.reason());
    assertEquals(EvidenceVerdict.INCOMPLETE, mutation.verdict());
    assertEquals("", mutation.explanation());
    VerificationView decoded = ReportJson.readVerification(ReportJson.writeVerification(view));
    VerificationSafeguard decodedMutation =
        decoded.acceptanceConditions().getFirst().safeguards().stream()
            .filter(item -> item.name().equals("MUTATION_TESTING"))
            .findFirst()
            .orElseThrow();
    assertEquals(
        VerificationSafeguardReason.MUTATION_ORIGINAL_PROGRAM_FAILED, decodedMutation.reason());
    assertEquals(
        VerificationMutationObservation.Kind.ORIGINAL_PROGRAM_COVERAGE_FAILED,
        decoded.mutationObservation().kind());
  }

  @Test
  void missingPublicNarrativeMakesOnlyItsAcceptanceConditionIncomplete() {
    ToppleCaseData paired = publicRow("coupon-paired", "AC-COUPON");
    ToppleCaseData missing = publicRow("coupon-missing-narrative", "AC-COUPON");
    ToppleCaseData unrelated = publicRow("coupon-unrelated", "AC-OTHER");
    ToppleCaseData hidden =
        new ToppleCaseData(
            "coupon-hidden",
            "AC-HIDDEN",
            CaseVisibility.HIDDEN,
            JSON.readTree("{}"),
            JSON.readTree("{\"result\":true}"),
            Path.of("hidden.json"));
    VerificationView view =
        ReportViews.withMutationAttribution(
            ReportViews.verification(
                Map.of(),
                List.of(paired, missing, unrelated, hidden),
                Map.of(
                    paired.caseId(), passingExecution(true),
                    missing.caseId(), passingExecution(false),
                    unrelated.caseId(), passingExecution(true),
                    hidden.caseId(), passingExecution(false)),
                true,
                List.of(
                    new EvidenceGate("CONTRACT_INTEGRITY", EvidenceVerdict.PASS, null),
                    new EvidenceGate("JUNIT", EvidenceVerdict.PASS, null),
                    new EvidenceGate("REVIEWER_JUNIT", EvidenceVerdict.PASS, null),
                    new EvidenceGate("EXPECTED_CONSUMPTION", EvidenceVerdict.PASS, null),
                    new EvidenceGate("PROPERTY", EvidenceVerdict.NOT_APPLICABLE, null),
                    new EvidenceGate("MUTATION", EvidenceVerdict.DISABLED, null)),
                NOW),
            null);

    VerificationAcceptanceCondition affected = condition(view, "AC-COUPON");
    VerificationSafeguard publicAcceptance = safeguard(affected, "PUBLIC_ACCEPTANCE");
    assertEquals(CaseResultStatus.NOT_REPORTED, affected.status());
    assertEquals(
        List.of(CaseResultStatus.PASS, CaseResultStatus.PASS),
        affected.cases().stream().map(VerificationCase::status).toList());
    assertEquals(
        List.of(true, false),
        affected.cases().stream().map(VerificationCase::narrativeRecorded).toList());
    assertEquals(EvidenceVerdict.INCOMPLETE, publicAcceptance.verdict());
    assertEquals(VerificationSafeguardReason.NARRATIVE_RECORD_MISSING, publicAcceptance.reason());
    assertTrue(publicAcceptance.explanation().contains("operation steps are missing"));
    assertEquals(CaseResultStatus.PASS, condition(view, "AC-OTHER").status());
    VerificationAcceptanceCondition hiddenAc = condition(view, "AC-HIDDEN");
    assertEquals(CaseResultStatus.PASS, hiddenAc.status());
    assertEquals(EvidenceVerdict.PASS, safeguard(hiddenAc, "HIDDEN_TESTS").verdict());
    VerificationView roundTrip = ReportJson.readVerification(ReportJson.writeVerification(view));
    assertEquals(
        List.of(true, false),
        condition(roundTrip, "AC-COUPON").cases().stream()
            .map(VerificationCase::narrativeRecorded)
            .toList());
  }

  private static ToppleCaseData publicRow(String caseId, String acId) {
    return new ToppleCaseData(
        caseId,
        acId,
        CaseVisibility.PUBLIC,
        JSON.readTree("{}"),
        JSON.readTree("{\"result\":true}"),
        Path.of("cases.json"));
  }

  private static ReportViews.CaseExecution passingExecution(boolean narrativeRecorded) {
    return new ReportViews.CaseExecution(
        CaseResultStatus.PASS, null, List.of(), narrativeRecorded, Map.of("result", "ASSERTED"));
  }

  private static VerificationAcceptanceCondition condition(VerificationView view, String acId) {
    return view.acceptanceConditions().stream()
        .filter(ac -> ac.acId().equals(acId))
        .findFirst()
        .orElseThrow();
  }

  private static VerificationSafeguard safeguard(
      VerificationAcceptanceCondition condition, String name) {
    return condition.safeguards().stream()
        .filter(item -> item.name().equals(name))
        .findFirst()
        .orElseThrow();
  }

  @TempDir Path tempDir;

  @Test
  void javaReviewRoundTripsReviewerCasesAndDocumentationWithoutAVerdict() {
    ToppleCaseData hidden =
        new ToppleCaseData(
            "reviewer-boundary",
            "AC-CHECKOUT",
            CaseVisibility.HIDDEN,
            JSON.readTree("{\"amount\":800}"),
            JSON.readTree("{\"accepted\":false}"),
            Path.of("hidden.yaml"));
    ReviewView view =
        ReportViews.review(
            Map.of("AC-CHECKOUT", "Reject a disallowed checkout"),
            List.of(hidden),
            Map.of("AC-CHECKOUT", new ReviewMethod(List.of("Given a cart"), "void checkout() {}")),
            Map.of(),
            NOW,
            null);

    JavaClassReview review =
        new JavaClassReview(
            "sample.CheckoutTest",
            "Checkout",
            "Checkout policies",
            view,
            Map.of("AC-CHECKOUT", "Reference context"),
            Map.of("AC-CHECKOUT", Map.of("sample.Stage#verify()V", "void verify() {}")));
    String json = ReportJson.writeJavaClassReview(review);

    assertEquals(review, ReportJson.readJavaClassReview(json));
    assertTrue(json.contains("reviewer-boundary"));
    assertTrue(json.contains("Reference context"));
    assertTrue(json.contains("sample.Stage#verify()V"));
    assertFalse(json.contains("\"verdict\""));
  }

  @Test
  void keepsAuthoredOrderInReviewAndVerificationWhenLaterCaseFails() {
    ToppleCaseData bob =
        new ToppleCaseData(
            "oidc-browser-login-bob",
            "AC-OIDC-002",
            CaseVisibility.PUBLIC,
            JSON.readTree("{\"username\":\"bob\"}"),
            JSON.readTree("{\"status\":200}"),
            Path.of("cases/oidc.yaml"));
    ToppleCaseData alice =
        new ToppleCaseData(
            "oidc-browser-login",
            "AC-OIDC-002",
            CaseVisibility.PUBLIC,
            JSON.readTree("{\"username\":\"alice\"}"),
            JSON.readTree("{\"status\":200}"),
            Path.of("cases/oidc.yaml"));
    List<ToppleCaseData> rows = List.of(bob, alice);

    ReviewView review = ReportViews.review(Map.of(), rows, Map.of(), Map.of(), NOW, null);
    VerificationView verification =
        ReportViews.verification(
            Map.of(),
            rows,
            Map.of(
                bob.caseId(),
                new ReportViews.CaseExecution(
                    CaseResultStatus.PASS, null, List.of(), true, Map.of()),
                alice.caseId(),
                new ReportViews.CaseExecution(
                    CaseResultStatus.FAIL,
                    "expected status did not match",
                    List.of(),
                    true,
                    Map.of())),
            NOW);

    assertEquals(
        List.of("oidc-browser-login-bob", "oidc-browser-login"),
        review.acceptanceConditions().getFirst().cases().stream().map(ReviewCase::caseId).toList());
    assertEquals(
        List.of("oidc-browser-login-bob", "oidc-browser-login"),
        verification.acceptanceConditions().getFirst().cases().stream()
            .map(VerificationCase::caseId)
            .toList());
    assertEquals(CaseResultStatus.FAIL, verification.verdict());
    assertEquals(CaseResultStatus.FAIL, verification.acceptanceConditions().getFirst().status());
  }

  @Test
  void operationNoteOverloadsProjectOnlyTheDeclaredLocationWithoutChangingVerdict()
      throws Exception {
    String acId = "AC-OPERATION-NOTE";
    String stepId = "sample.WorkspaceStage#create()V";
    var operation =
        new OperationTemplate(
            "create",
            "Workspace",
            "POST",
            "/graphql",
            "",
            "application/json",
            List.of("create"),
            List.of());
    var scenario = Map.of(acId, List.of(step(stepId, 12, operation, List.of(), List.of())));
    var row =
        new ToppleCaseData(
            "workspace-created",
            acId,
            CaseVisibility.PUBLIC,
            JSON.readTree("{}"),
            JSON.readTree("{\"create\":{\"status\":200}}"),
            Path.of("cases/workspace.yml"));
    var note =
        OperationNote.create(
                new OperationNote.Site(acId, 0, stepId, "create"),
                new OperationNote.Summary(),
                OperationNote.Origin.OPENAPI,
                "Creates a workspace")
            .orElseThrow();

    ReviewView review =
        ReportViews.review(
            Map.of(),
            List.of(row),
            Map.of(),
            scenario,
            NOW,
            null,
            new ApiDescriptionProjection(List.of(note), Map.of()));
    VerificationView verification =
        ReportViews.verificationFromTemplates(
            Map.of(),
            List.of(row),
            Map.of(
                row.caseId(),
                new ReportViews.CaseExecution(
                    CaseResultStatus.PASS, null, List.of(), true, Map.of())),
            scenario,
            true,
            List.of(
                new io.github.samzhu.topplecat.core.EvidenceGate(
                    "CONTRACT_INTEGRITY",
                    io.github.samzhu.topplecat.core.EvidenceVerdict.PASS,
                    null)),
            NOW,
            null,
            Map.of(),
            new ApiDescriptionProjection(List.of(note), Map.of()));

    assertEquals(
        "Creates a workspace",
        review
            .acceptanceConditions()
            .getFirst()
            .cases()
            .getFirst()
            .operationNotes()
            .getFirst()
            .text());
    assertEquals(
        "Creates a workspace",
        verification
            .acceptanceConditions()
            .getFirst()
            .cases()
            .getFirst()
            .operationNotes()
            .getFirst()
            .text());
    assertEquals(CaseResultStatus.PASS, verification.verdict());
  }

  @Test
  void verificationPreservesStructuredMismatchBeforeRawFailureAndCountsCurrentRun()
      throws Exception {
    ExpectedActualComparison comparison =
        new ExpectedActualComparison(
            "receipt",
            List.of(
                new ExpectedActualDifference(
                    "expected.receipt.lines[1].total",
                    ExpectedActualDifference.Kind.CHANGED,
                    JSON.readTree("20"),
                    JSON.readTree("21"))));
    NarrativeStep failedStep =
        new NarrativeStep(
            "CheckoutStage#receipt()V",
            "the receipt matches the approved total",
            NarrativeStepStatus.FAIL,
            1,
            List.of(),
            List.of(),
            "case-failure",
            List.of(comparison),
            List.of());
    ToppleCaseData row =
        new ToppleCaseData(
            "checkout-public",
            "AC-CHECKOUT",
            CaseVisibility.PUBLIC,
            JSON.readTree("{\"amount\":21}"),
            JSON.readTree("{\"receipt\":{\"lines\":[{\"total\":10},{\"total\":20}]}}"),
            Path.of("public.json"));
    VerificationView view =
        ReportViews.withRun(
            ReportViews.withMutationAttribution(
                ReportViews.verification(
                    Map.of("AC-CHECKOUT", "Calculate checkout"),
                    List.of(row),
                    Map.of(
                        row.caseId(),
                        new ReportViews.CaseExecution(
                            CaseResultStatus.FAIL,
                            "expected receipt total did not match",
                            List.of(failedStep),
                            true,
                            Map.of("receipt", "ASSERTED"))),
                    NOW),
                null),
            "run-123",
            NOW.minusSeconds(5),
            NOW);

    Path bundle = tempDir.resolve("verification");
    HtmlBundleWriter.verification(bundle, view);
    String json = java.nio.file.Files.readString(bundle.resolve("data.json"));

    assertEquals(CaseResultStatus.FAIL, view.verdict());
    VerificationSafeguard expectedResult =
        view.acceptanceConditions().getFirst().safeguards().stream()
            .filter(item -> item.name().equals("EXPECTED_RESULT_CHECK"))
            .findFirst()
            .orElseThrow();
    assertEquals(VerificationSafeguardOutcome.COMPARISON_COMPLETED, expectedResult.outcome());
    assertEquals(
        VerificationSafeguardReason.EXPECTED_COMPARISON_COMPLETED, expectedResult.reason());
    assertEquals(1, view.run().failedCaseCount());
    assertEquals("run-123", view.run().runId());
    assertTrue(json.contains("expected.receipt.lines[1].total"));
    assertEquals(view, ReportJson.readVerification(json));
  }

  @Test
  void projectsOrderedOperationChecksAndExactMethodSourcesForEachCallSite() {
    String repeatedMethod = "sample.ProfileStage#profile()V";
    StepTemplate firstCall =
        step(
            repeatedMethod,
            41,
            new OperationTemplate(
                "beforeLogin",
                "Application",
                "GET",
                "/api/v1/me",
                "",
                "",
                List.of("beforeLoginHttp"),
                List.of()),
            List.of(),
            List.of());
    StepTemplate secondCall =
        step(
            repeatedMethod,
            58,
            new OperationTemplate(
                "profile",
                "Application",
                "GET",
                "/api/v1/me",
                "",
                "",
                List.of("profileHttp"),
                List.of()),
            List.of(),
            List.of(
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
                    false)));
    StepTemplate submit =
        step(
            "sample.ProfileStage#submit(Ljava/lang/String;)V",
            49,
            new OperationTemplate(
                "formPostHttp",
                "Identity provider",
                "POST",
                "",
                "loginPage",
                "application/x-www-form-urlencoded",
                List.of("formPostHttp"),
                List.of(
                    new OperationInputBinding(
                        "username", OperationInputLocation.FORM, 0, "/inputs/username"))),
            List.of(new ArgumentBinding(0, "username", "/inputs/username")),
            List.of());
    Map<String, List<StepTemplate>> scenarios =
        Map.of("AC-OIDC-002", List.of(firstCall, submit, secondCall));
    ToppleCaseData row =
        new ToppleCaseData(
            "oidc-browser-login-bob",
            "AC-OIDC-002",
            CaseVisibility.PUBLIC,
            JSON.readTree(
                "{\"username\":\"bob\",\"count\":1,\"precise\":900719925474099312345678901234567890}"),
            JSON.readTree("{\"profileHttp\":{\"status\":200}}"),
            Path.of("cases/oidc.yml"));
    ReviewView review = ReportViews.review(Map.of(), List.of(row), Map.of(), scenarios, NOW, null);
    VerificationView verification =
        ReportViews.verificationFromTemplates(
            Map.of(),
            List.of(row),
            Map.of(),
            scenarios,
            true,
            List.of(),
            NOW,
            null,
            Map.of(
                "AC-OIDC-002",
                Map.of(
                    repeatedMethod,
                    "void profile() { verifyUserId(\"acct-other\"); } Authorization: Bearer"
                        + " verify-source-sentinel",
                    "sample.OtherStage#profile()V",
                    "void wrongSource() {}")));

    List<ScenarioStepProjection> reviewSteps =
        review.acceptanceConditions().getFirst().cases().getFirst().scenario();
    assertEquals(
        List.of(41L, 49L, 58L), reviewSteps.stream().map(step -> step.sourceRef().line()).toList());
    assertEquals(
        List.of("beforeLogin", "formPostHttp", "profile"),
        reviewSteps.stream()
            .flatMap(step -> step.operations().stream())
            .map(OperationTemplate::id)
            .toList());
    assertEquals(
        "/inputs/username",
        reviewSteps.get(1).operations().getFirst().inputs().getFirst().jsonPointer());
    assertEquals("/userId", reviewSteps.get(2).checks().getFirst().field());
    assertEquals("profile", reviewSteps.get(2).checks().getFirst().operation());
    assertEquals(1, reviewSteps.stream().mapToInt(step -> step.checks().size()).sum());

    VerificationAcceptanceCondition verifyAc = verification.acceptanceConditions().getFirst();
    assertEquals(
        List.of(41L, 49L, 58L),
        verifyAc.scenarioSteps().stream().map(step -> step.sourceRef().line()).toList());
    assertEquals(
        List.of("beforeLogin", "formPostHttp", "profile"),
        verifyAc.scenarioSteps().stream()
            .flatMap(step -> step.operations().stream())
            .map(OperationTemplate::id)
            .toList());
    assertEquals("profile", verifyAc.scenarioSteps().get(2).checks().getFirst().operation());
    assertEquals(
        "/inputs/username",
        verifyAc.scenarioSteps().get(1).operations().getFirst().inputs().getFirst().jsonPointer());
    assertEquals(List.of(repeatedMethod), List.copyOf(verifyAc.stepMethodSources().keySet()));
    assertEquals(
        "void profile() { verifyUserId(\"acct-other\"); } Authorization: Bearer"
            + " verify-source-sentinel",
        verifyAc.stepMethodSources().get(repeatedMethod));

    String json = ReportJson.writeVerification(verification);
    VerificationView decoded = ReportJson.readVerification(json);
    assertEquals(
        verification.acceptanceConditions().getFirst().scenarioSteps(),
        decoded.acceptanceConditions().getFirst().scenarioSteps());
    assertTrue(
        decoded.acceptanceConditions().getFirst().stepMethodSources().containsKey(repeatedMethod));
    assertTrue(json.contains("acct-other"));
    assertTrue(json.contains("[REDACTED]"));
    assertFalse(json.contains("wrongSource"));
    assertFalse(json.contains("verify-source-sentinel"));
    assertTrue(json.contains("900719925474099312345678901234567890"));
    assertEquals(
        1,
        decoded
            .acceptanceConditions()
            .getFirst()
            .cases()
            .getFirst()
            .inputs()
            .get("count")
            .intValue());
    assertEquals(
        "900719925474099312345678901234567890",
        decoded
            .acceptanceConditions()
            .getFirst()
            .cases()
            .getFirst()
            .inputs()
            .get("precise")
            .toString());
  }

  private static StepTemplate step(
      String methodIdentity,
      long line,
      OperationTemplate operation,
      List<ArgumentBinding> arguments,
      List<OperationCheckTemplate> checks) {
    return new StepTemplate(
        methodIdentity,
        StepPhase.THEN,
        List.of(
            new StepToken(StepTokenKind.PHASE, "THEN"),
            new StepToken(StepTokenKind.LITERAL, "the profile is checked")),
        arguments,
        new SourceRef(
            "topplecat-report/src/test/java/io/github/samzhu/topplecat/report/ReportViewsTest.java",
            line,
            5),
        "sample.ProfileStage",
        List.of(operation),
        checks);
  }
}
