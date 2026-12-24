package io.github.samzhu.topplecat.core;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Immutable, versioned contract assembled from compiler descriptors and typed case data.
 *
 * <p>The definition deliberately has no execution status, duration, failure, or attachment fields.
 * Those belong to a {@link VerificationRun} and are projected separately.
 *
 * <p>Both digests hash the original typed values. Serialized case values may be masked for storage.
 */
public record ContractDefinition(
    String schemaVersion,
    String digest,
    String publicDigest,
    List<AcceptanceContract> acceptanceConditions) {
  public static final String SCHEMA_VERSION = "topplecat.contract-definition.v4";

  public ContractDefinition {
    if (!SCHEMA_VERSION.equals(schemaVersion)) {
      throw new ToppleCatException("Unsupported contract-definition schema: " + schemaVersion);
    }
    if (digest == null || digest.isBlank() || publicDigest == null || publicDigest.isBlank()) {
      throw new ToppleCatException("Contract definition digests are required.");
    }
    acceptanceConditions = sorted(acceptanceConditions);
  }

  public static ContractDefinition withComputedDigest(
      List<AcceptanceContract> acceptanceConditions) {
    List<AcceptanceContract> sorted = sorted(acceptanceConditions);
    String digest = ContractDefinitionJson.digest(SCHEMA_VERSION, sorted);
    boolean hasHiddenCases =
        sorted.stream()
            .flatMap(contract -> contract.cases().stream())
            .anyMatch(testCase -> testCase.visibility() == CaseVisibility.HIDDEN);
    String publicDigest =
        hasHiddenCases
            ? ContractDefinitionJson.digest(SCHEMA_VERSION, publicContracts(sorted))
            : digest;
    return new ContractDefinition(SCHEMA_VERSION, digest, publicDigest, sorted);
  }

  private static List<AcceptanceContract> publicContracts(List<AcceptanceContract> contracts) {
    return contracts.stream()
        .map(contract ->
            new AcceptanceContract(
                contract.acId(),
                contract.title(),
                contract.scenario(),
                contract.cases().stream()
                    .filter(testCase -> testCase.visibility() == CaseVisibility.PUBLIC)
                    .toList(),
                contract.properties()))
        .toList();
  }

  private static List<AcceptanceContract> sorted(List<AcceptanceContract> values) {
    Objects.requireNonNull(values, "acceptanceConditions");
    List<AcceptanceContract> result =
        values.stream().sorted(Comparator.comparing(AcceptanceContract::acId)).toList();
    if (result.stream().map(AcceptanceContract::acId).distinct().count() != result.size()) {
      throw new ToppleCatException("Contract definition contains duplicate AC ids.");
    }
    return List.copyOf(result);
  }
}
