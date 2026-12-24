package io.github.samzhu.topplecat.report;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.samzhu.topplecat.core.CaseVisibility;
import io.github.samzhu.topplecat.core.EvidenceGate;
import io.github.samzhu.topplecat.core.EvidenceVerdict;
import io.github.samzhu.topplecat.core.ToppleCaseData;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.htmlunit.BrowserVersion;
import org.htmlunit.WebClient;
import org.htmlunit.html.HtmlPage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.json.JsonMapper;

class PublicNarrativeEvidenceDomTest {
  private static final JsonMapper JSON = JsonMapper.builder().build();
  private static final Instant NOW = Instant.parse("2026-12-22T00:00:00Z");

  @TempDir Path tempDir;

  @Test
  void bothLanguagesNameMissingPublicStepsWithoutBlamingPassingRows() throws Exception {
    ToppleCaseData paired = publicRow("coupon-paired", "AC-COUPON");
    ToppleCaseData missing = publicRow("coupon-missing-narrative", "AC-COUPON");
    ToppleCaseData unrelated = publicRow("coupon-unrelated", "AC-OTHER");
    VerificationView view =
        ReportViews.withRun(
            ReportViews.withMutationAttribution(
                ReportViews.verification(
                    Map.of(),
                    List.of(paired, missing, unrelated),
                    Map.of(
                        paired.caseId(), passing(true),
                        missing.caseId(), passing(false),
                        unrelated.caseId(), passing(true)),
                    true,
                    List.of(
                        new EvidenceGate("CONTRACT_INTEGRITY", EvidenceVerdict.PASS, null),
                        new EvidenceGate(
                            "JUNIT", EvidenceVerdict.INCOMPLETE, "Current evidence is incomplete."),
                        new EvidenceGate("REVIEWER_JUNIT", EvidenceVerdict.DISABLED, null),
                        new EvidenceGate("EXPECTED_CONSUMPTION", EvidenceVerdict.PASS, null),
                        new EvidenceGate("PROPERTY", EvidenceVerdict.DISABLED, null),
                        new EvidenceGate("MUTATION", EvidenceVerdict.DISABLED, null)),
                    NOW),
                null),
            "synthetic-run",
            NOW.minusSeconds(1),
            NOW);

    assertEquals(CaseResultStatus.NOT_REPORTED, condition(view, "AC-COUPON").status());
    assertEquals(CaseResultStatus.PASS, condition(view, "AC-OTHER").status());

    Rendered english = render(view, ReportLanguage.EN, "en");
    assertTrue(english.summary().contains("All 3 public cases passed."));
    assertTrue(english.summary().contains("1 could not be fully assessed."));
    assertTrue(english.problems().contains("Public Acceptance"));
    assertTrue(english.problems().contains("operation steps are missing"));
    assertTrue(english.problems().contains("coupon-missing-narrative"));
    assertFalse(english.problems().contains("AC-OTHER"));
    assertTrue(english.caseSummary().contains("coupon-missing-narrative"));
    assertTrue(english.caseSummary().contains("operation steps are missing from this run"));

    Rendered chinese = render(view, ReportLanguage.ZH_TW, "zh-TW");
    assertTrue(chinese.summary().contains("3 筆公開驗收案例全部通過。"));
    assertTrue(chinese.summary().contains("1 個無法完成評估。"));
    assertTrue(chinese.problems().contains("公開驗收"));
    assertTrue(chinese.problems().contains("缺少本次的操作步驟紀錄"));
    assertTrue(chinese.problems().contains("coupon-missing-narrative"));
    assertFalse(chinese.problems().contains("AC-OTHER"));
    assertTrue(chinese.caseSummary().contains("coupon-missing-narrative"));
    assertTrue(chinese.caseSummary().contains("缺少本次的操作步驟紀錄"));
  }

  private Rendered render(VerificationView view, ReportLanguage language, String name)
      throws Exception {
    Path bundle = tempDir.resolve(name);
    HtmlBundleWriter.verification(bundle, view, language);
    try (WebClient client = new WebClient(BrowserVersion.CHROME)) {
      client.getOptions().setThrowExceptionOnScriptError(true);
      HtmlPage page = client.getPage(bundle.resolve("index.html").toUri().toURL());
      client.waitForBackgroundJavaScript(100);
      return new Rendered(
          page.querySelector("#summary").getTextContent(),
          page.querySelector("#problems").getTextContent(),
          page.querySelector("[data-case-id='coupon-missing-narrative'] summary").getTextContent());
    }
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

  private static ReportViews.CaseExecution passing(boolean narrativeRecorded) {
    return new ReportViews.CaseExecution(
        CaseResultStatus.PASS, null, List.of(), narrativeRecorded, Map.of("result", "ASSERTED"));
  }

  private static VerificationAcceptanceCondition condition(VerificationView view, String acId) {
    return view.acceptanceConditions().stream()
        .filter(ac -> ac.acId().equals(acId))
        .findFirst()
        .orElseThrow();
  }

  private record Rendered(String summary, String problems, String caseSummary) {}
}
