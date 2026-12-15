package io.github.samzhu.topplecat.junit;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;
import tools.jackson.databind.json.JsonMapper;

/** Compiler-resolved shared table source references used by Mechanical Seal integrity. */
public record CompilerSharedTableReferences(Map<String, java.util.List<String>> references) {
  public static final String RESOURCE = "META-INF/topplecat/contracts/shared-tables.json";
  private static final JsonMapper JSON = JsonMapper.builder().build();

  public CompilerSharedTableReferences {
    Map<String, java.util.List<String>> ordered = new TreeMap<>();
    references.forEach((owner, tables) -> ordered.put(owner, tables.stream().sorted().toList()));
    references = Collections.unmodifiableMap(ordered);
  }

  public static CompilerSharedTableReferences read(Path compilerOutputDirectory)
      throws IOException {
    return JSON.readValue(
        Files.readString(compilerOutputDirectory.resolve(RESOURCE)),
        CompilerSharedTableReferences.class);
  }
}
