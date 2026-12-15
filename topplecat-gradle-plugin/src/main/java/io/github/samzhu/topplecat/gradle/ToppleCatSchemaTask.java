package io.github.samzhu.topplecat.gradle;

import io.github.samzhu.topplecat.gradle.schema.SchemaGenerator;
import io.github.samzhu.topplecat.gradle.schema.SchemaInventory;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.inject.Inject;
import org.gradle.api.DefaultTask;
import org.gradle.api.GradleException;
import org.gradle.api.file.ConfigurableFileCollection;
import org.gradle.api.file.DirectoryProperty;
import org.gradle.api.file.FileCollection;
import org.gradle.api.provider.ListProperty;
import org.gradle.api.provider.MapProperty;
import org.gradle.api.provider.Property;
import org.gradle.api.tasks.Classpath;
import org.gradle.api.tasks.Input;
import org.gradle.api.tasks.InputFiles;
import org.gradle.api.tasks.Internal;
import org.gradle.api.tasks.OutputDirectory;
import org.gradle.api.tasks.PathSensitive;
import org.gradle.api.tasks.PathSensitivity;
import org.gradle.process.ExecOperations;
import org.gradle.process.JavaExecSpec;
import org.gradle.work.DisableCachingByDefault;
import tools.jackson.databind.json.JsonMapper;

/** Explicitly rebuilds the managed module schema and regenerates shared Java table definitions. */
@DisableCachingByDefault(because = "Schema capture observes the current migration source")
public abstract class ToppleCatSchemaTask extends DefaultTask {
  private static final JsonMapper JSON = JsonMapper.builder().build();
  private final ExecOperations execOperations;

  @Internal
  public abstract DirectoryProperty getModuleDirectory();

  @InputFiles
  @PathSensitive(PathSensitivity.RELATIVE)
  public abstract ConfigurableFileCollection getMainResourceRoots();

  @Input
  public abstract ListProperty<String> getDeclaredDatabaseDrivers();

  @Input
  public abstract ListProperty<String> getNamespaces();

  @Input
  public abstract ListProperty<String> getShareableTables();

  @Input
  public abstract Property<String> getPackageName();

  @Input
  public abstract MapProperty<String, String> getRebuildSettings();

  @Internal
  public abstract org.gradle.api.file.RegularFileProperty getSnapshotFile();

  @Classpath
  public abstract ConfigurableFileCollection getRuntimeClasspath();

  @Internal
  public abstract ConfigurableFileCollection getRebuildRuntimeClasspath();

  @OutputDirectory
  public abstract DirectoryProperty getSchemaOutputDirectory();

  @Inject
  public ToppleCatSchemaTask(ExecOperations execOperations) {
    this.execOperations = execOperations;
    getOutputs().upToDateWhen(ignored -> false);
  }

  @org.gradle.api.tasks.TaskAction
  public void captureAndGenerate() {
    Path module = getModuleDirectory().get().getAsFile().toPath().toAbsolutePath().normalize();
    Path output = getSchemaOutputDirectory().get().getAsFile().toPath();
    Path inventoryPath = output.resolve("inventory.json");
    Path reportPath = output.resolve("report.md");
    try {
      Files.createDirectories(output);
      Files.deleteIfExists(inventoryPath);
      Files.deleteIfExists(reportPath);
      SchemaRebuildDiscovery.Result source =
          SchemaRebuildDiscovery.resolve(
              module,
              getMainResourceRoots().getFiles().stream().map(file -> file.toPath()).toList(),
              getDeclaredDatabaseDrivers().getOrElse(List.of()),
              getRebuildSettings().getOrElse(Map.of()),
              getSnapshotFile().isPresent());
      if (source.kind() == SchemaRebuildDiscovery.Kind.UNMANAGED) {
        Files.writeString(
            reportPath,
            "# ToppleCat schema refresh\n\n"
                + "No Liquibase changelog or explicit snapshot was found. This module is unmanaged;"
                + " no test sources were changed.\n");
        getLogger()
            .lifecycle(
                "ToppleCat schema refresh skipped: no Liquibase changelog or snapshot was found.");
        return;
      }
      SchemaInventory inventory;
      if (source.kind() == SchemaRebuildDiscovery.Kind.SNAPSHOT) {
        if (getNamespaces().getOrElse(List.of()).isEmpty()
            || getShareableTables().getOrElse(List.of()).isEmpty()) {
          throw new GradleException(
              "Explicit snapshot capture requires namespaces and shareableTables");
        }
        Path snapshot = getSnapshotFile().get().getAsFile().toPath();
        if (!Files.isRegularFile(snapshot))
          throw new GradleException("Configured Liquibase snapshot file does not exist");
        inventory =
            io.github.samzhu.topplecat.gradle.schema.SchemaCapture.snapshot(
                snapshot,
                SchemaRebuildDiscovery.sourceIdentity("Liquibase JSON snapshot", module, snapshot),
                getNamespaces().getOrElse(List.of()));
      } else {
        inventory = invokeRebuild(module, output, source);
      }
      JSON.writeValue(inventoryPath.toFile(), inventory);
      boolean fullInventoryRebuild =
          source.kind() == SchemaRebuildDiscovery.Kind.REBUILD
              && getShareableTables().getOrElse(List.of()).isEmpty();
      if (!inventory.gaps().isEmpty() || inventory.tables().isEmpty()) {
        writeReport(
            reportPath,
            inventory,
            List.of(),
            "capture was incomplete; generated sources were retained");
        throw new GradleException(
            "ToppleCat schema capture is incomplete; see " + reportPath.toAbsolutePath());
      }
      List<String> selectedTables = getShareableTables().getOrElse(List.of());
      if (selectedTables.isEmpty()) {
        selectedTables =
            inventory.tables().stream()
                .map(table ->
                    table.schema().isBlank() ? table.name() : table.schema() + "." + table.name())
                .toList();
      }
      List<String> changes = new ArrayList<>();
      changes.addAll(SchemaInventoryDiff.compare(module, inventory, selectedTables));
      changes.addAll(
          SchemaGenerator.generate(
              module,
              getPackageName().getOrElse(""),
              inventory,
              selectedTables,
              fullInventoryRebuild));
      writeReport(
          reportPath,
          inventory,
          changes,
          "review and commit the generated Java diff when appropriate");
      getLogger()
          .lifecycle("ToppleCat schema sources updated; see {}", reportPath.toAbsolutePath());
    } catch (GradleException failure) {
      throw failure;
    } catch (Exception failure) {
      String message = failure.getMessage();
      throw new GradleException(
          "ToppleCat schema refresh failed: "
              + (message == null || message.isBlank()
                  ? "source could not be captured completely"
                  : message),
          failure);
    }
  }

  private SchemaInventory invokeRebuild(
      Path module, Path output, SchemaRebuildDiscovery.Result source) throws Exception {
    Path changelog = source.changelog();
    Map<String, String> settings = new LinkedHashMap<>(getRebuildSettings().getOrElse(Map.of()));
    settings.put("changelog", module.relativize(changelog).toString());
    settings.put("image", settings.getOrDefault("image", SchemaRebuildDiscovery.DEFAULT_IMAGE));
    settings.put("driver", source.driverVersion());
    settings.put(
        "liquibaseVersion",
        settings.getOrDefault("liquibaseVersion", SchemaRebuildDiscovery.DEFAULT_LIQUIBASE));
    Path input = Files.createTempFile(output, ".schema-worker-", ".json");
    Path resultFile = Files.createTempFile(output, ".schema-result-", ".json");
    try {
      Map<String, Object> config = new LinkedHashMap<>();
      config.put("mode", "REBUILD");
      config.put("moduleDir", module.toString());
      config.put(
          "sourceName",
          SchemaRebuildDiscovery.sourceIdentity("Liquibase migrations", module, changelog));
      config.put("namespaces", getNamespaces().getOrElse(List.of()));
      config.put("rebuildSettings", settings);
      config.put(
          "rebuildClasspath",
          getRebuildRuntimeClasspath().getFiles().stream()
              .map(file -> file.toPath().toString())
              .toList());
      JSON.writeValue(input.toFile(), config);
      ByteArrayOutputStream errors = new ByteArrayOutputStream();
      var result =
          execOperations.javaexec(spec ->
              configureWorker(spec, getRuntimeClasspath(), module, input, resultFile, errors));
      if (result.getExitValue() != 0 || !Files.isRegularFile(resultFile)) {
        String diagnostic =
            errors
                .toString(StandardCharsets.UTF_8)
                .lines()
                .filter(line -> line.startsWith("TOPPLECAT_SCHEMA_FAILURE["))
                .findFirst()
                .orElse("Isolated Liquibase rebuild failed; worker details were omitted.");
        throw new GradleException(diagnostic);
      }
      return JSON.readValue(resultFile.toFile(), SchemaInventory.class);
    } finally {
      Files.deleteIfExists(input);
      Files.deleteIfExists(resultFile);
    }
  }

  private static void configureWorker(
      JavaExecSpec spec,
      FileCollection classpath,
      Path module,
      Path input,
      Path output,
      OutputStream errors) {
    spec.setClasspath(classpath);
    spec.setWorkingDir(module.toFile());
    spec.getMainClass().set(ToppleCatSchemaWorker.class.getName());
    spec.args(input.toString(), output.toString());
    spec.setStandardOutput(OutputStream.nullOutputStream());
    spec.setErrorOutput(errors);
    spec.setIgnoreExitValue(true);
  }

  static void writeReport(
      Path report, SchemaInventory inventory, List<String> changes, String nextAction)
      throws IOException {
    List<String> lines = new ArrayList<>();
    lines.add("# ToppleCat schema refresh");
    lines.add("");
    lines.add("- Source: " + inventory.source());
    lines.add("- Application namespaces: " + String.join(", ", inventory.namespaces()));
    lines.add("- Tables observed: " + inventory.tables().size());
    lines.add("- Observation: " + (inventory.gaps().isEmpty() ? "complete" : "incomplete"));
    lines.add("- Next action: " + nextAction);
    Object warnings = inventory.objects().get("defaultWarnings");
    if (warnings instanceof List<?> entries && !entries.isEmpty()) {
      lines.add("");
      lines.add("## Normalized default expression warnings");
      lines.add("");
      lines.add(
          "The selected source returned normalized expressions. This report does not preserve or"
              + " claim the original SQL.");
      entries.forEach(warning -> lines.add("- " + warning));
    }
    if (!inventory.gaps().isEmpty()) {
      lines.add("");
      lines.add("## Coverage gaps");
      lines.add("");
      inventory.gaps().forEach(gap -> lines.add("- " + gap));
    }
    if (!changes.isEmpty()) {
      lines.add("");
      lines.add("## Schema differences and generated source changes");
      lines.add("");
      changes.forEach(change -> lines.add("- " + change));
    }
    Files.writeString(report, String.join("\n", lines) + "\n");
  }
}
