package io.github.samzhu.topplecat.gradle;

import io.github.samzhu.topplecat.core.CompilerScenarioDescriptor;
import io.github.samzhu.topplecat.core.Hashing;
import io.github.samzhu.topplecat.junit.CompilerReviewSources;
import io.github.samzhu.topplecat.junit.ToppleAcceptanceProcessor;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;
import org.gradle.api.DefaultTask;
import org.gradle.api.GradleException;
import org.gradle.api.file.ConfigurableFileCollection;
import org.gradle.api.file.DirectoryProperty;
import org.gradle.api.provider.Property;
import org.gradle.api.tasks.Input;
import org.gradle.api.tasks.InputFiles;
import org.gradle.api.tasks.OutputDirectory;
import org.gradle.api.tasks.PathSensitive;
import org.gradle.api.tasks.PathSensitivity;
import org.gradle.api.tasks.TaskAction;

/**
 * Gradle-safe compiler fallback for scenario descriptors.
 *
 * <p>Gradle wraps annotation-processing environments, which prevents the JDK's Trees API from
 * obtaining a compiler context. This task invokes the public JavaCompiler API directly with {@code
 * -proc:only}; the same ToppleAcceptanceProcessor therefore still receives a real javac AST and
 * resolved symbols, without relying on a regex parser.
 */
public abstract class ToppleCatCompileContractsTask extends DefaultTask {
  @InputFiles
  @PathSensitive(PathSensitivity.RELATIVE)
  public abstract ConfigurableFileCollection getSourceFiles();

  @InputFiles
  @PathSensitive(PathSensitivity.RELATIVE)
  public abstract ConfigurableFileCollection getCompileClasspath();

  @Input
  public abstract Property<Boolean> getReviewSources();

  public ToppleCatCompileContractsTask() {
    getReviewSources().convention(false);
  }

  @OutputDirectory
  public abstract DirectoryProperty getDescriptorClassesDirectory();

  @TaskAction
  public void compileContracts() {
    Path output = getDescriptorClassesDirectory().get().getAsFile().toPath();
    clean(output);
    List<Path> sources =
        getSourceFiles().getFiles().stream()
            .map(file -> file.toPath())
            .filter(path -> path.toString().endsWith(".java"))
            .sorted()
            .toList();
    if (sources.isEmpty()) {
      return;
    }
    JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
    if (compiler == null) {
      throw new GradleException(
          "ToppleCat requires a full JDK 25 with a Java compiler to validate "
              + "@ToppleAcceptanceTest scenarios; a JRE is not sufficient.");
    }
    DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
    // Keep Gradle's daemon-shared jar classpath handles open; closing this manager can invalidate
    // the archive file systems needed by the Seal-time javac source-closure pass.
    StandardJavaFileManager files = compiler.getStandardFileManager(diagnostics, null, null);
    List<String> options =
        new ArrayList<>(
            List.of(
                "-proc:only",
                "-classpath",
                classpath(
                    getCompileClasspath().getFiles().stream().map(file -> file.toPath()).toList()),
                "-processorpath",
                classpath(
                    List.of(
                        codeSource(ToppleAcceptanceProcessor.class),
                        codeSource(CompilerScenarioDescriptor.class))),
                "-processor",
                ToppleAcceptanceProcessor.class.getName(),
                "-d",
                output.toString()));
    boolean review = getReviewSources().get();
    java.util.Map<String, String> sourceDigests =
        review ? sourceDigests(sources) : java.util.Map.of();
    if (review) {
      options.add("-A" + CompilerReviewSources.OPTION + "=true");
    }
    boolean success =
        Boolean.TRUE.equals(
            compiler
                .getTask(
                    null,
                    files,
                    diagnostics,
                    options,
                    null,
                    files.getJavaFileObjectsFromPaths(sources))
                .call());
    if (!success) {
      throw new GradleException(
          "ToppleCat compiler validation failed:\n" + diagnostics(diagnostics));
    }
    if (review && !sourceDigests.equals(sourceDigests(sources))) {
      clean(output);
      throw new GradleException(
          "Java test sources changed during Spec Review compilation. Retry Review.");
    }
    if (review) {
      try {
        CompilerReviewSources.bindSourceDigests(output, sourceDigests);
      } catch (IOException exception) {
        clean(output);
        throw new GradleException(
            "Cannot bind Java test sources to the checked Spec Review.", exception);
      }
    }
  }

  private static java.util.Map<String, String> sourceDigests(List<Path> sources) {
    java.util.Map<String, String> digests = new java.util.TreeMap<>();
    for (Path source : sources) {
      try {
        digests.put(
            source.toAbsolutePath().normalize().toString(),
            Hashing.sha256(Files.readAllBytes(source)));
      } catch (IOException exception) {
        throw new GradleException("Cannot read Java test source " + source, exception);
      }
    }
    return java.util.Map.copyOf(digests);
  }

  private static String classpath(List<Path> files) {
    return files.stream()
        .map(Path::toString)
        .collect(Collectors.joining(java.io.File.pathSeparator));
  }

  private static Path codeSource(Class<?> type) {
    try {
      return Path.of(type.getProtectionDomain().getCodeSource().getLocation().toURI());
    } catch (Exception exception) {
      throw new GradleException(
          "ToppleCat cannot locate compiler dependency " + type.getName(), exception);
    }
  }

  private static String diagnostics(DiagnosticCollector<JavaFileObject> diagnostics) {
    return diagnostics.getDiagnostics().stream()
        .map(Diagnostic::toString)
        .collect(Collectors.joining("\n"));
  }

  private static void clean(Path output) {
    try {
      if (Files.exists(output)) {
        try (Stream<Path> paths = Files.walk(output)) {
          for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
            Files.deleteIfExists(path);
          }
        }
      }
      Files.createDirectories(output);
    } catch (IOException exception) {
      throw new GradleException(
          "Cannot prepare ToppleCat compiler descriptor output "
              + output
              + ": "
              + exception.getMessage(),
          exception);
    }
  }
}
