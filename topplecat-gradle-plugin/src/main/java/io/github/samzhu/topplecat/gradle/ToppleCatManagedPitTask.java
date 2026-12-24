package io.github.samzhu.topplecat.gradle;

import io.github.samzhu.topplecat.core.CompilerScenarioDescriptor;
import io.github.samzhu.topplecat.core.SelectedSpecScope;
import io.github.samzhu.topplecat.core.SelectedSpecScopeJson;
import io.github.samzhu.topplecat.junit.ToppleJunit;
import io.github.samzhu.topplecat.pitest.ToppleCatManagedMutationProfile;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import javax.inject.Inject;
import org.gradle.api.DefaultTask;
import org.gradle.api.GradleException;
import org.gradle.api.file.ConfigurableFileCollection;
import org.gradle.api.file.DirectoryProperty;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.provider.ListProperty;
import org.gradle.api.provider.Property;
import org.gradle.api.provider.SetProperty;
import org.gradle.api.tasks.Internal;
import org.gradle.api.tasks.TaskAction;
import org.gradle.process.ExecOperations;

/**
 * ToppleCat's formal PIT producer.
 *
 * <p>This intentionally is not a {@code PitestTask}. A consumer commonly applies project-wide
 * {@code tasks.withType(PitestTask)} conventions for its own mutation workflow. Formal Verify must
 * not inherit those conventions: its producer, target methods, report location, runtime, output
 * matrix, and managed profile belong solely to ToppleCat.
 */
public abstract class ToppleCatManagedPitTask extends DefaultTask {
  private final ExecOperations execOperations;

  @Inject
  public ToppleCatManagedPitTask(ExecOperations execOperations) {
    this.execOperations = execOperations;
  }

  @Internal
  public abstract DirectoryProperty getReportDirectory();

  @Internal
  public abstract SetProperty<String> getTargetClasses();

  @Internal
  public abstract DirectoryProperty getDescriptorDirectory();

  @org.gradle.api.tasks.InputFile
  @org.gradle.api.tasks.PathSensitive(org.gradle.api.tasks.PathSensitivity.NONE)
  public abstract RegularFileProperty getSelectedSpecScopeFile();

  @Internal
  public abstract DirectoryProperty getWorkingDirectory();

  @Internal
  public abstract ConfigurableFileCollection getSourceDirectories();

  @Internal
  public abstract ConfigurableFileCollection getMutableCodePaths();

  @Internal
  public abstract ConfigurableFileCollection getAdditionalClasspath();

  @Internal
  public abstract RegularFileProperty getAdditionalClasspathFile();

  @Internal
  public abstract ConfigurableFileCollection getLaunchClasspath();

  @Internal
  public abstract RegularFileProperty getRunIdFile();

  @Internal
  public abstract Property<Boolean> getFormalVerifyRun();

  @Internal
  public abstract ListProperty<String> getChildProcessJvmArgs();

  @TaskAction
  public void runManagedPit() {
    Path report = getReportDirectory().get().getAsFile().toPath().resolve("mutations.xml");
    Path progressServiceDirectory = prepareProgressService(this::getTemporaryDir);
    Path observation = ManagedPitObservation.pathForReportDirectory(report.getParent());
    ManagedPitObservation.clear(observation);
    String currentRunId = runId();
    AcceptanceTestTargets targets;
    try {
      targets = acceptanceTestTargets();
    } catch (AmbiguousSelectedAcceptanceMethods exception) {
      ManagedPitObservation.writePreparationFailure(observation, currentRunId);
      throw exception;
    }
    writeAdditionalClasspath();
    execOperations.javaexec(specification -> {
      specification.getMainClass().set(ManagedPitLauncher.class.getName());
      specification.setClasspath(getLaunchClasspath());
      if (progressServiceDirectory != null) {
        specification.classpath(progressServiceDirectory.toFile());
      }
      specification.setWorkingDir(getWorkingDirectory().get().getAsFile());
      specification.args(
          ManagedPitLauncher.arguments(
              observation, currentRunId, arguments(targets, progressServiceDirectory != null)));
    });
    writeEmptyMutationMatrixWhenPitFoundNoMutants(report);
  }

  static Path prepareProgressService(Supplier<File> temporaryDirectory) {
    try {
      Path directory = temporaryDirectory.get().toPath().resolve("managed-progress-service");
      Path service =
          directory.resolve(
              "META-INF/services/org.pitest.mutationtest.MutationResultListenerFactory");
      Files.createDirectories(service.getParent());
      Files.writeString(
          service, "io.github.samzhu.topplecat.gradle.ManagedPitProgressListenerFactory\n");
      return directory;
    } catch (IOException | RuntimeException exception) {
      // If the private service cannot be prepared, PIT still runs with its existing XML output.
      return null;
    }
  }

  private String runId() {
    if (!getFormalVerifyRun().getOrElse(false)) {
      return null;
    }
    Path runId = getRunIdFile().get().getAsFile().toPath();
    try {
      if (Files.isRegularFile(runId) && !Files.isSymbolicLink(runId) && Files.size(runId) <= 64) {
        try (var input = Files.newInputStream(runId)) {
          String value =
              new String(input.readNBytes(65), java.nio.charset.StandardCharsets.UTF_8).trim();
          if (ManagedPitObservation.isRunId(value)) {
            return value;
          }
        }
      }
    } catch (IOException | SecurityException ignored) {
      return null;
    }
    return null;
  }

  private List<String> arguments(AcceptanceTestTargets targets, boolean progressEnabled) {
    List<String> arguments = new ArrayList<>();
    arguments.add("--reportDir=" + getReportDirectory().get().getAsFile());
    arguments.add("--targetClasses=" + String.join(",", new TreeSet<>(getTargetClasses().get())));
    arguments.add("--targetTests=" + String.join(",", targets.classes()));
    arguments.add("--includedTestMethods=" + String.join(",", targets.methods()));
    arguments.add("--mutators=" + String.join(",", ToppleCatManagedMutationProfile.operatorIds()));
    arguments.add(
        "--outputFormats=XML"
            + (progressEnabled ? "," + ManagedPitProgressListenerFactory.FORMAT_NAME : ""));
    arguments.add("--fullMutationMatrix=true");
    arguments.add("--timestampedReports=false");
    arguments.add("--failWhenNoMutations=false");
    arguments.add("--mutationThreshold=0");
    arguments.add("--coverageThreshold=0");
    arguments.add("--testStrengthThreshold=0");
    arguments.add("--classPathFile=" + getAdditionalClasspathFile().get().getAsFile());
    arguments.add("--sourceDirs=" + commaSeparatedPaths(getSourceDirectories()));
    arguments.add("--mutableCodePaths=" + commaSeparatedPaths(getMutableCodePaths()));
    List<String> jvmArgs = new ArrayList<>(getChildProcessJvmArgs().get());
    String scopePath =
        targets.scoped() ? getSelectedSpecScopeFile().get().getAsFile().getAbsolutePath() : "";
    jvmArgs.add("-D" + ToppleJunit.SELECTED_SCOPE_FILE_PROPERTY + "=" + scopePath);
    arguments.add("--jvmArgs=" + String.join(",", jvmArgs));
    return List.copyOf(arguments);
  }

  private AcceptanceTestTargets acceptanceTestTargets() {
    SelectedSpecScope scope;
    Set<String> selectedAcIds;
    try {
      scope =
          SelectedSpecScopeJson.read(
              Files.readString(getSelectedSpecScopeFile().get().getAsFile().toPath()));
      selectedAcIds = Set.copyOf(scope.acceptanceConditionIds());
    } catch (IOException | RuntimeException exception) {
      throw new GradleException(
          "ToppleCat managed PIT could not read the selected Delivery Scope.", exception);
    }
    List<CompilerScenarioDescriptor> descriptors =
        CompilerDescriptorReader.read(List.of(getDescriptorDirectory().get().getAsFile().toPath()));
    rejectAmbiguousSelectedOverloads(scope, selectedAcIds, descriptors);

    Set<String> classes = new TreeSet<>();
    Set<String> methods = new TreeSet<>();
    for (CompilerScenarioDescriptor descriptor : descriptors) {
      if (scope.selected() && !selectedAcIds.contains(descriptor.acId())) {
        continue;
      }
      classes.add(descriptor.declaringBinaryName());
      methods.add(descriptor.methodName());
    }
    if (classes.isEmpty() || methods.isEmpty()) {
      throw new GradleException(
          "ToppleCat compiler emitted no public @ToppleAcceptanceTest descriptors for PIT.");
    }
    return new AcceptanceTestTargets(List.copyOf(classes), List.copyOf(methods), scope.selected());
  }

  /**
   * PIT's JUnit 5 producer cannot select a compiler-defined Acceptance Method by its JVM
   * descriptor. A selected delivery must therefore stop before PIT when its target test class also
   * contains an unselected public Acceptance Method.
   */
  private static void rejectAmbiguousSelectedOverloads(
      SelectedSpecScope scope,
      Set<String> selectedAcIds,
      List<CompilerScenarioDescriptor> descriptors) {
    if (!scope.selected()) {
      return;
    }
    Map<String, List<CompilerScenarioDescriptor>> descriptorsByClass = new HashMap<>();
    for (CompilerScenarioDescriptor descriptor : descriptors) {
      descriptorsByClass
          .computeIfAbsent(descriptor.declaringBinaryName(), ignored -> new ArrayList<>())
          .add(descriptor);
    }
    for (Map.Entry<String, List<CompilerScenarioDescriptor>> entry :
        descriptorsByClass.entrySet()) {
      boolean selected =
          entry.getValue().stream()
              .anyMatch(descriptor -> selectedAcIds.contains(descriptor.acId()));
      boolean unselected =
          entry.getValue().stream()
              .anyMatch(descriptor -> !selectedAcIds.contains(descriptor.acId()));
      if (selected && unselected) {
        throw new AmbiguousSelectedAcceptanceMethods(
            "ToppleCat managed PIT cannot safely target selected Acceptance Methods when "
                + entry.getKey()
                + " has both selected and unselected Acceptance Methods. PIT cannot filter its "
                + "JUnit 5 producer by compiler method descriptor, so select every Acceptance "
                + "Method in that class or move the selected ACs to a dedicated class.");
      }
    }
  }

  private void writeAdditionalClasspath() {
    Path classpathFile = getAdditionalClasspathFile().get().getAsFile().toPath();
    try {
      Files.createDirectories(classpathFile.getParent());
      // Preserve Gradle's lookup order when application resources and dependencies share a name.
      Files.writeString(
          classpathFile,
          getAdditionalClasspath().getFiles().stream()
              .map(File::getAbsolutePath)
              .collect(Collectors.joining(System.lineSeparator())));
    } catch (IOException exception) {
      throw new GradleException(
          "ToppleCat managed PIT producer could not write its test runtime classpath.", exception);
    }
  }

  private static String commaSeparatedPaths(ConfigurableFileCollection files) {
    return files.getFiles().stream()
        .map(File::getAbsolutePath)
        .sorted()
        .reduce((left, right) -> left + "," + right)
        .orElse("");
  }

  private static void writeEmptyMutationMatrixWhenPitFoundNoMutants(Path report) {
    if (Files.isRegularFile(report)) {
      return;
    }
    try {
      Files.createDirectories(report.getParent());
      Files.writeString(report, "<mutations></mutations>\n");
    } catch (IOException exception) {
      throw new GradleException(
          "ToppleCat managed PIT producer could not record its zero-mutant matrix.", exception);
    }
  }

  private record AcceptanceTestTargets(
      List<String> classes, List<String> methods, boolean scoped) {}

  private static final class AmbiguousSelectedAcceptanceMethods extends GradleException {
    private AmbiguousSelectedAcceptanceMethods(String message) {
      super(message);
    }
  }
}
