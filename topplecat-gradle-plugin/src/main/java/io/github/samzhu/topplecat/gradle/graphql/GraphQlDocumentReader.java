package io.github.samzhu.topplecat.gradle.graphql;

import java.util.List;
import java.util.Map;
import java.util.Optional;

public interface GraphQlDocumentReader {
  Optional<ParsedOperation> read(String query);

  record ParsedOperation(
      SummaryDescription summary,
      Map<String, InputDescription> variables,
      Map<String, ResponseDescription> responseFields) {
    public ParsedOperation {
      variables = Map.copyOf(variables);
      responseFields = Map.copyOf(responseFields);
    }
  }

  record SummaryDescription(String sourceName, String responseKey, String text) {}

  record InputDescription(String sourceName, String responseKey, String argument, String text) {}

  record ResponseDescription(List<String> sourcePath, List<String> responsePath, String text) {
    public ResponseDescription {
      sourcePath = List.copyOf(sourcePath);
      responsePath = List.copyOf(responsePath);
    }
  }
}
