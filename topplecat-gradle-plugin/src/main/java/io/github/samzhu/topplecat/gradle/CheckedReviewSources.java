package io.github.samzhu.topplecat.gradle;

import io.github.samzhu.topplecat.junit.CompilerReviewSources;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import tools.jackson.databind.json.JsonMapper;

/** Compiler-owned review text bound to one checked contract definition. */
record CheckedReviewSources(String definitionDigest, CompilerReviewSources sources) {
  private static final JsonMapper JSON = JsonMapper.builder().build();

  static void write(Path output, String definitionDigest, Path compilerOutput) throws IOException {
    Files.createDirectories(output.getParent());
    Files.writeString(
        output,
        JSON.writeValueAsString(
            new CheckedReviewSources(
                definitionDigest, CompilerReviewSources.read(compilerOutput))));
  }

  static CheckedReviewSources read(Path input) throws IOException {
    return JSON.readValue(Files.readString(input), CheckedReviewSources.class);
  }
}
