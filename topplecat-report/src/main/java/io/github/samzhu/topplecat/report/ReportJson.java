package io.github.samzhu.topplecat.report;

import java.util.List;
import java.util.Map;
import tools.jackson.databind.json.JsonMapper;

/** Current JSON codecs for the reviewer-only Review and Verification projections. */
public final class ReportJson {
  private static final JsonMapper JSON = JsonMapper.builder().build();

  private ReportJson() {}

  public static String writeVerification(VerificationView view) {
    return JSON.writerWithDefaultPrettyPrinter().writeValueAsString(view) + "\n";
  }

  public static VerificationView readVerification(String source) {
    return JSON.readValue(source, VerificationView.class);
  }

  public static JavaClassReview readJavaClassReview(String source) {
    return JSON.readValue(source, JavaClassReview.class);
  }

  public static String writeJavaClassReview(JavaClassReview review) {
    return JSON.writerWithDefaultPrettyPrinter().writeValueAsString(review) + "\n";
  }

  static String writeJavaClassReviewIndex(List<HtmlBundleWriter.ReviewIndexEntry> classes) {
    return JSON.writerWithDefaultPrettyPrinter()
            .writeValueAsString(
                Map.of("schemaVersion", "topplecat.class-review-index.v1", "classes", classes))
        + "\n";
  }
}
