package io.github.samzhu.topplecat.junit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.samzhu.topplecat.core.OperationCheckOperator;
import io.github.samzhu.topplecat.core.OperationCheckTemplate;
import io.github.samzhu.topplecat.core.OperationDiagnostic;
import io.github.samzhu.topplecat.core.OperationInputLocation;
import io.github.samzhu.topplecat.core.OperationResultStatus;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class OperationCheckEvaluatorTest {
  private static final JsonMapper JSON = JsonMapper.builder().build();

  @Test
  void appliesJavaMatcherWholeSearchAndPrefixModesWithDeclaredFlags() throws Exception {
    var inputs = inputs("Xacct-bob!");

    assertEquals(
        OperationResultStatus.PASSED,
        evaluate(check(OperationCheckOperator.FIND, "acct-[a-z]+", "", 0, false), inputs));
    assertEquals(
        OperationResultStatus.PASSED,
        evaluate(check(OperationCheckOperator.LOOKING_AT, "Xacct", "", 0, false), inputs));
    assertEquals(
        OperationResultStatus.FAILED,
        evaluate(check(OperationCheckOperator.MATCHES, "acct-[a-z]+", "", 0, false), inputs));
    assertEquals(
        OperationResultStatus.PASSED,
        evaluate(
            check(OperationCheckOperator.MATCHES, "acct-bob", "", 2, false), inputs("ACCT-BOB")));
  }

  @Test
  void dynamicPatternUsesCaseInputAndRecordsExactJavaPattern() throws Exception {
    OperationCheckTemplate check =
        new OperationCheckTemplate(
            "profile",
            "/userId",
            OperationCheckOperator.MATCHES,
            "",
            "",
            "",
            "",
            "idPattern",
            0,
            false);
    OperationResultStatus status;
    var result =
        OperationCheckEvaluator.evaluate(
            0,
            check,
            new OperationCheckEvaluator.Inputs(
                Map.of("profile", read("{\"userId\":\"acct-bob\"}")),
                Map.of(),
                Map.of("idPattern", read("\"acct-[a-z]+\""))));
    status = result.status();

    assertEquals(OperationResultStatus.PASSED, status);
    assertTrue(result.right().present());
    assertEquals("acct-[a-z]+", result.right().value().asString());
  }

  @Test
  void missingIsInvalidButPresentNullRemainsAComparableJsonValue() throws Exception {
    OperationCheckTemplate equal =
        new OperationCheckTemplate(
            "profile",
            "/userId",
            OperationCheckOperator.EQUAL,
            "readback",
            "/userId",
            "",
            "",
            "",
            0,
            true);
    var missing =
        OperationCheckEvaluator.evaluate(
            0,
            equal,
            new OperationCheckEvaluator.Inputs(Map.of("profile", read("{}")), Map.of(), Map.of()));
    var nulls =
        OperationCheckEvaluator.evaluate(
            0,
            equal,
            new OperationCheckEvaluator.Inputs(
                Map.of("profile", read("{\"userId\":null}"), "readback", read("{\"userId\":null}")),
                Map.of(),
                Map.of()));

    assertEquals(OperationResultStatus.INVALID, missing.status());
    assertEquals(OperationDiagnostic.OBSERVED_OPERAND_MISSING, missing.diagnostic());
    assertFalse(missing.left().present());
    assertEquals(OperationResultStatus.FAILED, nulls.status());
    assertTrue(nulls.left().present());
    assertTrue(nulls.left().value().isNull());
    assertTrue(nulls.right().present());
    assertTrue(nulls.right().value().isNull());
  }

  @Test
  void negatedNonBlankAcceptsOnlyEmptyOrWhitespaceStrings() throws Exception {
    var check = check(OperationCheckOperator.NON_BLANK, "", "", 0, true);

    for (String value : new String[] {"", " \t\n"}) {
      var result = OperationCheckEvaluator.evaluate(0, check, inputs(value));
      assertEquals(OperationResultStatus.PASSED, result.status());
      assertEquals(OperationDiagnostic.NONE, result.diagnostic());
    }

    var nonBlank = OperationCheckEvaluator.evaluate(0, check, inputs("acct-bob"));
    assertEquals(OperationResultStatus.FAILED, nonBlank.status());
    assertEquals(OperationDiagnostic.NONE, nonBlank.diagnostic());

    for (String json : new String[] {"null", "1", "{}"}) {
      var result =
          OperationCheckEvaluator.evaluate(
              0,
              check,
              new OperationCheckEvaluator.Inputs(
                  Map.of("profile", read("{\"userId\":" + json + "}")), Map.of(), Map.of()));
      assertEquals(OperationResultStatus.INVALID, result.status());
      assertEquals(OperationDiagnostic.NON_BLANK_OPERAND_NOT_STRING, result.diagnostic());
    }

    var missing =
        OperationCheckEvaluator.evaluate(
            0,
            check,
            new OperationCheckEvaluator.Inputs(Map.of("profile", read("{}")), Map.of(), Map.of()));
    assertEquals(OperationResultStatus.INVALID, missing.status());
    assertEquals(OperationDiagnostic.OBSERVED_OPERAND_MISSING, missing.diagnostic());
  }

  @Test
  void malformedDynamicPatternIsInvalidAndNegationCannotTurnItIntoSuccess() throws Exception {
    OperationCheckTemplate check =
        new OperationCheckTemplate(
            "profile",
            "/userId",
            OperationCheckOperator.MATCHES,
            "",
            "",
            "",
            "",
            "pattern",
            0,
            true);
    var result =
        OperationCheckEvaluator.evaluate(
            0,
            check,
            new OperationCheckEvaluator.Inputs(
                Map.of("profile", read("{\"userId\":\"acct-bob\"}")),
                Map.of(),
                Map.of("pattern", read("\"[\""))));

    assertEquals(OperationResultStatus.INVALID, result.status());
    assertEquals(OperationDiagnostic.INVALID_REGEX_SYNTAX, result.diagnostic());
  }

  @Test
  void missingComparisonOperandCannotPassNegation() throws Exception {
    OperationCheckTemplate check =
        new OperationCheckTemplate(
            "profile",
            "/userId",
            OperationCheckOperator.EQUAL,
            "account",
            "/userId",
            "",
            "",
            "",
            0,
            true);
    var result =
        OperationCheckEvaluator.evaluate(
            0,
            check,
            new OperationCheckEvaluator.Inputs(
                Map.of("profile", read("{\"userId\":\"acct-bob\"}")), Map.of(), Map.of()));

    assertEquals(OperationResultStatus.INVALID, result.status());
    assertEquals(OperationDiagnostic.COMPARISON_OPERAND_MISSING, result.diagnostic());
    assertTrue(result.left().present());
    assertFalse(result.right().present());
  }

  @Test
  void missingObservedOperandStillRecordsAnAvailablePattern() throws Exception {
    OperationCheckTemplate check =
        check(OperationCheckOperator.MATCHES, "acct-[a-z]+", "", 0, false);
    var result =
        OperationCheckEvaluator.evaluate(
            0, check, new OperationCheckEvaluator.Inputs(Map.of(), Map.of(), Map.of()));

    assertEquals(OperationResultStatus.INVALID, result.status());
    assertEquals(OperationDiagnostic.OBSERVED_OPERAND_MISSING, result.diagnostic());
    assertFalse(result.left().present());
    assertTrue(result.right().present());
    assertEquals("acct-[a-z]+", result.right().value().asString());
  }

  @Test
  void missingDynamicPatternHasItsOwnTypedReason() throws Exception {
    var check =
        new OperationCheckTemplate(
            "profile",
            "/userId",
            OperationCheckOperator.MATCHES,
            "",
            "",
            "",
            "",
            "pattern",
            0,
            false);
    var result =
        OperationCheckEvaluator.evaluate(
            0,
            check,
            new OperationCheckEvaluator.Inputs(
                Map.of("profile", read("{\"userId\":\"acct-bob\"}")), Map.of(), Map.of()));

    assertEquals(OperationResultStatus.INVALID, result.status());
    assertEquals(OperationDiagnostic.PATTERN_INPUT_MISSING, result.diagnostic());
  }

  @Test
  void regexRejectsNonStringOperandsAndPatternsWithTypedReasons() throws Exception {
    var regex = check(OperationCheckOperator.MATCHES, "acct-[a-z]+", "", 0, true);
    var nonStringOperand =
        OperationCheckEvaluator.evaluate(
            0,
            regex,
            new OperationCheckEvaluator.Inputs(
                Map.of("profile", read("{\"userId\":17}")), Map.of(), Map.of()));
    assertEquals(OperationResultStatus.INVALID, nonStringOperand.status());
    assertEquals(OperationDiagnostic.REGEX_OPERAND_NOT_STRING, nonStringOperand.diagnostic());

    var dynamicPattern =
        new OperationCheckTemplate(
            "profile",
            "/userId",
            OperationCheckOperator.MATCHES,
            "",
            "",
            "",
            "",
            "pattern",
            0,
            true);
    var nonStringPattern =
        OperationCheckEvaluator.evaluate(
            0,
            dynamicPattern,
            new OperationCheckEvaluator.Inputs(
                Map.of("profile", read("{\"userId\":\"acct-bob\"}")),
                Map.of(),
                Map.of("pattern", read("17"))));
    assertEquals(OperationResultStatus.INVALID, nonStringPattern.status());
    assertEquals(OperationDiagnostic.PATTERN_NOT_STRING, nonStringPattern.diagnostic());
  }

  @Test
  void inputSourcePointerProtectsEvidenceAfterComparingTheOriginalValue() throws Exception {
    OperationCheckTemplate check =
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
            false);
    var result =
        OperationCheckEvaluator.evaluate(
            0,
            check,
            new OperationCheckEvaluator.Inputs(
                Map.of("profile", read("{\"userId\":\"oauth-sentinel\"}")),
                Map.of(
                    new OperationCheckEvaluator.InputKey("form", "username"),
                    new OperationCheckEvaluator.BoundInput(
                        read("\"oauth-sentinel\""),
                        OperationInputLocation.FORM,
                        "/inputs/oauth/callback/code")),
                Map.of()));

    assertEquals(OperationResultStatus.PASSED, result.status());
    assertEquals("[REDACTED]", result.right().value().asString());
  }

  @Test
  void selectedCredentialDescendantsAreRedactedAfterTheOriginalComparison() throws Exception {
    OperationCheckTemplate check =
        new OperationCheckTemplate(
            "profile",
            "/headers/Authorization/value",
            OperationCheckOperator.EQUAL,
            "readback",
            "/cookies/0/password/value",
            "",
            "",
            "",
            0,
            false);
    var matching =
        OperationCheckEvaluator.evaluate(
            0,
            check,
            new OperationCheckEvaluator.Inputs(
                Map.of(
                    "profile",
                    read("{\"headers\":{\"Authorization\":{\"value\":\"same-sentinel\"}}}"),
                    "readback",
                    read("{\"cookies\":[{\"password\":{\"value\":\"same-sentinel\"}}]}")),
                Map.of(),
                Map.of()));
    var mismatching =
        OperationCheckEvaluator.evaluate(
            0,
            check,
            new OperationCheckEvaluator.Inputs(
                Map.of(
                    "profile",
                    read("{\"headers\":{\"Authorization\":{\"value\":\"left-sentinel\"}}}"),
                    "readback",
                    read("{\"cookies\":[{\"password\":{\"value\":\"right-sentinel\"}}]}")),
                Map.of(),
                Map.of()));

    assertEquals(OperationResultStatus.PASSED, matching.status());
    assertEquals("[REDACTED]", matching.left().value().asString());
    assertEquals("[REDACTED]", matching.right().value().asString());
    assertEquals(OperationResultStatus.FAILED, mismatching.status());
    assertEquals("[REDACTED]", mismatching.left().value().asString());
    assertEquals("[REDACTED]", mismatching.right().value().asString());
  }

  @Test
  void operationAndInputNamesRemainDistinctWhenTheyContainDelimiters() throws Exception {
    OperationCheckTemplate check =
        new OperationCheckTemplate(
            "profile", "/userId", OperationCheckOperator.EQUAL, "op/a", "", "b", "", "", 0, false);
    var result =
        OperationCheckEvaluator.evaluate(
            0,
            check,
            new OperationCheckEvaluator.Inputs(
                Map.of("profile", read("{\"userId\":\"first\"}")),
                Map.of(
                    new OperationCheckEvaluator.InputKey("op/a", "b"),
                    new OperationCheckEvaluator.BoundInput(
                        read("\"first\""), OperationInputLocation.ARGUMENT, "/inputs/first"),
                    new OperationCheckEvaluator.InputKey("op", "a/b"),
                    new OperationCheckEvaluator.BoundInput(
                        read("\"second\""), OperationInputLocation.ARGUMENT, "/inputs/second")),
                Map.of()));

    assertEquals(OperationResultStatus.PASSED, result.status());
  }

  @Test
  void deepEqualityKeepsMathematicalJsonNumberSemantics() throws Exception {
    OperationCheckTemplate check =
        new OperationCheckTemplate(
            "profile",
            "/status",
            OperationCheckOperator.EQUAL,
            "readback",
            "/status",
            "",
            "",
            "",
            0,
            false);
    var result =
        OperationCheckEvaluator.evaluate(
            0,
            check,
            new OperationCheckEvaluator.Inputs(
                Map.of(
                    "profile", read("{\"status\":200}"), "readback", read("{\"status\":200.00}")),
                Map.of(),
                Map.of()));

    assertEquals(OperationResultStatus.PASSED, result.status());
  }

  @Test
  void dynamicInvalidPatternReportsSafeSyntaxFailure() throws Exception {
    String sensitivePattern = "private-sentinel-[";
    var result =
        OperationCheckEvaluator.evaluate(
            0,
            check(OperationCheckOperator.MATCHES, "", "pattern", 0, true),
            new OperationCheckEvaluator.Inputs(
                Map.of("profile", read("{\"userId\":\"acct-bob\"}")),
                Map.of(),
                Map.of("pattern", read(JSON.writeValueAsString(sensitivePattern)))));

    assertEquals(OperationResultStatus.INVALID, result.status());
    assertEquals(OperationDiagnostic.INVALID_REGEX_SYNTAX, result.diagnostic());
    assertFalse(result.diagnostic().safeMessage().contains("private-sentinel"));
  }

  private static OperationCheckTemplate check(
      OperationCheckOperator operator,
      String pattern,
      String patternInput,
      int flags,
      boolean negated) {
    return new OperationCheckTemplate(
        "profile", "/userId", operator, "", "", "", pattern, patternInput, flags, negated);
  }

  private static OperationCheckEvaluator.Inputs inputs(String userId) throws Exception {
    return new OperationCheckEvaluator.Inputs(
        Map.of("profile", read("{\"userId\":" + JSON.writeValueAsString(userId) + "}")),
        Map.of(),
        Map.of());
  }

  private static OperationResultStatus evaluate(
      OperationCheckTemplate check, OperationCheckEvaluator.Inputs inputs) {
    return OperationCheckEvaluator.evaluate(0, check, inputs).status();
  }

  private static JsonNode read(String json) throws Exception {
    return JSON.readTree(json);
  }
}
