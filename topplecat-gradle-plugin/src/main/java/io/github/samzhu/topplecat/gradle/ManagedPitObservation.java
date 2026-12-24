package io.github.samzhu.topplecat.gradle;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.UUID;

/** Reads the small allowlisted observation produced by the managed PIT launcher. */
record ManagedPitObservation(
    State state, Integer failedTestCount, PreparationFailureReason reason) {
  private static final String FILE_NAME = "producer-observation.txt";
  private static final String HEADER = "topplecat-managed-pit-observation-v1";
  private static final long MAX_BYTES = 256;

  enum State {
    UNKNOWN,
    PREPARATION_FAILED,
    ORIGINAL_PROGRAM_COVERAGE_FAILED
  }

  enum PreparationFailureReason {
    AMBIGUOUS_SELECTED_ACCEPTANCE_METHODS
  }

  static ManagedPitObservation read(Path runDirectory, String runId) {
    Path file = runDirectory.resolve("pit").resolve(FILE_NAME);
    try {
      if (Files.isSymbolicLink(file)
          || Files.isSymbolicLink(runDirectory)
          || Files.isSymbolicLink(runDirectory.resolve("pit"))
          || runId == null
          || !isRunId(runId)
          || !Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)
          || Files.size(file) > MAX_BYTES) {
        return unknown();
      }
      byte[] bytes;
      try (var input = Files.newInputStream(file)) {
        bytes = input.readNBytes((int) MAX_BYTES + 1);
      }
      if (bytes.length > MAX_BYTES) {
        return unknown();
      }
      List<String> lines = List.of(new String(bytes, StandardCharsets.UTF_8).split("\\R", -1));
      if (lines.get(lines.size() - 1).isEmpty()) {
        lines = lines.subList(0, lines.size() - 1);
      }
      if (lines.size() < 3 || lines.size() > 4 || !HEADER.equals(lines.get(0))) {
        return unknown();
      }
      String markerRunId = value(lines.get(1), "runId=");
      if (markerRunId == null || !isRunId(markerRunId) || !runId.equals(markerRunId)) {
        return unknown();
      }
      if ("stage=PREPARATION_FAILED".equals(lines.get(2))) {
        if (lines.size() != 4
            || !"reason=AMBIGUOUS_SELECTED_ACCEPTANCE_METHODS".equals(lines.get(3))) {
          return unknown();
        }
        return new ManagedPitObservation(
            State.PREPARATION_FAILED,
            null,
            PreparationFailureReason.AMBIGUOUS_SELECTED_ACCEPTANCE_METHODS);
      }
      if (!"stage=ORIGINAL_PROGRAM_COVERAGE_FAILED".equals(lines.get(2))) {
        return unknown();
      }
      Integer failedTestCount = null;
      if (lines.size() == 4) {
        String count = value(lines.get(3), "failedTestCount=");
        if (count == null || !positiveInteger(count)) {
          return unknown();
        }
        failedTestCount = Integer.valueOf(count);
      }
      return new ManagedPitObservation(
          State.ORIGINAL_PROGRAM_COVERAGE_FAILED, failedTestCount, null);
    } catch (IOException | RuntimeException ignored) {
      return unknown();
    }
  }

  static Path pathForReportDirectory(Path reportDirectory) {
    return reportDirectory.resolve(FILE_NAME);
  }

  static void clear(Path file) {
    try {
      Files.deleteIfExists(file);
    } catch (IOException ignored) {
      // Diagnostic state is best effort and never changes the producer result.
    }
  }

  static void writePreparationFailure(Path file, String runId) {
    if (runId != null && isRunId(runId)) {
      write(
          file,
          HEADER
              + "\nrunId="
              + runId
              + "\nstage=PREPARATION_FAILED\nreason=AMBIGUOUS_SELECTED_ACCEPTANCE_METHODS\n");
    }
  }

  static void writeOriginalCoverageFailure(Path file, String runId, Integer failedTestCount) {
    if (runId == null || !isRunId(runId) || (failedTestCount != null && failedTestCount < 1)) {
      return;
    }
    String text = HEADER + "\nrunId=" + runId + "\nstage=ORIGINAL_PROGRAM_COVERAGE_FAILED\n";
    if (failedTestCount != null) {
      text += "failedTestCount=" + failedTestCount + "\n";
    }
    write(file, text);
  }

  private static void write(Path file, String text) {
    if (text.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
      return;
    }
    try {
      Files.createDirectories(file.getParent());
      Path temporary = Files.createTempFile(file.getParent(), ".pit-observation-", ".tmp");
      try {
        Files.writeString(temporary, text);
        try {
          Files.move(
              temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException unsupportedAtomicMove) {
          Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
        }
      } finally {
        Files.deleteIfExists(temporary);
      }
    } catch (IOException ignored) {
      // Diagnostic state is best effort and never changes the producer result.
    }
  }

  static boolean isRunId(String value) {
    try {
      return UUID.fromString(value).toString().equals(value);
    } catch (IllegalArgumentException | NullPointerException ignored) {
      return false;
    }
  }

  private static String value(String line, String prefix) {
    return line.startsWith(prefix) && line.length() > prefix.length()
        ? line.substring(prefix.length())
        : null;
  }

  private static boolean positiveInteger(String value) {
    if (value.isEmpty() || value.length() > 10 || value.charAt(0) == '0') {
      return false;
    }
    if (!value.chars().allMatch(character -> character >= '0' && character <= '9')) {
      return false;
    }
    try {
      return Integer.parseInt(value) > 0;
    } catch (NumberFormatException ignored) {
      return false;
    }
  }

  private static ManagedPitObservation unknown() {
    return new ManagedPitObservation(State.UNKNOWN, null, null);
  }
}
