package io.github.samzhu.topplecat.report;

import java.util.List;

/** Reviewer-only, non-execution projection of one acceptance condition. */
public record ReviewAcceptanceCondition(
    String acId,
    String title,
    List<ReviewCase> cases,
    ReviewMethod method,
    List<ReviewProperty> properties,
    QueryFileProjection queryFiles) {
  public ReviewAcceptanceCondition {
    cases = List.copyOf(cases);
    method = method == null ? new ReviewMethod(List.of(), "") : method;
    properties = List.copyOf(properties == null ? List.of() : properties);
    queryFiles = queryFiles == null ? QueryFileProjection.empty() : queryFiles;
  }

  public ReviewAcceptanceCondition(
      String acId, String title, List<ReviewCase> cases, ReviewMethod method) {
    this(acId, title, cases, method, List.of(), QueryFileProjection.empty());
  }

  public ReviewAcceptanceCondition(
      String acId,
      String title,
      List<ReviewCase> cases,
      ReviewMethod method,
      List<ReviewProperty> properties) {
    this(acId, title, cases, method, properties, QueryFileProjection.empty());
  }
}
