package io.github.samzhu.topplecat.junit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.samzhu.topplecat.core.CompilerPropertyDescriptor;
import io.github.samzhu.topplecat.core.CompilerPropertyDescriptorJson;
import io.github.samzhu.topplecat.core.CompilerScenarioDescriptor;
import io.github.samzhu.topplecat.core.CompilerScenarioDescriptorJson;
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
    Compilation ordinary = compile(sources, "21");
    Compilation review = compile(sources, "21", true);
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
  void processesJava21AndJava25ConsumerSourceWithTheRelease21Artifact() throws Exception {
    JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
    List<String> releases =
        compiler.getSourceVersions().stream()
                .anyMatch(version -> version.name().equals("RELEASE_25"))
            ? List.of("21", "25")
            : List.of("21");
    for (String release : releases) {
      Compilation result =
          compile(
              "fixture/SourceVersionFixture.java",
              release,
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
      assertTrue(result.success(), "--release " + release + result.messages());
    }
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
    return compile(relative, "21", source);
  }

  private Compilation compile(String relative, String release, String source) throws Exception {
    return compile(Map.of(relative, source), release);
  }

  private Compilation compile(Map<String, String> sources) throws Exception {
    return compile(sources, "21");
  }

  private Compilation compile(Map<String, String> sources, String release) throws Exception {
    return compile(sources, release, false);
  }

  private Compilation compile(Map<String, String> sources, String release, boolean reviewSources)
      throws Exception {
    Path root = tempDir.resolve("src");
    List<Path> files =
        sources.entrySet().stream()
            .map(
                entry -> {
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
