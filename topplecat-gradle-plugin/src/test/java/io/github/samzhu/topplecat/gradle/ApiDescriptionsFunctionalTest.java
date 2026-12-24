package io.github.samzhu.topplecat.gradle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.samzhu.topplecat.core.ContractIntegrityResultJson;
import io.github.samzhu.topplecat.core.EvidenceVerdict;
import io.github.samzhu.topplecat.core.Hashing;
import io.github.samzhu.topplecat.core.ToppleEvidenceJson;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.bytebuddy.ByteBuddy;
import org.gradle.testkit.runner.GradleRunner;
import org.gradle.testkit.runner.TaskOutcome;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class ApiDescriptionsFunctionalTest {
  private static final JsonMapper JSON = JsonMapper.builder().build();

  @TempDir Path project;

  @Test
  void verifyUsesTheExistingSpringRegistryWithoutStartingLazyControllersOrChangingTheSeal()
      throws Exception {
    writeProject();
    Files.writeString(
        project.resolve("build.gradle"),
        """

        dependencies {
            implementation 'org.springframework:spring-webmvc:7.1.0'
            implementation 'io.swagger.core.v3:swagger-annotations:3.0.0'
            testImplementation 'org.springframework:spring-test:7.1.0'
            testRuntimeOnly('org.apache.tomcat.embed:tomcat-embed-core:11.0.27') { transitive = false }
        }
        tasks.named('toppleCatVerificationTest') {
            systemProperty 'test.prefix', providers.gradleProperty('prefix').getOrElse('/tenant')
            systemProperty 'junit.jupiter.execution.parallel.enabled', 'true'
            systemProperty 'junit.jupiter.execution.parallel.mode.default', 'concurrent'
        }
        tasks.named('test') {
            useJUnitPlatform()
            doFirst { assert !classpath.files.any { it.name == 'topplecat-spring-mvc.jar' } }
        }
        """,
        java.nio.file.StandardOpenOption.APPEND);
    write(
        "src/main/java/example/Routes.java",
        """
        package example;
        import org.springframework.web.bind.annotation.*;
        import io.swagger.v3.oas.annotations.Operation;
        import io.swagger.v3.oas.annotations.media.Schema;
        @RestController
        class Routes {
          Routes() { throw new AssertionError("Do not instantiate the lazy controller"); }
          @GetMapping(path="/api/v1/me", produces="application/json")
          @Operation(summary="Current profile")
          Profile me() { throw new AssertionError("Do not call the controller"); }
          @GetMapping("/workspaces/{id}") String other() { return ""; }
        }
        record Profile(@Schema(description="Login name") String username) {}
        """);
    write(
        "src/test/java/example/Registry.java",
        """
        package example;
        import org.springframework.context.annotation.*;
        import org.springframework.beans.factory.FactoryBean;
        import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
        @Configuration(proxyBeanMethods=false)
        class Registry {
          static final ThreadLocal<Integer> lookups = new ThreadLocal<>();
          @Bean FactoryBean<String> unrelated() {
            return new FactoryBean<>() {
              public String getObject() { return "example"; }
              public Class<?> getObjectType() {
                if (lookups.get() != null) lookups.set(lookups.get() + 1);
                return String.class;
              }
            };
          }
          @Bean @Lazy Routes routes() { return new Routes(); }
          @Bean RequestMappingHandlerMapping requestMappingHandlerMapping() throws Exception {
            java.nio.file.Files.writeString(java.nio.file.Path.of("context-started"), "loaded");
            var mapping = new RequestMappingHandlerMapping();
            mapping.setPathPrefixes(java.util.Map.of(System.getProperty("test.prefix", "/tenant"), t -> true));
            return mapping;
          }
        }
        """);
    write(
        "src/test/java/example/AccountsAcceptanceTest.java",
        """
        package example;
        import io.github.samzhu.topplecat.junit.*;
        import java.util.Map;
        import org.junit.jupiter.api.*;
        import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
        @SpringJUnitConfig(Registry.class)
        class AccountsAcceptanceTest {
          @BeforeEach void begin() { Registry.lookups.set(0); }
          @AfterEach void end() {
            int count = Registry.lookups.get();
            Registry.lookups.remove();
            Assertions.assertEquals(0, count, "Unexpected FactoryBean type lookup");
          }
          @ToppleAcceptanceTest("AC-ACCOUNTS")
          void readsProfile(ToppleCase c, ToppleScenario scenario, ProfileStage profile) {
            scenario.given(profile).signedIn(c.input("username", String.class));
            scenario.when(profile).reads();
            scenario.then(profile).checks(c);
          }
          static class ProfileStage extends ToppleStage {
            String user;
            Profile response;
            void signedIn(String username) { user = username; }
            @Operation(id="profile", target="Accounts", method="GET",
                uri="/tenant/api/v1/me", expected="profile")
            void reads() { response = new Profile(user); }
            void checks(ToppleCase c) { c.verify("profile", Map.of("username", response.username())); }
          }
        }
        """);
    write(
        "src/test/resources/topplecat/cases/profile.json",
        """
        [
          {"caseId":"profile","acId":"AC-ACCOUNTS","inputs":{"username":"alice"},"expected":{"profile":{"username":"alice"}}},
          {"caseId":"second","acId":"AC-ACCOUNTS","inputs":{"username":"bob"},"expected":{"profile":{"username":"bob"}}}
        ]
        """);

    runner("toppleCatReview", "toppleCatSeal").build();
    assertFalse(Files.exists(project.resolve("context-started")));
    assertNull(reviewSummary());
    String seal = Files.readString(stateManifest());
    runner("test", "toppleCatVerify").build();
    assertTrue(Files.exists(project.resolve("context-started")));
    JsonNode rows =
        JSON.readTree(verificationData()).path("acceptanceConditions").get(0).path("cases");
    assertEquals(2, rows.size());
    for (JsonNode row : rows) {
      assertEquals("Current profile", summaryNote(row, "profile").path("text").asText());
      assertEquals(2, row.path("operationNotes").size());
      assertTrue(
          row.path("operationNotes")
              .valueStream()
              .anyMatch(note ->
                  note.path("kind").asText().equals("EXPECTED")
                      && note.path("text").asText().equals("Login name")));
    }
    assertFalse(
        Files.readString(project.resolve("build/topplecat/agent-feedback.json"))
            .contains("Current profile"));
    assertFalse(
        Files.readString(project.resolve("build/topplecat/evidence.json"))
            .contains("Current profile"));
    runner("toppleCatVerify", "-Pprefix=/other").build();
    assertNull(verificationSummary());
    Path routes = project.resolve("src/main/java/example/Routes.java");
    Files.writeString(routes, Files.readString(routes).replace("/workspaces/{id}", "/api/v1/{id}"));
    runner("toppleCatVerify").build();
    for (var row :
        JSON.readTree(verificationData()).path("acceptanceConditions").get(0).path("cases")) {
      assertEquals("PASS", row.path("status").asText());
      assertEquals(0, row.path("operationNotes").size());
    }
    assertEquals(seal, Files.readString(stateManifest()));
  }

  @Test
  void reviewAndVerificationRebuildNotesFromCurrentInputsWithoutRunningAnApplication()
      throws Exception {
    writeProject();
    writeApi("查詢自己的身分");
    writeAcceptance();
    writeCase();

    var check = runner("toppleCatCheck").build();
    var review = runner("toppleCatReview").build();
    assertNull(check.task(":test"));
    assertNull(review.task(":test"));
    assertEquals(TaskOutcome.SUCCESS, check.task(":compileJava").getOutcome());
    assertTrue(review.task(":processResources") != null);
    assertTrue(review.task(":processTestResources") != null);
    assertEquals(TaskOutcome.UP_TO_DATE, review.task(":compileJava").getOutcome());
    assertEquals("查詢自己的身分", reviewText());
    assertEquals("OPENAPI", reviewSummary().path("origin").asText());
    assertEquals("profile", reviewSummary().path("operationId").asText());

    runner("toppleCatSeal").build();
    String approval = Files.readString(stateManifest());
    var verify = runner("toppleCatVerify").build();
    assertEquals(TaskOutcome.SUCCESS, verify.task(":toppleCatVerify").getOutcome());
    assertEquals(TaskOutcome.SUCCESS, verify.task(":toppleCatVerificationTest").getOutcome());
    assertNull(verify.task(":test"));
    assertEquals("查詢自己的身分", verificationText());
    assertEquals("OPENAPI", verificationSummary().path("origin").asText());
    assertEquals("profile", verificationSummary().path("operationId").asText());
    assertEquals(approval, Files.readString(stateManifest()));
    assertFalse(
        Files.readString(project.resolve("build/topplecat/agent-feedback.json"))
            .contains("查詢自己的身分"));

    byte[] originalRoutesClass = Files.readAllBytes(routeClass());
    Path routesSource = project.resolve("src/main/java/example/Routes.java");
    String originalRoutesSource = Files.readString(routesSource);
    String updatedRoutesSource = originalRoutesSource.replace("查詢自己的身分", "查詢目前使用者");
    assertEquals(
        "查詢自己的身分".getBytes(StandardCharsets.UTF_8).length,
        "查詢目前使用者".getBytes(StandardCharsets.UTF_8).length);
    writeRoute("查詢目前使用者");
    assertEquals(updatedRoutesSource, Files.readString(routesSource));
    assertEquals(originalRoutesSource.length(), updatedRoutesSource.length());
    var updatedReview = runner("toppleCatReview").build();
    TaskOutcome updatedCompileOutcome = updatedReview.task(":compileJava").getOutcome();
    assertEquals(
        TaskOutcome.SUCCESS,
        updatedCompileOutcome,
        "The same-length source edit must recompile Routes.java");
    assertEquals("查詢目前使用者", reviewText());
    assertFalse(reviewText().contains("查詢自己的身分"));
    byte[] updatedRoutesClass = Files.readAllBytes(routeClass());
    assertFalse(java.util.Arrays.equals(originalRoutesClass, updatedRoutesClass));
    assertTrue(contains(updatedRoutesClass, "查詢目前使用者"));
    assertFalse(contains(updatedRoutesClass, "查詢自己的身分"));
    assertEquals("OPENAPI", reviewSummary().path("origin").asText());
    var updatedVerify = runner("toppleCatVerify").build();
    assertEquals(TaskOutcome.UP_TO_DATE, updatedVerify.task(":compileJava").getOutcome());
    assertEquals(TaskOutcome.SUCCESS, updatedVerify.task(":toppleCatVerify").getOutcome());
    assertEquals("查詢目前使用者", verificationText());
    assertEquals("OPENAPI", verificationSummary().path("origin").asText());
    assertEquals(approval, Files.readString(stateManifest()));
    String agentFeedback = Files.readString(project.resolve("build/topplecat/agent-feedback.json"));
    assertFalse(agentFeedback.contains("查詢自己的身分"));
    assertFalse(agentFeedback.contains("查詢目前使用者"));
    assertTrue(java.util.Arrays.equals(updatedRoutesClass, Files.readAllBytes(routeClass())));

    writeRoute(null);
    assertFalse(Files.readString(routesSource).contains("查詢目前使用者"));
    var summaryRemovedReview = runner("toppleCatReview").build();
    TaskOutcome removalCompileOutcome = summaryRemovedReview.task(":compileJava").getOutcome();
    assertEquals(
        TaskOutcome.SUCCESS,
        removalCompileOutcome,
        "Removing the summary must recompile Routes.java");
    byte[] removedRoutesClass = Files.readAllBytes(routeClass());
    assertFalse(
        java.util.Arrays.equals(updatedRoutesClass, removedRoutesClass),
        "Removing the summary must change Routes.class; compileJava=" + removalCompileOutcome);
    assertFalse(contains(removedRoutesClass, "查詢目前使用者"));
    assertNull(reviewSummary());
    assertEquals(approval, Files.readString(stateManifest()));
  }

  @Test
  void reviewUsesCompiledDeclarationsBeforeImplementationButVerifyOnlyUsesControllers()
      throws Exception {
    writeProject();
    writeApiWithoutTitle();
    Files.delete(project.resolve("src/main/java/example/Routes.java"));
    Files.writeString(
        project.resolve("build.gradle"),
        "\nsourceSets.main.java.srcDir('build/generated/openapi')\n",
        java.nio.file.StandardOpenOption.APPEND);
    String api = "build/generated/openapi/example/ProfileApi.java";
    String declaration =
        """
        package example;
        import org.springframework.web.bind.annotation.*;
        public interface ProfileApi {
          @GetMapping("/api/v1/me")
          @io.swagger.v3.oas.annotations.Operation(summary="讀取個人資料")
          Profile me(@RequestParam("username") String username);
        }
        """;
    write(api, declaration);
    writeAcceptance();
    writeCase();

    var preview = runner("toppleCatReview").build();
    assertNull(preview.task(":test"));
    assertNull(preview.task(":toppleCatVerificationTest"));
    assertEquals("讀取個人資料", reviewText());
    assertEquals("ProfileApi#me", reviewSummary().path("interfaceMethod").asText());
    assertTrue(reviewData().contains("登入帳號"));
    Path definition = project.resolve("build/topplecat/contract-definition.json");
    String original = Files.readString(definition);
    runner("toppleCatSeal").build();
    String seal = Files.readString(stateManifest());
    write(api, declaration.replace("讀取個人資料", "讀取帳號資料"));
    runner("toppleCatReview").build();
    assertEquals("讀取帳號資料", reviewText());
    assertEquals(original, Files.readString(definition));
    runner("toppleCatVerify").build();
    assertNull(verificationSummary());
    for (String file :
        List.of(
            verificationData(),
            Files.readString(project.resolve("build/topplecat/evidence.json")),
            Files.readString(project.resolve("build/topplecat/agent-feedback.json")))) {
      assertFalse(file.contains("ProfileApi"));
      assertFalse(file.contains("讀取帳號資料"));
    }

    write(
        "src/main/java/example/Routes.java",
        """
        package example;
        @org.springframework.web.bind.annotation.RestController
        class Routes implements ProfileApi {
          Routes() { throw new AssertionError("do not instantiate"); }
          public Profile me(String username) { throw new AssertionError("do not invoke"); }
        }
        """);
    runner("toppleCatReview").build();
    assertEquals("讀取帳號資料", reviewText());
    assertFalse(reviewSummary().has("interfaceMethod"));
    assertEquals(original, Files.readString(definition));
    runner("toppleCatVerify").build();
    assertEquals("讀取帳號資料", verificationText());
    assertFalse(verificationSummary().has("interfaceMethod"));
    assertEquals(seal, Files.readString(stateManifest()));
  }

  @Test
  void selectedReviewKeepsOtherPublicTargetsVisibleWhenResolvingAmbiguity() throws Exception {
    writeProject();
    writeApiWithoutTitle();
    writeAcceptanceWithTwoTargets();
    writeCase();

    var review =
        runner("toppleCatReview", "--test-class", "example.AccountsAcceptanceTest").build();

    assertNull(review.task(":test"));
    assertTrue(reviewData().contains("AC-ACCOUNTS"));
    assertFalse(reviewData().contains("AC-BILLING"));
    assertFalse(reviewData().contains("查詢自己的身分"));
  }

  @Test
  void multiClassReviewKeepsRepeatedOperationNamesOnTheirAcceptancePages() throws Exception {
    writeProject();
    writeApi("查詢帳戶資料");
    write(
        "src/main/java/example/SettingsRoutes.java",
        """
        package example;
        import org.springframework.web.bind.annotation.*;
        import io.swagger.v3.oas.annotations.Operation;
        import io.swagger.v3.oas.annotations.media.Schema;
        @RestController @RequestMapping("/api/v1") class SettingsRoutes {
          @GetMapping(path="/settings", produces="application/json")
          @Operation(summary="查詢帳戶設定")
          Profile settings(@RequestParam("username") @Schema(description="設定擁有者") String username) { return null; }
        }
        """);
    writeAcceptance();
    write(
        "src/test/java/example/BillingAcceptanceTest.java",
        acceptance("Billing", "AC-BILLING", "Accounts", "/api/v1/settings"));
    writeCase();
    write(
        "src/test/resources/topplecat/cases/billing.json",
        "[{\"caseId\":\"billing\",\"acId\":\"AC-BILLING\","
            + "\"inputs\":{\"username\":\"alice\"},"
            + "\"expected\":{\"profile\":{\"username\":\"alice\"}}}]\n");

    var review = runner("toppleCatReview").build();

    assertNull(review.task(":test"));
    JsonNode accounts = JSON.readTree(reviewDataForClass("example.AccountsAcceptanceTest"));
    JsonNode billingPage = JSON.readTree(reviewDataForClass("example.BillingAcceptanceTest"));
    JsonNode accountCondition = accounts.path("view").path("acceptanceConditions").get(0);
    JsonNode billingCondition = billingPage.path("view").path("acceptanceConditions").get(0);
    assertEquals("AC-ACCOUNTS", accountCondition.path("acId").asText());
    assertEquals("AC-BILLING", billingCondition.path("acId").asText());
    JsonNode accountNote =
        summaryNote(caseById(accountCondition.path("cases"), "profile"), "profile");
    JsonNode billingNote =
        summaryNote(caseById(billingCondition.path("cases"), "billing"), "profile");
    assertEquals("profile", accountNote.path("operationId").asText());
    assertEquals("查詢帳戶資料", accountNote.path("text").asText());
    assertEquals("profile", billingNote.path("operationId").asText());
    assertEquals("查詢帳戶設定", billingNote.path("text").asText());
    assertFalse(accounts.toString().contains("AC-BILLING"));
    assertFalse(billingPage.toString().contains("AC-ACCOUNTS"));
    assertFalse(accounts.toString().contains("查詢帳戶設定"));
    assertFalse(billingPage.toString().contains("查詢帳戶資料"));
  }

  @Test
  void selectedRestReviewInMixedProjectDoesNotResolveGraphQlRuntime() throws Exception {
    writeProject();
    writeApi("查詢自己的身分");
    writeAcceptanceWithTwoTargets();
    writeCase();
    Path billing = project.resolve("src/test/java/example/BillingAcceptanceTest.java");
    Files.writeString(
        billing,
        Files.readString(billing)
            .replace("method=\"GET\", uri=\"/api/v1/me\"", "method=\"POST\", uri=\"/graphql\""));
    write(
        "src/test/java/example/OrdinaryTest.java",
        "package example; class OrdinaryTest { @org.junit.jupiter.api.Test void ordinary() {} }\n");
    Files.writeString(
        project.resolve("build.gradle"),
        "\ndependencies { testRuntimeOnly 'missing.optional:graphql-java:1.0' }\n"
            + "toppleCat { hiddenTests { enabled.set(true) } }\n",
        java.nio.file.StandardOpenOption.APPEND);

    var review =
        runner("toppleCatReview", "--test-class", "example.AccountsAcceptanceTest").build();

    assertNull(review.task(":test"));
    assertTrue(reviewText().equals("查詢自己的身分"));
    assertFalse(reviewData().contains("AC-BILLING"));
  }

  @Test
  void reviewWithoutOperationsDoesNotResolveOptionalApiInputs() throws Exception {
    writeProject();
    writePlainAcceptance();
    write(
        "src/test/resources/topplecat/cases/plain.json",
        "[{\"caseId\":\"plain\",\"acId\":\"AC-PLAIN\",\"inputs\":{},\"expected\":{\"check\":{\"value\":1}}}]\n");
    write("src/main/resources/graphql/unrelated.graphqls", "this is not a schema\n");
    Files.writeString(
        project.resolve("build.gradle"),
        "\ndependencies { testRuntimeOnly 'missing.optional:graphql-java:1.0' }\n",
        java.nio.file.StandardOpenOption.APPEND);

    var review = runner("toppleCatReview").build();

    assertNull(review.task(":test"));
    assertTrue(reviewData().contains("AC-PLAIN"));
  }

  @Test
  void mainSchemasIncludeOnlySpringGraphQlSchemaDirectoryAndSuffixes() throws Exception {
    writeProject();
    writePlainAcceptance();
    write(
        "src/test/resources/topplecat/cases/plain.json",
        "[{\"caseId\":\"plain\",\"acId\":\"AC-PLAIN\",\"inputs\":{},\"expected\":{\"check\":{\"value\":1}}}]\n");
    write("src/main/resources/graphql/schema.graphqls", "type Query { value: String }\n");
    write("src/main/resources/graphql/nested/custom.gqls", "type Query { value: String }\n");
    write("src/main/resources/graphql/unrelated.graphql", "not a supported schema suffix\n");
    write("src/main/resources/graphql-documents/unrelated.graphql", "not a schema\n");
    write("src/main/resources/docs/Other.graphqls", "not a schema location\n");
    Files.writeString(
        project.resolve("build.gradle"),
        """
        tasks.named('toppleCatReview') {
            doLast {
                println('API_SCHEMA_INPUTS=' + approvalSchemaFiles.files.collect { it.name }.sort().join(','))
            }
        }
        """,
        java.nio.file.StandardOpenOption.APPEND);

    var review = runner("toppleCatReview").build();

    assertTrue(review.getOutput().contains("API_SCHEMA_INPUTS=custom.gqls,schema.graphqls"));
    assertFalse(review.getOutput().contains("Other.graphqls"));
    assertFalse(review.getOutput().contains("unrelated.graphql"));
  }

  @Test
  void reviewOmitsOptionalDescriptionsWhenPublicJavaChangedAfterCheck() throws Exception {
    writeProject();
    writeApi("查詢自己的身分");
    writeAcceptance();
    writeCase();
    Path acceptance = project.resolve("src/test/java/example/AccountsAcceptanceTest.java");
    Files.writeString(
        project.resolve("build.gradle"),
        """
        tasks.register('editAfterCheck') {
            dependsOn('toppleCatCheck')
            doLast { file('src/test/java/example/AccountsAcceptanceTest.java').text += '\\n' }
        }
        tasks.named('toppleCatReview') { dependsOn('editAfterCheck') }
        """,
        java.nio.file.StandardOpenOption.APPEND);

    var review = runner("toppleCatReview").build();

    assertNull(review.task(":test"));
    assertTrue(Files.exists(acceptance));
    assertTrue(reviewData().contains("AC-ACCOUNTS"));
    assertFalse(reviewData().contains("查詢自己的身分"));
  }

  @Test
  void modifiedCheckedQueryStopsVerifyAndSuppressesAllOptionalNotes() throws Exception {
    writeProject();
    writeApi("查詢自己的身分");
    writeAcceptanceWithQueryReference();
    writeQueryCase();
    Path query = project.resolve("src/test/resources/graphql-documents/Current.graphql");
    Files.createDirectories(query.getParent());
    Files.writeString(query, "query Current { currentUser { id } }\n");

    runner("toppleCatCheck").build();
    runner("toppleCatReview").build();
    runner("toppleCatSeal").build();
    Files.writeString(query, "query Current { currentUser { role } }\n");

    var verify = runner("toppleCatVerify").buildAndFail();
    assertTrue(verify.getOutput().contains("ToppleCat verification verdict is FAIL"));
    var evidence =
        ToppleEvidenceJson.read(Files.readString(project.resolve("build/topplecat/evidence.json")));
    assertEquals(
        EvidenceVerdict.FAIL,
        evidence.gates().stream()
            .filter(gate -> gate.name().equals("CONTRACT_INTEGRITY"))
            .findFirst()
            .orElseThrow()
            .verdict());
    assertFalse(verificationData().contains("查詢自己的身分"));
    assertFalse(
        Files.readString(project.resolve("build/topplecat/agent-feedback.json"))
            .contains("查詢自己的身分"));
  }

  @Test
  void reportsDirectQueryFilesWithoutSchemaAndLeavesHelperStepUnconfirmed() throws Exception {
    writeProject();
    writeApi(null);
    writeAcceptanceWithQueryReference();
    Path acceptance = project.resolve("src/test/java/example/AccountsAcceptanceTest.java");
    String source =
        Files.readString(acceptance)
            .replace(
                "client.documentName(\"Current\");",
                "client.documentName(\"Current\"); client.documentName(\"Create\"); "
                    + "client.documentName(System.getProperty(\"query.name\"));")
            .replace(
                "void checks(ToppleCase c)",
                "@Operation(id=\"helper-query\", target=\"Workspace\", method=\"POST\","
                    + " uri=\"/graphql\", expected=\"helper\")\n"
                    + "    void helper() { GraphQlClient client = name -> name;"
                    + " client.documentName(System.getProperty(\"query.name\")); }\n"
                    + "    void checks(ToppleCase c)")
            .replace(
                "scenario.when(profile).query();",
                "scenario.when(profile).query();\n    scenario.when(profile).helper();")
            .replace(
                "c.verify(\"query\", \"query\");",
                "GraphQlClient client = name -> name; client.documentName(\"Local\"); "
                    + "c.verify(\"query\", \"query\"); c.verify(\"helper\", \"helper\");");
    Files.writeString(acceptance, source);
    write(
        "src/test/resources/topplecat/cases/profile.json",
        "[{\"caseId\":\"profile\",\"acId\":\"AC-ACCOUNTS\",\"inputs\":{\"username\":\"alice\"},\"expected\":{\"profile\":{\"username\":\"alice\"},\"query\":\"query\",\"helper\":\"helper\"}}]\n");
    write("src/test/resources/graphql-documents/Create.graphql", "query Create { create }\n");
    write("src/test/resources/graphql-documents/Local.graphql", "query Local { local }\n");

    runner("toppleCatCheck").build();
    runner("toppleCatReview").build();
    JsonNode reviewQueries =
        acceptanceCondition(
                JSON.readTree(reviewData()).path("view").path("acceptanceConditions"),
                "AC-ACCOUNTS")
            .path("queryFiles");
    assertEquals(
        List.of("Current.graphql", "Create.graphql", "Local.graphql"),
        filenames(reviewQueries),
        reviewQueries.toString());
    assertEquals(List.of(1), integers(reviewQueries.path("files").get(0).path("stepPositions")));
    assertEquals(List.of(1), integers(reviewQueries.path("files").get(1).path("stepPositions")));
    assertEquals(List.of(3), integers(reviewQueries.path("files").get(2).path("stepPositions")));
    assertEquals(List.of(1, 2), integers(reviewQueries.path("unconfirmedStepPositions")));
    assertFalse(Files.exists(project.resolve("src/main/resources/graphql")));

    runner("toppleCatSeal").build();
    runner("toppleCatVerify").build();
    JsonNode verifyQueries =
        acceptanceCondition(
                JSON.readTree(verificationData()).path("acceptanceConditions"), "AC-ACCOUNTS")
            .path("queryFiles");
    assertEquals(
        List.of("Current.graphql", "Create.graphql", "Local.graphql"), filenames(verifyQueries));
    assertEquals(List.of(1, 2), integers(verifyQueries.path("unconfirmedStepPositions")));
    assertEquals(List.of("files", "unconfirmedStepPositions"), fieldNames(verifyQueries));
  }

  @Test
  void selectedTestDocumentWorksWithoutSpringAndDeletionStopsBeforeJUnit() throws Exception {
    writeProject();
    writeDocumentSelection("\"Current\"");
    String resource = "src/test/resources/graphql-documents/Current.gql";
    write(resource, "query Current { currentUser { id } }\n# document-body-marker\n");
    write("src/main/resources/graphql/Current.gql", "query Wrong { wrong }\n");

    var review = runner("toppleCatReview").build();
    assertNull(review.task(":test"));
    JsonNode references = selectedQueryFiles();
    assertEquals(List.of("Current.gql"), filenames(references));
    assertEquals(List.of(0), integers(references.path("files").get(0).path("stepPositions")));
    assertFalse(reviewData().contains("document-body-marker"));

    runner("toppleCatSeal").build();
    runner("toppleCatVerify").build();
    JsonNode verified =
        acceptanceCondition(
                JSON.readTree(verificationData()).path("acceptanceConditions"), "AC-READ")
            .path("queryFiles");
    assertEquals(references, verified);
    assertFalse(verificationData().contains("document-body-marker"));

    Files.delete(project.resolve(resource));
    var verify = runner("toppleCatVerify").buildAndFail();
    assertEquals(TaskOutcome.SKIPPED, verify.task(":toppleCatVerificationTest").getOutcome());
    var evidence =
        ToppleEvidenceJson.read(Files.readString(project.resolve("build/topplecat/evidence.json")));
    assertEquals(
        EvidenceVerdict.FAIL,
        evidence.gates().stream()
            .filter(gate -> gate.name().equals("CONTRACT_INTEGRITY"))
            .findFirst()
            .orElseThrow()
            .verdict());
    Path archive = project.resolve("build/topplecat/runs").resolve(evidence.runId());
    var integrity =
        ContractIntegrityResultJson.read(
            Files.readString(archive.resolve("contract-integrity.json")));
    assertEquals(List.of(resource), integrity.removedPaths());
    assertFalse(
        Files.readString(project.resolve("build/topplecat/agent-feedback.json"))
            .contains("document-body-marker"));
  }

  @Test
  void explicitSelectionRequiresAConstantAndAPublicTestSourceBeforeSealing() throws Exception {
    writeProject();
    writeDocumentSelection("\"Current\"");
    String filename = "graphql-documents/Current.graphql";
    String document = "query Current { currentUser { id } }\n";
    write("src/main/resources/" + filename, document);
    runner("toppleCatReview").build();
    assertEquals(List.of(0), integers(selectedQueryFiles().path("unconfirmedStepPositions")));
    var missing = runner("toppleCatSeal").buildAndFail();
    assertTrue(missing.getOutput().contains("src/test/resources/graphql-documents/"));

    Files.delete(project.resolve("src/main/resources/" + filename));
    write("src/test/resources/" + filename, document);
    writeDocumentSelection("System.getProperty(\"document\", \"Current\")");
    runner("toppleCatReview").build();
    assertEquals(List.of(0), integers(selectedQueryFiles().path("unconfirmedStepPositions")));
    var dynamic = runner("toppleCatSeal").buildAndFail();
    assertTrue(dynamic.getOutput().contains("constant name"));

    writeDocumentSelection("\"Current\"");
    Files.write(project.resolve("src/test/resources/" + filename), new byte[] {-1});
    var malformed = runner("toppleCatSeal").buildAndFail();
    assertTrue(malformed.getOutput().contains("UTF-8"));
  }

  private JsonNode selectedQueryFiles() throws Exception {
    return acceptanceCondition(
            JSON.readTree(reviewData()).path("view").path("acceptanceConditions"), "AC-READ")
        .path("queryFiles");
  }

  private void writeDocumentSelection(String selector) throws Exception {
    write(
        "src/test/java/example/ReadAcceptanceTest.java",
        """
        package example;
        import io.github.samzhu.topplecat.junit.*;
        class ReadAcceptanceTest {
          @ToppleAcceptanceTest("AC-READ")
          void reads(ToppleCase c, ToppleScenario scenario, ReadStage stage) {
            scenario.when(stage).read();
            scenario.then(stage).check(c);
          }
          static class ReadStage extends ToppleStage {
            private String query;
            @Operation(id="read", target="Workspace", method="POST", uri="/graphql",
                contentType="application/json", expected="read")
            void read() { query = ToppleGraphQl.document(%s); }
            void check(ToppleCase c) { c.verify("read", query.startsWith("query Current")); }
          }
        }
        """
            .formatted(selector));
    write(
        "src/test/resources/topplecat/cases/read.json",
        """
        [{"caseId":"current","acId":"AC-READ","inputs":{},"expected":{"read":true}}]
        """);
  }

  private void writeProject() throws Exception {
    TestKitProject.initialize(project, "api-notes-consumer");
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
            propertyBasedTesting { enabled.set(false) }
            mutationTesting { enabled.set(false) }
        }
        """
            .formatted(
                moduleJar("topplecat-junit"),
                moduleJar("topplecat-core"),
                libraryJar(ByteBuddy.class)));
  }

  private void writeApi(String summary) throws Exception {
    write(
        "src/main/java/io/swagger/v3/oas/annotations/Operation.java",
        """
        package io.swagger.v3.oas.annotations;
        import java.lang.annotation.*;
        @Retention(RetentionPolicy.RUNTIME) @Target({ElementType.METHOD,ElementType.TYPE})
        public @interface Operation { String summary() default \"\"; boolean hidden() default false; }
        """);
    write(
        "src/main/java/io/swagger/v3/oas/annotations/info/Info.java",
        """
        package io.swagger.v3.oas.annotations.info;
        import java.lang.annotation.*;
        @Retention(RetentionPolicy.RUNTIME) @Target({}) public @interface Info { String title() default \"\"; }
        """);
    write(
        "src/main/java/io/swagger/v3/oas/annotations/OpenAPIDefinition.java",
        """
        package io.swagger.v3.oas.annotations;
        import java.lang.annotation.*;
        import io.swagger.v3.oas.annotations.info.Info;
        @Retention(RetentionPolicy.RUNTIME) @Target(ElementType.TYPE)
        public @interface OpenAPIDefinition { Info info() default @Info; }
        """);
    write(
        "src/main/java/io/swagger/v3/oas/annotations/media/Schema.java",
        """
        package io.swagger.v3.oas.annotations.media;
        import java.lang.annotation.*;
        @Retention(RetentionPolicy.RUNTIME)
        @Target({ElementType.FIELD,ElementType.RECORD_COMPONENT,ElementType.PARAMETER,ElementType.METHOD})
        public @interface Schema { String description() default \"\"; String name() default \"\"; String example() default \"\"; boolean hidden() default false; }
        """);
    write(
        "src/main/java/org/springframework/web/bind/annotation/RequestMethod.java",
        """
        package org.springframework.web.bind.annotation;
        public enum RequestMethod { GET, POST }
        """);
    write(
        "src/main/java/org/springframework/web/bind/annotation/RequestMapping.java",
        mapping("RequestMapping", "{ElementType.TYPE,ElementType.METHOD}"));
    write(
        "src/main/java/org/springframework/web/bind/annotation/GetMapping.java",
        mapping("GetMapping", "ElementType.METHOD"));
    write(
        "src/main/java/org/springframework/web/bind/annotation/RestController.java",
        """
        package org.springframework.web.bind.annotation;
        import java.lang.annotation.*;
        @Retention(RetentionPolicy.RUNTIME) @Target(ElementType.TYPE) public @interface RestController {}
        """);
    write(
        "src/main/java/org/springframework/web/bind/annotation/RequestParam.java",
        """
        package org.springframework.web.bind.annotation;
        import java.lang.annotation.*;
        @Retention(RetentionPolicy.RUNTIME) @Target(ElementType.PARAMETER)
        public @interface RequestParam { String name() default \"\"; String value() default \"\"; }
        """);
    write(
        "src/main/java/example/Profile.java",
        """
        package example;
        import io.swagger.v3.oas.annotations.media.Schema;
        record Profile(@Schema(description=\"登入帳號\") String username) {}
        """);
    writeRoute(summary);
  }

  private void writeRoute(String summary) throws Exception {
    String title =
        "@io.swagger.v3.oas.annotations.OpenAPIDefinition(info=@io.swagger.v3.oas.annotations.info.Info(title=\"Accounts\"))";
    String description =
        summary == null
            ? ""
            : "@io.swagger.v3.oas.annotations.Operation(summary=\"" + summary + "\")";
    write(
        "src/main/java/example/Routes.java",
        """
        package example;
        import org.springframework.web.bind.annotation.*;
        import io.swagger.v3.oas.annotations.media.Schema;
        %s
        @RestController @RequestMapping("/api/v1") class Routes {
          @GetMapping(path="/me", produces="application/json") %s
          Profile me(@RequestParam("username") @Schema(description="登入帳號") String username) { return null; }
        }
        """
            .formatted(title, description));
  }

  private void writeApiWithoutTitle() throws Exception {
    writeApi("查詢自己的身分");
    Path route = project.resolve("src/main/java/example/Routes.java");
    Files.writeString(
        route,
        Files.readString(route)
            .replace(
                "@io.swagger.v3.oas.annotations.OpenAPIDefinition(info=@io.swagger.v3.oas.annotations.info.Info(title=\"Accounts\"))",
                ""));
  }

  private void writeAcceptance() throws Exception {
    write(
        "src/test/java/example/AccountsAcceptanceTest.java",
        acceptance("Accounts", "AC-ACCOUNTS", "Accounts", "/api/v1/me"));
  }

  private void writePlainAcceptance() throws Exception {
    write(
        "src/test/java/example/NoOperationAcceptanceTest.java",
        """
        package example;
        import io.github.samzhu.topplecat.junit.ToppleAcceptanceTest;
        import io.github.samzhu.topplecat.junit.ToppleCase;
        import io.github.samzhu.topplecat.junit.ToppleScenario;
        import io.github.samzhu.topplecat.junit.ToppleStage;
        import java.util.Map;
        class NoOperationAcceptanceTest {
          @ToppleAcceptanceTest("AC-PLAIN")
          void plain(ToppleCase c, ToppleScenario scenario, PlainStage stage) { scenario.then(stage).checks(c); }
          static class PlainStage extends ToppleStage {
            void checks(ToppleCase c) { c.verify("check", Map.of("value", 1)); }
          }
        }
        """);
  }

  private void writeAcceptanceWithTwoTargets() throws Exception {
    writeAcceptance();
    write(
        "src/test/java/example/BillingAcceptanceTest.java",
        acceptance("Billing", "AC-BILLING", "Billing", "/api/v1/me"));
  }

  private String acceptance(String acceptanceClass, String acId, String target, String uri) {
    return """
    package example;
    import io.github.samzhu.topplecat.junit.Operation;
    import io.github.samzhu.topplecat.junit.OperationInput;
    import io.github.samzhu.topplecat.junit.ToppleAcceptanceTest;
    import io.github.samzhu.topplecat.junit.ToppleCase;
    import io.github.samzhu.topplecat.junit.ToppleScenario;
    import io.github.samzhu.topplecat.junit.ToppleStage;
    import java.util.Map;
    class %sAcceptanceTest {
      @ToppleAcceptanceTest("%s")
      void readsProfile(ToppleCase c, ToppleScenario scenario, ProfileStage profile) {
        scenario.when(profile).reads(c.input("username", String.class));
        scenario.then(profile).checks(c);
      }
      static class ProfileStage extends ToppleStage {
        @Operation(id="profile", target="%s", method="GET", uri="%s", expected="profile")
        void reads(@OperationInput(name="username", in=OperationInput.In.QUERY) String username) {}
        void checks(ToppleCase c) { c.verify("profile", Map.of("username", "alice")); }
      }
    }
    """
        .formatted(acceptanceClass, acId, target, uri);
  }

  private void writeAcceptanceWithQueryReference() throws Exception {
    writeAcceptance();
    write(
        "src/test/java/org/springframework/graphql/client/GraphQlClient.java",
        """
        package org.springframework.graphql.client;
        public interface GraphQlClient { String documentName(String name); }
        """);
    Path source = project.resolve("src/test/java/example/AccountsAcceptanceTest.java");
    Files.writeString(
        project.resolve("src/test/java/example/AccountsAcceptanceTest.java"),
        Files.readString(source)
            .replace(
                "void checks(ToppleCase c) { c.verify(\"profile\", Map.of(\"username\","
                    + " \"alice\")); }",
                "@Operation(id=\"query\", target=\"Workspace\", method=\"POST\", uri=\"/graphql\","
                    + " contentType=\"application/json\", expected=\"query\")\n"
                    + "void query() { GraphQlClient client = name -> name;"
                    + " client.documentName(\"Current\"); }\n"
                    + "void checks(ToppleCase c) { c.verify(\"profile\", Map.of(\"username\","
                    + " \"alice\")); c.verify(\"query\", \"query\"); }")
            .replace(
                "import java.util.Map;",
                "import java.util.Map;\nimport org.springframework.graphql.client.GraphQlClient;")
            .replace(
                "scenario.then(profile).checks(c);",
                "scenario.when(profile).query();\n    scenario.then(profile).checks(c);"));
    write(
        "src/test/resources/graphql-documents/Current.graphql",
        "query Current { currentUser { id } }\n");
  }

  private void writeCase() throws Exception {
    write(
        "src/test/resources/topplecat/cases/profile.json",
        "[{\"caseId\":\"profile\",\"acId\":\"AC-ACCOUNTS\",\"inputs\":{\"username\":\"alice\"},\"expected\":{\"profile\":{\"username\":\"alice\"}}}]\n");
  }

  private void writeQueryCase() throws Exception {
    write(
        "src/test/resources/topplecat/cases/profile.json",
        "[{\"caseId\":\"profile\",\"acId\":\"AC-ACCOUNTS\",\"inputs\":{\"username\":\"alice\"},\"expected\":{\"profile\":{\"username\":\"alice\"},\"query\":\"query\"}}]\n");
  }

  private void write(String relative, String contents) throws Exception {
    Path file = project.resolve(relative);
    Files.createDirectories(file.getParent());
    Files.writeString(file, contents);
  }

  private String reviewText() throws Exception {
    return reviewSummary().path("text").asText();
  }

  private JsonNode reviewSummary() throws Exception {
    JsonNode review = JSON.readTree(reviewData());
    JsonNode condition =
        acceptanceCondition(review.path("view").path("acceptanceConditions"), "AC-ACCOUNTS");
    return summaryNote(caseById(condition.path("cases"), "profile"), "profile");
  }

  private JsonNode verificationSummary() throws Exception {
    JsonNode report = JSON.readTree(verificationData());
    JsonNode condition = acceptanceCondition(report.path("acceptanceConditions"), "AC-ACCOUNTS");
    return summaryNote(caseById(condition.path("cases"), "profile"), "profile");
  }

  private JsonNode acceptanceCondition(JsonNode conditions, String acId) {
    for (JsonNode condition : conditions) {
      if (condition.path("acId").asText().equals(acId)) return condition;
    }
    throw new AssertionError("Missing acceptance condition " + acId);
  }

  private JsonNode caseById(JsonNode cases, String caseId) {
    for (JsonNode reportCase : cases) {
      if (reportCase.path("caseId").asText().equals(caseId)) return reportCase;
    }
    throw new AssertionError("Missing case " + caseId);
  }

  private JsonNode summaryNote(JsonNode reportCase, String operationId) {
    for (JsonNode note : reportCase.path("operationNotes")) {
      if (note.path("kind").asText().equals("SUMMARY")
          && note.path("operationId").asText().equals(operationId)) return note;
    }
    return null;
  }

  private String reviewData() throws Exception {
    Path root = project.resolve("build/topplecat/reports/review/classes");
    try (var pages = Files.list(root)) {
      return Files.readString(
          pages.filter(Files::isDirectory).findFirst().orElseThrow().resolve("data.json"));
    }
  }

  private String reviewDataForClass(String className) throws Exception {
    String directory = Hashing.sha256(className.getBytes(StandardCharsets.UTF_8));
    return Files.readString(
        project
            .resolve("build/topplecat/reports/review/classes")
            .resolve(directory)
            .resolve("data.json"));
  }

  private String verificationText() throws Exception {
    return verificationSummary().path("text").asText();
  }

  private String verificationData() throws Exception {
    return Files.readString(project.resolve("build/topplecat/reports/verification/data.json"));
  }

  private static List<String> filenames(JsonNode queryFiles) {
    var names = new java.util.ArrayList<String>();
    queryFiles.path("files").forEach(file -> names.add(file.path("filename").asText()));
    return List.copyOf(names);
  }

  private static List<Integer> integers(JsonNode array) {
    var values = new java.util.ArrayList<Integer>();
    array.forEach(value -> values.add(value.intValue()));
    return List.copyOf(values);
  }

  private static List<String> fieldNames(JsonNode object) {
    var names = new java.util.ArrayList<String>();
    object.properties().forEach(property -> names.add(property.getKey()));
    return names.stream().sorted().toList();
  }

  private GradleRunner runner(String... arguments) {
    var command = new java.util.ArrayList<String>();
    command.add("-Dtopplecat.stateRoot=" + project.resolve("reviewer-state"));
    command.addAll(List.of(arguments));
    return GradleRunner.create()
        .withProjectDir(project.toFile())
        .withPluginClasspath()
        .withArguments(command);
  }

  private Path stateManifest() throws Exception {
    try (var files = Files.walk(project.resolve("reviewer-state/projects"))) {
      return files
          .filter(path -> path.getFileName().toString().equals("manifest.json"))
          .findFirst()
          .orElseThrow();
    }
  }

  private Path routeClass() {
    return project.resolve("build/classes/java/main/example/Routes.class");
  }

  private static boolean contains(byte[] bytes, String value) {
    byte[] expected = value.getBytes(StandardCharsets.UTF_8);
    outer:
    for (int offset = 0; offset <= bytes.length - expected.length; offset++) {
      for (int index = 0; index < expected.length; index++) {
        if (bytes[offset + index] != expected[index]) continue outer;
      }
      return true;
    }
    return false;
  }

  private static Path moduleJar(String module) {
    String version = System.getProperty("topplecat.project.version");
    Path root = Path.of("").toAbsolutePath();
    while (root != null && !Files.isRegularFile(root.resolve("settings.gradle.kts")))
      root = root.getParent();
    if (root == null || version == null)
      throw new IllegalStateException("Repository test setup is incomplete.");
    return root.resolve(module).resolve("build/libs").resolve(module + "-" + version + ".jar");
  }

  private static Path libraryJar(Class<?> type) {
    try {
      return Path.of(type.getProtectionDomain().getCodeSource().getLocation().toURI());
    } catch (Exception exception) {
      throw new IllegalStateException(exception);
    }
  }

  private static String mapping(String name, String targets) {
    return "package org.springframework.web.bind.annotation;\n"
        + "import java.lang.annotation.*;\n"
        + "@Retention(RetentionPolicy.RUNTIME) @Target("
        + targets
        + ")\n"
        + "public @interface "
        + name
        + " { String name() default \"\"; String[] value() default {}; String[] path() default {};"
        + " RequestMethod[] method() default {}; String[] consumes() default {}; String[]"
        + " produces() default {}; }\n";
  }
}
