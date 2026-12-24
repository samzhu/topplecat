package io.github.samzhu.topplecat.gradle;

import io.github.samzhu.topplecat.core.AcceptanceContract;
import io.github.samzhu.topplecat.core.CaseVisibility;
import io.github.samzhu.topplecat.core.ContractDefinition;
import io.github.samzhu.topplecat.core.ContractDefinitionJson;
import io.github.samzhu.topplecat.core.SelectedSpecScopeJson;
import io.github.samzhu.topplecat.gradle.MvcObservation.Lookup;
import io.github.samzhu.topplecat.gradle.MvcObservation.Query;
import io.github.samzhu.topplecat.report.OperationNote.Site;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import tools.jackson.databind.json.JsonMapper;

final class SpringMvcRegistrations {
  private static final int MAX_TOTAL_BYTES = 8 * 1024 * 1024;

  private SpringMvcRegistrations() {}

  static boolean prepare(Path run, Path definitionFile, String scopeFile) throws IOException {
    var definition = ContractDefinitionJson.read(Files.readString(definitionFile));
    var contracts = definition.acceptanceConditions();
    if (!scopeFile.isBlank()) {
      var scope = SelectedSpecScopeJson.read(Files.readString(Path.of(scopeFile)));
      var selected = Set.copyOf(scope.acceptanceConditionIds());
      contracts = contracts.stream().filter(ac -> selected.contains(ac.acId())).toList();
    }
    var lookups = lookups(contracts);
    if (lookups.isEmpty()) return false;
    var runId = Files.readString(run.resolve("run-id")).trim();
    var plan = new MvcObservation.Plan(runId, definition.publicDigest(), lookups);
    byte[] bytes = JsonMapper.shared().writeValueAsBytes(plan);
    if (bytes.length > MvcObservation.MAX_BYTES) return false;
    Files.write(run.resolve(MvcObservation.PLAN_FILE), bytes, StandardOpenOption.CREATE_NEW);
    return true;
  }

  private static Map<String, Lookup> lookups(List<AcceptanceContract> contracts) {
    Map<String, Lookup> result = new HashMap<>();
    for (var contract : contracts) {
      if (contract.cases().stream().noneMatch(row -> row.visibility() == CaseVisibility.PUBLIC))
        continue;
      var steps = contract.scenario().steps();
      List<Query> queries = new ArrayList<>();
      for (int index = 0; index < steps.size(); index++) {
        for (var op : steps.get(index).operations()) {
          if (!OpenApiDescriptions.isStaticRequest(op)) continue;
          queries.add(
              new Query(
                  index,
                  op.id(),
                  op.method().toUpperCase(Locale.ROOT),
                  op.uri(),
                  op.contentType()));
        }
      }
      if (!queries.isEmpty()) {
        result.put(
            contract.acId(),
            new Lookup(contract.scenario().acceptanceTestMethodIdentity(), queries));
      }
    }
    return result;
  }

  static Map<Site, String> read(
      Path run, String runId, ContractDefinition definition, List<AcceptanceContract> selected) {
    Path dir = run.resolve(MvcObservation.DIRECTORY);
    if (!Files.isDirectory(dir, LinkOption.NOFOLLOW_LINKS)) return Map.of();
    var expected = lookups(selected);
    Map<String, AcceptanceContract> byAc = new HashMap<>();
    Map<String, Long> remaining = new HashMap<>();
    for (var contract : selected) {
      byAc.put(contract.acId(), contract);
      remaining.put(
          contract.acId(),
          contract.cases().stream()
              .filter(row -> row.visibility() == CaseVisibility.PUBLIC)
              .count());
    }
    Map<Site, String> handlers = new HashMap<>();
    int budget = MAX_TOTAL_BYTES;
    try (var entries = Files.newDirectoryStream(dir, "*.json")) {
      for (Path file : entries) {
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) return Map.of();
        byte[] bytes;
        try (var in = Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS)) {
          bytes = in.readNBytes(Math.min(budget, MvcObservation.MAX_BYTES) + 1);
        }
        budget -= bytes.length;
        if (budget < 0 || bytes.length > MvcObservation.MAX_BYTES) return Map.of();
        var observation = JsonMapper.shared().readValue(bytes, MvcObservation.class);
        String ac = observation.acId();
        Lookup lookup = expected.get(ac);
        if (lookup == null
            || !runId.equals(observation.runId())
            || !definition.publicDigest().equals(observation.publicDigest())
            || !lookup.acceptanceMethod().equals(observation.acceptanceMethod())
            || lookup.queries().size() != observation.bindings().size()
            || remaining.merge(ac, -1L, Long::sum) < 0) return Map.of();
        var steps = byAc.get(ac).scenario().steps();
        for (int i = 0; i < observation.bindings().size(); i++) {
          var binding = observation.bindings().get(i);
          Query query = lookup.queries().get(i);
          if (binding.stepIndex() != query.stepIndex()
              || !binding.operationId().equals(query.operationId())) return Map.of();
          var step = steps.get(query.stepIndex());
          var site = new Site(ac, query.stepIndex(), step.stepId(), query.operationId());
          handlers.merge(site, binding.handler(), (a, b) -> a.equals(b) ? a : "");
        }
      }
    } catch (IOException | RuntimeException ignored) {
      return Map.of();
    }
    handlers.keySet().removeIf(site -> remaining.get(site.acId()) != 0);
    return Map.copyOf(handlers);
  }
}
