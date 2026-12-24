package io.github.samzhu.topplecat.gradle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.samzhu.topplecat.core.OperationInputBinding;
import io.github.samzhu.topplecat.core.OperationInputLocation;
import io.github.samzhu.topplecat.core.OperationTemplate;
import io.github.samzhu.topplecat.gradle.graphql.GraphQlDocumentReader;
import io.github.samzhu.topplecat.report.OperationNote;
import io.github.samzhu.topplecat.report.OperationNote.Expected;
import io.github.samzhu.topplecat.report.OperationNote.Input;
import io.github.samzhu.topplecat.report.OperationNote.Observed;
import io.github.samzhu.topplecat.report.OperationNote.Summary;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class GraphQlDescriptionsTest {
  private static final String SCHEMA =
      """
      type Query {
        "查詢目前的工作區"
        workspace: Workspace
        user: User
        "Members query"
        members: [Member!]!
        "Root team"
        root: Root
      }
      type Mutation {
        "建立工作區"
        createWorkspace(
          "工作區名稱"
          name: String!
          "密碼"
          password: String
        ): Workspace
      }
      type Workspace {
        "工作區識別碼"
        id: ID!
        "目前使用者的角色"
        role: String!
        name: String!
      }
      type User {
        "密碼"
        password: String
      }
      type Member {
        "成員角色"
        role: String!
      }
      type Root {
        "Root identifier"
        id: ID!
        items: [Member!]!
      }
      """;

  private final List<Path> temporaryDirectories = new ArrayList<>();

  @AfterEach
  void removeFixtures() throws IOException {
    for (Path directory : temporaryDirectories) {
      try (var paths = Files.walk(directory)) {
        for (Path path : paths.sorted(Comparator.reverseOrder()).toList())
          Files.deleteIfExists(path);
      }
    }
  }

  @Test
  void mapsNamedOperationVariablesAliasesAndOnlyDeclaredSlotsWithTwoParserReleases()
      throws Exception {
    Fixture fixture =
        fixture(
            Map.of(
                "Create",
                    """
                    mutation ProvisionWorkspace($title: String!) {
                      created: createWorkspace(name: $title) {
                        identifier: id
                        role
                      }
                    }
                    """,
                "Current",
                    """
                    query Current {
                      current: workspace { role }
                    }
                    """));

    ClassLoader contextBefore = Thread.currentThread().getContextClassLoader();
    for (List<Path> classpath :
        List.of(
            parserClasspath("topplecat.graphqlReader261Classpath"),
            parserClasspath("topplecat.graphqlReaderAlternateClasspath"))) {
      List<OperationNote> notes = describe(fixture, classpath);
      assertTrue(has(notes, "create", Input.class, "工作區名稱"), notes.toString());
      assertTrue(has(notes, "create", Expected.class, "工作區識別碼"), notes.toString());
      assertTrue(has(notes, "create", Observed.class, "目前使用者的角色"), notes.toString());
      assertTrue(has(notes, "create", Summary.class, "建立工作區"), notes.toString());
      assertTrue(has(notes, "current", Summary.class, "查詢目前的工作區"), notes.toString());
      assertFalse(
          notes.stream()
              .anyMatch(note ->
                  note.slot() instanceof Expected expected
                      && expected.pointer().contains("created/null")));
      assertSame(contextBefore, Thread.currentThread().getContextClassLoader());
    }
  }

  @Test
  void mapsOnlyExactDataPathsMadeOfGraphQlResponseNames() throws Exception {
    Fixture fixture =
        fixture(
            Map.of(
                "Create",
                "mutation ProvisionWorkspace { created: createWorkspace(name: \"a\") { identifier:"
                    + " id role } }"));

    assertTrue(hasExpectedPath(fixture, "/data/created/identifier", "工作區識別碼"));
    assertTrue(hasExpectedPath(fixture, "/data/created/role", "目前使用者的角色"));
    assertFalse(hasExpectedPath(fixture, "/created/identifier", "工作區識別碼"));
    assertFalse(hasExpectedPath(fixture, "/data/created~1identifier", "工作區識別碼"));
    assertFalse(hasExpectedPath(fixture, "/data/created.identifier", "工作區識別碼"));
    assertFalse(hasExpectedPath(fixture, "/data/createWorkspace/id", "工作區識別碼"));

    Fixture renamedRoot =
        fixture(
            Map.of(
                "Create",
                "mutation ProvisionWorkspace { identifier: createWorkspace(name: \"a\") { id } }"));
    assertFalse(hasExpectedPath(renamedRoot, "/data/createWorkspace/id", "工作區識別碼"));
    assertTrue(hasExpectedPath(renamedRoot, "/data/identifier/id", "工作區識別碼"));
  }

  @Test
  void listIndexDoesNotMatchASelectedGraphQlResponseName() throws Exception {
    Fixture fixture = fixture(Map.of("Members", "query Members { members { role } }"));
    SelectedOperation selected =
        operation(
            "members",
            "Workspace service",
            "Members",
            List.of(new Summary(), new Expected("members", "/data/members/0/role")));

    List<OperationNote> notes =
        GraphQlDescriptions.match(
            List.of(selected),
            fixture.stepUses(),
            fixture.inspection().byName(),
            fixture.schemas(),
            parserClasspath("topplecat.graphqlReader261Classpath"));

    assertTrue(has(notes, "members", Summary.class, "Members query"), notes.toString());
    assertFalse(notes.stream().anyMatch(note -> note.slot() instanceof Expected), notes.toString());
  }

  @Test
  void nestedSelectionSuppressesDescriptionsThatAppearForSimpleRootFields() throws Exception {
    SelectedOperation selected =
        operation(
            "deep",
            "Workspace service",
            "Deep",
            List.of(new Summary(), new Expected("deep", "/data/root/id")));
    Fixture simple = fixture(Map.of("Deep", "query Deep { root { id } }"));
    List<OperationNote> simpleNotes =
        GraphQlDescriptions.match(
            List.of(selected),
            simple.stepUses(),
            simple.inspection().byName(),
            simple.schemas(),
            parserClasspath("topplecat.graphqlReader261Classpath"));
    assertTrue(has(simpleNotes, "deep", Summary.class, "Root team"), simpleNotes.toString());
    assertTrue(
        simpleNotes.stream()
            .anyMatch(
                note -> note.slot() instanceof Expected && note.text().equals("Root identifier")),
        simpleNotes.toString());

    Fixture nested = fixture(Map.of("Deep", "query Deep { root { id items { role } } }"));
    assertEquals(
        List.of(),
        GraphQlDescriptions.match(
            List.of(selected),
            nested.stepUses(),
            nested.inspection().byName(),
            nested.schemas(),
            parserClasspath("topplecat.graphqlReader261Classpath")));
  }

  @Test
  void absentParserLeavesProvenQueriesAvailableWithoutAddingNotes() throws Exception {
    Fixture fixture =
        fixture(
            Map.of("Create", "mutation Create { created: createWorkspace(name: \"a\") { id } }"));

    assertTrue(fixture.inspection().byName().get("Create") instanceof QueryFiles.Proven);
    assertEquals(List.of(), describe(fixture, List.of()));
  }

  @Test
  void parserLoaderCannotReachProjectOrSpringClassesAndHidesServiceProviders() throws Exception {
    Path providerRoot = Files.createTempDirectory("service-provider");
    temporaryDirectories.add(providerRoot);
    Path providerJar = providerRoot.resolve("service-provider.jar");
    try (var output = new JarOutputStream(Files.newOutputStream(providerJar))) {
      output.putNextEntry(new JarEntry("META-INF/services/org.slf4j.spi.SLF4JServiceProvider"));
      output.write(
          "org.springframework.graphql.client.GraphQlClient"
              .getBytes(java.nio.charset.StandardCharsets.UTF_8));
      output.closeEntry();
    }
    var urls =
        java.util.stream.Stream.concat(
                parserClasspath("topplecat.graphqlReaderAlternateClasspath").stream(),
                java.util.stream.Stream.of(providerJar))
            .map(path -> {
              try {
                return path.toUri().toURL();
              } catch (Exception failure) {
                throw new IllegalArgumentException(failure);
              }
            })
            .toArray(java.net.URL[]::new);
    Class<?> loaderType =
        Class.forName("io.github.samzhu.topplecat.gradle.GraphQlDescriptions$ParserLoader");
    var loaderConstructor =
        loaderType.getDeclaredConstructor(java.net.URL[].class, ClassLoader.class);
    loaderConstructor.setAccessible(true);
    try (var loader =
        (java.net.URLClassLoader)
            loaderConstructor.newInstance(urls, GraphQlDescriptions.class.getClassLoader())) {
      assertSame(ClassLoader.getPlatformClassLoader(), loader.getParent());
      assertTrue(loader.loadClass("java.lang.Object") == Object.class);
      assertSame(
          GraphQlDocumentReader.class, loader.loadClass(GraphQlDocumentReader.class.getName()));
      assertThrows(
          ClassNotFoundException.class,
          () -> loader.loadClass("io.github.samzhu.topplecat.gradle.GraphQlDescriptions"));
      assertThrows(
          ClassNotFoundException.class,
          () -> loader.loadClass("io.github.samzhu.topplecat.gradle.ToppleCatPlugin"));
      assertThrows(
          ClassNotFoundException.class,
          () -> loader.loadClass("org.springframework.graphql.client.GraphQlClient"));
      assertThrows(
          ClassNotFoundException.class,
          () -> loader.loadClass("org.slf4j.spi.SLF4JServiceProvider"));
      assertFalse(
          loader
              .getResources("META-INF/services/org.slf4j.spi.SLF4JServiceProvider")
              .hasMoreElements());
    }
  }

  @Test
  void malformedQueryDoesNotSuppressAnotherValidQuery() throws Exception {
    Fixture fixture =
        fixture(
            Map.of(
                "Bad", "query Bad { broken( }",
                "Good", "query Good { current: workspace { role } }"));

    List<OperationNote> notes =
        describe(fixture, parserClasspath("topplecat.graphqlReader261Classpath"));

    assertTrue(has(notes, "good", Summary.class, "查詢目前的工作區"), notes.toString());
    assertFalse(notes.stream().anyMatch(note -> note.site().operationId().equals("bad")));
  }

  @Test
  void skipsMismatchedVariablesUnsupportedDocumentsAmbiguousServicesAndSensitiveSourceNames()
      throws Exception {
    Fixture mismatch =
        fixture(
            Map.of(
                "Create",
                "mutation Create($label: String!) { created: createWorkspace(name: $label) { id"
                    + " } }"));
    List<OperationNote> mismatchNotes =
        describe(mismatch, parserClasspath("topplecat.graphqlReader261Classpath"));
    assertFalse(mismatchNotes.stream().anyMatch(note -> note.slot() instanceof Input));

    Fixture renamed =
        fixture(
            Map.of(
                "Create",
                "mutation Provision($label: String!) { created: createWorkspace(name: $label) {"
                    + " identifier: id } }"));
    OperationInputBinding renamedBinding =
        new OperationInputBinding(
            "variables.label", OperationInputLocation.BODY, 0, "/inputs/title");
    SelectedOperation renamedOperation = operationWithInput("create", renamedBinding);
    List<OperationNote> renamedNotes =
        GraphQlDescriptions.match(
            List.of(renamedOperation),
            renamed.stepUses(),
            renamed.inspection().byName(),
            renamed.schemas(),
            parserClasspath("topplecat.graphqlReader261Classpath"));
    assertTrue(
        renamedNotes.stream()
            .anyMatch(note -> note.slot() instanceof Input && note.text().equals("工作區名稱")),
        renamedNotes.toString());
    OperationInputBinding oldDeclaration =
        new OperationInputBinding(
            "variables.title", OperationInputLocation.BODY, 0, "/inputs/title");
    SelectedOperation oldOperation = operationWithInput("create", oldDeclaration);
    List<OperationNote> oldNotes =
        GraphQlDescriptions.match(
            List.of(oldOperation),
            renamed.stepUses(),
            renamed.inspection().byName(),
            renamed.schemas(),
            parserClasspath("topplecat.graphqlReader261Classpath"));
    assertFalse(oldNotes.stream().anyMatch(note -> note.slot() instanceof Input));

    Fixture fragment =
        fixture(
            Map.of(
                "Create",
                "mutation Create { created: createWorkspace(name: \"a\") { ...WorkspaceFields } }"
                    + " fragment WorkspaceFields on Workspace { id }"));
    assertEquals(
        List.of(), describe(fragment, parserClasspath("topplecat.graphqlReader261Classpath")));

    for (String unsupported :
        List.of(
            "query Create { created: createWorkspace(name: \"a\") { id } } query Other { workspace"
                + " { role } }",
            "subscription Create { workspace { role } }",
            "mutation Create @skip(if: false) { created: createWorkspace(name: \"a\") { id } }")) {
      Fixture unsupportedFixture = fixture(Map.of("Create", unsupported));
      assertEquals(
          List.of(),
          describe(unsupportedFixture, parserClasspath("topplecat.graphqlReader261Classpath")),
          unsupported);
    }

    Fixture secret =
        fixture(
            Map.of(
                "Create",
                "mutation Create($token: String) { created: createWorkspace(password: $token) {"
                    + " identifier: id } }"));
    SelectedOperation tokenInput = operationWithInput("create", "variables.token", "/inputs/token");
    List<OperationNote> secretNotes =
        GraphQlDescriptions.match(
            List.of(tokenInput),
            secret.stepUses(),
            secret.inspection().byName(),
            secret.schemas(),
            parserClasspath("topplecat.graphqlReader261Classpath"));
    assertFalse(secretNotes.stream().anyMatch(note -> note.slot() instanceof Input));

    Fixture aliasSecret =
        fixture(Map.of("Secret", "query Secret { person: user { safe: password } }"));
    OperationTemplate secretRead =
        new OperationTemplate(
            "secret",
            "Workspace service",
            "POST",
            "/graphql",
            "",
            "application/json",
            List.of("current"),
            List.of());
    SelectedOperation secretSelection =
        new SelectedOperation(
            new OperationNote.Site("AC-GQL", 0, "fixture.Stage#secret()V", "secret"),
            secretRead,
            Set.of(new Expected("current", "/data/person/safe")));
    assertEquals(
        List.of(),
        GraphQlDescriptions.match(
            List.of(secretSelection),
            aliasSecret.stepUses(),
            aliasSecret.inspection().byName(),
            aliasSecret.schemas(),
            parserClasspath("topplecat.graphqlReader261Classpath")));

    SelectedOperation guessedPath =
        new SelectedOperation(
            new OperationNote.Site("AC-GQL", 0, "fixture.Stage#create()V", "create"),
            new OperationTemplate(
                "create",
                "Workspace service",
                "POST",
                "/graphql",
                "",
                "application/json",
                List.of("create"),
                List.of()),
            Set.of(new Expected("create", "/data/created/id")));
    assertEquals(
        List.of(),
        GraphQlDescriptions.match(
            List.of(guessedPath),
            renamed.stepUses(),
            renamed.inspection().byName(),
            renamed.schemas(),
            parserClasspath("topplecat.graphqlReader261Classpath")));

    Fixture ambiguous =
        fixture(
            Map.of("Create", "mutation Create { created: createWorkspace(name: \"a\") { id } }"));
    SelectedOperation secondService =
        operation("other", "Other service", "Create", List.of(new Summary()));
    List<OperationNote> ambiguousNotes =
        GraphQlDescriptions.match(
            List.of(ambiguous.selected().getFirst(), secondService),
            ambiguous.stepUses(),
            ambiguous.inspection().byName(),
            ambiguous.schemas(),
            parserClasspath("topplecat.graphqlReader261Classpath"));
    assertEquals(List.of(), ambiguousNotes);
  }

  @Test
  void ambiguousReferencesSkipNotesAndLimitsDoNotChangeQueryProtection() throws Exception {
    Fixture fixture =
        fixture(
            Map.of("Create", "mutation Create { created: createWorkspace(name: \"a\") { id } }"));
    var checked =
        new ContractSourceClosure.CheckedSources(
            Set.of(),
            Map.of(
                "fixture.Stage#create()V",
                new ContractSourceClosure.StepUses(
                    List.of(
                        new ContractSourceClosure.DocumentName("Create", false),
                        new ContractSourceClosure.DocumentName("Other", false)),
                    0,
                    false)));

    QueryFiles.Inspection inspection =
        QueryFiles.inspect(
            fixture.root(),
            new QueryFiles.ResourceInputs(
                fixture.module(),
                fixture.resourceRoots(),
                fixture.output(),
                () -> List.of(fixture.output())),
            checked);

    assertTrue(inspection.byName().get("Create") instanceof QueryFiles.Proven);
    assertEquals(
        List.of(),
        GraphQlDescriptions.match(
            fixture.selected(),
            checked.stepUses(),
            inspection.byName(),
            fixture.schemas(),
            parserClasspath("topplecat.graphqlReader261Classpath")));
  }

  @Test
  void oversizedQuerySkipsDescriptionsButRemainsAProvenQuery() throws Exception {
    String query =
        "query Create { created: createWorkspace(name: \"a\") { id } }" + " ".repeat(512 * 1024);
    Fixture fixture = fixture(Map.of("Create", query));

    assertTrue(fixture.inspection().byName().get("Create") instanceof QueryFiles.Proven);
    assertEquals(
        List.of(), describe(fixture, parserClasspath("topplecat.graphqlReader261Classpath")));
  }

  private Fixture fixture(Map<String, String> queries) throws IOException {
    Path root = Files.createTempDirectory("topplecat-gql-notes");
    temporaryDirectories.add(root);
    Path module = root.resolve("module");
    Path source = module.resolve("src/test/resources/graphql-documents");
    Path output = module.resolve("build/resources/test");
    Path schema = module.resolve("src/main/resources/graphql/workspace.graphqls");
    Files.createDirectories(source);
    Files.createDirectories(output);
    Files.createDirectories(schema.getParent());
    Files.writeString(schema, SCHEMA);
    Map<String, ContractSourceClosure.StepUses> uses = new LinkedHashMap<>();
    List<SelectedOperation> selected = new ArrayList<>();
    for (var entry : queries.entrySet()) {
      Path file = source.resolve(entry.getKey() + ".graphql");
      Files.writeString(file, entry.getValue());
      Files.createDirectories(output.resolve("graphql-documents"));
      Files.writeString(
          output.resolve("graphql-documents").resolve(entry.getKey() + ".graphql"),
          entry.getValue());
      String id = entry.getKey().equals("Current") ? "current" : entry.getKey().toLowerCase();
      uses.put(
          "fixture.Stage#" + id + "()V",
          new ContractSourceClosure.StepUses(
              List.of(new ContractSourceClosure.DocumentName(entry.getKey(), false)), 0, false));
      List<OperationNote.Slot> slots = new ArrayList<>(List.of(new Summary()));
      if (entry.getKey().equals("Create")) {
        slots.add(
            new Input(
                new OperationInputBinding(
                    "variables.title", OperationInputLocation.BODY, 0, "/inputs/title")));
        slots.add(new Expected("create", "/data/created/identifier"));
        slots.add(new Observed("/data/created/role"));
      } else {
        slots.add(new Expected("current", "/data/current/role"));
      }
      selected.add(operation(id, "Workspace service", entry.getKey(), slots));
    }
    Map<String, ContractSourceClosure.StepUses> usesByPath = new LinkedHashMap<>(uses);
    var checked = new ContractSourceClosure.CheckedSources(Set.of(), usesByPath);
    QueryFiles.Inspection inspection =
        QueryFiles.inspect(
            root,
            new QueryFiles.ResourceInputs(
                module,
                List.of(module.resolve("src/test/resources")),
                output,
                () -> List.of(output)),
            checked);
    return new Fixture(
        root,
        module,
        output,
        List.of(module.resolve("src/test/resources")),
        List.of(schema),
        selected,
        uses,
        inspection);
  }

  private static SelectedOperation operation(
      String id, String target, String documentName, List<OperationNote.Slot> slots) {
    OperationTemplate operation =
        new OperationTemplate(
            id, target, "POST", "/graphql", "", "application/json", List.of(id), List.of());
    return new SelectedOperation(
        new OperationNote.Site("AC-GQL", 0, "fixture.Stage#" + id + "()V", id),
        operation,
        Set.copyOf(slots));
  }

  private static SelectedOperation operationWithInput(String id, String name, String pointer) {
    return operationWithInput(
        id, new OperationInputBinding(name, OperationInputLocation.BODY, 0, pointer));
  }

  private static SelectedOperation operationWithInput(String id, OperationInputBinding binding) {
    OperationTemplate operation =
        new OperationTemplate(
            id,
            "Workspace service",
            "POST",
            "/graphql",
            "",
            "application/json",
            List.of(id),
            List.of(binding));
    return new SelectedOperation(
        new OperationNote.Site("AC-GQL", 0, "fixture.Stage#" + id + "()V", id),
        operation,
        Set.of(new Summary(), new Input(binding), new Expected("create", "/data/created/value")));
  }

  private List<OperationNote> describe(Fixture fixture, List<Path> parserClasspath) {
    return GraphQlDescriptions.match(
        fixture.selected(),
        fixture.stepUses(),
        fixture.inspection().byName(),
        fixture.schemas(),
        parserClasspath);
  }

  private boolean hasExpectedPath(Fixture fixture, String pointer, String description) {
    SelectedOperation selected =
        operation(
            "create", "Workspace service", "Create", List.of(new Expected("create", pointer)));
    List<OperationNote> notes =
        GraphQlDescriptions.match(
            List.of(selected),
            fixture.stepUses(),
            fixture.inspection().byName(),
            fixture.schemas(),
            parserClasspath("topplecat.graphqlReader261Classpath"));
    return notes.stream()
        .anyMatch(note -> note.slot() instanceof Expected && note.text().equals(description));
  }

  private static List<Path> parserClasspath(String property) {
    String value = System.getProperty(property, "");
    if (value.isBlank()) return List.of();
    return java.util.Arrays.stream(
            value.split(java.util.regex.Pattern.quote(System.getProperty("path.separator"))))
        .map(Path::of)
        .toList();
  }

  private static boolean has(
      List<OperationNote> notes, String operationId, Class<?> slotType, String text) {
    return notes.stream()
        .anyMatch(note ->
            note.site().operationId().equals(operationId)
                && slotType.isInstance(note.slot())
                && note.text().equals(text));
  }

  private record Fixture(
      Path root,
      Path module,
      Path output,
      List<Path> resourceRoots,
      List<Path> schemas,
      List<SelectedOperation> selected,
      Map<String, ContractSourceClosure.StepUses> stepUses,
      QueryFiles.Inspection inspection) {}
}
