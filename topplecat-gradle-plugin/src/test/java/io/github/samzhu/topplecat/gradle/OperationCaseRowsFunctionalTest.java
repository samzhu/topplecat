package io.github.samzhu.topplecat.gradle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.samzhu.topplecat.core.ContractDefinitionJson;
import io.github.samzhu.topplecat.core.ContractIntegrityResultJson;
import io.github.samzhu.topplecat.core.EvidenceGate;
import io.github.samzhu.topplecat.core.EvidenceVerdict;
import io.github.samzhu.topplecat.core.NarrativeStep;
import io.github.samzhu.topplecat.core.NarrativeStepStatus;
import io.github.samzhu.topplecat.core.OperationResult;
import io.github.samzhu.topplecat.core.OperationResultKind;
import io.github.samzhu.topplecat.core.OperationResultStatus;
import io.github.samzhu.topplecat.core.ToppleEvidenceJson;
import io.github.samzhu.topplecat.report.CaseResultStatus;
import io.github.samzhu.topplecat.report.ReportJson;
import io.github.samzhu.topplecat.report.VerificationCase;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.bytebuddy.ByteBuddy;
import org.gradle.testkit.runner.GradleRunner;
import org.gradle.testkit.runner.TaskOutcome;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class OperationCaseRowsFunctionalTest {
  @TempDir Path project;

  @Test
  void gradleCheckReviewSealAndVerifyRecordOperationComparisonsSafely() throws Exception {
    writeProject();
    writeAcceptance();
    writeCase(
        project.resolve("src/test/resources/topplecat/cases/rows.json"),
        List.of(
            new CaseRow("bob", "bob", "bob@example.invalid", 200),
            new CaseRow("alice", "alice", "alice@example.invalid", 200)));
    writeCase(
        project.resolve("src/hiddenTest/resources/topplecat/cases/rows.json"),
        List.of(new CaseRow("hidden-row-secret", "reviewer", "reviewer@example.invalid", 200)));

    var check = runner("toppleCatCheck").build();

    assertEquals(TaskOutcome.SUCCESS, check.task(":toppleCatCompileContracts").getOutcome());
    assertEquals(TaskOutcome.SUCCESS, check.task(":toppleCatCheck").getOutcome());
    var definition =
        ContractDefinitionJson.read(
            Files.readString(project.resolve("build/topplecat/contract-definition.json")));
    var steps = definition.acceptanceConditions().getFirst().scenario().steps();
    var profileStep = steps.get(0);
    var accountStep = steps.get(1);
    var checkStep =
        steps.stream().filter(step -> !step.checks().isEmpty()).findFirst().orElseThrow();
    assertEquals("profile", profileStep.operations().getFirst().id());
    assertEquals("account", accountStep.operations().getFirst().id());
    assertEquals(
        "/inputs/username", profileStep.operations().getFirst().inputs().getFirst().jsonPointer());
    assertEquals(
        "/inputs/username", accountStep.operations().getFirst().inputs().getFirst().jsonPointer());
    assertEquals("MATCHES", checkStep.checks().get(1).operator().name());
    assertEquals("profile", checkStep.checks().getLast().operation());
    assertEquals("account", checkStep.checks().getLast().otherOperation());

    runner("toppleCatReview").build();
    var review = ReportJson.readJavaClassReview(onlyReviewData());
    assertEquals(
        List.of("bob", "alice", "hidden-row-secret"),
        review.view().acceptanceConditions().getFirst().cases().stream()
            .map(io.github.samzhu.topplecat.report.ReviewCase::caseId)
            .toList());
    runner("toppleCatSeal").build();
    var passingVerify = runner("toppleCatVerify").build();
    assertEquals(TaskOutcome.SUCCESS, passingVerify.task(":toppleCatVerify").getOutcome());

    var passingData = verificationCase("bob");
    var passingChecks = recordedStep(passingData).operationResults();
    var passingRegex = checkResult(passingChecks, 1);
    var passingIdentity = checkResult(passingChecks, 4);
    assertEquals(OperationResultStatus.PASSED, passingRegex.status());
    assertTrue(passingRegex.left().present());
    assertEquals("acct-b", passingRegex.left().value().asString());
    assertEquals(OperationResultStatus.PASSED, passingIdentity.status());
    assertTrue(passingIdentity.left().present());
    assertTrue(passingIdentity.right().present());
    assertEquals("acct-b", passingIdentity.left().value().asString());
    assertEquals("acct-b", passingIdentity.right().value().asString());
    var passingProfileExpected = expectedResult(passingChecks, "profileHttp");
    var passingEmailExpected = expectedResult(passingChecks, "email");
    var passingAccountExpected = expectedResult(passingChecks, "accountRows");
    assertEquals("profile", passingProfileExpected.operationId());
    assertTrue(passingProfileExpected.left().present());
    assertTrue(passingProfileExpected.right().present());
    assertEquals(200, passingProfileExpected.left().value().get("status").intValue());
    assertEquals("account", passingAccountExpected.operationId());
    assertTrue(passingAccountExpected.left().present());
    assertTrue(passingAccountExpected.right().present());
    assertEquals("profile", passingEmailExpected.operationId());
    assertEquals("ASSERTED", passingData.expectedConsumption().get("profileHttp"));
    assertEquals("ASSERTED", passingData.expectedConsumption().get("email"));
    assertEquals("ASSERTED", passingData.expectedConsumption().get("accountRows"));

    String feedback = Files.readString(project.resolve("build/topplecat/agent-feedback.json"));
    assertFalse(feedback.contains("acct-b"));
    assertFalse(feedback.contains("bob@example.invalid"));
    assertFalse(feedback.contains("hidden-row-secret"));
    assertFalse(feedback.contains("reviewer@example.invalid"));
    assertFalse(feedback.contains("reviewer"));
    var passingEvidence =
        ToppleEvidenceJson.read(Files.readString(project.resolve("build/topplecat/evidence.json")));
    assertEquals(EvidenceVerdict.PASS, passingEvidence.verdict());
    assertEquals(EvidenceVerdict.PASS, gate(passingEvidence.gates(), "JUNIT"));
    assertEquals(EvidenceVerdict.PASS, gate(passingEvidence.gates(), "EXPECTED_CONSUMPTION"));
    assertEquals(EvidenceVerdict.PASS, gate(passingEvidence.gates(), "CONTRACT_INTEGRITY"));
    assertEquals(EvidenceVerdict.DISABLED, gate(passingEvidence.gates(), "MUTATION"));

    Path service = project.resolve("src/main/java/example/ProfileService.java");
    Files.writeString(
        service,
        Files.readString(service)
            .replace(
                "\"userId\", \"acct-\" + username.substring(0, 1).toLowerCase()",
                "\"userId\", username.startsWith(\"b\") ? \"acct-other\" : \"acct-\""
                    + " + username.substring(0, 1).toLowerCase()"));
    var failedVerify = runner("toppleCatVerify").buildAndFail();
    assertTrue(
        List.of(TaskOutcome.SUCCESS, TaskOutcome.FROM_CACHE)
            .contains(failedVerify.task(":compileJava").getOutcome()),
        failedVerify.getOutput());
    assertTrue(failedVerify.getOutput().contains("ToppleCat verification verdict is FAIL"));

    var failedBob = verificationCase("bob");
    var failedAlice = verificationCase("alice");
    assertEquals(CaseResultStatus.FAIL, failedBob.status());
    assertEquals(CaseResultStatus.PASS, failedAlice.status());
    var checkStepResult = recordedStep(failedBob);
    assertTrue(checkStepResult.stepId().contains("#checks"));
    var failedChecks = checkStepResult.operationResults();
    assertEquals(OperationResultStatus.PASSED, checkResult(failedChecks, 1).status());
    var failedIdentity = checkResult(failedChecks, 4);
    assertTrue(failedIdentity.left().present());
    assertTrue(failedIdentity.right().present());
    assertEquals("acct-other", failedIdentity.left().value().asString());
    assertEquals("acct-b", failedIdentity.right().value().asString());
    assertEquals(OperationResultKind.CHECK, failedIdentity.kind());
    assertEquals(OperationResultStatus.FAILED, failedIdentity.status());
    assertEquals(4, failedIdentity.checkIndex());
    assertEquals("profile", failedIdentity.operationId());
    assertTrue(failedChecks.stream().anyMatch(result -> result.operationId().equals("account")));
    assertEquals("ASSERTED", failedBob.expectedConsumption().get("profileHttp"));
    assertEquals("ASSERTED", failedBob.expectedConsumption().get("email"));
    assertEquals("ASSERTED", failedBob.expectedConsumption().get("accountRows"));
    var failedAccountResult = expectedResult(failedChecks, "accountRows");
    assertEquals("account", failedAccountResult.operationId());
    var failedProfileResult = expectedResult(failedChecks, "profileHttp");
    assertTrue(failedProfileResult.left().present());
    assertTrue(failedProfileResult.right().present());
    assertEquals(200, failedProfileResult.left().value().get("status").intValue());
    var failedEmailResult = expectedResult(failedChecks, "email");
    assertEquals(OperationResultStatus.PASSED, failedEmailResult.status());
    assertTrue(failedEmailResult.left().present());
    assertTrue(failedEmailResult.right().present());
    assertEquals("bob@example.invalid", failedEmailResult.left().value().asString());
    assertEquals("bob@example.invalid", failedEmailResult.right().value().asString());
    assertEquals(
        NarrativeStepStatus.SKIPPED,
        failedBob.steps().stream()
            .filter(step -> step.stepId().contains("#completes"))
            .findFirst()
            .orElseThrow()
            .status());
    var evidence =
        ToppleEvidenceJson.read(Files.readString(project.resolve("build/topplecat/evidence.json")));
    assertEquals(EvidenceVerdict.FAIL, evidence.verdict());
    assertEquals(EvidenceVerdict.FAIL, gate(evidence.gates(), "JUNIT"));
    assertEquals(EvidenceVerdict.PASS, gate(evidence.gates(), "EXPECTED_CONSUMPTION"));
    assertEquals(EvidenceVerdict.PASS, gate(evidence.gates(), "CONTRACT_INTEGRITY"));
    assertEquals(EvidenceVerdict.DISABLED, gate(evidence.gates(), "MUTATION"));

    String failedFeedback =
        Files.readString(project.resolve("build/topplecat/agent-feedback.json"));
    assertFalse(failedFeedback.contains("acct-other"));
    assertFalse(failedFeedback.contains("acct-b"));
    assertFalse(failedFeedback.contains("bob@example.invalid"));
    assertFalse(failedFeedback.contains("hidden-row-secret"));
    assertFalse(failedFeedback.contains("reviewer@example.invalid"));
    assertFalse(failedFeedback.contains("reviewer"));
    String failedReview = onlyReviewData();
    assertFalse(failedReview.contains("acct-other"));
  }

  @Test
  void verifyAttributesExpected418AgainstActual401ToItsDeclaredOperation() throws Exception {
    writeProject();
    writeAcceptance();
    writeCase(
        project.resolve("src/test/resources/topplecat/cases/rows.json"),
        List.of(new CaseRow("status-mismatch", "reject", "reject@example.invalid", 418)));

    runner("toppleCatCheck").build();
    runner("toppleCatReview").build();
    runner("toppleCatSeal").build();
    var verify = runner("toppleCatVerify").buildAndFail();
    assertTrue(verify.getOutput().contains("ToppleCat verification verdict is FAIL"));

    var testCase = verificationCase("status-mismatch");
    var statusResult = expectedResult(recordedStep(testCase).operationResults(), "profileHttp");
    assertEquals("profile", statusResult.operationId());
    assertEquals(OperationResultStatus.FAILED, statusResult.status());
    assertTrue(statusResult.left().present());
    assertTrue(statusResult.right().present());
    assertEquals(401, statusResult.left().value().get("status").intValue());
    assertEquals(418, statusResult.right().value().get("status").intValue());
    var evidence =
        ToppleEvidenceJson.read(Files.readString(project.resolve("build/topplecat/evidence.json")));
    assertEquals(EvidenceVerdict.FAIL, gate(evidence.gates(), "JUNIT"));
    assertEquals(EvidenceVerdict.PASS, gate(evidence.gates(), "CONTRACT_INTEGRITY"));
  }

  @Test
  void existingSealRejectsPatternChangeThroughGradleIntegrity() throws Exception {
    integrityRejectsMutation("pattern = \"acct-[a-z]+\"", "pattern = \"acct-[a-z]{1,8}\"");
  }

  @Test
  void existingSealRejectsRegexModeChangeThroughGradleIntegrity() throws Exception {
    integrityRejectsMutation(
        "operator = OperationCheck.Operator.MATCHES", "operator = OperationCheck.Operator.FIND");
  }

  @Test
  void existingSealRejectsRegexFlagChangeThroughGradleIntegrity() throws Exception {
    integrityRejectsMutation("flags = 0", "flags = 2");
  }

  @Test
  void checkAttributesMissingHiddenExpectedGroupWithoutPrintingItsValues() throws Exception {
    writeProject();
    writeAcceptance();
    writeCase(
        project.resolve("src/test/resources/topplecat/cases/rows.json"),
        List.of(new CaseRow("public-row", "public-user", "public@example.invalid", 200)));
    Path hidden = project.resolve("src/hiddenTest/resources/topplecat/cases/rows.json");
    Files.createDirectories(hidden.getParent());
    Files.writeString(
        hidden,
        """
        [{"caseId":"hidden-row-secret","acId":"AC-PROFILE","inputs":{"username":"reviewer-value-secret"},"expected":{"unrelated":true}}]
        """);

    var check = runner("toppleCatCheck").buildAndFail();

    assertTrue(check.getOutput().contains("AC-PROFILE"), check.getOutput());
    assertTrue(check.getOutput().contains("operation profile"), check.getOutput());
    assertTrue(check.getOutput().contains("ProfileAcceptanceTest.java:"), check.getOutput());
    assertTrue(check.getOutput().contains("whole expected key profileHttp"), check.getOutput());
    assertFalse(check.getOutput().contains("reviewer-value-secret"));
  }

  private void integrityRejectsMutation(String original, String changed) throws Exception {
    writeProject();
    writeAcceptance();
    writeCase(
        project.resolve("src/test/resources/topplecat/cases/rows.json"),
        List.of(new CaseRow("public-row", "public-user", "public@example.invalid", 200)));

    runner("toppleCatSeal").build();
    Path source = project.resolve("src/test/java/example/ProfileAcceptanceTest.java");
    Files.writeString(source, Files.readString(source).replace(original, changed));
    var integrity = runner("toppleCatContractIntegrity").build();
    assertEquals(TaskOutcome.SUCCESS, integrity.task(":toppleCatCheck").getOutcome());
    assertEquals(
        EvidenceVerdict.FAIL,
        ContractIntegrityResultJson.read(
                Files.readString(
                    project.resolve("build/topplecat/runs/current/contract-integrity.json")))
            .verdict());
  }

  private void writeProject() throws Exception {
    TestKitProject.initialize(project, "operation-rows");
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
        toppleCat {
            hiddenTests { enabled.set(false) }
            mutationTesting { enabled.set(false) }
        }
        """
            .formatted(junit, core, byteBuddy));
  }

  private void writeAcceptance() throws Exception {
    Path source = project.resolve("src/test/java/example/ProfileAcceptanceTest.java");
    Files.createDirectories(source.getParent());
    Files.writeString(
        source,
        """
        package example;
        import io.github.samzhu.topplecat.junit.*;
        class ProfileAcceptanceTest {
            @ToppleAcceptanceTest("AC-PROFILE")
            void accepts(ToppleCase c, ToppleScenario scenario, ProfileStage profile) {
                scenario.given(profile).loads(c.input("username", String.class));
                scenario.when(profile).loads(c.input("username", String.class));
                scenario.then(profile).checks(c);
                scenario.and(profile).completes();
            }
            static class ProfileStage extends ToppleStage {
                @Operation(id = "profile", target = "Identity provider", method = "GET",
                    uri = "/profile", expected = {"profileHttp", "email"}, onCall = 1)
                @Operation(id = "account", target = "Identity provider database", method = "SELECT",
                    expected = "accountRows", onCall = 2)
                void loads(@OperationInput(name = "username", in = OperationInput.In.QUERY,
                    operation = "profile", onCall = 1)
                    @OperationInput(name = "username", in = OperationInput.In.ARGUMENT,
                        operation = "account", onCall = 2) String username) {
                    if (++loadCount == 1) {
                        profile = ProfileService.profile(username);
                        step().observe("profile", profile);
                    } else {
                        account = ProfileService.account(username);
                        step().observe("account", account);
                    }
                }
                private int loadCount;
                private java.util.Map<String, Object> profile;
                private java.util.Map<String, Object> account;
                @OperationCheck(operation = "profile", field = "/userId",
                    operator = OperationCheck.Operator.NON_BLANK)
                @OperationCheck(operation = "profile", field = "/userId",
                    operator = OperationCheck.Operator.MATCHES,
                    pattern = "acct-[a-z]+", flags = 0)
                @OperationCheck(operation = "profile", field = "/userId",
                    operator = OperationCheck.Operator.EQUAL, otherOperation = "profile",
                    otherInput = "username", negated = true)
                @OperationCheck(operation = "profile", field = "/email",
                    operator = OperationCheck.Operator.EQUAL, otherOperation = "account",
                    otherField = "/user_account/email")
                @OperationCheck(operation = "profile", field = "/userId",
                    operator = OperationCheck.Operator.EQUAL, otherOperation = "account",
                    otherField = "/user_account/user_id")
                void checks(ToppleCase c) {
                    c.verify("profileHttp", java.util.Map.of("status", profile.get("status")));
                    c.verify("email", profile.get("email"));
                    c.verify("accountRows", account.get("rows"));
                }
                void completes() {}
            }
        }
        """);
    Path service = project.resolve("src/main/java/example/ProfileService.java");
    Files.createDirectories(service.getParent());
    Files.writeString(
        service,
        """
        package example;
        import java.util.Map;
        public final class ProfileService {
            private ProfileService() {}
            public static Map<String, Object> profile(String username) {
                return Map.of("status", username.equals("reject") ? 401 : 200,
                    "userId", "acct-" + username.substring(0, 1).toLowerCase(),
                    "email", username + "@example.invalid");
            }
            public static Map<String, Object> account(String username) {
                return Map.of("rows", 1,
                    "user_account", Map.of(
                        "user_id", "acct-" + username.substring(0, 1).toLowerCase(),
                        "email", username + "@example.invalid"));
            }
        }
        """);
  }

  private void writeCase(Path file, List<CaseRow> rows) throws Exception {
    Files.createDirectories(file.getParent());
    Files.writeString(
        file,
        """
        %s
        """
            .formatted(
                rows.stream()
                    .map(row ->
                        "{\"caseId\":\"%s\",\"acId\":\"AC-PROFILE\",\"inputs\":{\"username\":\"%s\"},\"expected\":{\"profileHttp\":{\"status\":%d},\"email\":\"%s\",\"accountRows\":1}}"
                            .formatted(row.caseId(), row.username(), row.status(), row.email()))
                    .collect(java.util.stream.Collectors.joining(",", "[", "]"))));
  }

  private String onlyReviewData() throws Exception {
    Path review = project.resolve("build/topplecat/reports/review");
    try (var files = Files.walk(review)) {
      return Files.readString(
          files
              .filter(path -> path.getFileName().toString().equals("data.json"))
              .findFirst()
              .orElseThrow());
    }
  }

  private VerificationCase verificationCase(String caseId) throws Exception {
    var report =
        ReportJson.readVerification(
            Files.readString(project.resolve("build/topplecat/reports/verification/data.json")));
    return report.acceptanceConditions().getFirst().cases().stream()
        .filter(row -> row.caseId().equals(caseId))
        .findFirst()
        .orElseThrow();
  }

  private NarrativeStep recordedStep(VerificationCase testCase) {
    return testCase.steps().stream()
        .filter(step -> step.stepId().contains("#checks"))
        .findFirst()
        .orElseThrow();
  }

  private OperationResult checkResult(List<OperationResult> results, int checkIndex) {
    return results.stream()
        .filter(result -> result.kind() == OperationResultKind.CHECK)
        .filter(result -> result.checkIndex() == checkIndex)
        .findFirst()
        .orElseThrow();
  }

  private OperationResult expectedResult(List<OperationResult> results, String expectedKey) {
    return results.stream()
        .filter(result -> result.kind() == OperationResultKind.EXPECTED)
        .filter(result -> result.expectedKey().equals(expectedKey))
        .findFirst()
        .orElseThrow();
  }

  private EvidenceVerdict gate(List<EvidenceGate> gates, String name) {
    return gates.stream()
        .filter(gate -> gate.name().equals(name))
        .findFirst()
        .orElseThrow()
        .verdict();
  }

  private record CaseRow(String caseId, String username, String email, int status) {}

  private GradleRunner runner(String... arguments) {
    return GradleRunner.create()
        .withProjectDir(project.toFile())
        .withPluginClasspath()
        .withArguments(List.of(arguments));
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
