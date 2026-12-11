package io.github.samzhu.topplecat.core;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.ArrayList;
import java.util.List;
import tools.jackson.databind.json.JsonMapper;

/** Immutable current-run selection of executable AC IDs, optionally resolved from a class. */
public record SelectedSpecScope(
    String schemaVersion,
    List<SelectedSpecDocument> specDocuments,
    List<String> acceptanceConditionIds,
    String acceptanceConditionSetDigest,
    @JsonInclude(JsonInclude.Include.NON_NULL) String testClass) {
  public static final String SCHEMA_VERSION = "topplecat.selected-spec-scope.v1";
  private static final JsonMapper JSON = JsonMapper.builder().build();

  public SelectedSpecScope(
      String schemaVersion,
      List<SelectedSpecDocument> specDocuments,
      List<String> acceptanceConditionIds,
      String acceptanceConditionSetDigest) {
    this(schemaVersion, specDocuments, acceptanceConditionIds, acceptanceConditionSetDigest, null);
  }

  public SelectedSpecScope {
    specDocuments = List.copyOf(specDocuments == null ? List.of() : specDocuments);
    acceptanceConditionIds =
        List.copyOf(acceptanceConditionIds == null ? List.of() : acceptanceConditionIds);
    if (!SCHEMA_VERSION.equals(schemaVersion)
        || !sortedDocuments(specDocuments)
        || !orderedAcceptanceConditions(acceptanceConditionIds)
        || testClass != null
            && (testClass.isBlank() || !specDocuments.isEmpty() || acceptanceConditionIds.isEmpty())
        || acceptanceConditionSetDigest == null
        || !acceptanceConditionSetDigest.matches("[0-9a-f]{64}")
        || !acceptanceConditionSetDigest.equals(
            digest(specDocuments, acceptanceConditionIds, testClass))) {
      throw new ToppleCatException("Selected Spec scope is invalid.");
    }
  }

  public static SelectedSpecScope create(
      List<SelectedSpecDocument> specDocuments, List<String> acceptanceConditionIds) {
    List<SelectedSpecDocument> documents =
        new ArrayList<>(specDocuments == null ? List.of() : specDocuments);
    documents.sort(SelectedSpecDocument::compareTo);
    List<String> acIds =
        new ArrayList<>(acceptanceConditionIds == null ? List.of() : acceptanceConditionIds);
    return new SelectedSpecScope(SCHEMA_VERSION, documents, acIds, digest(documents, acIds, null));
  }

  public static SelectedSpecScope forTestClass(String testClass, List<String> acIds) {
    return new SelectedSpecScope(
        SCHEMA_VERSION, List.of(), acIds, digest(List.of(), acIds, testClass), testClass);
  }

  public static SelectedSpecScope empty() {
    return create(List.of(), List.of());
  }

  /** True when a run selected one or more Spec documents or Acceptance Conditions. */
  public boolean selected() {
    return !specDocuments.isEmpty() || !acceptanceConditionIds.isEmpty();
  }

  private static String digest(
      List<SelectedSpecDocument> documents, List<String> acIds, String testClass) {
    if (testClass != null) {
      return Hashing.sha256(
          JSON.writeValueAsBytes(new ClassDigestPayload(SCHEMA_VERSION, testClass, acIds)));
    }
    return Hashing.sha256(
        JSON.writeValueAsBytes(new DigestPayload(SCHEMA_VERSION, documents, acIds)));
  }

  private static boolean sortedDocuments(List<SelectedSpecDocument> documents) {
    SelectedSpecDocument previous = null;
    for (SelectedSpecDocument document : documents) {
      if (document == null || previous != null && previous.compareTo(document) >= 0) {
        return false;
      }
      previous = document;
    }
    return true;
  }

  private static boolean orderedAcceptanceConditions(List<String> acIds) {
    java.util.Set<String> seen = new java.util.HashSet<>();
    for (String acId : acIds) {
      if (acId == null || !acId.matches("AC-[A-Za-z0-9][A-Za-z0-9-]*") || !seen.add(acId)) {
        return false;
      }
    }
    return true;
  }

  private record DigestPayload(
      String schemaVersion,
      List<SelectedSpecDocument> specDocuments,
      List<String> acceptanceConditionIds) {}

  private record ClassDigestPayload(
      String schemaVersion, String testClass, List<String> acceptanceConditionIds) {}
}
