package io.github.samzhu.topplecat.junit;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.samzhu.topplecat.core.CaseVisibility;
import io.github.samzhu.topplecat.core.ExpectedActualComparison;
import io.github.samzhu.topplecat.core.OperationResult;
import io.github.samzhu.topplecat.core.OperationResultKind;
import io.github.samzhu.topplecat.core.OperationResultStatus;
import io.github.samzhu.topplecat.core.ToppleCaseData;
import io.github.samzhu.topplecat.core.ToppleCatException;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class ToppleCaseTest {
  private static final JsonMapper JSON = JsonMapper.builder().build();

  @Test
  void injectsNestedDtosAndVerifiesStructuredExpectedValues() throws Exception {
    ToppleCase testCase =
        testCase(
            """
            {"cart":{"items":[{"sku":"book","quantity":2}],"subtotal":500},
             "expectedReceipt":{"discount":100,"discountedSubtotal":400}}
            """,
            """
            {"receipt":{"discount":100,"discountedSubtotal":400}}
            """);

    Cart cart = testCase.input("cart", Cart.class);
    Receipt receipt = testCase.input("expectedReceipt", Receipt.class);
    testCase.verify("receipt", receipt);

    assertEquals("book", cart.items().getFirst().sku());
    assertEquals(ExpectedConsumption.ASSERTED, testCase.expectedConsumption().get("receipt"));
  }

  @Test
  void readingExpectedDoesNotCountAsVerification() throws Exception {
    ToppleCase testCase = testCase("{\"subtotal\":500}", "{\"discount\":100}");

    assertEquals(100, testCase.expected("discount", Integer.class));

    assertEquals(ExpectedConsumption.READ, testCase.expectedConsumption().get("discount"));
  }

  @Test
  void reportsAUsefulMismatch() throws Exception {
    ToppleCase testCase = testCase("{\"subtotal\":500}", "{\"discount\":100}");

    AssertionError error =
        assertThrows(AssertionError.class, () -> testCase.verify("discount", 99));

    assertEquals(true, error.getMessage().contains("expected.discount"));
  }

  @Test
  void conversionFailureRedactsUriCredentialsFromExceptionText() throws Exception {
    ToppleCase testCase =
        testCase(
            """
            {"payload":"https://user:exception-password-sentinel@service.invalid/callback#access_token=exception-token-sentinel&state=exception-state-sentinel"}
            """,
            "{\"ok\":true}");

    ToppleCatException error =
        assertThrows(ToppleCatException.class, () -> testCase.input("payload", Payload.class));

    assertFalse(error.getMessage().contains("exception-password-sentinel"));
    assertFalse(error.getMessage().contains("exception-token-sentinel"));
    assertFalse(error.getMessage().contains("exception-state-sentinel"));
  }

  @Test
  void mappedMismatchRecordsSafeOperandsAndPreservesWholeKeyConsumption() throws Exception {
    ToppleCase testCase = testCase("{}", "{\"access_token\":\"expected-sentinel\"}");
    List<OperationResult> results = new ArrayList<>();
    testCase.bindRuntimeEvidence(
        ignored -> {}, results::add, Map.of("access_token", "profile"), (key, operation) -> {});

    AssertionError error =
        assertThrows(
            AssertionError.class, () -> testCase.verify("access_token", "actual-sentinel"));

    assertFalse(error.getMessage().contains("expected-sentinel"));
    assertFalse(error.getMessage().contains("actual-sentinel"));
    assertEquals(ExpectedConsumption.ASSERTED, testCase.expectedConsumption().get("access_token"));
    assertEquals(1, results.size());
    assertEquals("profile", results.getFirst().operationId());
    assertEquals(OperationResultKind.EXPECTED, results.getFirst().kind());
    assertEquals(OperationResultStatus.FAILED, results.getFirst().status());
    assertEquals("[REDACTED]", results.getFirst().left().value().asString());
    assertEquals("[REDACTED]", results.getFirst().right().value().asString());
  }

  @Test
  void verifyKeepsNestedCredentialMismatchFailedAndRecordsOnlyMaskedOperands() throws Exception {
    ToppleCase testCase =
        testCase(
            "{}",
            """
            {"payload":{"headers":{"Authorization":{"value":"expected-auth-sentinel"}},
             "status":{"code":"problem.code"}}}
            """);
    List<ExpectedActualComparison> comparisons = new ArrayList<>();
    testCase.bindRuntimeEvidence(comparisons::add, ignored -> {}, Map.of(), (key, operation) -> {});

    AssertionError failure =
        assertThrows(
            AssertionError.class,
            () ->
                testCase.verify(
                    "payload",
                    JSON.readTree(
                        """
                        {"headers":{"Authorization":{"value":"actual-auth-sentinel"}},
                         "status":{"code":"different.code"}}
                        """)));

    assertFalse(failure.getMessage().contains("expected-auth-sentinel"));
    assertFalse(failure.getMessage().contains("actual-auth-sentinel"));
    assertEquals(ExpectedConsumption.ASSERTED, testCase.expectedConsumption().get("payload"));
    assertEquals(1, comparisons.size());
    assertEquals(
        "[REDACTED]", comparisons.getFirst().differences().getFirst().expected().asString());
    assertEquals("[REDACTED]", comparisons.getFirst().differences().getFirst().actual().asString());
    assertEquals("problem.code", comparisons.getFirst().differences().get(1).expected().asString());
    assertEquals("different.code", comparisons.getFirst().differences().get(1).actual().asString());
  }

  @Test
  void failedVerificationIsAssertedButLaterUnreachedValuesStayUntouched() throws Exception {
    ToppleCase testCase = testCase("{}", "{\"discount\":100,\"total\":900}");

    assertThrows(
        AssertionError.class,
        () -> {
          testCase.verify("discount", 99);
          testCase.verify("total", 900);
        });

    assertEquals(ExpectedConsumption.ASSERTED, testCase.expectedConsumption().get("discount"));
    assertEquals(ExpectedConsumption.UNTOUCHED, testCase.expectedConsumption().get("total"));
  }

  @Test
  void assertAllLetsIndependentVerificationsRecordEveryAttempt() throws Exception {
    ToppleCase testCase = testCase("{}", "{\"discount\":100,\"total\":900}");

    assertThrows(
        AssertionError.class,
        () ->
            assertAll(() -> testCase.verify("discount", 99), () -> testCase.verify("total", 899)));

    assertEquals(ExpectedConsumption.ASSERTED, testCase.expectedConsumption().get("discount"));
    assertEquals(ExpectedConsumption.ASSERTED, testCase.expectedConsumption().get("total"));
  }

  @Test
  void numericContractAcceptsMathematicallyEqualValuesWithDifferentScale() throws Exception {
    ToppleCase testCase = testCase("{}", "{\"amount\":200}");

    testCase.verify("amount", new BigDecimal("200.00"));

    assertEquals(ExpectedConsumption.ASSERTED, testCase.expectedConsumption().get("amount"));
  }

  @Test
  void numericContractAcceptsNestedMathematicallyEqualValuesWithDifferentScale() throws Exception {
    ToppleCase testCase =
        testCase(
            "{}",
            """
            {"receipt":{"subtotal":1,"components":[1.0,{"tax":1.00}]}}
            """);

    testCase.verify(
        "receipt",
        Map.of(
            "subtotal",
            new BigDecimal("1.00"),
            "components",
            List.of(new BigDecimal("1.000"), Map.of("tax", new BigDecimal("1.0")))));

    assertEquals(ExpectedConsumption.ASSERTED, testCase.expectedConsumption().get("receipt"));
  }

  @Test
  void numericContractRejectsMathematicallyDifferentValues() throws Exception {
    ToppleCase testCase = testCase("{}", "{\"amount\":200.00}");

    assertThrows(AssertionError.class, () -> testCase.verify("amount", new BigDecimal("200.01")));
  }

  @Test
  void numericContractDoesNotEquateNumbersWithText() throws Exception {
    ToppleCase testCase = testCase("{}", "{\"amount\":200.00}");

    assertThrows(AssertionError.class, () -> testCase.verify("amount", "200.00"));
  }

  @Test
  void numericContractRejectsMissingObjectFields() throws Exception {
    ToppleCase testCase = testCase("{}", "{\"receipt\":{\"total\":200,\"tax\":10}}");

    assertThrows(AssertionError.class, () -> testCase.verify("receipt", Map.of("total", 200)));
  }

  @Test
  void numericContractRejectsAdditionalObjectFields() throws Exception {
    ToppleCase testCase = testCase("{}", "{\"receipt\":{\"total\":200}}");

    assertThrows(
        AssertionError.class, () -> testCase.verify("receipt", Map.of("total", 200, "tax", 10)));
  }

  @Test
  void numericContractRejectsReorderedArrays() throws Exception {
    ToppleCase testCase = testCase("{}", "{\"amounts\":[1,2]}");

    assertThrows(AssertionError.class, () -> testCase.verify("amounts", List.of(2, 1)));
  }

  private static ToppleCase testCase(String inputs, String expected) throws Exception {
    return new ToppleCase(
        new ToppleCaseData(
            "coupon-public-500",
            "AC-CART-COUPON",
            CaseVisibility.PUBLIC,
            JSON.readTree(inputs),
            JSON.readTree(expected),
            Path.of("cases.json")));
  }

  private record Cart(java.util.List<Item> items, int subtotal) {}

  private record Item(String sku, int quantity) {}

  private record Receipt(int discount, int discountedSubtotal) {}

  private record Payload(String value) {}
}
