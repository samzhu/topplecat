package io.github.samzhu.topplecat.report;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.samzhu.topplecat.core.CaseVisibility;
import io.github.samzhu.topplecat.core.EvidenceGate;
import io.github.samzhu.topplecat.core.EvidenceVerdict;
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
import org.htmlunit.BrowserVersion;
import org.htmlunit.WebClient;
import org.htmlunit.html.HtmlElement;
import org.htmlunit.html.HtmlPage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.json.JsonMapper;

class QueryFileProjectionDomTest {
  private static final JsonMapper JSON = JsonMapper.builder().build();
  private static final String AC = "AC-WORKSPACE";
  private static final String INLINE_AC = "AC-INLINE";
  private static final String FILE = "<Current>\n$&.graphql";

  @Test
  void rejectsPathLikeOrUnsupportedConfirmedFilenames() {
    assertEquals(
        "x".repeat(247) + ".graphql",
        new QueryFileProjection.FileReference("x".repeat(247) + ".graphql", List.of(0)).filename());
    assertThrows(
        IllegalArgumentException.class,
        () -> new QueryFileProjection.FileReference("../Create.graphql", List.of(0)));
    assertThrows(
        IllegalArgumentException.class,
        () -> new QueryFileProjection.FileReference("/private/Create.graphql", List.of(0)));
    assertThrows(
        IllegalArgumentException.class,
        () -> new QueryFileProjection.FileReference("Create.graphqls", List.of(0)));
    assertThrows(
        IllegalArgumentException.class,
        () -> new QueryFileProjection.FileReference("Create\0.graphql", List.of(0)));
    assertThrows(
        IllegalArgumentException.class,
        () -> new QueryFileProjection.FileReference("x".repeat(256) + ".graphql", List.of(0)));
  }

  @Test
  void reportsDeduplicatedFilesAndUnconfirmedStepsInBothLanguagesWithoutHtmlInterpolation(
      @TempDir Path root) throws Exception {
    QueryFileProjection queryFiles =
        new QueryFileProjection(
            List.of(new QueryFileProjection.FileReference(FILE, List.of(0, 2))), List.of(0, 1));
    var scenario =
        Map.of(
            AC,
            List.of(
                step("lookup", "Reads current workspace"),
                step("generated", "Builds a query inline"),
                step("create", "Creates workspace")),
            INLINE_AC,
            List.of(step("inline", "Builds a query inline")));
    var row =
        new ToppleCaseData(
            "workspace-row",
            AC,
            CaseVisibility.PUBLIC,
            JSON.readTree("{}"),
            JSON.readTree("{\"role\":\"MANAGER\"}"),
            Path.of("cases/workspace.json"));
    var inlineRow =
        new ToppleCaseData(
            "inline-row",
            INLINE_AC,
            CaseVisibility.PUBLIC,
            JSON.readTree("{}"),
            JSON.readTree("{\"query\":\"inline\"}"),
            Path.of("cases/inline.json"));
    var descriptions =
        new ApiDescriptionProjection(
            List.of(),
            Map.of(AC, queryFiles, INLINE_AC, new QueryFileProjection(List.of(), List.of(0))));
    var rows = List.of(row, inlineRow);
    var review =
        ReportViews.review(
            Map.of(AC, "Workspace", INLINE_AC, "Inline query"),
            rows,
            Map.of(),
            scenario,
            Instant.EPOCH,
            null,
            descriptions);
    var verification =
        ReportViews.verificationFromTemplates(
            Map.of(AC, "Workspace", INLINE_AC, "Inline query"),
            rows,
            Map.of(
                row.caseId(),
                new ReportViews.CaseExecution(
                    CaseResultStatus.PASS, null, List.of(), true, Map.of()),
                inlineRow.caseId(),
                new ReportViews.CaseExecution(
                    CaseResultStatus.PASS, null, List.of(), true, Map.of())),
            scenario,
            true,
            List.of(new EvidenceGate("CONTRACT_INTEGRITY", EvidenceVerdict.PASS, null)),
            Instant.EPOCH,
            null,
            Map.of(),
            descriptions);

    var reviewAc =
        review.acceptanceConditions().stream()
            .filter(ac -> ac.acId().equals(AC))
            .findFirst()
            .orElseThrow();
    var verificationAc =
        verification.acceptanceConditions().stream()
            .filter(ac -> ac.acId().equals(AC))
            .findFirst()
            .orElseThrow();
    assertEquals(
        List.of(FILE),
        reviewAc.queryFiles().files().stream()
            .map(QueryFileProjection.FileReference::filename)
            .toList());
    assertEquals(List.of(0, 2), reviewAc.queryFiles().files().getFirst().stepPositions());
    assertEquals(List.of(0, 1), verificationAc.queryFiles().unconfirmedStepPositions());

    for (ReportLanguage language : List.of(ReportLanguage.EN, ReportLanguage.ZH_TW)) {
      Path reviewRoot = root.resolve("review-" + language.tag());
      HtmlBundleWriter.reviewClasses(
          reviewRoot,
          List.of(
              new JavaClassReview(
                  "sample.WorkspaceTest", "Workspace", "", review, Map.of(), Map.of())),
          language);
      Path verificationRoot = root.resolve("verification-" + language.tag());
      HtmlBundleWriter.verification(verificationRoot, verification, language);
      try (WebClient client = new WebClient(BrowserVersion.CHROME)) {
        client.getOptions().setThrowExceptionOnScriptError(true);
        HtmlPage reviewIndex = client.getPage(reviewRoot.resolve("index.html").toUri().toURL());
        HtmlPage reviewPage =
            ((HtmlElement) reviewIndex.querySelector(".review-class-list a")).click();
        HtmlElement reviewDisclosure =
            (HtmlElement)
                reviewPage.querySelector(
                    ".ac-review[data-ac-id='AC-WORKSPACE'] .query-file-disclosure");
        assertNotNull(reviewDisclosure);
        assertTrue(
            reviewDisclosure
                .querySelector("summary")
                .getTextContent()
                .contains(
                    language == ReportLanguage.EN ? "Identified test query files" : "本次辨識到的測試查詢檔"),
            reviewDisclosure.querySelector("summary").getTextContent());
        assertTrue(reviewPage.querySelectorAll(".query-file-disclosure img").isEmpty());
        assertTrue(reviewDisclosure.getTextContent().contains("<Current>\\u000a$&.graphql"));
        assertTrue(
            reviewDisclosure
                .getTextContent()
                .contains(
                    language == ReportLanguage.EN
                        ? "Steps 1, 2 have queries without confirmed test files"
                        : "步驟 1, 2 有查詢尚未確認對應的測試檔案"));
        HtmlElement inlineDisclosure =
            (HtmlElement)
                reviewPage.querySelector(
                    ".ac-review[data-ac-id='AC-INLINE'] .query-file-disclosure");
        assertTrue(
            inlineDisclosure
                .querySelector("summary")
                .getTextContent()
                .contains(language == ReportLanguage.EN ? "Test query files" : "測試查詢檔"));
        assertTrue(reviewDisclosure.querySelector("summary") instanceof HtmlElement);
        ((HtmlElement) reviewDisclosure.querySelector("summary")).click();

        HtmlPage verificationPage =
            client.getPage(verificationRoot.resolve("index.html").toUri().toURL());
        ((HtmlElement)
                verificationPage.querySelector(
                    ".ac-card[data-ac-id='AC-WORKSPACE'] .ac-reading-control"))
            .click();
        HtmlElement verificationDisclosure =
            (HtmlElement)
                verificationPage.querySelector(
                    ".ac-card[data-ac-id='AC-WORKSPACE'] .query-file-disclosure");
        assertNotNull(verificationDisclosure);
        assertTrue(
            verificationDisclosure
                .getTextContent()
                .contains(
                    language == ReportLanguage.EN
                        ? "Test query files matching the seal"
                        : "與封印一致的測試查詢檔"));
        assertTrue(verificationDisclosure.getTextContent().contains("<Current>\\u000a$&.graphql"));
        assertTrue(verificationPage.querySelectorAll(".query-file-disclosure img").isEmpty());
        ((HtmlElement)
                verificationPage.querySelector(
                    ".ac-card[data-ac-id='AC-INLINE'] .ac-reading-control"))
            .click();
        HtmlElement inlineVerifyDisclosure =
            (HtmlElement)
                verificationPage.querySelector(
                    ".ac-card[data-ac-id='AC-INLINE'] .query-file-disclosure");
        assertTrue(
            inlineVerifyDisclosure
                .querySelector("summary")
                .getTextContent()
                .contains(language == ReportLanguage.EN ? "Test query files" : "測試查詢檔"));
        assertTrue(
            inlineVerifyDisclosure
                .getTextContent()
                .contains(
                    language == ReportLanguage.EN
                        ? "Step 1 has a query without a confirmed test file"
                        : "步驟 1 有查詢尚未確認對應的測試檔案"));
      }
    }
  }

  private static StepTemplate step(String id, String sentence) {
    var operation =
        new OperationTemplate(
            "op-" + id,
            "Workspace",
            "POST",
            "/graphql",
            "",
            "application/json",
            List.of(),
            List.of());
    return new StepTemplate(
        id,
        StepPhase.WHEN,
        List.of(
            new StepToken(StepTokenKind.PHASE, "WHEN"),
            new StepToken(StepTokenKind.LITERAL, sentence)),
        List.of(),
        new SourceRef("WorkspaceTest.java", 10, 1),
        "sample.WorkspaceStage",
        List.of(operation),
        List.of());
  }
}
