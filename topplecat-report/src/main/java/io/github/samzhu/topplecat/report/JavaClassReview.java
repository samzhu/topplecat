package io.github.samzhu.topplecat.report;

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
    Map<String, Map<String, String>> stepSources) {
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
    acceptanceJavadocs = Map.copyOf(acceptanceJavadocs);
    Map<String, Map<String, String>> orderedSteps = new LinkedHashMap<>();
    stepSources.forEach((ac, sources) ->
        orderedSteps.put(ac, Collections.unmodifiableMap(new LinkedHashMap<>(sources))));
    stepSources = Collections.unmodifiableMap(orderedSteps);
  }
}
