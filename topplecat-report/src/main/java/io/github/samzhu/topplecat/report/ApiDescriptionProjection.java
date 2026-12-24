package io.github.samzhu.topplecat.report;

import java.util.List;
import java.util.Map;

/** One immutable report input for matched API notes and AC-scoped query references. */
public record ApiDescriptionProjection(
    List<OperationNote> operationNotes, Map<String, QueryFileProjection> queryFilesByAc) {
  public ApiDescriptionProjection {
    operationNotes = List.copyOf(operationNotes == null ? List.of() : operationNotes);
    queryFilesByAc = Map.copyOf(queryFilesByAc == null ? Map.of() : queryFilesByAc);
  }

  public static ApiDescriptionProjection empty() {
    return new ApiDescriptionProjection(List.of(), Map.of());
  }
}
