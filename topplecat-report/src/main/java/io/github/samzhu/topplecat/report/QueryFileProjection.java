package io.github.samzhu.topplecat.report;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;

/** Safe AC-level projection of confirmed public query filenames and unconfirmed Steps. */
public record QueryFileProjection(
    List<FileReference> files, List<Integer> unconfirmedStepPositions) {
  public QueryFileProjection {
    files = List.copyOf(Objects.requireNonNull(files, "files"));
    unconfirmedStepPositions =
        List.copyOf(Objects.requireNonNull(unconfirmedStepPositions, "unconfirmedStepPositions"));
    if (files.stream().anyMatch(Objects::isNull)
        || unconfirmedStepPositions.stream().anyMatch(position -> position == null || position < 0)
        || unconfirmedStepPositions.stream().distinct().count() != unconfirmedStepPositions.size()
        || files.stream().map(FileReference::filename).distinct().count() != files.size()) {
      throw new IllegalArgumentException("Query file projection is invalid.");
    }
  }

  public static QueryFileProjection empty() {
    return new QueryFileProjection(List.of(), List.of());
  }

  public record FileReference(String filename, List<Integer> stepPositions) {
    public FileReference {
      if (!validFilename(filename)) {
        throw new IllegalArgumentException("Query filename is invalid.");
      }
      stepPositions = List.copyOf(Objects.requireNonNull(stepPositions, "stepPositions"));
      if (stepPositions.isEmpty()
          || stepPositions.stream().anyMatch(position -> position == null || position < 0)
          || stepPositions.stream().distinct().count() != stepPositions.size()) {
        throw new IllegalArgumentException("Query Step positions are invalid.");
      }
    }
  }

  private static boolean validFilename(String value) {
    return value != null
        && !value.isBlank()
        && value.length() <= 255
        && value.getBytes(StandardCharsets.UTF_8).length <= 255
        && value.indexOf('/') < 0
        && value.indexOf('\\') < 0
        && value.indexOf('\0') < 0
        && (value.endsWith(".graphql") || value.endsWith(".gql"));
  }
}
