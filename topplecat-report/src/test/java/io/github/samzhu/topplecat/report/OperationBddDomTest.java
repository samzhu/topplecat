package io.github.samzhu.topplecat.report;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.samzhu.topplecat.core.ArgumentBinding;
import io.github.samzhu.topplecat.core.CaseVisibility;
import io.github.samzhu.topplecat.core.EvidenceGate;
import io.github.samzhu.topplecat.core.EvidenceValue;
import io.github.samzhu.topplecat.core.EvidenceVerdict;
import io.github.samzhu.topplecat.core.JsonContractComparison;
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
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class OperationBddDomTest {
  private static final JsonMapper JSON = JsonMapper.builder().build();
  private static final String AC = "AC-OIDC-002";
  private static final String PROFILE_STEP = "sample.ProfileStage#profile()V";
  private static final String READBACK_STEP = "sample.AccountStage#readback()V";
  private static final String PROFILE_PATTERN = "acct-\\d+<";

  @Test
  void reviewReadsBothCasesInBddOrderAndLinksTheDeclaredFormInput(@TempDir Path root)
      throws Exception {
    var cases =
        List.of(
            caseRow("oidc-browser-login-bob", "bob"),
            caseRow("oidc-browser-login", "alice<img src=x>"));
    var review =
        ReportViews.review(
            Map.of(AC, "Authenticate with the identity provider"),
            cases,
            Map.of(AC, new ReviewMethod(List.of(), "void login(ToppleCase c) {}")),
            Map.of(AC, scenario()),
            Instant.EPOCH,
            null);
    var source =
        Map.of(
            PROFILE_STEP,
            "void profile() { observeProfile(); }",
            READBACK_STEP,
            "void readback() { compareProfileToAccount(); }");

    for (var language : List.of(ReportLanguage.EN, ReportLanguage.ZH_TW)) {
      Path bundle = root.resolve(language.tag());
      HtmlBundleWriter.reviewClasses(
          bundle,
          List.of(
              new JavaClassReview(
                  "sample.IdentityAcceptanceTest",
                  "Identity login",
                  "",
                  review,
                  Map.of(),
                  Map.of(AC, source))),
          language);
      try (var client = new WebClient(BrowserVersion.CHROME)) {
        client.getOptions().setThrowExceptionOnScriptError(true);
        HtmlPage index = client.getPage(bundle.resolve("index.html").toUri().toURL());
        HtmlPage page = ((HtmlElement) index.querySelector(".review-class-list a")).click();
        client.waitForBackgroundJavaScript(100);

        var cards = page.querySelectorAll(".case-card");
        assertEquals(2, cards.size());
        assertFalse(
            ((HtmlElement) cards.get(0))
                .getAttribute("id")
                .equals(((HtmlElement) cards.get(1)).getAttribute("id")));
        assertTrue(cards.get(0).getTextContent().contains("oidc-browser-login-bob"));
        assertTrue(cards.get(1).getTextContent().contains("oidc-browser-login"));
        assertTrue(page.querySelectorAll("select").isEmpty());
        var bob = (HtmlElement) cards.get(0);
        HtmlElement unbound = (HtmlElement) bob.querySelector(".case-unmapped-data");
        assertTrue(unbound.hasAttribute("open"));
        assertTrue(unbound.getTextContent().contains("count"));
        assertTrue(unbound.getTextContent().contains("optional"));
        assertTrue(unbound.getTextContent().contains("extraContext.note"));
        assertTrue(unbound.getTextContent().contains("metadata.label"));
        assertFalse(unbound.getTextContent().contains("username = bob"));
        assertEquals(
            "inputs.extraContext.note",
            ((HtmlElement) unbound.querySelector("dt[title='inputs.extraContext.note']"))
                .getAttribute("title"));
        assertEquals(
            "expected.metadata.label",
            ((HtmlElement) unbound.querySelector("dt[title='expected.metadata.label']"))
                .getAttribute("title"));
        var phases = bob.querySelectorAll(".bdd-keyword");
        assertEquals(
            language == ReportLanguage.EN
                ? List.of("Given", "When", "When", "When", "Then", "Then", "Then", "Then")
                : List.of("假設", "當", "當", "當", "那麼", "那麼", "那麼", "那麼"),
            phases.stream().map(node -> node.getTextContent().trim()).toList());
        var operations = bob.querySelectorAll(".bdd-operation");
        assertEquals(8, operations.size());
        assertTrue(
            ((HtmlElement)
                    bob.querySelector(".bdd-operation-body[data-operation-id='beforeLogin']"))
                .getTextContent()
                .contains("status = 401"));
        assertFalse(
            ((HtmlElement)
                    bob.querySelector(".bdd-operation-body[data-operation-id='beforeLogin']"))
                .getTextContent()
                .contains("beforeLoginHttp"));
        assertTrue(
            ((HtmlElement)
                    bob.querySelector(".bdd-operation-body[data-operation-id='accountReadback']"))
                .getTextContent()
                .contains("count = 1"));
        assertOrder(
            operations.stream().map(node -> node.getTextContent()).toList(),
            "GET /api/v1/me",
            "GET /oauth2/authorization/entra-id",
            "GET",
            "POST",
            "GET",
            "GET /api/v1/me",
            "LOOKUP /accounts/by-identity");
        HtmlElement firstStep = (HtmlElement) bob.querySelectorAll(".scenario-step").get(0);
        HtmlElement firstOperation = (HtmlElement) firstStep.querySelector(".bdd-operation");
        HtmlElement firstOperationLine =
            (HtmlElement) firstOperation.querySelector(".bdd-operation-line");
        HtmlElement firstSentence =
            (HtmlElement) firstOperation.querySelector(".bdd-operation-context .bdd-sentence");
        assertNotNull(firstOperationLine);
        assertNotNull(firstSentence);
        assertNotNull(firstOperation.querySelector(".bdd-operation-body"));
        assertTrue(firstOperationLine.getTextContent().contains("GET /api/v1/me"));
        assertTrue(firstSentence.getTextContent().contains("Given bob has an account"));
        String firstOperationText = firstOperation.getTextContent();
        int operationLineIndex = firstOperationText.indexOf(firstOperationLine.getTextContent());
        int firstSentenceIndex = firstOperationText.indexOf(firstSentence.getTextContent());
        assertTrue(operationLineIndex >= 0);
        assertTrue(firstSentenceIndex >= 0);
        assertTrue(operationLineIndex < firstSentenceIndex);
        HtmlElement providerStep = (HtmlElement) bob.querySelectorAll(".scenario-step").get(2);
        assertEquals(
            List.of("providerPage", "form"),
            providerStep.querySelectorAll(".bdd-operation").stream()
                .map(node -> ((HtmlElement) node).getAttribute("data-operation-id"))
                .toList());
        assertEquals(
            1, providerStep.querySelectorAll(".bdd-operation-context .bdd-sentence").size());
        providerStep
            .querySelectorAll(".bdd-operation")
            .forEach(operation -> {
              assertNotNull(operation.querySelector(".bdd-operation-line"));
              assertNotNull(operation.querySelector(".bdd-operation-body"));
            });
        assertTrue(
            ((HtmlElement)
                    providerStep.querySelector(".bdd-operation[data-operation-id='providerPage']"))
                .getTextContent()
                .contains("GET"));
        assertEquals(
            0,
            providerStep
                .querySelectorAll(
                    ".bdd-operation-body[data-operation-id='providerPage'] .bdd-operation-values"
                        + " li")
                .size());
        assertTrue(
            ((HtmlElement) providerStep.querySelector(".bdd-operation[data-operation-id='form']"))
                .getTextContent()
                .contains("username = \"bob\""));
        assertEquals(1, providerStep.querySelectorAll(".bdd-source-details").size());
        HtmlElement form = (HtmlElement) operations.get(3);
        HtmlElement formBody =
            (HtmlElement) bob.querySelector(".bdd-operation-body[data-operation-id='form']");
        assertTrue(
            formBody
                .getTextContent()
                .contains(language == ReportLanguage.EN ? "form body field" : "表單內容（Form Body）欄位"));
        assertTrue(formBody.getTextContent().contains("username = \"bob\""));
        assertTrue(formBody.getTextContent().contains("application/x-www-form-urlencoded"));
        assertTrue(
            form.getTextContent()
                .contains(
                    language == ReportLanguage.EN ? "Location response header" : "回應標頭 Location"));
        assertNotNull(form.querySelector("a[href$='-operation-3']"));
        HtmlElement loginForm =
            (HtmlElement)
                bob.querySelector(".bdd-operation-body[data-operation-id='providerPage']");
        assertTrue(loginForm.getTextContent().contains("status"));
        assertTrue(loginForm.getTextContent().contains("usernameFieldPresent"));
        assertTrue(loginForm.getTextContent().contains("200"));
        assertTrue(loginForm.getTextContent().contains("true"));
        HtmlElement optionalAudit =
            (HtmlElement) bob.querySelector(".bdd-operation[data-operation-id='optionalAudit']");
        assertEquals(0, optionalAudit.querySelectorAll(".bdd-operation-expected").size());
        HtmlElement pattern = (HtmlElement) bob.querySelector(".bdd-pattern");
        assertEquals(PROFILE_PATTERN, pattern.querySelector("code").getTextContent());
        assertTrue(
            pattern
                .getTextContent()
                .contains(language == ReportLanguage.EN ? "against the entire string" : "比對整個字串"));
        assertTrue(
            pattern
                .getTextContent()
                .contains(language == ReportLanguage.EN ? "no external flags" : "沒有外部旗標"));
        assertTrue(
            bob.getTextContent()
                .contains(language == ReportLanguage.EN ? "must differ from" : "應不同於"));
        var nestedCheck =
            (HtmlElement)
                bob.querySelector(
                    "#review-case-AC-OIDC-002-1-oidc-browser-login-bob-step-6-check-5"
                        + " .bdd-check-expression");
        assertTrue(nestedCheck.getTextContent().contains("user_account.user_id"));
        assertEquals(
            "/user_account/user_id",
            ((HtmlElement) nestedCheck.querySelector("code[title='/user_account/user_id']"))
                .getAttribute("title"));
        HtmlElement patternSource = (HtmlElement) pattern.querySelector("a[href^='#bdd-source-']");
        assertNotNull(patternSource);
        HtmlElement patternSourceDetails =
            (HtmlElement) page.querySelector(patternSource.getAttribute("href"));
        patternSource.click();
        assertTrue(patternSourceDetails.hasAttribute("open"));
        assertTrue(
            patternSourceDetails
                .getTextContent()
                .contains("void readback() { compareProfileToAccount(); }"));
        var formInput = (HtmlElement) formBody.querySelector(".bdd-operation-values li");
        var inputLink = (HtmlElement) bob.querySelector(".bdd-check-expression a[href*='input-1']");
        assertNotNull(inputLink);
        assertEquals("username", inputLink.getTextContent());
        assertEquals(formInput.getAttribute("id"), inputLink.getAttribute("href").substring(1));
        HtmlElement formChecks = (HtmlElement) formBody.querySelector(".bdd-operation-details");
        assertNotNull(formChecks);
        HtmlElement formCheckLink = (HtmlElement) formChecks.querySelector("a");
        assertTrue(formCheckLink.getAttribute("href").contains("-check-2"));
        assertNotNull(page.getElementById(formCheckLink.getAttribute("href").substring(1)));
        assertEquals(
            language == ReportLanguage.EN
                ? "The test declares these inputs. Checking what the client sent requires a"
                    + " separate assertion."
                : "測試宣告的輸入。實際送出的內容需另行驗證。",
            formBody.querySelector(".bdd-input-assumption").getTextContent());
        assertEquals(0, page.querySelectorAll(".case-bdd img, .case-bdd script").size());
        assertTrue(cards.get(1).getTextContent().contains("alice<img src=x>"));
      }
    }
  }

  @Test
  void reviewWordsEveryOperationPredicateAsARequirementAndKeepsAmbiguousPointersRaw(
      @TempDir Path root) throws Exception {
    var checks =
        List.of(
            checkTemplate(OperationCheckOperator.EQUAL, false, "/userId"),
            checkTemplate(OperationCheckOperator.EQUAL, true, "/userId"),
            checkTemplate(OperationCheckOperator.NON_BLANK, false, "/userId"),
            checkTemplate(OperationCheckOperator.NON_BLANK, true, "/userId"),
            checkTemplate(OperationCheckOperator.MATCHES, false, "/userId"),
            checkTemplate(OperationCheckOperator.MATCHES, true, "/userId"),
            checkTemplate(OperationCheckOperator.FIND, false, "/userId"),
            checkTemplate(OperationCheckOperator.FIND, true, "/userId"),
            checkTemplate(OperationCheckOperator.LOOKING_AT, false, "/userId"),
            checkTemplate(OperationCheckOperator.LOOKING_AT, true, "/userId"),
            checkTemplate(OperationCheckOperator.NON_BLANK, false, "/literal.name"));
    var checkStep =
        step(
            READBACK_STEP,
            StepPhase.THEN,
            "the account fields are compared",
            List.of(
                operation("profile", "GET", "/api/v1/me", "", List.of(), List.of()),
                operation(
                    "accountReadback",
                    "LOOKUP",
                    "/accounts/by-identity",
                    "",
                    List.of(),
                    List.of())),
            List.of(),
            checks);
    var review =
        ReportViews.review(
            Map.of(AC, "Authenticate with the identity provider"),
            List.of(caseRow("oidc-browser-login-bob", "bob")),
            Map.of(AC, new ReviewMethod(List.of(), "void login(ToppleCase c) {}")),
            Map.of(AC, List.of(checkStep)),
            Instant.EPOCH,
            null);

    for (var language : List.of(ReportLanguage.EN, ReportLanguage.ZH_TW)) {
      Path bundle = root.resolve(language.tag());
      HtmlBundleWriter.reviewClasses(
          bundle,
          List.of(
              new JavaClassReview(
                  "sample.IdentityAcceptanceTest",
                  "Identity login",
                  "",
                  review,
                  Map.of(),
                  Map.of())),
          language);
      try (var client = new WebClient(BrowserVersion.CHROME)) {
        client.getOptions().setThrowExceptionOnScriptError(true);
        HtmlPage index = client.getPage(bundle.resolve("index.html").toUri().toURL());
        HtmlPage page = ((HtmlElement) index.querySelector(".review-class-list a")).click();
        client.waitForBackgroundJavaScript(100);
        var expressions = page.querySelectorAll(".bdd-check-expression");
        var expected =
            language == ReportLanguage.EN
                ? List.of(
                    "must equal",
                    "must differ from",
                    "must be a non-blank string",
                    "must be an empty or whitespace-only string",
                    "must match",
                    "must not match",
                    "must contain a region that matches",
                    "must contain no region that matches",
                    "must match from its start",
                    "must not match from its start")
                : List.of(
                    "應等於",
                    "應不同於",
                    "必須是非空白字串",
                    "必須是空字串或只含空白的字串",
                    "必須符合",
                    "不得符合",
                    "必須包含符合此模式的片段",
                    "不得包含符合此模式的片段",
                    "開頭必須符合",
                    "開頭不得符合");
        for (int i = 0; i < expected.size(); i++) {
          assertTrue(expressions.get(i).getTextContent().contains(expected.get(i)));
        }
        var nested =
            (HtmlElement) expressions.get(0).querySelector("code[title='/user_account/user_id']");
        assertEquals("user_account.user_id", nested.getTextContent());
        var ambiguous =
            (HtmlElement) expressions.get(10).querySelector("code[title='/literal.name']");
        assertEquals("/literal.name", ambiguous.getTextContent());
        assertTrue(
            expressions
                .get(4)
                .getTextContent()
                .contains(language == ReportLanguage.EN ? "against the entire string" : "比對整個字串"));
        assertTrue(
            expressions
                .get(6)
                .getTextContent()
                .contains(language == ReportLanguage.EN ? "by searching the string" : "在字串中搜尋"));
        assertTrue(
            expressions
                .get(8)
                .getTextContent()
                .contains(
                    language == ReportLanguage.EN ? "from the start of the string" : "從字串開頭比對"));
      }
    }
  }

  @Test
  void verificationShowsRecordedFailureOperandsAndDoesNotInventSkippedChecks(@TempDir Path root)
      throws Exception {
    var bob = caseRow("oidc-browser-login-bob", "bob");
    JsonNode other = JSON.readTree("\"acct-bob\"");
    JsonNode observed = JSON.readTree("\"acct-other\"");
    var checks =
        List.of(
            check("profile", 0, OperationResultStatus.PASSED, observed, null),
            check("profile", 1, OperationResultStatus.PASSED, observed, JSON.readTree("\"bob\"")),
            check(
                "profile",
                2,
                OperationResultStatus.PASSED,
                JSON.readTree("\"acct-42<\""),
                JSON.readTree("\"acct-\\\\d+<\"")),
            check(
                "profile",
                3,
                OperationResultStatus.PASSED,
                JSON.readTree("\"bob@example.invalid\""),
                JSON.readTree("\"bob@example.invalid\"")),
            check("accountReadback", 4, OperationResultStatus.FAILED, other, observed),
            check("profile", 5, OperationResultStatus.INVALID, null, null));
    var expectedResults =
        List.of(
            expected(
                "beforeLogin",
                "beforeLoginHttp",
                OperationResultStatus.FAILED,
                "{\"status\":418}",
                "{\"status\":401}"),
            expected(
                "login",
                "authorizationHttp",
                OperationResultStatus.PASSED,
                "{\"status\":302}",
                "{\"status\":302}"),
            expected(
                "providerPage",
                "loginFormHttp",
                OperationResultStatus.PASSED,
                "{\"status\":200,\"usernameFieldPresent\":true}",
                "{\"status\":200,\"usernameFieldPresent\":true}"),
            expected(
                "form",
                "formPostHttp",
                OperationResultStatus.PASSED,
                "{\"status\":302}",
                "{\"status\":302}"),
            expected(
                "callback",
                "callbackHttp",
                OperationResultStatus.PASSED,
                "{\"status\":302}",
                "{\"status\":302}"),
            expected(
                "profile",
                "profileHttp",
                OperationResultStatus.PASSED,
                "{\"status\":200}",
                "{\"status\":200}"),
            expected(
                "profile",
                "apiResponse",
                OperationResultStatus.PASSED,
                "{\"value\":\"bob@example.invalid\"}",
                "{\"value\":\"bob@example.invalid\"}"),
            expected(
                "accountReadback",
                "accountReadback",
                OperationResultStatus.PASSED,
                "{\"count\":1,\"user_account\":{\"user_id\":\"acct-bob\",\"email\":\"bob@example.invalid\"}}",
                "{\"count\":1,\"user_account\":{\"user_id\":\"acct-bob\",\"email\":\"bob@example.invalid\"}}"));
    var execution =
        new ReportViews.CaseExecution(
            CaseResultStatus.FAIL,
            "The independent account ID differs from the profile ID.",
            List.of(
                narrative("sample.BrowserStage#start()V", NarrativeStepStatus.PASS, List.of()),
                narrative("sample.BrowserStage#beginLogin()V", NarrativeStepStatus.PASS, List.of()),
                narrative(
                    "sample.ProviderStage#submit(Ljava/lang/String;)V",
                    NarrativeStepStatus.PASS,
                    List.of()),
                narrative("sample.BrowserStage#callback()V", NarrativeStepStatus.PASS, List.of()),
                narrative(PROFILE_STEP, NarrativeStepStatus.PASS, List.of()),
                narrative(READBACK_STEP, NarrativeStepStatus.FAIL, checks),
                narrative(
                    "sample.AccountStage#optionalAudit()V", NarrativeStepStatus.SKIPPED, List.of()),
                narrative(
                    "sample.AccountStage#verifySession()V",
                    NarrativeStepStatus.PASS,
                    expectedResults)),
            true,
            Map.of());
    var verification =
        ReportViews.verificationFromTemplates(
            Map.of(AC, "Authenticate with the identity provider"),
            List.of(bob),
            Map.of(bob.caseId(), execution),
            Map.of(AC, scenario()),
            true,
            List.of(new EvidenceGate("CONTRACT_INTEGRITY", EvidenceVerdict.PASS, null)),
            Instant.EPOCH,
            null,
            Map.of(
                AC,
                Map.of(
                    PROFILE_STEP,
                    "void profile() { observeProfile(); }",
                    READBACK_STEP,
                    "void readback() { compareProfileToAccount(); }")));
    Path bundle = root.resolve("verify");
    HtmlBundleWriter.verification(bundle, verification);

    try (var client = new WebClient(BrowserVersion.CHROME)) {
      client.getOptions().setThrowExceptionOnScriptError(true);
      HtmlPage page = client.getPage(bundle.resolve("index.html").toUri().toURL());
      client.waitForBackgroundJavaScript(150);
      assertEquals(1, page.querySelectorAll(".ac-card").size());
      ((HtmlElement) page.querySelector(".ac-reading-control")).click();
      client.waitForBackgroundJavaScript(50);
      ((HtmlElement) page.querySelector("#case-AC-OIDC-002-1-oidc-browser-login-bob summary"))
          .click();
      client.waitForBackgroundJavaScript(50);

      HtmlElement failedCheck = (HtmlElement) page.querySelector(".bdd-check.FAILED");
      assertNotNull(failedCheck);
      assertTrue(failedCheck.getTextContent().contains("acct-bob"));
      assertTrue(failedCheck.getTextContent().contains("acct-other"));
      assertTrue(failedCheck.getTextContent().contains("must equal"));
      assertTrue(failedCheck.getTextContent().contains("Operation 7"));
      HtmlElement failedProblem =
          (HtmlElement) page.querySelector(".problem-detail[data-result-kind='CHECK']");
      assertTrue(
          failedProblem
              .querySelector(".problem-rule")
              .getTextContent()
              .contains("Operation 7 user_account.user_id must equal Operation 6 userId"));
      assertFalse(
          failedProblem
              .querySelector(".problem-rule")
              .getTextContent()
              .contains("form body field"));
      assertTrue(
          failedProblem
              .querySelector(".problem-target")
              .getTextContent()
              .contains("Case 01 · oidc-browser-login-bob"));
      assertTrue(page.querySelector(".bdd-check.PASSED .bdd-pattern") != null);
      assertNotNull(page.querySelector(".bdd-check.INVALID"));
      HtmlElement invalidSingleValue = (HtmlElement) page.querySelector(".bdd-check.INVALID");
      assertNotNull(invalidSingleValue.querySelector(".bdd-check-status"));
      assertNotNull(invalidSingleValue.querySelector(".bdd-check-values .bdd-missing"));
      assertTrue(page.querySelectorAll(".case-bdd img, .case-bdd script").isEmpty());

      var expectedRows = page.querySelectorAll(".bdd-expected-result");
      assertEquals(8, expectedRows.size());
      HtmlElement statusDifference = (HtmlElement) expectedRows.get(0);
      assertTrue(statusDifference.getTextContent().contains("418"));
      assertTrue(statusDifference.getTextContent().contains("401"));
      assertTrue(statusDifference.getTextContent().contains("GET /api/v1/me"));
      assertTrue(statusDifference.getTextContent().contains("expected"));
      assertTrue(statusDifference.getTextContent().contains("actual"));
      assertFalse(statusDifference.getTextContent().contains("beforeLoginHttp"));
      assertEquals("beforeLoginHttp", statusDifference.getAttribute("data-expected-key"));
      HtmlElement firstOperation =
          (HtmlElement) page.querySelector(".bdd-operation-body[data-operation-id='beforeLogin']");
      HtmlElement firstOperationExpected =
          (HtmlElement)
              firstOperation.querySelector(
                  ".bdd-expected-group[data-expected-key='beforeLoginHttp']");
      assertNotNull(firstOperationExpected);
      assertEquals("beforeLoginHttp", firstOperationExpected.getAttribute("data-expected-key"));
      assertEquals(1, firstOperationExpected.querySelectorAll("a.bdd-result-link").size());
      assertEquals(
          "#" + statusDifference.getAttribute("id"),
          ((HtmlElement) firstOperationExpected.querySelector("a.bdd-result-link"))
              .getAttribute("href"));
      assertEquals(
          "#" + firstOperationExpected.getAttribute("id"),
          ((HtmlElement) statusDifference.querySelector("a")).getAttribute("href"));
      HtmlElement responseResult = (HtmlElement) expectedRows.get(6);
      assertTrue(responseResult.getTextContent().contains("value"));
      assertTrue(responseResult.getTextContent().contains("bob@example.invalid"));
      assertFalse(responseResult.getTextContent().contains("apiResponse"));
      assertEquals("apiResponse", responseResult.getAttribute("data-expected-key"));
      assertEquals("", responseResult.getAttribute("title"));
      HtmlElement form =
          (HtmlElement)
              page.querySelector(
                  "#verify-case-AC-OIDC-002-1-oidc-browser-login-bob-step-3-operation-4");
      HtmlElement formBody =
          (HtmlElement) page.querySelector(".bdd-operation-body[data-operation-id='form']");
      assertEquals(1, formBody.querySelectorAll(".bdd-operation-details a").size());
      assertTrue(
          ((HtmlElement) formBody.querySelector(".bdd-operation-details a"))
              .getAttribute("href")
              .contains("-step-6-check-2"));
      HtmlElement readback =
          (HtmlElement)
              page.querySelector(".bdd-operation-body[data-operation-id='accountReadback']");
      assertEquals(2, readback.querySelectorAll(".bdd-operation-details a").size());
      assertTrue(
          page.querySelector(
                  "#verify-case-AC-OIDC-002-1-oidc-browser-login-bob-step-6-check-4"
                      + " .bdd-check-expression")
              .getTextContent()
              .contains("Operation 7"));
      assertTrue(
          page.querySelector(
                  "#verify-case-AC-OIDC-002-1-oidc-browser-login-bob-step-6-check-5"
                      + " .bdd-check-expression")
              .getTextContent()
              .contains("Operation 7"));

      HtmlElement sourceLink =
          (HtmlElement)
              page.querySelector(".bdd-check.PASSED .bdd-pattern a[href^='#bdd-source-']");
      assertNotNull(sourceLink);
      HtmlElement source = (HtmlElement) page.querySelector(sourceLink.getAttribute("href"));
      assertNotNull(source);
      assertEquals(
          "bdd-source-AC-OIDC-002-1-oidc-browser-login-bob-step-6", source.getAttribute("id"));
      assertTrue(
          source.getTextContent().contains("void readback() { compareProfileToAccount(); }"));
      HtmlElement skipped =
          (HtmlElement)
              page.querySelector(
                  "#verify-case-AC-OIDC-002-1-oidc-browser-login-bob-step-7-check-1");
      assertAll(
          () ->
              assertEquals(
                  PROFILE_PATTERN,
                  page.querySelector(".bdd-check.PASSED .bdd-pattern code").getTextContent()),
          () -> assertTrue(skipped.getTextContent().contains("This Step was skipped.")),
          () -> assertTrue(skipped.querySelector(".bdd-check-values") == null));
    }
  }

  @Test
  void failedOtherInputSummaryShowsItsDeclaredLocationInBothLocales(@TempDir Path root)
      throws Exception {
    var row = caseRow("oidc-browser-login-bob", "bob");
    var templates = scenario();
    var steps = new java.util.ArrayList<NarrativeStep>();
    for (var template : templates) {
      if (template.stepId().equals(READBACK_STEP)) break;
      steps.add(narrative(template.stepId(), NarrativeStepStatus.PASS, List.of()));
    }
    var username = row.inputs().get("username");
    steps.add(
        narrative(
            READBACK_STEP,
            NarrativeStepStatus.FAIL,
            List.of(check("profile", 1, OperationResultStatus.FAILED, username, username))));
    var verification =
        ReportViews.verificationFromTemplates(
            Map.of(AC, "Authenticate with the identity provider"),
            List.of(row),
            Map.of(
                row.caseId(),
                new ReportViews.CaseExecution(
                    CaseResultStatus.FAIL,
                    "The profile ID equals the login name.",
                    steps,
                    true,
                    Map.of())),
            Map.of(AC, templates),
            true,
            List.of(new EvidenceGate("CONTRACT_INTEGRITY", EvidenceVerdict.PASS, null)),
            Instant.EPOCH,
            null,
            Map.of());

    for (var language : List.of(ReportLanguage.EN, ReportLanguage.ZH_TW)) {
      Path bundle = root.resolve(language.tag());
      HtmlBundleWriter.verification(bundle, verification, language);
      try (var client = new WebClient(BrowserVersion.CHROME)) {
        client.getOptions().setThrowExceptionOnScriptError(true);
        HtmlPage page = client.getPage(bundle.resolve("index.html").toUri().toURL());
        client.waitForBackgroundJavaScript(100);

        HtmlElement problem =
            (HtmlElement) page.querySelector(".problem-detail[data-result-kind='CHECK']");
        assertNotNull(problem);
        HtmlElement reference =
            (HtmlElement) problem.querySelector(".problem-operand a[data-operation-id='form']");
        assertNotNull(reference);
        assertTrue(reference.getAttribute("href").contains("-operation-4-input-1"));
        assertTrue(reference.getTextContent().contains("username"));
        String location = language == ReportLanguage.EN ? "form body field" : "表單內容（Form Body）欄位";
        assertTrue(reference.getTextContent().contains(location));
        var rule = problem.querySelector(".problem-rule").getTextContent();
        assertTrue(rule.contains(location));
        assertTrue(rule.contains(language == ReportLanguage.EN ? "must differ from" : "應不同於"));
        assertTrue(problem.getTextContent().contains("bob"));
      }
    }
  }

  @Test
  void problemSummaryNamesTheSingleRecordedNestedFieldDifference(@TempDir Path root)
      throws Exception {
    String acId = "AC-WORKSPACE-ROLE";
    String caseId = "unique-name";
    String stepId = "sample.Workspaces#check()V";
    JsonNode expected =
        JSON.readTree(
            "{\"status\":200,\"data\":{\"created\":{\"amount\":200.0,\"identifier\":\"w-2\",\"role\":\"MANAGER\"}},\"errorCodes\":[]}");
    JsonNode actual =
        JSON.readTree(
            "{\"status\":200,\"data\":{\"created\":{\"amount\":200,\"identifier\":\"w-2\",\"role\":\"VIEWER\"}},\"errorCodes\":[]}");
    JsonNode multipleExpected =
        JSON.readTree(
            "{\"response\":{\"a.b\":\"old.dot\",\"a/b\":\"old/slash\",\"identifier\":\"w-3\",\"role\":\"MANAGER\"}}");
    JsonNode multipleActual =
        JSON.readTree(
            "{\"response\":{\"a.b\":\"new.dot\",\"a/b\":\"new/slash\",\"identifier\":\"w-2\",\"role\":\"VIEWER\"}}");
    var operation =
        new OperationTemplate(
            "create",
            "Workspace service",
            "POST",
            "/graphql",
            "",
            "application/json",
            List.of("create"),
            List.of());
    var step =
        new StepTemplate(
            stepId,
            StepPhase.THEN,
            List.of(
                new StepToken(StepTokenKind.PHASE, "THEN"),
                new StepToken(StepTokenKind.LITERAL, "the workspace role is checked")),
            List.of(),
            new SourceRef("src/test/java/example/WorkspaceTest.java", 21, 5),
            "sample.Workspaces",
            List.of(),
            List.of());
    var given =
        step(
            "sample.Workspaces#prepare()V",
            StepPhase.GIVEN,
            "an existing workspace is available",
            List.of(operation("existing", "GET", "/workspaces/current", "", List.of(), List.of())),
            List.of(),
            List.of());
    var create =
        step(
            "sample.Workspaces#create()V",
            StepPhase.WHEN,
            "a workspace is created",
            List.of(operation),
            List.of(),
            List.of());
    var scenarioSteps = List.of(given, create, step);
    var comparison = JsonContractComparison.compare("create", expected, actual);
    assertEquals(1, comparison.differences().size());
    assertEquals("expected.create.data.created.role", comparison.differences().getFirst().path());
    var expectedResult =
        new OperationResult(
            "create",
            OperationResultKind.EXPECTED,
            -1,
            "create",
            OperationResultStatus.FAILED,
            EvidenceValue.present(actual),
            EvidenceValue.present(expected),
            OperationDiagnostic.NONE);
    var runtimeStep =
        new NarrativeStep(
            stepId,
            "Then the workspace role is checked",
            NarrativeStepStatus.FAIL,
            0,
            List.of(),
            List.of(),
            "",
            List.of(comparison),
            List.of(expectedResult));
    var caseRow =
        new ToppleCaseData(
            caseId,
            acId,
            CaseVisibility.PUBLIC,
            JSON.readTree("{}"),
            JSON.readTree(
                "{\"create\":{\"status\":200,\"data\":{\"created\":{\"amount\":200.0,\"identifier\":\"w-2\",\"role\":\"MANAGER\"}},\"errorCodes\":[]}}"),
            Path.of("cases/workspaces.json"));
    var view =
        ReportViews.verificationFromTemplates(
            Map.of(acId, "Create a workspace with a manager role"),
            List.of(caseRow),
            Map.of(
                caseId,
                new ReportViews.CaseExecution(
                    CaseResultStatus.FAIL,
                    "The recorded role differs.",
                    List.of(
                        narrative(given.stepId(), NarrativeStepStatus.PASS, List.of()),
                        narrative(create.stepId(), NarrativeStepStatus.PASS, List.of()),
                        runtimeStep),
                    true,
                    Map.of())),
            Map.of(acId, scenarioSteps),
            true,
            List.of(new EvidenceGate("CONTRACT_INTEGRITY", EvidenceVerdict.PASS, null)),
            Instant.EPOCH,
            null,
            Map.of(acId, Map.of(stepId, "void check() { c.verify(\"create\", actual); }")));
    for (ReportLanguage language : List.of(ReportLanguage.EN, ReportLanguage.ZH_TW)) {
      Path bundle = root.resolve("verify-" + language.tag());
      HtmlBundleWriter.verification(bundle, view, language);

      try (var client = new WebClient(BrowserVersion.CHROME)) {
        client.getOptions().setThrowExceptionOnScriptError(true);
        HtmlPage page = client.getPage(bundle.resolve("index.html").toUri().toURL());
        client.waitForBackgroundJavaScript(100);
        HtmlElement problem =
            (HtmlElement) page.querySelector(".problem-detail[data-result-kind='EXPECTED']");
        assertNotNull(problem);
        assertNotNull(page.querySelector(".problem-summary"));
        assertTrue(
            problem
                .querySelector(".problem-location")
                .getTextContent()
                .contains("data.created.role"));
        assertTrue(problem.getTextContent().contains("MANAGER"));
        assertTrue(problem.getTextContent().contains("VIEWER"));
        assertFalse(problem.getTextContent().contains("identifier"));
        assertEquals(
            "#verify-case-AC-WORKSPACE-ROLE-1-unique-name-step-3-expected-1",
            ((HtmlElement) problem.querySelector(".problem-target")).getAttribute("href"));
        assertEquals(
            "#verify-case-AC-WORKSPACE-ROLE-1-unique-name-step-2-operation-2",
            ((HtmlElement) problem.querySelector(".problem-location a[data-operation-id='create']"))
                .getAttribute("href"));
        assertEquals(
            "#bdd-source-AC-WORKSPACE-ROLE-1-unique-name-step-3",
            ((HtmlElement) problem.querySelector(".problem-source-link")).getAttribute("href"));
        assertTrue(
            page.querySelector(".complete-expected").getTextContent().contains("identifier"));
        ((HtmlElement) page.querySelector("[data-ac-toggle]")).click();
        client.waitForBackgroundJavaScript(100);
        HtmlElement caseDisclosure = (HtmlElement) page.querySelector("details[data-lazy-case]");
        assertNotNull(caseDisclosure);
        caseDisclosure.click();
        client.waitForBackgroundJavaScript(100);
        HtmlElement expectedGroup =
            (HtmlElement) page.querySelector(".bdd-expected-group[data-expected-key='create']");
        assertNotNull(expectedGroup);
        assertEquals(1, expectedGroup.querySelectorAll(".bdd-inline-difference").size());
        assertTrue(
            expectedGroup
                .querySelector(".bdd-inline-difference")
                .getTextContent()
                .contains("MANAGER"));
        assertTrue(
            expectedGroup
                .querySelector(".bdd-inline-difference")
                .getTextContent()
                .contains("VIEWER"));
        HtmlElement operationTwo =
            (HtmlElement) page.querySelector(".bdd-operation[data-operation-id='create']");
        assertEquals("2", operationTwo.querySelector(".bdd-operation-number").getTextContent());
        assertTrue(operationTwo.getTextContent().contains("MANAGER"));
        assertTrue(operationTwo.getTextContent().contains("VIEWER"));
        HtmlElement stepThree = (HtmlElement) page.querySelectorAll(".scenario-step").get(2);
        assertTrue(stepThree.getTextContent().contains("MANAGER"));
        assertTrue(stepThree.getTextContent().contains("VIEWER"));
        assertTrue(
            stepThree.getTextContent().contains(language == ReportLanguage.EN ? "Failed" : "失敗"));
        HtmlElement amountField =
            (HtmlElement)
                expectedGroup.querySelectorAll(".bdd-expected-field").stream()
                    .filter(field -> field.getTextContent().contains("amount"))
                    .findFirst()
                    .orElse(null);
        assertNotNull(amountField);
        assertNull(amountField.querySelector(".bdd-inline-difference"));

        HtmlElement recordedDetails = (HtmlElement) page.querySelector("details.comparison");
        assertNotNull(recordedDetails);
        assertFalse(recordedDetails.hasAttribute("open"));
        assertNotNull(recordedDetails.querySelector("summary"));
        assertEquals(1, recordedDetails.querySelectorAll("tbody tr").size());
        assertTrue(
            recordedDetails
                .querySelector("summary")
                .getTextContent()
                .contains(language == ReportLanguage.EN ? "Recorded comparisons" : "已記錄的比對結果"));
        assertNull(recordedDetails.querySelector("h4"));
        assertNotNull(recordedDetails.querySelector(".comparison-scope"));

        assertTrue(
            recordedDetails
                .querySelector(".comparison-scope")
                .getTextContent()
                .contains(
                    language == ReportLanguage.EN ? "Only differences recorded" : "只列出檢查失敗時記錄的差異"));
        assertTrue(
            recordedDetails.querySelector(".comparison-step h5").getTextContent().contains(stepId));
        HtmlElement recorded = (HtmlElement) recordedDetails.querySelector("tbody tr");
        assertTrue(recorded.getTextContent().contains("expected.create.data.created.role"));
        assertTrue(recorded.getTextContent().contains("MANAGER"));
        assertTrue(recorded.getTextContent().contains("VIEWER"));
      }
    }

    var multipleComparison =
        JsonContractComparison.compare("create", multipleExpected, multipleActual);
    assertEquals(4, multipleComparison.differences().size());
    var multipleResult =
        new OperationResult(
            "create",
            OperationResultKind.EXPECTED,
            -1,
            "create",
            OperationResultStatus.FAILED,
            EvidenceValue.present(multipleActual),
            EvidenceValue.present(multipleExpected),
            OperationDiagnostic.NONE);
    var multipleRuntimeStep =
        new NarrativeStep(
            stepId,
            "Then the workspace role is checked",
            NarrativeStepStatus.FAIL,
            0,
            List.of(),
            List.of(),
            "",
            List.of(multipleComparison),
            List.of(multipleResult));
    var multipleCase =
        new ToppleCaseData(
            "multiple-changes",
            acId,
            CaseVisibility.PUBLIC,
            JSON.readTree("{}"),
            JSON.createObjectNode().set("create", multipleExpected),
            Path.of("cases/workspaces.json"));
    var multipleView =
        ReportViews.verificationFromTemplates(
            Map.of(acId, "Create a workspace with a manager role"),
            List.of(multipleCase),
            Map.of(
                multipleCase.caseId(),
                new ReportViews.CaseExecution(
                    CaseResultStatus.FAIL,
                    "Two recorded fields differ.",
                    List.of(
                        narrative(given.stepId(), NarrativeStepStatus.PASS, List.of()),
                        narrative(create.stepId(), NarrativeStepStatus.PASS, List.of()),
                        multipleRuntimeStep),
                    true,
                    Map.of())),
            Map.of(acId, scenarioSteps),
            true,
            List.of(new EvidenceGate("CONTRACT_INTEGRITY", EvidenceVerdict.PASS, null)),
            Instant.EPOCH,
            null,
            Map.of(acId, Map.of(stepId, "void check() { c.verify(\"create\", actual); }")));
    Path multipleBundle = root.resolve("multiple");
    HtmlBundleWriter.verification(multipleBundle, multipleView, ReportLanguage.ZH_TW);
    try (var client = new WebClient(BrowserVersion.CHROME)) {
      client.getOptions().setThrowExceptionOnScriptError(true);
      HtmlPage page = client.getPage(multipleBundle.resolve("index.html").toUri().toURL());
      client.waitForBackgroundJavaScript(100);
      HtmlElement multipleProblem =
          (HtmlElement) page.querySelector(".problem-detail[data-nav-case='multiple-changes']");
      assertNotNull(multipleProblem);
      assertFalse(
          multipleProblem
              .querySelector(".problem-location")
              .getTextContent()
              .contains("data.created.role"));
      assertTrue(multipleProblem.getTextContent().contains("identifier"));
      assertTrue(multipleProblem.getTextContent().contains("old.dot"));
      assertTrue(multipleProblem.getTextContent().contains("new.dot"));
      assertTrue(multipleProblem.getTextContent().contains("old/slash"));
      assertTrue(multipleProblem.getTextContent().contains("new/slash"));
      HtmlElement primaryComparison = (HtmlElement) page.querySelector(".comparison");
      assertEquals("section", primaryComparison.getTagName());
      assertEquals(4, page.querySelectorAll(".comparison tbody tr").size());
    }

    var legacyRuntimeStep =
        new NarrativeStep(
            "legacy.Workspaces#check()V",
            "Then the workspace role is checked",
            NarrativeStepStatus.FAIL,
            0,
            List.of(),
            List.of(),
            "",
            List.of(comparison),
            List.of(expectedResult));
    var legacyCase =
        new ToppleCaseData(
            "legacy-unbound",
            acId,
            CaseVisibility.PUBLIC,
            JSON.readTree("{}"),
            caseRow.expected(),
            Path.of("cases/workspaces.json"));
    var legacyView =
        ReportViews.verificationFromTemplates(
            Map.of(acId, "Create a workspace with a manager role"),
            List.of(legacyCase),
            Map.of(
                legacyCase.caseId(),
                new ReportViews.CaseExecution(
                    CaseResultStatus.FAIL,
                    "A legacy Step could not be bound.",
                    List.of(
                        narrative(given.stepId(), NarrativeStepStatus.PASS, List.of()),
                        narrative(create.stepId(), NarrativeStepStatus.PASS, List.of()),
                        legacyRuntimeStep),
                    true,
                    Map.of())),
            Map.of(acId, scenarioSteps),
            true,
            List.of(new EvidenceGate("CONTRACT_INTEGRITY", EvidenceVerdict.PASS, null)),
            Instant.EPOCH,
            null,
            Map.of(acId, Map.of(stepId, "void check() { c.verify(\"create\", actual); }")));
    Path legacyBundle = root.resolve("legacy-unbound");
    HtmlBundleWriter.verification(legacyBundle, legacyView, ReportLanguage.EN);
    try (var client = new WebClient(BrowserVersion.CHROME)) {
      client.getOptions().setThrowExceptionOnScriptError(true);
      HtmlPage page = client.getPage(legacyBundle.resolve("index.html").toUri().toURL());
      client.waitForBackgroundJavaScript(100);
      HtmlElement legacy =
          (HtmlElement) page.querySelector("details[data-case-id='legacy-unbound'] .comparison");
      assertNotNull(legacy);
      assertEquals("section", legacy.getTagName());
      assertEquals(1, legacy.querySelectorAll("tbody tr").size());
      assertTrue(legacy.getTextContent().contains("expected.create.data.created.role"));
    }
  }

  @Test
  void problemSummaryDoesNotBorrowDifferenceFromInvalidExpectedSibling(@TempDir Path root)
      throws Exception {
    String acId = "AC-WORKSPACE-ROLE";
    String caseId = "invalid-sibling";
    String stepId = "sample.Workspaces#check()V";
    JsonNode expected = JSON.readTree("{\"response\":{\"role\":\"MANAGER\"}}");
    JsonNode actual = JSON.readTree("{\"response\":{\"role\":\"VIEWER\"}}");
    var operation =
        new OperationTemplate(
            "create",
            "Workspace service",
            "POST",
            "/graphql",
            "",
            "application/json",
            List.of("create"),
            List.of());
    var step =
        new StepTemplate(
            stepId,
            StepPhase.THEN,
            List.of(
                new StepToken(StepTokenKind.PHASE, "THEN"),
                new StepToken(StepTokenKind.LITERAL, "the workspace role is checked")),
            List.of(),
            new SourceRef("src/test/java/example/WorkspaceTest.java", 21, 5),
            "sample.Workspaces",
            List.of(operation),
            List.of());
    var invalid =
        new OperationResult(
            "create",
            OperationResultKind.EXPECTED,
            -1,
            "create",
            OperationResultStatus.INVALID,
            EvidenceValue.present(actual),
            EvidenceValue.present(expected),
            OperationDiagnostic.NONE);
    var failed =
        new OperationResult(
            "create",
            OperationResultKind.EXPECTED,
            -1,
            "create",
            OperationResultStatus.FAILED,
            EvidenceValue.present(actual),
            EvidenceValue.present(expected),
            OperationDiagnostic.NONE);
    var comparison = JsonContractComparison.compare("create", expected, actual);
    var runtimeStep =
        new NarrativeStep(
            stepId,
            "Then the workspace role is checked",
            NarrativeStepStatus.FAIL,
            0,
            List.of(),
            List.of(),
            "",
            List.of(comparison),
            List.of(invalid, failed));
    var row =
        new ToppleCaseData(
            caseId,
            acId,
            CaseVisibility.PUBLIC,
            JSON.readTree("{}"),
            JSON.readTree("{\"create\":{\"response\":{\"role\":\"MANAGER\"}}}"),
            Path.of("cases/workspaces.json"));
    var view =
        ReportViews.verificationFromTemplates(
            Map.of(acId, "Create a workspace with a manager role"),
            List.of(row),
            Map.of(
                caseId,
                new ReportViews.CaseExecution(
                    CaseResultStatus.FAIL,
                    "Recorded result mismatch.",
                    List.of(runtimeStep),
                    true,
                    Map.of())),
            Map.of(acId, List.of(step)),
            true,
            List.of(new EvidenceGate("CONTRACT_INTEGRITY", EvidenceVerdict.PASS, null)),
            Instant.EPOCH,
            null,
            Map.of(acId, Map.of(stepId, "void check() { c.verify(\"create\", actual); }")));
    Path bundle = root.resolve("invalid-sibling");
    HtmlBundleWriter.verification(bundle, view, ReportLanguage.EN);

    try (var client = new WebClient(BrowserVersion.CHROME)) {
      client.getOptions().setThrowExceptionOnScriptError(true);
      HtmlPage page = client.getPage(bundle.resolve("index.html").toUri().toURL());
      client.waitForBackgroundJavaScript(100);
      HtmlElement invalidProblem =
          (HtmlElement) page.querySelector(".problem-detail[data-result-status='INVALID']");
      assertNotNull(invalidProblem);
      assertFalse(
          invalidProblem
              .querySelector(".problem-location")
              .getTextContent()
              .contains("response.role"));
      assertEquals("section", ((HtmlElement) page.querySelector(".comparison")).getTagName());
      assertEquals(1, page.querySelectorAll(".comparison tbody tr").size());
      assertEquals(
          "#verify-case-AC-WORKSPACE-ROLE-1-invalid-sibling-step-1-expected-1",
          ((HtmlElement) invalidProblem.querySelector(".problem-target")).getAttribute("href"));
    }
  }

  @Test
  void verificationSummaryNamesExpectedHttpFieldAndRetainsTheGroupKey(@TempDir Path root)
      throws Exception {
    String acId = "AC-STATUS";
    String stepId = "sample.BrowserStage#start()V";
    var statusStep =
        step(
            stepId,
            StepPhase.GIVEN,
            "the anonymous request returns its status",
            List.of(
                operation(
                    "beforeLogin", "GET", "/api/v1/me", "", List.of("beforeLoginHttp"), List.of())),
            List.of(),
            List.of());
    var statusCase =
        new ToppleCaseData(
            "status-mismatch",
            acId,
            CaseVisibility.PUBLIC,
            JSON.readTree("{}"),
            JSON.readTree("{\"beforeLoginHttp\":{\"status\":418}}"),
            Path.of("cases/status.yml"));
    var execution =
        new ReportViews.CaseExecution(
            CaseResultStatus.FAIL,
            "The response status differs from the case.",
            List.of(
                narrative(
                    stepId,
                    NarrativeStepStatus.FAIL,
                    List.of(
                        expected(
                            "beforeLogin",
                            "beforeLoginHttp",
                            OperationResultStatus.FAILED,
                            "{\"status\":401}",
                            "{\"status\":418}")))),
            true,
            Map.of());
    var verification =
        ReportViews.verificationFromTemplates(
            Map.of(acId, "Return an unauthenticated status"),
            List.of(statusCase),
            Map.of(statusCase.caseId(), execution),
            Map.of(acId, List.of(statusStep)),
            true,
            List.of(new EvidenceGate("CONTRACT_INTEGRITY", EvidenceVerdict.PASS, null)),
            Instant.EPOCH,
            null,
            Map.of(acId, Map.of(stepId, "void start() { readCurrentUser(); }")));
    for (var language : List.of(ReportLanguage.EN, ReportLanguage.ZH_TW)) {
      Path bundle = root.resolve(language.tag());
      HtmlBundleWriter.verification(bundle, verification, language);
      try (var client = new WebClient(BrowserVersion.CHROME)) {
        client.getOptions().setThrowExceptionOnScriptError(true);
        HtmlPage page = client.getPage(bundle.resolve("index.html").toUri().toURL());
        client.waitForBackgroundJavaScript(100);
        HtmlElement problem =
            (HtmlElement) page.querySelector(".problem-detail[data-result-kind='EXPECTED']");
        assertNotNull(problem);
        assertTrue(
            problem
                .querySelector(".problem-target")
                .getTextContent()
                .contains(
                    language == ReportLanguage.EN
                        ? "Case 01 · status-mismatch"
                        : "案例 01 · status-mismatch"));
        assertTrue(
            problem
                .querySelector(".problem-location")
                .getTextContent()
                .contains("GET /api/v1/me · status"));
        assertFalse(
            problem
                .querySelector(".problem-location")
                .getTextContent()
                .contains("beforeLoginHttp"));
        assertEquals(
            "beforeLoginHttp /status",
            ((HtmlElement) problem.querySelector(".problem-location")).getAttribute("title"));
        assertEquals("beforeLoginHttp", problem.getAttribute("data-expected-key"));
        assertTrue(problem.getTextContent().contains("401"));
        assertTrue(problem.getTextContent().contains("418"));
        assertNotNull(problem.querySelector(".problem-source-link"));
      }
    }
  }

  @Test
  void operationInterfacesKeepEveryBindingAndResultDistinctInBothModesAndLocales(@TempDir Path root)
      throws Exception {
    String acId = "AC-OPERATION-READING";
    String stepId = "sample.RequestStage#send()V";
    var inputs =
        List.of(
            new OperationInputBinding(
                "username", OperationInputLocation.FORM, 0, "/inputs/formUsername"),
            new OperationInputBinding(
                "username", OperationInputLocation.QUERY, 1, "/inputs/queryUsername"),
            new OperationInputBinding("tenant", OperationInputLocation.HEADER, 2, "/inputs/locale"),
            new OperationInputBinding("tenant", OperationInputLocation.BODY, 3, "/inputs/payload"),
            new OperationInputBinding("id", OperationInputLocation.PATH, 4, "/inputs/id"),
            new OperationInputBinding(
                "argument", OperationInputLocation.ARGUMENT, 5, "/inputs/argument"));
    var operations =
        List.of(
            new OperationTemplate(
                "form",
                "Identity provider",
                "POST",
                "/sign-in",
                "",
                "application/x-www-form-urlencoded",
                List.of("formResult"),
                List.of(inputs.get(0))),
            new OperationTemplate(
                "query",
                "Search service",
                "GET",
                "/search",
                "",
                "",
                List.of("queryResult", "queryAudit"),
                List.of(inputs.get(1))),
            new OperationTemplate(
                "header",
                "Profile service",
                "GET",
                "/profile",
                "",
                "",
                List.of("headerResult"),
                List.of(inputs.get(2))),
            new OperationTemplate(
                "body",
                "Item service",
                "PUT",
                "/items",
                "",
                "",
                List.of("bodyResult", "bodyAudit"),
                List.of(inputs.get(3))),
            new OperationTemplate(
                "path",
                "Item service",
                "GET",
                "/items/{id}",
                "",
                "",
                List.of("pathResult"),
                List.of(inputs.get(4))),
            new OperationTemplate(
                "argument",
                "user_account",
                "SELECT",
                "",
                "",
                "",
                List.of(
                    "argumentResult",
                    "status",
                    "redactedResult",
                    "preciseValue",
                    "missingValue",
                    "emptyObjectString"),
                List.of(inputs.get(5))));
    var step =
        step(
            stepId,
            StepPhase.WHEN,
            "the request values are sent",
            operations,
            List.of(),
            List.of());
    var notes =
        List.of(
            inputNote(acId, stepId, "header", inputs.get(2), "Tenant selector from Header"),
            inputNote(acId, stepId, "body", inputs.get(3), "Tenant identifier in Body"));
    var row =
        new ToppleCaseData(
            "operation-reader",
            acId,
            CaseVisibility.PUBLIC,
            JSON.readTree(
                "{\"formUsername\":\"bob\",\"queryUsername\":\"alice\",\"locale\":null,\"payload\":0,\"id\":false,\"argument\":\"\"}"),
            JSON.readTree(
                "{\"formResult\":{\"status\":302,\"username\":\"bob\"},\"queryResult\":{\"status\":200},\"queryAudit\":{\"status\":200},\"headerResult\":{\"status\":200},\"bodyResult\":{\"status\":200,\"literal.key\":null},\"bodyAudit\":{\"status\":200},\"pathResult\":{\"status\":200,\"nested\":{\"ready\":false}},\"argumentResult\":\"acct-1\",\"status\":{\"status\":401,\"\":402},\"redactedResult\":{\"token\":\"synthetic-token\"},\"preciseValue\":{\"literal.key\":9007199254740993},\"missingValue\":{},\"emptyObjectString\":{}}"),
            Path.of("cases/operation-reader.yml"));
    var expectedResults =
        List.of(
            expected(
                "form",
                "formResult",
                OperationResultStatus.PASSED,
                "{\"status\":302,\"username\":\"bob\"}",
                "{\"status\":302,\"username\":\"bob\"}"),
            expected(
                "query",
                "queryResult",
                OperationResultStatus.FAILED,
                "{\"status\":418}",
                "{\"status\":200}"),
            expected(
                "query",
                "queryAudit",
                OperationResultStatus.PASSED,
                "{\"status\":200}",
                "{\"status\":200}"),
            expected(
                "header",
                "headerResult",
                OperationResultStatus.PASSED,
                "{\"status\":200}",
                "{\"status\":200}"),
            expected(
                "body",
                "bodyResult",
                OperationResultStatus.PASSED,
                "{\"status\":200,\"literal.key\":null}",
                "{\"status\":200,\"literal.key\":null}"),
            expected(
                "body",
                "bodyAudit",
                OperationResultStatus.PASSED,
                "{\"status\":200}",
                "{\"status\":200}"),
            expected(
                "path",
                "pathResult",
                OperationResultStatus.PASSED,
                "{\"status\":200,\"nested\":{\"ready\":false}}",
                "{\"status\":200,\"nested\":{\"ready\":false}}"),
            expected(
                "argument",
                "argumentResult",
                OperationResultStatus.PASSED,
                "\"acct-1\"",
                "\"acct-1\""),
            expected(
                "argument",
                "status",
                OperationResultStatus.FAILED,
                "401",
                "{\"status\":401,\"\":402}"),
            expected(
                "argument",
                "redactedResult",
                OperationResultStatus.FAILED,
                "{\"token\":\"synthetic-token\"}",
                "{\"token\":\"synthetic-token\"}"),
            expected(
                "argument",
                "preciseValue",
                OperationResultStatus.PASSED,
                "{\"literal.key\":9007199254740993}",
                "{\"literal.key\":9007199254740993}"),
            new OperationResult(
                "argument",
                OperationResultKind.EXPECTED,
                -1,
                "missingValue",
                OperationResultStatus.FAILED,
                EvidenceValue.missing(),
                EvidenceValue.present(JSON.readTree("{}")),
                OperationDiagnostic.NONE),
            expected(
                "argument", "emptyObjectString", OperationResultStatus.FAILED, "\"text\"", "{}"));
    var execution =
        new ReportViews.CaseExecution(
            CaseResultStatus.FAIL,
            "One declared response field differs from its expected value.",
            List.of(narrative(stepId, NarrativeStepStatus.FAIL, expectedResults)),
            true,
            Map.of());
    var review =
        ReportViews.review(
            Map.of(acId, "Read each operation interface"),
            List.of(row),
            Map.of(acId, new ReviewMethod(List.of(), "void send(ToppleCase c) {}")),
            Map.of(acId, List.of(step)),
            Instant.EPOCH,
            null,
            new ApiDescriptionProjection(notes, Map.of()));
    var verification =
        ReportViews.verificationFromTemplates(
            Map.of(acId, "Read each operation interface"),
            List.of(row),
            Map.of(row.caseId(), execution),
            Map.of(acId, List.of(step)),
            true,
            List.of(new EvidenceGate("CONTRACT_INTEGRITY", EvidenceVerdict.PASS, null)),
            Instant.EPOCH,
            null,
            Map.of(acId, Map.of(stepId, "void send() { client.send(); }")),
            new ApiDescriptionProjection(notes, Map.of()));

    for (var language : List.of(ReportLanguage.EN, ReportLanguage.ZH_TW)) {
      Path reviewBundle = root.resolve("review-" + language.tag());
      HtmlBundleWriter.reviewClasses(
          reviewBundle,
          List.of(
              new JavaClassReview(
                  "sample.RequestAcceptanceTest",
                  "Request reading",
                  "",
                  review,
                  Map.of(),
                  Map.of(acId, Map.of(stepId, "void send() { client.send(); }")))),
          language);
      Path verificationBundle = root.resolve("verify-" + language.tag());
      HtmlBundleWriter.verification(verificationBundle, verification, language);

      for (var modeBundle : List.of(reviewBundle, verificationBundle)) {
        try (var client = new WebClient(BrowserVersion.CHROME)) {
          client.getOptions().setThrowExceptionOnScriptError(true);
          HtmlPage index = client.getPage(modeBundle.resolve("index.html").toUri().toURL());
          if (modeBundle.equals(reviewBundle)) {
            index = ((HtmlElement) index.querySelector(".review-class-list a")).click();
          }
          client.waitForBackgroundJavaScript(120);
          HtmlElement story = (HtmlElement) index.querySelector(".case-bdd");
          assertNotNull(story);
          assertEquals(1, story.querySelectorAll(".bdd-keyword").size());
          assertEquals(6, story.querySelectorAll(".bdd-operation").size());
          assertEquals(1, story.querySelectorAll(".bdd-operation-context .bdd-sentence").size());
          assertEquals(1, story.querySelectorAll(".bdd-source-details").size());
          HtmlElement sourceCode = (HtmlElement) story.querySelector(".bdd-source-details pre");
          assertNotNull(sourceCode);
          assertEquals("0", sourceCode.getAttribute("tabindex"));
          assertEquals("region", sourceCode.getAttribute("role"));
          assertEquals(
              language == ReportLanguage.EN ? "Java source code" : "Java 原始碼",
              sourceCode.getAttribute("aria-label"));
          assertTrue(sourceCode.getTextContent().contains("void send() { client.send(); }"));
          assertTrue(
              story
                  .querySelectorAll(
                      ".bdd-inline-difference [tabindex], .bdd-inline-difference [role='region']")
                  .isEmpty());
          assertNotNull(story.querySelector(".bdd-operation-context.bdd-step-summary"));
          assertEquals(
              List.of("form", "query", "header", "body", "path", "argument"),
              story.querySelectorAll(".bdd-operation").stream()
                  .map(node -> ((HtmlElement) node).getAttribute("data-operation-id"))
                  .toList());
          story
              .querySelectorAll(".bdd-operation")
              .forEach(operation -> {
                assertNotNull(operation.querySelector(".bdd-operation-line"));
                assertNotNull(operation.querySelector(".bdd-operation-body"));
              });
          HtmlElement formOperation =
              (HtmlElement) story.querySelector(".bdd-operation[data-operation-id='form']");
          HtmlElement queryOperation =
              (HtmlElement) story.querySelector(".bdd-operation[data-operation-id='query']");
          HtmlElement formInput =
              (HtmlElement)
                  story.querySelector("[data-operation-id='form'] .bdd-operation-values li");
          HtmlElement queryInput =
              (HtmlElement)
                  story.querySelector("[data-operation-id='query'] .bdd-operation-values li");
          HtmlElement headerInput =
              (HtmlElement)
                  story.querySelector("[data-operation-id='header'] .bdd-operation-values li");
          HtmlElement bodyInput =
              (HtmlElement)
                  story.querySelector("[data-operation-id='body'] .bdd-operation-values li");
          assertEquals(
              language == ReportLanguage.EN ? "header" : "標頭（Header）",
              story
                  .querySelector("[data-input-location='HEADER'] .bdd-detail-label")
                  .getTextContent()
                  .trim());
          assertEquals(
              language == ReportLanguage.EN ? "body" : "本文（Body）",
              story
                  .querySelector("[data-input-location='BODY'] .bdd-detail-label")
                  .getTextContent()
                  .trim());
          assertTrue(formInput.getTextContent().contains("username = \"bob\""));
          assertEquals(
              language == ReportLanguage.EN
                  ? "The test declares these inputs. Checking what the client sent requires a"
                      + " separate assertion."
                  : "測試宣告的輸入。實際送出的內容需另行驗證。",
              formOperation.querySelector(".bdd-input-assumption").getTextContent());
          assertTrue(queryInput.getTextContent().contains("username = \"alice\""));
          assertEquals(
              List.of("tenant", "null"),
              headerInput.querySelectorAll("code").stream()
                  .map(node -> node.getTextContent())
                  .toList());
          assertTrue(headerInput.getTextContent().contains("Tenant selector from Header"));
          assertFalse(headerInput.getTextContent().contains("Tenant identifier in Body"));
          assertEquals(
              List.of("tenant", "0"),
              bodyInput.querySelectorAll("code").stream()
                  .map(node -> node.getTextContent())
                  .toList());
          assertTrue(bodyInput.getTextContent().contains("Tenant identifier in Body"));
          assertFalse(bodyInput.getTextContent().contains("Tenant selector from Header"));
          assertEquals(1, formOperation.querySelectorAll(".bdd-operation-values li").size());
          assertEquals(1, queryOperation.querySelectorAll(".bdd-operation-values li").size());
          assertTrue(formOperation.getTextContent().contains("status = 302"));
          assertFalse(formOperation.getTextContent().contains("status = 200"));
          assertFalse(formOperation.getTextContent().contains("formResult"));
          assertTrue(
              queryOperation.querySelectorAll(".bdd-field-name").stream()
                  .anyMatch(node -> node.getTextContent().contains("status")));
          assertTrue(
              queryOperation.querySelectorAll(".bdd-field-value").stream()
                  .anyMatch(node -> node.getTextContent().contains("200")));
          assertEquals(
              List.of("queryResult", "queryAudit"),
              queryOperation.querySelectorAll(".bdd-expected-group").stream()
                  .map(node -> ((HtmlElement) node).getAttribute("data-expected-key"))
                  .toList());
          assertFalse(queryOperation.getTextContent().contains("status = 418"));
          assertFalse(queryOperation.getTextContent().contains("username = \"bob\""));
          assertTrue(
              story.getTextContent().indexOf("the request values are sent")
                  < story.getTextContent().indexOf("POST /sign-in"));
          assertTrue(
              story.getTextContent().indexOf("POST /sign-in")
                  < story.getTextContent().indexOf("GET /search"));
          for (int indexInput = 0; indexInput < inputs.size(); indexInput++) {
            var binding = inputs.get(indexInput);
            String selector =
                "[data-operation-id='"
                    + operations.get(indexInput).id()
                    + "'] .bdd-operation-values li";
            assertEquals(
                binding.in().name(),
                ((HtmlElement) story.querySelector(selector)).getAttribute("data-input-location"));
          }
          assertTrue(story.getTextContent().contains("id = false"));
          assertTrue(story.getTextContent().contains("argument = \"\""));
          assertTrue(story.getTextContent().contains("literal.key"));
          assertTrue(story.getTextContent().contains("[\"literal.key\"]"));
          assertTrue(story.getTextContent().contains("nested.ready"));
          HtmlElement bodyOperation =
              (HtmlElement) story.querySelector(".bdd-operation[data-operation-id='body']");
          assertTrue(bodyOperation.getTextContent().contains("status bodyResult"));
          assertTrue(bodyOperation.getTextContent().contains("status bodyAudit"));
          assertTrue(story.getTextContent().contains("9007199254740993"));
          assertFalse(story.getTextContent().contains("9007199254740992"));
          assertTrue(
              ((HtmlElement)
                      story.querySelector(".bdd-operation-body[data-operation-id='argument']"))
                  .getTextContent()
                  .contains("argumentResult"));
          if (modeBundle.equals(verificationBundle)) {
            HtmlElement failure = (HtmlElement) story.querySelector(".bdd-expected-result.FAILED");
            assertTrue(failure.getTextContent().contains("GET /search"));
            assertTrue(failure.getTextContent().contains("200"));
            assertTrue(failure.getTextContent().contains("418"));
            assertEquals("queryResult", failure.getAttribute("data-expected-key"));
            assertTrue(
                failure.querySelectorAll(".bdd-result-field").stream()
                    .anyMatch(field ->
                        field.getTextContent().contains("200")
                            && field.getTextContent().contains("418")));
            assertNotNull(failure.querySelector("a[href*='-operation-2']"));
            HtmlElement queryResultGroup =
                (HtmlElement)
                    queryOperation.querySelector(
                        ".bdd-expected-group[data-expected-key='queryResult']");
            assertEquals("queryResult", queryResultGroup.getAttribute("data-expected-key"));
            assertEquals(1, queryResultGroup.querySelectorAll("a.bdd-result-link").size());
            assertEquals(
                "#" + failure.getAttribute("id"),
                ((HtmlElement) queryResultGroup.querySelector("a.bdd-result-link"))
                    .getAttribute("href"));
            assertEquals(
                "#" + queryResultGroup.getAttribute("id"),
                ((HtmlElement) failure.querySelector("a")).getAttribute("href"));
            assertTrue(story.querySelectorAll("a a").isEmpty());
            assertTrue(story.querySelectorAll("p div").isEmpty());
            HtmlElement queryAudit =
                (HtmlElement)
                    story.querySelector(
                        ".bdd-expected-result.PASSED[data-expected-key='queryAudit']");
            assertEquals("queryAudit", queryAudit.getAttribute("data-expected-key"));
            assertTrue(queryAudit.getTextContent().contains("status"));
            HtmlElement rootFieldCollision =
                (HtmlElement)
                    story.querySelector(".bdd-expected-result.FAILED[data-expected-key='status']");
            assertEquals(3, rootFieldCollision.querySelectorAll(".bdd-result-field").size());
            String collisionText = rootFieldCollision.getTextContent();
            assertTrue(
                collisionText.contains(language == ReportLanguage.EN ? "whole value" : "整個值"));
            assertTrue(collisionText.contains("status"));
            assertTrue(collisionText.contains("[\"\"]"));
            assertTrue(collisionText.contains(language == ReportLanguage.EN ? "expected" : "預期"));
            assertTrue(collisionText.contains(language == ReportLanguage.EN ? "actual" : "實際"));
            assertFalse(collisionText.contains("= 401"));
            HtmlElement redactedFailure =
                (HtmlElement)
                    story.querySelector(
                        ".bdd-expected-result.FAILED[data-expected-key='redactedResult']");
            String redactedText = redactedFailure.getTextContent();
            assertTrue(redactedText.contains("[REDACTED]"));
            assertTrue(redactedText.contains(language == ReportLanguage.EN ? "expected" : "預期"));
            assertTrue(redactedText.contains(language == ReportLanguage.EN ? "actual" : "實際"));
            assertFalse(redactedText.contains("= [REDACTED]"));
            HtmlElement missingAgainstEmpty =
                (HtmlElement)
                    story.querySelector(
                        ".bdd-expected-result.FAILED[data-expected-key='missingValue']");
            assertTrue(missingAgainstEmpty.getTextContent().contains("{}"));
            assertTrue(
                missingAgainstEmpty
                    .getTextContent()
                    .contains(language == ReportLanguage.EN ? "No case value" : "沒有可用的案例值"));
            assertFalse(missingAgainstEmpty.getTextContent().contains("= {}"));
            HtmlElement stringAgainstEmpty =
                (HtmlElement)
                    story.querySelector(
                        ".bdd-expected-result.FAILED[data-expected-key='emptyObjectString']");
            assertTrue(stringAgainstEmpty.getTextContent().contains("{}"));
            assertTrue(stringAgainstEmpty.getTextContent().contains("\"text\""));
            assertFalse(stringAgainstEmpty.getTextContent().contains("= {}"));
            HtmlElement preciseResult =
                (HtmlElement)
                    story.querySelector(
                        ".bdd-expected-result.PASSED[data-expected-key='preciseValue']");
            assertTrue(preciseResult.getTextContent().contains("[\"literal.key\"]"));
            assertTrue(preciseResult.getTextContent().contains("9007199254740993"));
            assertFalse(preciseResult.getTextContent().contains("9007199254740992"));
            HtmlElement scalarResult =
                (HtmlElement)
                    story.querySelector(".bdd-expected-result[data-expected-key='argumentResult']");
            assertTrue(
                scalarResult
                    .querySelector(".bdd-field-name")
                    .getTextContent()
                    .contains("argumentResult"));
            assertEquals(
                "\"acct-1\"", scalarResult.querySelector(".bdd-field-value code").getTextContent());
            HtmlElement selectResult =
                (HtmlElement)
                    story.querySelector(".bdd-expected-result[data-expected-key='argumentResult']");
            assertTrue(selectResult.getTextContent().contains("SELECT"));
            assertTrue(selectResult.getTextContent().contains("user_account"));
            assertEquals(1, occurrences(selectResult.getTextContent(), "user_account"));
          }
        }
      }
    }
  }

  @Test
  void verificationOpensOperationCasesAndKeepsOrdinaryCasesResultFirst(@TempDir Path root)
      throws Exception {
    var bob = caseRow("oidc-browser-login-bob", "bob");
    var alice = caseRow("oidc-browser-login", "alice");
    String ordinaryAc = "AC-CART-PLAIN";
    var ordinary =
        new ToppleCaseData(
            "plain-checkout",
            ordinaryAc,
            CaseVisibility.PUBLIC,
            JSON.readTree(
                "{\"subtotal\":1000,\"audit\":{\"branch\":\"coupon\",\"weights\":[1,null]}}"),
            JSON.readTree("{\"total\":900,\"explanation\":{\"label\":\"synthetic\"}}"),
            Path.of("cases/checkout.yml"));
    var ordinaryStep =
        step(
            "sample.CheckoutStage#verify()V",
            StepPhase.THEN,
            "the checkout total is verified",
            List.of(),
            List.of(),
            List.of());
    var operationExecution =
        new ReportViews.CaseExecution(
            CaseResultStatus.PASS,
            "",
            scenario().stream()
                .map(step -> narrative(step.stepId(), NarrativeStepStatus.PASS, List.of()))
                .toList(),
            true,
            Map.of());
    var ordinaryExecution =
        new ReportViews.CaseExecution(
            CaseResultStatus.PASS,
            "",
            List.of(narrative(ordinaryStep.stepId(), NarrativeStepStatus.PASS, List.of())),
            true,
            Map.of());
    var verification =
        ReportViews.verificationFromTemplates(
            Map.of(AC, "Authenticate with the identity provider", ordinaryAc, "Apply a coupon"),
            List.of(bob, alice, ordinary),
            Map.of(
                bob.caseId(), operationExecution,
                alice.caseId(), operationExecution,
                ordinary.caseId(), ordinaryExecution),
            Map.of(AC, scenario(), ordinaryAc, List.of(ordinaryStep)),
            true,
            List.of(new EvidenceGate("CONTRACT_INTEGRITY", EvidenceVerdict.PASS, null)),
            Instant.EPOCH,
            null,
            Map.of());
    Path bundle = root.resolve("verify-startup");
    HtmlBundleWriter.verification(bundle, verification);

    try (var client = new WebClient(BrowserVersion.CHROME)) {
      client.getOptions().setThrowExceptionOnScriptError(true);
      HtmlPage page = client.getPage(bundle.resolve("index.html").toUri().toURL());
      client.waitForBackgroundJavaScript(150);

      HtmlElement operationCard = (HtmlElement) page.querySelector("#verification-AC-OIDC-002");
      HtmlElement ordinaryCard = (HtmlElement) page.querySelector("#verification-AC-CART-PLAIN");
      HtmlElement global = (HtmlElement) page.querySelector("[data-global-reading]");
      assertEquals("true", operationCard.getAttribute("data-operation-backed"));
      assertEquals("true", operationCard.getAttribute("data-expanded"));
      assertEquals("false", ordinaryCard.getAttribute("data-expanded"));
      assertEquals(2, operationCard.querySelectorAll("details[data-lazy-case][open]").getLength());
      assertEquals(
          2, operationCard.querySelectorAll("[data-lazy-case][data-loaded='true']").getLength());
      HtmlElement operationCase =
          (HtmlElement) operationCard.querySelector("[data-case-id='oidc-browser-login-bob']");
      HtmlElement operationUnbound =
          (HtmlElement) operationCase.querySelector(".case-unmapped-data");
      assertTrue(operationUnbound.hasAttribute("open"));
      assertTrue(operationUnbound.getTextContent().contains("extraContext.note"));
      assertTrue(operationUnbound.getTextContent().contains("metadata.label"));
      assertEquals(
          "inputs.extraContext.note",
          ((HtmlElement) operationUnbound.querySelector("dt[title='inputs.extraContext.note']"))
              .getAttribute("title"));
      assertEquals(
          0, ordinaryCard.querySelectorAll("[data-lazy-case][data-loaded='true']").getLength());
      assertEquals("mixed", global.getAttribute("data-reading-state"));
      assertEquals("false", global.getAttribute("aria-expanded"));
      assertEquals(null, page.getUrl().getRef());
      assertEquals(
          0,
          page.querySelectorAll(".ac-technical[open], .raw-failure[open], .execution-details[open]")
              .getLength());

      ((HtmlElement) operationCard.querySelector("[data-ac-toggle]")).click();
      assertEquals("false", operationCard.getAttribute("data-expanded"));
      assertEquals("key", global.getAttribute("data-reading-state"));

      HtmlPage deepLinkPage =
          client.getPage(
              bundle
                  .resolve("index.html")
                  .toUri()
                  .resolve("#case-AC-OIDC-002-1-oidc-browser-login-bob")
                  .toURL());
      client.waitForBackgroundJavaScript(150);
      HtmlElement deepLinkedOperation =
          (HtmlElement) deepLinkPage.querySelector("#verification-AC-OIDC-002");
      assertTrue(
          deepLinkPage
              .getUrl()
              .toExternalForm()
              .endsWith("#case-AC-OIDC-002-1-oidc-browser-login-bob"));
      assertEquals("true", deepLinkedOperation.getAttribute("data-expanded"));
      assertEquals(
          2, deepLinkedOperation.querySelectorAll("details[data-lazy-case][open]").getLength());

      HtmlElement deepLinkGlobal =
          (HtmlElement) deepLinkPage.querySelector("[data-global-reading]");
      deepLinkGlobal.click();
      client.waitForBackgroundJavaScript(250);
      assertEquals("true", deepLinkedOperation.getAttribute("data-expanded"));
      assertEquals(
          "true",
          ((HtmlElement) deepLinkPage.querySelector("#verification-AC-CART-PLAIN"))
              .getAttribute("data-expanded"));
      HtmlElement ordinaryExpanded =
          (HtmlElement) deepLinkPage.querySelector("#verification-AC-CART-PLAIN");
      HtmlElement ordinaryCase =
          (HtmlElement) ordinaryExpanded.querySelector("[data-case-id='plain-checkout']");
      HtmlElement ordinaryData = (HtmlElement) ordinaryCase.querySelector(".case-unmapped-data");
      assertTrue(ordinaryData.hasAttribute("open"));
      assertTrue(ordinaryData.getTextContent().contains("audit.branch"));
      assertTrue(ordinaryData.getTextContent().contains("audit.weights[0]"));
      assertTrue(ordinaryData.getTextContent().contains("explanation.label"));
      assertEquals(
          "inputs.audit.branch",
          ((HtmlElement) ordinaryData.querySelector("dt[title='inputs.audit.branch']"))
              .getAttribute("title"));
      assertEquals("expanded", deepLinkGlobal.getAttribute("data-reading-state"));
      assertEquals("true", deepLinkGlobal.getAttribute("aria-expanded"));
    }
  }

  @Test
  void passedAndFailedCasesUseOutcomeAppropriateTechnicalDetailsLabels(@TempDir Path root)
      throws Exception {
    String acId = "AC-CASE-TECHNICAL-DETAILS";
    var passed =
        new ToppleCaseData(
            "passed-row",
            acId,
            CaseVisibility.PUBLIC,
            JSON.readTree("{\"value\":1}"),
            JSON.readTree("{\"result\":1}"),
            Path.of("cases/technical-details.yml"));
    var failed =
        new ToppleCaseData(
            "failed-row",
            acId,
            CaseVisibility.PUBLIC,
            JSON.readTree("{\"value\":2}"),
            JSON.readTree("{\"result\":3}"),
            Path.of("cases/technical-details.yml"));
    var verification =
        ReportViews.verificationFromTemplates(
            Map.of(acId, "Read the case result"),
            List.of(passed, failed),
            Map.of(
                passed.caseId(),
                    new ReportViews.CaseExecution(
                        CaseResultStatus.PASS, "", List.of(), true, Map.of()),
                failed.caseId(),
                    new ReportViews.CaseExecution(
                        CaseResultStatus.FAIL,
                        "The recorded value differs.",
                        List.of(),
                        true,
                        Map.of())),
            Map.of(),
            true,
            List.of(new EvidenceGate("CONTRACT_INTEGRITY", EvidenceVerdict.PASS, null)),
            Instant.EPOCH,
            null,
            Map.of());

    for (var language : List.of(ReportLanguage.EN, ReportLanguage.ZH_TW)) {
      Path bundle = root.resolve("verify-" + language.tag());
      HtmlBundleWriter.verification(bundle, verification, language);
      try (var client = new WebClient(BrowserVersion.CHROME)) {
        client.getOptions().setThrowExceptionOnScriptError(true);
        HtmlPage page = client.getPage(bundle.resolve("index.html").toUri().toURL());
        client.waitForBackgroundJavaScript(100);
        HtmlElement acCard = (HtmlElement) page.querySelector("#verification-" + acId);
        ((HtmlElement) acCard.querySelector("[data-ac-toggle]")).click();
        client.waitForBackgroundJavaScript(100);

        HtmlElement passedCase = (HtmlElement) acCard.querySelector("[data-case-id='passed-row']");
        HtmlElement failedCase = (HtmlElement) acCard.querySelector("[data-case-id='failed-row']");
        HtmlElement passedDetails = (HtmlElement) passedCase.querySelector(".raw-failure");
        HtmlElement failedDetails = (HtmlElement) failedCase.querySelector(".raw-failure");
        assertEquals(
            language == ReportLanguage.EN ? "Show technical details" : "查看技術資料",
            passedDetails.querySelector("summary").getTextContent());
        assertTrue(passedDetails.getAttribute("class").contains("neutral"));
        assertEquals("raw-failure-" + acId + "-1-passed-row", passedDetails.getAttribute("id"));
        assertEquals(
            language == ReportLanguage.EN
                ? "Show raw failure and technical metadata"
                : "查看原始失敗與技術中繼資料",
            failedDetails.querySelector("summary").getTextContent());
        assertTrue(failedDetails.getAttribute("class").contains("has-failure"));
        assertTrue(failedDetails.getTextContent().contains("The recorded value differs."));
        assertEquals("raw-failure-" + acId + "-2-failed-row", failedDetails.getAttribute("id"));
      }
    }
  }

  @Test
  void verificationUsesEachCaseSentenceAndLabelsPredicateReferences(@TempDir Path root)
      throws Exception {
    var bob = caseRow("oidc-browser-login-bob", "bob");
    var alice = caseRow("oidc-browser-login", "alice");
    var templates = scenario();
    var verification =
        ReportViews.verificationFromTemplates(
            Map.of(AC, "Authenticate with the identity provider"),
            List.of(bob, alice),
            Map.of(
                bob.caseId(), sentenceExecution("bob", templates),
                alice.caseId(), sentenceExecution("alice", templates)),
            Map.of(AC, templates),
            true,
            List.of(new EvidenceGate("CONTRACT_INTEGRITY", EvidenceVerdict.PASS, null)),
            Instant.EPOCH,
            null,
            Map.of());

    for (var language : List.of(ReportLanguage.EN, ReportLanguage.ZH_TW)) {
      Path bundle = root.resolve("verify-" + language.tag());
      HtmlBundleWriter.verification(bundle, verification, language);
      try (var client = new WebClient(BrowserVersion.CHROME)) {
        client.getOptions().setThrowExceptionOnScriptError(true);
        HtmlPage page = client.getPage(bundle.resolve("index.html").toUri().toURL());
        client.waitForBackgroundJavaScript(100);

        for (var expected :
            List.of(
                Map.entry("oidc-browser-login-bob", "Given bob has an account"),
                Map.entry("oidc-browser-login", "Given alice has an account"))) {
          HtmlElement card =
              (HtmlElement)
                  page.querySelector(
                      "#case-AC-OIDC-002-"
                          + (expected.getKey().endsWith("bob") ? "1" : "2")
                          + "-"
                          + expected.getKey());
          HtmlElement firstStep = (HtmlElement) card.querySelector(".scenario-step");
          assertEquals(
              language == ReportLanguage.EN ? "Given" : "假設",
              ((HtmlElement) firstStep.querySelector(".bdd-keyword")).getTextContent().trim());
          assertEquals(1, firstStep.querySelectorAll(".bdd-keyword").size());
          assertEquals(
              expected.getValue(),
              ((HtmlElement) firstStep.querySelector(".bdd-sentence")).getTextContent());
          assertFalse(firstStep.getTextContent().contains("<username>"));
          assertEquals(
              "Given <username> has an account",
              verification.acceptanceConditions().getFirst().cases().stream()
                  .filter(row -> row.caseId().equals(expected.getKey()))
                  .findFirst()
                  .orElseThrow()
                  .steps()
                  .getFirst()
                  .sentence());
        }

        HtmlElement bobCard =
            (HtmlElement) page.querySelector("#case-AC-OIDC-002-1-oidc-browser-login-bob");
        HtmlElement inequality =
            (HtmlElement)
                bobCard.querySelector(
                    "#verify-case-AC-OIDC-002-1-oidc-browser-login-bob-step-6-check-2");
        HtmlElement regex =
            (HtmlElement)
                bobCard.querySelector(
                    "#verify-case-AC-OIDC-002-1-oidc-browser-login-bob-step-6-check-3");
        assertTrue(
            inequality
                .querySelector(".bdd-check-values")
                .getTextContent()
                .contains(language == ReportLanguage.EN ? "Reference" : "參照值"));
        assertTrue(
            regex
                .querySelector(".bdd-check-values")
                .getTextContent()
                .contains(language == ReportLanguage.EN ? "Java pattern" : "Java 模式"));
        assertFalse(
            regex
                .querySelector(".bdd-check-values")
                .getTextContent()
                .contains(language == ReportLanguage.EN ? "Expected" : "預期為"));
      }
    }
  }

  @Test
  void sentenceProjectionKeepsOpaqueMissingAndSensitiveArgumentsSafe() throws Exception {
    var row =
        new ToppleCaseData(
            "synthetic-safe-sentence",
            AC,
            CaseVisibility.PUBLIC,
            JSON.readTree("{\"username\":\"alice\",\"password\":\"casevoice-password-sentinel\"}"),
            JSON.readTree("{\"ok\":true}"),
            Path.of("cases/synthetic.yml"));
    var templates =
        List.of(
            argumentStep("opaque", "Username ", new ArgumentBinding(0, "username", "")),
            argumentStep(
                "missing", "Username ", new ArgumentBinding(0, "username", "/inputs/missing")),
            argumentStep(
                "password", "Password: ", new ArgumentBinding(0, "password", "/inputs/password")));
    var verification =
        ReportViews.verificationFromTemplates(
            Map.of(AC, "Synthetic sentence safety"),
            List.of(row),
            Map.of(),
            Map.of(AC, templates),
            true,
            List.of(),
            Instant.EPOCH,
            null,
            Map.of());
    var ac = verification.acceptanceConditions().getFirst();
    var sentences = ac.cases().getFirst().scenarioSentences();
    var review =
        ReportViews.review(
            Map.of(AC, "Synthetic sentence safety"),
            List.of(row),
            Map.of(),
            Map.of(AC, templates),
            Instant.EPOCH,
            null);

    assertEquals(
        List.of("Username <username>", "Username <username>", "Password: [REDACTED]"), sentences);
    assertEquals(
        sentences,
        review.acceptanceConditions().getFirst().cases().getFirst().scenario().stream()
            .map(ScenarioStepProjection::sentence)
            .toList());
    assertEquals("Password: <password>", ac.scenarioSteps().get(2).sentence());
    assertFalse(ReportJson.writeVerification(verification).contains("casevoice-password-sentinel"));
    assertThrows(UnsupportedOperationException.class, () -> sentences.add("changed"));
    assertThrows(
        IllegalArgumentException.class,
        () ->
            new VerificationAcceptanceCondition(
                AC,
                "Synthetic sentence safety",
                CaseResultStatus.NOT_REPORTED,
                ac.cases(),
                List.of(),
                Map.of(),
                List.of(),
                List.of(),
                List.of()));
  }

  @Test
  void omittedVerifyMethodSourceRemainsExplicitlyUnavailable(@TempDir Path root) throws Exception {
    var bob = caseRow("oidc-browser-login-bob", "bob");
    var execution =
        new ReportViews.CaseExecution(
            CaseResultStatus.PASS,
            "",
            List.of(
                narrative("sample.BrowserStage#start()V", NarrativeStepStatus.PASS, List.of()),
                narrative("sample.BrowserStage#beginLogin()V", NarrativeStepStatus.PASS, List.of()),
                narrative(
                    "sample.ProviderStage#submit(Ljava/lang/String;)V",
                    NarrativeStepStatus.PASS,
                    List.of()),
                narrative(PROFILE_STEP, NarrativeStepStatus.PASS, List.of()),
                narrative(READBACK_STEP, NarrativeStepStatus.PASS, List.of()),
                narrative(
                    "sample.AccountStage#optionalAudit()V",
                    NarrativeStepStatus.SKIPPED,
                    List.of())),
            true,
            Map.of());
    var verification =
        ReportViews.verificationFromTemplates(
            Map.of(AC, "Authenticate with the identity provider"),
            List.of(bob),
            Map.of(bob.caseId(), execution),
            Map.of(AC, scenario()),
            true,
            List.of(new EvidenceGate("CONTRACT_INTEGRITY", EvidenceVerdict.PASS, null)),
            Instant.EPOCH,
            null,
            Map.of());
    Path bundle = root.resolve("verify-no-current-source");
    HtmlBundleWriter.verification(bundle, verification);

    try (var client = new WebClient(BrowserVersion.CHROME)) {
      client.getOptions().setThrowExceptionOnScriptError(true);
      HtmlPage page = client.getPage(bundle.resolve("index.html").toUri().toURL());
      client.waitForBackgroundJavaScript(100);
      ((HtmlElement) page.querySelector(".ac-reading-control")).click();
      ((HtmlElement) page.querySelector("#case-AC-OIDC-002-1-oidc-browser-login-bob summary"))
          .click();
      client.waitForBackgroundJavaScript(50);
      HtmlElement source =
          (HtmlElement)
              page.querySelector("#bdd-source-AC-OIDC-002-1-oidc-browser-login-bob-step-4");
      assertNotNull(source);
      assertTrue(source.getTextContent().contains("Java source is unavailable."));
      assertFalse(source.getTextContent().contains("void profile()"));
    }
  }

  private static List<StepTemplate> scenario() {
    return List.of(
        new StepTemplate(
            "sample.BrowserStage#start()V",
            StepPhase.GIVEN,
            List.of(
                new StepToken(StepTokenKind.PHASE, StepPhase.GIVEN.name()),
                new StepToken(StepTokenKind.LITERAL, "Given "),
                new StepToken(StepTokenKind.ARGUMENT, "0"),
                new StepToken(StepTokenKind.LITERAL, " has an account")),
            List.of(new ArgumentBinding(0, "username", "/inputs/username")),
            new SourceRef("src/test/java/example/IdentityAcceptanceTest.java", 20, 5),
            "sample.BrowserStage",
            List.of(
                operation(
                    "beforeLogin", "GET", "/api/v1/me", "", List.of("beforeLoginHttp"), List.of())),
            List.of()),
        step(
            "sample.BrowserStage#beginLogin()V",
            StepPhase.WHEN,
            "login begins",
            List.of(
                operation(
                    "login",
                    "GET",
                    "/oauth2/authorization/entra-id",
                    "",
                    List.of("authorizationHttp"),
                    List.of())),
            List.of(),
            List.of()),
        step(
            "sample.ProviderStage#submit(Ljava/lang/String;)V",
            StepPhase.WHEN,
            "the username is submitted",
            List.of(
                operation("providerPage", "GET", "", "login", List.of("loginFormHttp"), List.of()),
                operation(
                    "form",
                    "POST",
                    "",
                    "providerPage",
                    List.of("formPostHttp"),
                    List.of(
                        new OperationInputBinding(
                            "username", OperationInputLocation.FORM, 0, "/inputs/username"),
                        new OperationInputBinding(
                            "usernameShadow",
                            OperationInputLocation.FORM,
                            1,
                            "/inputs/usernameShadow")))),
            List.of(
                new ArgumentBinding(0, "username", "/inputs/username"),
                new ArgumentBinding(1, "usernameShadow", "/inputs/usernameShadow")),
            List.of()),
        step(
            "sample.BrowserStage#callback()V",
            StepPhase.WHEN,
            "the callback completes",
            List.of(operation("callback", "GET", "", "form", List.of("callbackHttp"), List.of())),
            List.of(),
            List.of()),
        step(
            PROFILE_STEP,
            StepPhase.THEN,
            "the profile is read",
            List.of(
                operation(
                    "profile",
                    "GET",
                    "/api/v1/me",
                    "",
                    List.of("profileHttp", "apiResponse"),
                    List.of())),
            List.of(),
            List.of()),
        step(
            READBACK_STEP,
            StepPhase.THEN,
            "the profile is checked against an independent account",
            List.of(
                operation(
                    "accountReadback",
                    "LOOKUP",
                    "/accounts/by-identity",
                    "",
                    List.of("accountReadback"),
                    List.of())),
            List.of(),
            checks()),
        step(
            "sample.AccountStage#optionalAudit()V",
            StepPhase.THEN,
            "the optional audit is skipped",
            List.of(operation("optionalAudit", "CHECK", "", "", List.of(), List.of())),
            List.of(),
            List.of(
                new OperationCheckTemplate(
                    "optionalAudit",
                    "/status",
                    OperationCheckOperator.NON_BLANK,
                    "",
                    "",
                    "",
                    "",
                    "",
                    0,
                    false))),
        step(
            "sample.AccountStage#verifySession()V",
            StepPhase.THEN,
            "the session response is compared with its case",
            List.of(),
            List.of(),
            List.of()));
  }

  private static StepTemplate step(
      String id,
      StepPhase phase,
      String sentence,
      List<OperationTemplate> operations,
      List<ArgumentBinding> bindings,
      List<OperationCheckTemplate> checks) {
    return new StepTemplate(
        id,
        phase,
        List.of(
            new StepToken(StepTokenKind.PHASE, phase.name()),
            new StepToken(StepTokenKind.LITERAL, sentence)),
        bindings,
        new SourceRef("src/test/java/example/IdentityAcceptanceTest.java", 20, 5),
        "sample.Stage",
        operations,
        checks);
  }

  private static List<OperationCheckTemplate> checks() {
    return List.of(
        new OperationCheckTemplate(
            "profile", "/userId", OperationCheckOperator.NON_BLANK, "", "", "", "", "", 0, false),
        new OperationCheckTemplate(
            "profile",
            "/userId",
            OperationCheckOperator.EQUAL,
            "form",
            "",
            "username",
            "",
            "",
            0,
            true),
        new OperationCheckTemplate(
            "profile",
            "/userId",
            OperationCheckOperator.MATCHES,
            "",
            "",
            "",
            PROFILE_PATTERN,
            "",
            0,
            false),
        new OperationCheckTemplate(
            "profile",
            "/email",
            OperationCheckOperator.EQUAL,
            "accountReadback",
            "/user_account/email",
            "",
            "",
            "",
            0,
            false),
        new OperationCheckTemplate(
            "accountReadback",
            "/user_account/user_id",
            OperationCheckOperator.EQUAL,
            "profile",
            "/userId",
            "",
            "",
            "",
            0,
            false),
        new OperationCheckTemplate(
            "profile", "/missing", OperationCheckOperator.NON_BLANK, "", "", "", "", "", 0, false));
  }

  private static ReportViews.CaseExecution sentenceExecution(
      String username, List<StepTemplate> templates) {
    JsonNode userId = JSON.readTree("\"acct-" + username + "\"");
    JsonNode input = JSON.readTree("\"" + username + "\"");
    var checkResults =
        List.of(
            check("profile", 0, OperationResultStatus.PASSED, userId, null),
            check("profile", 1, OperationResultStatus.PASSED, userId, input),
            check(
                "profile",
                2,
                OperationResultStatus.PASSED,
                userId,
                JSON.readTree("\"acct-[a-z]+\"")),
            check(
                "profile",
                3,
                OperationResultStatus.PASSED,
                JSON.readTree("\"" + username + "@example.invalid\""),
                JSON.readTree("\"" + username + "@example.invalid\"")),
            check("accountReadback", 4, OperationResultStatus.PASSED, userId, userId),
            check("profile", 5, OperationResultStatus.INVALID, null, null));
    List<NarrativeStep> steps =
        templates.stream()
            .map(template -> narrative(template.stepId(), NarrativeStepStatus.PASS, List.of()))
            .toList();
    steps = new java.util.ArrayList<>(steps);
    steps.set(
        0,
        new NarrativeStep(
            templates.getFirst().stepId(),
            "Given <username> has an account",
            NarrativeStepStatus.PASS,
            1,
            List.of(JSON.readTree("\"" + username + "\"")),
            List.of(),
            "",
            List.of(),
            List.of()));
    steps.set(
        5,
        new NarrativeStep(
            templates.get(5).stepId(),
            templates.get(5).stepId(),
            NarrativeStepStatus.PASS,
            1,
            List.of(),
            List.of(),
            "",
            List.of(),
            checkResults));
    return new ReportViews.CaseExecution(CaseResultStatus.PASS, "", steps, true, Map.of());
  }

  private static StepTemplate argumentStep(String id, String prefix, ArgumentBinding binding) {
    return new StepTemplate(
        id,
        StepPhase.GIVEN,
        List.of(
            new StepToken(StepTokenKind.PHASE, StepPhase.GIVEN.name()),
            new StepToken(StepTokenKind.LITERAL, prefix),
            new StepToken(StepTokenKind.ARGUMENT, "0")),
        List.of(binding),
        new SourceRef("src/test/java/example/SyntheticAcceptanceTest.java", 1, 1),
        "example.SyntheticStage",
        List.of(),
        List.of());
  }

  private static OperationCheckTemplate checkTemplate(
      OperationCheckOperator operator, boolean negated, String field) {
    return new OperationCheckTemplate(
        "profile",
        field,
        operator,
        operator == OperationCheckOperator.EQUAL ? "accountReadback" : "",
        operator == OperationCheckOperator.EQUAL ? "/user_account/user_id" : "",
        "",
        List.of(
                    OperationCheckOperator.MATCHES,
                    OperationCheckOperator.FIND,
                    OperationCheckOperator.LOOKING_AT)
                .contains(operator)
            ? "acct-[a-z]+"
            : "",
        "",
        0,
        negated);
  }

  private static OperationTemplate operation(
      String id,
      String method,
      String uri,
      String uriFrom,
      List<String> expected,
      List<OperationInputBinding> inputs) {
    return new OperationTemplate(
        id,
        id.equals("form") ? "Identity provider" : "Application",
        method,
        uri,
        uriFrom,
        id.equals("form") ? "application/x-www-form-urlencoded" : "",
        expected,
        inputs);
  }

  private static ToppleCaseData caseRow(String caseId, String username) {
    return new ToppleCaseData(
        caseId,
        AC,
        CaseVisibility.PUBLIC,
        JSON.readTree(
            "{\"username\":\""
                + username
                + "\",\"usernameShadow\":\"shadow-value\",\"count\":1,\"optional\":null,\"extraContext\":{\"note\":\"unbound\"}}"),
        JSON.readTree(
            "{\"beforeLoginHttp\":{\"status\":401},\"authorizationHttp\":{\"status\":302},\"loginFormHttp\":{\"status\":200,\"usernameFieldPresent\":true},\"formPostHttp\":{\"status\":302},\"callbackHttp\":{\"status\":302},\"profileHttp\":{\"status\":200},\"apiResponse\":{\"value\":\""
                + username
                + "@example.invalid\"},\"accountReadback\":{\"count\":1,\"user_account\":{\"user_id\":\"acct-"
                + username
                + "\",\"email\":\""
                + username
                + "@example.invalid\"}},\"metadata\":{\"label\":\"unmapped expected\"}}"),
        Path.of("cases/oidc.yml"));
  }

  private static OperationNote inputNote(
      String acId, String stepId, String operationId, OperationInputBinding binding, String text) {
    return OperationNote.create(
            new OperationNote.Site(acId, 0, stepId, operationId),
            new OperationNote.Input(binding),
            OperationNote.Origin.OPENAPI,
            text)
        .orElseThrow();
  }

  private static OperationResult check(
      String operation, int index, OperationResultStatus status, JsonNode left, JsonNode right) {
    return new OperationResult(
        operation,
        OperationResultKind.CHECK,
        index,
        "",
        status,
        left == null ? EvidenceValue.missing() : EvidenceValue.present(left),
        right == null ? EvidenceValue.missing() : EvidenceValue.present(right),
        status == OperationResultStatus.INVALID
            ? OperationDiagnostic.OBSERVED_OPERAND_MISSING
            : OperationDiagnostic.NONE);
  }

  private static OperationResult expected(
      String operation, String key, OperationResultStatus status, String actual, String wanted)
      throws Exception {
    return new OperationResult(
        operation,
        OperationResultKind.EXPECTED,
        -1,
        key,
        status,
        EvidenceValue.present(JSON.readTree(actual)),
        EvidenceValue.present(JSON.readTree(wanted)),
        OperationDiagnostic.NONE);
  }

  private static NarrativeStep narrative(
      String id, NarrativeStepStatus status, List<OperationResult> results) {
    return new NarrativeStep(id, id, status, 0, List.of(), List.of(), "", List.of(), results);
  }

  private static int occurrences(String text, String value) {
    return (text.length() - text.replace(value, "").length()) / value.length();
  }

  private static void assertOrder(List<String> texts, String... values) {
    int previous = -1;
    for (String value : values) {
      int next = -1;
      for (int index = previous + 1; index < texts.size(); index++) {
        if (texts.get(index).contains(value)) {
          next = index;
          break;
        }
      }
      assertTrue(
          next > previous, "Expected operation '" + value + "' after occurrence " + previous);
      previous = next;
    }
  }
}
