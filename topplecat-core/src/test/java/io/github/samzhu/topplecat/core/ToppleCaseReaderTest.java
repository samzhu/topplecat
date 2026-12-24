package io.github.samzhu.topplecat.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ToppleCaseReaderTest {
  @TempDir Path tempDir;

  @Test
  void readsJsonAndYamlWithoutFlatteningNestedValues() throws Exception {
    Path json = tempDir.resolve("public.json");
    Files.writeString(
        json,
        """
        [{
          "caseId":"coupon-public-500",
          "acId":"AC-CART-COUPON",
          "inputs":{"cart":{"items":[{"sku":"book","quantity":2}],"subtotal":500}},
          "expected":{"receipt":{"discount":100,"discountedSubtotal":400}}
        }]
        """);
    Path yaml = tempDir.resolve("hidden.yaml");
    Files.writeString(
        yaml,
        """
        cases:
          - caseId: coupon-hidden-800
            acId: AC-CART-COUPON
            inputs:
              cart:
                subtotal: 800
            expected:
              receipt:
                discount: 100
                discountedSubtotal: 700
        """);

    List<ToppleCaseData> cases =
        ToppleCaseReader.readAll(
            List.of(
                new ToppleCaseSource(json, CaseVisibility.PUBLIC),
                new ToppleCaseSource(yaml, CaseVisibility.HIDDEN)));

    assertEquals(
        List.of("coupon-public-500", "coupon-hidden-800"),
        cases.stream().map(ToppleCaseData::caseId).toList());
    assertEquals(
        2, cases.getFirst().inputs().get("cart").get("items").get(0).get("quantity").asInt());
    assertEquals(CaseVisibility.HIDDEN, cases.get(1).visibility());
    assertEquals(700, cases.get(1).expected().get("receipt").get("discountedSubtotal").asInt());
  }

  @Test
  void preservesHighPrecisionDecimalsInJsonAndYamlRows() throws Exception {
    Path json = tempDir.resolve("precision.json");
    Files.writeString(
        json,
        """
        [{"caseId":"precision-json","acId":"AC-PRECISION","inputs":{"actual":123.456789012345678902,"largeInteger":123456789012345678901234567890,"text":"123.456789012345678901"},"expected":{"decimal":123.456789012345678901,"ordinary":200.0,"integer":200}}]
        """);
    Path yaml = tempDir.resolve("precision.yaml");
    Files.writeString(
        yaml,
        """
        - caseId: precision-yaml
          acId: AC-PRECISION
          inputs:
            actual: 123.456789012345678902
            largeInteger: 123456789012345678901234567890
            text: "123.456789012345678901"
          expected:
            decimal: 123.456789012345678901
            ordinary: 200.0
            integer: 200
        """);

    for (ToppleCaseData data :
        List.of(
            ToppleCaseReader.read(new ToppleCaseSource(json, CaseVisibility.PUBLIC)).getFirst(),
            ToppleCaseReader.read(new ToppleCaseSource(yaml, CaseVisibility.PUBLIC)).getFirst())) {
      var actual = data.inputs().get("actual");
      var expected = data.expected().get("decimal");
      assertFalse(JsonContractComparison.equivalent(expected, actual));
      assertTrue(expected.decimalValue().compareTo(new BigDecimal("123.456789012345678901")) == 0);
      assertTrue(actual.decimalValue().compareTo(new BigDecimal("123.456789012345678902")) == 0);
      assertTrue(
          JsonContractComparison.equivalent(
              data.expected().get("ordinary"), data.expected().get("integer")));
      assertTrue(data.inputs().get("largeInteger").isIntegralNumber());
      assertEquals(
          new BigInteger("123456789012345678901234567890"),
          data.inputs().get("largeInteger").bigIntegerValue());
      assertEquals("123.456789012345678901", data.inputs().get("text").asString());
    }
  }

  @Test
  void retainsRowOrderAndUsesSortedFilePathsAcrossCaseFiles() throws Exception {
    Path first = tempDir.resolve("cases/a.yaml");
    Path second = tempDir.resolve("cases/z.json");
    Files.createDirectories(first.getParent());
    Files.writeString(
        first,
        """
        - caseId: oidc-browser-login-bob
          acId: AC-OIDC-002
          inputs: {username: bob}
          expected: {status: 200}
        - caseId: oidc-browser-login
          acId: AC-OIDC-002
          inputs: {username: alice}
          expected: {status: 200}
        """);
    Files.writeString(
        second,
        """
        [{"caseId":"later-file","acId":"AC-OIDC-002","inputs":{},"expected":{"status":200}}]
        """);

    List<ToppleCaseData> cases =
        ToppleCaseReader.readAll(
            List.of(new ToppleCaseSource(first.getParent(), CaseVisibility.PUBLIC)));

    assertEquals(
        List.of("oidc-browser-login-bob", "oidc-browser-login", "later-file"),
        cases.stream().map(ToppleCaseData::caseId).toList());
  }

  @Test
  void rejectsAmbiguousOrIncompleteRowsBeforeTheyReachJUnit() throws Exception {
    Path invalid = tempDir.resolve("invalid.json");
    Files.writeString(
        invalid,
        """
        [{"caseId":"bad","acId":"AC-BAD","inputs":{},"expected":{"total":1},"typo":true}]
        """);

    ToppleCatException error =
        assertThrows(
            ToppleCatException.class,
            () -> ToppleCaseReader.read(new ToppleCaseSource(invalid, CaseVisibility.PUBLIC)));

    assertEquals(true, error.getMessage().contains("exactly"));
  }
}
