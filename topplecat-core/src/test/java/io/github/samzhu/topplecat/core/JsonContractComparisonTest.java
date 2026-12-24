package io.github.samzhu.topplecat.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class JsonContractComparisonTest {
  private static final JsonMapper JSON = JsonMapper.builder().build();

  @Test
  void distinguishesNestedChangedMissingAndUnexpectedValuesInDeterministicPaths() throws Exception {
    ExpectedActualComparison comparison =
        JsonContractComparison.compare(
            "receipt",
            JSON.readTree(
                """
                {"lines":[{"total":10},{"total":20}],"required":true,"unchanged":200.00}
                """),
            JSON.readTree(
                """
                {"lines":[{"total":10},{"total":21},{"extra":"x"}],"unexpected":false,"unchanged":200}
                """));

    assertEquals(
        List.of(
            "expected.receipt.lines[1].total",
            "expected.receipt.lines[2]",
            "expected.receipt.required",
            "expected.receipt.unexpected"),
        comparison.differences().stream().map(ExpectedActualDifference::path).toList());
    assertEquals(
        List.of(
            ExpectedActualDifference.Kind.CHANGED,
            ExpectedActualDifference.Kind.UNEXPECTED_ACTUAL,
            ExpectedActualDifference.Kind.MISSING_EXPECTED,
            ExpectedActualDifference.Kind.UNEXPECTED_ACTUAL),
        comparison.differences().stream().map(ExpectedActualDifference::kind).toList());
    assertTrue(
        JsonContractComparison.equivalent(JSON.readTree("200.00"), JSON.readTree("200")),
        "mathematical JSON numeric equality remains authoritative");
  }

  @Test
  void credentialDifferencesAreProjectedWithTheirOriginalPointerContext() throws Exception {
    ExpectedActualComparison comparison =
        JsonContractComparison.compare(
            "payload",
            JSON.readTree(
                """
                {"headers":{"Authorization":{"value":"expected-auth"}},
                 "items":[{"password":{"a.b/'slash~":"expected-password"}}],
                 "status":{"code":"problem.code","url":"https://example.test/status"}}
                """),
            JSON.readTree(
                """
                {"headers":{"Authorization":{"value":"actual-auth"}},
                 "items":[{"password":{"a.b/'slash~":"actual-password"}}],
                 "status":{"code":"other.code","url":"https://example.test/other"}}
                """));

    assertEquals(
        List.of(
            "expected.payload.headers.Authorization.value",
            "expected.payload.items[0].password.['a.b/\\'slash~']",
            "expected.payload.status.code",
            "expected.payload.status.url"),
        comparison.differences().stream().map(ExpectedActualDifference::path).toList());
    assertEquals("[REDACTED]", comparison.differences().get(0).expected().asString());
    assertEquals("[REDACTED]", comparison.differences().get(0).actual().asString());
    assertEquals("[REDACTED]", comparison.differences().get(1).expected().asString());
    assertEquals("[REDACTED]", comparison.differences().get(1).actual().asString());
    assertEquals("problem.code", comparison.differences().get(2).expected().asString());
    assertEquals("other.code", comparison.differences().get(2).actual().asString());
    assertEquals(
        "https://example.test/status", comparison.differences().get(3).expected().asString());
    assertEquals("https://example.test/other", comparison.differences().get(3).actual().asString());
  }

  @Test
  void masksDifferingCredentialValuesOnlyAfterRawEqualityFindsTheMismatch() throws Exception {
    var expected = JSON.readTree("{\"headers\":{\"Authorization\":{\"value\":\"same\"}}}");
    var actual = JSON.readTree("{\"headers\":{\"Authorization\":{\"value\":\"different\"}}}");

    assertFalse(JsonContractComparison.equivalent(expected, actual));

    ExpectedActualComparison comparison =
        JsonContractComparison.compare("payload", expected, actual);

    assertEquals(1, comparison.differences().size());
    assertEquals("[REDACTED]", comparison.differences().getFirst().expected().asString());
    assertEquals("[REDACTED]", comparison.differences().getFirst().actual().asString());
  }

  @Test
  void masksSensitiveValuesForMissingUnexpectedAndTypeChangedDifferences() throws Exception {
    ExpectedActualComparison comparison =
        JsonContractComparison.compare(
            "payload",
            JSON.readTree(
                """
                {"Authorization":{"value":"missing-auth"},
                 "password":{"value":"changed-password"},
                 "Cookie":{}}
                """),
            JSON.readTree(
                """
                {"password":"changed-password-actual",
                 "Cookie":{"value":"unexpected-cookie"}}
                """));

    assertEquals(
        List.of(
            ExpectedActualDifference.Kind.MISSING_EXPECTED,
            ExpectedActualDifference.Kind.UNEXPECTED_ACTUAL,
            ExpectedActualDifference.Kind.CHANGED),
        comparison.differences().stream().map(ExpectedActualDifference::kind).toList());
    assertEquals("[REDACTED]", comparison.differences().get(0).expected().asString());
    assertEquals("[REDACTED]", comparison.differences().get(1).actual().asString());
    assertEquals("[REDACTED]", comparison.differences().get(2).expected().asString());
    assertEquals("[REDACTED]", comparison.differences().get(2).actual().asString());
  }

  @Test
  void keepsMissingDistinctFromJsonNullInsideCredentialFields() throws Exception {
    ExpectedActualComparison comparison =
        JsonContractComparison.compare(
            "payload",
            JSON.readTree("{\"Authorization\":{\"value\":null}}"),
            JSON.readTree("{\"Authorization\":{}}"));

    ExpectedActualDifference difference = comparison.differences().getFirst();
    assertEquals(ExpectedActualDifference.Kind.MISSING_EXPECTED, difference.kind());
    assertTrue(difference.expected().isNull());
    assertNull(difference.actual());
  }
}
