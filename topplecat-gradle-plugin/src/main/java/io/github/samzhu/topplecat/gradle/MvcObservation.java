package io.github.samzhu.topplecat.gradle;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import tools.jackson.databind.json.JsonMapper;

record MvcObservation(
    String runId,
    String publicDigest,
    String acId,
    String acceptanceMethod,
    List<Binding> bindings) {
  static final String DIRECTORY = "mvc-registrations";
  static final String PLAN_FILE = "mvc-plan.json";
  static final String MAIN_CLASSES_PROPERTY = "topplecat.mvc.main";
  static final int MAX_BYTES = 512 * 1024;

  MvcObservation {
    bindings = List.copyOf(bindings);
  }

  record Plan(String runId, String publicDigest, Map<String, Lookup> byAc) {
    Plan {
      byAc = Map.copyOf(byAc);
    }
  }

  record Lookup(String acceptanceMethod, List<Query> queries) {
    Lookup {
      queries = List.copyOf(queries);
    }
  }

  record Query(int stepIndex, String operationId, String method, String path, String contentType) {}

  record Binding(int stepIndex, String operationId, String handler) {
    Binding {
      Objects.requireNonNull(operationId);
      Objects.requireNonNull(handler);
    }
  }

  void writeIfAvailable(Path runDirectory) {
    try {
      byte[] bytes = JsonMapper.shared().writeValueAsBytes(this);
      if (bytes.length > MAX_BYTES) return;
      Path directory = runDirectory.resolve(DIRECTORY);
      Files.createDirectories(directory);
      if (!Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS)) return;
      Files.write(
          directory.resolve(UUID.randomUUID() + ".json"), bytes, StandardOpenOption.CREATE_NEW);
    } catch (IOException | RuntimeException | LinkageError unavailable) {
    }
  }
}
