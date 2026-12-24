package io.github.samzhu.topplecat.report;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.samzhu.topplecat.core.EvidenceGate;
import io.github.samzhu.topplecat.core.EvidenceVerdict;
import io.github.samzhu.topplecat.pitest.PitMutationAssessment;
import io.github.samzhu.topplecat.pitest.PitMutationAttribution;
import io.github.samzhu.topplecat.pitest.PitMutationEvidence;
import io.github.samzhu.topplecat.pitest.PitOutcomeCount;
import io.github.samzhu.topplecat.pitest.ToppleCatManagedMutationProfile;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class MutationProjectionTest {
  @Test
  void projectsDistinctMissesByProducerOrdinalAndDoesNotGrantOtherAcDetection() {
    VerificationView view = sourceView();
    PitMutationAttribution attribution = matrix();

    VerificationView projected = ReportViews.withMutationAttribution(view, attribution);

    assertEquals(7, projected.mutationSummary().producerRecordCount());
    assertEquals(6, projected.mutationSummary().attributedRecordCount());
    assertEquals(6, projected.mutationSummary().distinctRecordsMissedByAnyAc());
    assertEquals(7, projected.mutationSummary().totalAcMisses());
    assertEquals(
        List.of("KILLED", "SURVIVED", "TIMED_OUT", "NO_COVERAGE", "FUTURE_STATUS"),
        projected.mutationSummary().pitStatuses().stream()
            .map(VerificationPitStatusSummary::status)
            .toList());
    assertEquals(
        List.of("AC-ONE", "AC-TWO"),
        projected.acceptanceConditions().stream()
            .map(VerificationAcceptanceCondition::acId)
            .toList());
    VerificationPitStatusSummary killed = projected.mutationSummary().pitStatuses().getFirst();
    assertEquals(3, killed.total());
    assertEquals(2, killed.attributable());
    assertEquals(2, killed.missedByAtLeastOneAc());

    VerificationAcceptanceCondition first = ac(projected, "AC-ONE");
    assertEquals(
        VerificationSafeguardReason.MUTATION_NOT_DETECTED,
        first.safeguards().stream()
            .filter(item -> item.name().equals("MUTATION_TESTING"))
            .findFirst()
            .orElseThrow()
            .reason());
    assertEquals(
        List.of(1, 2, 3, 4, 5, 7),
        first.undetectedMutations().stream().map(VerificationMutationDetail::ordinal).toList());
    assertEquals(
        VerificationMutationClassification.KILLED_BY_OTHER_AC,
        first.undetectedMutations().getFirst().classification());
    assertEquals(
        VerificationMutationClassification.SURVIVED,
        first.undetectedMutations().get(1).classification());
    assertEquals(
        VerificationMutationClassification.TIMED_OUT,
        first.undetectedMutations().get(2).classification());
    assertEquals(
        VerificationMutationClassification.OTHER_STATUS,
        first.undetectedMutations().get(4).classification());
    assertEquals(
        VerificationMutationClassification.KILLED_WITHOUT_MATCHED_AC,
        first.undetectedMutations().get(5).classification());
    assertEquals(
        1,
        first.mutationMissCounts().stream()
            .filter(item ->
                item.classification() == VerificationMutationClassification.KILLED_BY_OTHER_AC)
            .mapToInt(VerificationMutationMissCount::count)
            .sum());
    assertFalse(
        first.undetectedMutations().stream()
            .anyMatch(detail -> detail.classification().name().contains("PASSED")));
    assertTrue(
        ac(projected, "AC-TWO").undetectedMutations().stream()
            .anyMatch(detail -> detail.ordinal() == 2));

    VerificationView withRun =
        ReportViews.withRun(
            projected,
            "synthetic-run",
            Instant.parse("2026-12-24T00:00:00Z"),
            Instant.parse("2026-12-24T00:00:05Z"));
    assertEquals(projected.mutationSummary(), withRun.mutationSummary());
  }

  @Test
  void withholdsMutationSummaryUnlessIntegrityJUnitAndMutationHaveUsableVerdicts() {
    VerificationView blocked = sourceView();
    blocked =
        new VerificationView(
            blocked.schemaVersion(),
            blocked.generatedAt(),
            blocked.verdict(),
            blocked.expectedConsumptionEnforced(),
            List.of(
                new EvidenceGate("CONTRACT_INTEGRITY", EvidenceVerdict.PASS, null),
                new EvidenceGate("JUNIT", EvidenceVerdict.INCOMPLETE, "missing baseline"),
                new EvidenceGate("MUTATION", EvidenceVerdict.INCOMPLETE, "missing matrix")),
            blocked.acceptanceConditions());

    assertEquals(null, ReportViews.withMutationAttribution(blocked, matrix()).mutationSummary());
    assertTrue(
        ReportViews.withMutationAttribution(blocked, matrix()).acceptanceConditions().stream()
            .allMatch(ac -> ac.undetectedMutations().isEmpty()));
  }

  @Test
  void zeroMutationMatrixHasNoReaderSummaryOrAcMisses() {
    PitMutationAttribution empty =
        new PitMutationAttribution(
            ToppleCatManagedMutationProfile.PIT_VERSION,
            ToppleCatManagedMutationProfile.PROFILE_ID,
            ToppleCatManagedMutationProfile.operatorIds(),
            0,
            0,
            0,
            List.of(),
            List.of(),
            List.of(),
            List.of(),
            List.of());
    VerificationView projected = ReportViews.withMutationAttribution(sourceView(), empty);

    assertEquals(null, projected.mutationSummary());
    assertTrue(
        projected.acceptanceConditions().stream()
            .allMatch(
                ac -> ac.undetectedMutations().isEmpty() && ac.mutationMissCounts().isEmpty()));
  }

  private static VerificationAcceptanceCondition ac(VerificationView view, String id) {
    return view.acceptanceConditions().stream()
        .filter(item -> item.acId().equals(id))
        .findFirst()
        .orElseThrow();
  }

  private static VerificationView sourceView() {
    return new VerificationView(
        VerificationView.SCHEMA_VERSION,
        Instant.parse("2026-12-24T00:00:00Z"),
        CaseResultStatus.PASS,
        true,
        List.of(
            new EvidenceGate("CONTRACT_INTEGRITY", EvidenceVerdict.PASS, null),
            new EvidenceGate("JUNIT", EvidenceVerdict.PASS, null),
            new EvidenceGate("MUTATION", EvidenceVerdict.FAIL, "synthetic matrix")),
        List.of(ac("AC-ONE"), ac("AC-TWO")),
        null,
        null,
        null,
        null);
  }

  private static VerificationAcceptanceCondition ac(String id) {
    return new VerificationAcceptanceCondition(
        id,
        id,
        CaseResultStatus.PASS,
        List.of(),
        List.of(),
        java.util.Map.of(),
        List.of(),
        List.of(),
        List.of());
  }

  private static PitMutationAttribution matrix() {
    List<PitMutationEvidence> rows =
        List.of(
            mutation("KILLED", true, List.of("AC-ONE", "AC-TWO"), List.of("AC-TWO")),
            mutation("SURVIVED", false, List.of("AC-ONE", "AC-TWO"), List.of()),
            mutation("TIMED_OUT", false, List.of("AC-ONE"), List.of()),
            mutation("NO_COVERAGE", false, List.of("AC-ONE"), List.of()),
            mutation("FUTURE_STATUS", false, List.of("AC-ONE"), List.of()),
            mutation("KILLED", false, List.of(), List.of()),
            mutation("KILLED", true, List.of("AC-ONE"), List.of()));
    return new PitMutationAttribution(
        ToppleCatManagedMutationProfile.PIT_VERSION,
        ToppleCatManagedMutationProfile.PROFILE_ID,
        ToppleCatManagedMutationProfile.operatorIds(),
        rows.size(),
        6,
        1,
        List.of(
            new PitOutcomeCount("KILLED", true, 3),
            new PitOutcomeCount("SURVIVED", false, 1),
            new PitOutcomeCount("TIMED_OUT", false, 1),
            new PitOutcomeCount("NO_COVERAGE", false, 1),
            new PitOutcomeCount("FUTURE_STATUS", false, 1)),
        List.of(new PitOutcomeCount("KILLED", true, 1)),
        List.of(),
        List.of(
            new PitMutationAssessment("AC-ONE", List.of("one()"), 6, 0, List.of(), false),
            new PitMutationAssessment("AC-TWO", List.of("two()"), 2, 1, List.of(), false)),
        rows);
  }

  private static PitMutationEvidence mutation(
      String status, boolean detected, List<String> attributed, List<String> detectedBy) {
    return new PitMutationEvidence(
        detected,
        status,
        "synthetic.Product",
        "Product.java",
        "price",
        "(I)I",
        12,
        0,
        0,
        ToppleCatManagedMutationProfile.operatorIds().getFirst(),
        "synthetic description with/very-long/technical-token/that-must-wrap",
        List.of(),
        List.of(),
        List.of(),
        attributed,
        detectedBy,
        "return price + 1;");
  }
}
