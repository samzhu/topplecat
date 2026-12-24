package io.github.samzhu.topplecat.gradle;

import io.github.samzhu.topplecat.core.AcceptanceContract;
import io.github.samzhu.topplecat.core.CaseDefinition;
import io.github.samzhu.topplecat.core.ContractDefinition;
import io.github.samzhu.topplecat.core.ContractDefinitionJson;
import io.github.samzhu.topplecat.core.ContractQualityAdvisor;
import io.github.samzhu.topplecat.core.Hashing;
import io.github.samzhu.topplecat.core.SelectedSpecScope;
import io.github.samzhu.topplecat.core.StepTemplate;
import io.github.samzhu.topplecat.core.ToppleCaseData;
import io.github.samzhu.topplecat.junit.CompilerReviewSources;
import io.github.samzhu.topplecat.report.ApiDescriptionProjection;
import io.github.samzhu.topplecat.report.DeliveryScope;
import io.github.samzhu.topplecat.report.HtmlBundleWriter;
import io.github.samzhu.topplecat.report.JavaClassReview;
import io.github.samzhu.topplecat.report.OperationNote;
import io.github.samzhu.topplecat.report.ReportLanguage;
import io.github.samzhu.topplecat.report.ReportViews;
import io.github.samzhu.topplecat.report.ReviewMethod;
import io.github.samzhu.topplecat.report.ReviewProperty;
import io.github.samzhu.topplecat.report.ReviewView;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import org.gradle.api.GradleException;
import org.gradle.api.file.DirectoryProperty;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.plugins.JavaPluginExtension;
import org.gradle.api.provider.ListProperty;
import org.gradle.api.provider.Property;
import org.gradle.api.tasks.Input;
import org.gradle.api.tasks.InputFile;
import org.gradle.api.tasks.Internal;
import org.gradle.api.tasks.TaskAction;
import org.gradle.api.tasks.options.Option;

/** Writes the reviewer-only, pre-execution Spec Review. */
public abstract class ToppleCatReviewTask extends ToppleCatScopedTask
    implements ToppleCatApprovalInputs {
  @Internal
  public abstract DirectoryProperty getReviewRoot();

  @InputFile
  public abstract RegularFileProperty getDefinitionFile();

  @InputFile
  public abstract RegularFileProperty getCheckedReviewFile();

  @Input
  public abstract Property<String> getReportLanguage();

  @Input
  public abstract ListProperty<String> getTestClasses();

  public ToppleCatReviewTask() {
    getTestClasses().convention(List.of());
  }

  @Option(
      option = "test-class",
      description = "Review one Java acceptance test class by full binary name.")
  public void selectTestClasses(List<String> names) {
    getTestClasses().set(List.copyOf(names));
  }

  @Option(
      option = "language",
      description = "Reviewer HTML presentation language: en (default) or zh-TW.")
  public void setLanguage(String language) {
    getReportLanguage().set(ReportLanguage.fromTag(language).tag());
  }

  @TaskAction
  public void review() {
    ContractDefinition definition;
    CheckedReviewSources checked;
    try {
      definition = ContractDefinitionJson.read(Files.readString(path(getDefinitionFile())));
      checked = CheckedReviewSources.read(path(getCheckedReviewFile()));
    } catch (IOException | RuntimeException exception) {
      throw new GradleException("Cannot read checked Java Spec Review material.", exception);
    }
    if (!definition.digest().equals(checked.definitionDigest())) {
      throw new GradleException(
          "Checked Java Spec Review source differs from the contract. Retry Review.");
    }
    verifyCheckedSources(checked.sources());
    String selected = JavaScopeResolver.selectedClass(getTestClasses().get());
    var contracts =
        selected == null
            ? definition.acceptanceConditions()
            : JavaScopeResolver.selectClass(selected, definition.acceptanceConditions());
    Map<String, List<AcceptanceContract>> byClass =
        contracts.stream()
            .collect(
                java.util.stream.Collectors.groupingBy(
                    JavaScopeResolver::declaringClass,
                    TreeMap::new,
                    java.util.stream.Collectors.toList()));
    if (byClass.isEmpty()) {
      throw new GradleException("No Java classes declare ToppleCat Acceptance Methods.");
    }
    Instant generatedAt = Instant.now();
    ApiDescriptionProjection descriptions = reviewOperationNotes(contracts, definition, checked);
    var classes =
        byClass.entrySet().stream()
            .map(entry ->
                classView(
                    entry.getKey(), entry.getValue(), checked.sources(), generatedAt, descriptions))
            .toList();
    Path output = getReviewRoot().get().getAsFile().toPath();
    HtmlBundleWriter.reviewClasses(
        output, classes, ReportLanguage.fromTag(getReportLanguage().get()));
    getLogger().lifecycle("ToppleCat reviewer review written: {}", output.resolve("index.html"));
  }

  private void verifyCheckedSources(CompilerReviewSources sources) {
    Set<String> sharedTableFiles =
        sources.classes().values().stream()
            .flatMap(classSource -> classSource.document().tables().stream())
            .map(table -> table.sourceClass())
            .filter(name -> name != null && !name.isBlank())
            .map(name -> name.replace('.', '/') + ".java")
            .collect(java.util.stream.Collectors.toSet());
    if (sharedTableFiles.isEmpty()) return;

    Map<String, String> current = new TreeMap<>();
    var sourceSets =
        getProject().getExtensions().getByType(JavaPluginExtension.class).getSourceSets();
    for (var file : sourceSets.getByName("test").getAllJava().getFiles()) {
      String normalizedPath =
          file.toPath().toAbsolutePath().normalize().toString().replace('\\', '/');
      if (sharedTableFiles.stream().noneMatch(path -> normalizedPath.endsWith("/" + path)))
        continue;
      try {
        current.put(
            file.toPath().toAbsolutePath().normalize().toString(),
            Hashing.sha256(Files.readAllBytes(file.toPath())));
      } catch (IOException exception) {
        throw new GradleException(
            "Cannot verify checked Java Spec Review source " + file + ".", exception);
      }
    }
    Map<String, String> checked = new TreeMap<>();
    for (var entry : sources.sourceDigests().entrySet()) {
      String normalizedPath = entry.getKey().replace('\\', '/');
      if (sharedTableFiles.stream().anyMatch(path -> normalizedPath.endsWith("/" + path))) {
        checked.put(entry.getKey(), entry.getValue());
      }
    }
    if (checked.size() != sharedTableFiles.size() || !checked.equals(current)) {
      throw new GradleException("Java test sources changed after Spec Review check. Retry Review.");
    }
  }

  private boolean checkedJavaStillCurrent(CompilerReviewSources sources) {
    try {
      Map<String, String> current = new TreeMap<>();
      var sourceSets =
          getProject().getExtensions().getByType(JavaPluginExtension.class).getSourceSets();
      for (var file : sourceSets.getByName("test").getAllJava().getFiles()) {
        current.put(
            file.toPath().toAbsolutePath().normalize().toString(),
            Hashing.sha256(Files.readAllBytes(file.toPath())));
      }
      return !sources.sourceDigests().isEmpty() && sources.sourceDigests().equals(current);
    } catch (IOException | RuntimeException ignored) {
      return false;
    }
  }

  private ApiDescriptionProjection reviewOperationNotes(
      List<AcceptanceContract> contracts,
      ContractDefinition definition,
      CheckedReviewSources checked) {
    Path moduleDirectory = getApprovalModuleDirectory().get().getAsFile().toPath();
    if (!ApiDescriptions.shouldInspect(contracts, moduleDirectory)) {
      return ApiDescriptionProjection.empty();
    }
    if (!checkedJavaStillCurrent(checked.sources())) return ApiDescriptionProjection.empty();
    try {
      return ApiDescriptions.forReview(
          contracts,
          definition,
          apiDescriptionInputs(
              ApiDescriptions.requiresGraphQl(
                  definition,
                  contracts.stream()
                      .map(AcceptanceContract::acId)
                      .collect(java.util.stream.Collectors.toSet()))));
    } catch (RuntimeException ignored) {
      return ApiDescriptionProjection.empty();
    }
  }

  private static JavaClassReview classView(
      String name,
      List<AcceptanceContract> contracts,
      CompilerReviewSources sources,
      Instant generatedAt,
      ApiDescriptionProjection descriptions) {
    var classSource = sources.classes().get(name);
    if (classSource == null) {
      throw new GradleException(
          "Checked Java Spec Review has no class declaration for " + name + ".");
    }
    Map<String, String> titles = new LinkedHashMap<>();
    Map<String, ReviewMethod> methods = new LinkedHashMap<>();
    Map<String, List<ReviewProperty>> properties = new LinkedHashMap<>();
    Map<String, List<StepTemplate>> templates = new LinkedHashMap<>();
    Map<String, String> javadocs = new LinkedHashMap<>();
    Map<String, io.github.samzhu.topplecat.core.ReviewDocument> documents = new LinkedHashMap<>();
    Map<String, Map<String, String>> stepSources = new LinkedHashMap<>();
    List<OperationNote> operationNotes = new ArrayList<>();
    var ordered =
        contracts.stream()
            .sorted(
                Comparator.comparingLong(
                    contract -> acceptanceSource(contract, sources).sourceOffset()))
            .toList();
    for (AcceptanceContract contract : ordered) {
      String acId = contract.acId();
      descriptions.operationNotes().stream()
          .filter(note -> note.site().acId().equals(acId))
          .forEach(operationNotes::add);
      var scenario = contract.scenario();
      var method = acceptanceSource(contract, sources);
      titles.put(acId, contract.title());
      templates.put(acId, scenario.steps());
      javadocs.put(acId, method.javadoc());
      documents.put(acId, method.document());
      methods.put(
          acId,
          new ReviewMethod(
              ScenarioText.render(scenario.steps()),
              method.source(),
              scenario.acceptanceTestMethodIdentity(),
              scenario.sourceRef().file(),
              scenario.sourceRef().line()));
      properties.put(
          acId,
          contract.properties().stream()
              .map(property ->
                  new ReviewProperty(
                      property.title(),
                      property.methodIdentity(),
                      property.sourceRef().file(),
                      property.sourceRef().line(),
                      property.tries(),
                      property.maxDiscards(),
                      property.maxShrinks(),
                      sourceText(sources, property.methodIdentity())))
              .toList());
      Map<String, String> steps = new LinkedHashMap<>();
      scenario
          .steps()
          .forEach(step -> steps.put(step.stepId(), sourceText(sources, step.stepId())));
      stepSources.put(acId, steps);
    }
    List<CaseDefinition> definitions =
        ordered.stream().flatMap(contract -> contract.cases().stream()).toList();
    List<ToppleCaseData> cases =
        definitions.stream()
            .map(testCase ->
                new ToppleCaseData(
                    testCase.caseId(),
                    testCase.acId(),
                    testCase.visibility(),
                    testCase.inputs(),
                    testCase.expected(),
                    Path.of("contract-definition.json")))
            .toList();
    var delivery =
        DeliveryScope.from(
            SelectedSpecScope.forTestClass(name, List.copyOf(titles.keySet())),
            "NOT_RUN",
            "NOT_RUN",
            "NOT_RUN",
            0,
            0);
    ReviewView view =
        ReportViews.withReviewProperties(
            ReportViews.review(
                titles,
                cases,
                methods,
                templates,
                generatedAt,
                delivery,
                new ApiDescriptionProjection(
                    operationNotes,
                    descriptions.queryFilesByAc().entrySet().stream()
                        .filter(entry -> templates.containsKey(entry.getKey()))
                        .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue)))),
            properties);
    view =
        ReportViews.withContractQualityAdvisories(
            view, ContractQualityAdvisor.analyze(definitions));
    return new JavaClassReview(
        name,
        classSource.title(),
        classSource.javadoc(),
        view,
        javadocs,
        stepSources,
        classSource.document(),
        documents);
  }

  private static CompilerReviewSources.MethodSource acceptanceSource(
      AcceptanceContract contract, CompilerReviewSources sources) {
    String identity = contract.scenario().acceptanceTestMethodIdentity();
    var method = sources.methods().get(identity);
    if (method == null) {
      throw new GradleException(
          "Checked Java Spec Review has no declaration for " + identity + ".");
    }
    return method;
  }

  private static String sourceText(CompilerReviewSources sources, String identity) {
    var method = sources.methods().get(identity);
    return method == null ? "" : method.source();
  }

  private static Path path(RegularFileProperty file) {
    return file.get().getAsFile().toPath();
  }
}
