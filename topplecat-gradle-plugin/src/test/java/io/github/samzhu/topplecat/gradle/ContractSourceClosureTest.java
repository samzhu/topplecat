package io.github.samzhu.topplecat.gradle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.samzhu.topplecat.junit.ToppleGraphQl;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ContractSourceClosureTest {
  @TempDir Path project;

  @Test
  void reviewUsesCheckedStepSymbolsAndRecognizesSpringGraphQlClientCalls() throws Exception {
    Path sourceRoot = project.resolve("src/test/java");
    write(
        sourceRoot,
        "org/springframework/graphql/client/GraphQlClient.java",
        """
        package org.springframework.graphql.client;
        public interface GraphQlClient {
          RequestSpec document(String document);
          RequestSpec documentName(String name);
          interface RequestSpec {}
          interface BaseBuilder {
            BaseBuilder documentSource(org.springframework.graphql.support.DocumentSource source);
          }
          interface Builder extends BaseBuilder {}
        }
        """);
    write(
        sourceRoot,
        "org/springframework/graphql/support/DocumentSource.java",
        """
        package org.springframework.graphql.support;
        public interface DocumentSource {}
        """);
    write(
        sourceRoot,
        "org/springframework/graphql/test/tester/GraphQlTester.java",
        """
        package org.springframework.graphql.test.tester;
        public interface GraphQlTester {
          RequestSpec documentName(String name);
          interface RequestSpec {}
        }
        """);
    write(
        sourceRoot,
        "fixture/Stage.java",
        """
        package fixture;
        import org.springframework.graphql.client.GraphQlClient;
        import org.springframework.graphql.support.DocumentSource;
        import org.springframework.graphql.test.tester.GraphQlTester;
        interface SpecializedClient extends GraphQlClient {}
        class Stage {
          private static final GraphQlClient client = null;
          private static final SpecializedClient inherited = null;
          private static final GraphQlTester tester = null;
          private static final GraphQlClient.Builder builder = null;
          private static final String PREFIX = "Cre";
          void call() {
            client.documentName("Direct");
            client.documentName(PREFIX + "ate");
            inherited.documentName("Inherited");
            tester.documentName("TesterOnly");
            client.documentName(String.valueOf(new Object()));
            client.documentName((String) (Object) 4);
            client.document("query Inline { inline }");
            Runnable deferred = () -> client.documentName("Lambda");
            new Helper().documentName("NotSpring");
          }
          void customSource() { builder.documentSource(new DocumentSource() {}); }
          static class Helper {
            String documentName(String name) { return name; }
          }
        }
        """);

    var stepUses =
        ContractSourceClosure.forReview(
            project,
            List.of(sourceRoot),
            List.of(),
            Set.of("fixture.Stage#call()V", "fixture.Stage#customSource()V"));

    var uses = stepUses.get("fixture.Stage#call()V");
    assertEquals(
        List.of("Create", "Direct", "Inherited"),
        uses.directNames().stream()
            .map(ContractSourceClosure.DocumentName::value)
            .sorted()
            .toList());
    assertEquals(3, uses.unresolvedCalls());
    assertEquals(
        1,
        stepUses.get("fixture.Stage#customSource()V").unresolvedCalls(),
        "configured DocumentSource suppresses named-resource descriptions");
  }

  @Test
  void useDirectTestSelectorsAndIgnoreUnrelatedCalls() throws Exception {
    Path sourceRoot = project.resolve("src/test/java");
    write(
        sourceRoot,
        "probe/Stage.java",
        """
        package probe;
        import io.github.samzhu.topplecat.junit.ToppleGraphQl;
        import static io.github.samzhu.topplecat.junit.ToppleGraphQl.document;
        class Decoy { static String document(String name) { return name; } }
        class Stage {
          static final String C = "Cre";
          void send(String query) {}
          void inspect(String query) {}
          String read(String s) { return s; }
          void literal() { send(ToppleGraphQl.document("Create")); }
          void imported() { send(document(C + "ate")); }
          void incidental() { inspect(read("Current")); send(document("Create")); }
          void onlyRead() { inspect(read("Current")); }
          void mimic() { send(Decoy.document("Create")); }
          void lambda() { Runnable r = () -> send(document("Create")); }
          void indirect() { helper(); }
          private void helper() { send(document("Create")); }
          void calculated() { send(document(read("Create"))); }
          void unsafeName() { send(document("../Create")); }
          void extension() { send(document("Create.gql")); }
          void outside() { send(document("a b")); }
          void pair() { send(document("Current")); send(document("Create")); }
          void mixed() { send(document("Create")); send(document(read("A"))); }
        }
        """);
    Set<String> all =
        Set.of(
            "literal",
            "imported",
            "incidental",
            "onlyRead",
            "mimic",
            "lambda",
            "indirect",
            "calculated",
            "unsafeName",
            "extension",
            "outside",
            "pair",
            "mixed");
    Path compiled =
        Path.of(ToppleGraphQl.class.getProtectionDomain().getCodeSource().getLocation().toURI());
    var uses =
        ContractSourceClosure.forReview(
            project,
            List.of(sourceRoot),
            List.of(compiled),
            all.stream().map(n -> "probe.Stage#" + n + "()V").collect(Collectors.toSet()));
    for (String name : all) {
      var use = uses.get("probe.Stage#" + name + "()V");
      var expected =
          switch (name) {
            case "literal", "imported", "incidental", "mixed" -> List.of("Create");
            case "pair" -> List.of("Current", "Create");
            default -> List.<String>of();
          };
      assertEquals(
          expected,
          use.directNames().stream().map(ContractSourceClosure.DocumentName::value).toList(),
          name);
      int unknown =
          switch (name) {
            case "mixed", "calculated", "unsafeName", "extension", "outside" -> 1;
            default -> 0;
          };
      assertEquals(unknown, use.unresolvedCalls(), name);
      assertEquals(unknown > 0, use.unresolvedSelection(), name);
      assertTrue(use.directNames().stream().allMatch(ContractSourceClosure.DocumentName::required));
    }
  }

  @Test
  void reviewReturnsNoAnalysisForNoSelectedSteps() {
    assertTrue(ContractSourceClosure.forReview(project, List.of(), List.of(), Set.of()).isEmpty());
  }

  private void write(Path sourceRoot, String relative, String content) throws Exception {
    Path file = sourceRoot.resolve(relative);
    Files.createDirectories(file.getParent());
    Files.writeString(file, content);
  }
}
