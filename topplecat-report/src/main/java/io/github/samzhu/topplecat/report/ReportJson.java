package io.github.samzhu.topplecat.report;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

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
    writeExactCaseValues(review, page);
    return JSON.writerWithDefaultPrettyPrinter().writeValueAsString(page) + "\n";
  }

  private static void writeExactCaseValues(JavaClassReview review, ObjectNode page) {
    ArrayNode projectedAcs =
        (ArrayNode) ((ObjectNode) page.get("view")).get("acceptanceConditions");
    for (int acIndex = 0; acIndex < review.view().acceptanceConditions().size(); acIndex++) {
      ReviewAcceptanceCondition ac = review.view().acceptanceConditions().get(acIndex);
      ArrayNode projectedCases = (ArrayNode) ((ObjectNode) projectedAcs.get(acIndex)).get("cases");
      for (int caseIndex = 0; caseIndex < ac.cases().size(); caseIndex++) {
        ReviewCase row = ac.cases().get(caseIndex);
        ObjectNode projectedCase = (ObjectNode) projectedCases.get(caseIndex);
        projectedCase.put("inputsHtml", exactValuesHtml("inputs", row.inputs()));
        projectedCase.put("expectedHtml", exactValuesHtml("expected", row.expected()));
      }
    }
  }

  private static String exactValuesHtml(String prefix, JsonNode value) {
    Map<String, String> values = new LinkedHashMap<>();
    flatten(prefix, value, values);
    StringBuilder html = new StringBuilder("<dl class=\"key-values\">");
    values.forEach((path, raw) ->
        html.append("<div><dt>")
            .append(htmlEscape(path))
            .append("</dt><dd>")
            .append(htmlEscape(raw))
            .append("</dd></div>"));
    return html.append("</dl>").toString();
  }

  private static String htmlEscape(String value) {
    return value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;");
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
                Map.of("schemaVersion", "topplecat.class-review-index.v1", "classes", classes))
        + "\n";
  }
}
