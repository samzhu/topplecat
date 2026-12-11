package io.github.samzhu.topplecat.junit;

import io.github.samzhu.topplecat.core.ToppleCatException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Objects;
import tools.jackson.databind.json.JsonMapper;

/** Compiler output consumed by the offline Spec Review. */
public record CompilerReviewSources(
    String schemaVersion, Map<String, ClassSource> classes, Map<String, MethodSource> methods) {
  public static final String OPTION = "topplecat.reviewSources";
  public static final String RESOURCE = "META-INF/topplecat/review/sources.json";
  static final String SCHEMA_VERSION = "topplecat.compiler-review-sources.v1";
  private static final JsonMapper JSON = JsonMapper.builder().build();

  public CompilerReviewSources {
    if (!SCHEMA_VERSION.equals(schemaVersion)) {
      throw new ToppleCatException("Unsupported compiler review sources: " + schemaVersion);
    }
    classes = Map.copyOf(classes);
    methods = Map.copyOf(methods);
  }

  public static CompilerReviewSources read(Path compilerOutputDirectory) throws IOException {
    return JSON.readValue(
        Files.readString(compilerOutputDirectory.resolve(RESOURCE)), CompilerReviewSources.class);
  }

  public record ClassSource(String title, String javadoc) {
    public ClassSource {
      if (title == null || title.isBlank()) {
        throw new ToppleCatException("Compiler review class title is missing.");
      }
      Objects.requireNonNull(javadoc, "Compiler review class Javadoc is missing.");
    }
  }

  public record MethodSource(long sourceOffset, String source, String javadoc) {
    public MethodSource {
      if (sourceOffset < 0 || source == null || source.isBlank()) {
        throw new ToppleCatException("Compiler review method source is missing.");
      }
      Objects.requireNonNull(javadoc, "Compiler review method Javadoc is missing.");
    }
  }
}
