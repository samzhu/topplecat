package io.github.samzhu.topplecat.junit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.samzhu.topplecat.core.ToppleCatException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ToppleGraphQlTest {
  @TempDir Path base;

  @Test
  void preservesUtf8AndLineEndingsAndRejectsShadowedResources() throws Exception {
    Path documents = Files.createDirectories(base.resolve("graphql-documents"));
    Path other = Files.createDirectories(base.resolve("other/graphql-documents"));
    Files.writeString(
        Files.createDirectories(base.resolve("graphql")).resolve("Create.graphql"), "OTHER");
    try (var loader = loader(base, other.getParent())) {
      assertThrows(ToppleCatException.class, () -> ToppleGraphQl.read("Create", loader));
      String text = "mutation Create { createWorkspace { id } }\r\n# 保留換行\n";
      Files.writeString(documents.resolve("Create.gql"), text);
      assertEquals(text, ToppleGraphQl.read("Create", loader));
      Path shadow = Files.writeString(other.resolve("Create.gql"), text);
      assertThrows(ToppleCatException.class, () -> ToppleGraphQl.read("Create", loader));
      Files.delete(shadow);
      Files.writeString(documents.resolve("Create.graphql"), text);
      assertThrows(ToppleCatException.class, () -> ToppleGraphQl.read("Create", loader));
    }
  }

  @Test
  void validatesNamesBeforeLookupAndDoesNotEchoThem() {
    for (String invalid :
        new String[] {
          null,
          "",
          "a b",
          "../private",
          "a/b",
          "a\\b",
          "Create.gql",
          "Create.graphql",
          "Create.GRAPHQL",
          "a".repeat(248)
        }) {
      var failure = assertThrows(ToppleCatException.class, () -> ToppleGraphQl.document(invalid));
      assertFalse(failure.getMessage().contains("private"));
    }
  }

  @Test
  void rejectsEmptyOversizedAndMalformedDocumentsWithoutPrintingTheirContent() throws Exception {
    Path file =
        Files.createDirectories(base.resolve("graphql-documents")).resolve("Current-v1.2.graphql");
    try (var loader = loader(base)) {
      for (byte[] invalid :
          new byte[][] {new byte[0], new byte[] {'P', 'I', 'I', -1}, new byte[1_048_577]}) {
        Files.write(file, invalid);
        var failure =
            assertThrows(
                ToppleCatException.class, () -> ToppleGraphQl.read("Current-v1.2", loader));
        assertFalse(failure.getMessage().contains("PII"));
        assertFalse(failure.getMessage().contains(base.toString()));
      }
      String atLimit = "x".repeat(1_048_576);
      Files.writeString(file, atLimit);
      assertEquals(atLimit, ToppleGraphQl.read("Current-v1.2", loader));
    }
  }

  @Test
  void rejectsArchivesAndLinksInsteadOfOpeningAnAlternateSource() throws Exception {
    Path jar = base.resolve("query.jar");
    try (var out = new JarOutputStream(Files.newOutputStream(jar))) {
      out.putNextEntry(new JarEntry("graphql-documents/Create.graphql"));
      out.write(42);
      out.closeEntry();
    }
    try (var loader = loader(jar)) {
      assertThrows(ToppleCatException.class, () -> ToppleGraphQl.read("Create", loader));
    }
    Path outside = Files.createDirectories(base.resolve("elsewhere"));
    Path target = Files.writeString(outside.resolve("Create.graphql"), "hidden");
    Path documents = Files.createDirectories(base.resolve("graphql-documents"));
    Path link = Files.createSymbolicLink(documents.resolve("Create.graphql"), target);
    try (var loader = loader(base)) {
      assertThrows(ToppleCatException.class, () -> ToppleGraphQl.read("Create", loader));
      Files.delete(link);
      Files.delete(documents);
      Files.createSymbolicLink(documents, outside);
      assertThrows(ToppleCatException.class, () -> ToppleGraphQl.read("Create", loader));
    }
  }

  private static URLClassLoader loader(Path... entries) throws Exception {
    URL[] urls = new URL[entries.length];
    for (int i = 0; i < entries.length; i++) urls[i] = entries[i].toUri().toURL();
    return new URLClassLoader(urls, null);
  }
}
