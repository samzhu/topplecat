package io.github.samzhu.topplecat.report;

import io.github.samzhu.topplecat.core.ReviewDocument;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/** A checked, reviewer-only Spec Review for one declaring Java test class. */
public record JavaClassReview(
    String className,
    String title,
    String classJavadoc,
    ReviewView view,
    Map<String, String> acceptanceJavadocs,
    Map<String, Map<String, String>> stepSources,
    ReviewDocument document,
    Map<String, ReviewDocument> acceptanceDocuments) {
  public JavaClassReview(
      String className,
      String title,
      String classJavadoc,
      ReviewView view,
      Map<String, String> acceptanceJavadocs,
      Map<String, Map<String, String>> stepSources) {
    this(
        className,
        title,
        classJavadoc,
        view,
        acceptanceJavadocs,
        stepSources,
        ReviewDocument.empty(),
        Map.of());
  }

  public JavaClassReview {
    if (className == null || className.isBlank()) {
      throw new IllegalArgumentException("Spec Review requires a Java class name.");
    }
    title =
        title == null || title.isBlank()
            ? className.substring(className.lastIndexOf('.') + 1)
            : title;
    classJavadoc = classJavadoc == null ? "" : classJavadoc;
    view = Objects.requireNonNull(view, "view");
    document = document == null ? ReviewDocument.empty() : document;
    acceptanceJavadocs = Map.copyOf(acceptanceJavadocs);
    acceptanceDocuments = acceptanceDocuments == null ? Map.of() : Map.copyOf(acceptanceDocuments);
    Map<String, Map<String, String>> orderedSteps = new LinkedHashMap<>();
    stepSources.forEach((ac, sources) ->
        orderedSteps.put(ac, Collections.unmodifiableMap(new LinkedHashMap<>(sources))));
    stepSources = Collections.unmodifiableMap(orderedSteps);
  }
}
