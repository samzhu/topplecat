package io.github.samzhu.topplecat.gradle;

import io.github.samzhu.topplecat.gradle.schema.Rebuild;
import io.github.samzhu.topplecat.gradle.schema.SchemaInventory;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import tools.jackson.databind.json.JsonMapper;

/** Runs Liquibase and PostgreSQL libraries in a child JVM isolated from project runtime classes. */
public final class ToppleCatSchemaWorker {
  private static final JsonMapper JSON = JsonMapper.builder().build();

  private ToppleCatSchemaWorker() {}

  @SuppressWarnings("unchecked")
  public static void main(String[] args) throws Exception {
    if (args.length != 2)
      throw new IllegalArgumentException("Expected worker input and output paths");
    Map<String, Object> config = JSON.readValue(Path.of(args[0]).toFile(), Map.class);
    if (!"REBUILD".equals(config.get("mode")))
      throw new IllegalArgumentException("Unsupported isolated schema worker operation");
    Map<String, String> settings = (Map<String, String>) config.get("rebuildSettings");
    List<String> paths = (List<String>) config.get("rebuildClasspath");
    URL[] urls =
        paths.stream()
            .map(Path::of)
            .map(path -> {
              try {
                return path.toUri().toURL();
              } catch (Exception failure) {
                throw new IllegalArgumentException("Invalid plugin schema runtime path", failure);
              }
            })
            .toArray(URL[]::new);
    Thread thread = Thread.currentThread();
    ClassLoader previous = thread.getContextClassLoader();
    try (URLClassLoader runtime = new URLClassLoader(urls, Rebuild.class.getClassLoader())) {
      thread.setContextClassLoader(runtime);
      SchemaInventory inventory;
      try {
        inventory =
            Rebuild.run(
                Path.of((String) config.get("moduleDir")),
                settings,
                (String) config.get("sourceName"),
                (List<String>) config.get("namespaces"));
      } finally {
        thread.setContextClassLoader(previous);
      }
      JSON.writeValue(Path.of(args[1]).toFile(), inventory);
    } catch (Throwable failure) {
      System.err.println(failureMessage(failure));
      if (failure instanceof Exception exception) throw exception;
      if (failure instanceof Error error) throw error;
      throw new IllegalStateException("Schema worker failed", failure);
    }
  }

  static String failureMessage(Throwable failure) {
    for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
      if (cause instanceof Rebuild.ContainerStartupFailure) {
        return "TOPPLECAT_SCHEMA_FAILURE[REBUILD_FAILED]: Disposable PostgreSQL container creation"
                   + " or startup failed; check Docker availability and permissions, then verify"
                   + " the pinned PostgreSQL image is available.";
      }
    }
    return "TOPPLECAT_SCHEMA_FAILURE[REBUILD_FAILED]: The disposable PostgreSQL rebuild did not"
               + " complete; check the Liquibase migration configuration. Connection and container"
               + " details were omitted.";
  }
}
