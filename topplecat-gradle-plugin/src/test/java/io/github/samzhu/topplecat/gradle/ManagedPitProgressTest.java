package io.github.samzhu.topplecat.gradle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ManagedPitProgressTest {
  @TempDir Path temporaryDirectory;

  @Test
  void reportsStartFirstBatchThrottledUpdatesAndCollectionEndWithActualCounts() {
    FakeClock clock = new FakeClock();
    List<String> lines = new ArrayList<>();
    ManagedPitProgress progress = new ManagedPitProgress(clock, lines::add, 15_000_000_000L);

    progress.start();
    progress.resultsReceived(3);
    clock.now = 14_999_999_999L;
    progress.resultsReceived(2);
    clock.now = 15_000_000_000L;
    progress.resultsReceived(4);
    clock.now = 19_400_000_000L;
    progress.end();

    assertEquals(
        List.of(
            "ToppleCat PIT | mutation collection started",
            "ToppleCat PIT | 3 results received | 0 s elapsed",
            "ToppleCat PIT | 9 results received | 15 s elapsed",
            "ToppleCat PIT | mutation collection ended | 9 results received | 19 s elapsed"),
        lines);
  }

  @Test
  void resetsAcrossRuns() {
    FakeClock clock = new FakeClock();
    List<String> lines = new ArrayList<>();
    ManagedPitProgress progress = new ManagedPitProgress(clock, lines::add, 15);

    progress.start();
    progress.resultsReceived(7);
    progress.end();
    clock.now = 1_000_000_000L;
    progress.start();
    progress.resultsReceived(2);
    progress.end();

    assertTrue(lines.get(4).contains("| 2 results received |"));
    assertTrue(lines.get(5).contains("ended | 2 results received |"));
  }

  @Test
  void ignoresOutputFailures() {
    FakeClock clock = new FakeClock();
    ManagedPitProgress progress =
        new ManagedPitProgress(
            clock,
            ignored -> {
              throw new IllegalStateException("sink");
            },
            15);

    progress.start();
    progress.resultsReceived(3);
    progress.end();
  }

  @Test
  void servicePreparationReportsIoFailureWithoutThrowing() throws IOException {
    Path occupiedFile = temporaryDirectory.resolve("occupied");
    Files.writeString(occupiedFile, "file");

    assertNull(ToppleCatManagedPitTask.prepareProgressService(() -> occupiedFile.toFile()));
    assertNull(
        ToppleCatManagedPitTask.prepareProgressService(() -> {
          throw new UncheckedIOException(new IOException("temporary directory denied"));
        }));
  }

  private static final class FakeClock implements ManagedPitProgress.Clock {
    private long now;

    @Override
    public long nanoTime() {
      return now;
    }
  }
}
