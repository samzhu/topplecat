package io.github.samzhu.topplecat.report;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.samzhu.topplecat.core.CaseVisibility;
import io.github.samzhu.topplecat.core.EvidenceGate;
import io.github.samzhu.topplecat.core.EvidenceVerdict;
import io.github.samzhu.topplecat.core.ExpectedActualComparison;
import io.github.samzhu.topplecat.core.ExpectedActualDifference;
import io.github.samzhu.topplecat.core.NarrativeStep;
import io.github.samzhu.topplecat.core.NarrativeStepStatus;
import io.github.samzhu.topplecat.core.OperationInputBinding;
import io.github.samzhu.topplecat.core.OperationInputLocation;
import io.github.samzhu.topplecat.core.OperationTemplate;
import io.github.samzhu.topplecat.core.SourceRef;
import io.github.samzhu.topplecat.core.StepPhase;
import io.github.samzhu.topplecat.core.ToppleCaseReader;
import io.github.samzhu.topplecat.core.ToppleCaseSource;
import java.math.BigDecimal;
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
import tools.jackson.databind.json.JsonMapper;

class ReportJsonExactNumbersTest {
  private static final JsonMapper JSON = JsonMapper.builder().build();

  @TempDir Path tempDir;

  @Test
  void verificationBundleKeepsExactNumbersInOperationAndComparisonDisplays() throws Exception {
    String largeInteger = "9007199254740993";
    String preciseDecimal = "123.456789012345678901";
    String inputsJson =
        "{\"balance\":"
            + largeInteger
            + ",\"a.b\":9007199254740995,\"a\":{\"b\":9007199254740997},"
            + "\"slash/key\":9007199254740999,\"path\":\"a.b\","
            + "\"typed\":[true,null,{\"amount\":1}]}";
    var difference =
        new ExpectedActualDifference(
            "account.balance",
            ExpectedActualDifference.Kind.CHANGED,
            JSON.getNodeFactory().numberNode(new BigDecimal(preciseDecimal)),
            JSON.readTree(largeInteger));
    var accountExpected = JSON.createObjectNode();
    accountExpected.put("balance", new BigDecimal(preciseDecimal));
    var expected = JSON.createObjectNode();
    expected.set("account", accountExpected);
    var step =
        new NarrativeStep(
            "example.Stage#submit()",
            "When I submit the account",
            NarrativeStepStatus.FAIL,
            1,
            List.of(),
            List.of(),
            "",
            List.of(new ExpectedActualComparison("account", List.of(difference))),
            List.of());
    var operation =
        new OperationTemplate(
            "submit",
            "Account service",
            "POST",
            "/accounts",
            "",
            "application/json",
            List.of("account"),
            List.of(
                new OperationInputBinding(
                    "balance", OperationInputLocation.BODY, 0, "/inputs/balance")));
    var scenario =
        new ScenarioStepProjection(
            StepPhase.WHEN,
            "When I submit the account",
            "example.Stage#submit()",
            List.of(),
            new SourceRef("src/test/java/Example.java", 1, 1),
            List.of(operation),
            List.of());
    var testCase =
        new VerificationCase(
            "precise-values",
            CaseVisibility.PUBLIC,
            JSON.readTree(inputsJson),
            expected,
            CaseResultStatus.FAIL,
            true,
            Map.of("account", "ASSERTED"),
            List.of(step),
            "Synthetic failure for exact-value display.",
            List.of("When I submit the account"),
            List.of());
    var ac =
        new VerificationAcceptanceCondition(
            "AC-NUMBERS",
            "Preserve numeric values",
            CaseResultStatus.FAIL,
            List.of(testCase),
            List.of(scenario),
            Map.of(),
            List.of(),
            List.of(),
            List.of());
    var view =
        new VerificationView(
            VerificationView.SCHEMA_VERSION,
            Instant.parse("2026-12-18T00:00:00Z"),
            CaseResultStatus.FAIL,
            true,
            List.of(new EvidenceGate("CONTRACT_INTEGRITY", EvidenceVerdict.PASS, null)),
            List.of(ac));
    Path bundle = Path.of("build/topplecat/numbers-proof/verification").toAbsolutePath();
    HtmlBundleWriter.verification(bundle, view);

    String reportJson = Files.readString(bundle.resolve("data.json"));
    assertNotNull(ReportJson.readVerification(reportJson));
    assertTrue(reportJson.contains(largeInteger));
    assertTrue(reportJson.contains(preciseDecimal));
    assertTrue(reportJson.contains("\"balance\" : " + largeInteger));
    assertTrue(reportJson.contains("\"balance\" : " + preciseDecimal));
    assertTrue(reportJson.contains("/acceptanceConditions/0/cases/0/inputs/balance"));
    assertExactNumber(reportJson, "/acceptanceConditions/0/cases/0/inputs/balance", largeInteger);
    assertTrue(reportJson.contains("/acceptanceConditions/0/cases/0/inputs/a.b"));
    assertTrue(reportJson.contains("/acceptanceConditions/0/cases/0/inputs/a/b"));
    assertTrue(reportJson.contains("/acceptanceConditions/0/cases/0/inputs/slash~1key"));
    assertTrue(
        reportJson.contains(
            "/acceptanceConditions/0/cases/0/steps/0/comparisons/0/differences/0/actual"));
    assertExactNumber(
        reportJson,
        "/acceptanceConditions/0/cases/0/steps/0/comparisons/0/differences/0/actual",
        largeInteger);
    var exactJsonValues = JSON.readTree(reportJson).get("exactJsonValues");
    assertTrue(exactJsonValues.has("/acceptanceConditions/0/cases/0/inputs/balance"));
    assertTrue(exactJsonValues.has("/acceptanceConditions/0/cases/0/expected/account/balance"));
    assertFalse(exactJsonValues.has("/acceptanceConditions/0/cases/0/inputs/typed/2/amount"));
    assertTrue(
        exactJsonValues.has(
            "/acceptanceConditions/0/cases/0/steps/0/comparisons/0/differences/0/expected"));

    try (WebClient client = new WebClient(BrowserVersion.CHROME)) {
      client.getOptions().setThrowExceptionOnScriptError(true);
      HtmlPage page = client.getPage(bundle.resolve("index.html").toUri().toURL());
      client.waitForBackgroundJavaScript(250);
      HtmlElement caseCard =
          (HtmlElement)
              page.querySelector(
                  "article.ac-card[data-ac-id='AC-NUMBERS'] [data-case-id='precise-values']");
      assertNotNull(caseCard);
      assertTrue(caseCard.hasAttribute("open"));
      assertEquals("true", caseCard.getAttribute("data-loaded"));
      String rendered = caseCard.getTextContent();
      assertTrue(rendered.contains(largeInteger), rendered);
      assertTrue(rendered.contains(preciseDecimal), rendered);
      assertTrue(rendered.contains("9007199254740995"), rendered);
      assertTrue(rendered.contains("9007199254740997"), rendered);
      assertTrue(rendered.contains("9007199254740999"), rendered);
      assertTrue(rendered.contains("[\"a.b\"]"), rendered);
      assertTrue(rendered.contains("a.b"), rendered);
      assertTrue(rendered.contains("[\"slash/key\"]"), rendered);
      assertTrue(rendered.contains("typed[0]"), rendered);
      assertTrue(rendered.contains("true"), rendered);
      assertTrue(rendered.contains("null"), rendered);
      assertFalse(rendered.contains("9007199254740992"), rendered);
      assertFalse(rendered.contains("123.45678901234568"), rendered);
    }
  }

  @Test
  void reviewBundleKeepsExactNumbersInOperationDisplays() throws Exception {
    String largeInteger = "9007199254740993";
    String preciseDecimal = "123.456789012345678901";
    var operation =
        new OperationTemplate(
            "submit",
            "Account service",
            "POST",
            "/accounts",
            "",
            "application/json",
            List.of("account"),
            List.of(
                new OperationInputBinding(
                    "balance", OperationInputLocation.BODY, 0, "/inputs/balance")));
    var scenario =
        new ScenarioStepProjection(
            StepPhase.WHEN,
            "When I submit the account",
            "example.Stage#submit()",
            List.of(),
            new SourceRef("src/test/java/Example.java", 1, 1),
            List.of(operation),
            List.of());
    var accountExpected = JSON.createObjectNode();
    accountExpected.put("balance", new BigDecimal(preciseDecimal));
    var expected = JSON.createObjectNode();
    expected.set("account", accountExpected);
    var reviewCase =
        new ReviewCase(
            CaseVisibility.PUBLIC,
            "precise-review",
            JSON.readTree("{\"balance\":" + largeInteger + "}"),
            expected,
            List.of(scenario));
    var acceptance =
        new ReviewAcceptanceCondition(
            "AC-NUMBERS",
            "Preserve numeric values",
            List.of(reviewCase),
            new ReviewMethod(List.of(), ""));
    var view =
        new ReviewView(
            ReviewView.SCHEMA_VERSION, Instant.parse("2026-12-18T00:00:00Z"), List.of(acceptance));
    var review =
        new JavaClassReview(
            "example.NumericAcceptanceTest", "Numeric acceptance", "", view, Map.of(), Map.of());
    Path bundle = Path.of("build/topplecat/numbers-proof/review").toAbsolutePath();
    HtmlBundleWriter.reviewClasses(bundle, List.of(review), ReportLanguage.EN);
    assertFalse(Files.readString(bundle.resolve("index.html")).contains("\"exactJsonValues\""));
    Path classPage;
    try (var paths = Files.walk(bundle.resolve("classes"))) {
      classPage =
          paths
              .filter(path -> path.getFileName().toString().equals("index.html"))
              .findFirst()
              .orElseThrow();
    }

    String reportJson = Files.readString(classPage.resolveSibling("data.json"));
    assertNotNull(ReportJson.readJavaClassReview(reportJson));
    assertFalse(reportJson.contains("\"inputsHtml\""));
    assertFalse(reportJson.contains("\"expectedHtml\""));
    assertTrue(reportJson.contains(largeInteger));
    assertTrue(reportJson.contains(preciseDecimal));
    assertTrue(reportJson.contains("\"balance\" : " + largeInteger));
    assertTrue(reportJson.contains("\"balance\" : " + preciseDecimal));
    assertTrue(reportJson.contains("/view/acceptanceConditions/0/cases/0/inputs/balance"));
    var exactJsonValues = JSON.readTree(reportJson).get("exactJsonValues");
    assertTrue(exactJsonValues.has("/view/acceptanceConditions/0/cases/0/inputs/balance"));
    assertTrue(
        exactJsonValues.has("/view/acceptanceConditions/0/cases/0/expected/account/balance"));

    try (WebClient client = new WebClient(BrowserVersion.CHROME)) {
      client.getOptions().setThrowExceptionOnScriptError(true);
      HtmlPage page = client.getPage(classPage.toUri().toURL());
      client.waitForBackgroundJavaScript(250);
      String rendered =
          page.querySelector("#review-case-AC-NUMBERS-precise-review").getTextContent();
      assertTrue(rendered.contains(largeInteger), rendered);
      assertTrue(rendered.contains(preciseDecimal), rendered);
      assertFalse(rendered.contains("9007199254740992"), rendered);
      assertFalse(rendered.contains("123.45678901234568"), rendered);
      String operationText =
          page.querySelector("#review-case-AC-NUMBERS-precise-review .bdd-operation")
              .getTextContent();
      assertTrue(operationText.contains(largeInteger), operationText);
      assertTrue(operationText.contains(preciseDecimal), operationText);
    }
  }

  @Test
  void caseYamlRetainsIntegerBeyondJavascriptSafeRange() throws Exception {
    String integer = "9007199254740993";
    Path source = tempDir.resolve("integer-case.yml");
    Files.writeString(
        source,
        "- caseId: exact-integer\n"
            + "  acId: AC-NUMBERS\n"
            + "  inputs:\n"
            + "    amount: "
            + integer
            + "\n"
            + "  expected:\n"
            + "    amount: 1\n");

    var row = ToppleCaseReader.read(new ToppleCaseSource(source, CaseVisibility.PUBLIC)).getFirst();

    assertEquals(integer, row.inputs().get("amount").toString());
  }

  private static void assertExactNumber(String reportJson, String pointer, String number) {
    assertTrue(
        reportJson.lines().anyMatch(line -> line.contains(pointer) && line.contains(number)),
        pointer);
  }
}
