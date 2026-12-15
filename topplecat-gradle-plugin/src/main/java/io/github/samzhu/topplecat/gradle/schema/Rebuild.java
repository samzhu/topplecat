package io.github.samzhu.topplecat.gradle.schema;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;
import javax.sql.DataSource;
import tools.jackson.databind.ObjectMapper;

public final class Rebuild {
  private static final Pattern VERSION = Pattern.compile("[0-9]+(?:\\.[0-9]+){1,3}");
  private static final Pattern IMAGE =
      Pattern.compile("postgres:[A-Za-z0-9._-]+@sha256:[a-fA-F0-9]{64}");
  private static final java.util.Set<String> SETTINGS =
      java.util.Set.of(
          "changelog",
          "image",
          "driver",
          "liquibaseVersion",
          "startupTimeoutSeconds",
          "updateTimeoutSeconds",
          "contexts",
          "labels",
          "parameters");

  private Rebuild() {}

  public static SchemaInventory run(
      Path moduleDir, Map<String, String> settings, String source, List<String> namespaces)
      throws Exception {
    return run(moduleDir, settings, source, namespaces, UUID.randomUUID().toString());
  }

  static SchemaInventory run(
      Path moduleDir,
      Map<String, String> settings,
      String source,
      List<String> namespaces,
      String containerLabel)
      throws Exception {
    return run(moduleDir, settings, source, namespaces, containerLabel, Rebuild::closeContainer);
  }

  static SchemaInventory run(
      Path moduleDir,
      Map<String, String> settings,
      String source,
      List<String> namespaces,
      String containerLabel,
      ContainerCloseOperation closeOperation)
      throws Exception {
    runtimeVersions(settings);
    var module = moduleDir.toRealPath();
    var changelog = resolveChangelog(module, required(settings, "changelog"));
    var image = required(settings, "image");
    if (!IMAGE.matcher(image).matches()) {
      throw new IllegalArgumentException("Rebuild requires a pinned PostgreSQL image digest");
    }
    if (namespaces != null && namespaces.stream().anyMatch(s -> !hasText(s))) {
      throw new IllegalArgumentException("Rebuild namespaces cannot contain a blank value");
    }
    var requestedNamespaces = namespaces == null ? List.<String>of() : List.copyOf(namespaces);
    if (Thread.currentThread().isInterrupted()) {
      throw new InterruptedException("Schema rebuild was cancelled before container startup");
    }

    var loader = Thread.currentThread().getContextClassLoader();
    if (loader == null) {
      throw new IllegalStateException("Schema rebuild requires its isolated runtime classpath");
    }
    return capture(
        loader,
        image,
        module,
        changelog,
        settings,
        source,
        requestedNamespaces,
        containerLabel,
        closeOperation);
  }

  @FunctionalInterface
  interface ContainerCloseOperation {
    void close(Object container) throws Exception;
  }

  public static final class ContainerStartupFailure extends Exception {
    public ContainerStartupFailure(Throwable cause) {
      super("Disposable PostgreSQL container startup failed", cause);
    }
  }

  static void closeContainer(Object container) throws Exception {
    invoke(container, "close");
  }

  static RuntimeVersions runtimeVersions(Map<String, String> settings) {
    Objects.requireNonNull(settings, "settings");
    if (settings.containsKey("jdbcUrl")) {
      throw new IllegalArgumentException(
          "Rebuild does not accept a JDBC URL; it only updates its newly created database");
    }
    for (var key : settings.keySet()) {
      if (!SETTINGS.contains(key)) {
        throw new IllegalArgumentException("Unknown Rebuild setting '" + key + "'");
      }
    }
    return new RuntimeVersions(
        version(settings.getOrDefault("driver", "42.7.14"), "driver"),
        version(settings.getOrDefault("liquibaseVersion", "5.0.4"), "liquibaseVersion"));
  }

  record RuntimeVersions(String driver, String liquibase) {}

  private static SchemaInventory capture(
      ClassLoader loader,
      String image,
      Path module,
      Path changelog,
      Map<String, String> settings,
      String source,
      List<String> namespaces,
      String containerLabel,
      ContainerCloseOperation closeOperation)
      throws Exception {
    Object container;
    try {
      var imageType = loader.loadClass("org.testcontainers.utility.DockerImageName");
      var parsedImage = imageType.getMethod("parse", String.class).invoke(null, image);
      var compatibleImage = invoke(parsedImage, "asCompatibleSubstituteFor", "postgres");
      var containerType = loader.loadClass("org.testcontainers.postgresql.PostgreSQLContainer");
      container = containerType.getConstructor(imageType).newInstance(compatibleImage);
    } catch (Throwable failure) {
      throw new ContainerStartupFailure(unwrap(failure));
    }
    invoke(container, "withLabel", "topplecat.schema.rebuild", containerLabel);
    var startupTimeout = startupTimeout(settings.get("startupTimeoutSeconds"));
    invoke(container, "withStartupTimeout", startupTimeout);
    Throwable operationFailure = null;
    try {
      try {
        invoke(container, "start");
      } catch (Throwable failure) {
        throw new ContainerStartupFailure(unwrap(failure));
      }
      var jdbcUrl = (String) invoke(container, "getJdbcUrl");
      var username = (String) invoke(container, "getUsername");
      var password = (String) invoke(container, "getPassword");
      var dataSource =
          postgresDataSource(
              loader,
              jdbcUrl,
              username,
              password,
              updateTimeout(settings.get("updateTimeoutSeconds")));
      applyChangelog(loader, dataSource, module, changelog, settings);
      return SchemaCapture.read(dataSource, source, List.copyOf(namespaces));
    } catch (Throwable failure) {
      operationFailure = unwrap(failure);
      throwAsException(operationFailure);
      throw new AssertionError("unreachable");
    } finally {
      try {
        closeOperation.close(container);
      } catch (Throwable cleanupFailure) {
        var cleanup = unwrap(cleanupFailure);
        if (operationFailure != null) {
          operationFailure.addSuppressed(cleanup);
        } else {
          throwAsException(cleanup);
        }
      } finally {
        if (operationFailure instanceof InterruptedException) {
          Thread.currentThread().interrupt();
        }
      }
    }
  }

  private static DataSource postgresDataSource(
      ClassLoader loader, String jdbcUrl, String username, String password, Duration updateTimeout)
      throws Exception {
    var type = loader.loadClass("org.postgresql.ds.PGSimpleDataSource");
    var dataSource = type.getConstructor().newInstance();
    invoke(dataSource, "setURL", jdbcUrl);
    invoke(dataSource, "setUser", username);
    invoke(dataSource, "setPassword", password);
    invoke(dataSource, "setOptions", "-c statement_timeout=" + updateTimeout.toMillis());
    return (DataSource) dataSource;
  }

  private static void applyChangelog(
      ClassLoader loader,
      DataSource dataSource,
      Path module,
      Path changelog,
      Map<String, String> settings)
      throws Exception {
    try (var connection = dataSource.getConnection()) {
      var jdbcConnectionType = loader.loadClass("liquibase.database.jvm.JdbcConnection");
      var jdbcConnection =
          jdbcConnectionType.getConstructor(java.sql.Connection.class).newInstance(connection);
      var databaseFactory = loader.loadClass("liquibase.database.DatabaseFactory");
      var database =
          invoke(
              databaseFactory.getMethod("getInstance").invoke(null),
              "findCorrectDatabaseImplementation",
              jdbcConnection);
      var resourceRoot = resourceRoot(module, changelog);
      var resourceAccessorType = loader.loadClass("liquibase.resource.DirectoryResourceAccessor");
      var resourceAccessor =
          resourceAccessorType.getConstructor(Path.class).newInstance(resourceRoot);
      var resourceType = loader.loadClass("liquibase.resource.ResourceAccessor");
      var liquibaseType = loader.loadClass("liquibase.Liquibase");
      var liquibase =
          liquibaseType
              .getConstructor(
                  String.class, resourceType, loader.loadClass("liquibase.database.Database"))
              .newInstance(
                  resourceRoot
                      .relativize(changelog)
                      .toString()
                      .replace(changelog.getFileSystem().getSeparator(), "/"),
                  resourceAccessor,
                  database);
      Throwable operationFailure = null;
      try {
        var setParameter =
            liquibaseType.getMethod("setChangeLogParameter", String.class, Object.class);
        stringParameters(settings.get("parameters"))
            .forEach((key, value) -> invokeUnchecked(setParameter, liquibase, key, value));
        var contextsType = loader.loadClass("liquibase.Contexts");
        var labelsType = loader.loadClass("liquibase.LabelExpression");
        var contexts =
            contextsType
                .getConstructor(String.class)
                .newInstance(settings.getOrDefault("contexts", ""));
        var labels =
            labelsType
                .getConstructor(String.class)
                .newInstance(settings.getOrDefault("labels", ""));
        invoke(liquibase, "update", contexts, labels);
      } catch (Throwable failure) {
        operationFailure = unwrap(failure);
        throwAsException(operationFailure);
      } finally {
        Throwable cleanupFailure = null;
        try {
          invoke(liquibase, "close");
        } catch (Throwable failure) {
          cleanupFailure = unwrap(failure);
        }
        try {
          invoke(resourceAccessor, "close");
        } catch (Throwable failure) {
          if (cleanupFailure == null) cleanupFailure = unwrap(failure);
          else cleanupFailure.addSuppressed(unwrap(failure));
        }
        if (cleanupFailure != null) {
          if (operationFailure != null) operationFailure.addSuppressed(cleanupFailure);
          else throwAsException(cleanupFailure);
        }
      }
    }
  }

  private static Map<String, String> stringParameters(String value) throws IOException {
    if (!hasText(value)) {
      return Map.of();
    }
    Map<?, ?> parsed = new ObjectMapper().readValue(value, Map.class);
    var result = new java.util.LinkedHashMap<String, String>();
    for (var entry : parsed.entrySet()) {
      if (!(entry.getKey() instanceof String key) || !(entry.getValue() instanceof String text)) {
        throw new IllegalArgumentException("Rebuild parameters must be a JSON object of strings");
      }
      result.put(key, text);
    }
    return Map.copyOf(result);
  }

  private static Path resolveChangelog(Path module, String configured) throws IOException {
    var path = Path.of(configured);
    var resolved = (path.isAbsolute() ? path : module.resolve(path)).toRealPath();
    if (!resolved.startsWith(module) || !Files.isRegularFile(resolved)) {
      throw new IllegalArgumentException(
          "Rebuild changelog must be a file under the project module");
    }
    var extension = resolved.getFileName().toString().toLowerCase(java.util.Locale.ROOT);
    if (!(extension.endsWith(".yaml")
        || extension.endsWith(".yml")
        || extension.endsWith(".json")
        || extension.endsWith(".xml")
        || extension.endsWith(".sql"))) {
      throw new IllegalArgumentException("Unsupported Liquibase changelog file type");
    }
    return resolved;
  }

  private static Path resourceRoot(Path module, Path changelog) throws IOException {
    Path mainResources = module.resolve("src/main/resources");
    if (Files.isDirectory(mainResources)) {
      Path resolvedResources = mainResources.toRealPath();
      if (changelog.startsWith(resolvedResources)) return resolvedResources;
    }
    return changelog.getParent();
  }

  private static String required(Map<String, String> settings, String key) {
    var value = settings.get(key);
    if (!hasText(value)) {
      throw new IllegalArgumentException("Rebuild setting '" + key + "' is required");
    }
    return value;
  }

  private static String version(String value, String key) {
    if (!hasText(value) || !VERSION.matcher(value).matches()) {
      throw new IllegalArgumentException("Invalid version in Rebuild setting '" + key + "'");
    }
    return value;
  }

  private static Duration startupTimeout(String configured) {
    return timeout(configured, "startup", 120);
  }

  private static Duration updateTimeout(String configured) {
    return timeout(configured, "update", 120);
  }

  private static Duration timeout(String configured, String name, long defaultSeconds) {
    if (!hasText(configured)) {
      return Duration.ofSeconds(defaultSeconds);
    }
    try {
      var seconds = Long.parseLong(configured);
      if (seconds < 1 || seconds > 600) {
        throw new NumberFormatException();
      }
      return Duration.ofSeconds(seconds);
    } catch (NumberFormatException error) {
      throw new IllegalArgumentException(
          "Rebuild " + name + " timeout must be between 1 and 600 seconds");
    }
  }

  private static boolean hasText(String value) {
    return value != null && !value.isBlank();
  }

  private static Object invoke(Object target, String name, Object... arguments) throws Exception {
    for (var method : target.getClass().getMethods()) {
      if (method.getName().equals(name)
          && method.getParameterCount() == arguments.length
          && compatible(method.getParameterTypes(), arguments)) {
        try {
          return method.invoke(target, arguments);
        } catch (java.lang.reflect.InvocationTargetException e) {
          var cause = e.getCause();
          if (cause instanceof Exception exception) {
            throw exception;
          }
          if (cause instanceof Error error) {
            throw error;
          }
          throw new IOException(cause);
        }
      }
    }
    throw new NoSuchMethodException(target.getClass().getName() + "." + name);
  }

  private static boolean compatible(Class<?>[] types, Object[] arguments) {
    for (int index = 0; index < types.length; index++) {
      if (arguments[index] != null && !types[index].isAssignableFrom(arguments[index].getClass())) {
        return false;
      }
    }
    return true;
  }

  private static void invokeUnchecked(Method method, Object target, Object... args) {
    try {
      method.invoke(target, args);
    } catch (ReflectiveOperationException e) {
      throw new IllegalArgumentException("Invalid Liquibase parameter", e);
    }
  }

  private static Throwable unwrap(Throwable failure) {
    return failure instanceof java.lang.reflect.InvocationTargetException invocation
            && invocation.getCause() != null
        ? invocation.getCause()
        : failure;
  }

  private static void throwAsException(Throwable failure) throws Exception {
    if (failure instanceof Exception exception) {
      throw exception;
    }
    if (failure instanceof Error error) {
      throw error;
    }
    throw new IOException(failure);
  }
}
