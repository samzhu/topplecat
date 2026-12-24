package io.github.samzhu.topplecat.gradle;

import io.github.samzhu.topplecat.core.AcceptanceContract;
import io.github.samzhu.topplecat.core.ContractDefinition;
import io.github.samzhu.topplecat.core.ContractIntegrityResult;
import io.github.samzhu.topplecat.core.EvidenceVerdict;
import io.github.samzhu.topplecat.core.OperationTemplate;
import io.github.samzhu.topplecat.core.StepTemplate;
import io.github.samzhu.topplecat.report.ApiDescriptionProjection;
import io.github.samzhu.topplecat.report.OperationNote;
import io.github.samzhu.topplecat.report.QueryFileProjection;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

final class ApiDescriptions {
  private ApiDescriptions() {}

  static boolean shouldInspect(List<AcceptanceContract> selectedContracts, Path moduleDirectory) {
    return selectedContracts.stream().anyMatch(ApiDescriptions::hasOperations)
        || hasQueryDirectory(moduleDirectory);
  }

  static boolean hasQueryDirectory(Path moduleDirectory) {
    return Files.isDirectory(QueryFiles.queryRoot(moduleDirectory), LinkOption.NOFOLLOW_LINKS);
  }

  static boolean requiresGraphQl(
      ContractDefinition definition, Set<String> selectedAcceptanceConditionIds) {
    return definition.acceptanceConditions().stream()
        .filter(contract -> selectedAcceptanceConditionIds.contains(contract.acId()))
        .flatMap(contract -> contract.scenario().steps().stream())
        .flatMap(step -> step.operations().stream())
        .anyMatch(ApiDescriptions::isGraphQl);
  }

  static ApiDescriptionProjection forReview(
      List<AcceptanceContract> selectedContracts,
      ContractDefinition completeDefinition,
      Inputs inputs) {
    Map<String, ContractSourceClosure.StepUses> stepUses =
        reviewStepUses(selectedContracts, inputs);
    QueryFiles.Inspection queries = inspectQueries(inputs, stepUses);
    return new ApiDescriptionProjection(
        match(
            completeDefinition.acceptanceConditions(),
            selectedContracts.stream().map(AcceptanceContract::acId).collect(Collectors.toSet()),
            stepUses,
            queries.byName(),
            inputs,
            operations ->
                OpenApiDescriptions.matchForReview(operations, inputs.mainClassDirectories())),
        queryProjection(selectedContracts, stepUses, queries));
  }

  static ApiDescriptionProjection forVerification(
      ContractDefinition completeDefinition,
      Set<String> selectedAcceptanceConditionIds,
      ContractIntegrityResult integrity,
      ContractApprovalFactory.Candidate candidate,
      Inputs inputs,
      Path runDirectory,
      String runId) {
    if (integrity == null
        || integrity.verdict() != EvidenceVerdict.PASS
        || integrity.approvedApprovalDigest() == null
        || !integrity.approvedApprovalDigest().equals(integrity.currentApprovalDigest())
        || !integrity.publicDefinitionMatches()
        || !integrity.addedPaths().isEmpty()
        || !integrity.changedPaths().isEmpty()
        || !integrity.removedPaths().isEmpty()
        || !integrity.changedPolicyFields().isEmpty()
        || !(candidate instanceof ContractApprovalFactory.Ready ready)
        || !integrity.currentApprovalDigest().equals(ready.approval().approvalDigest())) {
      return ApiDescriptionProjection.empty();
    }
    List<AcceptanceContract> selectedContracts =
        completeDefinition.acceptanceConditions().stream()
            .filter(contract -> selectedAcceptanceConditionIds.contains(contract.acId()))
            .toList();
    List<OperationNote> notes =
        selectedContracts.stream().anyMatch(ApiDescriptions::hasOperations)
            ? match(
                completeDefinition.acceptanceConditions(),
                selectedAcceptanceConditionIds,
                ready.checkedSources().stepUses(),
                ready.queries().byName(),
                inputs,
                operations ->
                    OpenApiDescriptions.matchForVerification(
                        operations,
                        inputs.mainClassDirectories(),
                        SpringMvcRegistrations.read(
                            runDirectory, runId, completeDefinition, selectedContracts)))
            : List.of();
    return new ApiDescriptionProjection(
        notes,
        queryProjection(selectedContracts, ready.checkedSources().stepUses(), ready.queries()));
  }

  private static Map<String, QueryFileProjection> queryProjection(
      List<AcceptanceContract> contracts,
      Map<String, ContractSourceClosure.StepUses> stepUses,
      QueryFiles.Inspection inspection) {
    Map<String, QueryFileProjection> projections = new LinkedHashMap<>();
    for (AcceptanceContract contract : contracts) {
      Map<String, List<Integer>> positionsByFile = new LinkedHashMap<>();
      List<Integer> unconfirmed = new ArrayList<>();
      List<StepTemplate> steps = contract.scenario().steps();
      for (int position = 0; position < steps.size(); position++) {
        var step = steps.get(position);
        boolean graphQl = step.operations().stream().anyMatch(ApiDescriptions::isGraphQl);
        ContractSourceClosure.StepUses uses = stepUses.get(step.stepId());
        List<String> directNames =
            uses == null
                ? List.of()
                : uses.directNames().stream()
                    .map(ContractSourceClosure.DocumentName::value)
                    .distinct()
                    .toList();
        List<String> confirmed =
            directNames.stream()
                .map(name -> confirmedFilename(inspection.byName().get(name)))
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        for (String filename : confirmed) {
          positionsByFile.computeIfAbsent(filename, ignored -> new ArrayList<>()).add(position);
        }
        if (confirmed.size() != directNames.size()
            || (uses != null && uses.unresolvedCalls() > 0)
            || (directNames.isEmpty() && graphQl)) {
          unconfirmed.add(position);
        }
      }
      List<QueryFileProjection.FileReference> files =
          positionsByFile.entrySet().stream()
              .map(entry -> new QueryFileProjection.FileReference(entry.getKey(), entry.getValue()))
              .toList();
      if (!files.isEmpty() || !unconfirmed.isEmpty()) {
        projections.put(contract.acId(), new QueryFileProjection(files, unconfirmed));
      }
    }
    return Map.copyOf(projections);
  }

  private static List<OperationNote> match(
      List<AcceptanceContract> completeContracts,
      Set<String> visibleAcceptanceConditionIds,
      Map<String, ContractSourceClosure.StepUses> stepUses,
      Map<String, QueryFiles.Resolution> queries,
      Inputs inputs,
      Function<List<SelectedOperation>, List<OperationNote>> openApi) {
    List<SelectedOperation> allOperations = SelectedOperation.from(completeContracts);
    List<SelectedOperation> visibleOperations =
        allOperations.stream()
            .filter(selected -> visibleAcceptanceConditionIds.contains(selected.site().acId()))
            .toList();
    List<OperationNote> notes = new ArrayList<>();
    try {
      notes.addAll(openApi.apply(allOperations));
    } catch (RuntimeException ignored) {
    }
    if (!stepUses.isEmpty()
        && visibleOperations.stream().anyMatch(selected -> isGraphQl(selected.operation()))) {
      try {
        notes.addAll(
            GraphQlDescriptions.match(
                allOperations,
                stepUses,
                queries,
                trustedSchemas(inputs),
                inputs.parserClasspath()));
      } catch (RuntimeException ignored) {
      }
    }
    return OperationNote.unambiguous(
        notes.stream()
            .filter(note -> visibleAcceptanceConditionIds.contains(note.site().acId()))
            .toList());
  }

  private static String confirmedFilename(QueryFiles.Resolution resolution) {
    if (!(resolution instanceof QueryFiles.Proven proven)) return null;
    String path = proven.file().entry().path();
    return path.substring(path.lastIndexOf('/') + 1);
  }

  private static boolean isGraphQl(OperationTemplate operation) {
    return operation.method().equalsIgnoreCase("POST") && operation.uri().equals("/graphql");
  }

  private static boolean hasOperations(AcceptanceContract contract) {
    return contract.scenario().steps().stream().anyMatch(step -> !step.operations().isEmpty());
  }

  private static Map<String, ContractSourceClosure.StepUses> reviewStepUses(
      List<AcceptanceContract> selectedContracts, Inputs inputs) {
    if (!hasQueryDirectory(inputs.moduleDirectory())) return Map.of();
    Set<String> stepMethods =
        selectedContracts.stream()
            .flatMap(contract -> contract.scenario().steps().stream())
            .map(step -> step.stepId())
            .collect(Collectors.toSet());
    if (stepMethods.isEmpty()) return Map.of();
    try {
      return ContractSourceClosure.forReview(
          inputs.projectRoot(),
          inputs.testSourceRoots(),
          inputs.testCompileClasspath(),
          stepMethods);
    } catch (RuntimeException ignored) {
      return Map.of();
    }
  }

  private static QueryFiles.Inspection inspectQueries(
      Inputs inputs, Map<String, ContractSourceClosure.StepUses> stepUses) {
    try {
      return QueryFiles.inspect(
          inputs.projectRoot(),
          inputs.resources(),
          new ContractSourceClosure.CheckedSources(Set.of(), stepUses));
    } catch (RuntimeException ignored) {
      return new QueryFiles.Inspection(Map.of(), 0);
    }
  }

  private static List<Path> trustedSchemas(Inputs inputs) {
    Path root = inputs.schemaRoot().toAbsolutePath().normalize();
    Path graphQlRoot = root.resolve("graphql");
    try {
      Path realRoot = root.toRealPath();
      List<Path> trusted = new ArrayList<>();
      for (Path file : inputs.schemaFiles()) {
        Path normalized = file.toAbsolutePath().normalize();
        if (!normalized.startsWith(graphQlRoot)
            || !isSchemaFile(normalized)
            || !Files.isRegularFile(normalized, LinkOption.NOFOLLOW_LINKS)) continue;
        Path cursor = graphQlRoot;
        boolean symlink = Files.isSymbolicLink(cursor);
        for (Path part : graphQlRoot.relativize(normalized)) {
          cursor = cursor.resolve(part);
          symlink |= Files.isSymbolicLink(cursor);
        }
        if (symlink || !normalized.toRealPath().startsWith(realRoot)) continue;
        trusted.add(normalized);
      }
      return List.copyOf(trusted);
    } catch (IOException | RuntimeException ignored) {
      return List.of();
    }
  }

  private static boolean isSchemaFile(Path file) {
    String name = file.getFileName().toString();
    return name.endsWith(".graphqls") || name.endsWith(".gqls");
  }

  record Inputs(
      Path projectRoot,
      Path moduleDirectory,
      Collection<Path> testSourceRoots,
      Collection<Path> testCompileClasspath,
      QueryFiles.ResourceInputs resources,
      List<Path> mainClassDirectories,
      List<Path> schemaFiles,
      Path schemaRoot,
      List<Path> parserClasspath) {
    Inputs {
      testSourceRoots = List.copyOf(testSourceRoots);
      testCompileClasspath = List.copyOf(testCompileClasspath);
      mainClassDirectories = List.copyOf(mainClassDirectories);
      schemaFiles = List.copyOf(schemaFiles);
      parserClasspath = List.copyOf(parserClasspath);
    }
  }
}
