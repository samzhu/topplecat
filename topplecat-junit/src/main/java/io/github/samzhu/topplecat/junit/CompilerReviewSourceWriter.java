package io.github.samzhu.topplecat.junit;

import static io.github.samzhu.topplecat.junit.ToppleAcceptanceProcessor.jsonEscape;

import com.sun.source.doctree.DocCommentTree;
import com.sun.source.util.DocTrees;
import com.sun.source.util.TreePath;
import io.github.samzhu.topplecat.junit.CompilerReviewSources.ClassSource;
import io.github.samzhu.topplecat.junit.CompilerReviewSources.MethodSource;
import java.io.IOException;
import java.io.Writer;
import java.util.Map;
import java.util.StringJoiner;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;
import javax.annotation.processing.ProcessingEnvironment;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.TypeElement;
import javax.tools.Diagnostic;
import javax.tools.StandardLocation;

final class CompilerReviewSourceWriter {
  private final ProcessingEnvironment environment;
  private final DocTrees trees;
  private final Map<String, ClassSource> classes = new TreeMap<>();
  private final Map<String, MethodSource> methods = new TreeMap<>();

  CompilerReviewSourceWriter(ProcessingEnvironment environment) {
    this.environment = environment;
    trees = DocTrees.instance(environment);
  }

  void addClass(String binaryName, TypeElement owner, String title) {
    classes.computeIfAbsent(
        binaryName, ignored -> new ClassSource(title, javadoc(trees.getPath(owner))));
  }

  void addMethod(String identity, ExecutableElement method) {
    if (methods.containsKey(identity)) {
      return;
    }
    TreePath path = trees.getPath(method);
    if (path == null) {
      return;
    }
    var unit = path.getCompilationUnit();
    var positions = trees.getSourcePositions();
    long start = positions.getStartPosition(unit, path.getLeaf());
    long end = positions.getEndPosition(unit, path.getLeaf());
    try {
      CharSequence source = unit.getSourceFile().getCharContent(true);
      if (start < 0 || end <= start || end > source.length()) {
        environment
            .getMessager()
            .printMessage(
                Diagnostic.Kind.ERROR,
                "ToppleCat could not locate the declaration for " + identity,
                method);
        return;
      }
      methods.put(
          identity,
          new MethodSource(
              start, source.subSequence((int) start, (int) end).toString(), javadoc(path)));
    } catch (IOException exception) {
      environment
          .getMessager()
          .printMessage(
              Diagnostic.Kind.ERROR,
              "ToppleCat could not read the declaration for " + identity,
              method);
    }
  }

  private String javadoc(TreePath path) {
    DocCommentTree comment = path == null ? null : trees.getDocCommentTree(path);
    return comment == null
        ? ""
        : comment.getFullBody().stream().map(Object::toString).collect(Collectors.joining());
  }

  void write() {
    try (Writer writer =
        environment
            .getFiler()
            .createResource(StandardLocation.CLASS_OUTPUT, "", CompilerReviewSources.RESOURCE)
            .openWriter()) {
      writer.write(
          "{\"schemaVersion\":"
              + quoted(CompilerReviewSources.SCHEMA_VERSION)
              + ",\"classes\":"
              + jsonMap(
                  classes,
                  item ->
                      "{\"title\":"
                          + quoted(item.title())
                          + ",\"javadoc\":"
                          + quoted(item.javadoc())
                          + "}")
              + ",\"methods\":"
              + jsonMap(
                  methods,
                  item ->
                      "{\"sourceOffset\":"
                          + item.sourceOffset()
                          + ",\"source\":"
                          + quoted(item.source())
                          + ",\"javadoc\":"
                          + quoted(item.javadoc())
                          + "}")
              + "}\n");
    } catch (IOException exception) {
      environment
          .getMessager()
          .printMessage(
              Diagnostic.Kind.ERROR,
              "ToppleCat could not write compiler review sources: " + exception.getMessage());
    }
  }

  private static <V> String jsonMap(Map<String, V> entries, Function<V, String> jsonValue) {
    StringJoiner result = new StringJoiner(",", "{", "}");
    entries.forEach((key, value) -> result.add(quoted(key) + ":" + jsonValue.apply(value)));
    return result.toString();
  }

  private static String quoted(String value) {
    return "\"" + jsonEscape(value) + "\"";
  }
}
