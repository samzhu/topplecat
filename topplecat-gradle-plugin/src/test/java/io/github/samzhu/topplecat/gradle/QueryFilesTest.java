package io.github.samzhu.topplecat.gradle;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;

import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.jar.Attributes;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class QueryFilesTest {
  @TempDir Path project;

  @Test
  void provesOnlyARegularSourceAndItsOwnEffectiveOutput() throws Exception {
    Path resources = project.resolve("src/test/resources");
    Path output = project.resolve("build/custom-test-resources");
    byte[] bytes = query("id");
    write(resources, "Create.graphql", bytes);
    write(output, "Create.graphql", bytes);

    var proven =
        assertInstanceOf(
            QueryFiles.Proven.class,
            inspect(resources, output, List.of(output)).byName().get("Create"));
    var file = proven.file();
    assertEquals("src/test/resources/graphql-documents/Create.graphql", file.entry().path());
    assertArrayEquals(bytes, file.bytes());
    byte[] returned = file.bytes();
    returned[0] ^= 1;
    assertArrayEquals(bytes, file.bytes());
    assertNotSame(returned, file.bytes());
  }

  @Test
  void anotherDirectoryOrJarCannotProveEffectiveOutputEvenWhenBytesMatch() throws Exception {
    Path resources = project.resolve("src/test/resources");
    Path output = project.resolve("build/custom-test-resources");
    byte[] bytes = query("id");
    write(resources, "Create.graphql", bytes);
    write(output, "Create.graphql", bytes);

    Path otherDirectory = project.resolve("build/other-resources");
    write(otherDirectory, "Create.graphql", bytes);
    assertInstanceOf(
        QueryFiles.Uncertain.class,
        inspect(resources, output, List.of(otherDirectory)).byName().get("Create"));

    Path archive = project.resolve("build/other-resources.jar");
    writeJar(archive, "graphql-documents/Create.graphql", bytes, false);
    assertInstanceOf(
        QueryFiles.Uncertain.class,
        inspect(resources, output, List.of(archive)).byName().get("Create"));
    assertInstanceOf(
        QueryFiles.Uncertain.class,
        inspect(resources, output, List.of(output, archive)).byName().get("Create"));
  }

  @Test
  void outputMustAppearOnTheEffectiveClasspathAndDirectoryLookupIsExact() throws Exception {
    Path resources = project.resolve("src/test/resources");
    Path output = project.resolve("build/custom-test-resources");
    byte[] bytes = query("id");
    write(resources, "Create.graphql", bytes);
    write(output, "Create.graphql", bytes);
    Path emptyDirectory = project.resolve("build/empty");
    Files.createDirectories(emptyDirectory);
    assertInstanceOf(
        QueryFiles.Uncertain.class,
        inspect(resources, output, List.of(emptyDirectory)).byName().get("Create"));

    Path wrongCase = project.resolve("build/wrong-case");
    write(wrongCase, "create.graphql", bytes);
    assertInstanceOf(
        QueryFiles.Uncertain.class,
        inspect(resources, output, List.of(wrongCase)).byName().get("Create"));
  }

  @Test
  void queryNamesFollowFilesystemAndArchiveCaseRules() throws Exception {
    Path resources = project.resolve("src/test/resources");
    Path output = project.resolve("build/custom-test-resources");
    byte[] bytes = query("id");
    write(resources, "create.graphql", bytes);
    write(output, "create.graphql", bytes);
    boolean caseInsensitive = Files.exists(resources.resolve("graphql-documents/Create.graphql"));

    QueryFiles.Resolution result =
        inspect(resources, output, List.of(output)).byName().get("Create");

    if (caseInsensitive) {
      var proven = assertInstanceOf(QueryFiles.Proven.class, result);
      assertEquals(
          "src/test/resources/graphql-documents/create.graphql", proven.file().entry().path());
    } else {
      assertInstanceOf(QueryFiles.OutsideScope.class, result);
    }
  }

  @Test
  void unrelatedHardLinkCannotRenameTheCheckedQuery() throws Exception {
    Path resources = project.resolve("src/test/resources");
    Path output = project.resolve("build/custom-test-resources");
    byte[] bytes = query("id");
    write(resources, "Other.graphql", bytes);
    Files.createLink(
        resources.resolve("graphql-documents/Create.graphql"),
        resources.resolve("graphql-documents/Other.graphql"));
    write(output, "Create.graphql", bytes);

    var proven =
        assertInstanceOf(
            QueryFiles.Proven.class,
            inspect(resources, output, List.of(output)).byName().get("Create"));

    assertEquals(
        "src/test/resources/graphql-documents/Create.graphql", proven.file().entry().path());
  }

  @Test
  void unrelatedDanglingLinkDoesNotMakeTheCheckedQueryUnreadable() throws Exception {
    Path resources = project.resolve("src/test/resources");
    Path output = project.resolve("build/custom-test-resources");
    byte[] bytes = query("id");
    Path documents = resources.resolve("graphql-documents");
    Files.createDirectories(documents);
    Files.createSymbolicLink(documents.resolve("Other.graphql"), Path.of("missing.graphql"));
    write(resources, "Create.graphql", bytes);
    write(output, "Create.graphql", bytes);

    assertInstanceOf(
        QueryFiles.Proven.class,
        inspect(resources, output, List.of(output)).byName().get("Create"));
  }

  @Test
  void ancestorSymlinkAndNonRegularResourcesAreUncertain() throws Exception {
    Path resources = project.resolve("src/test/resources");
    Path output = project.resolve("build/custom-test-resources");
    write(resources, "Create.graphql", query("id"));
    write(output, "Create.graphql", query("id"));
    Path actualDocuments = project.resolve("outside/graphql-documents");
    write(actualDocuments.getParent(), "Create.graphql", query("id"));
    Files.delete(resources.resolve("graphql-documents/Create.graphql"));
    Files.delete(resources.resolve("graphql-documents"));
    Files.createSymbolicLink(resources.resolve("graphql-documents"), actualDocuments);

    assertInstanceOf(
        QueryFiles.Uncertain.class,
        inspect(resources, output, List.of(output)).byName().get("Create"));
  }

  @Test
  void aNonDirectoryResourceAncestorIsUncertain() throws Exception {
    Path resources = project.resolve("src/test/resources");
    Path output = project.resolve("build/custom-test-resources");
    Files.createDirectories(resources.getParent());
    Files.writeString(resources, "not a directory");
    write(output, "Create.graphql", query("id"));

    assertInstanceOf(
        QueryFiles.Uncertain.class,
        inspect(resources, output, List.of(output)).byName().get("Create"));
  }

  @Test
  void absentSourceIsSkippedAndNoCandidatesSkipRuntimeClasspathResolution() throws Exception {
    Path resources = project.resolve("src/test/resources");
    Path output = project.resolve("build/custom-test-resources");
    write(output, "Create.graphql", query("id"));
    var missing = inspect(resources, output, List.of(output));
    assertInstanceOf(QueryFiles.OutsideScope.class, missing.byName().get("Create"));

    var empty =
        QueryFiles.inspect(
            project,
            new QueryFiles.ResourceInputs(
                project,
                List.of(resources),
                output,
                () -> {
                  throw new AssertionError("unused runtime classpath must stay unresolved");
                }),
            new ContractSourceClosure.CheckedSources(Set.of(), Map.of()));
    assertEquals(Map.of(), empty.byName());
  }

  @Test
  void runtimeInspectionFailuresCannotTurnAbsentSourcesIntoCandidates() throws Exception {
    Path resources = project.resolve("src/test/resources");
    Path output = project.resolve("build/custom-test-resources");
    write(output, "Create.graphql", query("id"));
    Path corruptArchive = project.resolve("build/corrupt.jar");
    Files.createDirectories(corruptArchive.getParent());
    Files.writeString(corruptArchive, "not a jar");
    Path duplicateArchive = project.resolve("build/duplicate.jar");
    writeJar(duplicateArchive, "graphql-documents/Create.graphql", query("id"), false);

    for (List<Path> runtime :
        List.of(
            List.of(corruptArchive, output),
            List.of(output, corruptArchive),
            List.of(output, duplicateArchive))) {
      assertInstanceOf(
          QueryFiles.OutsideScope.class,
          inspect(resources, output, runtime).byName().get("Create"));
    }
  }

  @Test
  void multiReleaseJarOnlyIsUncertainWithoutTrustingItsSelectedBytes() throws Exception {
    Path resources = project.resolve("src/test/resources");
    Path output = project.resolve("build/custom-test-resources");
    byte[] bytes = query("id");
    write(resources, "Create.graphql", bytes);
    write(output, "Create.graphql", bytes);
    Path archive = project.resolve("build/multi-release.jar");
    writeJar(archive, "graphql-documents/Create.graphql", bytes, true);

    assertInstanceOf(
        QueryFiles.Uncertain.class,
        inspect(resources, output, List.of(archive)).byName().get("Create"));
  }

  private QueryFiles.Inspection inspect(Path resources, Path output, List<Path> runtime) {
    return QueryFiles.inspect(
        project,
        new QueryFiles.ResourceInputs(project, List.of(resources), output, () -> runtime),
        checkedSources());
  }

  private ContractSourceClosure.CheckedSources checkedSources() {
    return new ContractSourceClosure.CheckedSources(
        Set.of(),
        Map.of(
            "fixture.Stage#step()V",
            new ContractSourceClosure.StepUses(
                List.of(new ContractSourceClosure.DocumentName("Create", false)), 0, false)));
  }

  private void write(Path resources, String name, byte[] bytes) throws Exception {
    Path file = resources.resolve("graphql-documents").resolve(name);
    Files.createDirectories(file.getParent());
    Files.write(file, bytes);
  }

  private void writeJar(Path archive, String entry, byte[] bytes, boolean multiRelease)
      throws Exception {
    Files.createDirectories(archive.getParent());
    Manifest manifest = new Manifest();
    manifest.getMainAttributes().put(Attributes.Name.MANIFEST_VERSION, "1.0");
    if (multiRelease) manifest.getMainAttributes().putValue("Multi-Release", "true");
    try (OutputStream output = Files.newOutputStream(archive);
        JarOutputStream jar = new JarOutputStream(output, manifest)) {
      jar.putNextEntry(new JarEntry(entry));
      jar.write(bytes);
      jar.closeEntry();
      if (multiRelease) {
        jar.putNextEntry(new JarEntry("META-INF/versions/25/" + entry));
        jar.write(query("name"));
        jar.closeEntry();
      }
    }
  }

  private static byte[] query(String field) {
    return ("query Create { " + field + " }\n").getBytes(java.nio.charset.StandardCharsets.UTF_8);
  }
}
