package io.github.samzhu.topplecat.gradle;

import static io.github.samzhu.topplecat.junit.internal.GraphQlTestResources.DIRECTORY;
import static io.github.samzhu.topplecat.junit.internal.GraphQlTestResources.EXTENSIONS;
import static io.github.samzhu.topplecat.junit.internal.GraphQlTestResources.MAX_BYTES;

import io.github.samzhu.topplecat.core.Hashing;
import io.github.samzhu.topplecat.core.PublicContractEntry;
import io.github.samzhu.topplecat.core.ToppleCatException;
import io.github.samzhu.topplecat.junit.internal.GraphQlTestResources;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Supplier;
import java.util.jar.JarFile;
import java.util.zip.ZipEntry;

final class QueryFiles {
  private QueryFiles() {}

  static Inspection inspect(
      Path buildRoot, ResourceInputs inputs, ContractSourceClosure.CheckedSources checkedSources) {
    Path projectRoot = normalized(buildRoot);
    Path moduleRoot = normalized(inputs.moduleDirectory());
    if (!moduleRoot.startsWith(projectRoot)) {
      return uncertainNames(checkedSources, "The test resource root is outside the project.");
    }
    Set<String> names = new TreeSet<>();
    checkedSources.stepUses().values().stream()
        .flatMap(stepUses -> stepUses.directNames().stream())
        .map(ContractSourceClosure.DocumentName::value)
        .forEach(names::add);
    if (names.isEmpty()) return new Inspection(Map.of(), unresolvedCalls(checkedSources));

    Path standardRoot = queryRoot(inputs).getParent();
    Path outputRoot = normalized(inputs.outputDirectory());
    if (!outputRoot.startsWith(moduleRoot)) {
      return uncertainNames(checkedSources, "Processed test resources are outside the module.");
    }
    Map<String, List<Resource>> sources = emptyResources(names);
    for (Path configuredRoot : inputs.sourceRoots()) {
      if (normalized(configuredRoot).equals(standardRoot)) {
        collectDirectory(moduleRoot, standardRoot, names, sources);
      }
    }

    Set<String> candidateNames = new TreeSet<>();
    names.stream().filter(name -> !sources.get(name).isEmpty()).forEach(candidateNames::add);
    Map<String, List<Resource>> outputs = emptyResources(candidateNames);
    if (!candidateNames.isEmpty())
      collectDirectory(moduleRoot, outputRoot, candidateNames, outputs);
    Map<String, RuntimeMatch> runtime = emptyRuntimeMatches(candidateNames);
    String runtimeProblem = null;
    if (!candidateNames.isEmpty()) {
      try {
        Collection<Path> runtimeClasspath = inputs.runtimeClasspath().get();
        runtimeProblem =
            runtimeClasspath == null
                ? "The test runtime classpath is unavailable."
                : collectRuntime(
                    List.copyOf(runtimeClasspath), outputRoot, candidateNames, runtime);
      } catch (RuntimeException exception) {
        runtimeProblem = "The test runtime classpath could not be inspected.";
      }
    }

    Map<String, Resolution> resolutions = new LinkedHashMap<>();
    for (String name : names) {
      resolutions.put(
          name,
          resolveName(
              projectRoot,
              sources.get(name),
              outputs.getOrDefault(name, List.of()),
              runtime.getOrDefault(name, RuntimeMatch.ABSENT),
              runtimeProblem));
    }
    return new Inspection(resolutions, unresolvedCalls(checkedSources));
  }

  private static Map<String, List<Resource>> emptyResources(Set<String> names) {
    Map<String, List<Resource>> result = new LinkedHashMap<>();
    names.forEach(name -> result.put(name, new ArrayList<>()));
    return result;
  }

  private static Map<String, RuntimeMatch> emptyRuntimeMatches(Set<String> names) {
    Map<String, RuntimeMatch> result = new LinkedHashMap<>();
    names.forEach(name -> result.put(name, RuntimeMatch.ABSENT));
    return result;
  }

  static Inspection uncertainNames(
      ContractSourceClosure.CheckedSources checkedSources, String reason) {
    Map<String, Resolution> results = new LinkedHashMap<>();
    checkedSources.stepUses().values().stream()
        .flatMap(stepUses -> stepUses.directNames().stream())
        .map(ContractSourceClosure.DocumentName::value)
        .distinct()
        .sorted()
        .forEach(name -> results.put(name, new Uncertain(reason)));
    return new Inspection(results, unresolvedCalls(checkedSources));
  }

  private static int unresolvedCalls(ContractSourceClosure.CheckedSources checkedSources) {
    return checkedSources.stepUses().values().stream()
        .mapToInt(ContractSourceClosure.StepUses::unresolvedCalls)
        .sum();
  }

  private static void collectDirectory(
      Path trustedRoot, Path resourceRoot, Set<String> names, Map<String, List<Resource>> found) {
    Path documents = resourceRoot.resolve(DIRECTORY);
    PathCheck directoryState = checkPath(trustedRoot, documents);
    if (directoryState instanceof PathUncertain) {
      names.forEach(name -> found.get(name).add(Resource.unreadableResource()));
      return;
    }
    if (directoryState instanceof PathMissing) return;
    if (!Files.isDirectory(documents, LinkOption.NOFOLLOW_LINKS)) {
      names.forEach(name -> found.get(name).add(Resource.unreadableResource()));
      return;
    }
    try (DirectoryStream<Path> files = Files.newDirectoryStream(documents)) {
      Map<String, Path> entries = new LinkedHashMap<>();
      for (Path file : files) entries.putIfAbsent(file.getFileName().toString(), file);
      for (String name : names) {
        for (String extension : EXTENSIONS) {
          Path expected = documents.resolve(name + extension);
          Path actual = entries.get(expected.getFileName().toString());
          if (actual == null) {
            PathCheck expectedState = checkPath(trustedRoot, expected);
            if (expectedState instanceof PathUncertain) {
              found.get(name).add(Resource.unreadableResource());
            } else if (expectedState instanceof PathPresent) {
              for (Map.Entry<String, Path> entry : entries.entrySet()) {
                if (entry.getKey().equalsIgnoreCase(expected.getFileName().toString())) {
                  actual = entry.getValue();
                  break;
                }
              }
              if (actual == null) {
                found.get(name).add(Resource.unreadableResource());
              }
            }
          }
          if (actual == null) continue;
          PathCheck state = checkPath(trustedRoot, actual);
          if (!(state instanceof PathPresent)) {
            found.get(name).add(Resource.unreadableResource());
            continue;
          }
          if (!isRegularFile(actual)) {
            found.get(name).add(Resource.unreadableResource());
            continue;
          }
          byte[] bytes = read(actual);
          found
              .get(name)
              .add(bytes == null ? Resource.unreadableResource() : new Resource(actual, bytes));
        }
      }
    } catch (IOException | RuntimeException exception) {
      names.forEach(name -> found.get(name).add(Resource.unreadableResource()));
    }
  }

  private static String collectRuntime(
      Collection<Path> classpath,
      Path outputRoot,
      Set<String> names,
      Map<String, RuntimeMatch> found) {
    Set<Path> visited = new TreeSet<>();
    for (Path entry : classpath) {
      Path path = normalized(entry);
      if (!visited.add(path)) continue;
      PathCheck state = checkPath(path, path);
      if (state instanceof PathMissing) continue;
      if (!(state instanceof PathPresent)) {
        return "A test runtime resource path is not trustworthy.";
      }
      if (Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)) {
        collectRuntimeDirectory(path, path, outputRoot, names, found);
      } else {
        if (!isRegularFile(path)) return "A test runtime archive is not a regular file.";
        String problem = collectRuntimeArchive(path, outputRoot, names, found);
        if (problem != null) return problem;
      }
    }
    return null;
  }

  private static void collectRuntimeDirectory(
      Path trustedRoot,
      Path entryRoot,
      Path outputRoot,
      Set<String> names,
      Map<String, RuntimeMatch> found) {
    Path documents = entryRoot.resolve(DIRECTORY);
    PathCheck state = checkPath(trustedRoot, documents);
    if (state instanceof PathUncertain) {
      names.forEach(name -> found.put(name, RuntimeMatch.UNCERTAIN));
      return;
    }
    if (state instanceof PathMissing) return;
    if (!Files.isDirectory(documents, LinkOption.NOFOLLOW_LINKS)) {
      names.forEach(name -> found.put(name, RuntimeMatch.UNCERTAIN));
      return;
    }
    for (String name : names) {
      List<Path> candidates = matchingFiles(trustedRoot, documents, name);
      if (candidates == null) {
        found.put(name, RuntimeMatch.UNCERTAIN);
      } else if (!candidates.isEmpty()) {
        recordRuntimeMatch(
            name,
            candidates.size() == 1 && normalized(entryRoot).equals(outputRoot)
                ? RuntimeMatch.OUTPUT
                : RuntimeMatch.OTHER,
            found);
      }
    }
  }

  private static List<Path> matchingFiles(Path trustedRoot, Path documents, String name) {
    List<Path> found = new ArrayList<>();
    for (String extension : EXTENSIONS) {
      Path file = documents.resolve(name + extension);
      PathCheck state = checkPath(trustedRoot, file);
      if (state instanceof PathUncertain) return null;
      if (state instanceof PathMissing) continue;
      if (!isRegularFile(file)) return null;
      found.add(file);
    }
    return found;
  }

  private static String collectRuntimeArchive(
      Path archive, Path outputRoot, Set<String> names, Map<String, RuntimeMatch> found) {
    try (JarFile jar = new JarFile(archive.toFile(), false, JarFile.OPEN_READ, Runtime.version())) {
      for (String name : names) {
        int count = 0;
        for (String extension : EXTENSIONS) {
          ZipEntry entry = jar.getJarEntry(DIRECTORY + "/" + name + extension);
          if (entry != null && !entry.isDirectory()) count++;
        }
        if (count > 0) {
          recordRuntimeMatch(
              name,
              count == 1 && normalized(archive).equals(outputRoot)
                  ? RuntimeMatch.OUTPUT
                  : RuntimeMatch.OTHER,
              found);
        }
      }
      return null;
    } catch (IOException | RuntimeException exception) {
      return "A test runtime archive could not be inspected.";
    }
  }

  private static void recordRuntimeMatch(
      String name, RuntimeMatch current, Map<String, RuntimeMatch> found) {
    RuntimeMatch previous = found.get(name);
    found.put(name, previous == RuntimeMatch.ABSENT ? current : RuntimeMatch.DUPLICATE);
  }

  private static Resolution resolveName(
      Path projectRoot,
      List<Resource> sourceCandidates,
      List<Resource> outputCandidates,
      RuntimeMatch runtime,
      String runtimeProblem) {
    if (sourceCandidates.isEmpty()) return new OutsideScope();
    if (containsUnreadable(sourceCandidates)
        || containsUnreadable(outputCandidates)
        || runtime == RuntimeMatch.UNCERTAIN
        || runtime == RuntimeMatch.DUPLICATE
        || runtimeProblem != null) {
      return new Uncertain(
          runtimeProblem == null
              ? "A checked test query resource could not be read."
              : runtimeProblem);
    }
    if (sourceCandidates.size() != 1 || outputCandidates.size() != 1) {
      return new Uncertain("The checked query is missing or shadowed in test resources.");
    }
    if (runtime == RuntimeMatch.OTHER) {
      return new Uncertain("The effective test runtime resource is not the configured output.");
    }
    if (runtime != RuntimeMatch.OUTPUT) {
      return new Uncertain(
          "The configured test output is not present on the effective runtime classpath.");
    }
    Resource source = sourceCandidates.getFirst();
    Resource output = outputCandidates.getFirst();
    if (!java.util.Arrays.equals(source.bytes(), output.bytes())) {
      String sourcePath = relative(projectRoot, source.path());
      return new Mismatch(sourcePath, QueryFile.of(sourcePath, source.bytes()));
    }
    return new Proven(QueryFile.of(relative(projectRoot, source.path()), source.bytes()));
  }

  private static boolean containsUnreadable(List<Resource> resources) {
    return resources.stream().anyMatch(Resource::unreadable);
  }

  private static PathCheck checkPath(Path trustedRoot, Path path) {
    Path root = normalized(trustedRoot);
    Path candidate = normalized(path);
    if (!candidate.startsWith(root)) {
      return new PathUncertain("A query resource path is outside its trusted root.");
    }
    Path current = root;
    PathCheck rootState = inspectSegment(current);
    if (!(rootState instanceof PathPresent)) return rootState;
    Path relative = root.relativize(candidate);
    if (!relative.toString().isEmpty() && !Files.isDirectory(current, LinkOption.NOFOLLOW_LINKS)) {
      return new PathUncertain("A query resource parent is not a directory.");
    }
    int index = 0;
    for (Path segment : relative) {
      current = current.resolve(segment);
      PathCheck state = inspectSegment(current);
      if (!(state instanceof PathPresent)) return state;
      if (++index < relative.getNameCount()
          && !Files.isDirectory(current, LinkOption.NOFOLLOW_LINKS)) {
        return new PathUncertain("A query resource parent is not a directory.");
      }
    }
    return PathPresent.INSTANCE;
  }

  private static PathCheck inspectSegment(Path path) {
    try {
      BasicFileAttributes attributes =
          Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
      if (attributes.isSymbolicLink()) {
        return new PathUncertain("A query resource path contains a symbolic link.");
      }
      return PathPresent.INSTANCE;
    } catch (NoSuchFileException exception) {
      return PathMissing.INSTANCE;
    } catch (IOException | RuntimeException exception) {
      return new PathUncertain("A query resource path could not be inspected.");
    }
  }

  private static boolean isRegularFile(Path file) {
    try {
      return Files.readAttributes(file, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS)
          .isRegularFile();
    } catch (IOException | RuntimeException exception) {
      return false;
    }
  }

  private static byte[] read(Path file) {
    if (!isRegularFile(file)) return null;
    try {
      long size = Files.size(file);
      if (size > MAX_BYTES) return null;
      try (InputStream source = Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS)) {
        byte[] bytes = source.readNBytes(MAX_BYTES + 1);
        return bytes.length == size && bytes.length <= MAX_BYTES ? bytes : null;
      }
    } catch (IOException | RuntimeException exception) {
      return null;
    }
  }

  private static Path normalized(Path path) {
    return path.toAbsolutePath().normalize();
  }

  private static String relative(Path root, Path path) {
    Path normalizedRoot = normalized(root);
    Path normalizedPath = normalized(path);
    return normalizedRoot.relativize(normalizedPath).toString().replace('\\', '/');
  }

  static Path queryRoot(ResourceInputs inputs) {
    return queryRoot(inputs.moduleDirectory());
  }

  static Path queryRoot(Path moduleDirectory) {
    return normalized(moduleDirectory).resolve("src/test/resources").resolve(DIRECTORY);
  }

  sealed interface Resolution permits OutsideScope, Proven, Mismatch, Uncertain {}

  record ResourceInputs(
      Path moduleDirectory,
      Collection<Path> sourceRoots,
      Path outputDirectory,
      Supplier<? extends Collection<Path>> runtimeClasspath) {
    ResourceInputs {
      sourceRoots = sourceRoots.stream().map(QueryFiles::normalized).distinct().toList();
    }
  }

  record OutsideScope() implements Resolution {}

  record Proven(QueryFile file) implements Resolution {}

  record Mismatch(String relativePath, QueryFile file) implements Resolution {}

  record Uncertain(String safeReason) implements Resolution {}

  record Inspection(Map<String, Resolution> byName, int unresolvedCalls) {
    Inspection {
      byName = Collections.unmodifiableMap(new LinkedHashMap<>(byName));
      if (unresolvedCalls < 0) {
        throw new IllegalArgumentException("Unresolved calls cannot be negative.");
      }
    }

    // Spring may use a custom DocumentSource. An explicit test selector promises a local file.
    String selectionProblem(ContractSourceClosure.CheckedSources sources) {
      Set<String> required = new TreeSet<>();
      for (var uses : sources.stepUses().values()) {
        if (uses.unresolvedSelection()) {
          return "Use a constant name without a path or extension in ToppleGraphQl.document.";
        }
        for (var name : uses.directNames()) {
          if (name.required()) required.add(name.value());
        }
      }
      for (String name : required) {
        Resolution resolution = byName.get(name);
        if (resolution == null || resolution instanceof OutsideScope) {
          return "ToppleGraphQl.document requires a file in src/test/resources/" + DIRECTORY + "/.";
        }
        if (resolution instanceof Proven proven) {
          try {
            GraphQlTestResources.decode(proven.file().bytes());
          } catch (ToppleCatException invalid) {
            return invalid.getMessage();
          }
        }
      }
      return null;
    }
  }

  static final class QueryFile {
    private final PublicContractEntry entry;
    private final byte[] bytes;

    private QueryFile(String relativePath, byte[] bytes) {
      this.bytes = bytes.clone();
      this.entry = new PublicContractEntry(relativePath, Hashing.sha256(this.bytes));
    }

    static QueryFile of(String relativePath, byte[] bytes) {
      return new QueryFile(relativePath, bytes);
    }

    PublicContractEntry entry() {
      return entry;
    }

    byte[] bytes() {
      return bytes.clone();
    }
  }

  private record Resource(Path path, byte[] bytes, boolean unreadable) {
    private Resource(Path path, byte[] bytes) {
      this(path, bytes, false);
    }

    private static Resource unreadableResource() {
      return new Resource(null, new byte[0], true);
    }
  }

  private enum RuntimeMatch {
    ABSENT,
    OUTPUT,
    OTHER,
    DUPLICATE,
    UNCERTAIN
  }

  private sealed interface PathCheck permits PathMissing, PathPresent, PathUncertain {}

  private enum PathMissing implements PathCheck {
    INSTANCE
  }

  private enum PathPresent implements PathCheck {
    INSTANCE
  }

  private record PathUncertain(String reason) implements PathCheck {}
}
