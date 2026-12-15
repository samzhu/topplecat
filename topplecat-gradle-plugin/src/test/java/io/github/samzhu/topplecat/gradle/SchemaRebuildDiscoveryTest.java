package io.github.samzhu.topplecat.gradle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SchemaRebuildDiscoveryTest {
  @TempDir Path module;

  @Test
  void recognizesSpringYamlClasspathRootAndUsesPinnedDriverForVersionlessRuntimeDeclaration()
      throws Exception {
    Path resources = module.resolve("src/main/resources");
    Path changelog = resources.resolve("db/changelog/custom-master.yaml");
    Files.createDirectories(changelog.getParent());
    Files.writeString(changelog, "databaseChangeLog: []\n");
    Path application = resources.resolve("application.yml");
    Files.writeString(
        application,
        "spring:\n  liquibase:\n    change-log: \"classpath:/db/changelog/custom-master.yaml\"\n");

    var result =
        SchemaRebuildDiscovery.resolve(
            module, List.of(resources), List.of("org.postgresql:postgresql"), Map.of(), false);

    assertEquals(SchemaRebuildDiscovery.Kind.REBUILD, result.kind());
    assertEquals(changelog.toAbsolutePath().normalize(), result.changelog());
    assertEquals("42.7.14", result.driverVersion());
  }

  @Test
  void unresolvedLiquibaseParametersFailBeforeFallback() throws Exception {
    Path resources = module.resolve("src/main/resources");
    Path defaultRoot = resources.resolve("db/changelog/db.changelog-master.yaml");
    Files.createDirectories(defaultRoot.getParent());
    Files.writeString(defaultRoot, "databaseChangeLog: []\n");
    Files.writeString(
        resources.resolve("application.yaml"),
        "spring:\n  liquibase:\n    change-log: \"classpath:/db/changelog/${CHANGELOG}.yaml\"\n");

    var error =
        assertThrows(
            IllegalArgumentException.class,
            () ->
                SchemaRebuildDiscovery.resolve(
                    module,
                    List.of(resources),
                    List.of("org.postgresql:postgresql"),
                    Map.of(),
                    false));

    assertEquals(
        "Liquibase changelog declaration contains an unresolved parameter", error.getMessage());
  }

  @Test
  void sourceIdentityChangesWithTheModuleRelativeEntryPointWithoutExposingItsPath() {
    Path first = module.resolve("src/main/resources/db/changelog/first.yaml");
    Path second = module.resolve("src/main/resources/db/changelog/second.yaml");

    String firstIdentity =
        SchemaRebuildDiscovery.sourceIdentity("Liquibase migrations", module, first);
    String secondIdentity =
        SchemaRebuildDiscovery.sourceIdentity("Liquibase migrations", module, second);

    org.junit.jupiter.api.Assertions.assertNotEquals(firstIdentity, secondIdentity);
    org.junit.jupiter.api.Assertions.assertFalse(firstIdentity.contains("first.yaml"));
    org.junit.jupiter.api.Assertions.assertFalse(secondIdentity.contains("second.yaml"));
  }

  @Test
  void aDriverDeclaredOnlyForTestsIsNotAcceptedAsEngineEvidence() throws Exception {
    Path root = module.resolve("src/main/resources/db/changelog/master.yaml");
    Files.createDirectories(root.getParent());
    Files.writeString(root, "databaseChangeLog: []\n");

    var error =
        assertThrows(
            IllegalArgumentException.class,
            () ->
                SchemaRebuildDiscovery.resolve(
                    module,
                    List.of(module.resolve("src/main/resources")),
                    List.of(),
                    Map.of(),
                    false));

    assertEquals(
        "A PostgreSQL Liquibase changelog was found, but no PostgreSQL JDBC driver is declared in"
            + " the project",
        error.getMessage());
  }
}
