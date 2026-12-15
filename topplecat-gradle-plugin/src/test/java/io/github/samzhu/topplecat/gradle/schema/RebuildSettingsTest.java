package io.github.samzhu.topplecat.gradle.schema;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.jar.JarOutputStream;
import org.gradle.api.artifacts.Configuration;
import org.gradle.testfixtures.ProjectBuilder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RebuildSettingsTest {
  @TempDir Path repository;

  @Test
  void runtimeClasspathIsIsolatedAndRemainsUnresolvedUntilConsumed() {
    var project = ProjectBuilder.builder().build();

    var runtime = (Configuration) SchemaRebuildRuntime.classpath(project, Map.of());

    assertEquals(Configuration.State.UNRESOLVED, runtime.getState());
    assertTrue(runtime.isCanBeResolved());
    assertTrue(
        runtime.getDependencies().stream()
            .anyMatch(dependency ->
                dependency.getGroup().equals("org.testcontainers")
                    && dependency.getName().equals("testcontainers-postgresql")
                    && dependency.getVersion().equals("2.0.5")));
    assertTrue(
        runtime.getDependencies().stream()
            .anyMatch(dependency ->
                dependency.getGroup().equals("org.postgresql")
                    && dependency.getName().equals("postgresql")
                    && dependency.getVersion().equals("42.7.14")));
    assertTrue(
        runtime.getDependencies().stream()
            .anyMatch(dependency ->
                dependency.getGroup().equals("org.liquibase")
                    && dependency.getName().equals("liquibase-core")
                    && dependency.getVersion().equals("5.0.4")));
  }

  @Test
  void resolvesOptionalLibrariesFromTheProjectsConfiguredRepository() throws Exception {
    var project = ProjectBuilder.builder().build();
    project.getRepositories().maven(repository -> repository.setUrl(this.repository.toUri()));
    publish("org.testcontainers", "testcontainers-postgresql", "2.0.5");
    publish("org.postgresql", "postgresql", "42.7.14");
    publish("org.liquibase", "liquibase-core", "5.0.4");

    var runtime = SchemaRebuildRuntime.classpath(project, Map.of());
    var files = runtime.getFiles();

    assertEquals(3, files.size());
    assertTrue(files.stream().allMatch(file -> file.toPath().startsWith(repository)));
  }

  @Test
  void rejectsExternalConnectionSettingsAndUnknownKeys() {
    var external =
        assertThrows(
            IllegalArgumentException.class,
            () -> Rebuild.runtimeVersions(Map.of("jdbcUrl", "jdbc:postgresql://host/db")));
    assertTrue(external.getMessage().contains("does not accept a JDBC URL"));

    var credential =
        assertThrows(
            IllegalArgumentException.class,
            () -> Rebuild.runtimeVersions(Map.of("password", "secret")));
    assertTrue(credential.getMessage().contains("Unknown Rebuild setting 'password'"));

    var unknown =
        assertThrows(
            IllegalArgumentException.class,
            () -> Rebuild.runtimeVersions(Map.of("customResolver", "enabled")));
    assertTrue(unknown.getMessage().contains("Unknown Rebuild setting 'customResolver'"));
  }

  @Test
  void acceptsOnlyFixedVersionCoordinates() {
    for (var value : java.util.List.of("42.+", "42.7.14-SNAPSHOT", "latest.release")) {
      var error =
          assertThrows(
              IllegalArgumentException.class,
              () -> Rebuild.runtimeVersions(Map.of("driver", value)));
      assertTrue(error.getMessage().contains("Invalid version"));
    }
  }

  private void publish(String group, String artifact, String version) throws Exception {
    var directory = repository.resolve(group.replace('.', '/')).resolve(artifact).resolve(version);
    Files.createDirectories(directory);
    var pom =
        "<project><modelVersion>4.0.0</modelVersion><groupId>"
            + group
            + "</groupId><artifactId>"
            + artifact
            + "</artifactId><version>"
            + version
            + "</version></project>";
    Files.writeString(directory.resolve(artifact + "-" + version + ".pom"), pom);
    try (var jar =
        new JarOutputStream(
            Files.newOutputStream(directory.resolve(artifact + "-" + version + ".jar")))) {
      jar.finish();
    }
  }
}
