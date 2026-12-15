package io.github.samzhu.topplecat.gradle;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.samzhu.topplecat.gradle.schema.Rebuild;
import org.junit.jupiter.api.Test;

class ToppleCatSchemaWorkerFailureTest {
  @Test
  void containerStartupFailureGivesDockerRecoveryGuidanceWithoutCauseDetails() {
    String message =
        ToppleCatSchemaWorker.failureMessage(
            new Rebuild.ContainerStartupFailure(new IllegalStateException("private socket path")));

    assertTrue(message.startsWith("TOPPLECAT_SCHEMA_FAILURE[REBUILD_FAILED]"), message);
    assertTrue(message.contains("check Docker availability and permissions"), message);
    assertTrue(message.contains("verify the pinned PostgreSQL image is available"), message);
    assertFalse(message.contains("private socket path"), message);
  }

  @Test
  void otherFailuresRecommendCheckingMigrationsWithoutCauseDetails() {
    String message =
        ToppleCatSchemaWorker.failureMessage(
            new IllegalArgumentException("private changelog path"));

    assertTrue(message.startsWith("TOPPLECAT_SCHEMA_FAILURE[REBUILD_FAILED]"), message);
    assertTrue(message.contains("check the Liquibase migration configuration"), message);
    assertTrue(message.contains("Connection and container details were omitted"), message);
    assertFalse(message.contains("private changelog path"), message);
  }
}
