package io.github.samzhu.topplecat.gradle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.samzhu.topplecat.core.EvidenceVerdict;
import io.github.samzhu.topplecat.core.ToppleEvidenceJson;
import io.github.samzhu.topplecat.junit.ToppleAcceptanceTest;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import net.bytebuddy.ByteBuddy;
import org.gradle.testkit.runner.GradleRunner;
import org.gradle.testkit.runner.TaskOutcome;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class ManagedPitObservationFunctionalTest {
  private static final String SECRET_MARKER = "TC06_SYNTHETIC_PIT_FAILURE_MARKER";
  private static final String INTERRUPT_MARKER = "TC06_SYNTHETIC_UNKNOWN_INTERRUPT_MARKER";
  private static final JsonMapper JSON = JsonMapper.builder().build();

  @TempDir Path project;

  @Test
  void actualPitFailureIsAttributedToOriginalCoverageAndClearedBySuccessfulRecovery()
      throws Exception {
    writeProject();
    writeAcceptance();

    var failed = runner("-Ptc06Fail=true", "toppleCatSeal").build();
    assertEquals(TaskOutcome.SUCCESS, failed.task(":toppleCatSeal").getOutcome());
    var failedVerify = runner("-Ptc06Fail=true", "toppleCatVerify").buildAndFail();
    assertEquals(TaskOutcome.FAILED, failedVerify.task(":toppleCatManagedPit").getOutcome());

    String failedRunId = evidenceRunId();
    Path runDirectory = project.resolve("build/topplecat/runs").resolve(failedRunId);
    ManagedPitObservation failure = ManagedPitObservation.read(runDirectory, failedRunId);
    Path diagnosticPath = ManagedPitObservation.pathForReportDirectory(runDirectory.resolve("pit"));
    String diagnostic =
        Files.exists(diagnosticPath) ? Files.readString(diagnosticPath) : "(missing)";
    assertEquals(
        ManagedPitObservation.State.ORIGINAL_PROGRAM_COVERAGE_FAILED,
        failure.state(),
        diagnostic + "\nPIT output:\n" + failedVerify.getOutput());
    assertEquals(1, failure.failedTestCount());
    assertFalse(diagnostic.contains(SECRET_MARKER));
    assertFalse(diagnostic.contains("CouponAcceptanceTest"));
    assertFalse(diagnostic.contains(project.toString()));
    assertFailedCoverageReport(failedRunId);
    assertSafeFeedback();

    var recovered = runner("-Ptc06Fail=false", "toppleCatVerify").build();
    assertEquals(TaskOutcome.SUCCESS, recovered.task(":toppleCatManagedPit").getOutcome());
    String recoveredRunId = evidenceRunId();
    assertFalse(failedRunId.equals(recoveredRunId));
    Path recoveredRunDirectory = project.resolve("build/topplecat/runs").resolve(recoveredRunId);
    assertEquals(
        ManagedPitObservation.State.UNKNOWN,
        ManagedPitObservation.read(recoveredRunDirectory, recoveredRunId).state());
    assertFalse(
        Files.exists(
            ManagedPitObservation.pathForReportDirectory(recoveredRunDirectory.resolve("pit"))));
    JsonNode recoveredReport = verificationReport();
    assertEquals(recoveredRunId, recoveredReport.path("run").path("runId").asText());
    assertTrue(recoveredReport.path("mutationObservation").isNull());
    assertSafeFeedback();
  }

  @Test
  void readerRejectsStaleMalformedOversizeAndSymbolicLinkObservations() throws Exception {
    Path runDirectory = project.resolve("current");
    Path pitDirectory = Files.createDirectories(runDirectory.resolve("pit"));
    Path observationPath = ManagedPitObservation.pathForReportDirectory(pitDirectory);
    String runId = UUID.randomUUID().toString();
    ManagedPitObservation.writeOriginalCoverageFailure(observationPath, runId, 2);

    assertEquals(
        ManagedPitObservation.State.ORIGINAL_PROGRAM_COVERAGE_FAILED,
        ManagedPitObservation.read(runDirectory, runId).state());
    assertEquals(
        ManagedPitObservation.State.UNKNOWN,
        ManagedPitObservation.read(runDirectory, UUID.randomUUID().toString()).state());
    assertEquals(
        ManagedPitObservation.State.UNKNOWN,
        ManagedPitObservation.read(runDirectory, null).state());

    Files.writeString(
        observationPath,
        "topplecat-managed-pit-observation-v1\nrunId="
            + runId
            + "\nstage=ORIGINAL_PROGRAM_COVERAGE_FAILED\nfailedTestCount=2\nextra=value\n");
    assertEquals(
        ManagedPitObservation.State.UNKNOWN,
        ManagedPitObservation.read(runDirectory, runId).state());
    Files.writeString(observationPath, "x".repeat(512));
    assertEquals(
        ManagedPitObservation.State.UNKNOWN,
        ManagedPitObservation.read(runDirectory, runId).state());

    Path target = pitDirectory.resolve("target.txt");
    Files.writeString(target, "not an observation");
    Files.delete(observationPath);
    Files.createSymbolicLink(observationPath, target.getFileName());
    assertEquals(
        ManagedPitObservation.State.UNKNOWN,
        ManagedPitObservation.read(runDirectory, runId).state());
  }

  @Test
  void preparationFailureUsesOnlyItsClosedReasonAndCurrentRunId() throws Exception {
    Path runDirectory = project.resolve("preparation");
    Path observationPath =
        ManagedPitObservation.pathForReportDirectory(
            Files.createDirectories(runDirectory.resolve("pit")));
    String runId = UUID.randomUUID().toString();
    ManagedPitObservation.writePreparationFailure(observationPath, runId);

    ManagedPitObservation observation = ManagedPitObservation.read(runDirectory, runId);
    assertEquals(ManagedPitObservation.State.PREPARATION_FAILED, observation.state());
    assertEquals(
        ManagedPitObservation.PreparationFailureReason.AMBIGUOUS_SELECTED_ACCEPTANCE_METHODS,
        observation.reason());
    assertNull(observation.failedTestCount());
  }

  @Test
  void mixedSelectedAcceptanceMethodsRecordPreparationFailureBeforePitLaunch() throws Exception {
    writeProject();
    Path service = project.resolve("src/main/java/example/CouponService.java");
    Files.createDirectories(service.getParent());
    Files.writeString(
        service,
        "package example; public final class CouponService { public int total() { return 1; } }\n");
    writeAmbiguousAcceptance();
    runner("toppleCatSeal").build();

    var result = runner("toppleCatVerify", "--ac", "AC-A").buildAndFail();

    assertNotNull(result.task(":toppleCatManagedPit"), result.getOutput());
    assertEquals(TaskOutcome.FAILED, result.task(":toppleCatManagedPit").getOutcome());
    String runId = evidenceRunId();
    Path runDirectory = project.resolve("build/topplecat/runs").resolve(runId);
    ManagedPitObservation observation = ManagedPitObservation.read(runDirectory, runId);
    assertEquals(ManagedPitObservation.State.PREPARATION_FAILED, observation.state());
    assertEquals(
        ManagedPitObservation.PreparationFailureReason.AMBIGUOUS_SELECTED_ACCEPTANCE_METHODS,
        observation.reason());
    assertNull(observation.failedTestCount());
    assertFalse(result.getOutput().contains("PIT >>"));
    JsonNode report = verificationReport();
    assertEquals(runId, report.path("run").path("runId").asText());
    assertEquals("INCOMPLETE", gate(report, "MUTATION").path("verdict").asText());
    assertEquals(
        "PREPARATION_AMBIGUOUS_SELECTED_METHODS",
        report.path("mutationObservation").path("kind").asText());
    assertTrue(report.path("mutationObservation").path("failedTestCount").isNull());
    assertEquals(
        "MUTATION_PREPARATION_AMBIGUOUS", mutationSafeguard(report).path("reason").asText());
    assertSafeFeedback();
  }

  @Test
  void completedPitRunWithNoMutationsKeepsTheExistingEmptyMatrixOutcome() throws Exception {
    writeProject();
    Path service = project.resolve("src/main/java/example/CouponService.java");
    Files.createDirectories(service.getParent());
    Files.writeString(service, "package example; public final class CouponService {}\n");
    writeConstantAcceptance();

    runner("toppleCatSeal").build();
    var result = runner("toppleCatVerify").buildAndFail();

    assertEquals(TaskOutcome.SUCCESS, result.task(":toppleCatManagedPit").getOutcome());
    String runId = evidenceRunId();
    Path runDirectory = project.resolve("build/topplecat/runs").resolve(runId);
    String matrix = Files.readString(runDirectory.resolve("pit/mutations.xml"));
    assertEquals("<mutations></mutations>\n", matrix);
    assertEquals(
        0,
        MutationGateResults.read(
                Files.readString(project.resolve("build/topplecat/mutation-results.json")))
            .producerMutationCount());
    var mutationGate =
        ToppleEvidenceJson.read(Files.readString(project.resolve("build/topplecat/evidence.json")))
            .gates()
            .stream()
            .filter(gate -> gate.name().equals("MUTATION"))
            .findFirst()
            .orElseThrow();
    assertEquals(EvidenceVerdict.INCOMPLETE, mutationGate.verdict());
    assertEquals(
        ManagedPitObservation.State.UNKNOWN,
        ManagedPitObservation.read(runDirectory, runId).state());
    JsonNode report = verificationReport();
    assertEquals(runId, report.path("run").path("runId").asText());
    assertEquals("PASS", gate(report, "JUNIT").path("verdict").asText());
    assertEquals("INCOMPLETE", gate(report, "MUTATION").path("verdict").asText());
    assertEquals(
        "COMPLETED_WITHOUT_MUTANTS", report.path("mutationObservation").path("kind").asText());
    assertEquals("MUTATION_NO_MUTANTS", mutationSafeguard(report).path("reason").asText());
    assertSafeFeedback();
  }

  @Test
  void standaloneManagedPitRunsWithoutWritingAnUnscopedObservation() throws Exception {
    writeProject();
    writeAcceptance();
    runner("toppleCatSeal").build();

    var result = runner("toppleCatManagedPit").build();

    assertEquals(TaskOutcome.SUCCESS, result.task(":toppleCatManagedPit").getOutcome());
    assertFalse(
        Files.exists(
            ManagedPitObservation.pathForReportDirectory(
                project.resolve("build/topplecat/runs/current/pit"))));
  }

  @Test
  void unknownProducerInterruptionKeepsNoCauseAndDoesNotPersistNoisyOutput() throws Exception {
    writeProject();
    writeAcceptance();
    Files.writeString(
        project.resolve("build.gradle"),
        """

        tasks.configureEach { task ->
            if (task.name == 'toppleCatManagedPit') {
                task.doFirst {
                    println('%s')
                    throw new GradleException('%s')
                }
            }
        }
        """
            .formatted(INTERRUPT_MARKER, INTERRUPT_MARKER),
        java.nio.file.StandardOpenOption.APPEND);
    runner("toppleCatSeal").build();

    var result = runner("toppleCatVerify").buildAndFail();

    assertEquals(TaskOutcome.FAILED, result.task(":toppleCatManagedPit").getOutcome());
    assertTrue(result.getOutput().contains(INTERRUPT_MARKER));
    String runId = evidenceRunId();
    Path runDirectory = project.resolve("build/topplecat/runs").resolve(runId);
    assertEquals(
        ManagedPitObservation.State.UNKNOWN,
        ManagedPitObservation.read(runDirectory, runId).state());
    JsonNode report = verificationReport();
    assertEquals(runId, report.path("run").path("runId").asText());
    assertEquals("PASS", gate(report, "JUNIT").path("verdict").asText());
    assertEquals("INCOMPLETE", gate(report, "MUTATION").path("verdict").asText());
    assertEquals("UNKNOWN", report.path("mutationObservation").path("kind").asText());
    assertTrue(report.path("mutationObservation").path("failedTestCount").isNull());
    assertEquals(
        "NOT_REPORTED", report.path("acceptanceConditions").get(0).path("status").asText());
    assertEquals(
        "PASS",
        report.path("acceptanceConditions").get(0).path("cases").get(0).path("status").asText());
    assertEquals(
        "MUTATION_EVIDENCE_UNAVAILABLE", mutationSafeguard(report).path("reason").asText());
    assertFalse(
        Files.exists(ManagedPitObservation.pathForReportDirectory(runDirectory.resolve("pit"))));
    assertFalse(report.toString().contains(INTERRUPT_MARKER));
    assertSafeFeedback();
  }

  @Test
  void lookalikeFailureCannotImpersonatePitsTypedOriginalCoverageFailure() {
    RuntimeException lookalike =
        new RuntimeException(
            "1 tests did not pass without mutation when calculating line coverage. Mutation testing"
                + " requires a green suite.\n"
                + "See https://pitest.org for more details.");
    lookalike.setStackTrace(
        new StackTraceElement[] {
          new StackTraceElement(
              "org.pitest.coverage.execute.DefaultCoverageGenerator",
              "verifyBuildSuitableForMutationTesting",
              "DefaultCoverageGenerator.java",
              121)
        });

    assertNull(ManagedPitLauncher.originalCoverageFailure(lookalike));
    String exactMessage =
        "2 tests did not pass without mutation when calculating line coverage. "
            + "Mutation testing requires a green suite.\nSee https://pitest.org for more details.";
    assertEquals(2, ManagedPitLauncher.parseFailingTestsMessage(exactMessage));
    assertNull(ManagedPitLauncher.parseFailingTestsMessage(exactMessage + " extra"));
    assertNull(
        ManagedPitLauncher.parseFailingTestsMessage(
            exactMessage.replace("coverage. ", "coverage. synthetic ")));
  }

  private void writeProject() throws Exception {
    TestKitProject.initialize(project, "managed-pit-observation");
    Path junit = codeSource(ToppleAcceptanceTest.class);
    Path core = codeSource(io.github.samzhu.topplecat.core.ToppleCaseReader.class);
    Path byteBuddy = codeSource(ByteBuddy.class);
    Files.writeString(
        project.resolve("build.gradle"),
        """
        plugins {
            id 'java'
            id 'io.github.samzhu.topplecat'
        }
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
            propertyBasedTesting { enabled.set(false) }
        }
        tasks.configureEach { task ->
            if (task.name == 'toppleCatPrepareRun') {
                task.doLast { file('build/tc06-pit-failure').text = 'false' }
            }
            if (task.name == 'toppleCatManagedPit') {
                task.doFirst {
                    file('build/tc06-pit-failure').text = providers.gradleProperty('tc06Fail').orElse('false').get()
                }
            }
        }
        """
            .formatted(junit, core, byteBuddy));
  }

  private void writeAcceptance() throws Exception {
    Path service = project.resolve("src/main/java/example/CouponService.java");
    Files.createDirectories(service.getParent());
    Files.writeString(
        service,
        "package example; public final class CouponService { public static int total(int n) {"
            + " return n - 10; } }\n");
    Path acceptance = project.resolve("src/test/java/example/CouponAcceptanceTest.java");
    Files.createDirectories(acceptance.getParent());
    Files.writeString(
        acceptance,
        """
        package example;
        import io.github.samzhu.topplecat.junit.ToppleAcceptanceTest;
        import io.github.samzhu.topplecat.junit.ToppleCase;
        import io.github.samzhu.topplecat.junit.ToppleScenario;
        import io.github.samzhu.topplecat.junit.ToppleStage;
        class CouponAcceptanceTest {
            @ToppleAcceptanceTest("AC-COUPON")
            void appliesCoupon(ToppleCase testCase, ToppleScenario scenario, CouponStage coupon) {
                scenario.then(coupon).matches(testCase);
            }
            static class CouponStage extends ToppleStage {
                void matches(ToppleCase testCase) {
                    String marker;
                    try { marker = java.nio.file.Files.readString(java.nio.file.Path.of("build/tc06-pit-failure")); }
                    catch (java.io.IOException ignored) { marker = "false"; }
                    if ("true".equals(marker)) { throw new IllegalStateException("%s"); }
                    testCase.verify("discount", CouponService.total(110));
                }
            }
        }
        """
            .formatted(SECRET_MARKER));
    Path cases = project.resolve("src/test/resources/topplecat/cases/coupon.json");
    Files.createDirectories(cases.getParent());
    Files.writeString(
        cases,
        "[{\"caseId\":\"coupon-public\",\"acId\":\"AC-COUPON\",\"inputs\":{},\"expected\":{\"discount\":100}}]");
    Path ordinary = project.resolve("src/test/java/example/OrdinaryTest.java");
    Files.writeString(
        ordinary,
        "package example; class OrdinaryTest { @org.junit.jupiter.api.Test void unrelated() {}"
            + " }\n");
  }

  private void writeConstantAcceptance() throws Exception {
    Path acceptance = project.resolve("src/test/java/example/CouponAcceptanceTest.java");
    Files.createDirectories(acceptance.getParent());
    Files.writeString(
        acceptance,
        """
        package example;
        import io.github.samzhu.topplecat.junit.ToppleAcceptanceTest;
        import io.github.samzhu.topplecat.junit.ToppleCase;
        import io.github.samzhu.topplecat.junit.ToppleScenario;
        import io.github.samzhu.topplecat.junit.ToppleStage;
        class CouponAcceptanceTest {
            @ToppleAcceptanceTest("AC-COUPON")
            void appliesCoupon(ToppleCase testCase, ToppleScenario scenario, CouponStage coupon) {
                scenario.then(coupon).matches(testCase);
            }
            static class CouponStage extends ToppleStage {
                void matches(ToppleCase testCase) {
                    testCase.verify("discount", 100);
                }
            }
        }
        """);
    Path cases = project.resolve("src/test/resources/topplecat/cases/coupon.json");
    Files.createDirectories(cases.getParent());
    Files.writeString(
        cases,
        "[{\"caseId\":\"coupon-public\",\"acId\":\"AC-COUPON\",\"inputs\":{},\"expected\":{\"discount\":100}}]");
  }

  private void writeAmbiguousAcceptance() throws Exception {
    Path source = project.resolve("src/test/java/example/CouponAcceptanceTest.java");
    Files.createDirectories(source.getParent());
    Files.writeString(
        source,
        """
        package example;
        import io.github.samzhu.topplecat.junit.ToppleAcceptanceTest;
        import io.github.samzhu.topplecat.junit.ToppleCase;
        import io.github.samzhu.topplecat.junit.ToppleScenario;
        import io.github.samzhu.topplecat.junit.ToppleStage;
        class CouponAcceptanceTest {
            @ToppleAcceptanceTest("AC-A")
            void checksA(ToppleCase testCase, ToppleScenario scenario, CouponStage coupon) {
                scenario.then(coupon).matches(testCase);
            }
            @ToppleAcceptanceTest("AC-B")
            void checksB(ToppleCase testCase, ToppleScenario scenario, CouponStage coupon) {
                scenario.then(coupon).matches(testCase);
            }
            static class CouponStage extends ToppleStage {
                void matches(ToppleCase testCase) { testCase.verify("discount", 100); }
            }
        }
        """);
    Path cases = project.resolve("src/test/resources/topplecat/cases/coupon.json");
    Files.createDirectories(cases.getParent());
    Files.writeString(
        cases,
        "[{\"caseId\":\"a\",\"acId\":\"AC-A\",\"inputs\":{},\"expected\":{\"discount\":100}},"
            + "{\"caseId\":\"b\",\"acId\":\"AC-B\",\"inputs\":{},\"expected\":{\"discount\":100}}]");
  }

  private GradleRunner runner(String... arguments) {
    return GradleRunner.create()
        .withProjectDir(project.toFile())
        .withPluginClasspath()
        .withArguments(arguments);
  }

  private String evidenceRunId() throws Exception {
    return ToppleEvidenceJson.read(
            Files.readString(project.resolve("build/topplecat/evidence.json")))
        .runId();
  }

  private void assertFailedCoverageReport(String runId) throws Exception {
    JsonNode report = verificationReport();
    assertEquals(runId, report.path("run").path("runId").asText());
    assertEquals("PASS", gate(report, "JUNIT").path("verdict").asText());
    assertEquals("INCOMPLETE", gate(report, "MUTATION").path("verdict").asText());
    assertEquals(
        "ORIGINAL_PROGRAM_COVERAGE_FAILED",
        report.path("mutationObservation").path("kind").asText());
    assertEquals(1, report.path("mutationObservation").path("failedTestCount").asInt());
    JsonNode condition = report.path("acceptanceConditions").get(0);
    assertEquals("NOT_REPORTED", condition.path("status").asText());
    assertEquals("PASS", condition.path("cases").get(0).path("status").asText());
    assertEquals(
        "MUTATION_ORIGINAL_PROGRAM_FAILED", mutationSafeguard(report).path("reason").asText());
  }

  private JsonNode verificationReport() throws Exception {
    JsonNode report =
        JSON.readTree(
            Files.readString(project.resolve("build/topplecat/reports/verification/data.json")));
    assertEquals("topplecat.verification-view.v13", report.path("schemaVersion").asText());
    return report;
  }

  private JsonNode gate(JsonNode report, String name) {
    return report
        .path("gates")
        .valueStream()
        .filter(gate -> gate.path("name").asText().equals(name))
        .findFirst()
        .orElseThrow();
  }

  private JsonNode mutationSafeguard(JsonNode report) {
    return report
        .path("acceptanceConditions")
        .get(0)
        .path("safeguards")
        .valueStream()
        .filter(safeguard -> safeguard.path("name").asText().equals("MUTATION_TESTING"))
        .findFirst()
        .orElseThrow();
  }

  private void assertSafeFeedback() throws Exception {
    JsonNode feedback =
        JSON.readTree(Files.readString(project.resolve("build/topplecat/agent-feedback.json")));
    assertNoProducerDetails(feedback);
    assertNoProducerDetails(
        JSON.readTree(Files.readString(project.resolve("build/topplecat/evidence.json"))));
  }

  private void assertNoProducerDetails(JsonNode artifact) {
    assertNull(artifact.findValue("mutationObservation"));
    assertNull(artifact.findValue("failedTestCount"));
    String json = artifact.toString();
    assertFalse(json.contains(SECRET_MARKER));
    assertFalse(json.contains(INTERRUPT_MARKER));
    assertFalse(json.contains("ORIGINAL_PROGRAM_COVERAGE_FAILED"));
    assertFalse(json.contains("PREPARATION_AMBIGUOUS_SELECTED_METHODS"));
  }

  private static Path codeSource(Class<?> type) throws Exception {
    return Path.of(type.getProtectionDomain().getCodeSource().getLocation().toURI());
  }
}
