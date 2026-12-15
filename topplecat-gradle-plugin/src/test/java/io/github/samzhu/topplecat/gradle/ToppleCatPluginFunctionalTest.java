package io.github.samzhu.topplecat.gradle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.samzhu.topplecat.core.ContractIntegrityResultJson;
import io.github.samzhu.topplecat.core.EvidenceVerdict;
import io.github.samzhu.topplecat.core.PropertyResults;
import io.github.samzhu.topplecat.core.PropertyResultsJson;
import io.github.samzhu.topplecat.core.ToppleEvidence;
import io.github.samzhu.topplecat.core.ToppleEvidenceJson;
import io.github.samzhu.topplecat.pitest.ToppleCatManagedMutationProfile;
import io.github.samzhu.topplecat.report.ReportJson;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import net.bytebuddy.ByteBuddy;
import org.gradle.testkit.runner.GradleRunner;
import org.gradle.testkit.runner.TaskOutcome;
import org.htmlunit.BrowserVersion;
import org.htmlunit.WebClient;
import org.htmlunit.html.HtmlPage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ToppleCatPluginFunctionalTest {
  @TempDir Path project;

  @Test
  void ordinaryTestRunsPublicAcceptanceButCreatesNoFormalEvidenceOrPropertyRun() throws Exception {
    writeProject("");
    writeAcceptance("100", true);
    writePublicCase("coupon-public", "AC-COUPON", 100);

    var result = runner("test").build();

    assertEquals(TaskOutcome.SUCCESS, result.task(":test").getOutcome());
    assertFalse(Files.exists(project.resolve("build/topplecat/evidence.json")));
    assertFalse(Files.exists(project.resolve("build/topplecat/runs")));
  }

  @Test
  void explicitSnapshotWorksWithoutModeAndGeneratesEveryTableByDefault() throws Exception {
    writeProject(
        """
        toppleCat {
            schema {
                namespaces.set(['public'])
                shareableTables.set(['public.account'])
                packageName.set('example.schema')
                snapshotFile.set(layout.projectDirectory.file('schema.snapshot.json'))
            }
        }
        """);
    writeMinimalSchemaSnapshot(project.resolve("schema.snapshot.json"), "account");

    var result = runner("toppleCatSchema").build();

    assertEquals(TaskOutcome.SUCCESS, result.task(":toppleCatSchema").getOutcome());
    assertTrue(Files.exists(project.resolve("src/test/java/example/schema/AccountTable.java")));
    assertNull(result.task(":test"));
    assertNull(result.task(":compileTestJava"));
  }

  @Test
  void noChangelogIsSuccessfulUnmanagedNoopWithoutResolvingTestDependencies() throws Exception {
    writeProject(
        """
        dependencies { testImplementation 'missing.example:never-resolve:1.0' }
        """);
    Path handwritten = project.resolve("src/test/java/example/schema/Handwritten.java");
    Files.createDirectories(handwritten.getParent());
    Files.writeString(handwritten, "package example.schema; final class Handwritten {}\n");

    var result = runner("toppleCatSchema").build();

    assertEquals(TaskOutcome.SUCCESS, result.task(":toppleCatSchema").getOutcome());
    assertTrue(
        Files.readString(project.resolve("build/topplecat/schema/report.md"))
            .contains("unmanaged"));
    assertEquals(
        "package example.schema; final class Handwritten {}\n", Files.readString(handwritten));
    assertNull(result.task(":test"));
    assertNull(result.task(":compileTestJava"));
  }

  @Test
  void automaticLiquibaseRootWithUnsupportedDriverFailsBeforeRuntimeResolution() throws Exception {
    writeProject(
        """
        dependencies { runtimeOnly 'com.h2database:h2:2.3.232' }
        """);
    Path root = project.resolve("src/main/resources/db/changelog/db.changelog-master.yaml");
    Files.createDirectories(root.getParent());
    Files.writeString(root, "databaseChangeLog: []\n");

    var result = runner("toppleCatSchema").buildAndFail();

    assertTrue(
        result.getOutput().contains("unsupported or ambiguous declared database driver"),
        result.getOutput());
    assertNull(result.task(":compileTestJava"));
    assertNull(result.task(":test"));
  }

  @Test
  void multipleMainResourceLiquibaseRootsFailWithClearDiagnostic() throws Exception {
    writeProject("");
    Path resources = project.resolve("src/main/resources/db/changelog");
    Files.createDirectories(resources);
    Files.writeString(resources.resolve("db.changelog-master.yaml"), "databaseChangeLog: []\n");
    Files.writeString(resources.resolve("master.xml"), "<databaseChangeLog/>\n");

    var result = runner("toppleCatSchema").buildAndFail();

    assertTrue(
        result.getOutput().contains("Multiple main-resource Liquibase changelogs"),
        result.getOutput());
    assertNull(result.task(":compileTestJava"));
    assertNull(result.task(":test"));
  }

  @Test
  void uniqueLiquibaseRootWithoutPostgresEvidenceFailsWithoutGuessingAnEngine() throws Exception {
    writeProject("");
    Path root = project.resolve("src/main/resources/db/changelog/master.yaml");
    Files.createDirectories(root.getParent());
    Files.writeString(root, "databaseChangeLog: []\n");

    var result = runner("toppleCatSchema").buildAndFail();

    assertTrue(
        result.getOutput().contains("no PostgreSQL JDBC driver is declared"), result.getOutput());
    assertNull(result.task(":compileTestJava"));
  }

  @Test
  void testOnlyPostgresDriverIsNotEngineEvidence() throws Exception {
    writeProject(
        """
        dependencies { testRuntimeOnly 'org.postgresql:postgresql' }
        """);
    Path root = project.resolve("src/main/resources/db/changelog/master.yaml");
    Files.createDirectories(root.getParent());
    Files.writeString(root, "databaseChangeLog: []\n");

    var result = runner("toppleCatSchema").buildAndFail();

    assertTrue(
        result.getOutput().contains("no PostgreSQL JDBC driver is declared"), result.getOutput());
    assertNull(result.task(":compileTestJava"));
    assertNull(result.task(":test"));
  }

  @Test
  void missingExplicitSnapshotFailsWithoutGradleInputValidationError() throws Exception {
    writeProject(
        """
        toppleCat { schema {
            namespaces.set(['public'])
            shareableTables.set(['public.account'])
            snapshotFile.set(layout.projectDirectory.file('missing.json'))
        } }
        """);

    var result = runner("toppleCatSchema").buildAndFail();

    assertTrue(
        result.getOutput().contains("Configured Liquibase snapshot file does not exist"),
        result.getOutput());
  }

  @Test
  void ordinaryTestLoadsCompilerOwnedDescriptorsForNewScenarioAuthoring() throws Exception {
    writeProject("");
    writeScenarioAcceptance();
    writePublicCase("coupon-public", "AC-COUPON", 100);

    var result = runner("test").build();

    assertEquals(TaskOutcome.SUCCESS, result.task(":toppleCatCompileContracts").getOutcome());
    assertEquals(TaskOutcome.SUCCESS, result.task(":test").getOutcome());
    assertTrue(
        Files.isRegularFile(
            project.resolve("build/topplecat/compiler/META-INF/topplecat/contracts/index")));
    assertFalse(Files.exists(project.resolve("build/topplecat/evidence.json")));
    assertFalse(Files.exists(project.resolve("build/topplecat/runs")));
  }

  @Test
  void testKitFixturesDisableGradleDaemonForPitSubprocessIsolation() throws Exception {
    writeProject(
        """
        tasks.register('assertTestKitUsesNoDaemon') {
            doLast {
                if (!file('gradle.properties').readLines().contains('org.gradle.daemon=false')) {
                    throw new GradleException('TestKit fixture must disable the Gradle daemon')
                }
            }
        }
        """);

    var result = runner("assertTestKitUsesNoDaemon").build();

    assertEquals(TaskOutcome.SUCCESS, result.task(":assertTestKitUsesNoDaemon").getOutcome());
  }

  @Test
  void formalVerificationSealsAndExecutesNewScenarioAuthoring() throws Exception {
    writeProjectWithConsumerPit(
        """
        toppleCat {
            hiddenTests { enabled.set(false) }
            mutationTesting { enabled.set(false) }
        }
        """);
    writeScenarioAcceptance();
    writePublicCase("coupon-public", "AC-COUPON", 100);

    runner("toppleCatSeal").build();
    runner("toppleCatVerify").build();

    assertEquals(EvidenceVerdict.PASS, gate("JUNIT"));
    assertEquals(EvidenceVerdict.PASS, gate("EXPECTED_CONSUMPTION"));
    assertEquals(EvidenceVerdict.PASS, evidence().verdict());
  }

  @Test
  void reviewerLanguageIsInvocationScopedForReviewAndVerify() throws Exception {
    writeProject(
        """
        toppleCat {
            hiddenTests { enabled.set(false) }
            mutationTesting { enabled.set(false) }
        }
        """);
    writeTraditionalChineseScenarioAcceptance();
    writePublicCase("coupon-public", "AC-COUPON", 100);

    var unsupported = runner("toppleCatVerify", "--language", "ja").buildAndFail();
    assertTrue(unsupported.getOutput().contains("Supported values: en, zh-TW"));
    assertFalse(Files.exists(project.resolve("build/topplecat/runs/current")));

    runner("toppleCatReview", "--language", "zh-TW").build();
    assertReportLanguage("review", "zh-TW");
    String reviewData = onlyReviewData();
    assertFalse(reviewData.contains("zh-TW"));
    assertTrue(reviewData.contains("套用 SAVE100 折抵訂單小計"));
    assertTrue(reviewData.contains("準備可結帳的購物車"));

    runner("toppleCatReview").build();
    assertReportLanguage("review", "en");

    runner("toppleCatSeal").build();
    runner("toppleCatRestore").build();
    runner("toppleCatReseal").build();

    runner("toppleCatVerify", "--language", "zh-TW").build();
    assertReportLanguage("verification", "zh-TW");
    String verificationData =
        Files.readString(project.resolve("build/topplecat/reports/verification/data.json"));
    assertFalse(verificationData.contains("zh-TW"));
    assertTrue(verificationData.contains("套用 SAVE100 折抵訂單小計"));
    assertTrue(verificationData.contains("準備可結帳的購物車"));
    assertFalse(
        Files.readString(project.resolve("build/topplecat/evidence.json")).contains("zh-TW"));
    assertFalse(
        Files.readString(project.resolve("build/topplecat/agent-feedback.json")).contains("zh-TW"));
  }

  @Test
  void javaReviewCreatesOfflineClassPagesAndReselectsWithoutStaleOutput() throws Exception {
    writeProject("");
    writeTwoAcceptanceConditionsWithPropertyOnlyOnB();
    writePublicCasesForAAndB();
    Files.move(
        project.resolve("src/test/resources/topplecat/cases/coupon.json"),
        project.resolve("src/test/resources/topplecat/cases/scoped.json"));
    writeScenarioAcceptance();
    writePublicCase("coupon-public", "AC-COUPON", 100);
    writeHiddenCasesForAAndB();
    Path source = project.resolve("src/test/java/example/ScopedAcceptanceTest.java");
    Files.writeString(
        source,
        Files.readString(source)
            .replace(
                "class ScopedAcceptanceTest {",
                """
                /** <p>Shared feature background.</p> */
                @org.junit.jupiter.api.DisplayName("Checkout examples")
                class ScopedAcceptanceTest {
                """)
            .replace(
                "@ToppleAcceptanceTest(\"AC-B\")",
                "/** Illustrative response for a rejected cart. */\n"
                    + "    @ToppleAcceptanceTest(\"AC-B\")"));
    Path root = project.resolve("build/topplecat/reports/review");
    var full = runner("toppleCatReview").build();
    assertNull(full.task(":test"));
    assertEquals(2, reviewPages().size());

    try (WebClient client = new WebClient(BrowserVersion.CHROME)) {
      client.getOptions().setThrowExceptionOnScriptError(true);
      HtmlPage index = client.getPage(root.resolve("index.html").toUri().toURL());
      assertEquals(2, index.querySelectorAll(".review-class-list a").getLength());
      HtmlPage page = index.getAnchorByText("Checkout examples").click();
      String text = page.asNormalizedText();
      assertTrue(text.contains("Shared feature background."), text);
      assertTrue(text.contains("Illustrative response for a rejected cart."), text);
      assertTrue(text.contains("reviewer-a"), text);
      assertTrue(text.contains("onlyBHasAProperty"), text);
      assertEquals(1, page.querySelectorAll("#review-AC-A").getLength());
      assertEquals(1, page.querySelectorAll("#review-AC-B").getLength());
      assertFalse(text.contains("AC-COUPON"), text);
    }

    runner("toppleCatReview", "--test-class", "example.ScopedAcceptanceTest").build();
    assertEquals(1, reviewPages().size());
    assertTrue(onlyReviewData().contains("example.ScopedAcceptanceTest"));
    var invalid = runner("toppleCatReview", "--test-class", "example.UnknownTest").buildAndFail();
    assertTrue(
        invalid.getOutput().contains("No ToppleCat Acceptance Methods"), invalid.getOutput());
    assertFalse(Files.exists(root.resolve("index.html")));
  }

  @Test
  void sharedTableReviewNavigatesOfflineAndSealCoversReferencedSource() throws Exception {
    writeProject("");
    Files.createDirectories(project.resolve("src/test/java/example/schema"));
    Files.writeString(
        project.resolve("src/test/java/example/schema/UserAccountTable.java"),
        """
        package example.schema;
        import io.github.samzhu.topplecat.junit.*;
        @SpecTable(name = "public.user_account", title = "User account", columns = {
          @SpecColumn(name = "email", type = "VARCHAR(120)", nullable = true, description = "Contact address")
        })
        public final class UserAccountTable {}
        """);
    Files.writeString(
        project.resolve("src/test/java/example/SignInAcceptanceTest.java"),
        sharedTableAcceptance("SignInAcceptanceTest", "AC-SIGN-IN"));
    Files.writeString(
        project.resolve("src/test/java/example/AccountSettingsAcceptanceTest.java"),
        sharedTableAcceptance("AccountSettingsAcceptanceTest", "AC-ACCOUNT-SETTINGS"));
    writePublicCase("sign-in", "AC-SIGN-IN", 100);
    writePublicCase("account-settings", "AC-ACCOUNT-SETTINGS", 100);

    runner("toppleCatReview").build();
    Path bundle = project.resolve("build/topplecat/reports/review");
    try (WebClient client = new WebClient(BrowserVersion.CHROME)) {
      client.getOptions().setThrowExceptionOnScriptError(true);
      HtmlPage index = client.getPage(bundle.resolve("index.html").toUri().toURL());
      HtmlPage firstSpec =
          ((org.htmlunit.html.HtmlElement) index.querySelector(".review-class-list a")).click();
      client.waitForBackgroundJavaScript(100);
      assertEquals(1, firstSpec.querySelectorAll(".review-schema-table h3").getLength());
      assertEquals(
          "User account", firstSpec.querySelector(".review-schema-table h3").getTextContent());
      assertEquals(
          1,
          firstSpec
              .querySelectorAll("nav[aria-label='Specs that reference this table'] a")
              .getLength());
      assertEquals(
          1,
          firstSpec.querySelectorAll("nav[aria-label='Shared table definitions'] a").getLength());
      HtmlPage nextSpec =
          ((org.htmlunit.html.HtmlElement)
                  firstSpec.querySelector("nav[aria-label='Specs that reference this table'] a"))
              .click();
      client.waitForBackgroundJavaScript(100);
      assertTrue(nextSpec.asNormalizedText().contains("User account"));
    }

    runner("toppleCatReview", "--test-class", "example.SignInAcceptanceTest").build();
    String selected = Files.readString(bundle.resolve("index.html"));
    assertTrue(selected.contains("example.SignInAcceptanceTest"));
    assertFalse(selected.contains("example.AccountSettingsAcceptanceTest"));
    Path selectedPage =
        bundle.resolve(
            "classes/"
                + io.github.samzhu.topplecat.core.Hashing.sha256(
                    "example.SignInAcceptanceTest"
                        .getBytes(java.nio.charset.StandardCharsets.UTF_8))
                + "/data.json");
    assertTrue(Files.readString(selectedPage).contains("VARCHAR(120)"));
    assertFalse(Files.readString(selectedPage).contains("AccountSettingsAcceptanceTest"));

    String lateEdit =
        """
        tasks.register('editSharedTableAfterCheck') {
            doLast { file('src/test/java/example/schema/UserAccountTable.java').text = file('src/test/java/example/schema/UserAccountTable.java').text.replace('VARCHAR(120)', 'VARCHAR(121)') }
        }
        tasks.named('editSharedTableAfterCheck') { mustRunAfter('toppleCatCheck') }
        tasks.named('toppleCatReview') { dependsOn('editSharedTableAfterCheck') }
        """;
    Path buildFile = project.resolve("build.gradle");
    Files.writeString(buildFile, Files.readString(buildFile) + "\n" + lateEdit);
    var staleReview = runner("toppleCatReview").buildAndFail();
    assertTrue(
        staleReview.getOutput().contains("changed after Spec Review check"),
        staleReview.getOutput());
    Files.writeString(buildFile, Files.readString(buildFile).replace(lateEdit, ""));
    runner("toppleCatReview", "--test-class", "example.SignInAcceptanceTest").build();
    assertTrue(Files.readString(selectedPage).contains("VARCHAR(121)"));

    writeHiddenCase("reviewer-sign-in", "AC-SIGN-IN", 100);
    writeHiddenCustodyMarker();
    runner("toppleCatSeal").build();
    Files.writeString(
        project.resolve("src/test/java/example/schema/UserAccountTable.java"),
        Files.readString(project.resolve("src/test/java/example/schema/UserAccountTable.java"))
            .replace("VARCHAR(121)", "VARCHAR(254)"));
    runner("toppleCatContractIntegrity").build();
    String integrity =
        Files.readString(project.resolve("build/topplecat/runs/current/contract-integrity.json"));
    assertTrue(integrity.contains("UserAccountTable.java"), integrity);
    var verify = runner("toppleCatVerify").buildAndFail();
    assertTrue(verify.getOutput().contains("contract integrity"), verify.getOutput());
    String feedback = Files.readString(project.resolve("build/topplecat/agent-feedback.json"));
    assertFalse(feedback.contains("UserAccountTable"), feedback);
    assertFalse(feedback.contains("AccountSettingsAcceptanceTest"), feedback);
    assertFalse(feedback.contains("reviewer-sign-in"), feedback);
  }

  @Test
  void checkedJavaReviewDoesNotRereadSourceAfterCheck() throws Exception {
    writeProject("");
    writeScenarioAcceptance();
    writePublicCase("coupon-public", "AC-COUPON", 100);
    Path acceptance = project.resolve("src/test/java/example/CouponAcceptanceTest.java");
    Files.writeString(
        acceptance,
        Files.readString(acceptance)
            .replace(
                "class CouponAcceptanceTest",
                "/** Checked context. */ class CouponAcceptanceTest"));
    Files.writeString(
        project.resolve("build.gradle"),
        """
        tasks.register('editAfterCheck') {
            dependsOn('toppleCatCheck')
            doLast {
                def source = file('src/test/java/example/CouponAcceptanceTest.java')
                source.text = source.text.replace('Checked context.', 'Live context.')
            }
        }
        tasks.named('toppleCatReview') { dependsOn('editAfterCheck') }
        """,
        StandardOpenOption.APPEND);
    runner("toppleCatReview").build();
    assertTrue(onlyReviewData().contains("Checked context."));
    assertFalse(onlyReviewData().contains("Live context."));
  }

  @Test
  void legacyMarkdownSelectionFailsWithoutReadingFile() throws Exception {
    writeProject("");
    for (String task : List.of("toppleCatCheck", "toppleCatReview", "toppleCatVerify")) {
      var failed = runner(task, "--spec", "never-created.md").buildAndFail();
      assertTrue(
          failed.getOutput().contains("no longer accepts Markdown --spec"), failed.getOutput());
      assertNull(failed.task(":toppleCatVerificationTest"));
    }
  }

  private List<Path> reviewPages() throws Exception {
    try (var files = Files.walk(project.resolve("build/topplecat/reports/review/classes"))) {
      return files.filter(path -> path.getFileName().toString().equals("data.json")).toList();
    }
  }

  private String onlyReviewData() throws Exception {
    return Files.readString(reviewPages().getFirst());
  }

  @Test
  void verificationUsesOnlyFormalAcceptanceTasksAndPublishesTheThreeReportAudiences()
      throws Exception {
    writeProject(
        """
        toppleCat {
            mutationTesting { enabled.set(false) }
        }
        """);
    writeAcceptance("100", false);
    writePublicCase("coupon-public", "AC-COUPON", 100);
    writeHiddenCase("coupon-hidden", "AC-COUPON", 100);

    assertEquals(
        TaskOutcome.SUCCESS, runner("toppleCatSeal").build().task(":toppleCatSeal").getOutcome());
    Path stalePublic = project.resolve("build/topplecat/reports/public/stale.html");
    Files.createDirectories(stalePublic.getParent());
    Files.writeString(stalePublic, "retired public report");
    var verify = runner("toppleCatVerify").build();

    assertEquals(TaskOutcome.SUCCESS, verify.task(":toppleCatVerificationTest").getOutcome());
    assertEquals(TaskOutcome.SUCCESS, verify.task(":toppleCatHiddenTest").getOutcome());
    assertEquals(EvidenceVerdict.PASS, gate("JUNIT"));
    assertEquals(EvidenceVerdict.PASS, gate("REVIEWER_JUNIT"));
    assertEquals(EvidenceVerdict.NOT_APPLICABLE, gate("PROPERTY"));
    assertFalse(Files.exists(project.resolve("build/topplecat/reports/review/index.html")));
    assertTrue(
        Files.isRegularFile(project.resolve("build/topplecat/reports/verification/index.html")));
    assertFalse(Files.exists(project.resolve("build/topplecat/reports/public")));
    assertFalse(Files.exists(project.resolve("build/topplecat/reports/spec")));
    assertFalse(Files.exists(project.resolve("src/hiddenTest")));
  }

  @Test
  void rejectsTopplePropertyUnderHiddenReviewerSource() throws Exception {
    writeProject(
        """
        toppleCat {
            hiddenTests { enabled.set(false) }
            mutationTesting { enabled.set(false) }
        }
        """);
    writeAcceptance("100", false);
    writePublicCase("coupon-public", "AC-COUPON", 100);
    writeHiddenProperty("AC-COUPON");

    var failure = runner("toppleCatCheck").buildAndFail();

    assertTrue(failure.getOutput().contains("@ToppleProperty is supported only under src/test"));
  }

  @Test
  void propertyDoesNotSupplyHiddenTypedRowCoverage() throws Exception {
    writeProject("toppleCat { mutationTesting { enabled.set(false) } }");
    writeAcceptance("100", true);
    writePublicCase("coupon-public", "AC-COUPON", 100);
    writeHiddenCustodyMarker();

    runner("toppleCatSeal").build();
    runner("toppleCatVerify").buildAndFail();

    assertEquals(EvidenceVerdict.INCOMPLETE, gate("REVIEWER_JUNIT"));
    assertEquals(EvidenceVerdict.PASS, gate("PROPERTY"));
    assertEquals(EvidenceVerdict.INCOMPLETE, evidence().verdict());
  }

  @Test
  void wholeContractMarksOnlyTheAcWithoutAReviewerRowAsHiddenEvidenceIncomplete() throws Exception {
    writeProject(
        """
        toppleCat {
            propertyBasedTesting { enabled.set(false) }
            mutationTesting { enabled.set(false) }
        }
        """);
    writeTwoAcceptanceConditionsWithPropertyOnlyOnB();
    writePublicCasesForAAndB();
    writeHiddenCase("coupon-a-reviewer", "AC-A", 100);

    runner("toppleCatSeal").build();
    runner("toppleCatVerify").buildAndFail();

    assertEquals(EvidenceVerdict.PASS, gate("JUNIT"));
    assertEquals(EvidenceVerdict.INCOMPLETE, gate("REVIEWER_JUNIT"));
    assertEquals(EvidenceVerdict.DISABLED, gate("PROPERTY"));
    assertEquals(EvidenceVerdict.DISABLED, gate("MUTATION"));
    assertEquals(EvidenceVerdict.INCOMPLETE, evidence().verdict());

    var report =
        ReportJson.readVerification(
            Files.readString(project.resolve("build/topplecat/reports/verification/data.json")));
    var complete =
        report.acceptanceConditions().stream()
            .filter(ac -> ac.acId().equals("AC-A"))
            .findFirst()
            .orElseThrow();
    var missing =
        report.acceptanceConditions().stream()
            .filter(ac -> ac.acId().equals("AC-B"))
            .findFirst()
            .orElseThrow();
    assertEquals(
        EvidenceVerdict.PASS,
        complete.safeguards().stream()
            .filter(safeguard -> safeguard.name().equals("HIDDEN_TESTS"))
            .findFirst()
            .orElseThrow()
            .verdict());
    assertEquals(
        EvidenceVerdict.INCOMPLETE,
        missing.safeguards().stream()
            .filter(safeguard -> safeguard.name().equals("HIDDEN_TESTS"))
            .findFirst()
            .orElseThrow()
            .verdict());
  }

  @Test
  void publicPropertyRunsWithoutAHiddenCaseSource() throws Exception {
    writeProject(
        """
        toppleCat {
            hiddenTests { enabled.set(false) }
            mutationTesting { enabled.set(false) }
        }
        """);
    writeAcceptanceWithPropertyThatRejectsHiddenCaseSource();
    writePublicCase("coupon-public", "AC-COUPON", 100);
    writeHiddenCase("coupon-hidden", "AC-COUPON", 100);

    runner("toppleCatSeal").build();
    runner("toppleCatVerify").build();

    assertEquals(EvidenceVerdict.PASS, gate("PROPERTY"));
  }

  @Test
  void propertySidecarsKeepIdentityWhenFivePropertiesUseTheSameDisplayName() throws Exception {
    writeProject(
        """
        toppleCat {
            hiddenTests { enabled.set(false) }
            mutationTesting { enabled.set(false) }
        }
        """);
    writeAcceptanceWithDisplayNamedProperties(false);
    writePublicCase("coupon-public", "AC-COUPON", 100);

    runner("toppleCatSeal").build();
    runner("toppleCatVerify").build();

    assertEquals(EvidenceVerdict.PASS, gate("PROPERTY"));
    PropertyResults results =
        PropertyResultsJson.read(
            Files.readString(project.resolve("build/topplecat/property-results.json")));
    assertEquals(5, results.results().size());
    assertTrue(
        Files.readString(project.resolve("build/topplecat/reports/verification/data.json"))
            .contains("\"executedPublicProperties\" : 5"));
  }

  @Test
  void verificationReportProjectsTheAssessmentCompletedCountForIncompletePropertyEvidence()
      throws Exception {
    writeProject(
        """
        toppleCat {
            hiddenTests { enabled.set(false) }
            mutationTesting { enabled.set(false) }
        }
        tasks.named("toppleCatPropertyTest") {
            doLast {
                def events = layout.buildDirectory.file("topplecat/runs/current/public-property-events.jsonl").get().asFile
                events.text = events.readLines().get(0) + System.lineSeparator()
            }
        }
        """);
    writeAcceptance("100", true);
    writePublicCase("coupon-public", "AC-COUPON", 100);

    runner("toppleCatSeal").build();
    runner("toppleCatVerify").buildAndFail();

    assertEquals(EvidenceVerdict.INCOMPLETE, gate("PROPERTY"));
    assertTrue(
        Files.readString(project.resolve("build/topplecat/reports/verification/data.json"))
            .contains("\"executedPublicProperties\" : 0"));
  }

  @Test
  void propertySidecarsRetainFiveResultsWhenTwoDisplayedPropertiesFindCounterexamples()
      throws Exception {
    writeProject(
        """
        toppleCat {
            hiddenTests { enabled.set(false) }
            mutationTesting { enabled.set(false) }
        }
        """);
    writeAcceptanceWithDisplayNamedProperties(true);
    writePublicCase("coupon-public", "AC-COUPON", 100);

    runner("toppleCatSeal").build();
    runner("toppleCatVerify").buildAndFail();

    assertEquals(EvidenceVerdict.FAIL, gate("PROPERTY"));
    PropertyResults results =
        PropertyResultsJson.read(
            Files.readString(project.resolve("build/topplecat/property-results.json")));
    assertEquals(5, results.results().size());
    assertEquals(
        2,
        results.results().stream()
            .filter(result ->
                result.state()
                    == io.github.samzhu.topplecat.core.PropertyExecutionState
                        .COMPLETED_COUNTEREXAMPLE)
            .count());
  }

  @Test
  void propertyFailureDoesNotChangeTheHiddenTypedRowGate() throws Exception {
    writeProject("toppleCat { mutationTesting { enabled.set(false) } }");
    writeAcceptanceWithFailingProperty();
    writePublicCase("coupon-public", "AC-COUPON", 100);
    writeHiddenCase("coupon-hidden", "AC-COUPON", 100);

    runner("toppleCatSeal").build();
    runner("toppleCatVerify").buildAndFail();

    assertEquals(EvidenceVerdict.PASS, gate("REVIEWER_JUNIT"));
    assertEquals(EvidenceVerdict.FAIL, gate("PROPERTY"));
    assertEquals(EvidenceVerdict.DISABLED, gate("MUTATION"));
  }

  @Test
  void hiddenTypedRowFailureDoesNotChangeThePropertyGate() throws Exception {
    writeProject("toppleCat { mutationTesting { enabled.set(false) } }");
    writeAcceptance("100", true);
    writePublicCase("coupon-public", "AC-COUPON", 100);
    writeHiddenCaseWithSecretInput("coupon-hidden", "AC-COUPON", 99);

    runner("toppleCatSeal").build();
    var verify = runner("toppleCatVerify").buildAndFail();

    assertEquals(EvidenceVerdict.FAIL, gate("REVIEWER_JUNIT"));
    assertEquals(EvidenceVerdict.PASS, gate("PROPERTY"));
    assertEquals(EvidenceVerdict.DISABLED, gate("MUTATION"));
    assertCurrentRunCompleted("PROPERTY_PUBLIC");
    assertEquals(TaskOutcome.SUCCESS, verify.task(":toppleCatPropertyTest").getOutcome());
    assertFalse(
        Files.readString(project.resolve("build/topplecat/agent-feedback.json"))
            .contains("coupon-hidden"));
    assertFalse(
        Files.readString(project.resolve("build/topplecat/agent-feedback.json"))
            .contains("reviewer-only-secret"));
  }

  @Test
  void expectedValueReadsWithoutAnAssertionFailTheirOwnGate() throws Exception {
    writeProject(
        """
        toppleCat {
            hiddenTests { enabled.set(false) }
            mutationTesting { enabled.set(false) }
        }
        """);
    writeAcceptanceThatOnlyReadsExpectedValues();
    writePublicCase("coupon-public", "AC-COUPON", 100);

    runner("toppleCatSeal").build();
    runner("toppleCatVerify").buildAndFail();

    assertEquals(EvidenceVerdict.FAIL, gate("JUNIT"));
    assertEquals(EvidenceVerdict.FAIL, gate("EXPECTED_CONSUMPTION"));
  }

  @Test
  void directPublicVerificationTaskStillFailsAtTheDiagnosticTask() throws Exception {
    writeProject(
        """
        toppleCat {
            hiddenTests { enabled.set(false) }
            mutationTesting { enabled.set(false) }
        }
        """);
    writeAcceptance("99", false);
    writePublicCase("coupon-public", "AC-COUPON", 100);

    runner("toppleCatSeal").build();
    var failure = runner("toppleCatVerificationTest").buildAndFail();

    assertTrue(failure.getOutput().contains("There were failing tests"));
    assertEquals(EvidenceVerdict.FAIL, gate("JUNIT"));
  }

  @Test
  void verifyWithoutAnExistingSealIsIncompleteAndDoesNotCreateApproval() throws Exception {
    writeProject(
        """
        toppleCat {
            hiddenTests { enabled.set(false) }
            mutationTesting { enabled.set(false) }
        }
        """);
    writeAcceptance("100", false);
    writePublicCase("coupon-public", "AC-COUPON", 100);

    var failure = runner("toppleCatVerify").buildAndFail();

    assertTrue(failure.getOutput().contains("Run toppleCatSeal before Verify"));
    assertEquals(EvidenceVerdict.INCOMPLETE, gate("CONTRACT_INTEGRITY"));
    assertEquals(EvidenceVerdict.INCOMPLETE, evidence().verdict());
    assertFalse(Files.exists(project.resolve("src/hiddenTest")));
  }

  @Test
  void directReportDoesNotReuseACompletedVerificationRunsEvidence() throws Exception {
    writeProject(
        """
        toppleCat {
            hiddenTests { enabled.set(false) }
            mutationTesting { enabled.set(false) }
        }
        """);
    writeAcceptance("100", false);
    writePublicCase("coupon-public", "AC-COUPON", 100);

    runner("toppleCatSeal").build();
    runner("toppleCatVerify").build();
    runner("toppleCatReport", "--continue").buildAndFail();

    assertEquals(EvidenceVerdict.INCOMPLETE, gate("JUNIT"));
    assertEquals(EvidenceVerdict.INCOMPLETE, evidence().verdict());
  }

  @Test
  void formalVerifyUsesTheManagedPitProducerAndWritesItsFixedProfileEvidence() throws Exception {
    writeProject(
        """
        toppleCat {
            hiddenTests { enabled.set(false) }
            propertyBasedTesting { enabled.set(false) }
        }
        tasks.register("pitest") {
            doLast { throw new GradleException("consumer PIT task must not be used by ToppleCat") }
        }
        """);
    writeManagedMutationFixture();

    runner("toppleCatSeal").build();
    var verify = runner("toppleCatVerify").build();

    assertEquals(TaskOutcome.SUCCESS, verify.task(":toppleCatManagedPit").getOutcome());
    assertNull(verify.task(":pitest"));
    assertEquals(EvidenceVerdict.PASS, gate("MUTATION"));
    String mutation = Files.readString(project.resolve("build/topplecat/mutation-results.json"));
    assertTrue(mutation.contains("topplecat-managed-v1"));
    assertTrue(mutation.contains("\"pitVersion\" : \"1.25.5\""));
    ToppleCatManagedMutationProfile.operatorIds()
        .forEach(operator -> assertTrue(mutation.contains("\"" + operator + "\"")));
    assertTrue(mutation.contains("\"mutator\""));
    assertTrue(mutation.contains("\"description\""));

    String firstRunId = evidence().runId();
    var repeated = runner("toppleCatVerify").build();
    assertEquals(TaskOutcome.SUCCESS, repeated.task(":toppleCatManagedPit").getOutcome());
    assertNotEquals(firstRunId, evidence().runId());
  }

  @Test
  void consumerPitTaskConventionsCannotRewriteTheManagedProducer() throws Exception {
    writeProjectWithConsumerPit(
        """
        toppleCat {
            hiddenTests { enabled.set(false) }
            propertyBasedTesting { enabled.set(false) }
        }
        tasks.register("consumerPit", info.solidsoft.gradle.pitest.PitestTask)
        tasks.withType(info.solidsoft.gradle.pitest.PitestTask).configureEach {
            targetClasses.set(["consumer.DoesNotExist"])
            targetTests.set(["consumer.ConsumerTest"])
            mutators.set(["ALL"])
            outputFormats.set(["HTML"])
            reportDir.set(layout.buildDirectory.dir("consumer-pit"))
            fullMutationMatrix.set(false)
            timestampedReports.set(true)
            failWhenNoMutations.set(true)
            enableDefaultIncrementalAnalysis.set(true)
        }
        """);
    writeManagedMutationFixture();

    runner("toppleCatSeal").build();
    var verify = runner("toppleCatVerify").build();

    assertEquals(TaskOutcome.SUCCESS, verify.task(":toppleCatManagedPit").getOutcome());
    assertNull(verify.task(":consumerPit"));
    assertFalse(Files.exists(project.resolve("build/consumer-pit")));
    assertEquals(EvidenceVerdict.PASS, gate("MUTATION"));
    String mutation = Files.readString(project.resolve("build/topplecat/mutation-results.json"));
    assertTrue(mutation.contains("\"pitVersion\" : \"1.25.5\""));
    ToppleCatManagedMutationProfile.operatorIds()
        .forEach(operator -> assertTrue(mutation.contains("\"" + operator + "\"")));
  }

  @Test
  void publicFailureStillRunsEveryEnabledSafeguardBeforeTheAggregateFailure() throws Exception {
    writeProject("toppleCat { mutationTesting { enabled.set(false) } }");
    writeAcceptance("99", true);
    writePublicCase("coupon-public", "AC-COUPON", 100);
    writeHiddenCase("coupon-hidden", "AC-COUPON", 99);

    runner("toppleCatSeal").build();
    var verify = runner("toppleCatVerify").buildAndFail();

    assertTrue(
        Files.isRegularFile(project.resolve("build/topplecat/evidence.json")), verify.getOutput());
    assertEquals(EvidenceVerdict.FAIL, gate("JUNIT"));
    assertEquals(EvidenceVerdict.PASS, gate("REVIEWER_JUNIT"));
    assertEquals(EvidenceVerdict.PASS, gate("PROPERTY"));
    assertEquals(EvidenceVerdict.DISABLED, gate("MUTATION"));
    assertEquals(EvidenceVerdict.FAIL, evidence().verdict());
    assertEquals(TaskOutcome.SUCCESS, verify.task(":toppleCatPropertyTest").getOutcome());
    assertCurrentRunCompleted("JUNIT", "REVIEWER_JUNIT", "PROPERTY_PUBLIC");
  }

  @Test
  void hiddenPropertyAndManagedMutationSafeguardsAllFinishAfterIndependentFailures()
      throws Exception {
    writeProject("");
    writeManagedMutationFixtureWithFailingProperty();
    writeHiddenCase("coupon-hidden-failure", "AC-COUPON", 99);

    runner("toppleCatSeal").build();
    var verify = runner("toppleCatVerify").buildAndFail();

    assertEquals(EvidenceVerdict.PASS, gate("CONTRACT_INTEGRITY"));
    assertEquals(EvidenceVerdict.PASS, gate("JUNIT"));
    assertEquals(EvidenceVerdict.FAIL, gate("REVIEWER_JUNIT"));
    assertEquals(EvidenceVerdict.FAIL, gate("PROPERTY"));
    assertEquals(EvidenceVerdict.FAIL, gate("MUTATION"));
    assertEquals(EvidenceVerdict.FAIL, evidence().verdict());
    assertEquals(TaskOutcome.SUCCESS, verify.task(":toppleCatHiddenTest").getOutcome());
    assertEquals(TaskOutcome.SUCCESS, verify.task(":toppleCatPropertyTest").getOutcome());
    assertEquals(TaskOutcome.SUCCESS, verify.task(":toppleCatManagedPit").getOutcome());
    assertEquals(TaskOutcome.SUCCESS, verify.task(":toppleCatMutationGate").getOutcome());
    assertCurrentRunCompleted("JUNIT", "REVIEWER_JUNIT", "PROPERTY_PUBLIC", "MUTATION");
    assertTrue(
        Files.isRegularFile(project.resolve("build/topplecat/reports/verification/index.html")));
    assertTrue(Files.isRegularFile(project.resolve("build/topplecat/agent-feedback.json")));
    MutationGateResults mutation =
        MutationGateResults.read(
            Files.readString(project.resolve("build/topplecat/mutation-results.json")));
    assertTrue(
        mutation.mutations().stream()
            .anyMatch(item ->
                item.status().equals("SURVIVED")
                    && item.mutator()
                        .equals(
                            "org.pitest.mutationtest.engine.gregor.mutators.VoidMethodCallMutator")));
    String verificationReport =
        Files.readString(project.resolve("build/topplecat/reports/verification/data.json"));
    String feedback = Files.readString(project.resolve("build/topplecat/agent-feedback.json"));
    for (String rawMutationDetail : List.of("VoidMethodCallMutator", "SURVIVED", "CouponService")) {
      assertTrue(verificationReport.contains(rawMutationDetail));
      assertFalse(feedback.contains(rawMutationDetail));
    }
    assertFalse(Files.exists(project.resolve("src/hiddenTest")));
  }

  @Test
  void publicAcceptanceFailureLeavesMutationEvidenceIncompleteEvenWhenTheProducerRuns()
      throws Exception {
    writeProject(
        """
        toppleCat {
            hiddenTests { enabled.set(false) }
            propertyBasedTesting { enabled.set(false) }
        }
        """);
    writeManagedMutationFixture();
    Path acceptance = project.resolve("src/test/java/example/CouponAcceptanceTest.java");
    Files.writeString(
        acceptance,
        Files.readString(acceptance)
            .replace("CouponService.discountedTotal(110)", "CouponService.discountedTotal(109)"));

    runner("toppleCatSeal").build();
    var verify = runner("toppleCatVerify").buildAndFail();

    assertEquals(TaskOutcome.FAILED, verify.task(":toppleCatManagedPit").getOutcome());
    assertEquals(EvidenceVerdict.FAIL, gate("JUNIT"));
    assertEquals(EvidenceVerdict.INCOMPLETE, gate("MUTATION"));
    assertEquals(EvidenceVerdict.FAIL, evidence().verdict());
    String report =
        Files.readString(project.resolve("build/topplecat/reports/verification/data.json"));
    assertTrue(
        report.contains(
            "Mutation Testing could not establish a reliable baseline because public acceptance"
                + " found a problem in this run."));
  }

  @Test
  void survivingManagedMutantsStillProduceReportFeedbackAndRehide() throws Exception {
    writeProject(
        """
        toppleCat {
            hiddenTests { enabled.set(false) }
            propertyBasedTesting { enabled.set(false) }
        }
        """);
    writeManagedMutationFixtureWithUnobservedVoidCall();

    runner("toppleCatSeal").build();
    var verify = runner("toppleCatVerify").buildAndFail();

    assertEquals(TaskOutcome.SUCCESS, verify.task(":toppleCatManagedPit").getOutcome());
    assertEquals(TaskOutcome.SUCCESS, verify.task(":toppleCatMutationGate").getOutcome());
    assertEquals(EvidenceVerdict.FAIL, gate("MUTATION"));
    assertTrue(
        Files.isRegularFile(project.resolve("build/topplecat/reports/verification/index.html")));
    assertTrue(Files.isRegularFile(project.resolve("build/topplecat/agent-feedback.json")));
    String verificationReport =
        Files.readString(project.resolve("build/topplecat/reports/verification/data.json"));
    String feedback = Files.readString(project.resolve("build/topplecat/agent-feedback.json"));
    MutationGateResults mutation =
        MutationGateResults.read(
            Files.readString(project.resolve("build/topplecat/mutation-results.json")));
    var rawMutation = mutation.mutations().getFirst();
    assertNotNull(rawMutation.sourceFile());
    assertNotNull(rawMutation.lineNumber());
    assertNotNull(rawMutation.mutatedMethod());
    assertNotNull(rawMutation.methodDescription());
    assertNotNull(rawMutation.originalSourceLine());
    assertTrue(verificationReport.contains("undetectedMutations"));
    String rawSelector =
        rawMutation.coveringTests().stream()
            .findFirst()
            .orElseThrow(
                () -> new AssertionError("fixture must retain a raw PIT covering selector"));
    for (String reviewerOnly :
        List.of(
            mutation.managedProfileId(),
            mutation.pitVersion(),
            rawMutation.status(),
            rawMutation.mutator(),
            rawMutation.description(),
            rawMutation.mutatedClass(),
            rawMutation.sourceFile(),
            rawMutation.mutatedMethod(),
            rawMutation.methodDescription(),
            rawMutation.originalSourceLine(),
            rawSelector,
            "CouponAcceptanceTest",
            "appliesCoupon",
            "producerMutationCount",
            "uniquelyAttributedMutationCount",
            "unattributedMutationCount",
            "coveredMutantCount",
            "killedByAcceptanceMethodMutantCount")) {
      assertTrue(
          verificationReport.contains(reviewerOnly),
          "verification report omitted: " + reviewerOnly);
      assertFalse(feedback.contains(reviewerOnly), "agent feedback leaked: " + reviewerOnly);
    }
    assertFalse(verificationReport.contains("detectionRate"));
    assertFalse(feedback.contains("detectionRate"));
    assertFalse(Files.exists(project.resolve("src/hiddenTest")));
  }

  @Test
  void integrityRechecksTheCurrentDefinitionBeforeComparingTheSeal() throws Exception {
    writeProject(
        """
        toppleCat {
            hiddenTests { enabled.set(false) }
            mutationTesting { enabled.set(false) }
        }
        """);
    writeAcceptance("100", false);
    writePublicCase("coupon-public", "AC-COUPON", 100);

    runner("toppleCatSeal").build();
    writeIndependentPublicProperty();

    var integrity = runner("toppleCatContractIntegrity").build();

    assertEquals(TaskOutcome.SUCCESS, integrity.task(":toppleCatCheck").getOutcome());
    assertEquals(
        EvidenceVerdict.FAIL,
        ContractIntegrityResultJson.read(
                Files.readString(
                    project.resolve("build/topplecat/runs/current/contract-integrity.json")))
            .verdict());
  }

  @Test
  void missingManagedMutationReportIsIncompleteAndCannotReuseAStaleArtifact() throws Exception {
    writeProject(
        """
        toppleCat {
            hiddenTests { enabled.set(false) }
            propertyBasedTesting { enabled.set(false) }
        }
        afterEvaluate {
            tasks.named("toppleCatManagedPit") {
                onlyIf { false }
            }
        }
        """);
    writeManagedMutationFixture();
    Path stale = project.resolve("build/topplecat/runs/current/pit/mutations.xml");
    Files.createDirectories(stale.getParent());
    Files.writeString(stale, "<mutations></mutations>");

    runner("toppleCatSeal").build();
    var verify = runner("toppleCatVerify").buildAndFail();

    assertTrue(
        Files.isRegularFile(project.resolve("build/topplecat/evidence.json")), verify.getOutput());
    assertEquals(EvidenceVerdict.INCOMPLETE, gate("MUTATION"));
    assertFalse(Files.exists(stale));
    assertCurrentRunCompleted("MUTATION");
  }

  @Test
  void mutationTestingDoesNotExposeConsumerConfiguredProducersOrReports() throws Exception {
    writeProject(
        """
        toppleCat {
            mutationTesting {
                producerTask.set("consumerPit")
            }
        }
        """);

    var failure = runner("tasks").buildAndFail();

    assertTrue(failure.getOutput().contains("unknown property 'producerTask'"));
  }

  @Test
  void missingNarrativeSidecarMakesTheJUnitEvidenceIncomplete() throws Exception {
    writeProject(
        """
        toppleCat {
            hiddenTests { enabled.set(false) }
            mutationTesting { enabled.set(false) }
        }
        tasks.named("toppleCatReport") {
            doFirst {
                layout.buildDirectory.file("topplecat/runs/current/narrative-executions.jsonl").get().asFile.delete()
            }
        }
        """);
    writeAcceptance("100", false);
    writePublicCase("coupon-public", "AC-COUPON", 100);

    runner("toppleCatSeal").build();
    var verify = runner("toppleCatVerify").buildAndFail();

    assertTrue(
        Files.isRegularFile(project.resolve("build/topplecat/evidence.json")), verify.getOutput());
    assertEquals(EvidenceVerdict.INCOMPLETE, gate("JUNIT"));
    assertEquals(EvidenceVerdict.INCOMPLETE, gate("EXPECTED_CONSUMPTION"));
    assertEquals(EvidenceVerdict.INCOMPLETE, evidence().verdict());
  }

  @Test
  void usableManagedEvidenceWithoutExactPublicAttributionFailsWithoutLeakingSelectors()
      throws Exception {
    writeProject(
        """
        toppleCat {
            hiddenTests { enabled.set(false) }
            propertyBasedTesting { enabled.set(false) }
        }
        """);
    writeManagedMutationFixtureWithoutProductionCoverage();

    runner("toppleCatSeal").build();
    runner("toppleCatVerify").buildAndFail();

    assertEquals(EvidenceVerdict.FAIL, gate("MUTATION"));
    String feedback = Files.readString(project.resolve("build/topplecat/agent-feedback.json"));
    assertFalse(feedback.contains("CouponAcceptanceTest"));
    assertFalse(feedback.contains("appliesCoupon"));
  }

  @Test
  void classSelectionScopesFormalAcceptanceAndTheHiddenExpansionOptionHasNoLegacyAlias()
      throws Exception {
    writeProject(
        """
        toppleCat {
            hiddenTests { enabled.set(false) }
            mutationTesting { enabled.set(false) }
        }
        """);
    writeAcceptance("100", false);
    writePublicCase("coupon-public", "AC-COUPON", 100);

    runner("toppleCatSeal").build();
    var verify = runner("toppleCatVerify", "--test-class", "example.CouponAcceptanceTest").build();

    assertEquals(TaskOutcome.SUCCESS, verify.task(":toppleCatVerificationTest").getOutcome());
    assertTrue(
        Files.readString(project.resolve("build/topplecat/reports/verification/data.json"))
            .contains("AC-COUPON"));
    String tasks = runner("tasks", "--all").build().getOutput();
    assertTrue(tasks.contains("toppleCatSeal"));
    assertTrue(tasks.contains("toppleCatReseal"));
    assertFalse(tasks.contains("toppleCatHide"));
    assertFalse(tasks.contains("toppleCatUpdateEscrow"));
    assertFalse(tasks.contains("hiddenPropertyTest"));
    assertTrue(
        runner("toppleCatVerify", "--all-hidden")
            .buildAndFail()
            .getOutput()
            .contains("Unknown command-line option"));
  }

  @Test
  void sealAlwaysApprovesTheCompleteContractAndDoesNotNeedSpecReview() throws Exception {
    writeProject(
        """
        toppleCat {
            hiddenTests { enabled.set(false) }
            mutationTesting { enabled.set(false) }
        }
        """);
    writeAcceptance("100", false);
    writePublicCase("coupon-public", "AC-COUPON", 100);
    runner("toppleCatSeal").build();
    assertFalse(Files.exists(project.resolve("build/topplecat/reports/review/index.html")));
    runner("toppleCatVerify").build();
    assertEquals(EvidenceVerdict.PASS, gate("CONTRACT_INTEGRITY"));

    var selectedSeal = runner("toppleCatSeal", "--spec", "specs/coupon.md").buildAndFail();
    assertTrue(selectedSeal.getOutput().contains("always seals the complete contract"));
    var directAcSeal = runner("toppleCatSeal", "--ac", "AC-COUPON").buildAndFail();
    assertTrue(directAcSeal.getOutput().contains("always seals the complete contract"));

    runner("toppleCatRestore").build();
    var selectedReseal = runner("toppleCatReseal", "--spec", "specs/coupon.md").buildAndFail();
    assertTrue(selectedReseal.getOutput().contains("always seals the complete contract"));
    var directAcReseal = runner("toppleCatReseal", "--ac", "AC-COUPON").buildAndFail();
    assertTrue(directAcReseal.getOutput().contains("always seals the complete contract"));
  }

  @Test
  void verifyAcceptsRepeatedAcSelectionAndRejectsMixedClassSelection() throws Exception {
    writeProject(
        """
        toppleCat {
            hiddenTests { enabled.set(false) }
            mutationTesting { enabled.set(false) }
        }
        """);
    writeTwoAcceptanceConditionsWithPropertyOnlyOnB();
    writePublicCasesForAAndB();
    runner("toppleCatSeal").build();

    runner("toppleCatVerify", "--ac", "AC-A", "--ac", "AC-B").buildAndFail();
    String multiple =
        Files.readString(project.resolve("build/topplecat/reports/verification/data.json"));
    assertTrue(multiple.contains("\"AC-A\""));
    assertTrue(multiple.contains("\"AC-B\""));
    String directScope =
        Files.readString(project.resolve("build/topplecat/selected-spec-scope.json"));
    assertTrue(directScope.contains("\"AC-A\""));
    assertTrue(directScope.contains("\"AC-B\""));
    assertFalse(directScope.contains("specDocuments\" : [ {"));

    runner("toppleCatVerify", "--ac", "AC-A").build();
    String one =
        Files.readString(project.resolve("build/topplecat/reports/verification/data.json"));
    assertTrue(one.contains("\"AC-A\""));
    assertFalse(one.contains("onlyBHasAProperty"));
    String report =
        Files.readString(project.resolve("build/topplecat/reports/verification/assets/report.js"));
    assertTrue(report.contains("Selected by explicit AC IDs"));

    var mixed =
        runner("toppleCatVerify", "--test-class", "example.ScopedAcceptanceTest", "--ac", "AC-B")
            .buildAndFail();
    assertTrue(mixed.getOutput().contains("either ToppleCat --test-class or --ac"));
  }

  @Test
  void sealedSourceClosureIgnoresOrdinaryTestsButRejectsAcceptanceChanges() throws Exception {
    writeProject(
        """
        toppleCat {
            hiddenTests { enabled.set(false) }
            mutationTesting { enabled.set(false) }
        }
        """);
    writeAcceptance("100", false);
    writePublicCase("coupon-public", "AC-COUPON", 100);
    Path ordinary = project.resolve("src/test/java/example/OrdinaryTest.java");
    Files.createDirectories(ordinary.getParent());
    Files.writeString(
        ordinary, "package example; class OrdinaryTest { int value() { return 1; } }\n");

    runner("toppleCatSeal").build();
    Files.writeString(
        ordinary, "package example; class OrdinaryTest { int value() { return 2; } }\n");
    runner("toppleCatVerify").build();
    assertEquals(EvidenceVerdict.PASS, gate("CONTRACT_INTEGRITY"));

    writeAcceptance("99", false);
    runner("toppleCatVerify").buildAndFail();
    assertEquals(EvidenceVerdict.FAIL, gate("CONTRACT_INTEGRITY"));
    assertEquals(EvidenceVerdict.INCOMPLETE, gate("JUNIT"));
    assertEquals(EvidenceVerdict.INCOMPLETE, gate("REVIEWER_JUNIT"));
    assertEquals(EvidenceVerdict.INCOMPLETE, gate("EXPECTED_CONSUMPTION"));
    assertEquals(EvidenceVerdict.INCOMPLETE, gate("PROPERTY"));
    assertEquals(EvidenceVerdict.INCOMPLETE, gate("MUTATION"));
    assertFalse(Files.exists(project.resolve("src/hiddenTest")));
  }

  @Test
  void sealedSourceClosureRejectsTamperingOfASamePackageLowerCaseHelper() throws Exception {
    writeProject(
        """
        toppleCat {
            hiddenTests { enabled.set(false) }
            mutationTesting { enabled.set(false) }
        }
        """);
    writeAcceptanceUsingLowerCaseHelper();
    writePublicCase("coupon-public", "AC-COUPON", 100);

    runner("toppleCatSeal").build();
    Files.writeString(
        project.resolve("src/test/java/example/couponmath.java"),
        """
        package example;
        import io.github.samzhu.topplecat.junit.ToppleCase;
        final class couponmath {
            static int actual(ToppleCase testCase) {
                return testCase.expected("discount", Integer.class);
            }
        }
        """);

    runner("toppleCatVerify").buildAndFail();

    assertEquals(EvidenceVerdict.FAIL, gate("CONTRACT_INTEGRITY"));
  }

  @Test
  void selectedClassDoesNotRunOtherClassProperty() throws Exception {
    writeProject(
        """
        toppleCat {
            hiddenTests { enabled.set(false) }
            mutationTesting { enabled.set(false) }
        }
        """);
    writeTwoAcceptanceConditionsWithPropertyOnlyOnB();
    writePublicCasesForAAndB();
    Files.move(
        project.resolve("src/test/resources/topplecat/cases/coupon.json"),
        project.resolve("src/test/resources/topplecat/cases/scoped.json"));
    writeScenarioAcceptance();
    writePublicCase("coupon-public", "AC-COUPON", 100);

    runner("toppleCatSeal").build();
    runner(
            "toppleCatReview",
            "--test-class",
            "example.ScopedAcceptanceTest",
            "toppleCatVerify",
            "--test-class",
            "example.CouponAcceptanceTest")
        .build();
    assertTrue(onlyReviewData().contains("example.ScopedAcceptanceTest"));
    assertFalse(onlyReviewData().contains("AC-COUPON"));

    assertEquals(EvidenceVerdict.PASS, gate("JUNIT"));
    assertEquals(EvidenceVerdict.DISABLED, gate("REVIEWER_JUNIT"));
    assertEquals(EvidenceVerdict.NOT_APPLICABLE, gate("PROPERTY"));
    assertEquals(EvidenceVerdict.PASS, evidence().verdict());
    assertFalse(
        Files.readString(project.resolve("build/topplecat/reports/verification/data.json"))
            .contains("onlyBHasAProperty"));
    assertTrue(
        Files.readString(project.resolve("build/topplecat/reports/verification/data.json"))
            .contains("example.CouponAcceptanceTest"));
    runner("toppleCatVerify").buildAndFail();
    assertEquals(EvidenceVerdict.FAIL, gate("PROPERTY"));
  }

  @Test
  void directAcceptanceConditionSelectionScopesHiddenTypedRows() throws Exception {
    writeProject(
        """
        toppleCat {
            propertyBasedTesting { enabled.set(false) }
            mutationTesting { enabled.set(false) }
        }
        """);
    writeTwoAcceptanceConditionsWithPropertyOnlyOnB();
    writePublicCasesForAAndB();
    Path hidden = project.resolve("src/hiddenTest/resources/topplecat/cases/scoped.json");
    Files.createDirectories(hidden.getParent());
    Files.writeString(
        hidden,
        """
        [
          {"caseId":"hidden-a","acId":"AC-A","inputs":{},"expected":{"discount":100}},
          {"caseId":"hidden-b","acId":"AC-B","inputs":{},"expected":{"discount":100}}
        ]
        """);

    runner("toppleCatSeal").build();
    var verify = runner("toppleCatVerify", "--ac", "AC-A").build();

    assertEquals(TaskOutcome.SUCCESS, verify.task(":toppleCatHiddenTest").getOutcome());
    assertEquals(EvidenceVerdict.PASS, gate("REVIEWER_JUNIT"));
    String report =
        Files.readString(project.resolve("build/topplecat/reports/verification/data.json"));
    assertTrue(report.contains("hidden-a"));
    assertFalse(report.contains("hidden-b"));
  }

  @Test
  void directAcRejectsSameNamedAcceptanceMethodOverloadsBeforeManagedPitRuns() throws Exception {
    writeProject(
        """
        toppleCat {
            hiddenTests { enabled.set(false) }
            propertyBasedTesting { enabled.set(false) }
        }
        """);
    writeOverloadedAcceptanceMethods();
    writePublicCasesForOverloadedAcceptanceMethods();
    writeProductionClass();

    runner("toppleCatSeal").build();
    var failure = runner("toppleCatVerify", "--ac", "AC-A").buildAndFail();

    assertTrue(
        failure
            .getOutput()
            .contains(
                "cannot safely target selected Acceptance Methods when"
                    + " example.OverloadedAcceptanceTest"),
        failure.getOutput());
    assertTrue(
        failure.getOutput().contains("both selected and unselected Acceptance Methods"),
        failure.getOutput());
  }

  @Test
  void directAcceptanceConditionMutationRunExcludesUnselectedAcAndRetainsPerAcDetection()
      throws Exception {
    writeProject(
        """
        toppleCat {
            hiddenTests { enabled.set(false) }
            propertyBasedTesting { enabled.set(false) }
        }
        """);
    writeSelectedSpecMutationFixture();
    runner("toppleCatSeal").build();
    var verify = runner("toppleCatVerify", "--ac", "AC-A", "--ac", "AC-C").buildAndFail();

    assertEquals(
        TaskOutcome.SUCCESS, verify.task(":toppleCatManagedPit").getOutcome(), verify.getOutput());
    assertEquals(
        TaskOutcome.SUCCESS,
        verify.task(":toppleCatMutationGate").getOutcome(),
        verify.getOutput());
    assertEquals(EvidenceVerdict.PASS, gate("JUNIT"));
    assertEquals(EvidenceVerdict.FAIL, gate("MUTATION"));
    assertEquals(EvidenceVerdict.FAIL, evidence().verdict());

    MutationGateResults mutation =
        MutationGateResults.read(
            Files.readString(project.resolve("build/topplecat/mutation-results.json")));
    var weakAcceptance =
        mutation.assessments().stream()
            .filter(assessment -> assessment.acId().equals("AC-A"))
            .findFirst()
            .orElseThrow();
    var detectingAcceptance =
        mutation.assessments().stream()
            .filter(assessment -> assessment.acId().equals("AC-C"))
            .findFirst()
            .orElseThrow();
    assertTrue(
        weakAcceptance.coveredMutantCount() > weakAcceptance.killedByAcceptanceMethodMutantCount());
    assertEquals(
        detectingAcceptance.coveredMutantCount(),
        detectingAcceptance.killedByAcceptanceMethodMutantCount());
    assertTrue(
        mutation.mutations().stream()
            .anyMatch(item ->
                item.status().equals("KILLED")
                    && item.attributedAcceptanceConditionIds().containsAll(List.of("AC-A", "AC-C"))
                    && item.detectedAcceptanceConditionIds().equals(List.of("AC-C"))));
    assertTrue(
        mutation.mutations().stream()
            .flatMap(item ->
                java.util.stream.Stream.of(
                    item.coveringTests(), item.killingTests(), item.succeedingTests()))
            .flatMap(List::stream)
            .noneMatch(selector -> selector.contains("unselectedAcceptanceFailsIfRun")));

    String report =
        Files.readString(project.resolve("build/topplecat/reports/verification/data.json"));
    String feedback = Files.readString(project.resolve("build/topplecat/agent-feedback.json"));
    assertTrue(
        Files.isRegularFile(project.resolve("build/topplecat/reports/verification/index.html")));
    assertTrue(report.contains("\"AC-A\""));
    assertTrue(report.contains("\"AC-C\""));
    assertFalse(report.contains("\"AC-B\""));
    assertFalse(feedback.contains("unselectedAcceptanceFailsIfRun"));
    assertFalse(feedback.contains("CouponService"));
  }

  @Test
  void contractQualityAdvisoriesAreReviewerOnlyAndSuppressedWhenCheckRunsForVerify()
      throws Exception {
    writeProject(
        """
        toppleCat {
            hiddenTests { enabled.set(false) }
            mutationTesting { enabled.set(false) }
            expectedConsumption { enabled.set(false) }
        }
        """);
    writeAcceptance("100", false);
    writePublicCase("coupon-public", "AC-COUPON", 100);
    Path hidden = project.resolve("src/hiddenTest/resources/topplecat/cases/coupon.json");
    Files.createDirectories(hidden.getParent());
    Files.writeString(
        hidden,
        "[{\"caseId\":\"reviewer-shape-secret\",\"acId\":\"AC-COUPON\",\"inputs\":{},\"expected\":{\"discount\":100,\"reviewerOnlyShape\":true}}]");

    var check = runner("toppleCatCheck").build();
    assertTrue(check.getOutput().contains("EXPECTED_SHAPE_VARIANT_MISSING"));
    assertFalse(check.getOutput().contains("reviewer-shape-secret"));
    assertFalse(check.getOutput().contains("reviewerOnlyShape"));

    runner("toppleCatReview").build();
    String review = onlyReviewData();
    assertTrue(review.contains("contractQualityAdvisories"));
    assertTrue(review.contains("EXPECTED_SHAPE_VARIANT_MISSING"));

    runner("toppleCatSeal").build();
    var verify = runner("toppleCatVerify").build();
    assertFalse(verify.getOutput().contains("EXPECTED_SHAPE_VARIANT_MISSING"));
    assertFalse(
        Files.readString(project.resolve("build/topplecat/contract-definition.json"))
            .contains("EXPECTED_SHAPE_VARIANT_MISSING"));
    assertFalse(
        Files.readString(project.resolve("build/topplecat/evidence.json"))
            .contains("EXPECTED_SHAPE_VARIANT_MISSING"));
    assertFalse(
        Files.readString(project.resolve("build/topplecat/agent-feedback.json"))
            .contains("EXPECTED_SHAPE_VARIANT_MISSING"));
    assertFalse(
        Files.readString(project.resolve("build/topplecat/reports/verification/data.json"))
            .contains("EXPECTED_SHAPE_VARIANT_MISSING"));
  }

  @Test
  void zeroProducerMutantsAreIncompleteAndStillWriteTheV1ReviewerArtifact() throws Exception {
    writeProject(
        """
        toppleCat {
            hiddenTests { enabled.set(false) }
            propertyBasedTesting { enabled.set(false) }
        }
        """);
    writeProductionClass();
    writeAcceptance("100", false);
    writePublicCase("coupon-public", "AC-COUPON", 100);

    runner("toppleCatSeal").build();
    runner("toppleCatVerify").buildAndFail();

    assertEquals(EvidenceVerdict.INCOMPLETE, gate("MUTATION"));
    String results = Files.readString(project.resolve("build/topplecat/mutation-results.json"));
    assertTrue(results.contains("topplecat.mutation-results.v1"));
    assertTrue(results.contains("\"producerMutationCount\" : 0"));
  }

  private void assertCurrentRunCompleted(String... gates) throws Exception {
    Path archive = project.resolve("build/topplecat/runs").resolve(evidence().runId());
    for (String gate : gates) {
      assertTrue(Files.isRegularFile(archive.resolve("gates").resolve(gate + ".completed")));
    }
  }

  private void writeProject(String configuration) throws Exception {
    writeProject("", configuration);
  }

  private static void writeMinimalSchemaSnapshot(Path path, String table) throws Exception {
    Files.writeString(
        path,
        """
        {"snapshot":{"objects":{
          "liquibase.structure.core.Schema":[{"schema":{"snapshotId":"s","name":"public"}}],
          "liquibase.structure.core.Table":[{"table":{"snapshotId":"t","name":"%s","schema":"schema#s"}}],
          "liquibase.structure.core.Column":[{"column":{"snapshotId":"c","name":"id","order":"1","nullable":false,"relation":"table#t","type":{"typeName":"INTEGER"}}}],
          "liquibase.structure.core.PrimaryKey":[],
          "liquibase.structure.core.UniqueConstraint":[],
          "liquibase.structure.core.ForeignKey":[]
        }}}
        """
            .formatted(table));
  }

  private void writeProjectWithConsumerPit(String configuration) throws Exception {
    writeProject(
        """
        buildscript {
            repositories { mavenCentral() }
            dependencies {
                classpath 'info.solidsoft.gradle.pitest:gradle-pitest-plugin:1.19.0'
            }
        }
        """,
        configuration);
  }

  private void writeProject(String prelude, String configuration) throws Exception {
    Files.writeString(
        project.resolve("settings.gradle"), "rootProject.name = 'verification-consumer'\n");
    // Keep each temporary TestKit fixture out of the shared Gradle daemon. A daemon can retain
    // fixture classpath handles after the managed PIT subprocess tree exits, causing a later
    // CoverageMinion handshake to fail as an unexplained EOF.
    Files.writeString(project.resolve("gradle.properties"), "org.gradle.daemon=false\n");
    Path junit = moduleJar("topplecat-junit");
    Path core = moduleJar("topplecat-core");
    Path byteBuddy = libraryJar(ByteBuddy.class);
    Files.writeString(
        project.resolve("build.gradle"),
        """
        %s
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
        %s
        """
            .formatted(prelude, junit, core, byteBuddy, configuration));
  }

  private void writeScenarioAcceptance() throws Exception {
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
            @ToppleAcceptanceTest("AC-COUPON")
            void appliesCoupon(ToppleCase testCase, ToppleScenario scenario, CouponStage coupon) {
                scenario.given(coupon).reads_discount(testCase.expected("discount", Integer.class));
                scenario.then(coupon).matches(testCase);
            }
            static class CouponStage extends ToppleStage {
                private int actual;
                void reads_discount(int value) { actual = value; }
                void matches(ToppleCase testCase) { matches(testCase, ""); }
                void matches(ToppleCase testCase, String expectedJson) { testCase.verify("discount", actual); }
            }
        }
        """);
  }

  private static String sharedTableAcceptance(String className, String acId) {
    return """
    package example;
    import io.github.samzhu.topplecat.junit.*;
    import example.schema.UserAccountTable;
    @SpecTables(UserAccountTable.class)
    class %s {
      @ToppleAcceptanceTest("%s") void accepts(ToppleCase c, ToppleScenario s, Stage stage) { s.then(stage).check(c); }
      static class Stage extends ToppleStage { void check(ToppleCase c) {} }
    }
    """
        .formatted(className, acId);
  }

  private void writeTraditionalChineseScenarioAcceptance() throws Exception {
    Path source = project.resolve("src/test/java/example/CouponAcceptanceTest.java");
    Files.createDirectories(source.getParent());
    Files.writeString(
        source,
        """
        package example;
        import io.github.samzhu.topplecat.junit.As;
        import io.github.samzhu.topplecat.junit.ToppleAcceptanceTest;
        import io.github.samzhu.topplecat.junit.ToppleCase;
        import io.github.samzhu.topplecat.junit.ToppleScenario;
        import io.github.samzhu.topplecat.junit.ToppleStage;
        import org.junit.jupiter.api.DisplayName;
        class CouponAcceptanceTest {
            @ToppleAcceptanceTest("AC-COUPON")
            @DisplayName("套用 SAVE100 折抵訂單小計")
            void appliesCoupon(ToppleCase testCase, ToppleScenario scenario, CouponStage coupon) {
                scenario.given(coupon).reads_discount(testCase.expected("discount", Integer.class));
                scenario.then(coupon).matches(testCase);
            }
            static class CouponStage extends ToppleStage {
                private int actual;
                @As("準備可結帳的購物車 {discount}")
                void reads_discount(int discount) { actual = discount; }
                @As("收據符合預期")
                void matches(ToppleCase testCase) { testCase.verify("discount", actual); }
            }
        }
        """);
  }

  private void writeAcceptance(String actualDiscount, boolean property) throws Exception {
    Path source = project.resolve("src/test/java/example/CouponAcceptanceTest.java");
    Files.createDirectories(source.getParent());
    String propertyMethod =
        property
            ? """
            @ToppleProperty("AC-COUPON")
            void discountIsBounded(PropertyTrials trials) {
                trials.forAll(Generators.integers(0, 5)).check(value -> {});
            }
            """
            : "";
    Files.writeString(
        source,
        """
        package example;
        import io.github.samzhu.topplecat.junit.ToppleAcceptanceTest;
        import io.github.samzhu.topplecat.junit.ToppleCase;
        import io.github.samzhu.topplecat.junit.ToppleScenario;
        import io.github.samzhu.topplecat.junit.ToppleStage;
        import io.github.samzhu.topplecat.junit.property.Generators;
        import io.github.samzhu.topplecat.junit.property.PropertyTrials;
        import io.github.samzhu.topplecat.junit.property.ToppleProperty;
        class CouponAcceptanceTest {
            @ToppleAcceptanceTest("AC-COUPON")
            void appliesCoupon(ToppleCase testCase, ToppleScenario scenario, CouponStage coupon) {
                scenario.then(coupon).matches(testCase);
            }
            %s
            static class CouponStage extends ToppleStage {
                void matches(ToppleCase testCase) {
                    testCase.verify("discount", %s);
                }
            }
        }
        """
            .formatted(propertyMethod, actualDiscount));
  }

  private void writeAcceptanceWithDisplayNamedProperties(boolean counterexamples) throws Exception {
    Path source = project.resolve("src/test/java/example/CouponAcceptanceTest.java");
    Files.createDirectories(source.getParent());
    StringBuilder properties = new StringBuilder();
    for (int index = 0; index < 5; index++) {
      boolean fails = counterexamples && index < 2;
      properties.append(
          """
          @org.junit.jupiter.api.DisplayName("Repeated reviewer-facing Property title")
          @ToppleProperty("AC-COUPON")
          void property%d(PropertyTrials trials) {
              trials.forAll(Generators.integers(0, 5)).check(value -> {%s});
          }
          """
              .formatted(index, fails ? "throw new AssertionError(\"counterexample\");" : ""));
    }
    Files.writeString(
        source,
        """
        package example;
        import io.github.samzhu.topplecat.junit.ToppleAcceptanceTest;
        import io.github.samzhu.topplecat.junit.ToppleCase;
        import io.github.samzhu.topplecat.junit.ToppleScenario;
        import io.github.samzhu.topplecat.junit.ToppleStage;
        import io.github.samzhu.topplecat.junit.property.Generators;
        import io.github.samzhu.topplecat.junit.property.PropertyTrials;
        import io.github.samzhu.topplecat.junit.property.ToppleProperty;
        class CouponAcceptanceTest {
            @ToppleAcceptanceTest("AC-COUPON")
            void appliesCoupon(ToppleCase testCase, ToppleScenario scenario, CouponStage coupon) {
                scenario.then(coupon).matches(testCase);
            }
            %s
            static class CouponStage extends ToppleStage {
                void matches(ToppleCase testCase) { testCase.verify("discount", 100); }
            }
        }
        """
            .formatted(properties));
  }

  private void writeIndependentPublicProperty() throws Exception {
    Path source = project.resolve("src/test/java/example/AdditionalCouponProperty.java");
    Files.createDirectories(source.getParent());
    Files.writeString(
        source,
        """
        package example;
        import io.github.samzhu.topplecat.junit.property.Generators;
        import io.github.samzhu.topplecat.junit.property.PropertyTrials;
        import io.github.samzhu.topplecat.junit.property.ToppleProperty;
        class AdditionalCouponProperty {
            @ToppleProperty("AC-COUPON")
            void separatelyAddedRule(PropertyTrials trials) {
                trials.forAll(Generators.integers(0, 5)).check(value -> {});
            }
        }
        """);
  }

  private void writeAcceptanceUsingLowerCaseHelper() throws Exception {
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
            @ToppleAcceptanceTest("AC-COUPON")
            void appliesCoupon(ToppleCase testCase, ToppleScenario scenario, CouponStage coupon) {
                scenario.then(coupon).matches(testCase);
            }
            static class CouponStage extends ToppleStage {
                void matches(ToppleCase testCase) {
                    testCase.verify("discount", couponmath.actual(testCase));
                }
            }
        }
        """);
    Files.writeString(
        project.resolve("src/test/java/example/couponmath.java"),
        """
        package example;
        import io.github.samzhu.topplecat.junit.ToppleCase;
        final class couponmath {
            static int actual(ToppleCase testCase) { return 100; }
        }
        """);
  }

  private void writeAcceptanceWithPropertyThatRejectsHiddenCaseSource() throws Exception {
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
        import io.github.samzhu.topplecat.junit.property.Generators;
        import io.github.samzhu.topplecat.junit.property.PropertyTrials;
        import io.github.samzhu.topplecat.junit.property.ToppleProperty;
        class CouponAcceptanceTest {
            @ToppleAcceptanceTest("AC-COUPON")
            void appliesCoupon(ToppleCase testCase, ToppleScenario scenario, CouponStage coupon) {
                scenario.then(coupon).matches(testCase);
            }
            @ToppleProperty("AC-COUPON")
            void doesNotReceiveReviewerCaseSources(PropertyTrials trials) {
                trials.forAll(Generators.integers(0, 5)).check(value -> {
                    if (!System.getProperty("topplecat.hiddenCaseSources", "").isBlank()) {
                        throw new AssertionError("Property received reviewer case sources");
                    }
                });
            }
            static class CouponStage extends ToppleStage {
                void matches(ToppleCase testCase) {
                    testCase.verify("discount", 100);
                }
            }
        }
        """);
  }

  private void writeAcceptanceWithFailingProperty() throws Exception {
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
        import io.github.samzhu.topplecat.junit.property.Generators;
        import io.github.samzhu.topplecat.junit.property.PropertyTrials;
        import io.github.samzhu.topplecat.junit.property.ToppleProperty;
        class CouponAcceptanceTest {
            @ToppleAcceptanceTest("AC-COUPON")
            void appliesCoupon(ToppleCase testCase, ToppleScenario scenario, CouponStage coupon) {
                scenario.then(coupon).matches(testCase);
            }
            @ToppleProperty("AC-COUPON")
            void deliberatelyBrokenPublicRule(PropertyTrials trials) {
                trials.forAll(Generators.integers(0, 5)).check(value -> {
                    throw new AssertionError("public Property failure");
                });
            }
            static class CouponStage extends ToppleStage {
                void matches(ToppleCase testCase) {
                    testCase.verify("discount", 100);
                }
            }
        }
        """);
  }

  private void writeAcceptanceThatOnlyReadsExpectedValues() throws Exception {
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
            @ToppleAcceptanceTest("AC-COUPON")
            void appliesCoupon(ToppleCase testCase, ToppleScenario scenario, CouponStage coupon) {
                scenario.then(coupon).readsExpectedValue(testCase);
            }
            static class CouponStage extends ToppleStage {
                void readsExpectedValue(ToppleCase testCase) {
                    testCase.expected("discount", Integer.class);
                }
            }
        }
        """);
  }

  private void writeProductionClass() throws Exception {
    Path source = project.resolve("src/main/java/example/CouponService.java");
    Files.createDirectories(source.getParent());
    Files.writeString(source, "package example; public final class CouponService {}\n");
  }

  private void writeManagedMutationFixture() throws Exception {
    Path production = project.resolve("src/main/java/example/CouponService.java");
    Files.createDirectories(production.getParent());
    Files.writeString(
        production,
        """
        package example;
        public final class CouponService {
            public static int discountedTotal(int subtotal) { return subtotal - 10; }
        }
        """);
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
                    testCase.verify("discount", CouponService.discountedTotal(110));
                }
            }
        }
        """);
    writePublicCase("coupon-public", "AC-COUPON", 100);
  }

  private void writeManagedMutationFixtureWithUnobservedVoidCall() throws Exception {
    Path production = project.resolve("src/main/java/example/CouponService.java");
    Files.createDirectories(production.getParent());
    Files.writeString(
        production,
        """
        package example;
        public final class CouponService {
            public static int discountedTotal(int subtotal) {
                recordAudit();
                return subtotal - 10;
            }
            private static void recordAudit() {}
        }
        """);
    writeManagedMutationAcceptance("CouponService.discountedTotal(110)");
  }

  private void writeManagedMutationFixtureWithFailingProperty() throws Exception {
    Path production = project.resolve("src/main/java/example/CouponService.java");
    Files.createDirectories(production.getParent());
    Files.writeString(
        production,
        """
        package example;
        public final class CouponService {
            public static int discountedTotal(int subtotal) {
                recordAudit();
                return subtotal - 10;
            }
            private static void recordAudit() {}
        }
        """);
    writeManagedMutationAcceptance("CouponService.discountedTotal(110)");
    Path property = project.resolve("src/test/java/example/DeliberatelyFailingProperty.java");
    Files.createDirectories(property.getParent());
    Files.writeString(
        property,
        """
        package example;
        import io.github.samzhu.topplecat.junit.property.Generators;
        import io.github.samzhu.topplecat.junit.property.PropertyTrials;
        import io.github.samzhu.topplecat.junit.property.ToppleProperty;
        class DeliberatelyFailingProperty {
            @ToppleProperty("AC-COUPON")
            void deliberatelyFailsTheIndependentProperty(PropertyTrials trials) {
                trials.forAll(Generators.integers(0, 5)).check(value -> {
                    throw new AssertionError("independent property failure");
                });
            }
        }
        """);
    writePublicCase("coupon-public", "AC-COUPON", 100);
  }

  private void writeManagedMutationFixtureWithoutProductionCoverage() throws Exception {
    Path production = project.resolve("src/main/java/example/CouponService.java");
    Files.createDirectories(production.getParent());
    Files.writeString(
        production,
        """
        package example;
        public final class CouponService {
            public static int discountedTotal(int subtotal) { return subtotal - 10; }
        }
        """);
    writeManagedMutationAcceptance("100");
  }

  private void writeManagedMutationAcceptance(String actualDiscount) throws Exception {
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
                    testCase.verify("discount", %s);
                }
            }
        }
        """
            .formatted(actualDiscount));
    writePublicCase("coupon-public", "AC-COUPON", 100);
  }

  private void writeTwoAcceptanceConditionsWithPropertyOnlyOnB() throws Exception {
    Path source = project.resolve("src/test/java/example/ScopedAcceptanceTest.java");
    Files.createDirectories(source.getParent());
    Files.writeString(
        source,
        """
        package example;
        import io.github.samzhu.topplecat.junit.ToppleAcceptanceTest;
        import io.github.samzhu.topplecat.junit.ToppleCase;
        import io.github.samzhu.topplecat.junit.ToppleScenario;
        import io.github.samzhu.topplecat.junit.ToppleStage;
        import io.github.samzhu.topplecat.junit.property.Generators;
        import io.github.samzhu.topplecat.junit.property.PropertyTrials;
        import io.github.samzhu.topplecat.junit.property.ToppleProperty;
        class ScopedAcceptanceTest {
            @ToppleAcceptanceTest("AC-A")
            void appliesA(ToppleCase testCase, ToppleScenario scenario, CouponStage coupon) {
                scenario.then(coupon).matches(testCase);
            }
            @ToppleAcceptanceTest("AC-B")
            void appliesB(ToppleCase testCase, ToppleScenario scenario, CouponStage coupon) {
                scenario.then(coupon).matches(testCase);
            }
            @ToppleProperty("AC-B")
            void onlyBHasAProperty(PropertyTrials trials) {
                trials.forAll(Generators.integers(0, 5)).check(value -> {
                    throw new AssertionError("AC-B Property must not run for AC-A scope");
                });
            }
            static class CouponStage extends ToppleStage {
                void matches(ToppleCase testCase) {
                    testCase.verify("discount", 100);
                }
            }
        }
        """);
  }

  private void writePublicCase(String id, String acId, int discount) throws Exception {
    Path cases = project.resolve("src/test/resources/topplecat/cases/coupon.json");
    Files.createDirectories(cases.getParent());
    Files.writeString(
        cases,
        "[{\"caseId\":\"%s\",\"acId\":\"%s\",\"inputs\":{},\"expected\":{\"discount\":%d}}]"
            .formatted(id, acId, discount));
  }

  private void writeOverloadedAcceptanceMethods() throws Exception {
    Path source = project.resolve("src/test/java/example/OverloadedAcceptanceTest.java");
    Files.createDirectories(source.getParent());
    Files.writeString(
        source,
        """
        package example;
        import io.github.samzhu.topplecat.junit.ToppleAcceptanceTest;
        import io.github.samzhu.topplecat.junit.ToppleCase;
        import io.github.samzhu.topplecat.junit.ToppleScenario;
        import io.github.samzhu.topplecat.junit.ToppleStage;
        class OverloadedAcceptanceTest {
            @ToppleAcceptanceTest("AC-A")
            void checksCoupon(ToppleCase testCase, ToppleScenario scenario, FirstStage first) {
                scenario.then(first).matches(testCase);
            }
            @ToppleAcceptanceTest("AC-B")
            void checksCoupon(ToppleCase testCase, ToppleScenario scenario, SecondStage second) {
                scenario.then(second).matches(testCase);
            }
            static class FirstStage extends ToppleStage {
                void matches(ToppleCase testCase) { testCase.verify("discount", 100); }
            }
            static class SecondStage extends ToppleStage {
                void matches(ToppleCase testCase) { testCase.verify("discount", 100); }
            }
        }
        """);
  }

  private void writePublicCasesForOverloadedAcceptanceMethods() throws Exception {
    Path cases = project.resolve("src/test/resources/topplecat/cases/overloaded.json");
    Files.createDirectories(cases.getParent());
    Files.writeString(
        cases,
        """
        [
          {"caseId":"overloaded-a","acId":"AC-A","inputs":{},"expected":{"discount":100}},
          {"caseId":"overloaded-b","acId":"AC-B","inputs":{},"expected":{"discount":100}}
        ]
        """);
  }

  private void writeSelectedSpecMutationFixture() throws Exception {
    Path production = project.resolve("src/main/java/example/CouponService.java");
    Files.createDirectories(production.getParent());
    Files.writeString(
        production,
        """
        package example;
        public final class CouponService {
            public static int discountedTotal(int subtotal) { return subtotal - 10; }
        }
        """);
    Path acceptance = project.resolve("src/test/java/example/ScopedMutationAcceptanceTest.java");
    Files.createDirectories(acceptance.getParent());
    Files.writeString(
        acceptance,
        """
        package example;
        import io.github.samzhu.topplecat.junit.ToppleAcceptanceTest;
        import io.github.samzhu.topplecat.junit.ToppleCase;
        import io.github.samzhu.topplecat.junit.ToppleScenario;
        import io.github.samzhu.topplecat.junit.ToppleStage;
        class ScopedMutationAcceptanceTest {
            @ToppleAcceptanceTest("AC-A")
            void weakAcceptance(ToppleCase testCase, ToppleScenario scenario, WeakStage coupon) {
                scenario.then(coupon).callsDiscountWithoutObservingIt(testCase);
            }
            @ToppleAcceptanceTest("AC-C")
            void detectingAcceptance(ToppleCase testCase, ToppleScenario scenario, DetectingStage coupon) {
                scenario.then(coupon).verifiesDiscount(testCase);
            }
            static class WeakStage extends ToppleStage {
                void callsDiscountWithoutObservingIt(ToppleCase testCase) {
                    CouponService.discountedTotal(110);
                    testCase.verify("discount", 100);
                }
            }
            static class DetectingStage extends ToppleStage {
                void verifiesDiscount(ToppleCase testCase) {
                    testCase.verify("discount", CouponService.discountedTotal(110));
                }
            }
        }
        """);
    Path unselected =
        project.resolve("src/test/java/example/UnselectedMutationAcceptanceTest.java");
    Files.writeString(
        unselected,
        """
        package example;
        import io.github.samzhu.topplecat.junit.ToppleAcceptanceTest;
        import io.github.samzhu.topplecat.junit.ToppleCase;
        import io.github.samzhu.topplecat.junit.ToppleScenario;
        import io.github.samzhu.topplecat.junit.ToppleStage;
        class UnselectedMutationAcceptanceTest {
            @ToppleAcceptanceTest("AC-B")
            void unselectedAcceptanceFailsIfRun(ToppleCase testCase, ToppleScenario scenario, UnselectedStage coupon) {
                scenario.then(coupon).failsIfRun();
            }
            static class UnselectedStage extends ToppleStage {
                void failsIfRun() { throw new AssertionError("AC-B must stay outside the selected delivery"); }
            }
        }
        """);
    Path cases = project.resolve("src/test/resources/topplecat/cases/scoped-mutation.json");
    Files.createDirectories(cases.getParent());
    Files.writeString(
        cases,
        """
        [
          {"caseId":"selected-weak","acId":"AC-A","inputs":{},"expected":{"discount":100}},
          {"caseId":"unselected-failing","acId":"AC-B","inputs":{},"expected":{"discount":100}},
          {"caseId":"selected-detecting","acId":"AC-C","inputs":{},"expected":{"discount":100}}
        ]
        """);
  }

  private void writePublicCasesForAAndB() throws Exception {
    Path cases = project.resolve("src/test/resources/topplecat/cases/coupon.json");
    Files.createDirectories(cases.getParent());
    Files.writeString(
        cases,
        """
        [
          {"caseId":"coupon-a","acId":"AC-A","inputs":{},"expected":{"discount":100}},
          {"caseId":"coupon-b","acId":"AC-B","inputs":{},"expected":{"discount":100}}
        ]
        """);
  }

  private void writeHiddenCase(String id, String acId, int discount) throws Exception {
    Path cases = project.resolve("src/hiddenTest/resources/topplecat/cases/coupon.json");
    Files.createDirectories(cases.getParent());
    Files.writeString(
        cases,
        "[{\"caseId\":\"%s\",\"acId\":\"%s\",\"inputs\":{},\"expected\":{\"discount\":%d}}]"
            .formatted(id, acId, discount));
  }

  private void writeHiddenCasesForAAndB() throws Exception {
    Path cases = project.resolve("src/hiddenTest/resources/topplecat/cases/scoped.json");
    Files.createDirectories(cases.getParent());
    Files.writeString(
        cases,
        """
        [
          {"caseId":"reviewer-a","acId":"AC-A","inputs":{},"expected":{"discount":100}},
          {"caseId":"reviewer-b","acId":"AC-B","inputs":{},"expected":{"discount":100}}
        ]
        """);
  }

  private void writeHiddenCustodyMarker() throws Exception {
    Path marker = project.resolve("src/hiddenTest/java/example/ReviewerSupport.java");
    Files.createDirectories(marker.getParent());
    Files.writeString(marker, "package example;\nfinal class ReviewerSupport {}\n");
  }

  private void writeHiddenCaseWithSecretInput(String id, String acId, int discount)
      throws Exception {
    Path cases = project.resolve("src/hiddenTest/resources/topplecat/cases/coupon.json");
    Files.createDirectories(cases.getParent());
    Files.writeString(
        cases,
        """
        [{"caseId":"%s","acId":"%s","inputs":{"reviewerSecret":"reviewer-only-secret"},"expected":{"discount":%d}}]
        """
            .formatted(id, acId, discount));
  }

  private void writeHiddenProperty(String acId) throws Exception {
    Path source = project.resolve("src/hiddenTest/java/example/HiddenCouponProperty.java");
    Files.createDirectories(source.getParent());
    Files.writeString(
        source,
        """
        package example;
        import io.github.samzhu.topplecat.junit.property.Generators;
        import io.github.samzhu.topplecat.junit.property.PropertyTrials;
        class HiddenCouponProperty {
            @io.github.samzhu.topplecat.junit.property.ToppleProperty("%s")
            void remainsBounded(PropertyTrials trials) {
                trials.forAll(Generators.integers(0, 5)).check(value -> {});
            }
        }
        """
            .formatted(acId));
  }

  private GradleRunner runner(String... arguments) {
    return GradleRunner.create()
        .withProjectDir(project.toFile())
        .withPluginClasspath()
        .withArguments(List.of(arguments));
  }

  private EvidenceVerdict gate(String name) throws Exception {
    return evidence().gates().stream()
        .filter(gate -> gate.name().equals(name))
        .findFirst()
        .orElseThrow()
        .verdict();
  }

  private void assertReportLanguage(String name, String language) throws Exception {
    String html =
        Files.readString(
            project.resolve("build/topplecat/reports").resolve(name).resolve("index.html"));
    assertTrue(html.contains("<html lang=\"" + language + "\">"));
  }

  private ToppleEvidence evidence() throws Exception {
    return ToppleEvidenceJson.read(
        Files.readString(project.resolve("build/topplecat/evidence.json")));
  }

  private static Path moduleJar(String module) {
    String version = System.getProperty("topplecat.project.version");
    if (version == null || version.isBlank()) {
      throw new IllegalStateException("Missing topplecat.project.version test system property.");
    }
    Path root = Path.of("").toAbsolutePath();
    while (root != null && !Files.isRegularFile(root.resolve("settings.gradle.kts")))
      root = root.getParent();
    if (root == null)
      throw new IllegalStateException("Cannot locate the ToppleCat repository root.");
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
