package io.github.samzhu.topplecat.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class VerificationRunJsonTest {
  @Test
  void roundTripsReviewerOnlyExecutionEvidence() {
    VerificationRun run =
        new VerificationRun(
            VerificationRun.SCHEMA_VERSION,
            "a".repeat(64),
            "run-1",
            Instant.parse("2026-07-24T00:00:00Z"),
            Instant.parse("2026-07-24T00:00:01Z"),
            EvidenceVerdict.PASS,
            List.of(
                new CaseRun(
                    "case-1",
                    NarrativeStepStatus.PASS,
                    java.time.Duration.ofMillis(1),
                    List.of(),
                    Map.of("result", "ASSERTED"),
                    "")));

    assertEquals(run, VerificationRunJson.read(VerificationRunJson.write(run)));
    assertThrows(
        ToppleCatException.class,
        () ->
            VerificationRunJson.read(
                """
                {"schemaVersion":"topplecat.verification-run.v1","definitionDigest":"%s","runId":"run-old","startedAt":"2026-07-24T00:00:00Z","finishedAt":"2026-07-24T00:00:01Z","verdict":"PASS","caseRuns":[]}
                """
                    .formatted("a".repeat(64))));
  }

  @Test
  void preservesHighPrecisionStepValuesWhenReadingExecutionEvidence() {
    BigDecimal expected = new BigDecimal("123.456789012345678901");
    VerificationRun run =
        new VerificationRun(
            VerificationRun.SCHEMA_VERSION,
            "a".repeat(64),
            "run-decimal",
            Instant.parse("2026-07-24T00:00:00Z"),
            Instant.parse("2026-07-24T00:00:01Z"),
            EvidenceVerdict.PASS,
            List.of(
                new CaseRun(
                    "case-decimal",
                    NarrativeStepStatus.PASS,
                    Duration.ZERO,
                    List.of(
                        new StepRun(
                            "step-decimal",
                            NarrativeStepStatus.PASS,
                            Duration.ZERO,
                            List.of(expected),
                            List.of(),
                            "")),
                    Map.of(),
                    "")));

    Object actual =
        VerificationRunJson.read(VerificationRunJson.write(run))
            .caseRuns()
            .getFirst()
            .stepRuns()
            .getFirst()
            .actualArguments()
            .getFirst();

    assertEquals(expected, actual);
  }
}
