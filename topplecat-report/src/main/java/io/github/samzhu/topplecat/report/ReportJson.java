package io.github.samzhu.topplecat.report;

import io.github.samzhu.topplecat.core.EvidenceSafety;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.cfg.JsonNodeFeature;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/** Current JSON codecs for the reviewer-only Review and Verification projections. */
public final class ReportJson {
  private static final JsonMapper JSON =
      JsonMapper.builder().enable(JsonNodeFeature.USE_BIG_DECIMAL_FOR_FLOATS).build();
  private static final BigInteger MAX_SAFE_INTEGER = BigInteger.valueOf(9_007_199_254_740_991L);

  private ReportJson() {}

  public static String writeVerification(VerificationView view) {
    ObjectNode page = (ObjectNode) EvidenceSafety.safeProjection(JSON.valueToTree(view));
    writeExactJsonValues(page);
    return JSON.writerWithDefaultPrettyPrinter().writeValueAsString(page) + "\n";
  }

  public static VerificationView readVerification(String source) {
    return JSON.readValue(source, VerificationView.class);
  }

  public static JavaClassReview readJavaClassReview(String source) {
    return JSON.readValue(source, JavaClassReview.class);
  }

  public static String writeJavaClassReview(JavaClassReview original) {
    JavaClassReview review = safeReview(original);
    ObjectNode page = JSON.valueToTree(review);
    Set<String> acIds =
        review.view().acceptanceConditions().stream()
            .map(ReviewAcceptanceCondition::acId)
            .collect(java.util.stream.Collectors.toSet());
    if (review.document().markdown()) {
      page.put(
          "classJavadocHtml",
          ReviewMarkdownRenderer.render(review.classJavadoc(), review.document(), acIds));
    }
    var renderedJavadocs = JSON.createObjectNode();
    for (var entry : review.acceptanceDocuments().entrySet()) {
      if (entry.getValue().markdown()) {
        renderedJavadocs.put(
            entry.getKey(),
            ReviewMarkdownRenderer.render(
                review.acceptanceJavadocs().getOrDefault(entry.getKey(), ""),
                entry.getValue(),
                acIds));
      }
    }
    page.set("acceptanceJavadocsHtml", renderedJavadocs);
    page.set("acceptanceExamples", writeAcceptanceExamples(review));
    writeExactJsonValues(page);
    return JSON.writerWithDefaultPrettyPrinter()
            .writeValueAsString(EvidenceSafety.safeProjection(page))
        + "\n";
  }

  private static JavaClassReview safeReview(JavaClassReview review) {
    JsonNode safe = EvidenceSafety.safeProjection(JSON.valueToTree(review));
    try {
      return JSON.treeToValue(safe, JavaClassReview.class);
    } catch (tools.jackson.core.JacksonException exception) {
      throw new IllegalStateException("Cannot create a safe Java Spec Review projection.");
    }
  }

  private static void writeExactJsonValues(ObjectNode page) {
    ObjectNode numbers = JSON.createObjectNode();
    collectExactJsonNumbers(page, "", numbers);
    page.set("exactJsonValues", numbers);
  }

  private static void collectExactJsonNumbers(JsonNode value, String pointer, ObjectNode numbers) {
    if (value.isNumber()) {
      if (value.isIntegralNumber()) {
        BigInteger integer = value.bigIntegerValue();
        if (integer.abs().compareTo(MAX_SAFE_INTEGER) > 0) numbers.put(pointer, value.toString());
      } else {
        BigDecimal decimal = value.decimalValue();
        double javascriptNumber = value.doubleValue();
        if (!Double.isFinite(javascriptNumber)
            || BigDecimal.valueOf(javascriptNumber).compareTo(decimal) != 0) {
          numbers.put(pointer, value.toString());
        }
      }
      return;
    }
    if (value.isArray()) {
      for (int index = 0; index < value.size(); index++) {
        collectExactJsonNumbers(value.get(index), pointer + "/" + index, numbers);
      }
      return;
    }
    if (value.isObject()) {
      value
          .properties()
          .forEach(entry ->
              collectExactJsonNumbers(
                  entry.getValue(), pointer + "/" + pointerSegment(entry.getKey()), numbers));
    }
  }

  private static String pointerSegment(String value) {
    return value.replace("~", "~0").replace("/", "~1");
  }

  private static ObjectNode writeAcceptanceExamples(JavaClassReview review) {
    ObjectNode output = JSON.createObjectNode();
    for (ReviewAcceptanceCondition ac : review.view().acceptanceConditions()) {
      List<Map<String, String>> flattenedRows = new java.util.ArrayList<>();
      LinkedHashSet<String> valueColumns = new LinkedHashSet<>();
      for (ReviewCase row : ac.cases()) {
        Map<String, String> values = new LinkedHashMap<>();
        flatten("inputs", row.inputs(), values);
        flatten("expected", row.expected(), values);
        valueColumns.addAll(values.keySet());
        flattenedRows.add(values);
      }
      ArrayNode columns = JSON.createArrayNode();
      columns.add("caseId");
      columns.add("visibility");
      valueColumns.forEach(columns::add);
      ArrayNode rows = JSON.createArrayNode();
      for (int index = 0; index < ac.cases().size(); index++) {
        ReviewCase row = ac.cases().get(index);
        Map<String, String> values = flattenedRows.get(index);
        ObjectNode rendered = JSON.createObjectNode();
        rendered.put("caseIndex", index);
        rendered.put("caseId", row.caseId());
        rendered.put("visibility", row.visibility().name());
        ArrayNode cells = JSON.createArrayNode();
        for (String column : valueColumns) {
          String value = values.get(column);
          if (value == null) cells.addNull();
          else cells.add(value);
        }
        rendered.set("values", cells);
        rows.add(rendered);
      }
      ObjectNode table = JSON.createObjectNode();
      table.set("columns", columns);
      table.set("rows", rows);
      output.set(ac.acId(), table);
    }
    return output;
  }

  private static void flatten(String path, JsonNode value, Map<String, String> output) {
    if (value.isObject()) {
      if (value.isEmpty()) output.put(path, "{}");
      else
        value
            .properties()
            .forEach(
                entry -> flatten(path + pathSegment(entry.getKey()), entry.getValue(), output));
    } else if (value.isArray()) {
      output.put(path, value.toString());
    } else {
      output.put(path, value.toString());
    }
  }

  private static String pathSegment(String value) {
    if (value.matches("[A-Za-z_][A-Za-z0-9_-]*")) return "." + value;
    return "[\""
        + value
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "\\r")
            .replace("\t", "\\t")
        + "\"]";
  }

  static String writeJavaClassReviewIndex(List<HtmlBundleWriter.ReviewIndexEntry> classes) {
    return JSON.writerWithDefaultPrettyPrinter()
            .writeValueAsString(
                EvidenceSafety.safeProjection(
                    JSON.valueToTree(
                        Map.of(
                            "schemaVersion",
                            "topplecat.class-review-index.v1",
                            "classes",
                            classes))))
        + "\n";
  }
}
