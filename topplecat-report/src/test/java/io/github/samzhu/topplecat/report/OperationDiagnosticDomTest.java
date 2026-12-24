package io.github.samzhu.topplecat.report;

import static org.junit.jupiter.api.Assertions.assertFalse;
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

class OperationDiagnosticDomTest {
  private static final JsonMapper JSON = JsonMapper.builder().build();
  private static final String AC = "AC-DIAGNOSTIC";
  private static final String BLANK_AC = "AC-BLANK-DIAGNOSTIC";
  private static final String STEP = "example.IdentityStage#profile()V";
  private static final String BLANK_STEP = "example.IdentityStage#verifyBlankRule()V";

  @Test
  void persistsTypedReasonsAndShowsInvalidReasonsInlineAndInBothLocales(@TempDir Path root)
      throws Exception {
    var cases =
        List.of(
            caseRow(AC, "syntax", "["),
            caseRow(AC, "operand-type", "acct-[a-z]+"),
            caseRow(AC, "pattern-type", 17),
            caseRow(BLANK_AC, "blank-rule", null));
    var check =
        new OperationCheckTemplate(
            "profile",
            "/userId",
            OperationCheckOperator.MATCHES,
            "",
            "",
            "",
            "",
            "regex",
            0,
            false);
    var step =
        new StepTemplate(
            STEP,
            StepPhase.THEN,
            List.of(
                new StepToken(StepTokenKind.PHASE, "THEN"),
                new StepToken(StepTokenKind.LITERAL, "the profile is checked")),
            List.of(),
            new SourceRef("src/test/java/example/IdentityAcceptanceTest.java", 20, 5),
            "example.IdentityStage",
            List.of(
                new OperationTemplate(
                    "profile", "Application", "GET", "/api/me", "", "", List.of(), List.of())),
            List.of(check));
    var blankCheck =
        new OperationCheckTemplate(
            "profile", "/userId", OperationCheckOperator.NON_BLANK, "", "", "", "", "", 0, true);
    var blankStep =
        new StepTemplate(
            BLANK_STEP,
            StepPhase.THEN,
            List.of(
                new StepToken(StepTokenKind.PHASE, "THEN"),
                new StepToken(StepTokenKind.LITERAL, "the profile is checked")),
            List.of(),
            new SourceRef("src/test/java/example/IdentityAcceptanceTest.java", 24, 5),
            "example.IdentityStage",
            List.of(
                new OperationTemplate(
                    "profile", "Application", "GET", "/api/me", "", "", List.of(), List.of())),
            List.of(blankCheck));
    var executions =
        Map.of(
            "syntax",
            execution(result("\"acct-bob\"", "\"[\"", OperationDiagnostic.INVALID_REGEX_SYNTAX)),
            "operand-type",
            execution(
                STEP,
                result("17", "\"acct-[a-z]+\"", OperationDiagnostic.REGEX_OPERAND_NOT_STRING)),
            "pattern-type",
            execution(STEP, result("\"acct-bob\"", "17", OperationDiagnostic.PATTERN_NOT_STRING)),
            "blank-rule",
            execution(
                BLANK_STEP, result("{}", null, OperationDiagnostic.NON_BLANK_OPERAND_NOT_STRING)));
    var view =
        ReportViews.verificationFromTemplates(
            Map.of(AC, "Invalid operation diagnostic", BLANK_AC, "Negated non-blank diagnostic"),
            cases,
            executions,
            Map.of(AC, List.of(step), BLANK_AC, List.of(blankStep)),
            true,
            List.of(new EvidenceGate("CONTRACT_INTEGRITY", EvidenceVerdict.PASS, null)),
            Instant.EPOCH,
            null,
            Map.of());
    String json = ReportJson.writeVerification(view);
    assertTrue(json.contains("\"diagnostic\" : \"INVALID_REGEX_SYNTAX\""));
    assertTrue(json.contains("\"diagnostic\" : \"REGEX_OPERAND_NOT_STRING\""));
    assertTrue(json.contains("\"diagnostic\" : \"PATTERN_NOT_STRING\""));

    for (ReportLanguage language : List.of(ReportLanguage.EN, ReportLanguage.ZH_TW)) {
      Path bundle = root.resolve(language.tag());
      HtmlBundleWriter.verification(bundle, view, language);
      try (WebClient client = new WebClient(BrowserVersion.CHROME)) {
        client.getOptions().setThrowExceptionOnScriptError(true);
        HtmlPage page = client.getPage(bundle.resolve("index.html").toUri().toURL());
        client.waitForBackgroundJavaScript(100);
        String syntaxReason =
            language == ReportLanguage.EN
                ? "Invalid Java regular expression syntax."
                : "Java 正規表示式的語法有誤。";
        String typeReason =
            language == ReportLanguage.EN
                ? "The value being checked must be a JSON string."
                : "接受正規表示式檢查的欄位值必須是 JSON 字串。";
        String patternTypeReason =
            language == ReportLanguage.EN
                ? "The specified regular expression must be a JSON string."
                : "指定的正規表示式必須是 JSON 字串。";
        String nonBlankInline =
            language == ReportLanguage.EN
                ? "must be an empty or whitespace-only string"
                : "必須是空字串或只含空白的字串";
        String nonBlankSummary =
            language == ReportLanguage.EN
                ? "must be an empty or whitespace-only string"
                : "必須是空字串或只含空白的字串";
        for (String reason : List.of(syntaxReason, typeReason, patternTypeReason)) {
          assertTrue(
              page.querySelectorAll(".bdd-check-status").stream()
                  .anyMatch(node -> node.getTextContent().contains(reason)));
        }
        assertTrue(page.querySelector("#problems").getTextContent().contains(syntaxReason));
        var invalidChecks = page.querySelectorAll(".bdd-check.INVALID");
        assertTrue(
            invalidChecks.stream()
                .anyMatch(node ->
                    node.getTextContent().contains(syntaxReason)
                        && node.querySelector(".bdd-check-values").getTextContent().contains("[")));
        assertTrue(
            invalidChecks.stream()
                .anyMatch(node ->
                    node.getTextContent().contains(typeReason)
                        && node.querySelector(".bdd-check-values").getTextContent().contains("17")
                        && node.querySelector(".bdd-check-values")
                            .getTextContent()
                            .contains("acct-[a-z]+")));
        assertTrue(
            invalidChecks.stream()
                .anyMatch(node ->
                    node.getTextContent().contains(patternTypeReason)
                        && node.querySelector(".bdd-check-values")
                            .getTextContent()
                            .contains("acct-bob")
                        && node.querySelector(".bdd-check-values")
                            .getTextContent()
                            .contains("17")));
        assertFalse(
            invalidChecks.stream()
                .anyMatch(node ->
                    node.getTextContent().contains(typeReason)
                        && node.querySelector(".bdd-check-values")
                            .getTextContent()
                            .contains("acct-bob")));
        assertFalse(
            invalidChecks.stream()
                .anyMatch(node ->
                    node.getTextContent().contains(patternTypeReason)
                        && node.querySelector(".bdd-check-values")
                            .getTextContent()
                            .contains("acct-[a-z]+")));
        assertTrue(page.querySelector("#problems").getTextContent().contains(nonBlankSummary));
        assertTrue(
            page.querySelectorAll(".bdd-check-expression").stream()
                .anyMatch(node -> node.getTextContent().contains(nonBlankInline)));
        assertTrue(
            page.asNormalizedText()
                .contains(language == ReportLanguage.EN ? "BDD Step 1" : "第 1 個 BDD 步驟"));
        String checkLink =
            language == ReportLanguage.EN ? "Check 1 · BDD Step 1" : "檢查 1 · 第 1 個 BDD 步驟";
        assertTrue(
            page.querySelectorAll(".bdd-operation-details a").stream()
                .anyMatch(node -> node.getTextContent().contains(checkLink)));
        assertFalse(page.asNormalizedText().contains("Regex pattern or flags are invalid."));
        assertFalse(page.asNormalizedText().contains("Java 模式或旗標無效。"));
      }
    }
  }

  private static ToppleCaseData caseRow(String acId, String caseId, Object regex) throws Exception {
    return new ToppleCaseData(
        caseId,
        acId,
        CaseVisibility.PUBLIC,
        regex == null
            ? JSON.readTree("{}")
            : JSON.readTree(JSON.writeValueAsString(Map.of("regex", regex))),
        JSON.readTree("{\"response\":{\"status\":200}}"),
        Path.of("cases/diagnostics.yml"));
  }

  private static ReportViews.CaseExecution execution(OperationResult result) {
    return execution(STEP, result);
  }

  private static ReportViews.CaseExecution execution(String stepId, OperationResult result) {
    return new ReportViews.CaseExecution(
        CaseResultStatus.FAIL,
        "The operation check could not be evaluated.",
        List.of(
            new NarrativeStep(
                stepId,
                "Then the profile is checked",
                NarrativeStepStatus.FAIL,
                0,
                List.of(),
                List.of(),
                "",
                List.of(),
                List.of(result))),
        true,
        Map.of());
  }

  private static OperationResult result(String left, String right, OperationDiagnostic diagnostic)
      throws Exception {
    return new OperationResult(
        "profile",
        OperationResultKind.CHECK,
        0,
        "",
        OperationResultStatus.INVALID,
        EvidenceValue.present(JSON.readTree(left)),
        right == null ? EvidenceValue.missing() : EvidenceValue.present(JSON.readTree(right)),
        diagnostic);
  }
}
