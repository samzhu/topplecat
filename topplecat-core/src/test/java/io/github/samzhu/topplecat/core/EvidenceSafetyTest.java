package io.github.samzhu.topplecat.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class EvidenceSafetyTest {
  private static final JsonMapper JSON = JsonMapper.builder().build();

  @Test
  void projectsStructuredSecretsWithoutChangingBusinessCodeStateOrInputTree() throws Exception {
    JsonNode source =
        JSON.readTree(
            """
            {
              "headers": {"Authorization": "Bearer bearer-sentinel", "Cookie": "sid=cookie-sentinel"},
              "form": {"code": "oauth-code-sentinel", "state": "oauth-state-sentinel"},
              "account": {"code": "business-code", "state": "business-state"},
              "operations": {"password": "operation-field-sentinel"},
              "bearer": "standalone-bearer-sentinel",
              "bearerToken": "standalone-bearer-token-sentinel",
              "credentials": {"businessField": "credential-context-sentinel"},
              "refresh_token": "refresh-sentinel",
              "replayToken": "property-replay-synthetic",
              "count": 2,
              "missing": null
            }
            """);

    JsonNode safe = EvidenceSafety.safeProjection(source);

    assertNotSame(source, safe);
    assertEquals("Bearer bearer-sentinel", source.at("/headers/Authorization").asString());
    assertEquals("[REDACTED]", safe.at("/headers/Authorization").asString());
    assertEquals("[REDACTED]", safe.at("/headers/Cookie").asString());
    assertEquals("[REDACTED]", safe.at("/form/code").asString());
    assertEquals("[REDACTED]", safe.at("/form/state").asString());
    assertEquals("business-code", safe.at("/account/code").asString());
    assertEquals("business-state", safe.at("/account/state").asString());
    assertEquals("[REDACTED]", safe.at("/operations/password").asString());
    assertEquals("[REDACTED]", safe.get("bearer").asString());
    assertEquals("[REDACTED]", safe.get("bearerToken").asString());
    assertEquals("[REDACTED]", safe.get("credentials").asString());
    assertEquals("[REDACTED]", safe.get("refresh_token").asString());
    assertEquals("property-replay-synthetic", safe.get("replayToken").asString());
    assertEquals(2, safe.get("count").asInt());
    assertTrue(safe.get("missing").isNull());
    assertFalse(safe.toString().contains("sentinel"));
  }

  @Test
  void safeTextHandlesAuthorizationCookiesNamedSecretsAndEncodedOauthUrls() {
    String source =
        "Authorization: Basic basic-sentinel\n"
            + "Set-Cookie: sid=cookie-sentinel; Path=/\n"
            + "Authorization: Bearer header-sentinel. password=named-sentinel.\n"
            + "https://login.example/callback?code=oauth%2Dsentinel&amp;state=state-sentinel&amp;next=home"
            + " password=plain-sentinel &quot;access_token&quot;: &quot;html-token-sentinel&quot;"
            + " bearer=plain-bearer-sentinel bearerToken=plain-bearer-token-sentinel"
            + " Authorization&#58; Bearer html-auth-sentinel"
            + " Authorization%3A%20Bearer%20percent-auth-sentinel"
            + " access_token%3Dpercent-token-sentinel OAuth callback failed with"
            + " code=exception-code-sentinel state=exception-state-sentinel";

    String safe = EvidenceSafety.safeText(source);

    assertFalse(safe.contains("basic-sentinel"));
    assertFalse(safe.contains("cookie-sentinel"));
    assertTrue(safe.contains("password=[REDACTED]."));
    assertFalse(safe.contains("oauth%2Dsentinel"));
    assertFalse(safe.contains("state-sentinel"));
    assertFalse(safe.contains("plain-sentinel"));
    assertFalse(safe.contains("html-token-sentinel"));
    assertFalse(safe.contains("plain-bearer-sentinel"));
    assertFalse(safe.contains("plain-bearer-token-sentinel"));
    assertTrue(safe.contains("&quot;[REDACTED]&quot;"));
    assertFalse(safe.contains("html-auth-sentinel"));
    assertFalse(safe.contains("percent-auth-sentinel"));
    assertFalse(safe.contains("percent-token-sentinel"));
    assertFalse(safe.contains("exception-code-sentinel"));
    assertFalse(safe.contains("exception-state-sentinel"));
    assertTrue(safe.contains("next=home"));
    assertTrue(safe.contains("[REDACTED]"));
  }

  @Test
  void safeTextProtectsRawJsonAndJavaStringCredentialsWithoutMaskingNearbyBusinessValues() {
    String source =
        "{\"client_secret\":\"json-secret-sentinel\", \"account\": {\"code\": \"business-code\"}}\n"
            + "{\"private_key\":\"apostrophe'secret-sentinel\"}\n"
            + "String body = \"{\\\"access_token\\\":\\\"java-token-sentinel\\\"}\";\n"
            + "{\"oauth\":{\"code\":\"oauth-json-code-sentinel\"},\"account\":{\"code\":\"business-json-code\"}}\n"
            + "String callback ="
            + " \"{\\\"oauth\\\":{\\\"state\\\":\\\"java-oauth-state-sentinel\\\"},\\\"account\\\":{\\\"state\\\":\\\"java-business-state\\\"}}\";\n"
            + "OAuth callback code=oauth-code-sentinel\n"
            + "Problem code=problem-code\n"
            + "numeric example: 12345678901234567890.1250";

    String safe = EvidenceSafety.safeText(source);

    assertFalse(safe.contains("json-secret-sentinel"));
    assertFalse(safe.contains("apostrophe'secret-sentinel"));
    assertFalse(safe.contains("java-token-sentinel"));
    assertFalse(safe.contains("oauth-json-code-sentinel"));
    assertFalse(safe.contains("java-oauth-state-sentinel"));
    assertFalse(safe.contains("oauth-code-sentinel"));
    assertTrue(safe.contains("\"code\": \"business-code\""));
    assertTrue(safe.contains("business-json-code"));
    assertTrue(safe.contains("java-business-state"));
    assertTrue(safe.contains("Problem code=problem-code"));
    assertTrue(safe.contains("12345678901234567890.1250"));
  }

  @Test
  void safeTextMasksUriUserInfoAndSensitiveFragmentsWithoutChangingBenignUriParts() {
    String source =
        "Markdown"
            + " [callback](https://user:uri-password-sentinel@service.invalid/callback?next=%2Fhome#section)"
            + " https://service.invalid/callback#access_token=fragment-token-sentinel&state=fragment-state-sentinel"
            + " /profile/alice@example.invalid?mail=alice@example.invalid#section";

    String safe = EvidenceSafety.safeText(source);

    assertFalse(safe.contains("uri-password-sentinel"));
    assertFalse(safe.contains("user:uri-password-sentinel"));
    assertFalse(safe.contains("fragment-token-sentinel"));
    assertFalse(safe.contains("fragment-state-sentinel"));
    assertTrue(safe.contains("https://[REDACTED]@service.invalid/callback?next=%2Fhome#section"));
    assertTrue(safe.contains("#access_token=[REDACTED]"));
    assertTrue(safe.contains("&state=[REDACTED]"));
    assertTrue(safe.contains("/profile/alice@example.invalid?mail=alice@example.invalid#section"));
    assertEquals(
        "callback?access_token=[REDACTED]",
        EvidenceSafety.safeText("callback?access_token=relative-token-sentinel"));
    assertEquals("?state=[REDACTED]", EvidenceSafety.safeText("?state=relative-state-sentinel"));
    assertEquals(
        "#access_token=[REDACTED]",
        EvidenceSafety.safeText("#access_token=relative-fragment-sentinel"));
    assertEquals("Problem code=problem-code", EvidenceSafety.safeText("Problem code=problem-code"));
    assertEquals(
        "Exception text with ?state=ordinary-state",
        EvidenceSafety.safeText("Exception text with ?state=ordinary-state"));
  }

  @Test
  void safeProjectionMasksSelectedUriTextAndPreservesBenignEscaping() throws Exception {
    JsonNode source =
        JSON.readTree(
            """
            {"uri":"https://user:projection-password-sentinel@service.invalid/callback?access_token=projection-token-sentinel&amp;next=%2Fhome#section",
             "relativeQuery":"callback?access_token=projection-relative-token-sentinel",
             "relativeFragment":"#state=projection-relative-state-sentinel",
             "businessCode":"problem.code=invalid"}
            """);

    JsonNode safe = EvidenceSafety.safeProjection(source);

    String uri = safe.get("uri").asString();
    assertFalse(uri.contains("projection-password-sentinel"));
    assertFalse(uri.contains("projection-token-sentinel"));
    assertTrue(uri.contains("https://[REDACTED]@service.invalid/callback"));
    assertTrue(uri.contains("?access_token=[REDACTED]"));
    assertTrue(uri.contains("&amp;next=%2Fhome#section"));
    assertEquals("callback?access_token=[REDACTED]", safe.get("relativeQuery").asString());
    assertEquals("#state=[REDACTED]", safe.get("relativeFragment").asString());
    assertEquals("problem.code=invalid", safe.get("businessCode").asString());
  }

  @Test
  void projectionPreservesNumericLexemesAndDoesNotMutateTheInput() throws Exception {
    JsonNode source =
        JSON.createObjectNode().put("amount", new BigDecimal("12345678901234567890.1250"));

    JsonNode safe = EvidenceSafety.safeProjection(source);

    assertEquals("12345678901234567890.1250", safe.get("amount").toString());
    assertEquals("12345678901234567890.1250", source.get("amount").toString());
  }

  @Test
  void sensitiveKeyChecksNeedOauthContextForCodeAndState() {
    assertTrue(EvidenceSafety.isSensitiveKey("code", "/request/query/code"));
    assertTrue(EvidenceSafety.isSensitivePointer("/callback/state"));
    assertTrue(EvidenceSafety.isSensitiveKey("bearer", "/inputs/bearer"));
    assertTrue(EvidenceSafety.isSensitiveKey("bearerToken", "/inputs/bearerToken"));
    assertTrue(EvidenceSafety.isSensitivePointer("/inputs/credentials/refreshToken"));
    assertFalse(EvidenceSafety.isSensitiveKey("code", "/account/code"));
    assertFalse(EvidenceSafety.isSensitivePointer("/business/state"));
  }

  @Test
  void uriCredentialClassificationKeepsBenignAddressingAndRecognizesEncodedNames() {
    assertTrue(
        EvidenceSafetyNames.hasSensitiveUriCredential("/callback?access%5Ftoken=synthetic-value"));
    assertTrue(
        EvidenceSafetyNames.hasSensitiveUriCredential(
            "//user:synthetic-network-path-value@service.invalid/profile"));
    assertTrue(
        EvidenceSafetyNames.hasSensitiveUriCredential(
            "/profile/{id}?access_token=synthetic-template-value"));
    assertTrue(
        EvidenceSafetyNames.hasSensitiveUriCredential("callback?access_token=synthetic-value"));
    assertTrue(EvidenceSafetyNames.hasSensitiveUriCredential("?state=synthetic-value"));
    assertTrue(EvidenceSafetyNames.hasSensitiveUriCredential("#access_token=synthetic-value"));
    assertTrue(
        EvidenceSafetyNames.hasSensitiveUriCredential(
            "https://service.invalid/callback#state=synthetic-value"));
    assertFalse(
        EvidenceSafetyNames.hasSensitiveUriCredential(
            "/profile/alice@example.invalid?mail=alice@example.invalid&problem.code=invalid#section"));
    assertFalse(
        EvidenceSafetyNames.hasSensitiveUriCredential("exception text with ?access_token=value"));
    assertFalse(
        EvidenceSafetyNames.hasSensitiveUriCredential(
            "/profile/alice@example.invalid?note=value with spaces"));
  }

  @Test
  void selectedScalarsStayProtectedWhenAnAncestorIsCredentialNamed() throws Exception {
    JsonNode authorization = JSON.readTree("\"Bearer authorization-sentinel\"");
    JsonNode cookiePassword = JSON.readTree("\"cookie-password-sentinel\"");
    JsonNode operationStatus = JSON.readTree("200");

    JsonNode safeAuthorization =
        EvidenceValue.present(authorization, "/operations/profile/headers/Authorization/value")
            .value();
    JsonNode safeCookiePassword =
        EvidenceValue.present(cookiePassword, "/operations/profile/cookies/0/password/value")
            .value();
    JsonNode safeOperationStatus =
        EvidenceValue.present(operationStatus, "/operations/authorization/status").value();

    assertEquals("[REDACTED]", safeAuthorization.asString());
    assertEquals("[REDACTED]", safeCookiePassword.asString());
    assertEquals(200, safeOperationStatus.intValue());
  }
}
