package io.github.samzhu.topplecat.gradle;

import java.util.function.Consumer;

/** Count-only progress for one managed PIT mutation collection. */
final class ManagedPitProgress {
  private static final long NANOS_PER_SECOND = 1_000_000_000L;

  private final Clock clock;
  private final Consumer<String> output;
  private final long intervalNanos;
  private long startedAt;
  private long lastReportedAt;
  private long resultCount;
  private boolean started;

  ManagedPitProgress(Clock clock, Consumer<String> output, long intervalNanos) {
    this.clock = clock;
    this.output = output;
    this.intervalNanos = Math.max(1, intervalNanos);
  }

  void start() {
    startedAt = clock.nanoTime();
    lastReportedAt = startedAt;
    resultCount = 0;
    started = true;
    emit("ToppleCat PIT | mutation collection started");
  }

  void resultsReceived(long count) {
    if (!started || count <= 0) {
      return;
    }
    resultCount += count;
    long now = clock.nanoTime();
    if (resultCount == count || now - lastReportedAt >= intervalNanos) {
      lastReportedAt = now;
      emit(
          "ToppleCat PIT | "
              + resultCount
              + " results received | "
              + elapsedSeconds(now)
              + " s elapsed");
    }
  }

  void end() {
    if (!started) {
      return;
    }
    emit(
        "ToppleCat PIT | mutation collection ended | "
            + resultCount
            + " results received | "
            + elapsedSeconds(clock.nanoTime())
            + " s elapsed");
    started = false;
  }

  private long elapsedSeconds(long now) {
    return Math.max(0, now - startedAt) / NANOS_PER_SECOND;
  }

  private void emit(String line) {
    try {
      output.accept(line);
    } catch (RuntimeException ignored) {
      // Progress output is diagnostic and must not affect PIT's result or failure.
    }
  }

  @FunctionalInterface
  interface Clock {
    long nanoTime();
  }
}
