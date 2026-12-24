package io.github.samzhu.topplecat.junit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.samzhu.topplecat.core.CompilerPropertyDescriptor;
import io.github.samzhu.topplecat.core.CompilerPropertyDescriptorJson;
import io.github.samzhu.topplecat.core.CompilerScenarioDescriptor;
import io.github.samzhu.topplecat.core.CompilerScenarioDescriptorJson;
import io.github.samzhu.topplecat.core.ScenarioTemplateRenderer;
import io.github.samzhu.topplecat.core.StepPhase;
import io.github.samzhu.topplecat.core.StepTemplate;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Regression fixtures compiled through javac and the shipped processor. */
class ToppleAcceptanceProcessorTest {
  @TempDir Path tempDir;

  @Test
  void rendersCompilerGeneratedArgumentsSeparatelyAndPreservesAuthoredStepText() throws Exception {
    Compilation result =
        compile(
            "fixture/StepWordingFixture.java",
            """
            package fixture;
            import io.github.samzhu.topplecat.junit.*;
            class StepWordingFixture {
              @ToppleAcceptanceTest("AC-STEP-WORDING")
              void accepts(ToppleCase c, ToppleScenario scenario, Stage stage) {
                scenario.when(stage).signIn(c.input("username", String.class), c.input("locale", String.class));
                scenario.then(stage).create(c.input("title", String.class), c.input("locale", String.class));
                scenario.and(stage).returns_a_value();
              }
              static class Stage extends ToppleStage {
                void signIn(String username, String locale) {}
                @As("建立{title}{locale}") void create(String title, String locale) {}
                void returns_a_value() {}
              }
            }
            """);

    assertTrue(result.success(), result.messages());
    Path contracts = result.classes().resolve("META-INF/topplecat/contracts");
    CompilerScenarioDescriptor descriptor =
        CompilerScenarioDescriptorJson.read(
            Files.readString(
                contracts.resolve(Files.readAllLines(contracts.resolve("index")).getFirst())));

    assertEquals(
        "When sign In bob, zh-TW",
        ScenarioTemplateRenderer.render(descriptor.steps().get(0), List.of("bob", "zh-TW")));
    assertEquals(
        "Then 建立專案花園zh-TW",
        ScenarioTemplateRenderer.render(descriptor.steps().get(1), List.of("專案花園", "zh-TW")));
    assertEquals(
        "And returns a value",
        ScenarioTemplateRenderer.render(descriptor.steps().get(2), List.of()));
  }

  @Test
  void emitsACompilerOwnedDescriptorForScenarioStagesAndNamedArguments() throws Exception {
    Compilation result =
        compile(
            "fixture/ScenarioFixture.java",
            """
            package fixture;
            import io.github.samzhu.topplecat.junit.*;
            import org.junit.jupiter.api.DisplayName;
            class ScenarioFixture {
              @ToppleAcceptanceTest("AC-EXACT")
              @DisplayName("套用 SAVE100 折抵訂單小計")
              void accepts(ToppleCase c, ToppleScenario scenario, CouponStage coupon) {
                scenario.given(coupon).a_cart(c.input("cart", Cart.class));
                scenario.when(coupon).checks_out();
                scenario.then(coupon).matches(c);
              }
              record Cart(String customerId) {}
              static class CouponStage extends ToppleStage {
                @As("準備可結帳的購物車 {cart.customerId}") void a_cart(Cart cart) {}
                void checks_out() {}
                void matches(ToppleCase c) {}
              }
            }
            """);

    assertTrue(result.success(), result.messages());
    Path contracts = result.classes().resolve("META-INF/topplecat/contracts");
    CompilerScenarioDescriptor descriptor =
        CompilerScenarioDescriptorJson.read(
            Files.readString(
                contracts.resolve(Files.readAllLines(contracts.resolve("index")).getFirst())));
    assertEquals("AC-EXACT", descriptor.acId());
    assertEquals("套用 SAVE100 折抵訂單小計", descriptor.title());
    assertEquals(1, descriptor.scenarioParameterIndex());
    assertEquals(2, descriptor.stageParameters().getFirst().parameterIndex());
    assertEquals(
        List.of(StepPhase.GIVEN, StepPhase.WHEN, StepPhase.THEN),
        descriptor.steps().stream().map(StepTemplate::phase).toList());
    assertEquals(
        "fixture.ScenarioFixture$CouponStage#a_cart(Lfixture/ScenarioFixture$Cart;)V",
        descriptor.steps().getFirst().stepId());
    assertEquals(
        "/inputs/cart/customerId",
        descriptor.steps().getFirst().argumentBindings().getFirst().jsonPointer());
    assertEquals("準備可結帳的購物車 ", descriptor.steps().getFirst().tokens().get(1).value());
  }

  @Test
  void emitsDeclaredOperationsInputsAndExecutableChecksInSourceOrder() throws Exception {
    Compilation result =
        compile(
            "fixture/OperationFixture.java",
            """
            package fixture;
            import io.github.samzhu.topplecat.junit.*;
            class OperationFixture {
              @ToppleAcceptanceTest("AC-OPS")
              void accepts(ToppleCase c, ToppleScenario scenario, LoginStage login) {
                scenario.when(login).submits(c.input("username", String.class));
                scenario.then(login).checks(c);
              }
              static class LoginStage extends ToppleStage {
                @Operation(id = "form", target = "Identity provider", method = "POST",
                    uri = "/login", contentType = "application/x-www-form-urlencoded",
                    expected = "formPostHttp")
                @Operation(id = "audit", target = "Login audit store", method = "INSERT")
                void submits(
                    @OperationInput(name = "username", in = OperationInput.In.FORM, operation = "form")
                    @OperationInput(name = "username", in = OperationInput.In.ARGUMENT, operation = "audit")
                    String username) {}
                @OperationCheck(operation = "form", field = "/status", operator = OperationCheck.Operator.EQUAL,
                    otherOperation = "profile", otherField = "/status")
                @OperationCheck(operation = "form", field = "/userId", operator = OperationCheck.Operator.MATCHES,
                    pattern = "acct-[a-z]+")
                @OperationCheck(operation = "profile", field = "/userId", operator = OperationCheck.Operator.EQUAL,
                    otherOperation = "form", otherInput = "username")
                @Operation(id = "profile", target = "Application", method = "GET", uri = "/api/me")
                void checks(ToppleCase c) {}
              }
            }
            """);

    assertTrue(result.success(), result.messages());
    Path contracts = result.classes().resolve("META-INF/topplecat/contracts");
    CompilerScenarioDescriptor descriptor =
        CompilerScenarioDescriptorJson.read(
            Files.readString(
                contracts.resolve(Files.readAllLines(contracts.resolve("index")).getFirst())));
    StepTemplate submit = descriptor.steps().getFirst();
    assertEquals("form", submit.operations().getFirst().id());
    assertEquals(
        List.of("form", "audit"),
        submit.operations().stream().map(operation -> operation.id()).toList());
    assertEquals("/login", submit.operations().getFirst().uri());
    assertEquals(
        "/inputs/username", submit.operations().getFirst().inputs().getFirst().jsonPointer());
    assertEquals("audit", submit.operations().getLast().id());
    assertEquals("ARGUMENT", submit.operations().getLast().inputs().getFirst().in().name());
    assertEquals("POST", submit.operations().getFirst().method());
    assertEquals("profile", descriptor.steps().getLast().checks().getFirst().otherOperation());
    assertEquals("MATCHES", descriptor.steps().getLast().checks().get(1).operator().name());
    assertEquals("username", descriptor.steps().getLast().checks().getLast().otherInput());
    assertTrue(
        Files.readString(
                contracts.resolve(Files.readAllLines(contracts.resolve("index")).getFirst()))
            .contains("\"operations\""));
  }

  @Test
  void rejectsOperationInputsSourcedFromExpectedValues() throws Exception {
    Compilation result =
        compile(
            "fixture/ExpectedOperationInputFixture.java",
            """
            package fixture;
            import io.github.samzhu.topplecat.junit.*;
            class ExpectedOperationInputFixture {
              @ToppleAcceptanceTest("AC-EXPECTED-INPUT")
              void accepts(ToppleCase c, ToppleScenario scenario, Stage stage) {
                scenario.when(stage).submits(c.expected("username", String.class));
              }
              static class Stage extends ToppleStage {
                @Operation(id = "form", target = "Identity provider", method = "POST", uri = "/login")
                void submits(@OperationInput(name = "username", in = OperationInput.In.FORM)
                    String username) {}
              }
            }
            """);

    assertFalse(result.success());
    assertTrue(result.messages().contains("AC-EXPECTED-INPUT"), result.messages());
    assertTrue(result.messages().contains("is not bound to a case input"), result.messages());
    assertFalse(Files.exists(result.classes().resolve("META-INF/topplecat/contracts/index")));
  }

  @Test
  void reportsInvalidOperationReferencesWithAcAndJavaLocation() throws Exception {
    Compilation result =
        compile(
            "fixture/InvalidOperationFixture.java",
            """
            package fixture;
            import io.github.samzhu.topplecat.junit.*;
            class InvalidOperationFixture {
              @ToppleAcceptanceTest("AC-INVALID-OP")
              void accepts(ToppleCase c, ToppleScenario scenario, Stage stage) {
                scenario.then(stage).checks();
              }
              static class Stage extends ToppleStage {
                @OperationCheck(operation = "missing", operator = OperationCheck.Operator.MATCHES, pattern = "[")
                void checks() {}
              }
            }
            """);

    assertFalse(result.success());
    assertTrue(result.messages().contains("AC-INVALID-OP"), result.messages());
    assertTrue(result.messages().contains("operation check missing"), result.messages());
    assertTrue(result.messages().contains("InvalidOperationFixture.java"), result.messages());
    assertFalse(result.messages().contains("PatternSyntaxException"), result.messages());
    assertFalse(result.messages().contains("pattern = \"[\""), result.messages());
    assertFalse(Files.exists(result.classes().resolve("META-INF/topplecat/contracts/index")));
  }

  @Test
  void bindsRepeatedStepCallsByExplicitOneBasedCallNumber() throws Exception {
    Compilation result =
        compile(
            "fixture/RepeatedOperationFixture.java",
            """
            package fixture;
            import io.github.samzhu.topplecat.junit.*;
            class RepeatedOperationFixture {
              @ToppleAcceptanceTest("AC-REPEATED")
              void accepts(ToppleCase c, ToppleScenario scenario, Stage stage) {
                scenario.when(stage).request();
                scenario.and(stage).request();
              }
              static class Stage extends ToppleStage {
                @Operation(id = "unauthenticated", target = "Application", method = "GET", uri = "/me", onCall = 1)
                @Operation(id = "authenticated", target = "Application", method = "GET", uri = "/me", onCall = 2)
                void request() {}
              }
            }
            """);

    assertTrue(result.success(), result.messages());
    Path contracts = result.classes().resolve("META-INF/topplecat/contracts");
    CompilerScenarioDescriptor descriptor =
        CompilerScenarioDescriptorJson.read(
            Files.readString(
                contracts.resolve(Files.readAllLines(contracts.resolve("index")).getFirst())));
    assertEquals("unauthenticated", descriptor.steps().getFirst().operations().getFirst().id());
    assertEquals("authenticated", descriptor.steps().getLast().operations().getFirst().id());
  }

  @Test
  void rejectsDanglingOperationReferencesAtTheDeclaringCheck() throws Exception {
    Compilation result =
        compile(
            "fixture/DanglingOperationFixture.java",
            """
            package fixture;
            import io.github.samzhu.topplecat.junit.*;
            class DanglingOperationFixture {
              @ToppleAcceptanceTest("AC-DANGLING")
              void accepts(ToppleCase c, ToppleScenario scenario, Stage stage) {
                scenario.then(stage).checks();
              }
              static class Stage extends ToppleStage {
                @OperationCheck(operation = "profile", operator = OperationCheck.Operator.EQUAL,
                    otherOperation = "readback", otherField = "/id")
                void checks() {}
              }
            }
            """);

    assertFalse(result.success());
    assertTrue(result.messages().contains("AC-DANGLING"), result.messages());
    assertTrue(result.messages().contains("profile"), result.messages());
    assertTrue(result.messages().contains("DanglingOperationFixture.java"), result.messages());
  }

  @Test
  void rejectsDefaultOperationBindingWhenAStageMethodRunsTwice() throws Exception {
    Compilation result =
        compile(
            "fixture/AmbiguousCallFixture.java",
            """
            package fixture;
            import io.github.samzhu.topplecat.junit.*;
            class AmbiguousCallFixture {
              @ToppleAcceptanceTest("AC-AMBIGUOUS-CALL")
              void accepts(ToppleCase c, ToppleScenario scenario, Stage stage) {
                scenario.when(stage).request();
                scenario.and(stage).request();
              }
              static class Stage extends ToppleStage {
                @Operation(id = "profile", target = "Application", method = "GET", uri = "/me")
                void request() {}
              }
            }
            """);

    assertFalse(result.success());
    assertTrue(result.messages().contains("AC-AMBIGUOUS-CALL"), result.messages());
    assertTrue(result.messages().contains("explicit operation onCall values"), result.messages());
    assertTrue(result.messages().contains("AmbiguousCallFixture.java"), result.messages());
  }

  @Test
  void requiresOperationNameWhenAnInputCanBindToMultipleOperations() throws Exception {
    Compilation result =
        compile(
            "fixture/AmbiguousInputFixture.java",
            """
            package fixture;
            import io.github.samzhu.topplecat.junit.*;
            class AmbiguousInputFixture {
              @ToppleAcceptanceTest("AC-AMBIGUOUS-INPUT")
              void accepts(ToppleCase c, ToppleScenario scenario, Stage stage) {
                scenario.when(stage).submit(c.input("username", String.class));
              }
              static class Stage extends ToppleStage {
                @Operation(id = "form", target = "Provider", method = "POST")
                @Operation(id = "audit", target = "Audit store", method = "INSERT")
                void submit(@OperationInput(name = "username", in = OperationInput.In.FORM) String username) {}
              }
            }
            """);

    assertFalse(result.success());
    assertTrue(result.messages().contains("AC-AMBIGUOUS-INPUT"), result.messages());
    assertTrue(result.messages().contains("ambiguous operation reference"), result.messages());
    assertTrue(result.messages().contains("AmbiguousInputFixture.java"), result.messages());
  }

  @Test
  void resolvesSameInputNameWithinEachOperation() throws Exception {
    Compilation result =
        compile(
            "fixture/ScopedInputFixture.java",
            """
            package fixture;
            import io.github.samzhu.topplecat.junit.*;
            class ScopedInputFixture {
              @ToppleAcceptanceTest("AC-SCOPED-INPUT")
              void accepts(ToppleCase c, ToppleScenario scenario, Stage stage) {
                scenario.when(stage).profile(c.input("username", String.class));
                scenario.and(stage).audit(c.input("auditName", String.class));
                scenario.then(stage).checks();
              }
              static class Stage extends ToppleStage {
                @Operation(id = "profile", target = "Application", method = "GET")
                void profile(@OperationInput(name = "username", in = OperationInput.In.QUERY,
                    operation = "profile") String value) {}
                @Operation(id = "audit", target = "Audit store", method = "INSERT")
                void audit(@OperationInput(name = "username", in = OperationInput.In.ARGUMENT,
                    operation = "audit") String value) {}
                @OperationCheck(operation = "profile", operator = OperationCheck.Operator.EQUAL,
                    otherOperation = "audit", otherInput = "username")
                void checks() {}
              }
            }
            """);

    assertTrue(result.success(), result.messages());
    Path contracts = result.classes().resolve("META-INF/topplecat/contracts");
    CompilerScenarioDescriptor descriptor =
        CompilerScenarioDescriptorJson.read(
            Files.readString(
                contracts.resolve(Files.readAllLines(contracts.resolve("index")).getFirst())));
    assertEquals(
        "/inputs/username",
        descriptor.steps().get(0).operations().getFirst().inputs().getFirst().jsonPointer());
    assertEquals(
        "/inputs/auditName",
        descriptor.steps().get(1).operations().getFirst().inputs().getFirst().jsonPointer());
  }

  @Test
  void rejectsChecksThatReferenceOperationsDeclaredInLaterSteps() throws Exception {
    Compilation result =
        compile(
            "fixture/ForwardCheckFixture.java",
            """
            package fixture;
            import io.github.samzhu.topplecat.junit.*;
            class ForwardCheckFixture {
              @ToppleAcceptanceTest("AC-FORWARD-CHECK")
              void accepts(ToppleCase c, ToppleScenario scenario, Stage stage) {
                scenario.when(stage).checks();
                scenario.then(stage).loadsProfile();
              }
              static class Stage extends ToppleStage {
                @OperationCheck(operation = "profile", operator = OperationCheck.Operator.NON_BLANK)
                void checks() {}
                @Operation(id = "profile", target = "Application", method = "GET")
                void loadsProfile() {}
              }
            }
            """);

    assertFalse(result.success());
    assertTrue(result.messages().contains("AC-FORWARD-CHECK"), result.messages());
    assertTrue(result.messages().contains("missing or later operation profile"), result.messages());
  }

  @Test
  void rejectsDuplicateOperationIdsAcrossPartialCallSelectionsWithBothCallSites() throws Exception {
    Compilation result =
        compile(
            "fixture/DuplicateSelectionFixture.java",
            """
            package fixture;
            import io.github.samzhu.topplecat.junit.*;
            class DuplicateSelectionFixture {
              @ToppleAcceptanceTest("AC-DUPLICATE-SELECTION")
              void accepts(ToppleCase c, ToppleScenario scenario, Stage stage) {
                scenario.when(stage).request();
                scenario.and(stage).request();
              }
              static class Stage extends ToppleStage {
                @Operation(id = "profile", target = "Application", method = "GET", onCall = 1)
                @Operation(id = "profile", target = "Application", method = "GET", onCall = 2)
                void request() {}
              }
            }
            """);

    assertFalse(result.success());
    assertTrue(result.messages().contains("AC-DUPLICATE-SELECTION"), result.messages());
    assertTrue(result.messages().contains("duplicate operation id profile"), result.messages());
    assertTrue(result.messages().contains("first occurrence is at"), result.messages());
    assertTrue(result.messages().contains("duplicate occurrence is at"), result.messages());
    assertTrue(result.messages().contains("DuplicateSelectionFixture.java:6:"), result.messages());
    assertTrue(result.messages().contains("DuplicateSelectionFixture.java:7:"), result.messages());
  }

  @Test
  void rejectsSelfAndForwardLocationReferencesWithTheTargetSite() throws Exception {
    Compilation self =
        compile(
            "fixture/SelfLocationFixture.java",
            """
            package fixture;
            import io.github.samzhu.topplecat.junit.*;
            class SelfLocationFixture {
              @ToppleAcceptanceTest("AC-SELF-LOCATION")
              void accepts(ToppleCase c, ToppleScenario scenario, Stage stage) {
                scenario.when(stage).redirects();
              }
              static class Stage extends ToppleStage {
                @Operation(id = "redirect", target = "Provider", method = "GET", uriFrom = "redirect")
                void redirects() {}
              }
            }
            """);
    assertFalse(self.success());
    assertTrue(self.messages().contains("AC-SELF-LOCATION"), self.messages());
    assertTrue(self.messages().contains("later Location operation redirect"), self.messages());

    Compilation forward =
        compile(
            "fixture/ForwardLocationFixture.java",
            """
            package fixture;
            import io.github.samzhu.topplecat.junit.*;
            class ForwardLocationFixture {
              @ToppleAcceptanceTest("AC-FORWARD-LOCATION")
              void accepts(ToppleCase c, ToppleScenario scenario, Stage stage) {
                scenario.when(stage).redirects();
                scenario.then(stage).startsLogin();
              }
              static class Stage extends ToppleStage {
                @Operation(id = "redirect", target = "Provider", method = "GET", uriFrom = "start")
                void redirects() {}
                @Operation(id = "start", target = "Provider", method = "POST")
                void startsLogin() {}
              }
            }
            """);
    assertFalse(forward.success());
    assertTrue(forward.messages().contains("AC-FORWARD-LOCATION"), forward.messages());
    assertTrue(
        forward.messages().contains("later Location operation start at"), forward.messages());
    assertTrue(forward.messages().contains("ForwardLocationFixture.java:7:"), forward.messages());
  }

  @Test
  void reportsInvalidConstantPatternSyntaxAndDynamicPatternFlags() throws Exception {
    Compilation constant =
        compile(
            "fixture/InvalidConstantPatternFixture.java",
            """
            package fixture;
            import io.github.samzhu.topplecat.junit.*;
            class InvalidConstantPatternFixture {
              @ToppleAcceptanceTest("AC-BAD-PATTERN")
              void accepts(ToppleCase c, ToppleScenario scenario, Stage stage) {
                scenario.when(stage).loadsProfile();
              }
              static class Stage extends ToppleStage {
                @Operation(id = "profile", target = "Application", method = "GET")
                @OperationCheck(operation = "profile", operator = OperationCheck.Operator.MATCHES,
                    pattern = "private-sentinel-[", negated = true)
                void loadsProfile() {}
              }
            }
            """);
    assertFalse(constant.success());
    assertTrue(constant.messages().contains("operation check profile"), constant.messages());
    assertTrue(constant.messages().contains("Regex syntax is invalid"), constant.messages());
    assertFalse(constant.messages().contains("PatternSyntaxException"), constant.messages());
    assertFalse(constant.messages().contains("private-sentinel"), constant.messages());

    Compilation dynamicFlags =
        compile(
            "fixture/InvalidDynamicPatternFlagsFixture.java",
            """
            package fixture;
            import io.github.samzhu.topplecat.junit.*;
            class InvalidDynamicPatternFlagsFixture {
              @ToppleAcceptanceTest("AC-BAD-DYNAMIC-FLAGS")
              void accepts(ToppleCase c, ToppleScenario scenario, Stage stage) {
                scenario.when(stage).loadsProfile();
              }
              static class Stage extends ToppleStage {
                @Operation(id = "profile", target = "Application", method = "GET")
                @OperationCheck(operation = "profile", operator = OperationCheck.Operator.FIND,
                    patternInput = "pattern", flags = 1048576)
                void loadsProfile() {}
              }
            }
            """);
    assertFalse(dynamicFlags.success());
    assertTrue(dynamicFlags.messages().contains("AC-BAD-DYNAMIC-FLAGS"), dynamicFlags.messages());
    assertTrue(
        dynamicFlags.messages().contains("operation check profile"), dynamicFlags.messages());
    assertTrue(
        dynamicFlags.messages().contains("Regex flags are invalid"), dynamicFlags.messages());
  }

  @Test
  void rejectsMalformedOperationCheckPatternsAndOperands() throws Exception {
    Compilation result =
        compile(
            "fixture/AmbiguousPatternFixture.java",
            """
            package fixture;
            import io.github.samzhu.topplecat.junit.*;
            class AmbiguousPatternFixture {
              @ToppleAcceptanceTest("AC-AMBIGUOUS-PATTERN")
              void accepts(ToppleCase c, ToppleScenario scenario, Stage stage) {
                scenario.when(stage).loadsProfile();
              }
              static class Stage extends ToppleStage {
                @Operation(id = "profile", target = "Application", method = "GET")
                @OperationCheck(operation = "profile", operator = OperationCheck.Operator.MATCHES,
                    pattern = "acct-[a-z]+", patternInput = "accountPattern")
                void loadsProfile() {}
              }
            }
            """);

    assertFalse(result.success());
    assertTrue(result.messages().contains("AC-AMBIGUOUS-PATTERN"), result.messages());
    assertTrue(
        result
            .messages()
            .contains("Operation check cannot declare both a literal pattern and a pattern input"),
        result.messages());
    assertFalse(Files.exists(result.classes().resolve("META-INF/topplecat/contracts/index")));

    Compilation bothOperands =
        compile(
            "fixture/BothOperandsFixture.java",
            """
            package fixture;
            import io.github.samzhu.topplecat.junit.*;
            class BothOperandsFixture {
              @ToppleAcceptanceTest("AC-BOTH-OPERANDS")
              void accepts(ToppleCase c, ToppleScenario scenario, Stage stage) {
                scenario.when(stage).loadsProfile();
              }
              static class Stage extends ToppleStage {
                @Operation(id = "profile", target = "Application", method = "GET")
                @Operation(id = "account", target = "Database", method = "READ")
                @OperationCheck(operation = "profile", operator = OperationCheck.Operator.EQUAL,
                    otherOperation = "account", otherField = "/id", otherInput = "accountId")
                void loadsProfile() {}
              }
            }
            """);

    assertFalse(bothOperands.success());
    assertTrue(bothOperands.messages().contains("AC-BOTH-OPERANDS"), bothOperands.messages());
    assertTrue(
        bothOperands
            .messages()
            .contains("Operation check cannot use both otherInput and otherField"),
        bothOperands.messages());
    assertFalse(Files.exists(bothOperands.classes().resolve("META-INF/topplecat/contracts/index")));

    Compilation nonBlankOperand =
        compile(
            "fixture/NonBlankOperandFixture.java",
            """
            package fixture;
            import io.github.samzhu.topplecat.junit.*;
            class NonBlankOperandFixture {
              @ToppleAcceptanceTest("AC-NON-BLANK-OPERAND")
              void accepts(ToppleCase c, ToppleScenario scenario, Stage stage) {
                scenario.when(stage).loadsProfile();
              }
              static class Stage extends ToppleStage {
                @Operation(id = "profile", target = "Application", method = "GET")
                @Operation(id = "account", target = "Database", method = "READ")
                @OperationCheck(operation = "profile", operator = OperationCheck.Operator.NON_BLANK,
                    otherOperation = "account", otherField = "/id")
                void loadsProfile() {}
              }
            }
            """);

    assertFalse(nonBlankOperand.success());
    assertTrue(
        nonBlankOperand.messages().contains("AC-NON-BLANK-OPERAND"), nonBlankOperand.messages());
    assertTrue(
        nonBlankOperand
            .messages()
            .contains("NON_BLANK operation check cannot declare a comparison operand"),
        nonBlankOperand.messages());
    assertFalse(
        Files.exists(nonBlankOperand.classes().resolve("META-INF/topplecat/contracts/index")));

    Compilation emptyLiteral =
        compile(
            "fixture/EmptyLiteralPatternFixture.java",
            """
            package fixture;
            import io.github.samzhu.topplecat.junit.*;
            class EmptyLiteralPatternFixture {
              @ToppleAcceptanceTest("AC-EMPTY-LITERAL-PATTERN")
              void accepts(ToppleCase c, ToppleScenario scenario, Stage stage) {
                scenario.when(stage).loadsProfile();
              }
              static class Stage extends ToppleStage {
                @Operation(id = "profile", target = "Application", method = "GET")
                @OperationCheck(operation = "profile", operator = OperationCheck.Operator.MATCHES)
                void loadsProfile() {}
              }
            }
            """);
    assertTrue(emptyLiteral.success(), emptyLiteral.messages());
  }

  @Test
  void capturesReviewSourcesByCompilerIdentityWithoutChangingTheDescriptors() throws Exception {
    Map<String, String> sources =
        Map.of(
            "fixture/ReviewFixture.java",
"""
package fixture;
import io.github.samzhu.topplecat.junit.*;
import io.github.samzhu.topplecat.junit.property.*;
import org.junit.jupiter.api.DisplayName;
class ReviewFixture {
  /** Projected overview, with {@code GET /api/me}. */
  @DisplayName("Account access")
  static class Account {
    /** A <p>reference example</p>. */
    @ToppleAcceptanceTest("AC-Z") void lastById(ToppleCase c, ToppleScenario s, Stage stage) { s.then(stage).observes(c); } @ToppleAcceptanceTest("AC-A") void firstById(ToppleCase c, ToppleScenario s, Stage stage) { s.then(stage).observes(c); }
    @ToppleProperty("AC-A") void invariant(PropertyTrials p) {}
  }
  static class Stage extends ToppleStage {
    @As("Check the case") void observes(ToppleCase c) {}
    void observes(String other) { throw new AssertionError("unselected overload"); }
  }
}
""",
            "other/ReviewFixture.java",
"""
package other;
import io.github.samzhu.topplecat.junit.*;
class ReviewFixture {
  @ToppleAcceptanceTest("AC-OTHER")
  void other(ToppleCase c, ToppleScenario s, Stage stage) { s.then(stage).observes(c); }
  static class Stage extends ToppleStage { void observes(ToppleCase c) {} }
}
""");
    Compilation ordinary = compile(sources, "25");
    Compilation review = compile(sources, "25", true);
    assertTrue(ordinary.success(), ordinary.messages());
    assertTrue(review.success(), review.messages());
    assertFalse(Files.exists(ordinary.classes().resolve(CompilerReviewSources.RESOURCE)));
    for (String directory : List.of("contracts", "properties")) {
      Path ordinaryDirectory = ordinary.classes().resolve("META-INF/topplecat").resolve(directory);
      Path reviewDirectory = review.classes().resolve("META-INF/topplecat").resolve(directory);
      List<String> index = Files.readAllLines(ordinaryDirectory.resolve("index"));
      assertEquals(index, Files.readAllLines(reviewDirectory.resolve("index")));
      for (String entry : index) {
        assertEquals(
            Files.readString(ordinaryDirectory.resolve(entry)),
            Files.readString(reviewDirectory.resolve(entry)));
      }
    }

    CompilerReviewSources snapshot = CompilerReviewSources.read(review.classes());
    assertEquals("Account access", snapshot.classes().get("fixture.ReviewFixture$Account").title());
    assertEquals(
        "Projected overview, with {@code GET /api/me}.",
        snapshot.classes().get("fixture.ReviewFixture$Account").javadoc());
    assertEquals("ReviewFixture", snapshot.classes().get("other.ReviewFixture").title());
    assertEquals("", snapshot.classes().get("other.ReviewFixture").javadoc());
    String descriptor =
        "(Lio/github/samzhu/topplecat/junit/ToppleCase;"
            + "Lio/github/samzhu/topplecat/junit/ToppleScenario;Lfixture/ReviewFixture$Stage;)V";
    var firstDeclared =
        snapshot.methods().get("fixture.ReviewFixture$Account#lastById" + descriptor);
    var lastDeclared =
        snapshot.methods().get("fixture.ReviewFixture$Account#firstById" + descriptor);
    assertTrue(firstDeclared.sourceOffset() < lastDeclared.sourceOffset());
    assertEquals("A <p>reference example</p>.", firstDeclared.javadoc());
    assertEquals("", lastDeclared.javadoc());
    assertTrue(firstDeclared.source().contains("s.then(stage).observes(c)"));
    var selectedStep =
        snapshot
            .methods()
            .get(
                "fixture.ReviewFixture$Stage#observes(Lio/github/samzhu/topplecat/junit/ToppleCase;)V");
    assertEquals("@As(\"Check the case\") void observes(ToppleCase c) {}", selectedStep.source());
    assertFalse(
        snapshot
            .methods()
            .containsKey("fixture.ReviewFixture$Stage#observes(Ljava/lang/String;)V"));
    assertTrue(
        snapshot
            .methods()
            .get(
                "fixture.ReviewFixture$Account#invariant(Lio/github/samzhu/topplecat/junit/property/PropertyTrials;)V")
            .source()
            .contains("@ToppleProperty(\"AC-A\")"));
  }

  @Test
  void extractsMarkdownLinksAndOrderedStructuredTables() throws Exception {
    Compilation compilation =
        compile(
            Map.of(
                "fixture/StructuredReview.java",
                """
                package fixture;
                import io.github.samzhu.topplecat.junit.*;
                /// 會員內容可用；審閱說明 {@link #single 單一情境}。
                /// 另一個 {@link #ambiguous 不明確情境}。
                /// 外部 {@link Other#external 外部情境} 和未知 {@link #missing 未知情境}。
                /// ```java
                /// {@link #single 程式碼中的標記}
                /// ```
                @SpecTable(name = "app.帳戶", title = "帳戶", columns = {
                  @SpecColumn(name = "tenant", type = "VARCHAR(24)", nullable = false, description = "租戶"),
                  @SpecColumn(name = "id", type = "VARCHAR(24)", nullable = false, description = "識別碼")
                }, constraints = {
                  @SpecConstraint(name = "pk_account", kind = SpecConstraint.Kind.PRIMARY_KEY, columns = {"tenant", "id"})
                })
                @SpecTable(name = "membership", title = "成員", columns = {
                  @SpecColumn(name = "account_id", type = "VARCHAR(24)", nullable = false, description = "帳戶"),
                  @SpecColumn(name = "tenant", type = "VARCHAR(24)", nullable = false, description = "租戶")
                }, constraints = {
                  @SpecConstraint(name = "fk_membership_account", kind = SpecConstraint.Kind.FOREIGN_KEY,
                    columns = {"tenant", "account_id"}, referencedTable = "app.帳戶", referencedColumns = {"tenant", "id"})
                })
                class StructuredReview {
                  @ToppleAcceptanceTest("AC-SINGLE") void single(ToppleCase c, ToppleScenario s, Stage stage) { s.then(stage).check(c); }
                  @ToppleAcceptanceTest("AC-AMBIGUOUS-A") void ambiguous(ToppleCase c, ToppleScenario s, Stage stage) { s.then(stage).check(c); }
                  @ToppleAcceptanceTest("AC-AMBIGUOUS-B") void ambiguous(ToppleCase c, ToppleScenario s, OtherStage stage) { s.then(stage).check(c); }
                  static class Stage extends ToppleStage { void check(ToppleCase c) {} }
                  static class OtherStage extends ToppleStage { void check(ToppleCase c) {} }
                }
                class Other {
                  @ToppleAcceptanceTest("AC-EXTERNAL") void external(ToppleCase c, ToppleScenario s, Stage stage) { s.then(stage).check(c); }
                  static class Stage extends ToppleStage { void check(ToppleCase c) {} }
                }
                """),
            "25",
            true);

    assertTrue(compilation.success(), compilation.messages());
    var document =
        CompilerReviewSources.read(compilation.classes()).classes().get("fixture.StructuredReview");
    assertTrue(document.document().markdown());
    assertTrue(document.javadoc().contains("會員內容"), document.javadoc());
    assertFalse(document.javadoc().contains("\\u6703"), document.javadoc());
    assertEquals(
        List.of("app.帳戶", "membership"),
        document.document().tables().stream().map(table -> table.name()).toList());
    assertEquals(
        List.of("tenant", "id"),
        document.document().tables().getFirst().columns().stream()
            .map(column -> column.name())
            .toList());
    assertEquals(
        List.of("tenant", "id"),
        document.document().tables().getFirst().constraints().getFirst().columns());
    assertEquals(
        List.of("tenant", "id"),
        document.document().tables().get(1).constraints().getFirst().referencedColumns());
    assertEquals(4, document.document().links().size());
    var singleLink = document.document().links().getFirst();
    assertEquals("AC-SINGLE", singleLink.acId());
    assertEquals("單一情境", singleLink.label());
    String singleReference = "{@link #single 單一情境}";
    assertEquals(
        document.javadoc().indexOf(singleReference), singleLink.start(), document.javadoc());
    assertEquals(singleReference.length(), singleLink.end() - singleLink.start());
    assertEquals("", document.document().links().get(1).acId());
    assertEquals("不明確情境", document.document().links().get(1).label());
    assertEquals("", document.document().links().get(2).acId());
    assertEquals("外部情境", document.document().links().get(2).label());
    assertEquals("", document.document().links().get(3).acId());
    assertEquals("未知情境", document.document().links().get(3).label());
  }

  @Test
  void rejectsMalformedSpecTablesWithSourceFileDiagnostics() throws Exception {
    Compilation compilation =
        compile(
            "fixture/InvalidSpec.java",
            """
            package fixture;
            import io.github.samzhu.topplecat.junit.*;
            @SpecTable(name = "orders", title = "Orders", columns = {
              @SpecColumn(name = "id", type = "VARCHAR(20)", nullable = false, description = "Id"),
              @SpecColumn(name = "id", type = "VARCHAR(20)", nullable = false, description = "Duplicate")
            }, constraints = {
              @SpecConstraint(name = "pk_orders", kind = SpecConstraint.Kind.PRIMARY_KEY, columns = {"missing"})
            })
            @SpecTable(name = "line items", title = "Lines", columns = {
              @SpecColumn(name = "id", type = "VARCHAR(20)", nullable = false, description = "Id")
            }, constraints = {
              @SpecConstraint(name = "fk_line_order", kind = SpecConstraint.Kind.FOREIGN_KEY,
                columns = {"id"}, referencedTable = "orders", referencedColumns = {"unknown"})
            })
            class InvalidSpec {}
            """);

    assertFalse(compilation.success());
    assertTrue(compilation.messages().contains("InvalidSpec.java"), compilation.messages());
    assertTrue(compilation.messages().contains("duplicate column 'id'"), compilation.messages());
    assertTrue(compilation.messages().contains("unknown column 'missing'"), compilation.messages());
    assertTrue(
        compilation.messages().contains("unknown column 'unknown' in table 'orders'"),
        compilation.messages());
  }

  @Test
  void resolvesSharedSpecTableClassLiteralsForEachAcceptanceSpec() throws Exception {
    Compilation compilation =
        compile(
            Map.of(
                "fixture/schema/UserAccountTable.java",
                """
                package fixture.schema;
                import io.github.samzhu.topplecat.junit.*;
                @SpecTable(name = "public.user_account", title = "User account", columns = {
                  @SpecColumn(name = "id", type = "BIGINT", nullable = false, description = "Identifier", generation = "GENERATED ALWAYS AS IDENTITY"),
                  @SpecColumn(name = "email", type = "VARCHAR(254)", nullable = true, description = "Contact address"),
                  @SpecColumn(name = "balance", type = "NUMERIC(12,3)", nullable = false, description = "Balance")
                })
                public final class UserAccountTable {}
                """,
                "fixture/SignInTest.java",
                """
                package fixture;
                import io.github.samzhu.topplecat.junit.*;
                import fixture.schema.UserAccountTable;
                @SpecTables(UserAccountTable.class)
                class SignInTest {
                  @ToppleAcceptanceTest("AC-SIGN-IN") void signIn(ToppleCase c, ToppleScenario s, Stage stage) { s.then(stage).check(c); }
                  static class Stage extends ToppleStage { void check(ToppleCase c) {} }
                }
                """,
                "fixture/AccountSettingsTest.java",
                """
                package fixture;
                import io.github.samzhu.topplecat.junit.*;
                import fixture.schema.UserAccountTable;
                @SpecTables({UserAccountTable.class})
                class AccountSettingsTest {
                  @ToppleAcceptanceTest("AC-ACCOUNT-SETTINGS") void update(ToppleCase c, ToppleScenario s, Stage stage) { s.then(stage).check(c); }
                  static class Stage extends ToppleStage { void check(ToppleCase c) {} }
                }
                """),
            "25",
            true);

    assertTrue(compilation.success(), compilation.messages());
    var sources = CompilerReviewSources.read(compilation.classes());
    var signIn = sources.classes().get("fixture.SignInTest").document().tables().getFirst();
    var settings =
        sources.classes().get("fixture.AccountSettingsTest").document().tables().getFirst();
    assertEquals("fixture.schema.UserAccountTable", signIn.sourceClass());
    assertEquals(signIn.name(), settings.name());
    assertEquals(
        List.of("id", "email", "balance"),
        signIn.columns().stream().map(column -> column.name()).toList());
    assertEquals("GENERATED ALWAYS AS IDENTITY", signIn.columns().getFirst().generation());
    assertEquals("VARCHAR(254)", signIn.columns().get(1).type());
    assertEquals("NUMERIC(12,3)", signIn.columns().get(2).type());
    assertEquals("", signIn.columns().get(1).generation());
  }

  @Test
  void rejectsDuplicateAndUnresolvedSharedTableReferences() throws Exception {
    Compilation compilation =
        compile(
            Map.of(
                "fixture/Shared.java",
                """
                package fixture;
                import io.github.samzhu.topplecat.junit.*;
                @SpecTable(name = "orders", title = "Orders", columns = {
                  @SpecColumn(name = "id", type = "BIGINT", nullable = false, description = "ID")
                }) public class Shared {}
                """,
                "fixture/InvalidReferences.java",
                """
                package fixture;
                import io.github.samzhu.topplecat.junit.*;
                @SpecTables({Shared.class, Shared.class, Missing.class})
                class InvalidReferences {}
                """));

    assertFalse(compilation.success());
    assertTrue(
        compilation.messages().contains("references table class more than once"),
        compilation.messages());
    assertTrue(compilation.messages().contains("cannot find symbol"), compilation.messages());
  }

  @Test
  void rejectsAmbiguousSharedDefinitionsAndBrokenCrossTableForeignKeys() throws Exception {
    Compilation compilation =
        compile(
            Map.of(
                "fixture/AccountTable.java",
                """
                package fixture;
                import io.github.samzhu.topplecat.junit.*;
                @SpecTable(name = "account", title = "Account", columns = {
                  @SpecColumn(name = "id", type = "BIGINT", nullable = false, description = "ID")
                }) public class AccountTable {}
                """,
                "fixture/OrderTable.java",
                """
                package fixture;
                import io.github.samzhu.topplecat.junit.*;
                @SpecTable(name = "orders", title = "Orders", columns = {
                  @SpecColumn(name = "account_id", type = "BIGINT", nullable = false, description = "Account")
                }, constraints = {
                  @SpecConstraint(name = "fk_orders_account", kind = SpecConstraint.Kind.FOREIGN_KEY,
                    columns = {"account_id"}, referencedTable = "account", referencedColumns = {"missing_id"})
                }) public class OrderTable {}
                """,
                "fixture/DuplicateAccountTable.java",
                """
                package fixture;
                import io.github.samzhu.topplecat.junit.*;
                @SpecTable(name = "account", title = "Other account", columns = {
                  @SpecColumn(name = "id", type = "BIGINT", nullable = false, description = "ID")
                }) public class DuplicateAccountTable {}
                """,
                "fixture/AmbiguousSpec.java",
                """
                package fixture;
                import io.github.samzhu.topplecat.junit.*;
                @SpecTables({AccountTable.class, OrderTable.class, DuplicateAccountTable.class})
                class AmbiguousSpec {}
                """));

    assertFalse(compilation.success());
    assertTrue(
        compilation.messages().contains("duplicate or ambiguous table definition 'account'"),
        compilation.messages());
    assertTrue(
        compilation.messages().contains("unknown column 'missing_id' in table 'account'"),
        compilation.messages());
  }

  @Test
  void preservesUnicodeAndLiteralEscapesInCompilerProjectedJavadoc() throws Exception {
    Compilation compilation =
        compile(
            Map.of(
                "fixture/UnicodeFixture.java",
                """
                package fixture;
                import io.github.samzhu.topplecat.junit.*;
                /**
                 * 帳號資料
                 * <table><tr><td>使用者</td></tr></table>
                 */
                class UnicodeFixture {
                  /**
                   * 方法說明
                   * <pre>{@code
                   * {\"literal\":\"\\\\u4f7f\\\\u7528\"}
                   * }</pre>
                   * @param c case input
                   * @param scenario scenario runner
                   * @param stage scenario stage
                   * @return no value
                   * @see #accepts(ToppleCase, ToppleScenario, Stage)
                   */
                  @ToppleAcceptanceTest("AC-UNICODE")
                  void accepts(ToppleCase c, ToppleScenario scenario, Stage stage) {
                    scenario.then(stage).matches(c);
                  }
                  static class Stage extends ToppleStage {
                    void matches(ToppleCase c) {}
                  }
                }
                """),
            "25",
            true);

    assertTrue(compilation.success(), compilation.messages());
    CompilerReviewSources snapshot = CompilerReviewSources.read(compilation.classes());
    var classSource = snapshot.classes().get("fixture.UnicodeFixture");
    assertTrue(classSource.javadoc().contains("<table>"), classSource.javadoc());
    assertTrue(classSource.javadoc().contains("使用者"), classSource.javadoc());
    assertFalse(classSource.javadoc().contains("\\u4f7f"), classSource.javadoc());
    var methodSource =
        snapshot.methods().values().stream()
            .filter(source -> source.javadoc().contains("方法說明"))
            .findFirst()
            .orElseThrow();
    assertTrue(methodSource.javadoc().contains("方法說明"), methodSource.javadoc());
    assertTrue(methodSource.javadoc().contains("<pre>{@code"), methodSource.javadoc());
    assertTrue(
        methodSource.javadoc().contains("{\"literal\":\"\\\\u4f7f\\\\u7528\"}"),
        methodSource.javadoc());
    assertFalse(methodSource.javadoc().contains("* {\"literal\""), methodSource.javadoc());
    assertFalse(methodSource.javadoc().contains("@param"), methodSource.javadoc());
    assertFalse(methodSource.javadoc().contains("@return"), methodSource.javadoc());
    assertFalse(methodSource.javadoc().contains("@see"), methodSource.javadoc());
  }

  @Test
  void processesJava25ConsumerSourceWithTheJdk25Artifact() throws Exception {
    Compilation result =
        compile(
            "fixture/SourceVersionFixture.java",
            "25",
            """
            package fixture;
            import io.github.samzhu.topplecat.junit.*;
            class SourceVersionFixture {
              @ToppleAcceptanceTest("AC-SOURCE-VERSION")
              void accepts(ToppleCase c, ToppleScenario scenario, ExampleStage example) {
                scenario.then(example).matches(c);
              }
              static class ExampleStage extends ToppleStage {
                void matches(ToppleCase c) {}
              }
            }
            """);
    assertTrue(result.success(), "--release 25" + result.messages());
  }

  @Test
  void rejectsMethodsWithoutTheRequiredScenarioAndStageParameters() throws Exception {
    Compilation result =
        compile(
            "fixture/MissingScenario.java",
            """
            package fixture;
            import io.github.samzhu.topplecat.junit.*;
            class MissingScenario {
              @ToppleAcceptanceTest("AC-MISSING")
              void accepts(ToppleCase c) {}
            }
            """);

    assertFalse(result.success());
    assertTrue(
        result.messages().contains("ToppleScenario must be the one non-generic second parameter"));
    assertTrue(result.messages().contains("requires one or more concrete Stage parameters"));
    assertFalse(Files.exists(result.classes().resolve("META-INF/topplecat/contracts/index")));
  }

  @Test
  void rejectsInvalidPhaseOrderInheritedStepsAndNonVoidSteps() throws Exception {
    Compilation result =
        compile(
            "fixture/InvalidScenario.java",
            """
            package fixture;
            import io.github.samzhu.topplecat.junit.*;
            class InvalidScenario {
              @ToppleAcceptanceTest("AC-INVALID")
              void rejects(ToppleCase c, ToppleScenario scenario, ChildStage child) {
                scenario.given(child).inherited_step();
                scenario.then(child).returns_a_value();
                scenario.when(child).checks_out();
              }
              static class ParentStage extends ToppleStage { void inherited_step() {} }
              static class ChildStage extends ParentStage {
                String returns_a_value() { return "not allowed"; }
                void checks_out() {}
              }
            }
            """);

    assertFalse(result.success());
    assertTrue(
        result
            .messages()
            .contains("must be declared directly on the concrete Stage parameter type"),
        result.messages());
    assertTrue(result.messages().contains("non-private, non-static, non-final void method"));
    assertTrue(result.messages().contains("primary phases cannot move backward"));
  }

  @Test
  void emitsAStableDescriptorForEachValidSupplementaryProperty() throws Exception {
    Compilation result =
        compile(
            "fixture/PropertyFixture.java",
            """
            package fixture;
            import io.github.samzhu.topplecat.junit.*;
            import io.github.samzhu.topplecat.junit.property.*;
            import org.junit.jupiter.api.DisplayName;
            class PropertyFixture {
              @ToppleAcceptanceTest("AC-PROPERTY")
              void examples(ToppleCase c, ToppleScenario scenario, ExampleStage example) {
                scenario.then(example).matches(c);
              }
              @DisplayName("折扣後金額不為負數")
              @ToppleProperty(value = "AC-PROPERTY", tries = 25, maxDiscards = 4, maxShrinks = 3)
              void remainsGeneral(PropertyTrials trial) { }
              static class ExampleStage extends ToppleStage { void matches(ToppleCase c) {} }
            }
            """);

    assertTrue(result.success(), result.messages());
    Path properties = result.classes().resolve("META-INF/topplecat/properties");
    List<String> index = Files.readAllLines(properties.resolve("index"));
    assertEquals(1, index.size());
    CompilerPropertyDescriptor descriptor =
        CompilerPropertyDescriptorJson.read(Files.readString(properties.resolve(index.getFirst())));
    assertEquals("AC-PROPERTY", descriptor.acId());
    assertEquals("折扣後金額不為負數", descriptor.title());
    assertEquals("remainsGeneral", descriptor.methodName());
    assertEquals(25, descriptor.tries());
    assertEquals(4, descriptor.maxDiscards());
    assertEquals(3, descriptor.maxShrinks());
    assertEquals(64, descriptor.sourceDigest().length());
  }

  @Test
  void rejectsInvalidPropertySignaturesAndLimitsWithoutCreatingADescriptor() throws Exception {
    Compilation result =
        compile(
            "fixture/InvalidProperty.java",
            """
            package fixture;
            import io.github.samzhu.topplecat.junit.property.*;
            class InvalidProperty {
              @ToppleProperty(value = "AC-PROPERTY", tries = 0) String invalid(String value) { return value; }
            }
            """);

    assertFalse(result.success());
    assertTrue(result.messages().contains("@ToppleProperty"), result.messages());
    assertFalse(Files.exists(result.classes().resolve("META-INF/topplecat/properties/index")));
  }

  private Compilation compile(String relative, String source) throws Exception {
    return compile(relative, "25", source);
  }

  private Compilation compile(String relative, String release, String source) throws Exception {
    return compile(Map.of(relative, source), release);
  }

  private Compilation compile(Map<String, String> sources) throws Exception {
    return compile(sources, "25");
  }

  private Compilation compile(Map<String, String> sources, String release) throws Exception {
    return compile(sources, release, false);
  }

  private Compilation compile(Map<String, String> sources, String release, boolean reviewSources)
      throws Exception {
    Path root = tempDir.resolve("src");
    List<Path> files =
        sources.entrySet().stream()
            .map(entry -> {
              try {
                Path file = root.resolve(entry.getKey());
                Files.createDirectories(file.getParent());
                Files.writeString(file, entry.getValue());
                return file;
              } catch (java.io.IOException exception) {
                throw new IllegalStateException(exception);
              }
            })
            .toList();
    Path classes = tempDir.resolve("classes-" + Math.abs(sources.hashCode()) + "-" + reviewSources);
    JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
    DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
    try (StandardJavaFileManager manager =
        compiler.getStandardFileManager(diagnostics, null, null)) {
      List<String> options =
          new ArrayList<>(
              List.of(
                  "--release", release,
                  "-classpath", System.getProperty("java.class.path"),
                  "-processorpath", System.getProperty("java.class.path"),
                  "-processor", ToppleAcceptanceProcessor.class.getName(),
                  "-d", classes.toString()));
      if (reviewSources) {
        options.add("-A" + CompilerReviewSources.OPTION + "=true");
      }
      JavaCompiler.CompilationTask task =
          compiler.getTask(
              null,
              manager,
              diagnostics,
              options,
              null,
              manager.getJavaFileObjectsFromPaths(files));
      return new Compilation(
          Boolean.TRUE.equals(task.call()),
          classes,
          diagnostics.getDiagnostics().stream()
              .map(Object::toString)
              .reduce("", (left, right) -> left + "\n" + right));
    }
  }

  private record Compilation(boolean success, Path classes, String messages) {}
}
