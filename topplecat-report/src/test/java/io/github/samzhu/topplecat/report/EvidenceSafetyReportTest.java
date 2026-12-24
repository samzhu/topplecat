package io.github.samzhu.topplecat.report;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.samzhu.topplecat.core.CaseVisibility;
import io.github.samzhu.topplecat.core.ExpectedActualComparison;
import io.github.samzhu.topplecat.core.ExpectedActualDifference;
import io.github.samzhu.topplecat.core.JsonContractComparison;
import io.github.samzhu.topplecat.core.NarrativeStep;
import io.github.samzhu.topplecat.core.NarrativeStepStatus;
import io.github.samzhu.topplecat.core.ReviewDocument;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.json.JsonMapper;

class EvidenceSafetyReportTest {
  private static final JsonMapper JSON = JsonMapper.builder().build();

  @TempDir Path tempDir;

  @Test
  void reportApisProtectHtmlDataJsonAndInlinePayloadWhileKeepingControlsAndLinks()
      throws Exception {
    JavaClassReview review = review();
    VerificationView verification = verification();
    Path reviewBundle = tempDir.resolve("review");
    Path verifyBundle = tempDir.resolve("verification");

    String reviewJson = ReportJson.writeJavaClassReview(review);
    String verificationJson = ReportJson.writeVerification(verification);
    HtmlBundleWriter.reviewClasses(reviewBundle, List.of(review), ReportLanguage.EN);
    HtmlBundleWriter.verification(verifyBundle, verification, ReportLanguage.EN);

    assertNoSentinels(reviewJson);
    assertNoSentinels(verificationJson);
    assertNoSentinels(allFiles(reviewBundle));
    assertNoSentinels(allFiles(verifyBundle));
    assertTrue(reviewJson.contains("business-code"));
    assertTrue(reviewJson.contains("business-state"));
    assertTrue(reviewJson.contains("12345678901234567890.1250"));
    assertTrue(reviewJson.contains("https://docs.example/reference?item=public"));
    assertTrue(verificationJson.contains("business-code"));
    assertTrue(verificationJson.contains("replayToken-synthetic"));
    assertTrue(Files.readString(verifyBundle.resolve("data.json")).contains("[REDACTED]"));
    assertTrue(Files.readString(verifyBundle.resolve("index.html")).contains("business-code"));
    assertTrue(
        Files.readString(verifyBundle.resolve("index.html")).contains("replayToken-synthetic"));
  }

  private static JavaClassReview review() throws Exception {
    var inputs =
        (tools.jackson.databind.node.ObjectNode)
            JSON.readTree(
                """
                {"query":{"code":"review-oauth-code-sentinel","state":"review-state-sentinel"},
                 "account":{"code":"business-code","state":"business-state"},
                 "headers":{"Authorization":"Bearer review-bearer-sentinel"}}
                """);
    inputs.put("amount", new BigDecimal("12345678901234567890.1250"));
    ReviewCase row =
        new ReviewCase(
            CaseVisibility.PUBLIC,
            "sentinel-case",
            inputs,
            JSON.readTree("{\"cookie\":\"review-cookie-sentinel\"}"),
            List.of());
    ReviewView view =
        new ReviewView(
            ReviewView.SCHEMA_VERSION,
            Instant.parse("2026-12-18T00:00:00Z"),
            List.of(
                new ReviewAcceptanceCondition(
                    "AC-SAFETY",
                    "Review sentinel",
                    List.of(row),
                    new ReviewMethod(
                        List.of(),
                        "void check() { String secret = \"review-source-sentinel\"; String body ="
                            + " \"{\\\"client_secret\\\":\\\"review-java-secret-sentinel\\\"}\";"
                            + " }"))));
    return new JavaClassReview(
        "example.SafetyAcceptanceTest",
        "Safe report",
        "See https://docs.example/reference?item=public and "
            + "https://login.example/callback?code=review-url-sentinel. "
            + "Example JSON: {\"client_secret\":\"review-javadoc-secret-sentinel\", "
            + "\"account\": {\"code\": \"business-code\"}}",
        view,
        Map.of(),
        Map.of(),
        ReviewDocument.empty(),
        Map.of());
  }

  private static VerificationView verification() throws Exception {
    VerificationCase row =
        new VerificationCase(
            "verify-sentinel",
            CaseVisibility.PUBLIC,
            JSON.readTree(
                "{\"form\":{\"state\":\"verify-state-sentinel\"},\"account\":{\"code\":\"business-code\"}}"),
            JSON.readTree("{\"authorization\":\"Bearer verify-expected-sentinel\"}"),
            CaseResultStatus.FAIL,
            true,
            Map.of(),
            List.of(
                new NarrativeStep(
                    "step",
                    "request",
                    NarrativeStepStatus.FAIL,
                    1,
                    List.of(JSON.readTree("{\"refresh_token\":\"verify-argument-sentinel\"}")),
                    List.of(),
                    "",
                    List.of(
                        JsonContractComparison.compare(
                            "payload",
                            JSON.readTree(
                                "{\"headers\":{\"Authorization\":{\"value\":\"verify-comparison-expected-sentinel\"}}}"),
                            JSON.readTree(
                                "{\"headers\":{\"Authorization\":{\"value\":\"verify-comparison-actual-sentinel\"}}}")),
                        new ExpectedActualComparison(
                            "manual",
                            List.of(
                                new ExpectedActualDifference(
                                    "expected.manual",
                                    ExpectedActualDifference.Kind.CHANGED,
                                    JSON.readTree(
                                        "{\"Authorization\":{\"value\":\"verify-manual-auth-sentinel\"}}"),
                                    JSON.readTree(
                                        "{\"Authorization\":{\"value\":\"verify-manual-auth-actual-sentinel\"}}"))))),
                    List.of())),
            "java.lang.IllegalStateException: Authorization: Bearer verify-failure-sentinel",
            List.of(),
            List.of());
    return new VerificationView(
        VerificationView.SCHEMA_VERSION,
        Instant.parse("2026-12-18T00:00:00Z"),
        CaseResultStatus.FAIL,
        true,
        List.of(),
        List.of(
            new VerificationAcceptanceCondition(
                "AC-SAFETY",
                "Safety",
                CaseResultStatus.FAIL,
                List.of(row),
                List.of(),
                Map.of(),
                List.of(
                    new VerificationProperty(
                        "Property",
                        "checkProperty",
                        "PASS",
                        1,
                        1,
                        1,
                        0,
                        0,
                        List.of(),
                        1L,
                        true,
                        "replayToken-synthetic",
                        null,
                        null,
                        0,
                        true,
                        List.of(),
                        "")),
                List.of(),
                List.of())));
  }

  private static String allFiles(Path directory) throws Exception {
    try (var files = Files.walk(directory)) {
      StringBuilder content = new StringBuilder();
      for (Path file : files.filter(Files::isRegularFile).toList()) {
        content.append(Files.readString(file));
      }
      return content.toString();
    }
  }

  private static void assertNoSentinels(String output) {
    for (String sentinel :
        List.of(
            "review-oauth-code-sentinel",
            "review-state-sentinel",
            "review-bearer-sentinel",
            "review-cookie-sentinel",
            "review-source-sentinel",
            "review-java-secret-sentinel",
            "review-javadoc-secret-sentinel",
            "review-url-sentinel",
            "verify-state-sentinel",
            "verify-expected-sentinel",
            "verify-argument-sentinel",
            "verify-comparison-expected-sentinel",
            "verify-comparison-actual-sentinel",
            "verify-manual-auth-sentinel",
            "verify-manual-auth-actual-sentinel",
            "verify-failure-sentinel")) {
      assertFalse(output.contains(sentinel), "protected report contains " + sentinel);
    }
  }
}
