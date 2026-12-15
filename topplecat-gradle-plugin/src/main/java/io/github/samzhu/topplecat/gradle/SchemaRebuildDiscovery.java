package io.github.samzhu.topplecat.gradle;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Resolves a supported Liquibase entry point and PostgreSQL driver from declared project inputs.
 */
final class SchemaRebuildDiscovery {
  static final String DEFAULT_IMAGE =
      "postgres:17-alpine@sha256:69bacad2d537e24ac7f3e54cf875c3f0c2e8a985a40db3f63d27ab777748cd67";
  static final String DEFAULT_LIQUIBASE = "5.0.4";
  private static final Pattern CHANGELOG_NAME =
      Pattern.compile(
          "(?:^|/)db/changelog/(?:db\\.changelog-master|master)\\.(yaml|yml|xml|json|sql)$",
          Pattern.CASE_INSENSITIVE);
  private static final Pattern CHANGELOG_PROPERTY =
      Pattern.compile("(?m)^\\s*spring\\.liquibase\\.change-log\\s*[:=]\\s*(.+?)\\s*(?:#.*)?$");

  private SchemaRebuildDiscovery() {}

  static Result resolve(
      Path module,
      List<Path> resourceRoots,
      List<String> driverDeclarations,
      Map<String, String> settings,
      boolean snapshotConfigured) {
    String changelogSetting = settings.getOrDefault("changelog", "").trim();
    if (snapshotConfigured) return Result.snapshot();
    if (!changelogSetting.isBlank()) {
      Path file = module.resolve(changelogSetting).normalize();
      if (!file.startsWith(module.normalize()) || !Files.isRegularFile(file)) {
        throw new IllegalArgumentException(
            "Configured Liquibase changelog is missing or outside the module");
      }
      return Result.rebuild(file, driver(driverDeclarations));
    }
    List<Path> candidates = changelogCandidates(resourceRoots);
    if (candidates.size() > 1) {
      throw new IllegalArgumentException(
          "Multiple main-resource Liquibase changelogs were found; set"
              + " schema.rebuildSettings.changelog to one entry point");
    }
    if (candidates.isEmpty()) return Result.unmanaged();
    return Result.rebuild(candidates.getFirst(), driver(driverDeclarations));
  }

  static String sourceIdentity(String kind, Path module, Path source) {
    Path normalizedModule = module.toAbsolutePath().normalize();
    Path normalizedSource = source.toAbsolutePath().normalize();
    String relative = normalizedModule.relativize(normalizedSource).toString().replace('\\', '/');
    try {
      byte[] hash =
          MessageDigest.getInstance("SHA-256")
              .digest(relative.getBytes(java.nio.charset.StandardCharsets.UTF_8));
      return kind + " [entry " + java.util.HexFormat.of().formatHex(hash) + "]";
    } catch (NoSuchAlgorithmException impossible) {
      throw new IllegalStateException("SHA-256 is unavailable", impossible);
    }
  }

  private static List<Path> changelogCandidates(List<Path> resourceRoots) {
    List<Path> found = new ArrayList<>();
    for (Path root : resourceRoots) {
      if (!Files.isDirectory(root)) continue;
      try (Stream<Path> paths = Files.walk(root)) {
        for (Path path : paths.filter(Files::isRegularFile).toList()) {
          String relative = root.relativize(path).toString().replace('\\', '/');
          if (CHANGELOG_NAME.matcher(relative).find()) found.add(path.toAbsolutePath().normalize());
        }
      } catch (IOException failure) {
        throw new IllegalArgumentException(
            "Cannot inspect main resources for a Liquibase entry point", failure);
      }
      List<Path> applicationConfigs;
      try (Stream<Path> paths = Files.walk(root)) {
        applicationConfigs =
            paths
                .filter(Files::isRegularFile)
                .filter(path ->
                    path.getFileName()
                        .toString()
                        .matches("application(?:-[A-Za-z0-9_-]+)?\\.(?:properties|yml|yaml)"))
                .toList();
      } catch (IOException failure) {
        throw new IllegalArgumentException(
            "Cannot inspect static Liquibase configuration", failure);
      }
      for (Path config : applicationConfigs) {
        try {
          String contents = Files.readString(config);
          Matcher matcher = CHANGELOG_PROPERTY.matcher(contents);
          while (matcher.find()) addDeclaredRoot(root, unquote(matcher.group(1)), found);
          List<String> sections = new ArrayList<>();
          for (String line : contents.split("\\R")) {
            if (line.isBlank() || line.stripLeading().startsWith("#")) continue;
            int indent = line.length() - line.stripLeading().length();
            String stripped = line.strip();
            int colon = stripped.indexOf(':');
            if (colon < 1) continue;
            String key = stripped.substring(0, colon).trim();
            while (!sections.isEmpty() && sections.size() > indent / 2) sections.removeLast();
            String value = stripped.substring(colon + 1).trim();
            if ("change-log".equals(key) && sections.equals(List.of("spring", "liquibase"))) {
              addDeclaredRoot(root, unquote(value), found);
            } else if (value.isEmpty()) {
              while (sections.size() > indent / 2) sections.removeLast();
              sections.add(key);
            }
          }
        } catch (IOException failure) {
          throw new IllegalArgumentException(
              "Cannot read static Liquibase changelog declaration", failure);
        }
      }
    }
    return found.stream().distinct().sorted().toList();
  }

  private static String unquote(String raw) {
    String value = raw.trim();
    if (value.length() >= 2
        && ((value.startsWith("\"") && value.endsWith("\""))
            || (value.startsWith("'") && value.endsWith("'"))))
      value = value.substring(1, value.length() - 1).trim();
    return value;
  }

  private static void addDeclaredRoot(Path root, String raw, List<Path> found) {
    String value = unquote(raw).replaceFirst("^classpath:/?", "");
    if (value.contains("${"))
      throw new IllegalArgumentException(
          "Liquibase changelog declaration contains an unresolved parameter");
    Path entry = root.resolve(value).normalize();
    if (!entry.startsWith(root) || !Files.isRegularFile(entry)) {
      throw new IllegalArgumentException("Static Liquibase changelog declaration is unresolved");
    }
    found.add(entry.toAbsolutePath().normalize());
  }

  private static String driver(List<String> declarations) {
    List<String> otherEngines =
        declarations.stream()
            .filter(value ->
                !value.equals("org.postgresql:postgresql")
                    && !value.startsWith("org.postgresql:postgresql:"))
            .toList();
    if (!otherEngines.isEmpty())
      throw new IllegalArgumentException(
          "A Liquibase changelog was found with an unsupported or ambiguous declared database"
              + " driver");
    boolean postgresDeclared =
        declarations.stream()
            .anyMatch(value ->
                value.equals("org.postgresql:postgresql")
                    || value.startsWith("org.postgresql:postgresql:"));
    if (!postgresDeclared)
      throw new IllegalArgumentException(
          "A PostgreSQL Liquibase changelog was found, but no PostgreSQL JDBC driver is declared in"
              + " the project");
    return "42.7.14";
  }

  record Result(Kind kind, Path changelog, String driverVersion) {
    static Result unmanaged() {
      return new Result(Kind.UNMANAGED, null, "");
    }

    static Result snapshot() {
      return new Result(Kind.SNAPSHOT, null, "");
    }

    static Result rebuild(Path changelog, String driver) {
      return new Result(Kind.REBUILD, changelog, driver);
    }
  }

  enum Kind {
    UNMANAGED,
    SNAPSHOT,
    REBUILD
  }
}
