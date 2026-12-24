package io.github.samzhu.topplecat.gradle;

import io.github.samzhu.topplecat.core.ContractDefinition;
import io.github.samzhu.topplecat.core.ContractIntegrityResult;
import io.github.samzhu.topplecat.core.EvidenceVerdict;
import io.github.samzhu.topplecat.core.Hashing;
import io.github.samzhu.topplecat.core.PublicContractEntry;
import io.github.samzhu.topplecat.core.ReviewerContractApproval;
import io.github.samzhu.topplecat.core.SelectedSpecScope;
import io.github.samzhu.topplecat.core.ToppleCatException;
import io.github.samzhu.topplecat.core.VerificationPolicy;
import io.github.samzhu.topplecat.junit.CompilerSharedTableReferences;
import io.github.samzhu.topplecat.junit.internal.GraphQlTestResources;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/** Gradle-owned discovery and comparison for the reviewer-approved public contract. */
final class ContractApprovalFactory {
  private static final Set<String> EXCLUDED_TOP_LEVEL =
      Set.of("build", ".gradle", ".git", ".topplecat");

  private ContractApprovalFactory() {}

  static Candidate inspect(InspectionInputs inputs) {
    Path root = normalizedRoot(inputs.buildRoot());
    ContractSourceClosure.CheckedSources checkedSources =
        ContractSourceClosure.resolve(
            root,
            inputs.publicSourceRoots(),
            inputs.compileClasspath(),
            inputs.definition(),
            sharedTableTypes(inputs.compilerOutputDirectory(), inputs.definition()));
    QueryFiles.Inspection inspectedQueries;
    try {
      inspectedQueries = QueryFiles.inspect(root, inputs.resources(), checkedSources);
    } catch (RuntimeException exception) {
      inspectedQueries =
          QueryFiles.uncertainNames(
              checkedSources, "The effective test runtime resources could not be inspected.");
    }
    List<String> mismatchPaths = new ArrayList<>();
    Set<Path> files = new HashSet<>();
    checkedSources.javaFiles().forEach(source -> files.add(checkedFile(root, source)));
    Map<Path, QueryFiles.QueryFile> queriesByPath = new HashMap<>();
    Set<Path> uncertainQueryPaths = new HashSet<>();
    Path queryRoot = QueryFiles.queryRoot(inputs.resources());
    String uncertainReason = inspectedQueries.selectionProblem(checkedSources);
    for (Map.Entry<String, QueryFiles.Resolution> entry : inspectedQueries.byName().entrySet()) {
      String name = entry.getKey();
      QueryFiles.Resolution resolution = entry.getValue();
      QueryFiles.QueryFile query = null;
      if (resolution instanceof QueryFiles.Proven proven) {
        query = proven.file();
      } else if (resolution instanceof QueryFiles.Mismatch mismatch) {
        mismatchPaths.add(mismatch.relativePath());
        query = mismatch.file();
      } else if (resolution instanceof QueryFiles.Uncertain uncertain) {
        if (uncertainReason == null) uncertainReason = uncertain.safeReason();
        for (String extension : GraphQlTestResources.EXTENSIONS) {
          uncertainQueryPaths.add(queryRoot.resolve(name + extension));
        }
      }
      if (query != null) {
        Path path = root.resolve(query.entry().path());
        queriesByPath.put(path, query);
        files.add(path);
      }
    }
    addTree(root, inputs.publicCaseRoot(), files);
    addGradleLogic(root, files, uncertainQueryPaths);
    List<PublicContractEntry> entries = new ArrayList<>();
    for (Path file : files) {
      QueryFiles.QueryFile query = queriesByPath.get(file);
      entries.add(query == null ? entry(root, file) : query.entry());
    }
    List<PublicContractEntry> currentEntries = entries.stream().sorted().toList();
    Set<String> uncertainPaths = new HashSet<>();
    uncertainQueryPaths.forEach(path -> uncertainPaths.add(relative(root, path)));
    ObservedContract observed =
        new ObservedContract(
            currentEntries,
            inputs.definition().publicDigest(),
            inputs.policy(),
            inputs.selectedSpecScope(),
            uncertainPaths);
    if (!mismatchPaths.isEmpty()) {
      return new Mismatch(mismatchPaths, inputs.definition().publicDigest(), observed);
    }
    if (uncertainReason != null) {
      return new Uncertain(uncertainReason, inputs.definition().publicDigest(), observed);
    }
    ReviewerContractApproval approval =
        ReviewerContractApproval.create(
            currentEntries,
            inputs.definition().publicDigest(),
            inputs.policy(),
            inputs.selectedSpecScope());
    return new Ready(approval, checkedSources, inspectedQueries);
  }

  record InspectionInputs(
      Path buildRoot,
      Collection<Path> publicSourceRoots,
      Collection<Path> compileClasspath,
      QueryFiles.ResourceInputs resources,
      Path publicCaseRoot,
      ContractDefinition definition,
      VerificationPolicy policy,
      SelectedSpecScope selectedSpecScope,
      Path compilerOutputDirectory) {
    InspectionInputs {
      publicSourceRoots = List.copyOf(publicSourceRoots);
      compileClasspath = List.copyOf(compileClasspath);
    }
  }

  static ToppleCatException candidateException(Candidate candidate) {
    if (candidate instanceof Mismatch) {
      return new ToppleCatException(
          "A checked GraphQL document differs from its processed test runtime resource."
              + " Mechanical Seal was not changed.");
    }
    if (candidate instanceof Uncertain uncertain) {
      return new ToppleCatException(
          "ToppleCat cannot verify the checked GraphQL document resources. "
              + uncertain.safeReason()
              + " Mechanical Seal was not changed.");
    }
    return new ToppleCatException("ToppleCat could not prepare the Mechanical Seal.");
  }

  static sealed interface Candidate permits Ready, Mismatch, Uncertain {}

  record Ready(
      ReviewerContractApproval approval,
      ContractSourceClosure.CheckedSources checkedSources,
      QueryFiles.Inspection queries)
      implements Candidate {}

  record Mismatch(List<String> paths, String publicDefinitionDigest, ObservedContract observed)
      implements Candidate {
    Mismatch {
      paths = paths.stream().distinct().sorted().toList();
    }
  }

  record Uncertain(String safeReason, String publicDefinitionDigest, ObservedContract observed)
      implements Candidate {}

  record ObservedContract(
      List<PublicContractEntry> publicFiles,
      String publicDefinitionDigest,
      VerificationPolicy policy,
      SelectedSpecScope selectedSpecScope,
      Set<String> uncertainPaths) {
    ObservedContract {
      publicFiles = List.copyOf(publicFiles);
      uncertainPaths = Set.copyOf(uncertainPaths);
    }
  }

  static ContractIntegrityResult compare(ReviewerContractApproval approved, Candidate candidate) {
    if (candidate instanceof Ready ready) {
      return compare(approved, ready.approval());
    }
    if (approved == null) {
      return compare(null, (ReviewerContractApproval) null);
    }
    ObservedContract observed =
        candidate instanceof Mismatch mismatch
            ? mismatch.observed()
            : ((Uncertain) candidate).observed();
    IntegrityChanges changes = changes(approved, observed);
    List<String> mismatchPaths =
        candidate instanceof Mismatch mismatch ? mismatch.paths() : List.of();
    List<String> changed =
        Stream.concat(changes.changed().stream(), mismatchPaths.stream())
            .distinct()
            .sorted()
            .toList();
    return new ContractIntegrityResult(
        ContractIntegrityResult.SCHEMA_VERSION,
        !mismatchPaths.isEmpty() || !matches(changes)
            ? EvidenceVerdict.FAIL
            : EvidenceVerdict.INCOMPLETE,
        approved.approvalDigest(),
        null,
        changes.added(),
        changed,
        changes.removed(),
        changes.definitionMatches(),
        changes.changedPolicy());
  }

  private static Set<String> sharedTableTypes(Path compilerOutput, ContractDefinition definition) {
    if (!Files.isRegularFile(compilerOutput.resolve(CompilerSharedTableReferences.RESOURCE))) {
      if (!definition.acceptanceConditions().isEmpty()) {
        throw new ToppleCatException(
            "Compiler-owned shared table references are missing. Retry ToppleCat Check.");
      }
      return Set.of();
    }
    try {
      var sources = CompilerSharedTableReferences.read(compilerOutput);
      Set<String> result = new HashSet<>();
      sources.references().values().forEach(result::addAll);
      return Set.copyOf(result);
    } catch (IOException exception) {
      throw new ToppleCatException(
          "Cannot read compiler-owned shared table references for the Mechanical Seal.", exception);
    }
  }

  static ContractIntegrityResult compare(
      ReviewerContractApproval approved, ReviewerContractApproval current) {
    if (approved == null) {
      return new ContractIntegrityResult(
          ContractIntegrityResult.SCHEMA_VERSION,
          EvidenceVerdict.INCOMPLETE,
          null,
          current == null ? null : current.approvalDigest(),
          List.of(),
          List.of(),
          List.of(),
          false,
          List.of());
    }
    if (current == null) {
      return new ContractIntegrityResult(
          ContractIntegrityResult.SCHEMA_VERSION,
          EvidenceVerdict.INCOMPLETE,
          approved.approvalDigest(),
          null,
          List.of(),
          List.of(),
          List.of(),
          false,
          List.of());
    }
    IntegrityChanges changes =
        changes(
            approved,
            new ObservedContract(
                current.publicFiles(),
                current.publicDefinitionDigest(),
                current.verificationPolicy(),
                current.selectedSpecScope(),
                Set.of()));
    EvidenceVerdict verdict = matches(changes) ? EvidenceVerdict.PASS : EvidenceVerdict.FAIL;
    return new ContractIntegrityResult(
        ContractIntegrityResult.SCHEMA_VERSION,
        verdict,
        approved.approvalDigest(),
        current.approvalDigest(),
        changes.added(),
        changes.changed(),
        changes.removed(),
        changes.definitionMatches(),
        changes.changedPolicy());
  }

  private static IntegrityChanges changes(
      ReviewerContractApproval approved, ObservedContract current) {
    Map<String, String> before = entries(approved.publicFiles());
    Map<String, String> after = entries(current.publicFiles());
    List<String> added =
        after.keySet().stream().filter(path -> !before.containsKey(path)).sorted().toList();
    List<String> removed =
        before.keySet().stream()
            .filter(path -> !after.containsKey(path))
            .filter(path -> !current.uncertainPaths().contains(path))
            .sorted()
            .toList();
    List<String> changed =
        after.keySet().stream()
            .filter(before::containsKey)
            .filter(path -> !after.get(path).equals(before.get(path)))
            .sorted()
            .toList();
    return new IntegrityChanges(
        added,
        changed,
        removed,
        approved.publicDefinitionDigest().equals(current.publicDefinitionDigest()),
        approved.selectedSpecScope().equals(current.selectedSpecScope()),
        changedPolicyFields(approved.verificationPolicy(), current.policy()));
  }

  private record IntegrityChanges(
      List<String> added,
      List<String> changed,
      List<String> removed,
      boolean definitionMatches,
      boolean scopeMatches,
      List<String> changedPolicy) {}

  private static boolean matches(IntegrityChanges changes) {
    return changes.added().isEmpty()
        && changes.removed().isEmpty()
        && changes.changed().isEmpty()
        && changes.definitionMatches()
        && changes.scopeMatches()
        && changes.changedPolicy().isEmpty();
  }

  private static Map<String, String> entries(List<PublicContractEntry> entries) {
    Map<String, String> result = new HashMap<>();
    for (PublicContractEntry entry : entries) {
      result.put(entry.path(), entry.sha256());
    }
    return result;
  }

  private static List<String> changedPolicyFields(
      VerificationPolicy approved, VerificationPolicy current) {
    List<String> result = new ArrayList<>();
    if (!approved.toppleCatVersion().equals(current.toppleCatVersion()))
      result.add("toppleCatVersion");
    if (approved.hiddenTestsEnabled() != current.hiddenTestsEnabled())
      result.add("hiddenTestsEnabled");
    if (approved.expectedConsumptionEnabled() != current.expectedConsumptionEnabled())
      result.add("expectedConsumptionEnabled");
    if (approved.propertyBasedTestingEnabled() != current.propertyBasedTestingEnabled())
      result.add("propertyBasedTestingEnabled");
    if (approved.mutationEnabled() != current.mutationEnabled()) result.add("mutationEnabled");
    result.sort(Comparator.naturalOrder());
    return result;
  }

  private static Path normalizedRoot(Path root) {
    if (root == null || !Files.isDirectory(root) || Files.isSymbolicLink(root)) {
      throw new ToppleCatException(
          "ToppleCat contract approval requires a non-symbolic project root.");
    }
    return root.toAbsolutePath().normalize();
  }

  private static void addGradleLogic(Path root, Set<Path> files, Set<Path> uncertainQueryPaths) {
    Set<Path> uncertainQueryAncestors = new HashSet<>(uncertainQueryPaths);
    for (Path queryPath : uncertainQueryPaths) {
      for (Path parent = queryPath.getParent(); parent != null; parent = parent.getParent()) {
        if (!parent.startsWith(root)) break;
        uncertainQueryAncestors.add(parent);
      }
    }
    try (Stream<Path> paths = Files.walk(root)) {
      for (Path path : paths.toList()) {
        if (excluded(root, path)) {
          continue;
        }
        if (Files.isSymbolicLink(path)) {
          Path normalizedPath = path.toAbsolutePath().normalize();
          if (uncertainQueryAncestors.contains(normalizedPath)) continue;
          throw new ToppleCatException(
              "ToppleCat contract approval rejects symbolic links: " + relative(root, path));
        }
        if (Files.isRegularFile(path) && isGradleLogic(root.relativize(path))) {
          files.add(checkedFile(root, path));
        }
      }
    } catch (IOException exception) {
      throw new ToppleCatException(
          "Cannot inventory project-local Gradle logic: " + exception.getMessage(), exception);
    }
  }

  private static void addTree(Path root, Path candidate, Set<Path> files) {
    if (candidate == null || !Files.exists(candidate)) {
      return;
    }
    Path start = candidate.toAbsolutePath().normalize();
    requireInside(root, start);
    if (Files.isSymbolicLink(start)) {
      throw new ToppleCatException(
          "ToppleCat contract approval rejects symbolic links: " + relative(root, start));
    }
    try (Stream<Path> paths = Files.walk(start)) {
      for (Path path : paths.toList()) {
        if (Files.isSymbolicLink(path)) {
          throw new ToppleCatException(
              "ToppleCat contract approval rejects symbolic links: " + relative(root, path));
        }
        if (Files.isRegularFile(path)) {
          files.add(checkedFile(root, path));
        }
      }
    } catch (IOException exception) {
      throw new ToppleCatException(
          "Cannot inventory public contract files: " + exception.getMessage(), exception);
    }
  }

  private static boolean excluded(Path root, Path path) {
    Path relative = root.relativize(path.toAbsolutePath().normalize());
    if (relative.getNameCount() == 0) {
      return false;
    }
    String first = relative.getName(0).toString();
    return EXCLUDED_TOP_LEVEL.contains(first) || relative.startsWith(Path.of("src", "hiddenTest"));
  }

  private static boolean isGradleLogic(Path relative) {
    String normalized = relative.toString().replace('\\', '/');
    String filename = relative.getFileName().toString();
    return filename.equals("settings.gradle")
        || filename.equals("settings.gradle.kts")
        || filename.equals("build.gradle")
        || filename.equals("build.gradle.kts")
        || filename.equals("gradle.properties")
        || normalized.startsWith("gradle/")
        || normalized.startsWith("buildSrc/");
  }

  private static PublicContractEntry entry(Path root, Path file) {
    try {
      return new PublicContractEntry(
          relative(root, file), Hashing.sha256(Files.readAllBytes(file)));
    } catch (IOException exception) {
      throw new ToppleCatException(
          "Cannot hash public contract file "
              + relative(root, file)
              + ": "
              + exception.getMessage(),
          exception);
    }
  }

  private static Path checkedFile(Path root, Path path) {
    Path normalized = path.toAbsolutePath().normalize();
    requireInside(root, normalized);
    return normalized;
  }

  private static void requireInside(Path root, Path path) {
    if (!path.startsWith(root)) {
      throw new ToppleCatException(
          "ToppleCat contract approval found a file outside the project root.");
    }
  }

  private static String relative(Path root, Path path) {
    return root.relativize(path.toAbsolutePath().normalize()).toString().replace('\\', '/');
  }
}
