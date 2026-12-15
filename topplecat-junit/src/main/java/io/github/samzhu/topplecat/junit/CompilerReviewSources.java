package io.github.samzhu.topplecat.junit;

import io.github.samzhu.topplecat.core.ReviewDocument;
import io.github.samzhu.topplecat.core.ToppleCatException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import tools.jackson.databind.json.JsonMapper;

/** Compiler output consumed by the offline Spec Review. */
public record CompilerReviewSources(
    String schemaVersion,
    Map<String, ClassSource> classes,
    Map<String, MethodSource> methods,
    Map<String, String> sourceDigests) {
  public static final String OPTION = "topplecat.reviewSources";
  public static final String RESOURCE = "META-INF/topplecat/review/sources.json";
  static final String SCHEMA_VERSION = "topplecat.compiler-review-sources.v3";
  private static final JsonMapper JSON = JsonMapper.builder().build();

  public CompilerReviewSources {
    if (!SCHEMA_VERSION.equals(schemaVersion)) {
      throw new ToppleCatException("Unsupported compiler review sources: " + schemaVersion);
    }
    classes = Collections.unmodifiableMap(new TreeMap<>(classes));
    methods = Collections.unmodifiableMap(new TreeMap<>(methods));
    sourceDigests = Collections.unmodifiableMap(new TreeMap<>(sourceDigests));
  }

  public CompilerReviewSources(
      String schemaVersion, Map<String, ClassSource> classes, Map<String, MethodSource> methods) {
    this(schemaVersion, classes, methods, Map.of());
  }

  public static CompilerReviewSources read(Path compilerOutputDirectory) throws IOException {
    return JSON.readValue(
        Files.readString(compilerOutputDirectory.resolve(RESOURCE)), CompilerReviewSources.class);
  }

  public static void bindSourceDigests(Path compilerOutputDirectory, Map<String, String> digests)
      throws IOException {
    Path output = compilerOutputDirectory.resolve(RESOURCE);
    CompilerReviewSources sources = read(compilerOutputDirectory);
    Files.writeString(
        output,
        JSON.writeValueAsString(
            new CompilerReviewSources(
                SCHEMA_VERSION, sources.classes(), sources.methods(), digests)));
  }

  public record ClassSource(String title, String javadoc, ReviewDocument document) {
    public ClassSource {
      if (title == null || title.isBlank()) {
        throw new ToppleCatException("Compiler review class title is missing.");
      }
      Objects.requireNonNull(javadoc, "Compiler review class Javadoc is missing.");
      Objects.requireNonNull(document, "Compiler review class document is missing.");
    }
  }

  public record MethodSource(
      long sourceOffset, String source, String javadoc, ReviewDocument document) {
    public MethodSource {
      if (sourceOffset < 0 || source == null || source.isBlank()) {
        throw new ToppleCatException("Compiler review method source is missing.");
      }
      Objects.requireNonNull(javadoc, "Compiler review method Javadoc is missing.");
      Objects.requireNonNull(document, "Compiler review method document is missing.");
    }
  }
}
