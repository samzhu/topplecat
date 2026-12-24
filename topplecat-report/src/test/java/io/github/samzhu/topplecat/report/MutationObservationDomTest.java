package io.github.samzhu.topplecat.report;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.samzhu.topplecat.core.CaseVisibility;
import io.github.samzhu.topplecat.core.EvidenceGate;
import io.github.samzhu.topplecat.core.EvidenceVerdict;
import io.github.samzhu.topplecat.core.ToppleCaseData;
import java.nio.file.Path;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.htmlunit.BrowserVersion;
import org.htmlunit.WebClient;
import org.htmlunit.html.HtmlPage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.json.JsonMapper;

class MutationObservationDomTest {
  private static final JsonMapper JSON = JsonMapper.builder().build();
  private static final Instant NOW = Instant.parse("2026-12-22T00:00:00Z");

  @TempDir Path tempDir;

  @Test
  void showsPassingPublicRowsAndCoverageFailureInBothLanguages() throws Exception {
    VerificationView view =
        view(
            EvidenceVerdict.PASS,
            EvidenceVerdict.INCOMPLETE,
            true,
            new VerificationMutationObservation(
                VerificationMutationObservation.Kind.ORIGINAL_PROGRAM_COVERAGE_FAILED, 1));

    RenderedReport english = render(view, ReportLanguage.EN, "coverage-en");
    assertTrue(english.summary().contains("All 3 public cases passed."));
    assertTrue(
        english
            .summary()
            .contains(
                "PIT stopped while testing the original program. One test failed in PIT. Mutation"
                    + " detection could not be assessed."));
    assertTrue(
        english
            .ac()
            .contains(
                "PIT stopped while testing the original program. One test failed in PIT. Mutation"
                    + " detection could not be assessed."));
    assertFalse(english.summary().contains("4 public cases"));

    RenderedReport chinese = render(view, ReportLanguage.ZH_TW, "coverage-zh");
    assertTrue(chinese.summary().contains("3 筆公開驗收案例全部通過。"));
    assertTrue(chinese.summary().contains("PIT 在測試原始程式時中止，當時有 1 筆測試失敗，無法評估突變測試。"));
    assertTrue(chinese.ac().contains("PIT 在測試原始程式時中止，當時有 1 筆測試失敗，無法評估突變測試。"));
  }

  @Test
  void keepsPublicAndPitFailuresTogetherWithoutBlamingAField() throws Exception {
    VerificationView view =
        view(
            EvidenceVerdict.FAIL,
            EvidenceVerdict.INCOMPLETE,
            true,
            new VerificationMutationObservation(
                VerificationMutationObservation.Kind.ORIGINAL_PROGRAM_COVERAGE_FAILED, null));
    RenderedReport rendered = render(view, ReportLanguage.EN, "both-failed");

    assertTrue(rendered.summary().contains("2 of 3 public cases passed."));
    assertTrue(
        rendered
            .summary()
            .contains(
                "PIT stopped while testing the original program. Mutation detection could not be"
                    + " assessed."));
    assertTrue(rendered.ac().contains("Public Acceptance did not provide a passing run baseline"));
    assertTrue(
        rendered
            .ac()
            .contains(
                "PIT stopped while testing the original program. Mutation detection could not be"
                    + " assessed."));
    assertFalse(rendered.ac().contains("PIT failed the expected field"));
  }

  @Test
  void showsAnUnassignablePublicLifecycleFailureWithoutBlamingPassingCases() throws Exception {
    RenderedReport rendered =
        render(
            view(
                EvidenceVerdict.FAIL,
                EvidenceVerdict.INCOMPLETE,
                true,
                new VerificationMutationObservation(
                    VerificationMutationObservation.Kind.ORIGINAL_PROGRAM_COVERAGE_FAILED, 2),
                false),
            ReportLanguage.EN,
            "unassigned-lifecycle");

    assertTrue(rendered.summary().contains("All 3 public cases passed."));
    assertTrue(
        rendered
            .summary()
            .contains(
                "Public Acceptance reported a run-wide failure, but no individual case was"
                    + " identified."));
    assertTrue(rendered.summary().contains("2 tests failed in PIT."));
    assertFalse(rendered.ac().contains("Case result differs"));
    assertTrue(rendered.ac().contains("Public Acceptance did not provide a passing run baseline"));
    assertTrue(rendered.ac().contains("2 tests failed in PIT."));
  }

  @Test
  void explainsUnknownRequiredMutationEvidenceAndHidesBlockedObservations() throws Exception {
    VerificationMutationObservation unknown = VerificationMutationObservation.unknown();
    RenderedReport incomplete =
        render(
            view(EvidenceVerdict.PASS, EvidenceVerdict.INCOMPLETE, true, unknown),
            ReportLanguage.EN,
            "unknown");
    assertTrue(
        incomplete
            .summary()
            .contains(
                "Mutation Testing did not provide trustworthy current-run evidence; its stopping"
                    + " point is unknown."));
    assertTrue(
        incomplete
            .ac()
            .contains(
                "Mutation Testing did not provide trustworthy current-run evidence; its stopping"
                    + " point is unknown."));

    RenderedReport disabled =
        render(
            view(
                EvidenceVerdict.PASS,
                EvidenceVerdict.DISABLED,
                true,
                new VerificationMutationObservation(
                    VerificationMutationObservation.Kind.ORIGINAL_PROGRAM_COVERAGE_FAILED, 1)),
            ReportLanguage.EN,
            "disabled");
    assertFalse(disabled.summary().contains("PIT stopped while testing the original program"));
    assertFalse(disabled.ac().contains("PIT stopped while testing the original program"));

    VerificationView unsealedView =
        view(
            EvidenceVerdict.PASS,
            EvidenceVerdict.INCOMPLETE,
            false,
            new VerificationMutationObservation(
                VerificationMutationObservation.Kind.ORIGINAL_PROGRAM_COVERAGE_FAILED, 1));
    assertNull(unsealedView.mutationObservation());
    assertEquals(
        VerificationSafeguardReason.MUTATION_EVIDENCE_UNAVAILABLE,
        unsealedView.acceptanceConditions().get(0).safeguards().stream()
            .filter(safeguard -> safeguard.name().equals("MUTATION_TESTING"))
            .findFirst()
            .orElseThrow()
            .reason());
    RenderedReport unsealed = render(unsealedView, ReportLanguage.EN, "unsealed");
    assertFalse(unsealed.summary().contains("PIT stopped while testing the original program"));
    assertFalse(unsealed.ac().contains("PIT stopped while testing the original program"));
  }

  @Test
  void explainsDisabledAndNotApplicableSafeguardsWithoutChangingUnavailableReasons()
      throws Exception {
    VerificationView view =
        viewWithStatuses(
            EvidenceVerdict.PASS,
            EvidenceVerdict.DISABLED,
            EvidenceVerdict.NOT_APPLICABLE,
            EvidenceVerdict.DISABLED,
            true,
            null);

    RenderedReport english = render(view, ReportLanguage.EN, "reader-status-en");
    assertTrue(english.expanded());
    assertEquals(2, english.disabledExplanations().size());
    assertTrue(
        english.disabledCards().stream()
            .anyMatch(text ->
                text.contains("Hidden Tests")
                    && text.contains(
                        "This safeguard was disabled by the sealed verification policy for this"
                            + " run.")));
    assertTrue(
        english.disabledCards().stream()
            .anyMatch(text ->
                text.contains("Mutation Testing")
                    && text.contains(
                        "This safeguard was disabled by the sealed verification policy for this"
                            + " run.")));
    assertTrue(
        english.disabledExplanations().stream()
            .allMatch(text ->
                text.equals(
                    "This safeguard was disabled by the sealed verification policy for this"
                        + " run.")));
    assertEquals(
        List.of("No Property declaration applied to this scope."),
        english.notApplicableExplanations());
    assertTrue(
        english
            .ac()
            .contains(
                "Hidden TestsDisabledThis safeguard was disabled by the sealed verification policy"
                    + " for this run."));
    assertTrue(
        english
            .ac()
            .contains(
                "Property-Based TestingNot applicableNo Property declaration applied to this"
                    + " scope."));
    assertEquals(1, occurrences(english.ac(), "No Property declaration applied to this scope."));
    assertTrue(
        english
            .ac()
            .contains(
                "Expected Result CheckUnable to assessThe run did not record whether the authored"
                    + " expected result was compared with the actual result."));
    assertTrue(
        english
            .summary()
            .contains("1 selected AC: 0 passed, 0 have a problem, 1 could not be fully assessed."));

    RenderedReport chinese = render(view, ReportLanguage.ZH_TW, "reader-status-zh");
    assertTrue(chinese.expanded());
    assertEquals(2, chinese.disabledExplanations().size());
    assertTrue(
        chinese.disabledCards().stream()
            .anyMatch(text -> text.contains("隱藏測試") && text.contains("封印中的驗證政策已停用這項防護。")));
    assertTrue(
        chinese.disabledCards().stream()
            .anyMatch(text -> text.contains("突變測試") && text.contains("封印中的驗證政策已停用這項防護。")));
    assertTrue(
        chinese.disabledExplanations().stream().allMatch(text -> text.equals("封印中的驗證政策已停用這項防護。")));
    assertEquals(List.of("此範圍沒有適用的 Property 宣告。"), chinese.notApplicableExplanations());
    assertTrue(chinese.ac().contains("隱藏測試已停用封印中的驗證政策已停用這項防護。"));
    assertTrue(chinese.ac().contains("性質導向測試不適用此範圍沒有適用的 Property 宣告。"));
    assertEquals(1, occurrences(chinese.ac(), "此範圍沒有適用的 Property 宣告。"));
    assertFalse(chinese.ac().contains("本次執行證據記錄的原始原因："));
    assertTrue(chinese.summary().contains("1 個選定 AC：0 個通過、0 個發現問題、1 個無法完成評估。"));
  }

  @Test
  void usesSingularEnglishAndTraditionalChineseCountsForOneFailedAc() throws Exception {
    RenderedReport rendered =
        render(
            viewWithStatuses(
                EvidenceVerdict.FAIL,
                EvidenceVerdict.PASS,
                EvidenceVerdict.NOT_APPLICABLE,
                EvidenceVerdict.DISABLED,
                true,
                null,
                true),
            ReportLanguage.EN,
            "failed-ac-en");
    assertTrue(
        rendered
            .summary()
            .contains("1 selected AC: 0 passed, 1 has a problem, 0 could not be fully assessed."));

    RenderedReport chinese =
        render(
            viewWithStatuses(
                EvidenceVerdict.FAIL,
                EvidenceVerdict.PASS,
                EvidenceVerdict.NOT_APPLICABLE,
                EvidenceVerdict.DISABLED,
                true,
                null,
                true),
            ReportLanguage.ZH_TW,
            "failed-ac-zh");
    assertTrue(chinese.summary().contains("1 個選定 AC：0 個通過、1 個發現問題、0 個無法完成評估。"));
  }

  @Test
  void reportsCompletedZeroMatrixThenDoesNotCarryObservationIntoSuccess() throws Exception {
    VerificationView empty =
        view(
            EvidenceVerdict.PASS,
            EvidenceVerdict.INCOMPLETE,
            true,
            new VerificationMutationObservation(
                VerificationMutationObservation.Kind.COMPLETED_WITHOUT_MUTANTS, null));
    RenderedReport zero = render(empty, ReportLanguage.EN, "empty-matrix");
    assertTrue(zero.summary().contains("PIT completed without producing mutations"));
    assertTrue(zero.ac().contains("PIT completed without producing mutations"));

    VerificationView success =
        view(
            EvidenceVerdict.PASS,
            EvidenceVerdict.PASS,
            true,
            new VerificationMutationObservation(
                VerificationMutationObservation.Kind.ORIGINAL_PROGRAM_COVERAGE_FAILED, 1));
    assertFalse(
        render(success, ReportLanguage.EN, "next-success")
            .summary()
            .contains("PIT stopped while testing the original program"));
  }

  private VerificationView view(
      EvidenceVerdict junit,
      EvidenceVerdict mutation,
      boolean integrityPassed,
      VerificationMutationObservation observation) {
    return view(junit, mutation, integrityPassed, observation, junit == EvidenceVerdict.FAIL);
  }

  private VerificationView view(
      EvidenceVerdict junit,
      EvidenceVerdict mutation,
      boolean integrityPassed,
      VerificationMutationObservation observation,
      boolean includeFailedCase) {
    return viewWithStatuses(
        junit,
        EvidenceVerdict.PASS,
        EvidenceVerdict.NOT_APPLICABLE,
        mutation,
        integrityPassed,
        observation,
        includeFailedCase);
  }

  private VerificationView viewWithStatuses(
      EvidenceVerdict junit,
      EvidenceVerdict reviewerJunit,
      EvidenceVerdict property,
      EvidenceVerdict mutation,
      boolean integrityPassed,
      VerificationMutationObservation observation) {
    return viewWithStatuses(
        junit, reviewerJunit, property, mutation, integrityPassed, observation, false);
  }

  private VerificationView viewWithStatuses(
      EvidenceVerdict junit,
      EvidenceVerdict reviewerJunit,
      EvidenceVerdict property,
      EvidenceVerdict mutation,
      boolean integrityPassed,
      VerificationMutationObservation observation,
      boolean includeFailedCase) {
    List<ToppleCaseData> rows =
        List.of(
            row("public-one", "AC-WORKSPACE", CaseVisibility.PUBLIC),
            row("public-two", "AC-WORKSPACE", CaseVisibility.PUBLIC),
            row("public-three", "AC-WORKSPACE", CaseVisibility.PUBLIC),
            row("reviewer-only", "AC-WORKSPACE", CaseVisibility.HIDDEN));
    Map<String, ReportViews.CaseExecution> executions = new LinkedHashMap<>();
    rows.forEach(row ->
        executions.put(
            row.caseId(),
            new ReportViews.CaseExecution(
                row.visibility() == CaseVisibility.HIDDEN
                        && reviewerJunit == EvidenceVerdict.DISABLED
                    ? CaseResultStatus.NOT_REPORTED
                    : !includeFailedCase || !row.caseId().equals("public-two")
                        ? CaseResultStatus.PASS
                        : CaseResultStatus.FAIL,
                row.caseId().equals("public-two") && includeFailedCase
                    ? "expected field value differs"
                    : null,
                List.of(),
                true,
                Map.of())));
    VerificationView view =
        ReportViews.verification(
            Map.of("AC-WORKSPACE", "Creates a workspace"),
            rows,
            executions,
            true,
            gates(junit, reviewerJunit, property, mutation, integrityPassed),
            NOW);
    view = ReportViews.withMutationAttribution(view, null, observation);
    return ReportViews.withRun(view, "00000000-0000-0000-0000-000000000001", NOW, NOW);
  }

  private static List<EvidenceGate> gates(
      EvidenceVerdict junit, EvidenceVerdict mutation, boolean integrityPassed) {
    return gates(
        junit, EvidenceVerdict.PASS, EvidenceVerdict.NOT_APPLICABLE, mutation, integrityPassed);
  }

  private static List<EvidenceGate> gates(
      EvidenceVerdict junit,
      EvidenceVerdict reviewerJunit,
      EvidenceVerdict property,
      EvidenceVerdict mutation,
      boolean integrityPassed) {
    return List.of(
        new EvidenceGate(
            "CONTRACT_INTEGRITY",
            integrityPassed ? EvidenceVerdict.PASS : EvidenceVerdict.FAIL,
            null),
        new EvidenceGate(
            "JUNIT", junit, junit == EvidenceVerdict.FAIL ? "Public Acceptance failed." : null),
        new EvidenceGate("REVIEWER_JUNIT", reviewerJunit, null),
        new EvidenceGate("EXPECTED_CONSUMPTION", EvidenceVerdict.PASS, null),
        new EvidenceGate("PROPERTY", property, null),
        new EvidenceGate("MUTATION", mutation, null));
  }

  private static ToppleCaseData row(String id, String ac, CaseVisibility visibility) {
    return new ToppleCaseData(
        id,
        ac,
        visibility,
        JSON.readTree("{}"),
        JSON.readTree("{\"created\":true}"),
        Path.of("cases.json"));
  }

  private RenderedReport render(VerificationView view, ReportLanguage language, String name)
      throws Exception {
    Path bundle = tempDir.resolve(name);
    HtmlBundleWriter.verification(bundle, view, language);
    try (WebClient client = new WebClient(BrowserVersion.CHROME)) {
      client.getOptions().setThrowExceptionOnScriptError(true);
      HtmlPage page = client.getPage(bundle.resolve("index.html").toUri().toURL());
      client.waitForBackgroundJavaScript(250);
      org.htmlunit.html.DomNode control = page.querySelector(".ac-reading-control");
      if (control != null) ((org.htmlunit.html.HtmlElement) control).click();
      client.waitForBackgroundJavaScript(100);
      String summary = page.querySelector("#summary").getTextContent();
      org.htmlunit.html.DomNode acList = page.querySelector("#ac-list");
      org.htmlunit.html.DomNode toggle = page.querySelector(".ac-reading-control");
      boolean expanded =
          toggle != null
              && "true"
                  .equals(((org.htmlunit.html.HtmlElement) toggle).getAttribute("aria-expanded"));
      List<String> disabledCards = explanations(page, ".ac-safeguard.DISABLED");
      List<String> disabledExplanations =
          explanations(page, ".ac-safeguard.DISABLED .safeguard-explanation");
      List<String> notApplicableExplanations =
          explanations(page, ".ac-safeguard.NOT_APPLICABLE .safeguard-explanation");
      String ac = acList == null ? "" : acList.getTextContent();
      return new RenderedReport(
          summary, ac, expanded, disabledCards, disabledExplanations, notApplicableExplanations);
    }
  }

  private static List<String> explanations(HtmlPage page, String selector) {
    org.htmlunit.html.DomNodeList<org.htmlunit.html.DomNode> nodes =
        page.querySelectorAll(selector);
    return java.util.stream.IntStream.range(0, nodes.size())
        .mapToObj(index -> nodes.get(index).getTextContent())
        .toList();
  }

  private record RenderedReport(
      String summary,
      String ac,
      boolean expanded,
      List<String> disabledCards,
      List<String> disabledExplanations,
      List<String> notApplicableExplanations) {}

  private static int occurrences(String text, String value) {
    int count = 0;
    for (int index = text.indexOf(value);
        index >= 0;
        index = text.indexOf(value, index + value.length())) {
      count++;
    }
    return count;
  }
}
