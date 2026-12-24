package io.github.samzhu.topplecat.report;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.samzhu.topplecat.core.CaseVisibility;
import io.github.samzhu.topplecat.core.EvidenceGate;
import io.github.samzhu.topplecat.core.EvidenceValue;
import io.github.samzhu.topplecat.core.EvidenceVerdict;
import io.github.samzhu.topplecat.core.NarrativeStep;
import io.github.samzhu.topplecat.core.NarrativeStepStatus;
import io.github.samzhu.topplecat.core.OperationCheckOperator;
import io.github.samzhu.topplecat.core.OperationCheckTemplate;
import io.github.samzhu.topplecat.core.OperationDiagnostic;
import io.github.samzhu.topplecat.core.OperationInputBinding;
import io.github.samzhu.topplecat.core.OperationInputLocation;
import io.github.samzhu.topplecat.core.OperationResult;
import io.github.samzhu.topplecat.core.OperationResultKind;
import io.github.samzhu.topplecat.core.OperationResultStatus;
import io.github.samzhu.topplecat.core.OperationTemplate;
import io.github.samzhu.topplecat.core.SourceRef;
import io.github.samzhu.topplecat.core.StepPhase;
import io.github.samzhu.topplecat.core.StepTemplate;
import io.github.samzhu.topplecat.core.StepToken;
import io.github.samzhu.topplecat.core.StepTokenKind;
import io.github.samzhu.topplecat.core.ToppleCaseData;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.htmlunit.BrowserVersion;
import org.htmlunit.WebClient;
import org.htmlunit.html.HtmlElement;
import org.htmlunit.html.HtmlPage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tools.jackson.databind.json.JsonMapper;

class OperationNoteDomTest {
  private static final JsonMapper JSON = JsonMapper.builder().build();
  private static final String AC = "AC-WORKSPACE";
  private static final String CREATE = "sample.WorkspaceStage#create()V";
  private static final String CHECK = "sample.WorkspaceStage#readback()V";
  private static final String JAVA = "void readback() { assertRole(); }";

  @ParameterizedTest
  @CsvSource({
    "Creates one workspace, Creates one workspace",
    "Creates one workspace., Creates one workspace",
    "送出登入表單。, 送出登入表單",
    "送出登入表單, 送出登入表單。"
  })
  void omitsRedundantSummaryAndKeepsTheAuthoredStep(
      String sentence, String description, @TempDir Path root) throws Exception {
    var create =
        new OperationTemplate(
            "create",
            "Workspace API",
            "POST",
            "/graphql",
            "",
            "application/json",
            List.of("create"),
            List.of(
                new OperationInputBinding(
                    "variables.title", OperationInputLocation.BODY, 0, "/inputs/title")));
    var lookup =
        new OperationTemplate(
            "lookup", "Workspace readback", "GET", "/workspaces/w-2", "", "", List.of(), List.of());
    var caseRow =
        new ToppleCaseData(
            "unique-name",
            AC,
            CaseVisibility.PUBLIC,
            JSON.readTree("{\"title\":\"Garden\"}"),
            JSON.readTree("{\"create\":{\"identifier\":\"w-2\"}}"),
            Path.of("cases/workspace.yml"));
    var steps =
        List.of(
            step(CREATE, sentence, create, List.of()),
            step(CHECK, "Reads the workspace", lookup, List.of()));
    var notes =
        List.of(
            note(0, CREATE, "create", new OperationNote.Summary(), "  " + description + "  "),
            note(1, CHECK, "lookup", new OperationNote.Summary(), " Workspace readback "));
    var review =
        ReportViews.review(
            Map.of(AC, "Create and verify a workspace"),
            List.of(caseRow),
            Map.of(),
            Map.of(AC, steps),
            Instant.EPOCH,
            null,
            new ApiDescriptionProjection(notes, Map.of()));
    var differentCase =
        List.of(note(1, CHECK, "lookup", new OperationNote.Summary(), "workspace readback"));
    var reviewWithCaseDifference =
        ReportViews.review(
            Map.of(AC, "Create and verify a workspace"),
            List.of(caseRow),
            Map.of(),
            Map.of(AC, steps),
            Instant.EPOCH,
            null,
            new ApiDescriptionProjection(differentCase, Map.of()));

    Path bundle = root.resolve("review");
    HtmlBundleWriter.reviewClasses(
        bundle,
        List.of(
            new JavaClassReview(
                "sample.WorkspaceTest", "Workspace", "", review, Map.of(), Map.of())),
        ReportLanguage.EN);
    Path caseDifferenceBundle = root.resolve("review-case-difference");
    HtmlBundleWriter.reviewClasses(
        caseDifferenceBundle,
        List.of(
            new JavaClassReview(
                "sample.WorkspaceTest",
                "Workspace",
                "",
                reviewWithCaseDifference,
                Map.of(),
                Map.of())),
        ReportLanguage.EN);

    try (WebClient client = new WebClient(BrowserVersion.CHROME)) {
      client.getOptions().setThrowExceptionOnScriptError(true);
      HtmlPage index = client.getPage(bundle.resolve("index.html").toUri().toURL());
      HtmlPage page = ((HtmlElement) index.querySelector(".review-class-list a")).click();
      assertTrue(page.querySelectorAll(".bdd-operation-summary").isEmpty());
      assertTrue(page.querySelector(".bdd-declaration-qualifier") == null);
      assertEquals(
          List.of("create", "lookup"),
          page.querySelectorAll(".bdd-operation").stream()
              .map(node -> ((HtmlElement) node).getAttribute("data-operation-id"))
              .toList());
      assertEquals(sentence, page.querySelectorAll(".bdd-sentence").get(0).getTextContent());
      assertEquals(
          "Reads the workspace", page.querySelectorAll(".bdd-sentence").get(1).getTextContent());
      assertTrue(
          page.querySelector(".bdd-operation[data-operation-id='create']")
              .getTextContent()
              .contains("Workspace API"));
      assertTrue(
          page.querySelector(".bdd-operation-values li").getTextContent().contains("Garden"));
      assertNotNull(page.querySelector(".bdd-source-details"));

      HtmlPage caseDifferenceIndex =
          client.getPage(caseDifferenceBundle.resolve("index.html").toUri().toURL());
      HtmlPage caseDifferencePage =
          ((HtmlElement) caseDifferenceIndex.querySelector(".review-class-list a")).click();
      var summary =
          caseDifferencePage.querySelector(
              ".bdd-operation[data-operation-id='lookup'] .bdd-operation-summary");
      assertNotNull(summary);
      assertEquals("From GraphQL", summary.querySelector("small").getTextContent());
    }
  }

  @Test
  void identifiesTheUnimplementedInterfaceOnceEvenWhenTheSummaryRepeatsTheStep(@TempDir Path root)
      throws Exception {
    var input = new OperationInputBinding("name", OperationInputLocation.BODY, 0, "/inputs/name");
    var operation =
        new OperationTemplate(
            "create",
            "Workspace",
            "POST",
            "/workspaces",
            "",
            "application/json",
            List.of("created"),
            List.of(input));
    var row =
        new ToppleCaseData(
            "garden",
            AC,
            CaseVisibility.PUBLIC,
            JSON.readTree("{\"name\":\"Garden\"}"),
            JSON.readTree("{\"created\":{\"role\":\"MANAGER\"}}"),
            Path.of("cases/workspace.yml"));
    var site = new OperationNote.Site(AC, 0, CREATE, "create");
    var notes =
        List.of(
            OperationNote.fromOpenApiInterface(
                    site, new OperationNote.Summary(), "Create a workspace", "WorkspaceApi", "add")
                .orElseThrow(),
            OperationNote.fromOpenApiInterface(
                    site, new OperationNote.Input(input), "Workspace name", "WorkspaceApi", "add")
                .orElseThrow(),
            OperationNote.fromOpenApiInterface(
                    site,
                    new OperationNote.Expected("created", "/role"),
                    "Creator role",
                    "WorkspaceApi",
                    "add")
                .orElseThrow());
    var steps = Map.of(AC, List.of(step(CREATE, "Create a workspace", operation, List.of())));
    var descriptions = new ApiDescriptionProjection(notes, Map.of());
    var review =
        ReportViews.review(
            Map.of(AC, "Creation"),
            List.of(row),
            Map.of(),
            steps,
            Instant.EPOCH,
            null,
            descriptions);
    var verification =
        ReportViews.verificationFromTemplates(
            Map.of(AC, "Creation"),
            List.of(row),
            Map.of(),
            steps,
            true,
            List.of(),
            Instant.EPOCH,
            null,
            Map.of(),
            descriptions);
    String result = ReportJson.writeVerification(verification);
    assertFalse(result.contains("WorkspaceApi"));
    assertFalse(result.contains("Creator role"));

    for (ReportLanguage language : List.of(ReportLanguage.EN, ReportLanguage.ZH_TW)) {
      Path bundle = root.resolve(language.name());
      HtmlBundleWriter.reviewClasses(
          bundle,
          List.of(
              new JavaClassReview(
                  "sample.WorkspaceTest", "Workspace", "", review, Map.of(), Map.of())),
          language);
      try (WebClient client = new WebClient(BrowserVersion.CHROME)) {
        HtmlPage index = client.getPage(bundle.resolve("index.html").toUri().toURL());
        HtmlPage page = ((HtmlElement) index.querySelector(".review-class-list a")).click();
        assertTrue(page.querySelectorAll(".bdd-operation-summary").isEmpty());
        assertEquals(1, page.querySelectorAll(".bdd-interface-source").size());
        var source = page.querySelector(".bdd-operation-line .bdd-interface-source");
        assertEquals("WorkspaceApi#add", source.querySelector("code").getTextContent());
        assertTrue(
            source
                .getTextContent()
                .contains(
                    language == ReportLanguage.EN
                        ? "Service identity and route registration are unconfirmed"
                        : "尚未確認服務歸屬與路由註冊"));
        assertTrue(page.asNormalizedText().contains("Workspace name"));
        assertTrue(page.asNormalizedText().contains("Creator role"));
      }
    }
  }

  @Test
  void displaysDeclaredNotesAndRecordedWrongRoleInBothOfflineLanguages(@TempDir Path root)
      throws Exception {
    var operation =
        new OperationTemplate(
            "create",
            "Workspace API",
            "POST",
            "/graphql",
            "",
            "application/json",
            List.of("create", "secondary"),
            List.of(
                new OperationInputBinding(
                    "variables.title", OperationInputLocation.BODY, 0, "/inputs/title")));
    var readback =
        new OperationTemplate(
            "readback",
            "Workspace readback",
            "GET",
            "/workspaces/w-2",
            "",
            "",
            List.of(),
            List.of());
    var check =
        new OperationCheckTemplate(
            "readback",
            "/role",
            OperationCheckOperator.EQUAL,
            "create",
            "/data/created/role",
            "",
            "",
            "",
            0,
            false);
    var templates =
        List.of(step(CREATE, operation, List.of()), step(CHECK, readback, List.of(check)));
    var row =
        new ToppleCaseData(
            "unique-name",
            AC,
            CaseVisibility.PUBLIC,
            JSON.readTree("{\"title\":\"Garden\"}"),
            JSON.readTree(
                "{\"create\":{\"data\":{\"created\":{\"identifier\":\"w-2\",\"role\":\"MANAGER\",\"a/b\":0}},\"a.b\":null,\"a\":{\"b\":{\"~leaf\":false}}},\"secondary\":{\"data\":{\"created\":{\"role\":\"VIEWER\"}}}}"),
            Path.of("cases/workspace.yml"));
    var notes =
        List.of(
            note(0, CREATE, "create", new OperationNote.Summary(), "Creates one workspace"),
            note(
                0,
                CREATE,
                "create",
                new OperationNote.Input(operation.inputs().getFirst()),
                "Workspace name"),
            note(
                0,
                CREATE,
                "create",
                new OperationNote.Expected("create", "/data/created/role"),
                "Current workspace role"),
            note(
                0,
                CREATE,
                "create",
                new OperationNote.Expected("create", "/data/created/a~1b"),
                "Slash field meaning"),
            note(
                0,
                CREATE,
                "create",
                new OperationNote.Observed("/data/created/role"),
                "Role returned by the API"));
    var review =
        ReportViews.review(
            Map.of(AC, "Create and verify a workspace"),
            List.of(row),
            Map.of(),
            Map.of(AC, templates),
            Instant.EPOCH,
            null,
            new ApiDescriptionProjection(notes, Map.of()));
    var reviewWithoutNotes =
        ReportViews.review(
            Map.of(AC, "Create and verify a workspace"),
            List.of(row),
            Map.of(),
            Map.of(AC, templates),
            Instant.EPOCH,
            null,
            ApiDescriptionProjection.empty());
    var reviewWithDuplicateNote =
        ReportViews.review(
            Map.of(AC, "Create and verify a workspace"),
            List.of(row),
            Map.of(),
            Map.of(AC, templates),
            Instant.EPOCH,
            null,
            new ApiDescriptionProjection(
                java.util.stream.Stream.concat(
                        notes.stream(),
                        java.util.stream.Stream.of(
                            note(
                                0,
                                CREATE,
                                "create",
                                new OperationNote.Input(operation.inputs().getFirst()),
                                "Duplicate input meaning")))
                    .toList(),
                Map.of()));
    var checkResult =
        new OperationResult(
            "readback",
            OperationResultKind.CHECK,
            0,
            "",
            OperationResultStatus.FAILED,
            EvidenceValue.present(JSON.readTree("\"VIEWER\"")),
            EvidenceValue.present(JSON.readTree("\"MANAGER\"")),
            OperationDiagnostic.NONE);
    var expectedResult =
        new OperationResult(
            "create",
            OperationResultKind.EXPECTED,
            -1,
            "create",
            OperationResultStatus.FAILED,
            EvidenceValue.present(
                JSON.readTree(
                    "{\"data\":{\"created\":{\"identifier\":\"w-2\",\"role\":\"VIEWER\"}}}")),
            EvidenceValue.present(
                JSON.readTree(
                    "{\"data\":{\"created\":{\"identifier\":\"w-2\",\"role\":\"MANAGER\"}}}")),
            OperationDiagnostic.NONE);
    var createStep =
        new NarrativeStep(
            CREATE,
            "When a workspace is created",
            NarrativeStepStatus.PASS,
            1,
            List.of(),
            List.of(),
            "",
            List.of(),
            List.of());
    var checkStep =
        new NarrativeStep(
            CHECK,
            "Then its role is checked",
            NarrativeStepStatus.FAIL,
            1,
            List.of(),
            List.of(),
            "role-diff",
            List.of(),
            List.of(checkResult, expectedResult));
    var execution =
        new ReportViews.CaseExecution(
            CaseResultStatus.FAIL,
            "The roles differ.",
            List.of(createStep, checkStep),
            true,
            Map.of());
    var ambiguousExecution =
        new ReportViews.CaseExecution(
            CaseResultStatus.FAIL,
            "The roles differ.",
            List.of(
                createStep,
                new NarrativeStep(
                    CHECK,
                    "Then its role is checked",
                    NarrativeStepStatus.FAIL,
                    1,
                    List.of(),
                    List.of(),
                    "role-diff",
                    List.of(),
                    List.of(checkResult, expectedResult, expectedResult))),
            true,
            Map.of());
    var verification =
        ReportViews.verificationFromTemplates(
            Map.of(AC, "Create and verify a workspace"),
            List.of(row),
            Map.of(row.caseId(), execution),
            Map.of(AC, templates),
            true,
            List.of(new EvidenceGate("CONTRACT_INTEGRITY", EvidenceVerdict.PASS, null)),
            Instant.EPOCH,
            null,
            Map.of(AC, Map.of(CREATE, "void create() {}", CHECK, JAVA)),
            new ApiDescriptionProjection(notes, Map.of()));
    var verificationWithoutNotes =
        ReportViews.verificationFromTemplates(
            Map.of(AC, "Create and verify a workspace"),
            List.of(row),
            Map.of(row.caseId(), execution),
            Map.of(AC, templates),
            true,
            List.of(new EvidenceGate("CONTRACT_INTEGRITY", EvidenceVerdict.PASS, null)),
            Instant.EPOCH,
            null,
            Map.of(AC, Map.of(CREATE, "void create() {}", CHECK, JAVA)),
            ApiDescriptionProjection.empty());
    var verificationWithAmbiguousResults =
        ReportViews.verificationFromTemplates(
            Map.of(AC, "Create and verify a workspace"),
            List.of(row),
            Map.of(row.caseId(), ambiguousExecution),
            Map.of(AC, templates),
            true,
            List.of(new EvidenceGate("CONTRACT_INTEGRITY", EvidenceVerdict.PASS, null)),
            Instant.EPOCH,
            null,
            Map.of(AC, Map.of(CREATE, "void create() {}", CHECK, JAVA)),
            new ApiDescriptionProjection(notes, Map.of()));

    String verificationJson = ReportJson.writeVerification(verification);
    assertTrue(verificationJson.contains("\"operationNotes\""));
    assertTrue(verificationJson.contains("Role returned by the API"));
    assertTrue(verificationJson.contains("VIEWER"));
    assertEquals(
        CaseResultStatus.FAIL,
        verification.acceptanceConditions().getFirst().cases().getFirst().status());

    for (ReportLanguage language : List.of(ReportLanguage.EN, ReportLanguage.ZH_TW)) {
      Path reviewBundle = root.resolve("review-" + language.tag());
      HtmlBundleWriter.reviewClasses(
          reviewBundle,
          List.of(
              new JavaClassReview(
                  "sample.WorkspaceTest", "Workspace", "", review, Map.of(), Map.of())),
          language);
      Path plainReviewBundle = root.resolve("review-without-notes-" + language.tag());
      HtmlBundleWriter.reviewClasses(
          plainReviewBundle,
          List.of(
              new JavaClassReview(
                  "sample.WorkspaceTest", "Workspace", "", reviewWithoutNotes, Map.of(), Map.of())),
          language);
      Path ambiguousReviewBundle = root.resolve("review-with-duplicate-note-" + language.tag());
      HtmlBundleWriter.reviewClasses(
          ambiguousReviewBundle,
          List.of(
              new JavaClassReview(
                  "sample.WorkspaceTest",
                  "Workspace",
                  "",
                  reviewWithDuplicateNote,
                  Map.of(),
                  Map.of())),
          language);
      Path verifyBundle = root.resolve("verify-" + language.tag());
      HtmlBundleWriter.verification(verifyBundle, verification, language);
      Path verifyWithoutNotesBundle = root.resolve("verify-without-notes-" + language.tag());
      HtmlBundleWriter.verification(verifyWithoutNotesBundle, verificationWithoutNotes, language);
      Path verifyAmbiguousBundle = root.resolve("verify-with-ambiguous-results-" + language.tag());
      HtmlBundleWriter.verification(
          verifyAmbiguousBundle, verificationWithAmbiguousResults, language);
      String html = Files.readString(verifyBundle.resolve("index.html"));
      assertFalse(html.contains("https://"));
      String css = Files.readString(verifyBundle.resolve("assets/report.css"));
      assertTrue(css.contains(".bdd-inline-annotation {"));
      assertTrue(css.contains(".bdd-expected-field, .bdd-result-field {"));
      assertTrue(
          Files.readString(verifyBundle.resolve("data.json")).contains("Current workspace role"));

      try (WebClient client = new WebClient(BrowserVersion.CHROME)) {
        client.getOptions().setThrowExceptionOnScriptError(true);
        client.getOptions().setThrowExceptionOnFailingStatusCode(true);
        HtmlPage reviewIndex = client.getPage(reviewBundle.resolve("index.html").toUri().toURL());
        HtmlPage reviewPage =
            ((HtmlElement) reviewIndex.querySelector(".review-class-list a")).click();
        var reviewOperation =
            reviewPage.querySelector(".bdd-operation[data-operation-id='create']");
        assertNotNull(reviewOperation);
        assertTrue(reviewOperation.getTextContent().contains("Creates one workspace"));
        assertTrue(reviewOperation.getTextContent().contains("GraphQL"));
        var declaredInput = reviewPage.querySelector(".bdd-operation-values li");
        assertTrue(
            declaredInput.querySelector("code").getTextContent().contains("variables.title"));
        assertEquals(
            language == ReportLanguage.EN
                ? "The test declares these inputs. Checking what the client sent requires a"
                    + " separate assertion."
                : "測試宣告的輸入。實際送出的內容需另行驗證。",
            reviewOperation.querySelector(".bdd-input-assumption").getTextContent());
        assertTrue(
            declaredInput
                .querySelector(".bdd-inline-annotation")
                .getTextContent()
                .contains("Workspace name"));
        assertTrue(declaredInput.getTextContent().contains("Garden"));
        assertTrue(reviewPage.querySelectorAll(".bdd-operation-note").isEmpty());
        var expectedRole =
            reviewOperation.querySelectorAll(".bdd-expected-field").stream()
                .filter(node -> node.getTextContent().contains("data.created.role"))
                .findFirst()
                .orElseThrow();
        assertTrue(expectedRole.getTextContent().contains("Current workspace role"));
        assertTrue(expectedRole.getTextContent().contains("MANAGER"));
        assertFalse(expectedRole.getTextContent().contains("/data/created/role"));
        assertTrue(
            reviewOperation.querySelectorAll(".bdd-inline-difference, .bdd-result-link").isEmpty());
        assertTrue(reviewOperation.getTextContent().contains("create"));
        assertTrue(reviewOperation.getTextContent().contains("secondary"));
        assertTrue(reviewOperation.getTextContent().contains("[\"a.b\"]"));
        assertTrue(reviewOperation.getTextContent().contains("data.created[\"a/b\"]"));
        assertTrue(reviewOperation.getTextContent().contains("false"));
        assertTrue(reviewOperation.getTextContent().contains(" = 0"));
        assertTrue(reviewPage.querySelector(".bdd-declaration-qualifier") != null);
        assertEquals(
            language == ReportLanguage.EN
                ? "API descriptions add context. Test assertions determine the outcome."
                : "API 說明提供背景。驗收以測試斷言為準。",
            reviewPage.querySelector(".bdd-declaration-qualifier").getTextContent());
        assertTrue(reviewPage.querySelector(".case-bdd select") == null);
        try (var paths = Files.walk(plainReviewBundle)) {
          Path plainReviewData =
              paths
                  .filter(path -> path.getFileName().toString().equals("data.json"))
                  .findFirst()
                  .orElseThrow();
          assertFalse(Files.readString(plainReviewData).contains("Role returned by the API"));
        }
        HtmlPage plainReviewIndex =
            client.getPage(plainReviewBundle.resolve("index.html").toUri().toURL());
        HtmlPage plainReview =
            ((HtmlElement) plainReviewIndex.querySelector(".review-class-list a")).click();
        assertTrue(plainReview.querySelector(".bdd-operation-note") == null);
        assertTrue(plainReview.querySelector(".bdd-declaration-qualifier") == null);
        assertEquals(
            language == ReportLanguage.EN
                ? "The test declares these inputs. Checking what the client sent requires a"
                    + " separate assertion."
                : "測試宣告的輸入。實際送出的內容需另行驗證。",
            plainReview
                .querySelector(".bdd-operation-body > .bdd-input-assumption")
                .getTextContent());
        HtmlPage ambiguousIndex =
            client.getPage(ambiguousReviewBundle.resolve("index.html").toUri().toURL());
        HtmlPage ambiguousReview =
            ((HtmlElement) ambiguousIndex.querySelector(".review-class-list a")).click();
        assertFalse(
            ambiguousReview.querySelector(".bdd-operation-values .bdd-inline-annotation") != null);
        assertTrue(
            ambiguousReview
                .querySelector(".bdd-operation-values li")
                .getTextContent()
                .contains("variables.title"));

        HtmlPage noNotesVerifyIndex =
            client.getPage(verifyWithoutNotesBundle.resolve("index.html").toUri().toURL());
        HtmlPage noNotesVerify = openOperationCase(client, noNotesVerifyIndex);
        assertEquals(
            language == ReportLanguage.EN
                ? "The test declares these inputs. Checking what the client sent requires a"
                    + " separate assertion."
                : "測試宣告的輸入。實際送出的內容需另行驗證。",
            noNotesVerify
                .querySelector(".bdd-operation[data-operation-id='create'] .bdd-input-assumption")
                .getTextContent());
        assertTrue(noNotesVerify.querySelector(".bdd-declaration-qualifier") == null);

        HtmlPage ambiguousVerifyIndex =
            client.getPage(verifyAmbiguousBundle.resolve("index.html").toUri().toURL());
        HtmlPage ambiguousVerify = openOperationCase(client, ambiguousVerifyIndex);
        HtmlElement ambiguousRole =
            (HtmlElement)
                ambiguousVerify.querySelector(
                    ".bdd-operation[data-operation-id='create']"
                        + " .bdd-expected-group[data-expected-key='create']");
        assertTrue(
            ambiguousRole.querySelectorAll("a.bdd-result-link, .bdd-inline-difference").isEmpty());
        HtmlElement noEvidenceGroup =
            (HtmlElement)
                ambiguousVerify.querySelector(
                    ".bdd-operation[data-operation-id='create']"
                        + " .bdd-expected-group[data-expected-key='secondary']");
        assertNotNull(noEvidenceGroup);
        assertTrue(
            noEvidenceGroup
                .querySelectorAll("a.bdd-result-link, .bdd-inline-difference")
                .isEmpty());

        HtmlPage verifyPage = client.getPage(verifyBundle.resolve("index.html").toUri().toURL());
        client.waitForBackgroundJavaScript(100);
        assertNotNull(
            verifyPage.querySelector(".ac-reading-control"), verifyPage.asNormalizedText());
        ((HtmlElement) verifyPage.querySelector(".ac-reading-control")).click();
        client.waitForBackgroundJavaScript(100);
        HtmlElement caseCard =
            (HtmlElement) verifyPage.querySelector(".case-card[data-case-id='unique-name']");
        ((HtmlElement) caseCard.querySelector("summary")).click();
        client.waitForBackgroundJavaScript(100);
        var roleNote =
            verifyPage.querySelectorAll(".bdd-inline-annotation").stream()
                .filter(node -> node.getTextContent().contains("Role returned by the API"))
                .findFirst()
                .orElseThrow();
        assertTrue(roleNote.getTextContent().contains("GraphQL"));
        assertTrue(roleNote.getParentNode().getTextContent().contains("data.created.role"));
        var operationRole =
            verifyPage
                .querySelectorAll(".bdd-operation[data-operation-id='create'] .bdd-expected-field")
                .stream()
                .filter(node -> node.getTextContent().contains("data.created.role"))
                .findFirst()
                .orElseThrow();
        assertTrue(operationRole.getTextContent().contains("MANAGER"));
        assertTrue(operationRole.getTextContent().contains("VIEWER"));
        assertTrue(
            operationRole
                .getTextContent()
                .contains(language == ReportLanguage.EN ? "Expected" : "預期"));
        assertTrue(
            operationRole
                .getTextContent()
                .contains(language == ReportLanguage.EN ? "actual" : "實際"));
        HtmlElement operationRoleGroup =
            (HtmlElement)
                verifyPage.querySelector(
                    ".bdd-operation[data-operation-id='create']"
                        + " .bdd-expected-group[data-expected-key='create']");
        HtmlElement expectedRoleResult =
            (HtmlElement)
                verifyPage.querySelector(".bdd-expected-result[data-expected-key='create']");
        assertNotNull(expectedRoleResult);
        assertEquals("create", operationRoleGroup.getAttribute("data-expected-key"));
        assertEquals("create", operationRoleGroup.getAttribute("title"));
        assertEquals(1, operationRoleGroup.querySelectorAll("a.bdd-result-link").size());
        assertEquals(
            "#" + expectedRoleResult.getAttribute("id"),
            ((HtmlElement) operationRoleGroup.querySelector("a.bdd-result-link"))
                .getAttribute("href"));
        assertEquals(
            "#" + operationRoleGroup.getAttribute("id"),
            ((HtmlElement) expectedRoleResult.querySelector("a")).getAttribute("href"));
        assertTrue(expectedRoleResult.getTextContent().contains("VIEWER"));
        assertTrue(expectedRoleResult.getTextContent().contains("MANAGER"));
        HtmlElement checkSummary =
            (HtmlElement) verifyPage.querySelector(".problem-detail[data-result-kind='CHECK']");
        assertNotNull(checkSummary);
        assertEquals("readback", checkSummary.getAttribute("data-operation-id"));
        assertTrue(checkSummary.querySelector("a[href*='-check-1']") != null);
        assertNotNull(checkSummary.querySelector(".problem-source-link"));
        assertEquals(2, checkSummary.querySelectorAll(".problem-operand").size());
        assertTrue(
            checkSummary.querySelector(".problem-operand").getTextContent().contains("VIEWER"));
        assertTrue(
            checkSummary
                .querySelectorAll(".problem-operand")
                .get(1)
                .getTextContent()
                .contains("MANAGER"));
        assertTrue(verifyPage.querySelectorAll("a a").isEmpty());
        assertTrue(verifyPage.querySelectorAll("p div").isEmpty());
        var failedCheck = verifyPage.querySelector(".bdd-check.FAILED");
        assertNotNull(failedCheck);
        assertTrue(failedCheck.getTextContent().contains("VIEWER"));
        assertTrue(failedCheck.getTextContent().contains("MANAGER"));
        assertTrue(failedCheck.querySelectorAll("a[href*='operation-1']").size() > 0);
        assertTrue(
            verifyPage.querySelectorAll(".bdd-source-details").stream()
                .anyMatch(node -> node.getTextContent().contains(JAVA)));
        assertTrue(
            verifyPage.querySelectorAll(".bdd-operation-values").stream()
                .anyMatch(node -> node.getTextContent().contains("variables.title")));
        assertEquals(
            language == ReportLanguage.EN
                ? "The test declares these inputs. Checking what the client sent requires a"
                    + " separate assertion."
                : "測試宣告的輸入。實際送出的內容需另行驗證。",
            verifyPage
                .querySelectorAll(".bdd-operation[data-operation-id='create']")
                .getFirst()
                .querySelector(".bdd-input-assumption")
                .getTextContent());
      }
    }
  }

  private static OperationNote note(
      int stepIndex, String step, String operation, OperationNote.Slot slot, String text) {
    return OperationNote.create(
            new OperationNote.Site(AC, stepIndex, step, operation),
            slot,
            OperationNote.Origin.GRAPHQL,
            text)
        .orElseThrow();
  }

  private static HtmlPage openOperationCase(WebClient client, HtmlPage index) throws Exception {
    ((HtmlElement) index.querySelector(".ac-reading-control")).click();
    client.waitForBackgroundJavaScript(100);
    HtmlElement caseCard =
        (HtmlElement) index.querySelector(".case-card[data-case-id='unique-name']");
    ((HtmlElement) caseCard.querySelector("summary")).click();
    client.waitForBackgroundJavaScript(100);
    return index;
  }

  private static StepTemplate step(
      String id, OperationTemplate operation, List<OperationCheckTemplate> checks) {
    return step(id, "workspace action is checked", operation, checks);
  }

  private static StepTemplate step(
      String id,
      String sentence,
      OperationTemplate operation,
      List<OperationCheckTemplate> checks) {
    return new StepTemplate(
        id,
        StepPhase.WHEN,
        List.of(
            new StepToken(StepTokenKind.PHASE, "WHEN"),
            new StepToken(StepTokenKind.LITERAL, sentence)),
        List.of(),
        new SourceRef("WorkspaceTest.java", 22, 5),
        "sample.WorkspaceStage",
        List.of(operation),
        checks);
  }
}
