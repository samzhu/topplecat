package io.github.samzhu.topplecat.gradle;

import com.fasterxml.jackson.annotation.JsonSerializeAs;
import io.github.samzhu.topplecat.core.ContractDefinition;
import io.github.samzhu.topplecat.core.ContractDefinitionJson;
import io.github.samzhu.topplecat.core.Hashing;
import io.github.samzhu.topplecat.gradle.schema.SchemaRebuildRuntime;
import io.github.samzhu.topplecat.junit.ToppleJunit;
import io.github.samzhu.topplecat.pitest.ToppleCatManagedMutationProfile;
import io.github.samzhu.topplecat.report.ReportLanguage;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.gradle.api.GradleException;
import org.gradle.api.Plugin;
import org.gradle.api.Project;
import org.gradle.api.Task;
import org.gradle.api.artifacts.Configuration;
import org.gradle.api.artifacts.component.ModuleComponentIdentifier;
import org.gradle.api.artifacts.result.ResolvedArtifactResult;
import org.gradle.api.file.Directory;
import org.gradle.api.file.FileCollection;
import org.gradle.api.plugins.JavaPluginExtension;
import org.gradle.api.provider.Provider;
import org.gradle.api.tasks.SourceSet;
import org.gradle.api.tasks.SourceSetContainer;
import org.gradle.api.tasks.TaskProvider;
import org.gradle.api.tasks.testing.Test;
import org.gradle.api.tasks.testing.TestDescriptor;
import org.gradle.api.tasks.testing.TestListener;
import org.gradle.api.tasks.testing.TestResult;
import org.gradle.language.jvm.tasks.ProcessResources;
import tools.jackson.core.JsonParser;
import tools.jackson.databind.json.JsonMapper;

/** Gradle entry point for the rebuilt ToppleCat verification workflow. */
public final class ToppleCatPlugin implements Plugin<Project> {
  private static final Pattern JAVA_PACKAGE =
      Pattern.compile("(?m)^\\s*package\\s+([A-Za-z_$][\\w$]*(?:\\.[A-Za-z_$][\\w$]*)*)\\s*;");

  @Override
  public void apply(Project project) {
    ToppleCatExtension extension =
        project.getExtensions().create("toppleCat", ToppleCatExtension.class);
    extension
        .getPublicCaseRoot()
        .convention(
            project.getLayout().getProjectDirectory().dir("src/test/resources/topplecat/cases"));
    extension
        .getHiddenSourceRoot()
        .convention(project.getLayout().getProjectDirectory().dir("src/hiddenTest"));
    extension.getHiddenTests().getEnabled().convention(true);
    extension.getMutationTesting().getEnabled().convention(true);
    extension.getExpectedConsumption().getEnabled().convention(true);
    extension.getPropertyBasedTesting().getEnabled().convention(true);
    extension.getSchema().getNamespaces().convention(List.of());
    extension.getSchema().getShareableTables().convention(List.of());
    extension.getSchema().getPackageName().convention("");
    extension.getSchema().getRebuildSettings().convention(java.util.Map.of());
    extension.getCommandLineVerifyClasses().convention(List.of());
    extension.getCommandLineAcceptanceConditionIds().convention(List.of());
    extension.getCommandLineAcceptanceConditionsProvided().convention(false);
    extension.getCommandLineReportLanguage().convention(ReportLanguage.EN.tag());
    extension.getAllHiddenRequested().convention(false);
    project
        .getPluginManager()
        .withPlugin("java", ignored -> configureJavaProject(project, extension));
  }

  private static void clearReviewerReview(Path reviewRoot) {
    if (!Files.exists(reviewRoot)) {
      return;
    }
    try (var paths = Files.walk(reviewRoot)) {
      for (Path path : paths.sorted(java.util.Comparator.reverseOrder()).toList()) {
        Files.deleteIfExists(path);
      }
    } catch (IOException exception) {
      throw new GradleException(
          "Cannot clear stale ToppleCat reviewer review "
              + reviewRoot
              + ": "
              + exception.getMessage(),
          exception);
    }
  }

  private static Path codeLocation(Class<?> type) {
    try {
      return Path.of(type.getProtectionDomain().getCodeSource().getLocation().toURI());
    } catch (Exception exception) {
      throw new GradleException(
          "Cannot locate isolated ToppleCat schema runtime classes", exception);
    }
  }

  private static void configureJavaProject(Project project, ToppleCatExtension extension) {
    Directory runDirectory =
        project.getLayout().getBuildDirectory().dir("topplecat/runs/current").get();
    Path contractIntegrityResult =
        runDirectory.file("contract-integrity.json").getAsFile().toPath();
    SourceSetContainer sourceSets =
        project.getExtensions().getByType(JavaPluginExtension.class).getSourceSets();
    SourceSet main = sourceSets.getByName(SourceSet.MAIN_SOURCE_SET_NAME);
    SourceSet test = sourceSets.getByName(SourceSet.TEST_SOURCE_SET_NAME);
    TaskProvider<ProcessResources> testResourceProducer =
        project.getTasks().named(test.getProcessResourcesTaskName(), ProcessResources.class);
    TaskProvider<ProcessResources> mainResourceProducer =
        project.getTasks().named(main.getProcessResourcesTaskName(), ProcessResources.class);
    project
        .getTasks()
        .register(
            "toppleCatSchema",
            ToppleCatSchemaTask.class,
            task -> {
              task.setGroup("topplecat");
              task.setDescription(
                  "Rebuilds shared table definitions from Liquibase migrations or an explicit"
                      + " snapshot.");
              task.getModuleDirectory().set(project.getLayout().getProjectDirectory());
              task.getNamespaces().set(extension.getSchema().getNamespaces());
              task.getShareableTables().set(extension.getSchema().getShareableTables());
              task.getPackageName().set(extension.getSchema().getPackageName());
              task.getSnapshotFile().set(extension.getSchema().getSnapshotFile());
              task.getRebuildSettings().set(extension.getSchema().getRebuildSettings());
              task.getMainResourceRoots().from(main.getResources().getSourceDirectories());
              task.getDeclaredDatabaseDrivers()
                  .set(
                      project.provider(() ->
                          declaredDatabaseDrivers(
                              project, main.getRuntimeClasspathConfigurationName())));
              task.getRuntimeClasspath().from(schemaWorkerRuntimeClasspath());
              task.getRebuildRuntimeClasspath()
                  .from(SchemaRebuildRuntime.classpath(project, java.util.Map.of()));
              task.getSchemaOutputDirectory()
                  .set(project.getLayout().getBuildDirectory().dir("topplecat/schema"));
            });
    SourceSet hidden = sourceSets.maybeCreate("hiddenTest");
    hidden.setCompileClasspath(
        hidden
            .getCompileClasspath()
            .plus(main.getOutput())
            .plus(test.getOutput())
            .plus(test.getCompileClasspath()));
    hidden.setRuntimeClasspath(
        hidden
            .getRuntimeClasspath()
            .plus(hidden.getOutput())
            .plus(main.getOutput())
            .plus(test.getRuntimeClasspath()));

    project
        .getTasks()
        .withType(Test.class)
        .configureEach(task -> {
          if (task.getName().equals("test")) {
            task.systemProperty(
                ToppleJunit.PUBLIC_CASE_SOURCES_PROPERTY,
                extension.getPublicCaseRoot().get().getAsFile().getAbsolutePath());
            task.systemProperty(ToppleJunit.CASE_EXECUTION_SCOPE_PROPERTY, "PUBLIC_ONLY");
            task.systemProperty(ToppleJunit.EXPECTED_CONSUMPTION_ENFORCEMENT_PROPERTY, "true");
            task.useJUnitPlatform(options -> options.excludeTags(ToppleJunit.PROPERTY_TAG));
          }
        });

    project
        .getTasks()
        .register(
            "toppleCatInit",
            ToppleCatInitTask.class,
            task -> {
              task.setGroup("verification");
              task.setDescription(
                  "Creates a minimal ToppleCat authoring skeleton without overwriting files.");
              task.getProjectRoot().set(project.getLayout().getProjectDirectory());
            });
    TaskProvider<ToppleCatPrepareRunTask> prepareRun =
        project
            .getTasks()
            .register(
                "toppleCatPrepareRun",
                ToppleCatPrepareRunTask.class,
                task -> {
                  task.setDescription(
                      "Prepares the internal workspace for one ToppleCat verification run.");
                  task.getRunDirectory().set(runDirectory);
                });
    TaskProvider<ToppleCatCompileContractsTask> compileContracts =
        project
            .getTasks()
            .register(
                "toppleCatCompileContracts",
                ToppleCatCompileContractsTask.class,
                task -> {
                  task.setGroup("verification");
                  task.setDescription(
                      "Uses javac symbols to validate @ToppleAcceptanceTest scenarios and emit"
                          + " descriptors.");
                  task.getSourceFiles().from(test.getAllJava());
                  task.getCompileClasspath().from(test.getCompileClasspath());
                  task.getDescriptorClassesDirectory()
                      .set(project.getLayout().getBuildDirectory().dir("topplecat/compiler"));
                  task.dependsOn(test.getCompileJavaTaskName());
                });
    project
        .getTasks()
        .named("test", Test.class)
        .configure(task -> {
          // New-style Scenario resolution consumes only compiler-owned descriptors. Make the
          // descriptor directory available to ordinary developer tests without creating a
          // formal definition, evidence run, or custody dependency.
          task.dependsOn(compileContracts);
          task.setClasspath(
              task.getClasspath()
                  .plus(
                      project.files(
                          compileContracts.flatMap(
                              ToppleCatCompileContractsTask::getDescriptorClassesDirectory))));
        });
    TaskProvider<ToppleCatCompileContractsTask> validateReviewerSource =
        project
            .getTasks()
            .register(
                "toppleCatValidateReviewerSource",
                ToppleCatCompileContractsTask.class,
                task -> {
                  task.setGroup("verification");
                  task.setDescription(
                      "Validates that reviewer-only source supplies typed rows, not Property"
                          + " declarations.");
                  task.getSourceFiles().from(hidden.getAllJava());
                  task.getCompileClasspath().from(hidden.getCompileClasspath());
                  task.getDescriptorClassesDirectory()
                      .set(
                          project
                              .getLayout()
                              .getBuildDirectory()
                              .dir("topplecat/forbidden-hidden-properties"));
                  task.dependsOn(test.getCompileJavaTaskName());
                });
    TaskProvider<ToppleCatCheckTask> check =
        project
            .getTasks()
            .register(
                "toppleCatCheck",
                ToppleCatCheckTask.class,
                task -> {
                  task.setGroup("verification");
                  task.setDescription("Validates ToppleCat Java bindings and typed case data.");
                  task.getPublicCaseRoot().set(extension.getPublicCaseRoot());
                  task.getHiddenSourceRoot().set(extension.getHiddenSourceRoot());
                  task.getCaseSources()
                      .from(extension.getPublicCaseRoot(), extension.getHiddenSourceRoot());
                  task.getDescriptorClassDirectories()
                      .from(
                          compileContracts.flatMap(
                              ToppleCatCompileContractsTask::getDescriptorClassesDirectory));
                  task.getForbiddenHiddenPropertyDescriptorClassDirectories()
                      .from(
                          validateReviewerSource.flatMap(
                              ToppleCatCompileContractsTask::getDescriptorClassesDirectory));
                  task.getSelectedVerifyClasses().set(extension.getCommandLineVerifyClasses());
                  task.getSelectedAcceptanceConditionIds()
                      .set(extension.getCommandLineAcceptanceConditionIds());
                  task.getAcceptanceConditionsOptionProvided()
                      .set(extension.getCommandLineAcceptanceConditionsProvided());
                  task.getReviewSourcesRequested()
                      .set(
                          compileContracts.flatMap(
                              ToppleCatCompileContractsTask::getReviewSources));
                  task.getCheckedReviewFile()
                      .set(
                          project
                              .getLayout()
                              .getBuildDirectory()
                              .file("topplecat/checked-review.json"));
                  task.getDefinitionFile()
                      .set(
                          project
                              .getLayout()
                              .getBuildDirectory()
                              .file("topplecat/contract-definition.json"));
                  task.getSelectedSpecScopeFile()
                      .set(
                          project
                              .getLayout()
                              .getBuildDirectory()
                              .file("topplecat/selected-spec-scope.json"));
                  task.getOutputs().upToDateWhen(ignored -> false);
                  task.getOutputs()
                      .doNotCacheIf(
                          "ToppleCat contract inputs include reviewer custody state.",
                          ignored -> true);
                });
    check.configure(task -> task.dependsOn(compileContracts, validateReviewerSource));
    TaskProvider<ToppleCatReviewTask> review =
        project
            .getTasks()
            .register(
                "toppleCatReview",
                ToppleCatReviewTask.class,
                task -> {
                  task.setGroup("verification");
                  task.setDescription(
                      "Writes one reviewer-only HTML spec per Java acceptance test class.");
                  task.dependsOn(check);
                  task.getReviewRoot()
                      .set(project.getLayout().getBuildDirectory().dir("topplecat/reports/review"));
                  task.getDefinitionFile()
                      .set(check.flatMap(ToppleCatCheckTask::getDefinitionFile));
                  task.getCheckedReviewFile()
                      .set(check.flatMap(ToppleCatCheckTask::getCheckedReviewFile));
                  task.getReportLanguage().convention(ReportLanguage.EN.tag());
                });
    TaskProvider<ToppleCatSealTask> hide =
        project
            .getTasks()
            .register(
                "toppleCatSeal",
                ToppleCatSealTask.class,
                task -> {
                  task.setGroup("verification");
                  task.setDescription(
                      "Moves the complete reviewer-only src/hiddenTest source set into local hidden"
                          + " storage.");
                  task.dependsOn(check);
                  task.getProjectRoot().set(project.getLayout().getProjectDirectory());
                  task.getHiddenSourceRoot().set(extension.getHiddenSourceRoot());
                  configureApprovalInputs(
                      task,
                      project,
                      main,
                      test,
                      mainResourceProducer,
                      testResourceProducer,
                      extension);
                });
    Provider<ToppleCatCustodyBuildService> custodyService =
        project
            .getGradle()
            .getSharedServices()
            .registerIfAbsent(
                "toppleCatCustody-" + project.getPath().replace(':', '_'),
                ToppleCatCustodyBuildService.class,
                spec ->
                    spec.getParameters()
                        .getProjectRoot()
                        .set(project.getLayout().getProjectDirectory()));
    TaskProvider<ToppleCatAcquireCustodyTask> acquireCustody =
        project
            .getTasks()
            .register(
                "toppleCatAcquireCustody",
                ToppleCatAcquireCustodyTask.class,
                task -> {
                  task.getCustodyService().set(custodyService);
                  task.usesService(custodyService);
                });
    hide.configure(task -> {
      task.mustRunAfter(acquireCustody);
      task.usesService(custodyService);
    });
    TaskProvider<ToppleCatRestoreTask> restore =
        project
            .getTasks()
            .register(
                "toppleCatRestore",
                ToppleCatRestoreTask.class,
                task -> {
                  task.setGroup("verification");
                  task.setDescription(
                      "Restores the complete reviewer-only source set from validated local hidden"
                          + " storage.");
                  task.getProjectRoot().set(project.getLayout().getProjectDirectory());
                  task.getHiddenSourceRoot().set(extension.getHiddenSourceRoot());
                });
    restore.configure(task -> {
      // Public contract checking reads the hidden-root path to reject unsupported reviewer
      // declarations. Restore only after that public check so Gradle sees one deliberate
      // custody transition rather than competing producers for src/hiddenTest.
      task.mustRunAfter(acquireCustody, hide, check, validateReviewerSource);
      task.usesService(custodyService);
      task.getOutputs().upToDateWhen(ignored -> false);
      task.getOutputs()
          .doNotCacheIf("Reviewer source restore is custody-state dependent.", ignored -> true);
    });
    TaskProvider<ToppleCatResealTask> updateEscrow =
        project
            .getTasks()
            .register(
                "toppleCatReseal",
                ToppleCatResealTask.class,
                task -> {
                  task.setGroup("verification");
                  task.setDescription(
                      "Validates and explicitly updates complete reviewer-only local escrow"
                          + " custody.");
                  task.dependsOn(check);
                  task.getProjectRoot().set(project.getLayout().getProjectDirectory());
                  task.getHiddenSourceRoot().set(extension.getHiddenSourceRoot());
                  configureApprovalInputs(
                      task,
                      project,
                      main,
                      test,
                      mainResourceProducer,
                      testResourceProducer,
                      extension);
                });
    updateEscrow.configure(task -> {
      task.mustRunAfter(acquireCustody, restore);
      task.usesService(custodyService);
    });
    TaskProvider<ToppleCatReviewerDefinitionTask> reviewerDefinition =
        project
            .getTasks()
            .register(
                "toppleCatReviewerDefinition",
                ToppleCatReviewerDefinitionTask.class,
                task -> {
                  task.setDescription(
                      "Builds the run-scoped reviewer definition from restored source before"
                          + " verification.");
                  task.getPublicCaseRoot().set(extension.getPublicCaseRoot());
                  task.getHiddenSourceRoot().set(extension.getHiddenSourceRoot());
                  task.getDescriptorClassDirectories()
                      .from(
                          compileContracts.flatMap(
                              ToppleCatCompileContractsTask::getDescriptorClassesDirectory));
                  task.getReviewerDefinitionFile()
                      .set(runDirectory.file("reviewer-definition.json"));
                  task.dependsOn(prepareRun, restore, check);
                  task.mustRunAfter(acquireCustody, hide);
                  task.usesService(custodyService);
                });
    TaskProvider<ToppleCatRehideTask> rehide =
        project
            .getTasks()
            .register(
                "toppleCatRehide",
                ToppleCatRehideTask.class,
                task -> {
                  task.setGroup("verification");
                  task.getProjectRoot().set(project.getLayout().getProjectDirectory());
                });
    TaskProvider<ToppleCatContractIntegrityTask> contractIntegrity =
        project
            .getTasks()
            .register(
                "toppleCatContractIntegrity",
                ToppleCatContractIntegrityTask.class,
                task -> {
                  task.setDescription(
                      "Freshly compares the current public contract with the active reviewer"
                          + " approval.");
                  task.getProjectRoot().set(project.getLayout().getProjectDirectory());
                  task.getResultFile().set(runDirectory.file("contract-integrity.json"));
                  configureApprovalInputs(
                      task,
                      project,
                      main,
                      test,
                      mainResourceProducer,
                      testResourceProducer,
                      extension);
                  // Verify reuses an existing Mechanical Seal. It must never schedule the public
                  // Seal workflow, because that would make an implementation run look like a new
                  // reviewer approval.
                  task.dependsOn(prepareRun, check);
                  task.getOutputs().upToDateWhen(ignored -> false);
                  task.getOutputs()
                      .doNotCacheIf(
                          "ToppleCat contract-integrity evidence is run-scoped.", ignored -> true);
                });
    contractIntegrity.configure(task -> {
      task.mustRunAfter(acquireCustody);
      task.usesService(custodyService);
    });

    TaskProvider<Test> verificationTest =
        project
            .getTasks()
            .register(
                "toppleCatVerificationTest",
                Test.class,
                task -> {
                  task.setGroup("verification");
                  task.setDescription(
                      "Runs only public @ToppleAcceptanceTest rows for formal verification.");
                  task.dependsOn(prepareRun, check, test.getClassesTaskName());
                  task.setTestClassesDirs(test.getOutput().getClassesDirs());
                  task.setClasspath(test.getRuntimeClasspath());
                  task.useJUnitPlatform();
                  configureCaseProperties(task, extension, "PUBLIC_ONLY", true);
                  configureVerificationArtifacts(
                      task, runDirectory, VerificationRunArtifacts.JUNIT);
                  configureNarrativeEvents(task, runDirectory, true);
                  configureSpringMvcObservation(task, project, main, runDirectory);
                  requireFreshVerificationExecution(task);
                  task.systemProperty(
                      ToppleJunit.CONTRACT_DEFINITION_FILE_PROPERTY,
                      project
                          .getLayout()
                          .getBuildDirectory()
                          .file("topplecat/contract-definition.json")
                          .get()
                          .getAsFile()
                          .getAbsolutePath());
                });
    review.configure(task ->
        configureApprovalInputs(
            task, project, main, test, mainResourceProducer, testResourceProducer, extension));
    verificationTest.configure(task -> {
      task.dependsOn(contractIntegrity);
      task.onlyIf(ignored -> ToppleCatContractIntegrityTask.passed(contractIntegrityResult));
      task.mustRunAfter(acquireCustody);
      task.usesService(custodyService);
      configureSelectedAcceptanceScope(task, extension, project, false);
      configureAcceptanceMethodFilter(task, project, runDirectory);
      task.useJUnitPlatform(options ->
          options.includeTags(ToppleJunit.CONTRACT_TAG).excludeTags(ToppleJunit.PROPERTY_TAG));
    });
    reviewerDefinition.configure(task -> {
      task.dependsOn(contractIntegrity);
      task.onlyIf(ignored -> ToppleCatContractIntegrityTask.passed(contractIntegrityResult));
    });
    TaskProvider<Test> hiddenTest =
        project
            .getTasks()
            .register(
                "toppleCatHiddenTest",
                Test.class,
                task -> {
                  task.setGroup("verification");
                  task.setDescription(
                      "Reuses public @ToppleAcceptanceTest methods with restored hidden typed rows"
                          + " only.");
                  task.dependsOn(prepareRun, restore, check, test.getClassesTaskName());
                  task.setTestClassesDirs(test.getOutput().getClassesDirs());
                  task.setClasspath(test.getRuntimeClasspath());
                  task.useJUnitPlatform(options -> options.includeTags(ToppleJunit.CONTRACT_TAG));
                  for (var level : org.gradle.api.logging.LogLevel.values()) {
                    var testLogging = task.getTestLogging().get(level);
                    testLogging.setEvents(Set.of());
                    testLogging.setShowExceptions(false);
                    testLogging.setShowCauses(false);
                    testLogging.setShowStackTraces(false);
                    testLogging.setShowStandardStreams(false);
                  }
                  configureCaseProperties(task, extension, "HIDDEN_ONLY", true);
                  configureAcceptanceMethodFilter(task, project, runDirectory);
                  configureVerificationArtifacts(
                      task, runDirectory, VerificationRunArtifacts.REVIEWER_JUNIT);
                  configureNarrativeEvents(task, runDirectory, false);
                  requireFreshVerificationExecution(task);
                  task.systemProperty(
                      ToppleJunit.CONTRACT_DEFINITION_FILE_PROPERTY,
                      project
                          .getLayout()
                          .getBuildDirectory()
                          .file("topplecat/contract-definition.json")
                          .get()
                          .getAsFile()
                          .getAbsolutePath());
                  task.getFailOnNoDiscoveredTests().set(false);
                  task.usesService(custodyService);
                  configureSelectedAcceptanceScope(task, extension, project, true);
                  task.useJUnitPlatform(options -> options.excludeTags(ToppleJunit.PROPERTY_TAG));
                });
    TaskProvider<Test> propertyTest =
        project
            .getTasks()
            .register(
                "toppleCatPropertyTest",
                Test.class,
                task -> {
                  task.setGroup("verification");
                  task.setDescription(
                      "Runs all public ToppleCat Property declarations in an isolated current-run"
                          + " task.");
                  task.dependsOn(prepareRun, check, test.getClassesTaskName());
                  task.setTestClassesDirs(test.getOutput().getClassesDirs());
                  task.setClasspath(test.getRuntimeClasspath());
                  task.useJUnitPlatform(options -> options.includeTags(ToppleJunit.PROPERTY_TAG));
                  configureVerificationArtifacts(
                      task, runDirectory, VerificationRunArtifacts.PROPERTY_PUBLIC);
                  configurePropertyEvents(
                      task,
                      runDirectory,
                      project
                          .getLayout()
                          .getBuildDirectory()
                          .file("topplecat/contract-definition.json")
                          .get()
                          .getAsFile()
                          .toPath());
                  requireFreshVerificationExecution(task);
                  task.getFailOnNoDiscoveredTests().set(false);
                  task.systemProperty(
                      ToppleJunit.CONTRACT_DEFINITION_FILE_PROPERTY,
                      project
                          .getLayout()
                          .getBuildDirectory()
                          .file("topplecat/contract-definition.json")
                          .get()
                          .getAsFile()
                          .getAbsolutePath());
                });
    propertyTest.configure(task -> {
      task.dependsOn(contractIntegrity);
      task.onlyIf(ignored -> ToppleCatContractIntegrityTask.passed(contractIntegrityResult));
      task.mustRunAfter(acquireCustody, verificationTest, hiddenTest);
      task.usesService(custodyService);
      configureSelectedAcceptanceScope(task, extension, project, false);
    });
    TaskProvider<ToppleCatMutationGateTask> mutationGate =
        project
            .getTasks()
            .register(
                "toppleCatMutationGate",
                ToppleCatMutationGateTask.class,
                task -> {
                  task.setGroup("verification");
                  task.setDescription(
                      "Evaluates public executable contract mutation strength for each"
                          + " @ToppleAcceptanceTest acceptance condition.");
                  task.getPublicTestSourceRoot()
                      .set(project.getLayout().getProjectDirectory().dir("src/test/java"));
                  task.getProductionSourceDirectories()
                      .from(main.getAllJava().getSourceDirectories());
                  task.getDefinitionFile()
                      .set(
                          project
                              .getLayout()
                              .getBuildDirectory()
                              .file("topplecat/contract-definition.json"));
                  task.getSelectedSpecScopeFile()
                      .set(
                          project
                              .getLayout()
                              .getBuildDirectory()
                              .file("topplecat/selected-spec-scope.json"));
                  task.getPitReportFile().set(runDirectory.file("pit/mutations.xml"));
                  task.getResultsFile().set(runDirectory.file("mutation-results.json"));
                  task.getRunDirectory().set(runDirectory);
                  task.dependsOn(prepareRun, contractIntegrity);
                  task.mustRunAfter(verificationTest, hiddenTest, propertyTest);
                  task.usesService(custodyService);
                });
    mutationGate.configure(task ->
        task.onlyIf(ignored -> ToppleCatContractIntegrityTask.passed(contractIntegrityResult)));
    TaskProvider<ToppleCatReportTask> report =
        project
            .getTasks()
            .register(
                "toppleCatReport",
                ToppleCatReportTask.class,
                task -> {
                  task.setGroup("verification");
                  task.setDescription(
                      "Writes Current-run Evidence, safe agent feedback, and the reviewer-only"
                          + " Verification Report.");
                  task.getProjectRoot().set(project.getLayout().getProjectDirectory());
                  task.getPublicCaseRoot().set(extension.getPublicCaseRoot());
                  task.getDefinitionFile()
                      .set(
                          project
                              .getLayout()
                              .getBuildDirectory()
                              .file("topplecat/contract-definition.json"));
                  task.getAllHidden().set(extension.getAllHiddenRequested());
                  task.getReportLanguage().set(extension.getCommandLineReportLanguage());
                  task.getSelectedSpecScopeFile()
                      .set(
                          project
                              .getLayout()
                              .getBuildDirectory()
                              .file("topplecat/selected-spec-scope.json"));
                  task.getRunDirectory().set(runDirectory);
                  task.getCompilerReviewOutputDirectory()
                      .set(
                          compileContracts.flatMap(
                              ToppleCatCompileContractsTask::getDescriptorClassesDirectory));
                  task.getContractIntegrityResultFile()
                      .set(
                          contractIntegrity.flatMap(ToppleCatContractIntegrityTask::getResultFile));
                  task.getMutationResultsFile()
                      .set(mutationGate.flatMap(ToppleCatMutationGateTask::getResultsFile));
                  task.getMutationIncompleteReason().convention("");
                  task.getPropertyEnabled().convention(true);
                  task.getPropertyDisabledReason().convention("");
                  task.getReviewerDefinitionRequired().convention(false);
                  task.mustRunAfter(verificationTest, hiddenTest, propertyTest, mutationGate);
                  task.dependsOn(acquireCustody, contractIntegrity);
                  task.usesService(custodyService);
                });
    report.configure(task ->
        configureApprovalInputs(
            task, project, main, test, mainResourceProducer, testResourceProducer, extension));
    verificationTest.configure(task -> task.finalizedBy(report));
    hiddenTest.configure(task -> task.finalizedBy(report));
    propertyTest.configure(task -> task.finalizedBy(report));
    mutationGate.configure(task -> task.finalizedBy(report));
    hiddenTest.configure(task -> task.mustRunAfter(verificationTest));
    restore.configure(task -> task.mustRunAfter(verificationTest));
    rehide.configure(task -> {
      task.mustRunAfter(acquireCustody, report);
      task.usesService(custodyService);
    });

    TaskProvider<ToppleCatVerifyTask> verify =
        project
            .getTasks()
            .register(
                "toppleCatVerify",
                ToppleCatVerifyTask.class,
                task -> {
                  task.setGroup("verification");
                  task.setDescription(
                      "Runs the configured independent verification gates, then re-hides reviewer"
                          + " source.");
                  task.dependsOn(acquireCustody, contractIntegrity, verificationTest);
                  task.finalizedBy(report);
                });
    project
        .getGradle()
        .getTaskGraph()
        .whenReady(graph -> {
          boolean reviewing = graph.hasTask(review.get());
          if (reviewing) {
            clearReviewerReview(review.get().getReviewRoot().get().getAsFile().toPath());
            compileContracts.get().getReviewSources().set(true);
            rejectRetiredSpec(review.get(), "Use --test-class or omit selection.");
          }
          if (graph.hasTask(verify.get())) {
            rejectRetiredSpec(verify.get(), "Use --test-class, --ac, or omit selection.");
            compileContracts.get().getReviewSources().set(true);
          }
          if (graph.hasTask(check.get())) {
            rejectRetiredSpec(check.get(), "Run toppleCatCheck without a selector.");
          }
        });
    project.afterEvaluate(ignored ->
        configureVerificationGates(
            project,
            runDirectory,
            extension,
            restore,
            reviewerDefinition,
            verificationTest,
            hiddenTest,
            propertyTest,
            mutationGate,
            report,
            rehide,
            verify,
            hide,
            updateEscrow,
            contractIntegrity,
            contractIntegrityResult,
            compileContracts));
  }

  private static List<Path> schemaWorkerRuntimeClasspath() {
    LinkedHashSet<Path> files = new LinkedHashSet<>();
    files.add(codeLocation(ToppleCatSchemaWorker.class));
    files.add(codeLocation(JsonMapper.class));
    files.add(codeLocation(JsonParser.class));
    files.add(codeLocation(JsonSerializeAs.class));
    return List.copyOf(files);
  }

  private static List<String> declaredDatabaseDrivers(
      Project project, String runtimeConfiguration) {
    List<String> declarations = new java.util.ArrayList<>();
    project
        .getConfigurations()
        .getByName(runtimeConfiguration)
        .getAllDependencies()
        .forEach(dependency -> {
          boolean databaseDriver =
              ("org.postgresql".equals(dependency.getGroup())
                      && "postgresql".equals(dependency.getName()))
                  || ("com.h2database".equals(dependency.getGroup())
                      && "h2".equals(dependency.getName()))
                  || ("com.mysql".equals(dependency.getGroup())
                      && "mysql-connector-j".equals(dependency.getName()))
                  || ("org.mariadb.jdbc".equals(dependency.getGroup())
                      && "mariadb-java-client".equals(dependency.getName()))
                  || ("com.oracle.database.jdbc".equals(dependency.getGroup())
                      && dependency.getName().startsWith("ojdbc"));
          if (databaseDriver)
            declarations.add(
                dependency.getGroup()
                    + ":"
                    + dependency.getName()
                    + (dependency.getVersion() == null || dependency.getVersion().isBlank()
                        ? ""
                        : ":" + dependency.getVersion()));
        });
    return declarations.stream().distinct().sorted().toList();
  }

  private static void configureCaseProperties(
      Test task,
      ToppleCatExtension extension,
      String executionScope,
      boolean expectedConsumptionEnforced) {
    task.systemProperty(
        ToppleJunit.PUBLIC_CASE_SOURCES_PROPERTY,
        extension.getPublicCaseRoot().get().getAsFile().getAbsolutePath());
    task.systemProperty(
        ToppleJunit.HIDDEN_CASE_SOURCES_PROPERTY,
        extension
            .getHiddenSourceRoot()
            .get()
            .getAsFile()
            .toPath()
            .resolve("resources/topplecat/cases")
            .toString());
    task.systemProperty(ToppleJunit.CASE_EXECUTION_SCOPE_PROPERTY, executionScope);
    task.systemProperty(
        ToppleJunit.EXPECTED_CONSUMPTION_ENFORCEMENT_PROPERTY,
        Boolean.toString(expectedConsumptionEnforced));
  }

  private static void configureSelectedAcceptanceScope(
      Test task, ToppleCatExtension extension, Project project, boolean allowAllHiddenTests) {
    Path scope =
        project
            .getLayout()
            .getBuildDirectory()
            .getAsFile()
            .get()
            .toPath()
            .resolve("topplecat/selected-spec-scope.json")
            .toAbsolutePath();
    task.doFirst(ignored -> {
      boolean noClassSelection =
          extension.getCommandLineVerifyClasses().getOrElse(List.of()).isEmpty();
      boolean noAcSelection =
          !extension.getCommandLineAcceptanceConditionsProvided().getOrElse(false);
      boolean allSelected =
          (noClassSelection && noAcSelection)
              || (allowAllHiddenTests && extension.getAllHiddenRequested().getOrElse(false));
      task.systemProperty(
          ToppleJunit.SELECTED_SCOPE_FILE_PROPERTY, allSelected ? "" : scope.toString());
      task.systemProperty(
          ToppleJunit.FILTER_ACCEPTANCE_TESTS_PROPERTY, Boolean.toString(!allSelected));
    });
  }

  private static void configureAcceptanceMethodFilter(
      Test task, Project project, Directory runDirectory) {
    Path serviceRoot = acceptanceMethodFilterDirectory(runDirectory);
    FileCollection filterClasspath = project.files(serviceRoot.toFile());
    task.doFirst(ignored -> {
      try {
        writeAcceptanceMethodFilterService(serviceRoot);
        task.setClasspath(task.getClasspath().plus(filterClasspath));
      } catch (IOException exception) {
        throw new GradleException(
            "Cannot activate exact ToppleCat Acceptance Method selection for Verify.", exception);
      }
    });
  }

  private static Path acceptanceMethodFilterDirectory(Directory runDirectory) {
    return runDirectory.file("junit-selection-services").getAsFile().toPath();
  }

  private static void writeAcceptanceMethodFilterService(Path serviceRoot) throws IOException {
    Path serviceDescriptor =
        serviceRoot.resolve("META-INF/services/org.junit.platform.launcher.PostDiscoveryFilter");
    Files.createDirectories(serviceDescriptor.getParent());
    Files.writeString(
        serviceDescriptor, "io.github.samzhu.topplecat.junit.ToppleAcceptanceMethodFilter\n");
  }

  private static void configureVerificationArtifacts(
      Test task, Directory runDirectory, String gate) {
    task.getReports().getJunitXml().getOutputLocation().set(runDirectory.dir("junit/" + gate));
    task.addTestListener(
        new TestListener() {
          @Override
          public void beforeSuite(TestDescriptor suite) {}

          @Override
          public void afterSuite(TestDescriptor suite, TestResult result) {
            if (suite.getParent() == null) {
              VerificationRunArtifacts.markCompleted(runDirectory.getAsFile().toPath(), gate);
            }
          }

          @Override
          public void beforeTest(TestDescriptor testDescriptor) {}

          @Override
          public void afterTest(TestDescriptor testDescriptor, TestResult result) {}
        });
  }

  private static void requireFreshVerificationExecution(Test task) {
    task.getOutputs().upToDateWhen(ignored -> false);
    task.getOutputs()
        .doNotCacheIf("ToppleCat verification evidence is run-scoped.", ignored -> true);
  }

  private static void configureSpringMvcObservation(
      Test task, Project project, SourceSet main, Directory runDirectory) {
    String name = "topplecat-spring-mvc.jar";
    Path adapter = runDirectory.file(name).getAsFile().toPath();
    FileCollection adapterClasspath = project.files(adapter);
    FileCollection mainClasses = main.getOutput().getClassesDirs();
    task.doFirst(ignored -> {
      Set<File> classpath = task.getClasspath().getFiles();
      if (classpath.stream().noneMatch(file -> file.getName().matches("spring-test-[0-9].*\\.jar"))
          || classpath.stream()
              .noneMatch(file -> file.getName().matches("spring-webmvc-[0-9].*\\.jar"))) {
        return;
      }
      try (var input = ToppleCatPlugin.class.getResourceAsStream(name)) {
        if (input == null) return;
        var properties = task.getSystemProperties();
        var definition =
            Path.of(properties.get(ToppleJunit.CONTRACT_DEFINITION_FILE_PROPERTY).toString());
        String scope =
            properties.getOrDefault(ToppleJunit.SELECTED_SCOPE_FILE_PROPERTY, "").toString();
        if (!SpringMvcRegistrations.prepare(adapter.getParent(), definition, scope)) return;
        Files.copy(input, adapter);
        task.setClasspath(task.getClasspath().plus(adapterClasspath));
        task.systemProperty(MvcObservation.MAIN_CLASSES_PROPERTY, mainClasses.getAsPath());
      } catch (IOException | RuntimeException unavailable) {
        task.getLogger().debug("ToppleCat could not attach the optional Spring MVC reader.");
      }
    });
  }

  private static void configureNarrativeEvents(
      Test task, Directory runDirectory, boolean clearBeforeTask) {
    Path narrative = runDirectory.file("narrative-executions.jsonl").getAsFile().toPath();
    Path consumption =
        runDirectory.file("expected-consumption-executions.jsonl").getAsFile().toPath();
    task.systemProperty(
        ToppleJunit.NARRATIVE_EVENTS_FILE_PROPERTY, narrative.toAbsolutePath().toString());
    task.systemProperty(
        ToppleJunit.EXPECTED_CONSUMPTION_EVENTS_FILE_PROPERTY,
        consumption.toAbsolutePath().toString());
    task.systemProperty(
        ToppleJunit.ATTACHMENTS_DIRECTORY_PROPERTY,
        runDirectory.dir("attachments").getAsFile().toPath().toAbsolutePath().toString());
    if (clearBeforeTask) {
      task.doFirst(ignored -> {
        try {
          Files.deleteIfExists(narrative);
          Files.deleteIfExists(consumption);
        } catch (IOException exception) {
          throw new GradleException(
              "Cannot clear ToppleCat verification sidecars in " + runDirectory, exception);
        }
      });
    }
  }

  private static void configurePropertyEvents(Test task, Directory runDirectory, Path definition) {
    Path events = runDirectory.file("public-property-events.jsonl").getAsFile().toPath();
    task.systemProperty(
        ToppleJunit.PROPERTY_EVENTS_FILE_PROPERTY, events.toAbsolutePath().toString());
    task.systemProperty(ToppleJunit.HIDDEN_CASE_SOURCES_PROPERTY, "");
    task.systemProperty(ToppleJunit.CASE_EXECUTION_SCOPE_PROPERTY, "PUBLIC_ONLY");
    // Verification must always make fresh managed evidence, regardless of a developer's diagnostic
    // replay JVM flag.
    task.systemProperty("topplecat.property.replay", "");
    task.doFirst(ignored -> {
      try {
        Files.deleteIfExists(events);
        task.systemProperty(
            "topplecat.property.runId",
            Files.readString(runDirectory.file("run-id").getAsFile().toPath()).trim());
        ContractDefinition checked = ContractDefinitionJson.read(Files.readString(definition));
        task.systemProperty(
            "topplecat.property.executionContext", Hashing.sha256(Files.readAllBytes(definition)));
        for (var contract : checked.acceptanceConditions()) {
          for (var property : contract.properties()) {
            task.systemProperty(
                "topplecat.property.sourceDigest." + property.methodIdentity(),
                property.sourceDigest());
          }
        }
      } catch (IOException exception) {
        throw new GradleException(
            "Cannot prepare ToppleCat Property event evidence in " + runDirectory, exception);
      }
    });
  }

  private static void configureVerificationGates(
      Project project,
      Directory runDirectory,
      ToppleCatExtension extension,
      TaskProvider<ToppleCatRestoreTask> restore,
      TaskProvider<ToppleCatReviewerDefinitionTask> reviewerDefinition,
      TaskProvider<Test> verificationTest,
      TaskProvider<Test> hiddenTest,
      TaskProvider<Test> propertyTest,
      TaskProvider<ToppleCatMutationGateTask> mutationGate,
      TaskProvider<ToppleCatReportTask> report,
      TaskProvider<ToppleCatRehideTask> rehide,
      TaskProvider<ToppleCatVerifyTask> verify,
      TaskProvider<ToppleCatSealTask> hide,
      TaskProvider<ToppleCatResealTask> updateEscrow,
      TaskProvider<ToppleCatContractIntegrityTask> contractIntegrity,
      Path contractIntegrityResult,
      TaskProvider<ToppleCatCompileContractsTask> compileContracts) {
    VerificationConfiguration configuration = VerificationConfiguration.resolve(extension);
    configureApprovalPolicy(
        project, extension, configuration, hide, updateEscrow, contractIntegrity);
    project
        .getTasks()
        .withType(Test.class)
        .configureEach(task -> {
          if (task.getName().equals("test")) {
            task.systemProperty(
                ToppleJunit.EXPECTED_CONSUMPTION_ENFORCEMENT_PROPERTY,
                Boolean.toString(configuration.expectedConsumptionEnabled()));
          }
        });
    verificationTest.configure(task -> {
      configureCaseProperties(
          task, extension, "PUBLIC_ONLY", configuration.expectedConsumptionEnabled());
    });
    hiddenTest.configure(task -> {
      task.dependsOn(contractIntegrity);
      task.onlyIf(ignored -> ToppleCatContractIntegrityTask.passed(contractIntegrityResult));
      task.systemProperty(
          ToppleJunit.EXPECTED_CONSUMPTION_ENFORCEMENT_PROPERTY,
          Boolean.toString(configuration.expectedConsumptionEnabled()));
      if (configuration.hiddenTestsEnabled()) {
        task.dependsOn(reviewerDefinition);
        task.systemProperty(
            ToppleJunit.CONTRACT_DEFINITION_FILE_PROPERTY,
            reviewerDefinition
                .get()
                .getReviewerDefinitionFile()
                .get()
                .getAsFile()
                .getAbsolutePath());
      }
    });
    propertyTest.configure(task -> {
      task.setEnabled(configuration.propertyBasedTestingEnabled());
    });
    report.configure(task -> {
      task.getHiddenTestsEnabled().set(configuration.hiddenTestsEnabled());
      task.getHiddenTestsDisabledReason().set(configuration.hiddenTestsDisabledReason());
      task.getMutationEnabled().set(configuration.mutationEnabled());
      task.getMutationDisabledReason().set(configuration.mutationDisabledReason());
      task.getExpectedConsumptionEnabled().set(configuration.expectedConsumptionEnabled());
      task.getExpectedConsumptionDisabledReason()
          .set(configuration.expectedConsumptionDisabledReason());
      task.getPropertyEnabled().set(configuration.propertyBasedTestingEnabled());
      task.getPropertyDisabledReason().set(configuration.propertyDisabledReason());
      boolean reviewerDefinitionRequired = configuration.hiddenTestsEnabled();
      task.getReviewerDefinitionRequired().set(reviewerDefinitionRequired);
      task.getApprovalHiddenTestsEnabled().set(configuration.hiddenTestsEnabled());
      task.getApprovalExpectedConsumptionEnabled().set(configuration.expectedConsumptionEnabled());
      task.getApprovalPropertyEnabled().set(configuration.propertyBasedTestingEnabled());
      task.getApprovalMutationEnabled().set(configuration.mutationEnabled());
      if (reviewerDefinitionRequired) {
        task.getReviewerDefinitionFile()
            .set(
                reviewerDefinition.flatMap(
                    ToppleCatReviewerDefinitionTask::getReviewerDefinitionFile));
        task.mustRunAfter(reviewerDefinition);
      }
    });
    if (configuration.hiddenTestsEnabled()) {
      verify.configure(task -> task.dependsOn(hiddenTest));
    }
    if (configuration.propertyBasedTestingEnabled()) {
      verify.configure(task -> {
        task.dependsOn(propertyTest);
      });
    }
    configureFormalVerifyFailureDeferral(project, verificationTest, verify);
    configureFormalVerifyFailureDeferral(project, hiddenTest, verify);
    configureFormalVerifyFailureDeferral(project, propertyTest, verify);
    restore.configure(task ->
        task.onlyIf(ignored ->
            !project.getGradle().getTaskGraph().hasTask(verify.get())
                || ToppleCatContractIntegrityTask.passed(contractIntegrityResult)));
    mutationGate.configure(task ->
        task.doFirst(ignored ->
            task.getContinueAfterFailure()
                .set(project.getGradle().getTaskGraph().hasTask(verify.get()))));
    report.configure(task -> task.finalizedBy(rehide));
    configureMutationGate(
        project,
        runDirectory,
        extension,
        configuration,
        contractIntegrity,
        verificationTest,
        hiddenTest,
        propertyTest,
        mutationGate,
        report,
        verify,
        contractIntegrityResult,
        compileContracts);
  }

  /**
   * A direct diagnostic task preserves ordinary Gradle failure behavior. Inside the formal Verify
   * graph, assertion failures are evidence inputs rather than the aggregate failure exit.
   */
  private static void configureFormalVerifyFailureDeferral(
      Project project, TaskProvider<Test> gate, TaskProvider<ToppleCatVerifyTask> verify) {
    gate.configure(task ->
        task.doFirst(ignored ->
            task.setIgnoreFailures(project.getGradle().getTaskGraph().hasTask(verify.get()))));
  }

  private static <T extends Task & ToppleCatApprovalInputs> void configureApprovalInputs(
      T task,
      Project project,
      SourceSet main,
      SourceSet test,
      TaskProvider<ProcessResources> mainResourceProducer,
      TaskProvider<ProcessResources> testResourceProducer,
      ToppleCatExtension extension) {
    Provider<FileCollection> verificationClasspath =
        project.provider(() ->
            project.getTasks().named("toppleCatVerificationTest", Test.class).get().getClasspath());
    Configuration testRuntime =
        project.getConfigurations().getByName(test.getRuntimeClasspathConfigurationName());
    task.getApprovalBuildRoot().set(project.getRootProject().getLayout().getProjectDirectory());
    task.getApprovalPublicSourceRoots().from(test.getAllJava().getSourceDirectories());
    task.getApprovalCompileClasspath().from(test.getCompileClasspath());
    task.getApprovalModuleDirectory().set(project.getLayout().getProjectDirectory());
    task.getApprovalTestResourceRoots().from(test.getResources().getSourceDirectories());
    task.getApprovalTestResourceOutputDirectory()
        .set(
            project.getLayout().dir(testResourceProducer.map(ProcessResources::getDestinationDir)));
    task.getApprovalTestRuntimeClasspath().from(verificationClasspath);
    task.getApprovalMainClassDirectories().from(main.getOutput().getClassesDirs());
    task.getApprovalSchemaFiles()
        .from(
            project
                .fileTree(main.getOutput().getResourcesDir())
                .matching(
                    pattern -> pattern.include("graphql/**/*.graphqls", "graphql/**/*.gqls")));
    task.getApprovalSchemaRoot().set(main.getOutput().getResourcesDir());
    task.getApprovalGraphQlParserClasspath()
        .from(
            project.provider(
                () -> graphQlParserClasspath(testRuntime, verificationClasspath.get())));
    task.dependsOn(mainResourceProducer, testResourceProducer);
    task.getApprovalPublicCaseRoot().set(extension.getPublicCaseRoot());
    task.getApprovalDefinitionFile()
        .set(project.getLayout().getBuildDirectory().file("topplecat/contract-definition.json"));
    task.getApprovalHiddenTestsEnabled().convention(true);
    task.getApprovalExpectedConsumptionEnabled().convention(true);
    task.getApprovalPropertyEnabled().convention(true);
    task.getApprovalMutationEnabled().convention(true);
  }

  private static List<File> graphQlParserClasspath(
      Configuration runtime, FileCollection actualClasspath) {
    try {
      Set<Path> actual =
          actualClasspath.getFiles().stream()
              .map(file -> file.toPath().toAbsolutePath().normalize())
              .collect(java.util.stream.Collectors.toSet());
      return runtime.getIncoming().getArtifacts().getArtifacts().stream()
          .filter(artifact -> allowedGraphQlArtifact(artifact, actual))
          .map(ResolvedArtifactResult::getFile)
          .toList();
    } catch (RuntimeException ignored) {
      return List.of();
    }
  }

  private static boolean allowedGraphQlArtifact(
      ResolvedArtifactResult artifact, Set<Path> actualClasspath) {
    if (!(artifact.getId().getComponentIdentifier() instanceof ModuleComponentIdentifier module)) {
      return false;
    }
    boolean allowed =
        switch (module.getModule()) {
          case "graphql-java", "java-dataloader" -> module.getGroup().equals("com.graphql-java");
          case "reactive-streams" -> module.getGroup().equals("org.reactivestreams");
          case "jspecify" -> module.getGroup().equals("org.jspecify");
          case "slf4j-api" -> module.getGroup().equals("org.slf4j");
          default -> false;
        };
    return allowed
        && actualClasspath.contains(artifact.getFile().toPath().toAbsolutePath().normalize());
  }

  private static void rejectRetiredSpec(ToppleCatScopedTask task, String migration) {
    if (task.isRetiredSpecRequested()) {
      throw new GradleException(
          task.getName() + " no longer accepts Markdown --spec. " + migration);
    }
  }

  private static void configureApprovalPolicy(
      Project project,
      ToppleCatExtension extension,
      VerificationConfiguration configuration,
      TaskProvider<ToppleCatSealTask> hide,
      TaskProvider<ToppleCatResealTask> updateEscrow,
      TaskProvider<ToppleCatContractIntegrityTask> contractIntegrity) {
    for (TaskProvider<? extends ToppleCatApprovalInputs> provider :
        List.of(hide, updateEscrow, contractIntegrity)) {
      provider.configure(task -> {
        task.getApprovalHiddenTestsEnabled().set(configuration.hiddenTestsEnabled());
        task.getApprovalExpectedConsumptionEnabled()
            .set(configuration.expectedConsumptionEnabled());
        task.getApprovalPropertyEnabled().set(configuration.propertyBasedTestingEnabled());
        task.getApprovalMutationEnabled().set(configuration.mutationEnabled());
      });
    }
  }

  private static void configureMutationGate(
      Project project,
      Directory runDirectory,
      ToppleCatExtension extension,
      VerificationConfiguration configuration,
      TaskProvider<ToppleCatContractIntegrityTask> contractIntegrity,
      TaskProvider<Test> verificationTest,
      TaskProvider<Test> hiddenTest,
      TaskProvider<Test> propertyTest,
      TaskProvider<ToppleCatMutationGateTask> mutationGate,
      TaskProvider<ToppleCatReportTask> report,
      TaskProvider<ToppleCatVerifyTask> verify,
      Path contractIntegrityResult,
      TaskProvider<ToppleCatCompileContractsTask> compileContracts) {
    if (!configuration.mutationEnabled()) {
      return;
    }
    ProductionPackages productionPackages = productionPackages(project);
    if (productionPackages.targets().isEmpty()) {
      String reason =
          productionPackages.sourcesFound()
              ? "no production packages found under src/main/java; the mutation gate cannot run."
              : "no production sources found under src/main/java; the mutation gate cannot run.";
      report.configure(task -> task.getMutationIncompleteReason().set(reason));
      return;
    }

    SourceSetContainer sourceSets =
        project.getExtensions().getByType(JavaPluginExtension.class).getSourceSets();
    SourceSet main = sourceSets.getByName(SourceSet.MAIN_SOURCE_SET_NAME);
    SourceSet test = sourceSets.getByName(SourceSet.TEST_SOURCE_SET_NAME);
    Configuration managedRuntime = managedPitRuntime(project);
    TaskProvider<ToppleCatManagedPitTask> producer =
        project
            .getTasks()
            .register(
                "toppleCatManagedPit",
                ToppleCatManagedPitTask.class,
                task -> {
                  task.setGroup("verification");
                  task.setDescription(
                      "Runs ToppleCat's managed PIT 1.25.5 mutation producer for formal Verify.");
                  task.getReportDirectory()
                      .set(
                          project
                              .getLayout()
                              .getBuildDirectory()
                              .dir("topplecat/runs/current/pit"));
                  task.getTargetClasses().set(productionPackages.targets());
                  task.getChildProcessJvmArgs()
                      .set(
                          List.of(
                              "-D"
                                  + ToppleJunit.PUBLIC_CASE_SOURCES_PROPERTY
                                  + "="
                                  + extension
                                      .getPublicCaseRoot()
                                      .get()
                                      .getAsFile()
                                      .getAbsolutePath(),
                              "-D" + ToppleJunit.CASE_EXECUTION_SCOPE_PROPERTY + "=PUBLIC_ONLY",
                              "-D"
                                  + ToppleJunit.EXPECTED_CONSUMPTION_ENFORCEMENT_PROPERTY
                                  + "=true",
                              "-D"
                                  + ToppleJunit.CONTRACT_DEFINITION_FILE_PROPERTY
                                  + "="
                                  + project
                                      .getLayout()
                                      .getBuildDirectory()
                                      .file("topplecat/contract-definition.json")
                                      .get()
                                      .getAsFile()
                                      .getAbsolutePath()));
                  task.getDescriptorDirectory()
                      .set(project.getLayout().getBuildDirectory().dir("topplecat/compiler"));
                  task.getSelectedSpecScopeFile()
                      .set(
                          project
                              .getLayout()
                              .getBuildDirectory()
                              .file("topplecat/selected-spec-scope.json"));
                  task.getWorkingDirectory().set(project.getLayout().getProjectDirectory());
                  task.getSourceDirectories().from(main.getAllJava().getSourceDirectories());
                  task.getMutableCodePaths().from(main.getOutput().getClassesDirs());
                  Path filterDirectory = acceptanceMethodFilterDirectory(runDirectory);
                  task.getAdditionalClasspath().from(test.getRuntimeClasspath());
                  task.getAdditionalClasspath().from(project.files(filterDirectory.toFile()));
                  task.getRunIdFile().set(runDirectory.file("run-id"));
                  task.getFormalVerifyRun()
                      .set(
                          project.provider(
                              () -> project.getGradle().getTaskGraph().hasTask(verify.get())));
                  task.doFirst(ignored -> {
                    try {
                      writeAcceptanceMethodFilterService(filterDirectory);
                    } catch (IOException exception) {
                      throw new GradleException(
                          "Cannot activate exact ToppleCat Acceptance Method selection for PIT.",
                          exception);
                    }
                  });
                  task.getAdditionalClasspathFile()
                      .set(
                          project
                              .getLayout()
                              .getBuildDirectory()
                              .file("topplecat/managed-pit-classpath"));
                  task.getLaunchClasspath().from(managedRuntime);
                  task.getLaunchClasspath()
                      .from(project.files(codeLocation(ManagedPitLauncher.class)));
                  task.dependsOn(
                      main.getClassesTaskName(), test.getClassesTaskName(), compileContracts);
                  task.mustRunAfter(contractIntegrity, verificationTest, hiddenTest, propertyTest);
                  task.mustRunAfter(project.getTasks().named("toppleCatPrepareRun"));
                  task.onlyIf(ignored ->
                      !project.getGradle().getTaskGraph().hasTask(verify.get())
                          || ToppleCatContractIntegrityTask.passed(contractIntegrityResult));
                  task.getOutputs()
                      .upToDateWhen(
                          ignored -> !project.getGradle().getTaskGraph().hasTask(verify.get()));
                  task.getOutputs()
                      .doNotCacheIf(
                          "ToppleCat Verify requires current-run managed PIT producer evidence.",
                          ignored -> project.getGradle().getTaskGraph().hasTask(verify.get()));
                });
    mutationGate.configure(task -> {
      task.dependsOn(producer);
      task.getOutputs()
          .upToDateWhen(ignored -> !project.getGradle().getTaskGraph().hasTask(verify.get()));
      task.getOutputs()
          .doNotCacheIf(
              "ToppleCat Verify requires current-run mutation gate evidence.",
              ignored -> project.getGradle().getTaskGraph().hasTask(verify.get()));
    });
    project
        .getTasks()
        .named("toppleCatPrepareRun", ToppleCatPrepareRunTask.class)
        .configure(task ->
            task.getMutationProducerReportFile()
                .set(
                    project
                        .getLayout()
                        .getBuildDirectory()
                        .file("topplecat/runs/current/pit/mutations.xml")));
    verify.configure(task -> task.dependsOn(mutationGate));
  }

  private static Configuration managedPitRuntime(Project project) {
    Configuration runtime = project.getConfigurations().maybeCreate("toppleCatManagedPitRuntime");
    runtime.setCanBeConsumed(false);
    runtime.setCanBeResolved(true);
    runtime.setVisible(false);
    runtime
        .getResolutionStrategy()
        .force(
            "org.pitest:pitest-command-line:" + ToppleCatManagedMutationProfile.PIT_VERSION,
            "org.pitest:pitest:" + ToppleCatManagedMutationProfile.PIT_VERSION,
            "org.pitest:pitest-entry:" + ToppleCatManagedMutationProfile.PIT_VERSION,
            "org.pitest:pitest-junit5-plugin:1.2.3");
    project
        .getDependencies()
        .add(
            runtime.getName(),
            "org.pitest:pitest-command-line:" + ToppleCatManagedMutationProfile.PIT_VERSION);
    project.getDependencies().add(runtime.getName(), "org.pitest:pitest-junit5-plugin:1.2.3");
    return runtime;
  }

  private static ProductionPackages productionPackages(Project project) {
    Path sourceRoot =
        project.getLayout().getProjectDirectory().dir("src/main/java").getAsFile().toPath();
    if (!Files.isDirectory(sourceRoot)) {
      return new ProductionPackages(false, Set.of());
    }
    Set<String> patterns = new LinkedHashSet<>();
    boolean sourcesFound = false;
    try (java.util.stream.Stream<Path> files = Files.walk(sourceRoot)) {
      for (Path source : files.filter(path -> path.toString().endsWith(".java")).toList()) {
        sourcesFound = true;
        Matcher matcher = JAVA_PACKAGE.matcher(Files.readString(source));
        if (matcher.find()) {
          patterns.add(matcher.group(1) + ".*");
        }
      }
    } catch (IOException exception) {
      throw new GradleException(
          "ToppleCat could not inspect src/main/java to configure default PIT targets.", exception);
    }
    return new ProductionPackages(sourcesFound, Set.copyOf(patterns));
  }

  private record ProductionPackages(boolean sourcesFound, Set<String> targets) {}

  private record VerificationConfiguration(
      boolean hiddenTestsEnabled,
      String hiddenTestsDisabledReason,
      boolean mutationEnabled,
      String mutationDisabledReason,
      boolean expectedConsumptionEnabled,
      String expectedConsumptionDisabledReason,
      boolean propertyBasedTestingEnabled,
      String propertyDisabledReason) {
    private static VerificationConfiguration resolve(ToppleCatExtension extension) {
      boolean hiddenTests = extension.getHiddenTests().getEnabled().getOrElse(true);
      boolean mutation = extension.getMutationTesting().getEnabled().getOrElse(true);
      boolean expectedConsumption = extension.getExpectedConsumption().getEnabled().getOrElse(true);
      boolean property = extension.getPropertyBasedTesting().getEnabled().getOrElse(true);
      return new VerificationConfiguration(
          hiddenTests, hiddenTests ? "" : "disabled by toppleCat.hiddenTests.enabled=false",
          mutation, mutation ? "" : "disabled by toppleCat.mutationTesting.enabled=false",
          expectedConsumption,
              expectedConsumption ? "" : "disabled by toppleCat.expectedConsumption.enabled=false",
          property, property ? "" : "disabled by toppleCat.propertyBasedTesting.enabled=false");
    }
  }
}
