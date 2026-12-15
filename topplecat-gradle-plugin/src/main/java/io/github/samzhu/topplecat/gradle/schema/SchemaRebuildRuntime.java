package io.github.samzhu.topplecat.gradle.schema;

import java.util.Map;
import org.gradle.api.Project;
import org.gradle.api.file.FileCollection;

/** Resolves optional libraries used only by an explicitly selected schema rebuild. */
public final class SchemaRebuildRuntime {
  private static final String TESTCONTAINERS = "org.testcontainers:testcontainers-postgresql:2.0.5";

  private SchemaRebuildRuntime() {}

  /** Returns a lazy, isolated dependency collection resolved through the project's repositories. */
  public static FileCollection classpath(Project project, Map<String, String> settings) {
    var versions = Rebuild.runtimeVersions(settings);
    var dependencies = project.getDependencies();
    var runtime =
        project
            .getConfigurations()
            .detachedConfiguration(
                dependencies.create(TESTCONTAINERS),
                dependencies.create("org.postgresql:postgresql:" + versions.driver()),
                dependencies.create("org.liquibase:liquibase-core:" + versions.liquibase()));
    runtime.setDescription("Optional ToppleCat schema rebuild runtime");
    return runtime;
  }
}
