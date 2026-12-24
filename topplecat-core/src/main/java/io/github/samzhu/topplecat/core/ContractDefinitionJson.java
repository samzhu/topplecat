package io.github.samzhu.topplecat.core;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.cfg.JsonNodeFeature;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/** Canonical JSON and digest support for schema-versioned definitions. */
public final class ContractDefinitionJson {
  private static final JsonMapper JSON =
      JsonMapper.builder()
          .enable(JsonNodeFeature.USE_BIG_DECIMAL_FOR_FLOATS)
          .enable(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY)
          .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
          .build();

  private ContractDefinitionJson() {}

  public static String write(ContractDefinition definition) {
    ContractDefinition projection =
        new ContractDefinition(
            definition.schemaVersion(),
            definition.digest(),
            definition.publicDigest(),
            definition.acceptanceConditions().stream()
                .map(ContractDefinitionJson::projectAcceptanceCondition)
                .toList());
    return JSON.writerWithDefaultPrettyPrinter().writeValueAsString(projection) + "\n";
  }

  private static AcceptanceContract projectAcceptanceCondition(AcceptanceContract contract) {
    return new AcceptanceContract(
        contract.acId(),
        contract.title(),
        contract.scenario(),
        contract.cases().stream().map(ContractDefinitionJson::projectCase).toList(),
        contract.properties());
  }

  private static CaseDefinition projectCase(CaseDefinition testCase) {
    return new CaseDefinition(
        testCase.caseId(),
        testCase.acId(),
        testCase.visibility(),
        EvidenceSafety.safeProjection(testCase.inputs()),
        EvidenceSafety.safeProjection(testCase.expected()));
  }

  public static ContractDefinition read(String source) {
    try {
      return JSON.readValue(source, ContractDefinition.class);
    } catch (RuntimeException exception) {
      throw domainFailure(exception);
    }
  }

  private static RuntimeException domainFailure(RuntimeException exception) {
    for (Throwable current = exception; current != null; current = current.getCause()) {
      if (current instanceof ToppleCatException domain) {
        return domain;
      }
    }
    return exception;
  }

  static String digest(String schemaVersion, List<AcceptanceContract> acceptanceConditions) {
    List<Map<String, Object>> contracts =
        acceptanceConditions.stream()
            .map(contract -> {
              Map<String, Object> result = new TreeMap<>();
              result.put("acId", contract.acId());
              result.put("title", contract.title());
              result.put("scenarioId", contract.scenario().scenarioId());
              result.put(
                  "acceptanceTestMethodIdentity",
                  contract.scenario().acceptanceTestMethodIdentity());
              result.put("scenarioParameterIndex", contract.scenario().scenarioParameterIndex());
              result.put("stageParameters", contract.scenario().stageParameters());
              result.put(
                  "steps",
                  contract.scenario().steps().stream()
                      .map(step ->
                          Map.of(
                              "stepId",
                              step.stepId(),
                              "stageBinaryName",
                              step.stageBinaryName(),
                              "phase",
                              step.phase().name(),
                              "tokens",
                              step.tokens(),
                              "argumentBindings",
                              step.argumentBindings(),
                              "operations",
                              step.operations(),
                              "checks",
                              step.checks()))
                      .toList());
              result.put(
                  "cases",
                  contract.cases().stream()
                      .sorted(java.util.Comparator.comparing(CaseDefinition::caseId))
                      .map(testCase ->
                          Map.of(
                              "caseId",
                              testCase.caseId(),
                              "acId",
                              testCase.acId(),
                              "visibility",
                              testCase.visibility().name(),
                              "inputs",
                              sorted(testCase.inputs()),
                              "expected",
                              sorted(testCase.expected())))
                      .toList());
              result.put(
                  "properties",
                  contract.properties().stream()
                      .map(property ->
                          Map.of(
                              "acId",
                              property.acId(),
                              "methodIdentity",
                              property.methodIdentity(),
                              "title",
                              property.title(),
                              "tries",
                              property.tries(),
                              "maxDiscards",
                              property.maxDiscards(),
                              "maxShrinks",
                              property.maxShrinks(),
                              "sourceDigest",
                              property.sourceDigest()))
                      .toList());
              return result;
            })
            .toList();
    return Hashing.sha256(
        JSON.writeValueAsString(
                Map.of("schemaVersion", schemaVersion, "acceptanceConditions", contracts))
            .getBytes(StandardCharsets.UTF_8));
  }

  private static JsonNode sorted(JsonNode value) {
    if (value.isObject()) {
      ObjectNode result = JSON.createObjectNode();
      value.propertyNames().stream()
          .sorted()
          .forEach(name -> result.set(name, sorted(value.get(name))));
      return result;
    }
    if (value.isArray()) {
      ArrayNode result = JSON.createArrayNode();
      value.valueStream().forEach(item -> result.add(sorted(item)));
      return result;
    }
    return value.deepCopy();
  }
}
