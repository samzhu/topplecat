package io.github.samzhu.topplecat.report;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.samzhu.topplecat.core.CaseVisibility;
import io.github.samzhu.topplecat.core.ReviewDocument;
import io.github.samzhu.topplecat.core.StepPhase;
import java.nio.file.Path;
import java.time.Instant;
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

class HttpReviewDomTest {
  @Test
  void distinguishesAuthoredExamplesFromBoundArguments(@TempDir Path root) throws Exception {
    String markdown =
        """
        ```http
        GET /me
        ```

        ```http
        POST /login?mode=test HTTP/1.1
        X-Test:
        X-Test: two

        username=alice&next=/me
        ```

        ```http
        POST /graphql
        Content-Type: application/json

        {"query":"<img src=x>","id":9007199254740993}
        ```

        ```http
        POST /mixed
        Content-Type: application/json

        {"message":"<img src=x>"}
        HTTP/1.1 200 OK
        Content-Type: application/json

        {"ok":true}
        ```

        ```http
        HTTP/1.1 200 OK

        {}
        ```

        ```http
        HTTP/1.1 200 OK
        Content-Type: text/plain

        HTTP/1.1 204 No Content
        ```

        ```http
        GET /first HTTP/1.1
        Host: example.invalid
        GET /second HTTP/1.1
        Host: example.invalid
        ```

        ```http
        HTTP/1.1 200 OK
        Content-Type: text/plain

        GET lunch
        ```

        ```http
        HTTP/1.1 200 OK
        Content-Type: application/json

        {"message":"HTTP/1.1 204 No Content"}
        ```

        ```http
        GET /invalid
        invalid header
        ```

        ```text
        GET /plain
        ```
        """;
    var json = JsonMapper.builder().build();
    var login = scenarioStep(StepPhase.WHEN, "Login", "login", List.of("/inputs/user"));
    var row =
        new ReviewCase(
            CaseVisibility.PUBLIC,
            "alice",
            json.readTree("{\"user\":\"alice\"}"),
            json.readTree("{\"status\":200}"),
            List.of(login, scenarioStep(StepPhase.THEN, "Login"), login));
    var ac =
        new ReviewAcceptanceCondition(
            "AC-ME", "Profile", List.of(row), new ReviewMethod(List.of("Login"), "void me() {}"));
    var review =
        new JavaClassReview(
            "demo.Profile",
            "Profile",
            markdown,
            new ReviewView(ReviewView.SCHEMA_VERSION, Instant.EPOCH, List.of(ac)),
            Map.of(),
            Map.of(
                "AC-ME",
                Map.of("login", "void login() {}", "example.Stage#step()", "void login() {}")),
            new ReviewDocument(true, List.of(), List.of()),
            Map.of());
    for (var language : List.of(ReportLanguage.EN, ReportLanguage.ZH_TW)) {
      var bundle = root.resolve(language.tag());
      HtmlBundleWriter.reviewClasses(bundle, List.of(review), language);
      try (var client = new WebClient(BrowserVersion.CHROME)) {
        HtmlPage index = client.getPage(bundle.resolve("index.html").toUri().toURL());
        HtmlPage page = ((HtmlElement) index.querySelector(".review-class-list a")).click();
        var blocks = page.querySelectorAll(".http-example");
        assertEquals(9, blocks.size());
        for (var block : blocks) {
          assertFalse(((HtmlDetails) block).isOpen());
        }
        assertTrue(
            blocks
                .get(0)
                .getTextContent()
                .contains(language == ReportLanguage.EN ? "Not shown in this example" : "範例未列出"));
        assertEquals(
            language == ReportLanguage.EN ? "Fixed example" : "固定示例",
            blocks.get(0).querySelector(".meta").getTextContent());
        assertTrue(blocks.get(0).querySelector("summary").getTextContent().contains("GET /me"));
        assertEquals("X-Test:\nX-Test: two", blocks.get(1).querySelector("dd").getTextContent());
        assertTrue(blocks.get(1).getTextContent().contains("username=alice&next=/me"));
        assertTrue(blocks.get(2).querySelector("dl").getTextContent().contains("9007199254740993"));
        assertTrue(blocks.get(2).querySelector(".tok-json-key").getTextContent().contains("query"));
        assertTrue(blocks.get(2).getTextContent().contains("<img src=x>"));
        var mixed = blocks.get(3);
        assertTrue(
            mixed
                .getTextContent()
                .contains(language == ReportLanguage.EN ? "second HTTP message" : "第二則 HTTP 訊息"));
        assertTrue(mixed.querySelector("dl") == null);
        assertTrue(
            mixed
                .querySelector("details code.language-http")
                .getTextContent()
                .contains("HTTP/1.1 200 OK"));
        assertTrue(
            mixed
                .querySelector("details code.language-http")
                .getTextContent()
                .contains("<img src=x>"));
        var standaloneStatus = blocks.get(5);
        var backToBackRequests = blocks.get(6);
        for (var suspicious : List.of(standaloneStatus, backToBackRequests)) {
          String warning =
              language == ReportLanguage.EN
                  ? "This block may contain a second HTTP message. Use one code block per message."
                      + " Expand to see the original."
                  : "此程式碼區塊可能包含第二則 HTTP 訊息。每段請只放一則。請展開查看原文。";
          assertTrue(suspicious.querySelector("summary").getTextContent().contains(warning));
          assertTrue(
              suspicious
                  .querySelector("summary")
                  .getTextContent()
                  .contains(language == ReportLanguage.EN ? "Fixed example" : "固定示例"));
          assertTrue(suspicious.querySelector("dl") == null);
        }
        assertTrue(
            standaloneStatus
                .querySelector("details code.language-http")
                .getTextContent()
                .contains("HTTP/1.1 204 No Content"));
        assertTrue(
            backToBackRequests
                .querySelector("details code.language-http")
                .getTextContent()
                .contains("GET /second HTTP/1.1"));
        assertTrue(
            !blocks
                .get(7)
                .getTextContent()
                .contains(language == ReportLanguage.EN ? "second HTTP message" : "第二則 HTTP 訊息"));
        assertTrue(
            blocks.get(7).querySelectorAll("dd").get(1).getTextContent().contains("GET lunch"));
        assertTrue(
            !blocks
                .get(8)
                .getTextContent()
                .contains(language == ReportLanguage.EN ? "second HTTP message" : "第二則 HTTP 訊息"));
        assertTrue(
            blocks
                .get(8)
                .querySelector(".tok-string")
                .getTextContent()
                .contains("HTTP/1.1 204 No Content"));
        assertTrue(page.querySelectorAll(".http-example img").isEmpty());
        assertTrue(
            blocks
                .get(4)
                .getTextContent()
                .contains(language == ReportLanguage.EN ? "Response example" : "回應範例"));
        assertEquals(9, page.querySelectorAll(".http-example details code.language-http").size());
        assertEquals(10, page.querySelectorAll("code.language-http").size());
        assertEquals(1, page.querySelectorAll("code.language-text").size());
        assertTrue(((HtmlDetails) page.querySelector(".case-values")).isOpen());
        var field = (HtmlElement) page.querySelector(".case-values dt");
        assertEquals("user", field.getTextContent());
        assertEquals("inputs.user", field.getAttribute("title"));
        var sources = page.querySelectorAll(".case-bdd .bdd-source-details");
        assertEquals(3, sources.size());
        for (var source : sources) {
          var details = (HtmlDetails) source;
          assertTrue(details.getTextContent().contains("Example.java:1:1"));
          assertTrue(details.getTextContent().contains("login"));
          assertTrue(details.getTextContent().contains("void login() {}"));
          assertTrue(details.querySelector("summary") != null);
        }
        assertTrue(sources.get(0).getTextContent().contains("/inputs/user"));
      }
    }
  }

  private static ScenarioStepProjection scenarioStep(
      StepPhase phase, String sentence, String stepId, List<String> argumentPointers) {
    return new ScenarioStepProjection(
        phase,
        sentence,
        stepId,
        argumentPointers,
        new io.github.samzhu.topplecat.core.SourceRef("src/test/java/Example.java", 1, 1),
        List.of(),
        List.of());
  }

  private static ScenarioStepProjection scenarioStep(StepPhase phase, String sentence) {
    return scenarioStep(phase, sentence, "example.Stage#step()", List.of());
  }
}
