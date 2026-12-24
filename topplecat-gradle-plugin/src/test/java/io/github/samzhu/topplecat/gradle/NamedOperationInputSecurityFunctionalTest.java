package io.github.samzhu.topplecat.gradle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.samzhu.topplecat.core.NarrativeStepStatus;
import io.github.samzhu.topplecat.report.CaseResultStatus;
import io.github.samzhu.topplecat.report.ReportJson;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.bytebuddy.ByteBuddy;
import org.gradle.testkit.runner.GradleRunner;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class NamedOperationInputSecurityFunctionalTest {
  @TempDir Path project;

  @Test
  void reviewRedactsNamedInputsBeforeInterpolationForPublicAndHiddenRows() throws Exception {
    writeProject();
    writeAcceptance(false);
    writeCase(
        "src/test/resources/topplecat/cases/rows.json",
        "public-row",
        "password",
        "public-reviewer-marker",
        "customer-alex");
    writeCase(
        "src/hiddenTest/resources/topplecat/cases/rows.json",
        "hidden-row",
        "password",
        "hidden-reviewer-marker",
        "customer-blair");

    runner("toppleCatCheck").build();
    runner("toppleCatReview").build();

    String review = reviewFiles();
    assertFalse(review.contains("public-reviewer-marker"));
    assertFalse(review.contains("hidden-reviewer-marker"));
    assertTrue(review.contains("[REDACTED]"));
    assertTrue(review.contains("customer-alex"));
    assertTrue(review.contains("customer-blair"));
  }

  @Test
  void verifyRedactsNamedInputsFromGeneratedEvidenceAfterPublicAndHiddenStagesRun()
      throws Exception {
    writeProject();
    writeOperationAcceptance();
    String publicUsername = "customer-alex";
    String hiddenUsername = "customer-blair";
    writeOperationCase(
        "src/test/resources/topplecat/cases/rows.json",
        "public-row",
        publicUsername,
        passwordMarkerFor(publicUsername),
        200);
    writeOperationCase(
        "src/hiddenTest/resources/topplecat/cases/rows.json",
        "hidden-row-secret",
        hiddenUsername,
        passwordMarkerFor(hiddenUsername),
        401);

    var check = runner("toppleCatCheck").build();
    var review = runner("toppleCatReview").build();
    var seal = runner("toppleCatSeal").build();
    var verify = runner("toppleCatVerify").buildAndFail();
    assertTrue(verify.getOutput().contains("ToppleCat verification verdict is FAIL"));

    Path build = project.resolve("build/topplecat");
    Path archivedRun = archivedRun(build.resolve("runs"));
    Path reviewRoot = build.resolve("reports/review");
    Path verification = build.resolve("reports/verification");
    Path reviewClass;
    try (var classes = Files.list(reviewRoot.resolve("classes"))) {
      reviewClass = classes.filter(Files::isDirectory).findFirst().orElseThrow();
    }
    Path reviewHtmlPath = reviewClass.resolve("index.html");
    Path reviewDataPath = reviewClass.resolve("data.json");
    Path contractPath = build.resolve("contract-definition.json");
    Path reviewerPath = archivedRun.resolve("reviewer-definition.json");
    Path narrativePath = archivedRun.resolve("narrative-executions.jsonl");
    Path verificationRunPath = archivedRun.resolve("verification-run.json");
    Path verificationHtmlPath = verification.resolve("index.html");
    Path verificationDataPath = verification.resolve("data.json");
    Path feedbackPath = build.resolve("agent-feedback.json");
    Map<Path, String> artifacts = new LinkedHashMap<>();
    for (Path path :
        List.of(
            contractPath,
            reviewerPath,
            narrativePath,
            verificationRunPath,
            reviewRoot.resolve("index.html"),
            reviewHtmlPath,
            reviewDataPath,
            verificationHtmlPath,
            verificationDataPath,
            feedbackPath)) {
      artifacts.put(path, Files.readString(path));
    }
    String contract = artifacts.get(contractPath);
    String reviewer = artifacts.get(reviewerPath);
    String narrative = artifacts.get(narrativePath);
    String verificationRun = artifacts.get(verificationRunPath);
    String verificationData = artifacts.get(verificationDataPath);
    var cases =
        ReportJson.readVerification(verificationData).acceptanceConditions().getFirst().cases();
    assertEquals(2, cases.size());
    var publicCase = cases.getFirst();
    var hiddenCase = cases.getLast();
    assertEquals("public-row", publicCase.caseId());
    assertEquals("hidden-row-secret", hiddenCase.caseId());
    assertEquals(CaseResultStatus.PASS, publicCase.status());
    assertEquals(NarrativeStepStatus.PASS, publicCase.steps().getFirst().status());
    assertEquals(
        publicUsername, publicCase.steps().getFirst().actualArguments().getFirst().textValue());
    assertEquals("[REDACTED]", publicCase.steps().getFirst().actualArguments().get(1).textValue());
    assertEquals(CaseResultStatus.FAIL, hiddenCase.status());
    assertEquals(NarrativeStepStatus.PASS, hiddenCase.steps().getFirst().status());
    assertEquals(
        hiddenUsername, hiddenCase.steps().getFirst().actualArguments().getFirst().textValue());
    assertEquals("[REDACTED]", hiddenCase.steps().getFirst().actualArguments().get(1).textValue());
    var failedStep = hiddenCase.steps().get(1);
    assertEquals(NarrativeStepStatus.FAIL, failedStep.status());
    var difference = failedStep.comparisons().getFirst().differences().getFirst();
    assertEquals("expected.response.status", difference.path());
    assertEquals(401, difference.expected().intValue());
    assertEquals(200, difference.actual().intValue());
    assertFalse(hiddenCase.failure().isBlank());

    assertTrue(contract.contains("public-row") && contract.contains(publicUsername));
    assertFalse(contract.contains("hidden-row-secret") || contract.contains(hiddenUsername));
    assertTrue(reviewer.contains("public-row") && reviewer.contains("hidden-row-secret"));
    assertTrue(reviewer.contains(publicUsername) && reviewer.contains(hiddenUsername));
    String reviewData = artifacts.get(reviewDataPath);
    assertTrue(reviewData.contains("public-row") && reviewData.contains("hidden-row-secret"));
    assertTrue(reviewData.contains(publicUsername) && reviewData.contains(hiddenUsername));
    assertTrue(artifacts.get(reviewRoot.resolve("index.html")).contains("classes/"));
    assertTrue(narrative.contains("actualArguments"));
    assertTrue(verificationRun.contains("hidden-row-secret"));
    assertTrue(
        List.of(
                contract,
                reviewer,
                narrative,
                verificationRun,
                artifacts.get(reviewHtmlPath),
                reviewData,
                artifacts.get(verificationHtmlPath),
                verificationData)
            .stream()
            .allMatch(content -> content.contains("[REDACTED]")));
    String feedback = artifacts.get(feedbackPath);
    assertFalse(feedback.contains("hidden-row-secret"));
    assertFalse(feedback.contains(hiddenUsername));
    assertFalse(feedback.contains(hiddenCase.failure()));

    List<String> commandOutputs =
        List.of(check.getOutput(), review.getOutput(), seal.getOutput(), verify.getOutput());
    String publicPassword = passwordMarkerFor(publicUsername);
    String hiddenPassword = passwordMarkerFor(hiddenUsername);
    for (var artifact : artifacts.entrySet()) {
      assertFalse(
          artifact.getValue().contains(publicPassword)
              || artifact.getValue().contains(hiddenPassword),
          "synthetic credential leaked to " + project.relativize(artifact.getKey()));
    }
    for (String output : commandOutputs) {
      assertFalse(output.contains(publicPassword) || output.contains(hiddenPassword));
    }
  }

  @Test
  void checkAndReviewRejectCredentialWireBindingsWithoutPrintingCaseValues() throws Exception {
    writeProject();
    writeAcceptance(true);
    writeCase(
        "src/test/resources/topplecat/cases/rows.json",
        "public-row",
        "value",
        "public-opaque-marker",
        "customer-alex");
    writeCase(
        "src/hiddenTest/resources/topplecat/cases/rows.json",
        "hidden-row",
        "value",
        "hidden-opaque-marker",
        "customer-blair");

    var check = runner("toppleCatCheck").buildAndFail();
    var review = runner("toppleCatReview").buildAndFail();

    assertTrue(check.getOutput().contains("declares a credential input binding"));
    assertTrue(review.getOutput().contains("declares a credential input binding"));
    assertFalse(check.getOutput().contains("public-opaque-marker"));
    assertFalse(check.getOutput().contains("hidden-opaque-marker"));
    assertFalse(review.getOutput().contains("public-opaque-marker"));
    assertFalse(review.getOutput().contains("hidden-opaque-marker"));
  }

  @Test
  void checkRejectsCredentialQueryParametersInLiteralOperationUris() throws Exception {
    writeProject();
    Path source = project.resolve("src/test/java/example/BindingAcceptanceTest.java");
    Files.createDirectories(source.getParent());
    Files.writeString(
        source,
        """
        package example;
        import io.github.samzhu.topplecat.junit.*;
        class BindingAcceptanceTest {
            @ToppleAcceptanceTest("AC-BINDING-SECURITY")
            void accepts(ToppleCase c, ToppleScenario scenario, LoginStage stage) {
                scenario.when(stage).loadsProfile();
            }
            static class LoginStage extends ToppleStage {
                @Operation(id = "profile", target = "Identity provider", method = "GET",
                    uri = "/profile?access_token=literal-query-marker")
                void loadsProfile() {}
            }
        }
        """);
    writeCase(
        "src/test/resources/topplecat/cases/rows.json",
        "public-row",
        "username",
        "ordinary-value",
        "customer-alex");

    var check = runner("toppleCatCheck").buildAndFail();

    assertTrue(check.getOutput().contains("URI contains credential values"));
    assertFalse(check.getOutput().contains("literal-query-marker"));
  }

  @Test
  void checkRejectsUserInfoAndCredentialFragmentsInLiteralOperationUris() throws Exception {
    writeProject();
    Path source = project.resolve("src/test/java/example/BindingAcceptanceTest.java");
    Files.createDirectories(source.getParent());
    writeCase(
        "src/test/resources/topplecat/cases/rows.json",
        "public-row",
        "username",
        "ordinary-value",
        "customer-alex");

    for (String uri :
        List.of(
            "https://user:synthetic-uri-credential@service.invalid/profile",
            "//user:synthetic-network-path-credential@service.invalid/profile",
            "/profile/{id}?access_token=synthetic-template-credential",
            "callback?access_token=synthetic-relative-credential",
            "?state=synthetic-relative-state",
            "#access_token=synthetic-relative-fragment-credential",
            "/callback?code=synthetic-uri-credential&next=%2Fhome",
            "/callback#access_token=synthetic-uri-credential&state=synthetic-uri-state")) {
      Files.writeString(
          source,
          """
          package example;
          import io.github.samzhu.topplecat.junit.*;
          class BindingAcceptanceTest {
              @ToppleAcceptanceTest("AC-BINDING-SECURITY")
              void accepts(ToppleCase c, ToppleScenario scenario, LoginStage stage) {
                  scenario.when(stage).loadsProfile();
              }
              static class LoginStage extends ToppleStage {
                  @Operation(id = "profile", target = "Identity provider", method = "GET", uri = "%s")
                  void loadsProfile() {}
              }
          }
          """
              .formatted(uri));

      var check = runner("toppleCatCheck").buildAndFail();

      assertTrue(check.getOutput().contains("operation profile URI contains credential values"));
      assertFalse(check.getOutput().contains("synthetic-uri-credential"));
      assertFalse(check.getOutput().contains("synthetic-uri-state"));
    }
  }

  private void writeProject() throws Exception {
    TestKitProject.initialize(project, "binding-security");
    Path junit = moduleJar("topplecat-junit");
    Path core = moduleJar("topplecat-core");
    Path byteBuddy = libraryJar(ByteBuddy.class);
    Files.writeString(
        project.resolve("build.gradle"),
        """
        plugins { id 'java'; id 'io.github.samzhu.topplecat' }
        repositories { mavenCentral() }
        dependencies {
            testImplementation files('%s', '%s', '%s')
            testImplementation 'org.junit.jupiter:junit-jupiter:6.1.1'
            testImplementation 'tools.jackson.core:jackson-databind:3.2.0'
            testImplementation 'tools.jackson.dataformat:jackson-dataformat-yaml:3.2.0'
            testRuntimeOnly 'org.junit.platform:junit-platform-launcher:6.1.1'
        }
        tasks.withType(JavaCompile).configureEach { options.release = 25 }
        toppleCat { mutationTesting { enabled.set(false) } }
        """
            .formatted(junit, core, byteBuddy));
  }

  private void writeAcceptance(boolean credentialHeader) throws Exception {
    Path source = project.resolve("src/test/java/example/BindingAcceptanceTest.java");
    Files.createDirectories(source.getParent());
    String operation =
        credentialHeader
            ? """
            @Operation(id = "login", target = "Identity provider", method = "POST", uri = "/login")
            void describes(@OperationInput(name = "Authorization", in = OperationInput.In.HEADER)
                String value) {}
            """
            : """
            @As("Sign in as {username} using {password}")
            void describes(String username, String password) {}
            """;
    String call =
        credentialHeader
            ? "scenario.when(stage).describes(c.input(\"value\", String.class));"
            : "scenario.when(stage).describes(c.input(\"username\", String.class),"
                + " c.input(\"password\", String.class));";
    Files.writeString(
        source,
        """
        package example;
        import io.github.samzhu.topplecat.junit.*;
        class BindingAcceptanceTest {
            @ToppleAcceptanceTest("AC-BINDING-SECURITY")
            void accepts(ToppleCase c, ToppleScenario scenario, LoginStage stage) {
                %s
            }
            static class LoginStage extends ToppleStage {
                %s
            }
        }
        """
            .formatted(call, operation));
  }

  private void writeOperationAcceptance() throws Exception {
    Path source = project.resolve("src/test/java/example/BindingAcceptanceTest.java");
    Files.createDirectories(source.getParent());
    Files.writeString(
        source,
        """
        package example;
        import io.github.samzhu.topplecat.junit.*;
        import java.util.Map;
        class BindingAcceptanceTest {
            @ToppleAcceptanceTest("AC-BINDING-SECURITY")
            void accepts(ToppleCase c, ToppleScenario scenario, LoginStage stage) {
                scenario.when(stage).submits(
                    c.input("username", String.class), c.input("password", String.class));
                scenario.then(stage).response_matches(c);
            }
            static class LoginStage extends ToppleStage {
                private Map<String, Object> response;
                @As("Submit {username} with {password}")
                @Operation(id = "login", target = "Identity provider", method = "POST",
                    uri = "/login", expected = {"response"})
                void submits(
                    @OperationInput(name = "username", in = OperationInput.In.ARGUMENT)
                        String username,
                    String password) {
                    if (!password.equals("synthetic-" + username + "-password-marker")) {
                        throw new AssertionError("Stage received an unexpected input.");
                    }
                    response = Map.of("status", 200);
                }
                void response_matches(ToppleCase c) {
                    c.verify("response", response);
                }
            }
        }
        """);
  }

  private void writeOperationCase(
      String relativePath, String caseId, String username, String password, int status)
      throws Exception {
    Path file = project.resolve(relativePath);
    Files.createDirectories(file.getParent());
    Files.writeString(
        file,
        """
        [{"caseId":"%s","acId":"AC-BINDING-SECURITY","inputs":{"username":"%s","password":"%s"},"expected":{"response":{"status":%d}}}]
        """
            .formatted(caseId, username, password, status));
  }

  private String passwordMarkerFor(String username) {
    return "synthetic-" + username + "-password-marker";
  }

  private Path archivedRun(Path runs) throws Exception {
    try (var directories = Files.list(runs)) {
      return directories
          .filter(Files::isDirectory)
          .filter(path -> !path.getFileName().toString().equals("current"))
          .findFirst()
          .orElseThrow();
    }
  }

  private void writeCase(
      String relativePath, String caseId, String inputName, String secret, String username)
      throws Exception {
    Path file = project.resolve(relativePath);
    Files.createDirectories(file.getParent());
    Files.writeString(
        file,
        """
        [{"caseId":"%s","acId":"AC-BINDING-SECURITY","inputs":{"%s":"%s","username":"%s"},"expected":{"accepted":true}}]
        """
            .formatted(caseId, inputName, secret, username));
  }

  private String reviewFiles() throws Exception {
    Path review = project.resolve("build/topplecat/reports/review");
    try (var files = Files.walk(review)) {
      return String.join(
          "\n",
          files
              .filter(Files::isRegularFile)
              .map(path -> {
                try {
                  return Files.readString(path);
                } catch (Exception exception) {
                  throw new IllegalStateException(exception);
                }
              })
              .toList());
    }
  }

  private GradleRunner runner(String... arguments) {
    var isolatedArguments = new ArrayList<String>();
    isolatedArguments.add("-Dtopplecat.stateRoot=" + project.resolve(".topplecat-state"));
    isolatedArguments.addAll(List.of(arguments));
    return GradleRunner.create()
        .withProjectDir(project.toFile())
        .withPluginClasspath()
        .withArguments(isolatedArguments);
  }

  private static Path moduleJar(String module) {
    String version = System.getProperty("topplecat.project.version");
    if (version == null || version.isBlank()) {
      throw new IllegalStateException("Missing topplecat.project.version test system property.");
    }
    Path root = Path.of("").toAbsolutePath();
    while (root != null && !Files.isRegularFile(root.resolve("settings.gradle.kts"))) {
      root = root.getParent();
    }
    if (root == null) {
      throw new IllegalStateException("Cannot locate the ToppleCat repository root.");
    }
    return root.resolve(module).resolve("build/libs").resolve(module + "-" + version + ".jar");
  }

  private static Path libraryJar(Class<?> type) {
    try {
      return Path.of(type.getProtectionDomain().getCodeSource().getLocation().toURI());
    } catch (Exception exception) {
      throw new IllegalStateException("Cannot locate test library " + type.getName(), exception);
    }
  }
}
