package io.github.samzhu.topplecat.report;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.samzhu.topplecat.core.CaseVisibility;
import io.github.samzhu.topplecat.core.ContractQualityAdvisory;
import io.github.samzhu.topplecat.core.EvidenceGate;
import io.github.samzhu.topplecat.core.EvidenceVerdict;
import io.github.samzhu.topplecat.core.ExpectedActualComparison;
import io.github.samzhu.topplecat.core.ExpectedActualDifference;
import io.github.samzhu.topplecat.core.NarrativeStep;
import io.github.samzhu.topplecat.core.NarrativeStepStatus;
import io.github.samzhu.topplecat.core.ReviewDocument;
import io.github.samzhu.topplecat.core.SelectedSpecScope;
import io.github.samzhu.topplecat.core.StepPhase;
import io.github.samzhu.topplecat.core.ToppleCaseData;
import io.github.samzhu.topplecat.pitest.PitMutationAssessment;
import io.github.samzhu.topplecat.pitest.PitMutationAttribution;
import io.github.samzhu.topplecat.pitest.PitMutationEvidence;
import io.github.samzhu.topplecat.pitest.PitOutcomeCount;
import io.github.samzhu.topplecat.pitest.ToppleCatManagedMutationProfile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.htmlunit.BrowserVersion;
import org.htmlunit.WebClient;
import org.htmlunit.html.HtmlDetails;
import org.htmlunit.html.HtmlElement;
import org.htmlunit.html.HtmlPage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.json.JsonMapper;

/** Exercises the CSP-safe offline bundle after its local JavaScript has rendered the DOM. */
class ReportBundleDomTest {
  private static final JsonMapper JSON = JsonMapper.builder().build();
  private static final Instant NOW = Instant.parse("2026-08-01T00:00:00Z");

  @TempDir Path tempDir;

  @Test
  void javaSpecReviewLinksIndependentClassPagesAndPreservesJavadocAsContext() throws Exception {
    String source = "void checksStatus() { c.verify(\"status\", 401); }";
    ReviewView checked =
        new ReviewView(
            ReviewView.SCHEMA_VERSION,
            NOW,
            List.of(
                new ReviewAcceptanceCondition(
                    "AC-ACCOUNT",
                    "Reject anonymous calls",
                    List.of(),
                    new ReviewMethod(List.of(), source))));
    JavaClassReview account =
        new JavaClassReview(
            "example.auth.AccountAcceptanceTest",
            "Account access",
            """
            <p>Feature range for {@code GET /api/me}.</p>
            <h3>Requests</h3><table><tr><th>Header</th><td>Accept</td></tr></table>
            <ul><li>Anonymous callers</li></ul>
            <a href="https://example.test/reference?x=1&amp;y=2">Reference</a>
            <img src="https://example.test/reference.png" alt="Reference diagram">
            """,
            checked,
            Map.of(
                "AC-ACCOUNT",
                "<p>Reference response</p><pre>{@code {\"detail\": \"Example\"}}</pre>"),
            Map.of(
                "AC-ACCOUNT",
                Map.of(
                    "example.Stage#checksStatus()V", source, "example.Stage#checksFields()V", "")));
    JavaClassReview orders =
        new JavaClassReview(
            "example.orders.AccountAcceptanceTest",
            "",
            "",
            new ReviewView(
                ReviewView.SCHEMA_VERSION,
                NOW,
                List.of(
                    new ReviewAcceptanceCondition(
                        "AC-ORDER", "Creates an order", List.of(), null))),
            Map.of(),
            Map.of());
    Path bundle = tempDir.resolve("java-review");
    HtmlBundleWriter.reviewClasses(bundle, List.of(orders, account), ReportLanguage.EN);
    Path ordersPage;
    try (WebClient client = new WebClient(BrowserVersion.CHROME)) {
      client.getOptions().setThrowExceptionOnScriptError(true);
      HtmlPage index = client.getPage(bundle.resolve("index.html").toUri().toURL());
      client.waitForBackgroundJavaScript(100);
      assertEquals(2, index.querySelectorAll(".review-class-list a").size());
      assertEquals(
          "Account access",
          index.querySelector(".review-class-list li:first-child a").getTextContent());
      assertEquals(
          "AccountAcceptanceTest",
          index.querySelector(".review-class-list li:last-child a").getTextContent());
      assertFalse(index.asNormalizedText().contains("AC-ACCOUNT"));
      String first =
          ((HtmlElement) index.querySelector(".review-class-list li:first-child a"))
              .getAttribute("href");
      String second =
          ((HtmlElement) index.querySelector(".review-class-list li:last-child a"))
              .getAttribute("href");
      assertFalse(first.equals(second));
      ordersPage = bundle.resolve(second);
      HtmlPage page =
          ((HtmlElement) index.querySelector(".review-class-list li:first-child a")).click();
      client.waitForBackgroundJavaScript(100);
      assertEquals("Account access", page.getTitleText());
      assertTrue(page.asNormalizedText().contains("example.auth.AccountAcceptanceTest"));
      assertTrue(page.asNormalizedText().contains("Specification prepared, not executed"));
      assertNotNull(page.querySelector("#summary .javadoc h3"));
      assertNotNull(page.querySelector("#summary .javadoc ul li"));
      assertEquals("Header", page.querySelector("#summary .javadoc th").getTextContent());
      assertEquals("GET /api/me", page.querySelector("#summary .javadoc code").getTextContent());
      assertEquals(
          "https://example.test/reference?x=1&y=2",
          ((HtmlElement) page.querySelector("#summary .javadoc a")).getAttribute("href"));
      assertNull(page.querySelector(".javadoc img"));
      assertTrue(page.querySelector("#summary .javadoc").getTextContent().contains("<img src="));
      assertEquals(
          "Scenario context and reference examples",
          page.querySelector("#review-AC-ACCOUNT .javadoc-context h4").getTextContent());
      assertEquals(
          "{\n  \"detail\": \"Example\"\n}",
          page.querySelector("#review-AC-ACCOUNT .javadoc pre code").getTextContent());
      assertTrue(
          page.querySelectorAll(".review-step-source").stream()
              .anyMatch(node -> node.getTextContent().contains(source)));
      assertTrue(
          page.querySelectorAll(".review-step-source").stream()
              .anyMatch(node -> node.getTextContent().contains("Step source is unavailable.")));
      assertFalse(page.asNormalizedText().contains("AC-ORDER"));
      assertFalse(page.asNormalizedText().contains("Selected SDD"));
      assertEquals(
          "../../index.html",
          ((HtmlElement) page.querySelector("#outline > a")).getAttribute("href"));
    }
    assertTrue(Files.isRegularFile(ordersPage));
    HtmlBundleWriter.reviewClasses(bundle, List.of(account), ReportLanguage.ZH_TW);
    assertFalse(Files.exists(ordersPage));
    try (WebClient client = new WebClient(BrowserVersion.CHROME)) {
      client.getOptions().setThrowExceptionOnScriptError(true);
      HtmlPage index = client.getPage(bundle.resolve("index.html").toUri().toURL());
      assertEquals("規格審閱索引", index.getTitleText());
      assertEquals(1, index.querySelectorAll(".review-class-list a").size());
    }
  }

  @Test
  void structuredMarkdownProjectsSafeReviewTablesLinksAndExactExamples() throws Exception {
    String markerText = "\uE000TOPPLECATLINK-0\uE001";
    String markdown =
        """
        # Workspace review

        First {@link #createWorkspace create link}, {@link #updateWorkspace update link}, and {@link #missing unknown link}.
        AC-DATA remains a known prose reference. Literal marker: %s

        <script>window.bad = true</script>
        [External reference](https://outside.invalid/path)
        ![External image](https://outside.invalid/image.png)
        [![Nested image](https://example.invalid/image)](https://example.invalid/link)
        [Unsafe protocol](javascript:alert(1))

        ```html
        <img src=evil onerror=evil()>
        ```

        | Type | Rule |
        | --- | --- |
        | VARCHAR | Preserve author text |
        """
            .formatted(markerText);
    List<ReviewDocument.Link> links = new ArrayList<>();
    for (String target : List.of("#createWorkspace", "#updateWorkspace")) {
      int start = markdown.indexOf("{@link " + target);
      links.add(
          new ReviewDocument.Link(
              start,
              markdown.indexOf('}', start) + 1,
              target.equals("#createWorkspace") ? "AC-DATA" : "AC-OTHER",
              target.equals("#createWorkspace") ? "create link" : "update link"));
    }
    int unknownStart = markdown.indexOf("{@link #missing");
    links.add(
        new ReviewDocument.Link(
            unknownStart, markdown.indexOf('}', unknownStart) + 1, "", "unknown link"));
    ReviewDocument document =
        new ReviewDocument(
            true,
            links,
            List.of(
                new ReviewDocument.Table(
                    "workspace",
                    "工作區",
                    List.of(
                        new ReviewDocument.Column(
                            "id", "BIGINT", false, "識別碼", "", "", "GENERATED ALWAYS AS IDENTITY"),
                        new ReviewDocument.Column(
                            "role", "VARCHAR(32)", true, "角色 <img src=x>", "建立時指定", "MEMBER")),
                    List.of(
                        new ReviewDocument.Constraint(
                            "pk_workspace", "PRIMARY_KEY", List.of("id", "role"), "", List.of()),
                        new ReviewDocument.Constraint(
                            "fk_workspace_user",
                            "FOREIGN_KEY",
                            List.of("id"),
                            "account",
                            List.of("id")))),
                new ReviewDocument.Table(
                    "audit_log",
                    "稽核記錄",
                    List.of(new ReviewDocument.Column("event", "VARCHAR(80)", false, "事件", "", "")),
                    List.of())));
    var cases =
        List.of(
            new ReviewCase(
                CaseVisibility.HIDDEN,
                "hidden-z",
                JSON.readTree(
                    """
                    {"user":null,"a.b":{"value":[1,2]},"basket":["x",900719925474099312345678901234567890]}
                    """),
                JSON.readTree(
                    """
                    {"result":{"code":""},"large":900719925474099312345678901234567890}
                    """),
                List.of(
                    scenarioStep(
                        io.github.samzhu.topplecat.core.StepPhase.GIVEN, "Given hidden user"))),
            new ReviewCase(
                CaseVisibility.PUBLIC,
                "public-a",
                JSON.readTree(
                    """
                    {"user":"alice","basket":["y"]}
                    """),
                JSON.readTree(
                    """
                    {"result":{"code":null}}
                    """),
                List.of(
                    scenarioStep(
                        io.github.samzhu.topplecat.core.StepPhase.GIVEN, "Given public user"))));
    ReviewView view =
        new ReviewView(
            ReviewView.SCHEMA_VERSION,
            NOW,
            List.of(
                new ReviewAcceptanceCondition(
                    "AC-DATA",
                    "Workspace access",
                    cases,
                    new ReviewMethod(
                        List.of("Given an actor is ready", "When workspace access is requested"),
                        "void createsWorkspace() {}")),
                new ReviewAcceptanceCondition("AC-OTHER", "Workspace update", List.of(), null)));
    String methodJavadoc = "{@link #createWorkspace method link}";
    ReviewDocument methodDocument =
        new ReviewDocument(
            true,
            List.of(new ReviewDocument.Link(0, methodJavadoc.length(), "AC-DATA", "method link")),
            List.of());
    JavaClassReview review =
        new JavaClassReview(
            "example.WorkspaceTest",
            "Workspace",
            markdown,
            view,
            Map.of("AC-DATA", methodJavadoc),
            Map.of("AC-DATA", Map.of("example.WorkspaceStage#given()V", "void given() {}")),
            document,
            Map.of("AC-DATA", methodDocument));

    String json = ReportJson.writeJavaClassReview(review);
    var jsonTree = JSON.readTree(json);
    assertEquals(markdown, jsonTree.get("classJavadoc").stringValue());
    assertEquals(methodJavadoc, jsonTree.get("acceptanceJavadocs").get("AC-DATA").stringValue());
    assertTrue(
        jsonTree.get("classJavadocHtml").stringValue().contains("<h1>Workspace review</h1>"));
    JavaClassReview roundTrip = ReportJson.readJavaClassReview(json);
    assertEquals("workspace", roundTrip.document().tables().getFirst().name());
    assertEquals(
        "AC-DATA", roundTrip.acceptanceDocuments().get("AC-DATA").links().getFirst().acId());

    for (ReportLanguage language : List.of(ReportLanguage.EN, ReportLanguage.ZH_TW)) {
      Path bundle = tempDir.resolve("structured-" + language.tag());
      HtmlBundleWriter.reviewClasses(bundle, List.of(review), language);
      var bundledJson =
          JSON.readTree(
              Files.readString(
                  bundle
                      .resolve("classes")
                      .resolve(
                          io.github.samzhu.topplecat.core.Hashing.sha256(
                              "example.WorkspaceTest"
                                  .getBytes(java.nio.charset.StandardCharsets.UTF_8)))
                      .resolve("data.json")));
      assertEquals(markdown, bundledJson.get("classJavadoc").stringValue());
      var bundledColumns = bundledJson.get("document").get("tables").get(0).get("columns");
      assertTrue(bundledColumns.get(0).get("nullable").isBoolean());
      assertFalse(bundledColumns.get(0).get("nullable").booleanValue());
      assertEquals(
          "GENERATED ALWAYS AS IDENTITY", bundledColumns.get(0).get("generation").stringValue());
      assertTrue(bundledColumns.get(1).get("nullable").booleanValue());
      try (WebClient client = new WebClient(BrowserVersion.CHROME)) {
        client.getOptions().setThrowExceptionOnScriptError(true);
        HtmlPage index = client.getPage(bundle.resolve("index.html").toUri().toURL());
        HtmlPage page = ((HtmlElement) index.querySelector(".review-class-list a")).click();
        client.waitForBackgroundJavaScript(100);
        List<String> renderedLinks =
            page.querySelectorAll(".javadoc p a[href^='#review-']").stream()
                .map(node -> node.getTextContent())
                .toList();
        assertTrue(
            renderedLinks.containsAll(List.of("create link", "update link", "AC-DATA")),
            renderedLinks.toString() + "\n" + page.asXml());
        assertEquals(
            "create link",
            page.querySelector(".javadoc a[href='#review-AC-DATA']").getTextContent());
        assertEquals(
            "update link",
            page.querySelector(".javadoc a[href='#review-AC-OTHER']").getTextContent());
        assertTrue(page.querySelector(".javadoc").getTextContent().contains("unknown link"));
        assertEquals(0, page.querySelectorAll(".javadoc a[href='#review-']").size());
        assertEquals(
            "Preserve author text",
            page.querySelector(".javadoc table tbody td:nth-child(2)").getTextContent());
        assertTrue(page.querySelector("#outline").getTextContent().contains("workspace"));
        assertTrue(page.querySelector("#outline a[href='#review-schema-title-1']") != null);
        assertEquals(
            "workspace · 工作區",
            page.querySelector(".review-document-table caption").getTextContent());
        assertEquals(3, page.querySelectorAll(".review-document-table table").size());
        String no = language == ReportLanguage.EN ? "No" : "否";
        String yes = language == ReportLanguage.EN ? "Yes" : "是";
        String unspecified = language == ReportLanguage.EN ? "Not specified" : "未指定";
        var dictionaryRows =
            page.querySelectorAll(".review-document-table table")
                .get(0)
                .querySelectorAll("tbody tr");
        HtmlElement idRow = (HtmlElement) dictionaryRows.get(0);
        assertEquals("id", idRow.querySelector("th[scope='row']").getTextContent());
        assertEquals(no, idRow.querySelectorAll("td").get(1).getTextContent());
        assertEquals(unspecified, idRow.querySelectorAll("td").get(3).getTextContent());
        assertEquals(unspecified, idRow.querySelectorAll("td").get(4).getTextContent());
        String generationHeading = language == ReportLanguage.EN ? "Generation" : "產生方式";
        assertEquals(
            generationHeading,
            page.querySelectorAll(".review-document-table table")
                .get(0)
                .querySelectorAll("thead th")
                .get(6)
                .getTextContent());
        assertEquals(
            "GENERATED ALWAYS AS IDENTITY", idRow.querySelectorAll("td").get(5).getTextContent());
        var ordinaryHeaders =
            page.querySelectorAll(".review-document-table table")
                .get(2)
                .querySelectorAll("thead th");
        assertEquals(6, ordinaryHeaders.size());
        assertFalse(
            ordinaryHeaders.stream()
                .anyMatch(header -> header.getTextContent().equals(generationHeading)));
        HtmlElement roleRow = (HtmlElement) dictionaryRows.get(1);
        assertEquals("role", roleRow.querySelector("th[scope='row']").getTextContent());
        assertEquals(yes, roleRow.querySelectorAll("td").get(1).getTextContent());
        assertEquals("角色 <img src=x>", roleRow.querySelectorAll("td").get(2).getTextContent());
        assertEquals(0, roleRow.querySelectorAll("img").size());
        assertEquals(unspecified, roleRow.querySelectorAll("td").get(5).getTextContent());
        HtmlElement primaryKeyRow =
            (HtmlElement)
                page.querySelectorAll(".review-document-table table")
                    .get(1)
                    .querySelector("tbody tr");
        assertEquals(
            "pk_workspace", primaryKeyRow.querySelector("th[scope='row']").getTextContent());
        assertEquals(
            "row",
            ((HtmlElement) primaryKeyRow.querySelector("th[scope='row']")).getAttribute("scope"));
        assertEquals(
            "fk_workspace_user",
            ((HtmlElement)
                    page.querySelectorAll(".review-document-table table")
                        .get(1)
                        .querySelectorAll("tbody tr")
                        .get(1))
                .querySelector("th[scope='row']")
                .getTextContent());
        var reviewHiddenCase =
            page.querySelectorAll(".case-card").stream()
                .filter(card -> card.getTextContent().contains("hidden-z"))
                .findFirst()
                .orElseThrow();
        var reviewPublicCase =
            page.querySelectorAll(".case-card").stream()
                .filter(card -> card.getTextContent().contains("public-a"))
                .findFirst()
                .orElseThrow();
        assertTrue(
            ((HtmlElement) reviewHiddenCase.querySelector(".bdd-keyword"))
                .getAttribute("class")
                .contains("bdd-given"));
        assertTrue(
            reviewHiddenCase
                .querySelector(".bdd-sentence")
                .getTextContent()
                .contains("hidden user"));
        assertTrue(
            reviewPublicCase
                .querySelector(".bdd-sentence")
                .getTextContent()
                .contains("public user"));
        assertFalse(
            reviewHiddenCase.querySelector(".case-bdd").getTextContent().contains("public user"));
        assertFalse(
            reviewPublicCase.querySelector(".case-bdd").getTextContent().contains("hidden user"));
        HtmlDetails hiddenSource =
            (HtmlDetails) reviewHiddenCase.querySelector(".bdd-source-details");
        HtmlDetails publicSource =
            (HtmlDetails) reviewPublicCase.querySelector(".bdd-source-details");
        assertFalse(hiddenSource.isOpen());
        assertFalse(publicSource.isOpen());
        assertTrue(hiddenSource.getTextContent().contains("src/test/java/Example.java"));
        assertTrue(publicSource.getTextContent().contains("src/test/java/Example.java"));
        assertEquals(
            "hidden-z",
            ((HtmlElement) page.querySelectorAll(".review-examples-scroll tbody tr").get(0))
                .getFirstChild()
                .getTextContent());
        assertTrue(
            page.querySelector(".review-examples-scroll")
                .getTextContent()
                .contains("900719925474099312345678901234567890"));
        assertTrue(
            page.querySelector(".case-values")
                .getTextContent()
                .contains("900719925474099312345678901234567890"));
        assertTrue(
            page.querySelector(".review-examples-scroll")
                .getTextContent()
                .contains("inputs[\"a.b\"].value"));
        assertTrue(
            page.querySelector(".review-examples-scroll")
                .getTextContent()
                .contains("inputs.basket"));
        String inputGroup = language == ReportLanguage.EN ? "Case inputs" : "案例輸入";
        String expectedGroup = language == ReportLanguage.EN ? "Expected result" : "預期結果";
        assertTrue(
            page.querySelector(".review-examples-scroll").getTextContent().contains(inputGroup));
        assertTrue(
            page.querySelector(".review-examples-scroll").getTextContent().contains(expectedGroup));
        assertFalse(
            page.querySelector(".review-examples-scroll")
                .getTextContent()
                .contains("inputs.basket[0]"));
        HtmlDetails caseValues = (HtmlDetails) page.querySelector(".case-values");
        assertTrue(caseValues.isOpen(), "ordinary case values stay readable in the case narrative");
        assertTrue(caseValues.querySelector("summary").getTextContent().contains(inputGroup));
        assertTrue(caseValues.querySelector("summary").getTextContent().contains(expectedGroup));
        ((HtmlElement) page.querySelector(".review-examples-scroll tbody a")).click();
        assertTrue(caseValues.isOpen());
        assertTrue(caseValues.getTextContent().contains(inputGroup));
        assertTrue(caseValues.getTextContent().contains(expectedGroup));
        assertEquals(
            "null",
            ((HtmlElement) page.querySelectorAll(".review-examples-scroll tbody tr").get(0))
                .getElementsByTagName("td")
                .get(1)
                .getTextContent());
        String missing = language == ReportLanguage.EN ? "Missing from this row" : "此資料列未提供";
        String hidden = language == ReportLanguage.EN ? "Reviewer case" : "審閱者案例";
        String publicCase = language == ReportLanguage.EN ? "Public case" : "公開案例";
        assertTrue(
            ((HtmlElement) page.querySelectorAll(".review-examples-scroll tbody tr").get(1))
                .getTextContent()
                .contains(missing));
        assertTrue(page.querySelector(".review-examples-scroll").getTextContent().contains("\"\""));
        assertTrue(
            page.querySelectorAll(".review-examples-scroll tbody tr")
                .get(0)
                .getTextContent()
                .contains(hidden));
        assertTrue(
            page.querySelectorAll(".review-examples-scroll tbody tr")
                .get(1)
                .getTextContent()
                .contains(publicCase));
        assertEquals(
            ((HtmlElement)
                    page.querySelectorAll(".review-examples-scroll a[href^='#review-case-']")
                        .get(0))
                .getAttribute("href"),
            "#"
                + ((HtmlElement) page.querySelectorAll(".case-card[id^='review-case-']").get(0))
                    .getAttribute("id"));
        assertEquals(0, page.querySelectorAll(".javadoc script").size());
        assertEquals(0, page.querySelectorAll("img, .javadoc img").size());
        assertEquals(0, page.querySelectorAll("a[href^='https://outside.invalid']").size());
        assertEquals(
            0,
            page.querySelectorAll("a[href^='https://example.invalid'], a[href^='javascript:']")
                .size());
        assertTrue(page.querySelector(".javadoc").getTextContent().contains("Nested image"));
        var caseHeadings = page.querySelectorAll(".review-case-heading h4");
        assertEquals(2, caseHeadings.size());
        assertEquals(
            language == ReportLanguage.EN ? "Case 01" : "案例 01",
            caseHeadings.get(0).getTextContent());
        assertTrue(
            page.querySelectorAll(".review-case-heading small")
                .get(0)
                .getTextContent()
                .contains("hidden-z"));
        assertEquals(0, page.querySelectorAll(".review-material > h2").size());
        HtmlDetails caseData = (HtmlDetails) page.querySelector(".review-case-data");
        HtmlDetails sourceInventory = (HtmlDetails) page.querySelector(".review-step-sources");
        assertFalse(caseData.isOpen());
        assertTrue(sourceInventory.getTextContent().contains("void given() {}"));
        assertFalse(sourceInventory.isOpen());
        assertTrue(caseData.querySelector("summary").getTextContent().contains("Java"));
        assertTrue(sourceInventory.querySelector("summary") != null);
        assertNotNull(page.querySelector(".javadoc pre code.language-html"));
        assertTrue(
            page.querySelector(".javadoc pre code.language-html")
                .getTextContent()
                .contains("<img src=evil"));
        assertTrue(page.querySelector(".javadoc").getTextContent().contains(markerText));
      }
    }
  }

  @Test
  void javaSpecReviewPreservesReviewerCasesEscapedSourceAndReportLanguage() throws Exception {
    String javaSource =
        """
        @DisplayName("套用 SAVE100 折抵訂單小計 <script> & \\"quoted\\"")
        record Receipt(String total) {}
        // Preserve this comment: <script> &
        class Checkout {
          char newline = '\\n';
          String receipt() { return "total\\\\value"; }
        }
        """;
    ReviewView view =
        new ReviewView(
            ReviewView.SCHEMA_VERSION,
            NOW,
            List.of(
                new ReviewAcceptanceCondition(
                    "AC-CHECKOUT",
                    "套用 SAVE100 折抵訂單小計",
                    List.of(
                        new ReviewCase(
                            CaseVisibility.HIDDEN,
                            "reviewer-case",
                            JSON.readTree("{\"amount\":800}"),
                            JSON.readTree("{\"total\":700}"),
                            List.of(
                                scenarioStep(
                                    io.github.samzhu.topplecat.core.StepPhase.GIVEN,
                                    "準備可結帳的購物車")))),
                    new ReviewMethod(List.of(), javaSource))),
            null,
            List.of(
                new ContractQualityAdvisory(
                    ContractQualityAdvisory.EXPECTED_SHAPE_VARIANT_MISSING,
                    "AC-CHECKOUT",
                    "expected.receipt",
                    1,
                    1)));
    JavaClassReview review =
        new JavaClassReview("example.CheckoutTest", "結帳驗收", "", view, Map.of(), Map.of());
    Path bundle = tempDir.resolve("review");
    Path traditionalChineseBundle = tempDir.resolve("review-zh-TW");
    HtmlBundleWriter.reviewClasses(bundle, List.of(review), ReportLanguage.EN);
    HtmlBundleWriter.reviewClasses(traditionalChineseBundle, List.of(review), ReportLanguage.ZH_TW);

    try (WebClient client = new WebClient(BrowserVersion.CHROME)) {
      client.getOptions().setThrowExceptionOnScriptError(true);
      HtmlPage index = client.getPage(bundle.resolve("index.html").toUri().toURL());
      String path =
          ((HtmlElement) index.querySelector(".review-class-list a")).getAttribute("href");
      HtmlPage page = ((HtmlElement) index.querySelector(".review-class-list a")).click();
      client.waitForBackgroundJavaScript(100);
      assertEquals("結帳驗收", page.getTitleText());
      assertTrue(page.asNormalizedText().contains("Specification prepared, not executed"));
      assertTrue(page.asNormalizedText().contains("Reviewer case"));
      assertTrue(page.asNormalizedText().contains("reviewer-case"));
      assertTrue(page.asNormalizedText().contains("Contract Quality Advisories"));
      assertNotNull(page.querySelector("a.skip-link"));
      assertNotNull(page.querySelector(".bdd-keyword"));
      assertEquals(javaSource, page.querySelector("pre code").getTextContent());
      assertNotNull(page.querySelector(".tok-annotation"));
      assertNotNull(page.querySelector(".tok-escape"));
      assertFalse(page.asXml().contains("<script>"));
      assertFalse(page.asNormalizedText().contains("Delivery accepted"));
      assertEquals(1, page.querySelectorAll("#review-AC-CHECKOUT").getLength());

      Path englishData = bundle.resolve(path).resolveSibling("data.json");
      Path chinesePage = traditionalChineseBundle.resolve(path);
      assertEquals(
          Files.readString(englishData), Files.readString(chinesePage.resolveSibling("data.json")));
      HtmlPage traditionalChinese = client.getPage(chinesePage.toUri().toURL());
      client.waitForBackgroundJavaScript(100);
      assertEquals(
          "zh-TW", ((HtmlElement) traditionalChinese.querySelector("html")).getAttribute("lang"));
      assertTrue(traditionalChinese.asNormalizedText().contains("規格已備妥，尚未執行"));
      assertTrue(traditionalChinese.asNormalizedText().contains("跳至報告內容"));
      assertTrue(traditionalChinese.asNormalizedText().contains("套用 SAVE100 折抵訂單小計"));
      assertTrue(traditionalChinese.asNormalizedText().contains("準備可結帳的購物車"));
    }
  }

  @Test
  void specReviewAddsSourceOrderedNavigationAndPreservesCodeLexemes() throws Exception {
    String json =
        """
        {"x":[[],{}],"y":{"z":{}},"large":900719925474099312345678901234567890,"exp":1.00e+003,"dup":1,"dup":2,"text":"braces } { and quote \\"","closingBrace":"}","markup":"<img src=x onerror=alert(1)>","escape":"\\\\u4f7f","ok":true,"missing":null}
        """
            .strip();
    String sql =
        "  ALTER TABLE identity ADD CONSTRAINT fk_identity FOREIGN KEY (user_id) REFERENCES account"
            + " (id);\n"
            + "  -- retain comment\n"
            + "  -- keep authored SQL comments intact\n".repeat(20);
    String malformed = "{\"broken\":01}";
    ReviewView view =
        new ReviewView(
            ReviewView.SCHEMA_VERSION,
            NOW,
            List.of(
                new ReviewAcceptanceCondition(
                    "AC-LOGIN-1",
                    "First login creates an account",
                    List.of(
                        new ReviewCase(
                            CaseVisibility.PUBLIC,
                            "first-login",
                            JSON.readTree("{}"),
                            JSON.readTree("{}"),
                            List.of(
                                scenarioStep(
                                    io.github.samzhu.topplecat.core.StepPhase.THEN,
                                    "the account is created")))),
                    new ReviewMethod(List.of(), "")),
                new ReviewAcceptanceCondition(
                    "AC-LOGIN-2", "Later login keeps the account", List.of(), null)));
    JavaClassReview review =
        new JavaClassReview(
            "example.AccountAcceptanceTest",
            "Account sign-in",
            """
            <h3>帳號資料</h3>
            <p>首次登入符合 AC-LOGIN-1；舊文件提到 AC-LOGIN-99。</p>
            <table><caption>帳號</caption><tr><th>欄位</th><th>用途</th></tr><tr><td>user_id</td><td>內部識別碼</td></tr></table>
            <table><caption>外部身分</caption><tr><th>id</th><th>user_id</th><th>issuer</th><th>subject</th><th>email</th><th>display_name</th></tr></table>
            <h3>回應範例</h3>
            <pre>{@code
            """
                + json
                + """
                }</pre>
                <pre>{@code {"broken":01}}</pre>
                <pre>{@code 42}</pre>
                <pre><code>{"x":"}"}</code></pre>
                <pre>{@code
                """
                + sql
                + """
                }</pre>
                """,
            view,
            Map.of(),
            Map.of(
                "AC-LOGIN-1",
                Map.of("example.AccountStage#createsAccount()V", "void createsAccount() {}")));
    Path bundle = tempDir.resolve("spec-review-navigation");
    HtmlBundleWriter.reviewClasses(bundle, List.of(review), ReportLanguage.ZH_TW);

    try (WebClient client = new WebClient(BrowserVersion.CHROME)) {
      client.getOptions().setThrowExceptionOnScriptError(true);
      HtmlPage index = client.getPage(bundle.resolve("index.html").toUri().toURL());
      HtmlPage page = ((HtmlElement) index.querySelector(".review-class-list a")).click();
      client.waitForBackgroundJavaScript(100);

      assertEquals(
          "navigation", ((HtmlElement) page.querySelector("#outline")).getAttribute("role"));
      assertEquals(
          "頁面導覽", ((HtmlElement) page.querySelector("#outline")).getAttribute("aria-label"));
      assertTrue(
          page.querySelector("#outline")
              .getTextContent()
              .contains("AC-LOGIN-1 · First login creates an account"));
      assertEquals(2, page.querySelectorAll(".javadoc-table-wrap").getLength());
      assertEquals("外部身分", page.querySelectorAll("caption").get(1).getTextContent());
      assertEquals(
          "true",
          ((HtmlElement) page.querySelectorAll(".javadoc table").get(1))
              .getAttribute("data-wide-columns"));
      assertEquals(
          "",
          ((HtmlElement) page.querySelectorAll(".javadoc table").get(0))
              .getAttribute("data-wide-columns"));
      assertEquals(
          1,
          page.querySelectorAll(".javadoc p a.ac-reference[href='#review-AC-LOGIN-1']")
              .getLength());
      assertEquals(
          0, page.querySelectorAll("a.ac-reference[href='#review-AC-LOGIN-99']").getLength());
      assertTrue(page.querySelector("#outline a[href='#javadoc-heading-1']") != null);
      assertTrue(page.querySelector("#outline a[href='#javadoc-caption-2']") != null);
      assertEquals(0, page.querySelectorAll(".javadoc-table-wrap .javadoc-table-wrap").size());
      assertEquals(0, page.querySelectorAll(".javadoc-table-wrap #javadoc-heading-2").size());
      assertEquals(0, page.querySelectorAll(".javadoc pre a.ac-reference").size());
      assertEquals(
          1,
          page.querySelectorAll(".javadoc pre code").stream()
              .filter(block -> block.getTextContent().equals("42"))
              .count());
      assertTrue(
          page.querySelectorAll("#outline a").stream()
              .allMatch(link ->
                  !((HtmlElement) link).getAttribute("href").startsWith("#")
                      || page.querySelector(((HtmlElement) link).getAttribute("href")) != null));
      List<String> renderedIds =
          page.querySelectorAll("[id]").stream()
              .map(node -> ((HtmlElement) node).getAttribute("id"))
              .toList();
      assertEquals((long) renderedIds.size(), renderedIds.stream().distinct().count());
      HtmlDetails javaSources = (HtmlDetails) page.querySelector("#review-step-sources-AC-LOGIN-1");
      assertNotNull(javaSources.querySelector(".review-step-source code"));
      assertFalse(javaSources.isOpen());
      assertNotNull(javaSources.querySelector("summary"));
      assertEquals(
          2,
          page.querySelectorAll(".tok-json-key").stream()
              .filter(token -> token.getTextContent().equals("\"dup\""))
              .count());
      assertEquals(
          2,
          page.querySelectorAll(".tok-number").stream()
              .filter(
                  token -> token.getTextContent().equals("1") || token.getTextContent().equals("2"))
              .count());
      assertTrue(
          page.querySelectorAll(".tok-number").stream()
              .anyMatch(
                  token -> token.getTextContent().equals("900719925474099312345678901234567890")));
      assertTrue(
          page.querySelectorAll(".tok-number").stream()
              .anyMatch(token -> token.getTextContent().equals("1.00e+003")));
      assertTrue(page.querySelector(".tok-json-boolean").getTextContent().equals("true"));
      assertTrue(page.querySelector(".tok-json-null").getTextContent().equals("null"));
      assertTrue(page.querySelector(".javadoc pre code").getTextContent().contains("\\\\u4f7f"));
      assertTrue(
          page.querySelector(".javadoc pre code")
              .getTextContent()
              .contains("<img src=x onerror=alert(1)>"));
      assertEquals(0, page.querySelectorAll(".javadoc img").size());
      assertTrue(
          page.querySelectorAll(".javadoc pre code").stream()
              .anyMatch(block -> block.getTextContent().equals(malformed)));
      assertTrue(
          page.querySelectorAll(".javadoc pre code .tok-string").stream()
              .anyMatch(token -> token.getTextContent().equals("\"}\"")));
      assertTrue(
          page.querySelectorAll(".tok-sql-keyword").stream()
              .anyMatch(token -> token.getTextContent().equalsIgnoreCase("ALTER")));
      String copiedSql =
          page.querySelectorAll(".javadoc pre code").stream()
              .map(block -> block.getTextContent())
              .filter(source -> source.contains("ALTER TABLE"))
              .findFirst()
              .orElse("");
      assertEquals(sql, copiedSql);
      assertEquals(1, page.querySelectorAll(".javadoc-code").size());
    }
  }

  @Test
  void verificationLeadsWithFailureAndKeepsFiveIndependentSectionsSeparate() throws Exception {
    NarrativeStep step =
        new NarrativeStep(
            "CheckoutStage#then()V",
            "the receipt has the approved amount",
            NarrativeStepStatus.FAIL,
            1,
            List.of(
                JSON.readTree(
                    "{\"request\":{\"coupon\":\"visible-value\"},\"items\":[1,2],\"nullValue\":null}")),
            List.of(),
            "raw assertion",
            List.of(
                new ExpectedActualComparison(
                    "receipt",
                    List.of(
                        new ExpectedActualDifference(
                            "expected.receipt.total",
                            ExpectedActualDifference.Kind.CHANGED,
                            JSON.readTree("20"),
                            JSON.readTree("21"))))),
            List.of());
    NarrativeStep secondStep =
        new NarrativeStep(
            "CheckoutStage#thenProfile()V",
            "the profile keeps its recorded name",
            NarrativeStepStatus.PASS,
            2,
            List.of(),
            List.of(),
            "",
            List.of(
                new ExpectedActualComparison(
                    "profile",
                    List.of(
                        new ExpectedActualDifference(
                            "expected.profile.name",
                            ExpectedActualDifference.Kind.MISSING_EXPECTED,
                            JSON.readTree("\"member\""),
                            JSON.readTree("null")),
                        new ExpectedActualDifference(
                            "expected.profile.nickname",
                            ExpectedActualDifference.Kind.UNEXPECTED_ACTUAL,
                            JSON.readTree("null"),
                            JSON.readTree("\"\"")),
                        new ExpectedActualDifference(
                            "expected.profile.nullable",
                            ExpectedActualDifference.Kind.CHANGED,
                            JSON.readTree("null"),
                            JSON.readTree("\"\""))))),
            List.of());
    VerificationCase failed =
        new VerificationCase(
            "case-fail",
            CaseVisibility.PUBLIC,
            JSON.readTree("{\"amount\":21}"),
            JSON.readTree("{\"receipt\":{\"total\":20}}"),
            CaseResultStatus.FAIL,
            true,
            Map.of("receipt", "ASSERTED"),
            List.of(step, secondStep),
            "expected receipt did not match",
            List.of(),
            List.of());
    VerificationAcceptanceCondition ac =
        new VerificationAcceptanceCondition(
            "AC-CHECKOUT",
            "Checkout total",
            CaseResultStatus.FAIL,
            List.of(failed),
            List.of(),
            Map.of(),
            List.of(),
            List.of(),
            List.of());
    VerificationView view =
        new VerificationView(
            VerificationView.SCHEMA_VERSION,
            NOW,
            CaseResultStatus.FAIL,
            true,
            List.of(
                new EvidenceGate("CONTRACT_INTEGRITY", EvidenceVerdict.PASS, null),
                new EvidenceGate("JUNIT", EvidenceVerdict.FAIL, "The public typed row failed."),
                new EvidenceGate("REVIEWER_JUNIT", EvidenceVerdict.PASS, null),
                new EvidenceGate("EXPECTED_CONSUMPTION", EvidenceVerdict.PASS, null),
                new EvidenceGate("PROPERTY", EvidenceVerdict.NOT_APPLICABLE, null),
                new EvidenceGate(
                    "MUTATION", EvidenceVerdict.DISABLED, "Sealed policy disabled mutation.")),
            List.of(ac),
            null,
            null,
            null,
            new VerificationRunSummary("run-1", NOW.minusSeconds(3), NOW, 1, 1, 1, 1));
    view = ReportViews.withMutationAttribution(view, null);
    Path bundle = tempDir.resolve("verification");
    HtmlBundleWriter.verification(bundle, view);

    try (WebClient client = new WebClient(BrowserVersion.CHROME)) {
      client.getOptions().setThrowExceptionOnScriptError(true);
      HtmlPage page = client.getPage(bundle.resolve("index.html").toUri().toURL());
      client.waitForBackgroundJavaScript(250);

      assertEquals("Verification Report", page.getTitleText());
      assertTrue(page.asNormalizedText().contains("Verification found a problem"));
      assertTrue(
          ((HtmlElement) page.querySelector("#summary"))
              .getTextContent()
              .contains(
                  "Contract Integrity passed: the complete executable contract matches its"
                      + " Mechanical Seal."));
      assertNotNull(page.querySelector("#problems"));
      assertTrue(
          page.querySelector("#problems")
              .getTextContent()
              .contains("Verification found a problem for this AC."));
      assertNotNull(page.querySelector("#contract-integrity"));
      assertNotNull(page.querySelector("#public-acceptance"));
      assertNotNull(page.querySelector("#hidden-tests"));
      assertNotNull(page.querySelector("#property-testing"));
      assertNotNull(page.querySelector("#mutation-testing"));
      HtmlDetails technicalEvidence = (HtmlDetails) page.querySelector("#technical-evidence");
      assertTrue(technicalEvidence.getTextContent().contains("Sealed policy disabled mutation."));
      assertNotNull(page.querySelector("#ac-reader-AC-CHECKOUT[hidden]"));
      HtmlElement localControl =
          (HtmlElement) page.querySelector("#verification-AC-CHECKOUT [data-ac-toggle]");
      localControl.click();
      client.waitForBackgroundJavaScript(50);
      assertEquals("true", localControl.getAttribute("aria-expanded"));
      assertNotNull(page.querySelector("#ac-reader-AC-CHECKOUT:not([hidden])"));
      assertTrue(page.asNormalizedText().contains("Recorded comparisons"));
      assertEquals(2, page.querySelectorAll(".comparison-step").getLength());
      assertTrue(
          page.querySelector(".comparison").getTextContent().contains("CheckoutStage#then()V"));
      assertTrue(
          page.querySelector(".comparison")
              .getTextContent()
              .contains("CheckoutStage#thenProfile()V"));
      assertTrue(page.querySelector(".comparison").getTextContent().contains("member"));
      assertTrue(page.querySelector(".comparison").getTextContent().contains("Missing"));
      assertTrue(page.querySelector(".comparison").getTextContent().contains("\"\""));
      HtmlElement profileComparison =
          (HtmlElement) page.querySelectorAll(".comparison-step").get(1);
      assertEquals(
          "Missing",
          ((HtmlElement) profileComparison.querySelectorAll("tbody tr").get(0))
              .querySelectorAll("td")
              .get(2)
              .getTextContent());
      assertEquals(
          "null",
          ((HtmlElement) profileComparison.querySelectorAll("tbody tr").get(2))
              .querySelectorAll("td")
              .get(1)
              .getTextContent());
      assertEquals(
          "\"\"",
          ((HtmlElement) profileComparison.querySelectorAll("tbody tr").get(2))
              .querySelectorAll("td")
              .get(2)
              .getTextContent());
      assertEquals(
          "Complete expected result",
          page.querySelector(".complete-expected summary").getTextContent());
      assertFalse(((HtmlDetails) page.querySelector(".complete-expected")).isOpen());
      HtmlDetails stepData = (HtmlDetails) page.querySelector(".step-data details");
      assertTrue(stepData.getParentNode().getTextContent().contains("Values passed to Steps"));
      assertFalse(stepData.isOpen(), "Step data stays collapsed by default");
      assertTrue(stepData.getTextContent().contains("visible-value"));
      HtmlDetails failedCase =
          (HtmlDetails)
              page.querySelectorAll("details[data-lazy-case]").stream()
                  .filter(details ->
                      "case-fail".equals(((HtmlElement) details).getAttribute("data-case-id")))
                  .findFirst()
                  .orElseThrow();
      assertTrue(failedCase.isOpen(), "expanding an AC opens every case reader layer");
      assertFalse(((HtmlDetails) page.querySelector("#ac-technical-AC-CHECKOUT")).isOpen());
    }

    Path traditionalChineseBundle = tempDir.resolve("verification-zh-TW");
    HtmlBundleWriter.verification(traditionalChineseBundle, view, ReportLanguage.ZH_TW);
    assertEquals(
        Files.readString(bundle.resolve("data.json")),
        Files.readString(traditionalChineseBundle.resolve("data.json")));

    try (WebClient client = new WebClient(BrowserVersion.CHROME)) {
      client.getOptions().setThrowExceptionOnScriptError(true);
      HtmlPage page =
          client.getPage(traditionalChineseBundle.resolve("index.html").toUri().toURL());
      client.waitForBackgroundJavaScript(250);

      assertEquals("zh-TW", ((HtmlElement) page.querySelector("html")).getAttribute("lang"));
      assertEquals("驗證報告", page.getTitleText());
      assertTrue(page.asNormalizedText().contains("驗證發現問題"));
      assertTrue(
          ((HtmlElement) page.querySelector("#summary"))
              .getTextContent()
              .contains("契約完整性已通過：完整可執行契約符合機械封印。"));
      assertTrue(page.querySelector("#problems").getTextContent().contains("這個 AC 發現問題。"));
      ((HtmlElement) page.querySelector("#verification-AC-CHECKOUT [data-ac-toggle]")).click();
      client.waitForBackgroundJavaScript(50);
      assertEquals(
          "驗證報告篩選器",
          ((HtmlElement) page.querySelector(".filter-controls")).getAttribute("aria-label"));
      assertTrue(page.asNormalizedText().contains("公開驗收"));
      assertTrue(page.asNormalizedText().contains("未出現在比對中的規則"));
      assertTrue(page.asNormalizedText().contains("已記錄的比對結果"));
      assertTrue(page.asNormalizedText().contains("FAIL"));
      assertFalse(page.asNormalizedText().contains("交付遭拒"));
    }
  }

  @Test
  void scopedVerificationPassExplainsThatItDoesNotCoverTheCompleteContract() throws Exception {
    VerificationView scoped =
        verificationPassView(
            DeliveryScope.from(
                SelectedSpecScope.create(List.of(), List.of("AC-CHECKOUT")),
                "SELECTED_ACCEPTANCE_CONDITIONS",
                "SELECTED_ACCEPTANCE_CONDITIONS",
                "SELECTED_ACCEPTANCE_CONDITIONS",
                1,
                0));
    Path scopedEnglish = tempDir.resolve("scoped-verification-en");
    Path scopedTraditionalChinese = tempDir.resolve("scoped-verification-zh-TW");
    HtmlBundleWriter.verification(scopedEnglish, scoped);
    HtmlBundleWriter.verification(scopedTraditionalChinese, scoped, ReportLanguage.ZH_TW);

    try (WebClient client = new WebClient(BrowserVersion.CHROME)) {
      client.getOptions().setThrowExceptionOnScriptError(true);
      HtmlPage english = client.getPage(scopedEnglish.resolve("index.html").toUri().toURL());
      client.waitForBackgroundJavaScript(250);
      assertTrue(
          ((HtmlElement) english.querySelector("#summary"))
              .getTextContent()
              .contains(
                  "This PASS covers only the selected ACs; it does not mean the complete"
                      + " executable contract passed."));
      assertTrue(
          ((HtmlElement) english.querySelector("#summary"))
              .getTextContent()
              .contains("Selected by explicit AC IDs: AC-CHECKOUT."));
      assertEquals(
          "No issues to review for this run.",
          english.querySelector("#problems p").getTextContent().trim());
      assertNotNull(english.querySelector("#outline a[href='#problems']"));
      assertEquals(0, english.querySelectorAll("#problems li").size());

      HtmlPage traditionalChinese =
          client.getPage(scopedTraditionalChinese.resolve("index.html").toUri().toURL());
      client.waitForBackgroundJavaScript(250);
      assertTrue(
          ((HtmlElement) traditionalChinese.querySelector("#summary"))
              .getTextContent()
              .contains("這個 PASS 只代表選定的 AC 通過，不代表完整可執行契約通過。"));
      assertTrue(
          ((HtmlElement) traditionalChinese.querySelector("#summary"))
              .getTextContent()
              .contains("由明確 AC ID 選取：AC-CHECKOUT。"));
      assertEquals(
          "本次驗證沒有需要處理的問題。",
          traditionalChinese.querySelector("#problems p").getTextContent().trim());
      assertNotNull(traditionalChinese.querySelector("#outline a[href='#problems']"));
      assertEquals(0, traditionalChinese.querySelectorAll("#problems li").size());
    }

    VerificationView fullContract =
        verificationPassView(
            DeliveryScope.from(SelectedSpecScope.empty(), "ALL", "ALL", "FULL_CONTRACT", 1, 0));
    Path fullContractBundle = tempDir.resolve("full-contract-verification");
    Path fullContractTraditionalChinese = tempDir.resolve("full-contract-verification-zh-TW");
    HtmlBundleWriter.verification(fullContractBundle, fullContract);
    HtmlBundleWriter.verification(
        fullContractTraditionalChinese, fullContract, ReportLanguage.ZH_TW);
    try (WebClient client = new WebClient(BrowserVersion.CHROME)) {
      client.getOptions().setThrowExceptionOnScriptError(true);
      HtmlPage page = client.getPage(fullContractBundle.resolve("index.html").toUri().toURL());
      client.waitForBackgroundJavaScript(250);
      String fullScope = page.querySelector("#summary").getTextContent();
      assertFalse(fullScope.contains("This PASS covers only the selected ACs"));
      assertTrue(fullScope.contains("Full executable contract. Hidden rows: 1. Properties: 0."));
      assertFalse(fullScope.contains("Full executable contract: Full executable contract"));

      HtmlPage traditionalChinese =
          client.getPage(fullContractTraditionalChinese.resolve("index.html").toUri().toURL());
      client.waitForBackgroundJavaScript(250);
      String chineseFullScope = traditionalChinese.querySelector("#summary").getTextContent();
      assertTrue(chineseFullScope.contains("完整可執行契約。隱藏資料列：1。Property：0。"));
      assertFalse(chineseFullScope.contains("完整可執行契約：完整可執行契約"));
    }
  }

  @Test
  void emptyNeedsAttentionUsesTheRecordedVerdictInBothLanguages() throws Exception {
    VerificationView failed =
        emptyVerificationView(
            CaseResultStatus.FAIL, EvidenceVerdict.FAIL, "run-fail-without-details");
    VerificationView incomplete =
        emptyVerificationView(
            CaseResultStatus.NOT_REPORTED,
            EvidenceVerdict.INCOMPLETE,
            "run-incomplete-without-details");
    Path failedEnglish = tempDir.resolve("failed-without-details-en");
    Path failedChinese = tempDir.resolve("failed-without-details-zh-TW");
    Path incompleteEnglish = tempDir.resolve("incomplete-without-details-en");
    Path incompleteChinese = tempDir.resolve("incomplete-without-details-zh-TW");
    HtmlBundleWriter.verification(failedEnglish, failed);
    HtmlBundleWriter.verification(failedChinese, failed, ReportLanguage.ZH_TW);
    HtmlBundleWriter.verification(incompleteEnglish, incomplete);
    HtmlBundleWriter.verification(incompleteChinese, incomplete, ReportLanguage.ZH_TW);

    for (var entry :
        List.of(
            Map.entry(
                incompleteEnglish,
                "This run did not provide enough information to complete verification."),
            Map.entry(incompleteChinese, "本次執行沒有足夠資料完成驗證。"),
            Map.entry(
                failedEnglish,
                "Verification found a problem, but no individual details were recorded."),
            Map.entry(failedChinese, "本次驗證發現問題，但沒有記錄個別詳細資訊。"))) {
      try (WebClient client = new WebClient(BrowserVersion.CHROME)) {
        client.getOptions().setThrowExceptionOnScriptError(true);
        HtmlPage page = client.getPage(entry.getKey().resolve("index.html").toUri().toURL());
        client.waitForBackgroundJavaScript(250);
        assertEquals(entry.getValue(), page.querySelector("#problems p").getTextContent().trim());
        assertNotNull(page.querySelector("#outline a[href='#problems']"));
        assertEquals(0, page.querySelectorAll("#problems li, #problems a").size());
      }
    }
  }

  @Test
  void classScopedVerificationNamesTheClassAndItsAcceptanceConditions() throws Exception {
    DeliveryScope scope =
        DeliveryScope.from(
            SelectedSpecScope.forTestClass(
                "example.CheckoutAcceptanceTest", List.of("AC-CHECKOUT")),
            "SELECTED_ACCEPTANCE_CONDITIONS",
            "SELECTED_ACCEPTANCE_CONDITIONS",
            "SELECTED_ACCEPTANCE_CONDITIONS",
            0,
            0);
    Path bundle = tempDir.resolve("class-verification");
    HtmlBundleWriter.verification(bundle, verificationPassView(scope));
    assertEquals(
        "example.CheckoutAcceptanceTest",
        ReportJson.readVerification(Files.readString(bundle.resolve("data.json")))
            .deliveryScope()
            .testClass());
    try (WebClient client = new WebClient(BrowserVersion.CHROME)) {
      client.getOptions().setThrowExceptionOnScriptError(true);
      HtmlPage page = client.getPage(bundle.resolve("index.html").toUri().toURL());
      assertTrue(
          page.querySelector("#summary")
              .getTextContent()
              .contains("Java acceptance class example.CheckoutAcceptanceTest: AC-CHECKOUT."));
    }
  }

  @Test
  void verificationReadingControlsKeepEveryStatusScannableAndSupportLocalBulkModes()
      throws Exception {
    VerificationView view = readingControlsView();
    Path bundle = tempDir.resolve("reading-controls");
    HtmlBundleWriter.verification(bundle, view);

    try (WebClient client = new WebClient(BrowserVersion.CHROME)) {
      client.getOptions().setThrowExceptionOnScriptError(true);
      HtmlPage page = client.getPage(bundle.resolve("index.html").toUri().toURL());
      client.waitForBackgroundJavaScript(50);

      assertEquals(6, page.querySelectorAll(".ac-card").getLength());
      assertEquals(30, page.querySelectorAll(".safeguard-chip").getLength());
      assertTrue(page.querySelectorAll(".safeguard-chip.requires-attention").getLength() > 0);
      assertTrue(page.querySelectorAll(".safeguard-chip-reason").getLength() > 0);
      assertEquals(1, page.querySelectorAll(".contract-integrity-summary").getLength());
      HtmlElement overview =
          (HtmlElement) page.querySelector("#verification-AC-READ-FAIL .safeguard-overview");
      assertOrder(
          overview.getTextContent(),
          "Public Acceptance",
          "Hidden Tests",
          "Expected Result Check",
          "Property-Based Testing",
          "Mutation Testing");
      assertTrue(
          ((HtmlElement)
                  page.querySelector(
                      "#verification-AC-READ-FAIL .safeguard-chip.requires-attention"))
              .getTextContent()
              .contains("At least one recorded case produced a result different"));
      for (String acId : List.of("AC-READ-FAIL", "AC-READ-INCOMPLETE", "AC-READ-PASS-2")) {
        assertNotNull(page.querySelector("#ac-reader-" + acId + "[hidden]"));
        HtmlElement card = (HtmlElement) page.querySelector("#verification-" + acId);
        assertTrue(card.getTextContent().contains(acId));
        assertTrue(card.getTextContent().contains("Verification result"));
        assertEquals(
            "false",
            ((HtmlElement) card.querySelector("[data-ac-toggle]")).getAttribute("aria-expanded"));
      }
      assertEquals(0, page.querySelectorAll("[data-lazy-case][data-loaded='true']").getLength());
      assertEquals(0, page.querySelectorAll("[data-lazy-case][open]").getLength());

      HtmlElement failCard = (HtmlElement) page.querySelector("#verification-AC-READ-FAIL");
      HtmlElement failControl = (HtmlElement) failCard.querySelector("[data-ac-toggle]");
      failControl.click();
      client.waitForBackgroundJavaScript(50);
      assertEquals("true", failControl.getAttribute("aria-expanded"));
      assertEquals(failControl, page.getFocusedElement());
      assertNotNull(page.querySelector("#ac-reader-AC-READ-FAIL:not([hidden])"));
      assertEquals(2, failCard.querySelectorAll("details[data-lazy-case][open]").getLength());
      assertEquals(
          2, failCard.querySelectorAll("[data-lazy-case][data-loaded='true']").getLength());
      assertEquals(0, failCard.querySelectorAll(".ac-technical[open]").getLength());

      failControl.click();
      client.waitForBackgroundJavaScript(50);
      assertNotNull(page.querySelector("#ac-reader-AC-READ-FAIL[hidden]"));
      assertEquals("false", failControl.getAttribute("aria-expanded"));
      assertNotNull(page.querySelector("#ac-reader-AC-READ-PASS-2[hidden]"));

      HtmlElement global = (HtmlElement) page.querySelector("[data-global-reading]");
      global.click();
      assertTrue(
          ((HtmlElement) page.querySelector("[data-bulk-status]"))
              .getTextContent()
              .contains("Expanding 0 of 6"));
      global.click();
      client.waitForBackgroundJavaScript(50);
      assertTrue(
          ((HtmlElement) page.querySelector("[data-bulk-status]"))
              .getTextContent()
              .contains("Expansion stopped after 0 of 6 ACs."));
      assertEquals(global, page.getFocusedElement());
      assertEquals(0, page.querySelectorAll(".ac-card[data-expanded='true']").getLength());
      assertEquals(6, page.querySelectorAll(".ac-reader[hidden]").getLength());

      global.click();
      client.waitForBackgroundJavaScript(500);
      assertEquals("All ACs: key results only", global.getTextContent());
      assertEquals("true", global.getAttribute("aria-expanded"));
      assertEquals(global, page.getFocusedElement());
      assertEquals(6, page.querySelectorAll(".ac-card[data-expanded='true']").getLength());
      assertEquals(12, page.querySelectorAll("details[data-lazy-case][open]").getLength());
      assertEquals(0, page.querySelectorAll(".ac-technical[open]").getLength());

      global.click();
      client.waitForBackgroundJavaScript(50);
      assertEquals(6, page.querySelectorAll(".ac-reader[hidden]").getLength());
      assertEquals("Expand all ACs", global.getTextContent());
      assertEquals("false", global.getAttribute("aria-expanded"));
    }
  }

  @Test
  void verificationLinksRevealOnlyTheRequiredAncestorsAndRespectFragments() throws Exception {
    VerificationView view = readingControlsView();
    Path bundle = tempDir.resolve("reading-link-controls");
    HtmlBundleWriter.verification(bundle, view);

    try (WebClient client = new WebClient(BrowserVersion.CHROME)) {
      client.getOptions().setThrowExceptionOnScriptError(true);
      HtmlPage setup = client.getPage(bundle.resolve("index.html").toUri().toURL());
      ((HtmlElement) setup.querySelector("#verification-AC-READ-FAIL [data-ac-toggle]")).click();
      client.waitForBackgroundJavaScript(100);
      HtmlDetails setupCase =
          (HtmlDetails) setup.querySelector("details[data-case-id='AC-READ-FAIL-public']");
      assertNotNull(setupCase);
      String rawFailureId =
          ((HtmlElement) setupCase.querySelector(".raw-failure")).getAttribute("id");
      String executionId =
          ((HtmlElement) setupCase.querySelector(".execution-details")).getAttribute("id");
      String completeExpectedId =
          ((HtmlElement) setupCase.querySelector(".complete-expected")).getAttribute("id");
      HtmlPage page =
          client.getPage(bundle.resolve("index.html").toUri().toURL() + "#" + rawFailureId);
      client.waitForBackgroundJavaScript(100);

      assertNotNull(page.querySelector("#ac-reader-AC-READ-FAIL:not([hidden])"));
      assertTrue(((HtmlDetails) page.querySelector("#" + rawFailureId)).isOpen());
      HtmlDetails failedCase =
          (HtmlDetails) page.querySelector("[data-case-id='AC-READ-FAIL-public']");
      assertTrue(failedCase.isOpen());
      assertFalse(((HtmlDetails) page.querySelector("#" + completeExpectedId)).isOpen());
      assertFalse(((HtmlDetails) page.querySelector("#" + executionId)).isOpen());
      assertEquals(0, page.querySelectorAll(".ac-technical[open]").getLength());
      HtmlElement safeguardLink =
          (HtmlElement) page.querySelector("#verification-AC-READ-INCOMPLETE .safeguard-chip");
      safeguardLink.click();
      client.waitForBackgroundJavaScript(100);
      assertNotNull(page.querySelector("#ac-reader-AC-READ-INCOMPLETE:not([hidden])"));
      assertEquals(0, page.querySelectorAll(".ac-technical[open]").getLength());

      HtmlDetails hiddenCase =
          (HtmlDetails) page.querySelector("[data-case-id='AC-READ-FAIL-hidden']");
      String hiddenExecutionId =
          ((HtmlElement) hiddenCase.querySelector(".execution-details")).getAttribute("id");
      String hiddenExpectedId =
          ((HtmlElement) hiddenCase.querySelector(".complete-expected")).getAttribute("id");
      String hiddenRawFailureId =
          ((HtmlElement) hiddenCase.querySelector(".raw-failure")).getAttribute("id");
      page.executeJavaScript("window.location.hash = '#" + hiddenExecutionId + "';");
      client.waitForBackgroundJavaScript(100);
      assertTrue(((HtmlDetails) page.querySelector("#" + hiddenExecutionId)).isOpen());
      assertFalse(((HtmlDetails) page.querySelector("#" + hiddenExpectedId)).isOpen());
      assertFalse(((HtmlDetails) page.querySelector("#" + hiddenRawFailureId)).isOpen());
      assertEquals(0, page.querySelectorAll(".ac-technical[open]").getLength());

      page.executeJavaScript("window.location.hash = '#" + hiddenExpectedId + "';");
      client.waitForBackgroundJavaScript(100);
      assertTrue(((HtmlDetails) page.querySelector("#" + hiddenExpectedId)).isOpen());
      assertEquals(0, page.querySelectorAll(".ac-technical[open]").getLength());
    }
  }

  @Test
  void verificationSummaryExplainsSealMismatchWithoutPresentingAcExecutionAsFailure()
      throws Exception {
    var acceptanceCondition = mutationAcceptanceCondition("AC-CHECKOUT", "Checkout total");
    VerificationView view =
        new VerificationView(
            VerificationView.SCHEMA_VERSION,
            NOW,
            CaseResultStatus.NOT_REPORTED,
            true,
            List.of(
                new EvidenceGate(
                    "CONTRACT_INTEGRITY", EvidenceVerdict.FAIL, "The sealed contract changed."),
                new EvidenceGate("JUNIT", EvidenceVerdict.INCOMPLETE, null),
                new EvidenceGate("REVIEWER_JUNIT", EvidenceVerdict.INCOMPLETE, null),
                new EvidenceGate("EXPECTED_CONSUMPTION", EvidenceVerdict.INCOMPLETE, null),
                new EvidenceGate("PROPERTY", EvidenceVerdict.INCOMPLETE, null),
                new EvidenceGate("MUTATION", EvidenceVerdict.INCOMPLETE, null)),
            List.of(acceptanceCondition),
            null,
            null,
            null,
            new VerificationRunSummary("run-integrity", NOW, NOW, 1, 0, 0, 0));
    view = ReportViews.withMutationAttribution(view, null);

    Path englishBundle = tempDir.resolve("integrity-failure-en");
    HtmlBundleWriter.verification(englishBundle, view);
    Path traditionalChineseBundle = tempDir.resolve("integrity-failure-zh-TW");
    HtmlBundleWriter.verification(traditionalChineseBundle, view, ReportLanguage.ZH_TW);
    VerificationView unverified =
        new VerificationView(
            VerificationView.SCHEMA_VERSION,
            NOW,
            CaseResultStatus.NOT_REPORTED,
            false,
            List.of(
                new EvidenceGate(
                    "CONTRACT_INTEGRITY",
                    EvidenceVerdict.INCOMPLETE,
                    "Approval resources were unavailable."),
                new EvidenceGate("JUNIT", EvidenceVerdict.INCOMPLETE, null),
                new EvidenceGate("REVIEWER_JUNIT", EvidenceVerdict.INCOMPLETE, null),
                new EvidenceGate("EXPECTED_CONSUMPTION", EvidenceVerdict.INCOMPLETE, null),
                new EvidenceGate("PROPERTY", EvidenceVerdict.INCOMPLETE, null),
                new EvidenceGate("MUTATION", EvidenceVerdict.INCOMPLETE, null)),
            List.of(acceptanceCondition),
            null,
            null,
            null,
            new VerificationRunSummary("run-unverified", NOW, NOW, 1, 0, 0, 0));
    unverified = ReportViews.withMutationAttribution(unverified, null);
    Path unverifiedEnglishBundle = tempDir.resolve("integrity-unverified-en");
    HtmlBundleWriter.verification(unverifiedEnglishBundle, unverified);
    Path unverifiedTraditionalChineseBundle = tempDir.resolve("integrity-unverified-zh-TW");
    HtmlBundleWriter.verification(
        unverifiedTraditionalChineseBundle, unverified, ReportLanguage.ZH_TW);

    try (WebClient client = new WebClient(BrowserVersion.CHROME)) {
      client.getOptions().setThrowExceptionOnScriptError(true);
      HtmlPage page = client.getPage(englishBundle.resolve("index.html").toUri().toURL());
      client.waitForBackgroundJavaScript(250);

      assertTrue(
          ((HtmlElement) page.querySelector("#summary"))
              .getTextContent()
              .contains(
                  "The current contract does not match its Mechanical Seal, so JUnit did not"
                      + " run."));
      assertEquals(
          "The current contract does not match its Mechanical Seal, so JUnit did not run. Review"
              + " the approved contract and verification policy. Check protected query files if"
              + " relevant.",
          page.querySelector(".contract-integrity-summary strong").getTextContent());
      assertTrue(
          page.querySelector("#summary")
              .getTextContent()
              .contains("Check protected query files if relevant."));
      assertTrue(page.querySelector("#all-acs").getTextContent().contains("JUnit did not run"));
      assertEquals(0, page.querySelectorAll(".ac-card").getLength());
    }

    try (WebClient client = new WebClient(BrowserVersion.CHROME)) {
      client.getOptions().setThrowExceptionOnScriptError(true);
      HtmlPage page =
          client.getPage(traditionalChineseBundle.resolve("index.html").toUri().toURL());
      client.waitForBackgroundJavaScript(250);

      assertTrue(
          ((HtmlElement) page.querySelector("#summary"))
              .getTextContent()
              .contains("目前契約與機械封印不符，因此 JUnit 未執行。"));
      assertEquals(
          "目前契約與機械封印不符，因此 JUnit 未執行。請檢查已核准的契約與驗證政策。如涉及查詢檔，請檢查受保護的查詢檔。",
          page.querySelector(".contract-integrity-summary strong").getTextContent());
      assertTrue(page.querySelector("#summary").getTextContent().contains("如涉及查詢檔"));
      assertTrue(page.querySelector("#all-acs").getTextContent().contains("JUnit 未執行"));
      assertEquals(0, page.querySelectorAll(".ac-card").getLength());
    }

    for (var entry :
        List.of(
            new Object[] {
              unverifiedEnglishBundle,
              "This run could not verify the contract against its Mechanical Seal, so JUnit did not"
                  + " run."
            },
            new Object[] {unverifiedTraditionalChineseBundle, "本次無法核對契約與機械封印，因此 JUnit 未執行。"})) {
      try (WebClient client = new WebClient(BrowserVersion.CHROME)) {
        client.getOptions().setThrowExceptionOnScriptError(true);
        HtmlPage page = client.getPage(((Path) entry[0]).resolve("index.html").toUri().toURL());
        client.waitForBackgroundJavaScript(250);
        assertTrue(page.querySelector("#summary").getTextContent().contains((String) entry[1]));
        assertEquals(
            ((Path) entry[0]).equals(unverifiedEnglishBundle)
                ? "This run could not verify the contract against its Mechanical Seal, so JUnit did"
                    + " not run. Check the seal and required resources, then review the contract"
                    + " and verification policy. If test query files are used, check that each"
                    + " file has only one readable source at test runtime."
                : "本次無法核對契約與機械封印，因此 JUnit"
                    + " 未執行。請檢查封印與必要資源，再確認契約和驗證政策。若有測試查詢檔，請確認每份檔案在測試執行時都只有一個可讀來源。",
            page.querySelector(".contract-integrity-summary strong").getTextContent());
        assertTrue(
            page.querySelector("#all-acs")
                .getTextContent()
                .contains(
                    ((Path) entry[0]).equals(unverifiedEnglishBundle)
                        ? "JUnit did not run"
                        : "JUnit 未執行"));
        assertEquals(0, page.querySelectorAll(".ac-card").getLength());
      }
    }
  }

  @Test
  void verificationPresentsAcFirstPlainLanguageMutationResultsAndKeepsPitDetailsCollapsed()
      throws Exception {
    String mutator = ToppleCatManagedMutationProfile.operatorIds().getFirst();
    PitMutationEvidence killed =
        new PitMutationEvidence(
            true,
            "KILLED",
            "example.Production",
            "Production.java",
            "discountedTotal",
            "(I)I",
            12,
            0,
            0,
            mutator,
            "Replaced integer addition with subtraction",
            List.of("example.MeetsAcceptance#matches()V", "example.BelowAcceptance#matches()V"),
            List.of("example.BelowAcceptance#matches()V"),
            List.of("example.MeetsAcceptance#matches()V"),
            List.of("AC-MEETS", "AC-BELOW"),
            List.of("AC-BELOW"),
            "return subtotal + 10;");
    PitMutationEvidence survived =
        new PitMutationEvidence(
            false,
            "SURVIVED",
            "example.Production",
            "Production.java",
            "discountedTotal",
            "(I)I",
            18,
            0,
            1,
            mutator,
            "change/" + "very-long-technical-identifier/".repeat(18),
            List.of("example.MeetsAcceptance#matches()V"),
            List.of(),
            List.of("example.MeetsAcceptance#matches()V"),
            List.of("AC-MEETS"),
            List.of(),
            "return subtotal - 10;");
    PitMutationEvidence detected =
        new PitMutationEvidence(
            true,
            "KILLED",
            "example.Production",
            "Production.java",
            "discountedTotal",
            "(I)I",
            14,
            0,
            2,
            mutator,
            "Replaced integer subtraction with addition",
            List.of("example.MeetsAcceptance#matches()V"),
            List.of("example.MeetsAcceptance#matches()V"),
            List.of(),
            List.of("AC-MEETS"),
            List.of("AC-MEETS"),
            "return subtotal - 10;");
    PitMutationAttribution attribution =
        new PitMutationAttribution(
            ToppleCatManagedMutationProfile.PIT_VERSION,
            ToppleCatManagedMutationProfile.PROFILE_ID,
            ToppleCatManagedMutationProfile.operatorIds(),
            10,
            10,
            0,
            List.of(
                new PitOutcomeCount("KILLED", true, 9), new PitOutcomeCount("SURVIVED", false, 1)),
            List.of(),
            List.of(),
            List.of(
                new PitMutationAssessment(
                    "AC-MEETS",
                    List.of("example.MeetsAcceptance#matches()V"),
                    10,
                    8,
                    List.of(
                        new PitOutcomeCount("KILLED", true, 9),
                        new PitOutcomeCount("SURVIVED", false, 1)),
                    false),
                new PitMutationAssessment(
                    "AC-BELOW",
                    List.of("example.BelowAcceptance#matches()V"),
                    1,
                    1,
                    List.of(new PitOutcomeCount("KILLED", true, 1)),
                    false)),
            List.of(
                killed, survived, detected, detected, detected, detected, detected, detected,
                detected, detected));
    VerificationView view =
        new VerificationView(
            VerificationView.SCHEMA_VERSION,
            NOW,
            CaseResultStatus.PASS,
            true,
            List.of(
                new EvidenceGate("CONTRACT_INTEGRITY", EvidenceVerdict.PASS, null),
                new EvidenceGate("JUNIT", EvidenceVerdict.PASS, null),
                new EvidenceGate("REVIEWER_JUNIT", EvidenceVerdict.PASS, null),
                new EvidenceGate("EXPECTED_CONSUMPTION", EvidenceVerdict.PASS, null),
                new EvidenceGate("PROPERTY", EvidenceVerdict.NOT_APPLICABLE, null),
                new EvidenceGate(
                    "MUTATION",
                    EvidenceVerdict.FAIL,
                    "One selected AC did not detect every attributed alteration.")),
            List.of(
                mutationAcceptanceCondition("AC-MEETS", "Meets its requirement"),
                mutationAcceptanceCondition("AC-BELOW", "Misses its requirement"),
                mutationAcceptanceCondition("AC-NO-DATA", "Has no Mutation result")),
            null,
            attribution,
            null,
            new VerificationRunSummary("run-mutation", NOW, NOW, 1, 0, 0, 0));
    view = ReportViews.withMutationAttribution(view, attribution);
    Path bundle = tempDir.resolve("mutation-verification");
    HtmlBundleWriter.verification(bundle, view);

    try (WebClient client = new WebClient(BrowserVersion.CHROME)) {
      client.getOptions().setThrowExceptionOnScriptError(true);
      HtmlPage page = client.getPage(bundle.resolve("index.html").toUri().toURL());
      client.waitForBackgroundJavaScript(250);

      assertTrue(
          page.querySelector(".mutation-reader-summary [role=region][tabindex=\"0\"]") != null);
      assertEquals(4, page.querySelectorAll(".mutation-reader-summary tbody tr").getLength());
      assertTrue(
          page.querySelector(".mutation-reader-summary")
              .getTextContent()
              .contains("PIT recorded 10 changes."));
      assertTrue(
          page.querySelector(".mutation-reader-summary")
              .getTextContent()
              .contains("The same change can appear under several rules."));
      assertTrue(
          page.querySelector(".mutation-reader-summary thead")
              .getTextContent()
              .contains("Missed by at least one rule"));
      assertEquals(
          "Missed",
          page.querySelector(
                  ".mutation-reader-summary th:last-child .short-label[aria-hidden=true]")
              .getTextContent());

      HtmlElement meetsControl =
          (HtmlElement) page.querySelector("#verification-AC-MEETS [data-ac-toggle]");
      meetsControl.click();
      client.waitForBackgroundJavaScript(50);
      String text = page.asNormalizedText();
      assertTrue(
          text.contains(
              "Mutation Testing evaluates whether the public acceptance can detect simulated faults"
                  + " in production code."));
      assertTrue(text.contains("This AC was assessed against 10"));
      assertTrue(text.contains("8 detected, 2 undetected."));
      HtmlElement meets = (HtmlElement) page.querySelector("#verification-AC-MEETS");
      Map.of(
              "mutationTesting",
                  "A missed change does not prove the original production code is wrong.",
              "attributedChanges", "Only simulated changes exactly associated",
              "undetectedMutation", "This record has no exact detection by this AC.",
              "originalSourceLine", "not necessarily the changed program text",
              "descriptor", "A JVM method signature used for exact technical location.")
          .forEach((key, description) -> {
            HtmlElement wrapper =
                (HtmlElement) meets.querySelector("[data-info-key='" + key + "']");
            assertNotNull(wrapper, "missing information control for " + key);
            assertNotNull(wrapper.querySelector("[data-info-button]"));
            assertTrue(
                ((HtmlElement) wrapper.querySelector("[data-info-popover]"))
                    .getTextContent()
                    .contains(description));
          });
      HtmlElement mutationInfo =
          (HtmlElement) meets.querySelector("[data-info-key='mutationTesting']");
      HtmlElement mutationInfoButton =
          (HtmlElement) mutationInfo.querySelector("[data-info-button]");
      HtmlElement mutationInfoPopover =
          (HtmlElement) mutationInfo.querySelector("[data-info-popover]");
      assertEquals("More about Mutation Testing", mutationInfoButton.getAttribute("aria-label"));
      assertEquals(
          mutationInfoPopover.getAttribute("id"), mutationInfoButton.getAttribute("aria-controls"));
      assertEquals(
          mutationInfoPopover.getAttribute("id"),
          mutationInfoButton.getAttribute("aria-describedby"));
      assertEquals("tooltip", mutationInfoPopover.getAttribute("role"));
      assertEquals("false", mutationInfoButton.getAttribute("aria-expanded"));
      assertNotNull(meets.querySelector(".ac-result"), "the key result remains visible");

      HtmlElement attributedInfoButton =
          (HtmlElement)
              meets.querySelector("[data-info-key='attributedChanges'] [data-info-button]");
      attributedInfoButton.click();
      client.waitForBackgroundJavaScript(25);
      assertEquals("true", attributedInfoButton.getAttribute("aria-expanded"));
      assertTrue(
          ((HtmlElement)
                  meets.querySelector("[data-info-key='attributedChanges'] [data-info-popover]"))
              .getTextContent()
              .contains("Only simulated changes exactly associated"));
      HtmlElement undetectedInfoButton =
          (HtmlElement)
              meets.querySelector("[data-info-key='undetectedMutation'] [data-info-button]");
      undetectedInfoButton.click();
      client.waitForBackgroundJavaScript(25);
      assertEquals("false", attributedInfoButton.getAttribute("aria-expanded"));
      assertEquals("true", undetectedInfoButton.getAttribute("aria-expanded"));
      assertEquals(1, meets.querySelectorAll("[data-info-popover]:not([hidden])").getLength());
      page.executeJavaScript(
          "document.dispatchEvent(new KeyboardEvent('keydown', {key: 'Escape', bubbles: true}));");
      client.waitForBackgroundJavaScript(25);
      assertEquals("false", undetectedInfoButton.getAttribute("aria-expanded"));
      attributedInfoButton.click();
      page.executeJavaScript("document.body.click();");
      client.waitForBackgroundJavaScript(25);
      assertEquals("false", attributedInfoButton.getAttribute("aria-expanded"));
      page.executeJavaScript(
          "document.querySelector(\"#verification-AC-MEETS [data-info-key='mutationTesting']"
              + " [data-info-button]\").focus();");
      client.waitForBackgroundJavaScript(25);
      assertEquals("true", mutationInfoButton.getAttribute("aria-expanded"));
      page.executeJavaScript(
          "document.querySelector(\"#verification-AC-MEETS"
              + " [data-info-key='mutationTesting']\").dispatchEvent(new Event('mouseenter',"
              + " {bubbles: true}));");
      assertEquals("true", mutationInfoButton.getAttribute("aria-expanded"));
      assertEquals(
          0,
          page.querySelectorAll("#verification-AC-BELOW [data-lazy-case][data-loaded='true']")
              .getLength());
      assertFalse(((HtmlDetails) page.querySelector("#mutation-technical-details")).isOpen());
      HtmlElement noData = (HtmlElement) page.querySelector("#verification-AC-NO-DATA");
      ((HtmlElement) noData.querySelector("[data-ac-toggle]")).click();
      assertTrue(
          noData
              .getTextContent()
              .contains("No mutation was exactly attributed to this AC in the current run."));
      assertTrue(meets.getTextContent().contains("Public Acceptance"));
      assertTrue(meets.getTextContent().contains("Hidden Tests"));
      assertTrue(meets.getTextContent().contains("Mutation Testing"));
      assertEquals(2, meets.querySelectorAll(".undetected-mutation").getLength());
      assertTrue(meets.getTextContent().contains("The operator changed from + to -."));
      assertTrue(
          meets
              .getTextContent()
              .contains("ToppleCat cannot safely state an exact before/after replacement"));
      assertTrue(meets.getTextContent().contains("Production.java"));
      assertTrue(meets.getTextContent().contains("Line: 12"));
      assertTrue(
          meets
              .getTextContent()
              .contains(
                  "PIT reported KILLED. Another rule detected the change. This rule missed it."));
      assertTrue(meets.getTextContent().contains("PIT reported SURVIVED"));
      assertTrue(meets.getTextContent().contains("very-long-technical-identifier/".repeat(18)));
      assertFalse(meets.getTextContent().contains("still passed"));
      assertTrue(meets.getTextContent().contains("PIT status"));
      HtmlElement below = (HtmlElement) page.querySelector("#verification-AC-BELOW");
      assertTrue(below.getTextContent().contains("This AC was assessed against 1"));
      assertTrue(below.getTextContent().contains("1 detected, 0 undetected."));
      assertEquals(0, below.querySelectorAll(".undetected-mutation").getLength());
      HtmlDetails technicalDetails =
          (HtmlDetails) page.querySelector("#mutation-technical-details");
      assertFalse(technicalDetails.isOpen(), "PIT evidence stays collapsed by default");
      assertTrue(technicalDetails.getTextContent().contains("KILLED"));
      assertTrue(technicalDetails.getTextContent().contains("SURVIVED"));
      assertTrue(
          technicalDetails.getTextContent().contains("Replaced integer addition with subtraction"));
    }

    try (WebClient client = new WebClient(BrowserVersion.CHROME)) {
      client.getOptions().setThrowExceptionOnScriptError(true);
      client.getOptions().setScreenWidth(360);
      client.getOptions().setScreenHeight(800);
      HtmlPage page = client.getPage(bundle.resolve("index.html").toUri().toURL());
      client.waitForBackgroundJavaScript(250);
      ((HtmlElement) page.querySelector("#verification-AC-MEETS [data-ac-toggle]")).click();
      HtmlElement infoButton =
          (HtmlElement)
              page.querySelector(
                  "#verification-AC-MEETS [data-info-key='mutationTesting'] [data-info-button]");
      infoButton.click();
      client.waitForBackgroundJavaScript(50);
      assertTrue(
          ((HtmlElement)
                  page.querySelector(
                      "#verification-AC-MEETS [data-info-key='mutationTesting']"
                          + " [data-info-popover]"))
              .getTextContent()
              .contains("ToppleCat temporarily simulates"));
      assertFalse(
          (Boolean)
              page.executeJavaScript("document.documentElement.scrollWidth > window.innerWidth")
                  .getJavaScriptResult(),
          "the pinned explanation must not create horizontal overflow on a narrow viewport");
      String reportCss = Files.readString(bundle.resolve("assets/report.css"));
      assertTrue(
          reportCss.contains("width: 30rem; max-width: calc(100vw - 2rem);"),
          "the generated report must use a readable desktop width with narrow-viewport margins");
    }

    String englishData = Files.readString(bundle.resolve("data.json"));
    VerificationView recorded = ReportJson.readVerification(englishData);
    assertEquals(view, recorded);
    assertFalse(englishData.contains("detectionRate"));
    assertFalse(englishData.contains("sealedThreshold"));
    assertEquals("KILLED", recorded.mutationAttribution().mutations().getFirst().status());

    Path traditionalChineseBundle = tempDir.resolve("mutation-verification-zh-TW");
    HtmlBundleWriter.verification(traditionalChineseBundle, view, ReportLanguage.ZH_TW);
    assertEquals(englishData, Files.readString(traditionalChineseBundle.resolve("data.json")));

    try (WebClient client = new WebClient(BrowserVersion.CHROME)) {
      client.getOptions().setThrowExceptionOnScriptError(true);
      HtmlPage page =
          client.getPage(traditionalChineseBundle.resolve("index.html").toUri().toURL());
      client.waitForBackgroundJavaScript(250);

      ((HtmlElement) page.querySelector("#verification-AC-MEETS [data-ac-toggle]")).click();
      client.waitForBackgroundJavaScript(50);
      String text = page.asNormalizedText();
      assertTrue(text.contains("PIT 共記錄 10 項變更"));
      assertEquals(4, page.querySelectorAll(".mutation-reader-summary tbody tr").getLength());
      assertTrue(
          page.querySelector(".mutation-reader-summary thead")
              .getTextContent()
              .contains("至少一條規則未偵測"));
      assertEquals(
          "未偵測",
          page.querySelector(
                  ".mutation-reader-summary th:last-child .short-label[aria-hidden=true]")
              .getTextContent());
      assertTrue(text.contains("突變測試用於評估公開驗收能否辨識正式程式中的模擬錯誤。"));
      assertTrue(text.contains("這個 AC 共評估 10 個"));
      assertTrue(text.contains("偵測到 8 個，未偵測到 2 個。"));
      HtmlElement traditionalInfoButton =
          (HtmlElement)
              page.querySelector(
                  "#verification-AC-MEETS [data-info-key='mutationTesting'] [data-info-button]");
      assertEquals("更多關於突變測試", traditionalInfoButton.getAttribute("aria-label"));
      traditionalInfoButton.click();
      client.waitForBackgroundJavaScript(25);
      assertTrue(
          ((HtmlElement)
                  page.querySelector(
                      "#verification-AC-MEETS [data-info-key='mutationTesting']"
                          + " [data-info-popover]"))
              .getTextContent()
              .contains("ToppleCat 會暫時模擬正式程式的小幅改動"));
      assertTrue(page.asNormalizedText().contains("描述子"));
      Map.of(
              "attributedChanges", "這裡只計入精確關聯到這個 AC 公開驗收方法的模擬改動。",
              "undetectedMutation", "這筆紀錄沒有被這個 AC 精確偵測；",
              "originalSourceLine", "不一定是改動後的程式文字。",
              "descriptor", "用於精確技術定位的 JVM 方法簽名。")
          .forEach((key, description) ->
              assertTrue(
                  ((HtmlElement)
                          page.querySelector(
                              "#verification-AC-MEETS [data-info-key='"
                                  + key
                                  + "'] [data-info-popover]"))
                      .getTextContent()
                      .contains(description)));
      HtmlElement below = (HtmlElement) page.querySelector("#verification-AC-BELOW");
      assertTrue(below.getTextContent().contains("這個 AC 共評估 1 個"));
      assertTrue(below.getTextContent().contains("偵測到 1 個，未偵測到 0 個。"));
      assertEquals(0, below.querySelectorAll(".undetected-mutation").getLength());
      HtmlElement noData = (HtmlElement) page.querySelector("#verification-AC-NO-DATA");
      ((HtmlElement) noData.querySelector("[data-ac-toggle]")).click();
      assertTrue(noData.getTextContent().contains("本次執行沒有突變被精確歸因到這個 AC。"));
      HtmlDetails technicalDetails =
          (HtmlDetails) page.querySelector("#mutation-technical-details");
      assertFalse(technicalDetails.isOpen(), "技術細節預設維持收合");
      assertTrue(technicalDetails.getTextContent().contains("KILLED"));
      assertTrue(technicalDetails.getTextContent().contains("SURVIVED"));
      assertTrue(technicalDetails.getTextContent().contains("Production.java"));
      assertTrue(technicalDetails.getTextContent().contains("AC-BELOW"));
    }
  }

  @Test
  void verificationKeepsEveryAcReadableWhenSeveralIndependentSafeguardsFindProblems()
      throws Exception {
    VerificationView view =
        new VerificationView(
            VerificationView.SCHEMA_VERSION,
            NOW,
            CaseResultStatus.FAIL,
            true,
            List.of(
                new EvidenceGate("CONTRACT_INTEGRITY", EvidenceVerdict.PASS, null),
                new EvidenceGate("JUNIT", EvidenceVerdict.FAIL, "One public example failed."),
                new EvidenceGate(
                    "REVIEWER_JUNIT", EvidenceVerdict.FAIL, "One reviewer example failed."),
                new EvidenceGate(
                    "EXPECTED_CONSUMPTION",
                    EvidenceVerdict.FAIL,
                    "One expected result was not compared."),
                new EvidenceGate(
                    "PROPERTY", EvidenceVerdict.FAIL, "One Property found a counterexample."),
                new EvidenceGate(
                    "MUTATION",
                    EvidenceVerdict.NOT_APPLICABLE,
                    "Mutation Testing is unavailable for this fixture.")),
            List.of(
                multiFailureAc(
                    "AC-PUBLIC",
                    "Reject an invalid public checkout",
                    CaseResultStatus.FAIL,
                    "ASSERTED",
                    true,
                    false),
                multiFailureAc(
                    "AC-HIDDEN",
                    "Reject the reviewer checkout boundary",
                    CaseResultStatus.PASS,
                    "ASSERTED",
                    false,
                    true),
                multiFailureAc(
                    "AC-EXPECTED",
                    "Compare the complete receipt",
                    CaseResultStatus.PASS,
                    "READ",
                    false,
                    false),
                multiFailureAc(
                    "AC-PROPERTY",
                    "Keep the payable total valid",
                    CaseResultStatus.PASS,
                    "ASSERTED",
                    false,
                    false),
                multiFailureAc(
                    "AC-CONTROL-ONE",
                    "Keep the first control checkout",
                    CaseResultStatus.PASS,
                    "ASSERTED",
                    false,
                    false),
                multiFailureAc(
                    "AC-CONTROL-TWO",
                    "Keep the second control checkout",
                    CaseResultStatus.PASS,
                    "ASSERTED",
                    false,
                    false)),
            DeliveryScope.from(
                SelectedSpecScope.forTestClass(
                    "example.CheckoutAcceptanceTest",
                    List.of(
                        "AC-CONTROL-ONE",
                        "AC-CONTROL-TWO",
                        "AC-EXPECTED",
                        "AC-HIDDEN",
                        "AC-PROPERTY",
                        "AC-PUBLIC")),
                "enabled",
                "enabled",
                "enabled",
                6,
                1),
            null,
            null,
            null);
    view =
        ReportViews.withVerificationProperties(
            view,
            Map.of(
                "AC-PROPERTY",
                List.of(
                    new VerificationProperty(
                        "Generated legal carts never have a negative payable total",
                        "CheckoutProperties#payableTotalIsNonNegative(PropertyTrials)",
                        "FAIL",
                        200,
                        12,
                        0,
                        12,
                        1,
                        List.of(),
                        1L,
                        true,
                        "replay-token",
                        new VerificationCounterexample("{\"cart\":\"large\"}", List.of()),
                        new VerificationCounterexample("{\"cart\":\"minimal\"}", List.of(0)),
                        1,
                        true,
                        List.of(new VerificationDiscardedInput("{\"cart\":\"discarded\"}")),
                        null))));
    view = ReportViews.withMutationAttribution(view, null);

    Path bundle = tempDir.resolve("multi-failure-verification");
    HtmlBundleWriter.verification(bundle, view);

    try (WebClient client = new WebClient(BrowserVersion.CHROME)) {
      client.getOptions().setThrowExceptionOnScriptError(true);
      HtmlPage page = client.getPage(bundle.resolve("index.html").toUri().toURL());
      client.waitForBackgroundJavaScript(250);

      assertEquals(6, page.querySelectorAll(".ac-card").getLength());
      assertTrue(
          ((HtmlElement) page.querySelector("#all-acs"))
              .getAttribute("class")
              .contains("verification-workspace"));
      String problemLinks = page.querySelector("#problems").getTextContent();
      assertTrue(problemLinks.contains("AC-PUBLIC"));
      assertTrue(problemLinks.contains("AC-HIDDEN"));
      assertTrue(problemLinks.contains("AC-EXPECTED"));
      assertTrue(problemLinks.contains("AC-PROPERTY"));
      assertFalse(problemLinks.contains("AC-CONTROL-ONE"));
      assertFalse(problemLinks.contains("AC-CONTROL-TWO"));
      assertNotNull(page.querySelector("#problems a[href='#verification-AC-PUBLIC']"));
      assertNotNull(page.querySelector("#problems a[href='#verification-AC-HIDDEN']"));
      assertNotNull(page.querySelector("#problems a[href='#verification-AC-EXPECTED']"));
      assertNotNull(page.querySelector("#problems a[href='#verification-AC-PROPERTY']"));

      for (String acId :
          List.of(
              "AC-PUBLIC",
              "AC-HIDDEN",
              "AC-EXPECTED",
              "AC-PROPERTY",
              "AC-CONTROL-ONE",
              "AC-CONTROL-TWO")) {
        assertOrder(
            ((HtmlElement) page.querySelector("#verification-" + acId)).getTextContent(),
            "Public Acceptance",
            "Hidden Tests",
            "Expected Result Check",
            "Property-Based Testing",
            "Mutation Testing");
      }

      HtmlElement affected = (HtmlElement) page.querySelector("#verification-AC-PROPERTY");
      String safeguardOrder = affected.getTextContent();
      assertTrue(
          safeguardOrder.contains("Generated legal carts never have a negative payable total"));
      assertTrue(safeguardOrder.contains("12 of 200 requested generated inputs completed"));
      assertTrue(safeguardOrder.contains("discarded inputs: 1"));
      assertTrue(
          safeguardOrder.contains(
              "A generated input violated this Property, so this check stopped early."));
      assertTrue(
          ((HtmlElement) page.querySelector("#verification-AC-CONTROL-ONE"))
              .getAttribute("class")
              .contains("PASS"));
      assertTrue(
          ((HtmlElement) page.querySelector("#verification-AC-CONTROL-TWO"))
              .getAttribute("class")
              .contains("PASS"));
    }

    Path traditionalChineseBundle = tempDir.resolve("multi-failure-verification-zh-TW");
    HtmlBundleWriter.verification(traditionalChineseBundle, view, ReportLanguage.ZH_TW);
    try (WebClient client = new WebClient(BrowserVersion.CHROME)) {
      client.getOptions().setThrowExceptionOnScriptError(true);
      HtmlPage page =
          client.getPage(traditionalChineseBundle.resolve("index.html").toUri().toURL());
      client.waitForBackgroundJavaScript(250);

      assertEquals("zh-TW", ((HtmlElement) page.querySelector("html")).getAttribute("lang"));
      assertEquals("驗證報告", page.getTitleText());
      assertTrue(page.asNormalizedText().contains("所有 AC"));
      assertTrue(page.asNormalizedText().contains("Keep the first control checkout"));
    }
  }

  @Test
  void verificationMarksMutationEvidenceUnavailableWhenPublicAcceptanceHasNoReliableBaseline()
      throws Exception {
    String mutator = ToppleCatManagedMutationProfile.operatorIds().getFirst();
    PitMutationAttribution attribution =
        new PitMutationAttribution(
            ToppleCatManagedMutationProfile.PIT_VERSION,
            ToppleCatManagedMutationProfile.PROFILE_ID,
            ToppleCatManagedMutationProfile.operatorIds(),
            1,
            1,
            0,
            List.of(new PitOutcomeCount("SURVIVED", false, 1)),
            List.of(),
            List.of(),
            List.of(
                new PitMutationAssessment(
                    "AC-BASELINE",
                    List.of("example.CheckoutAcceptance#checks()V"),
                    1,
                    0,
                    List.of(),
                    false)),
            List.of(
                new PitMutationEvidence(
                    false,
                    "SURVIVED",
                    "example.CheckoutService",
                    "CheckoutService.java",
                    "total",
                    "(I)I",
                    21,
                    0,
                    0,
                    mutator,
                    "Replaced integer addition with subtraction",
                    List.of("example.CheckoutAcceptance#checks()V"),
                    List.of(),
                    List.of("example.CheckoutAcceptance#checks()V"),
                    List.of("AC-BASELINE"),
                    List.of(),
                    "return subtotal + tax;")));
    VerificationView view =
        new VerificationView(
            VerificationView.SCHEMA_VERSION,
            NOW,
            CaseResultStatus.FAIL,
            true,
            List.of(
                new EvidenceGate("CONTRACT_INTEGRITY", EvidenceVerdict.PASS, null),
                new EvidenceGate("JUNIT", EvidenceVerdict.FAIL, "A public example failed."),
                new EvidenceGate("REVIEWER_JUNIT", EvidenceVerdict.PASS, null),
                new EvidenceGate("EXPECTED_CONSUMPTION", EvidenceVerdict.PASS, null),
                new EvidenceGate("PROPERTY", EvidenceVerdict.NOT_APPLICABLE, null),
                new EvidenceGate(
                    "MUTATION",
                    EvidenceVerdict.INCOMPLETE,
                    "Mutation Testing could not establish a reliable baseline because public"
                        + " acceptance found a problem in this run.")),
            List.of(mutationAcceptanceCondition("AC-BASELINE", "Calculate the checkout total")),
            null,
            attribution,
            null,
            null);
    view = ReportViews.withMutationAttribution(view, attribution);

    assertEquals(
        EvidenceVerdict.INCOMPLETE,
        view.acceptanceConditions().getFirst().safeguards().stream()
            .filter(safeguard -> safeguard.name().equals("MUTATION_TESTING"))
            .findFirst()
            .orElseThrow()
            .verdict());

    Path bundle = tempDir.resolve("mutation-baseline-unavailable");
    HtmlBundleWriter.verification(bundle, view);
    try (WebClient client = new WebClient(BrowserVersion.CHROME)) {
      client.getOptions().setThrowExceptionOnScriptError(true);
      HtmlPage page = client.getPage(bundle.resolve("index.html").toUri().toURL());
      client.waitForBackgroundJavaScript(250);

      HtmlElement card = (HtmlElement) page.querySelector("#verification-AC-BASELINE");
      assertTrue(card.getTextContent().contains("Unable to assess"));
      assertTrue(
          card.getTextContent()
              .contains("Public Acceptance did not provide a passing run baseline"));
      assertTrue(card.getTextContent().contains("Mutation Testing could not assess this AC"));
      assertFalse(
          card.getTextContent().contains("This AC was assessed against 1 attributed changes"));
      HtmlDetails technical = (HtmlDetails) page.querySelector("#mutation-technical-details");
      assertFalse(technical.isOpen());
      assertTrue(technical.getTextContent().contains("SURVIVED"));
      assertTrue(technical.getTextContent().contains("Replaced integer addition with subtraction"));
    }
  }

  private VerificationView emptyVerificationView(
      CaseResultStatus verdict, EvidenceVerdict junitVerdict, String runId) {
    return new VerificationView(
        VerificationView.SCHEMA_VERSION,
        NOW,
        verdict,
        true,
        List.of(
            new EvidenceGate("CONTRACT_INTEGRITY", EvidenceVerdict.PASS, null),
            new EvidenceGate("JUNIT", junitVerdict, null)),
        List.of(),
        null,
        null,
        null,
        new VerificationRunSummary(runId, NOW, NOW, 0, 0, 0, 0));
  }

  private VerificationView verificationPassView(DeliveryScope deliveryScope) throws Exception {
    VerificationView view =
        new VerificationView(
            VerificationView.SCHEMA_VERSION,
            NOW,
            CaseResultStatus.PASS,
            true,
            List.of(
                new EvidenceGate("CONTRACT_INTEGRITY", EvidenceVerdict.PASS, null),
                new EvidenceGate("JUNIT", EvidenceVerdict.PASS, null),
                new EvidenceGate("REVIEWER_JUNIT", EvidenceVerdict.PASS, null),
                new EvidenceGate("EXPECTED_CONSUMPTION", EvidenceVerdict.PASS, null),
                new EvidenceGate("PROPERTY", EvidenceVerdict.NOT_APPLICABLE, null),
                new EvidenceGate("MUTATION", EvidenceVerdict.NOT_APPLICABLE, null)),
            List.of(mutationAcceptanceCondition("AC-CHECKOUT", "Checkout total")),
            deliveryScope,
            null,
            null,
            new VerificationRunSummary("run-scoped", NOW, NOW, 1, 0, 0, 0));
    return ReportViews.withMutationAttribution(view, null);
  }

  private VerificationView readingControlsView() throws Exception {
    Map<String, String> titles = new LinkedHashMap<>();
    List<ToppleCaseData> cases = new ArrayList<>();
    Map<String, ReportViews.CaseExecution> executions = new LinkedHashMap<>();
    for (int index = 0; index < 6; index++) {
      String acId =
          index == 0 ? "AC-READ-FAIL" : index == 1 ? "AC-READ-INCOMPLETE" : "AC-READ-PASS-" + index;
      titles.put(acId, "Read " + acId);
      for (CaseVisibility visibility : List.of(CaseVisibility.PUBLIC, CaseVisibility.HIDDEN)) {
        String caseId = acId + (visibility == CaseVisibility.PUBLIC ? "-public" : "-hidden");
        CaseResultStatus status =
            index == 0 && visibility == CaseVisibility.PUBLIC
                ? CaseResultStatus.FAIL
                : index == 1 ? CaseResultStatus.NOT_REPORTED : CaseResultStatus.PASS;
        cases.add(
            new ToppleCaseData(
                caseId,
                acId,
                visibility,
                JSON.readTree("{\"input\":\"" + caseId + "\"}"),
                JSON.readTree("{\"result\":true}"),
                Path.of("reading-controls.json")));
        executions.put(
            caseId,
            new ReportViews.CaseExecution(
                status,
                status == CaseResultStatus.FAIL ? "The public example found a problem." : null,
                List.of(),
                status != CaseResultStatus.NOT_REPORTED,
                status == CaseResultStatus.NOT_REPORTED ? Map.of() : Map.of("result", "ASSERTED")));
      }
    }
    VerificationView view =
        ReportViews.verification(
            titles,
            cases,
            executions,
            true,
            List.of(
                new EvidenceGate("CONTRACT_INTEGRITY", EvidenceVerdict.PASS, null),
                new EvidenceGate("JUNIT", EvidenceVerdict.PASS, null),
                new EvidenceGate("REVIEWER_JUNIT", EvidenceVerdict.PASS, null),
                new EvidenceGate("EXPECTED_CONSUMPTION", EvidenceVerdict.PASS, null),
                new EvidenceGate("PROPERTY", EvidenceVerdict.NOT_APPLICABLE, null),
                new EvidenceGate("MUTATION", EvidenceVerdict.NOT_APPLICABLE, null)),
            NOW);
    return ReportViews.withMutationAttribution(view, null);
  }

  private VerificationAcceptanceCondition multiFailureAc(
      String acId,
      String title,
      CaseResultStatus publicStatus,
      String expectedConsumption,
      boolean publicFails,
      boolean hiddenFails)
      throws Exception {
    List<VerificationCase> cases =
        List.of(
            new VerificationCase(
                acId + "-public",
                CaseVisibility.PUBLIC,
                JSON.readTree("{\"cart\":\"public\"}"),
                JSON.readTree("{\"receipt\":{\"accepted\":true}}"),
                publicFails ? CaseResultStatus.FAIL : publicStatus,
                true,
                Map.of("receipt", expectedConsumption),
                List.of(),
                publicFails ? "The public example found a problem." : null,
                List.of(),
                List.of()),
            new VerificationCase(
                acId + "-hidden",
                CaseVisibility.HIDDEN,
                JSON.readTree("{\"cart\":\"reviewer-example\"}"),
                JSON.readTree("{\"receipt\":{\"accepted\":true}}"),
                hiddenFails ? CaseResultStatus.FAIL : CaseResultStatus.PASS,
                true,
                Map.of("receipt", "ASSERTED"),
                List.of(),
                hiddenFails ? "The reviewer example found a problem." : null,
                List.of(),
                List.of()));
    return verificationAc(acId, title, CaseResultStatus.PASS, cases);
  }

  private static void assertOrder(String text, String... fragments) {
    int previous = -1;
    for (String fragment : fragments) {
      int current = text.indexOf(fragment);
      assertTrue(current > previous, "expected " + fragment + " after the prior safeguard");
      previous = current;
    }
  }

  private VerificationAcceptanceCondition mutationAcceptanceCondition(String acId, String title)
      throws Exception {
    return verificationAc(
        acId,
        title,
        CaseResultStatus.PASS,
        List.of(
            new VerificationCase(
                acId + "-public",
                CaseVisibility.PUBLIC,
                JSON.readTree("{}"),
                JSON.readTree("{}"),
                CaseResultStatus.PASS,
                true,
                Map.of(),
                List.of(),
                null,
                List.of(),
                List.of()),
            new VerificationCase(
                acId + "-hidden",
                CaseVisibility.HIDDEN,
                JSON.readTree("{}"),
                JSON.readTree("{}"),
                CaseResultStatus.PASS,
                true,
                Map.of(),
                List.of(),
                null,
                List.of(),
                List.of())));
  }

  private static VerificationAcceptanceCondition verificationAc(
      String acId, String title, CaseResultStatus status, List<VerificationCase> cases) {
    return new VerificationAcceptanceCondition(
        acId, title, status, cases, List.of(), Map.of(), List.of(), List.of(), List.of());
  }

  private static ScenarioStepProjection scenarioStep(StepPhase phase, String sentence) {
    return new ScenarioStepProjection(
        phase,
        sentence,
        "example.Stage#step()",
        List.of(),
        new io.github.samzhu.topplecat.core.SourceRef("src/test/java/Example.java", 1, 1),
        List.of(),
        List.of());
  }
}
