package io.github.samzhu.topplecat.gradle;

import io.github.samzhu.topplecat.core.EvidenceSafety;
import io.github.samzhu.topplecat.core.OperationInputBinding;
import io.github.samzhu.topplecat.core.OperationInputLocation;
import io.github.samzhu.topplecat.gradle.graphql.GraphQlDocumentReader;
import io.github.samzhu.topplecat.gradle.graphql.GraphQlDocumentReader.InputDescription;
import io.github.samzhu.topplecat.gradle.graphql.GraphQlDocumentReader.ParsedOperation;
import io.github.samzhu.topplecat.gradle.graphql.GraphQlDocumentReader.ResponseDescription;
import io.github.samzhu.topplecat.gradle.graphql.GraphQlDocumentReader.SummaryDescription;
import io.github.samzhu.topplecat.report.OperationNote;
import io.github.samzhu.topplecat.report.OperationNote.Expected;
import io.github.samzhu.topplecat.report.OperationNote.Input;
import io.github.samzhu.topplecat.report.OperationNote.Observed;
import io.github.samzhu.topplecat.report.OperationNote.Origin;
import io.github.samzhu.topplecat.report.OperationNote.Site;
import io.github.samzhu.topplecat.report.OperationNote.Slot;
import io.github.samzhu.topplecat.report.OperationNote.Summary;
import java.io.IOException;
import java.lang.reflect.Constructor;
import java.net.JarURLConnection;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

final class GraphQlDescriptions {
  private static final int MAX_OPERATIONS = 5_000;
  private static final int MAX_SLOTS = 100_000;
  private static final int MAX_SCHEMAS = 128;
  private static final int MAX_PARSER_PATHS = 32;
  private static final int MAX_SCHEMA_BYTES = 1024 * 1024;
  private static final long MAX_SCHEMA_TOTAL_BYTES = 4L * 1024 * 1024;
  private static final long MAX_PARSER_TOTAL_BYTES = 128L * 1024 * 1024;
  private static final int MAX_QUERY_BYTES = 512 * 1024;
  private static final String READER_RESOURCE =
      "io/github/samzhu/topplecat/gradle/graphql/GraphQlReader.class";
  private static final String READER_CLASS =
      "io.github.samzhu.topplecat.gradle.graphql.GraphQlReader";
  private static final String BRIDGE_CLASS = GraphQlDocumentReader.class.getName();
  private static final String READER_PACKAGE = "io.github.samzhu.topplecat.gradle.graphql.";
  private static final String SERVICE_PROVIDER = "META-INF/services/";

  private GraphQlDescriptions() {}

  static List<OperationNote> match(
      List<SelectedOperation> selected,
      Map<String, ContractSourceClosure.StepUses> stepUses,
      Map<String, QueryFiles.Resolution> byName,
      List<Path> schemas,
      List<Path> parserClasspath) {
    Objects.requireNonNull(selected, "selected");
    Objects.requireNonNull(stepUses, "stepUses");
    Objects.requireNonNull(byName, "byName");
    Objects.requireNonNull(schemas, "schemas");
    Objects.requireNonNull(parserClasspath, "parserClasspath");
    if (selected.size() > MAX_OPERATIONS
        || selected.stream().mapToLong(operation -> operation.slots().size()).sum() > MAX_SLOTS
        || schemas.isEmpty()
        || schemas.size() > MAX_SCHEMAS
        || parserClasspath.isEmpty()
        || parserClasspath.size() > MAX_PARSER_PATHS) return List.of();
    try {
      URL readerLocation = readerLocation();
      List<URL> parserUrls = parserUrls(parserClasspath);
      List<String> schemaTexts = readSchemas(schemas);
      if (readerLocation == null || parserUrls == null || schemaTexts == null) return List.of();
      List<URL> urls = new ArrayList<>();
      urls.add(readerLocation);
      urls.addAll(parserUrls);
      try (ParserLoader loader =
          new ParserLoader(urls.toArray(URL[]::new), GraphQlDescriptions.class.getClassLoader())) {
        Thread thread = Thread.currentThread();
        ClassLoader previous = thread.getContextClassLoader();
        thread.setContextClassLoader(loader);
        try {
          Class<? extends GraphQlDocumentReader> readerType =
              loader.loadClass(READER_CLASS).asSubclass(GraphQlDocumentReader.class);
          Constructor<? extends GraphQlDocumentReader> constructor =
              readerType.getConstructor(List.class);
          GraphQlDocumentReader reader = constructor.newInstance(schemaTexts);
          Map<StepKey, List<SelectedOperation>> byStep = groupByStep(selected);
          if (services(selected).size() != 1) return List.of();
          List<OperationNote> notes = new ArrayList<>();
          Map<String, Optional<ParsedOperation>> parsedByDocument = new HashMap<>();
          for (SelectedOperation operation : selected) {
            List<SelectedOperation> candidates =
                graphQlOperations(
                    byStep.get(
                        new StepKey(
                            operation.site().acId(),
                            operation.site().stepIndex(),
                            operation.site().stepId())));
            if (candidates.size() != 1 || candidates.getFirst() != operation) continue;
            ContractSourceClosure.StepUses uses = stepUses.get(operation.site().stepId());
            if (uses == null || uses.unresolvedCalls() != 0 || uses.directNames().size() != 1)
              continue;
            String name = uses.directNames().getFirst().value();
            QueryFiles.Resolution resolution = byName.get(name);
            if (!(resolution instanceof QueryFiles.Proven proven)) continue;
            byte[] bytes = proven.file().bytes();
            if (bytes.length == 0 || bytes.length > MAX_QUERY_BYTES) continue;
            String query = decode(bytes);
            if (query == null) continue;
            Optional<ParsedOperation> parsed =
                parsedByDocument.computeIfAbsent(
                    name,
                    ignored -> {
                      try {
                        return reader.read(query);
                      } catch (RuntimeException | LinkageError failure) {
                        return Optional.empty();
                      }
                    });
            parsed.ifPresent(document -> notes.addAll(notes(operation, document)));
          }
          return OperationNote.unambiguous(notes);
        } finally {
          thread.setContextClassLoader(previous);
        }
      }
    } catch (IOException | ReflectiveOperationException | RuntimeException | LinkageError ignored) {
      return List.of();
    }
  }

  private static URL readerLocation() throws IOException {
    ClassLoader owner = GraphQlDescriptions.class.getClassLoader();
    Enumeration<URL> resources = owner.getResources(READER_RESOURCE);
    if (!resources.hasMoreElements()) return null;
    URL resource = resources.nextElement();
    if (resources.hasMoreElements()) return null;
    try {
      if (resource.getProtocol().equals("jar")) {
        return ((JarURLConnection) resource.openConnection()).getJarFileURL();
      }
      if (!resource.getProtocol().equals("file")) return null;
      Path classFile = Path.of(resource.toURI());
      Path root = classFile;
      for (String ignored : READER_RESOURCE.split("/")) root = root.getParent();
      return root == null ? null : root.toUri().toURL();
    } catch (Exception ignored) {
      return null;
    }
  }

  private static List<URL> parserUrls(List<Path> paths) throws IOException {
    List<URL> urls = new ArrayList<>();
    Set<Path> unique = new HashSet<>();
    long total = 0;
    for (Path path : paths) {
      if (path == null
          || Files.isSymbolicLink(path)
          || !Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) return null;
      Path normalized = path.toAbsolutePath().normalize();
      if (!unique.add(normalized)
          || normalized.getFileName() == null
          || !normalized.getFileName().toString().endsWith(".jar")) return null;
      String name = normalized.getFileName().toString().toLowerCase(Locale.ROOT);
      if (!name.matches(
          "(?:graphql-java|java-dataloader|reactive-streams|jspecify|slf4j-api)-[a-z0-9.+_-]+\\.jar")) {
        return null;
      }
      long size = Files.size(normalized);
      total += size;
      if (size <= 0 || total > MAX_PARSER_TOTAL_BYTES) return null;
      urls.add(normalized.toUri().toURL());
    }
    return urls;
  }

  private static List<String> readSchemas(List<Path> files) throws IOException {
    List<String> content = new ArrayList<>();
    long total = 0;
    for (Path file : files) {
      if (file == null
          || Files.isSymbolicLink(file)
          || !Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) return null;
      long size = Files.size(file);
      total += size;
      if (size == 0 || size > MAX_SCHEMA_BYTES || total > MAX_SCHEMA_TOTAL_BYTES) return null;
      byte[] bytes;
      try (var input = Files.newInputStream(file)) {
        bytes = input.readNBytes(MAX_SCHEMA_BYTES + 1);
      }
      if (bytes.length != size || bytes.length > MAX_SCHEMA_BYTES) return null;
      String text = decode(bytes);
      if (text == null) return null;
      content.add(text);
    }
    return content;
  }

  private static String decode(byte[] bytes) {
    try {
      return StandardCharsets.UTF_8
          .newDecoder()
          .onMalformedInput(CodingErrorAction.REPORT)
          .onUnmappableCharacter(CodingErrorAction.REPORT)
          .decode(ByteBuffer.wrap(bytes))
          .toString();
    } catch (CharacterCodingException ignored) {
      return null;
    }
  }

  private static Set<String> services(List<SelectedOperation> selected) {
    Set<String> result = new HashSet<>();
    for (SelectedOperation operation : selected) {
      if (isGraphQl(operation)) result.add(operation.operation().target());
    }
    return result;
  }

  private static Map<StepKey, List<SelectedOperation>> groupByStep(
      List<SelectedOperation> selected) {
    Map<StepKey, List<SelectedOperation>> result = new LinkedHashMap<>();
    for (SelectedOperation operation : selected) {
      StepKey key =
          new StepKey(
              operation.site().acId(), operation.site().stepIndex(), operation.site().stepId());
      result.computeIfAbsent(key, ignored -> new ArrayList<>()).add(operation);
    }
    return result;
  }

  private static List<SelectedOperation> graphQlOperations(List<SelectedOperation> operations) {
    if (operations == null) return List.of();
    return operations.stream().filter(GraphQlDescriptions::isGraphQl).toList();
  }

  private static boolean isGraphQl(SelectedOperation operation) {
    return operation.operation().method().equalsIgnoreCase("POST")
        && operation.operation().uri().equals("/graphql")
        && operation.operation().uriFrom().isEmpty()
        && operation.operation().contentType().equalsIgnoreCase("application/json")
        && !operation.operation().target().isBlank();
  }

  private static List<OperationNote> notes(SelectedOperation selected, ParsedOperation result) {
    List<OperationNote> notes = new ArrayList<>();
    Site site = selected.site();
    SummaryDescription summary = result.summary();
    if (selected.slots().contains(new Summary())
        && !summary.text().isBlank()
        && !sensitive(summary.sourceName(), summary.responseKey())) {
      add(notes, site, new Summary(), summary.text());
    }
    for (Slot slot : selected.slots()) {
      if (slot instanceof Input input) {
        OperationInputBinding binding = input.binding();
        String variable = inputVariable(binding);
        InputDescription description = variable == null ? null : result.variables().get(variable);
        if (description != null
            && !description.text().isBlank()
            && !sensitive(
                variable,
                description.sourceName(),
                description.responseKey(),
                description.argument())) {
          add(notes, site, slot, description.text());
        }
      } else if (slot instanceof Expected expected) {
        addResponseNote(
            notes, site, slot, responsePath(expected.pointer()), result.responseFields());
      } else if (slot instanceof Observed observed) {
        addResponseNote(
            notes, site, slot, responsePath(observed.pointer()), result.responseFields());
      }
    }
    return notes;
  }

  private static String inputVariable(OperationInputBinding binding) {
    if (binding.in() != OperationInputLocation.BODY
        || !binding.name().startsWith("variables.")
        || binding.name().length() <= "variables.".length()) return null;
    return binding.name().substring("variables.".length());
  }

  private static void addResponseNote(
      List<OperationNote> notes,
      Site site,
      Slot slot,
      List<String> path,
      Map<String, ResponseDescription> fields) {
    if (path.isEmpty()) return;
    ResponseDescription description = fields.get(String.join("/", path));
    if (description == null
        || description.text().isBlank()
        || sensitivePath(description.sourcePath())
        || sensitivePath(description.responsePath())) return;
    add(notes, site, slot, description.text());
  }

  private static boolean sensitivePath(List<String> path) {
    for (String field : path) {
      if (EvidenceSafety.isSensitiveKey(field, "/" + field)) return true;
    }
    return false;
  }

  private static boolean sensitive(String... names) {
    for (String name : names) {
      if (EvidenceSafety.isSensitiveKey(name, "/" + name)) return true;
    }
    return false;
  }

  private static List<String> responsePath(String pointer) {
    if (pointer == null || !pointer.startsWith("/data/")) return List.of();
    String[] fields = pointer.substring("/data/".length()).split("/", -1);
    for (String field : fields) {
      if (!graphQlName(field)) return List.of();
    }
    return List.of(fields);
  }

  private static boolean graphQlName(String value) {
    if (value.isEmpty()
        || !(value.charAt(0) == '_'
            || value.charAt(0) >= 'A' && value.charAt(0) <= 'Z'
            || value.charAt(0) >= 'a' && value.charAt(0) <= 'z')) return false;
    for (int index = 1; index < value.length(); index++) {
      char character = value.charAt(index);
      if (!(character == '_'
          || character >= 'A' && character <= 'Z'
          || character >= 'a' && character <= 'z'
          || character >= '0' && character <= '9')) return false;
    }
    return true;
  }

  private static void add(List<OperationNote> notes, Site site, Slot slot, String text) {
    OperationNote.create(site, slot, Origin.GRAPHQL, text).ifPresent(notes::add);
  }

  private record StepKey(String acId, int stepIndex, String stepId) {}

  private static final class ParserLoader extends URLClassLoader {
    private final ClassLoader boundaryLoader;

    private ParserLoader(URL[] urls, ClassLoader boundaryLoader) {
      super(urls, ClassLoader.getPlatformClassLoader());
      this.boundaryLoader = boundaryLoader;
    }

    @Override
    protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
      if (!allowedClass(name)) throw new ClassNotFoundException(name);
      if (sharedBoundary(name)) return boundaryLoader.loadClass(name);
      if (name.startsWith("java.") || name.startsWith("javax.") || name.startsWith("jdk."))
        return super.loadClass(name, resolve);
      synchronized (getClassLoadingLock(name)) {
        Class<?> loaded = findLoadedClass(name);
        if (loaded == null) loaded = findClass(name);
        if (resolve) resolveClass(loaded);
        return loaded;
      }
    }

    @Override
    public URL getResource(String name) {
      return name.startsWith(SERVICE_PROVIDER) ? null : super.getResource(name);
    }

    @Override
    public Enumeration<URL> getResources(String name) throws IOException {
      return name.startsWith(SERVICE_PROVIDER)
          ? java.util.Collections.emptyEnumeration()
          : super.getResources(name);
    }

    private static boolean allowedClass(String name) {
      if (name.startsWith("java.") || name.startsWith("javax.") || name.startsWith("jdk."))
        return true;
      if (sharedBoundary(name) || name.startsWith(READER_PACKAGE)) return true;
      if (name.startsWith("graphql.")
          || name.startsWith("org.dataloader.")
          || name.startsWith("org.reactivestreams.")
          || name.startsWith("org.jspecify.")) return true;
      return name.startsWith("org.slf4j.")
          && !name.startsWith("org.slf4j.spi.SLF4JServiceProvider")
          && !name.startsWith("org.slf4j.impl.");
    }

    private static boolean sharedBoundary(String name) {
      return name.equals(BRIDGE_CLASS) || name.startsWith(BRIDGE_CLASS + "$");
    }
  }
}
