package io.github.samzhu.topplecat.junit;

import static io.github.samzhu.topplecat.junit.ToppleAcceptanceProcessor.jsonEscape;

import com.sun.source.doctree.DocCommentTree;
import com.sun.source.doctree.DocTree;
import com.sun.source.doctree.EndElementTree;
import com.sun.source.doctree.LinkTree;
import com.sun.source.doctree.LiteralTree;
import com.sun.source.doctree.RawTextTree;
import com.sun.source.doctree.StartElementTree;
import com.sun.source.doctree.TextTree;
import com.sun.source.util.DocTreePath;
import com.sun.source.util.DocTrees;
import com.sun.source.util.TreePath;
import io.github.samzhu.topplecat.core.ReviewDocument;
import io.github.samzhu.topplecat.core.ReviewDocument.Column;
import io.github.samzhu.topplecat.core.ReviewDocument.Constraint;
import io.github.samzhu.topplecat.core.ReviewDocument.Link;
import io.github.samzhu.topplecat.core.ReviewDocument.Table;
import io.github.samzhu.topplecat.junit.CompilerReviewSources.ClassSource;
import io.github.samzhu.topplecat.junit.CompilerReviewSources.MethodSource;
import java.io.IOException;
import java.io.Writer;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import javax.annotation.processing.ProcessingEnvironment;
import javax.lang.model.element.Element;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.util.Elements.DocCommentKind;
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
        binaryName,
        ignored ->
            new ClassSource(
                title,
                javadoc(trees.getPath(owner)),
                new ReviewDocument(
                    isMarkdown(trees.getPath(owner)),
                    links(trees.getPath(owner)),
                    tables(binaryName, owner))));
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
              start,
              source.subSequence((int) start, (int) end).toString(),
              javadoc(path),
              new ReviewDocument(isMarkdown(path), links(path), List.of())));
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
    if (path == null) {
      return "";
    }
    DocCommentTree comment = trees.getDocCommentTree(path);
    if (comment == null) {
      return "";
    }
    return comment.getFullBody().stream()
        .map(CompilerReviewSourceWriter::javadocText)
        .collect(Collectors.joining());
  }

  private boolean isMarkdown(TreePath path) {
    return path != null && trees.getDocCommentKind(path) == DocCommentKind.END_OF_LINE;
  }

  private List<Link> links(TreePath path) {
    if (path == null) {
      return List.of();
    }
    DocCommentTree comment = trees.getDocCommentTree(path);
    if (comment == null) {
      return List.of();
    }
    List<Link> links = new ArrayList<>();
    Element context = trees.getElement(path);
    TypeElement owner =
        context instanceof TypeElement type
            ? type
            : context != null && context.getEnclosingElement() instanceof TypeElement type
                ? type
                : null;
    appendLinks(path, comment, owner, comment.getFullBody(), links, new StringBuilder());
    return List.copyOf(links);
  }

  private void appendLinks(
      TreePath path,
      DocCommentTree comment,
      TypeElement owner,
      List<? extends DocTree> nodes,
      List<Link> links,
      StringBuilder text) {
    boolean inCode = false;
    for (DocTree node : nodes) {
      if (node instanceof StartElementTree startElement
          && isCodeElement(startElement.getName().toString())) {
        inCode = true;
      }
      int start = text.length();
      text.append(javadocText(node));
      if (!inCode && node instanceof LinkTree linkTree) {
        links.add(resolveLink(path, comment, owner, linkTree, start, text.length()));
      }
      if (node instanceof EndElementTree endElement
          && isCodeElement(endElement.getName().toString())) {
        inCode = false;
      }
    }
  }

  private static boolean isCodeElement(String name) {
    return name.equalsIgnoreCase("code") || name.equalsIgnoreCase("pre");
  }

  private Link resolveLink(
      TreePath path, DocCommentTree comment, TypeElement owner, LinkTree tree, int start, int end) {
    String acId = "";
    String label = linkLabel(tree);
    DocTreePath linkPath = DocTreePath.getPath(path, comment, tree.getReference());
    Element target = linkPath == null ? null : trees.getElement(linkPath);
    if (target instanceof ExecutableElement method
        && owner != null
        && method.getEnclosingElement().equals(owner)
        && unambiguousReference(owner, tree)) {
      String targetAc =
          annotationValue(method, "io.github.samzhu.topplecat.junit.ToppleAcceptanceTest", "value");
      if (targetAc != null && !targetAc.isBlank()) {
        acId = targetAc;
        if (tree.getLabel().isEmpty()) {
          String targetTitle =
              annotationValue(method, "org.junit.jupiter.api.DisplayName", "value");
          label =
              targetTitle == null || targetTitle.isBlank()
                  ? method.getSimpleName().toString()
                  : targetTitle;
        }
      }
    }
    return new Link(start, end, acId, label);
  }

  private static boolean unambiguousReference(TypeElement owner, LinkTree tree) {
    String signature = tree.getReference().getSignature();
    int hash = signature.lastIndexOf('#');
    int start = hash < 0 ? 0 : hash + 1;
    int end = signature.indexOf('(', start);
    if (end < 0) {
      end = signature.length();
    }
    String methodName = signature.substring(start, end).trim();
    if (signature.indexOf('(') >= 0) {
      return true;
    }
    return owner.getEnclosedElements().stream()
            .filter(ExecutableElement.class::isInstance)
            .map(ExecutableElement.class::cast)
            .filter(method -> method.getSimpleName().contentEquals(methodName))
            .count()
        <= 1;
  }

  private String annotationValue(ExecutableElement method, String annotationName, String member) {
    for (var mirror : method.getAnnotationMirrors()) {
      Element annotation = mirror.getAnnotationType().asElement();
      if (annotation instanceof TypeElement type
          && type.getQualifiedName().contentEquals(annotationName)) {
        return environment
            .getElementUtils()
            .getElementValuesWithDefaults(mirror)
            .entrySet()
            .stream()
            .filter(entry -> entry.getKey().getSimpleName().contentEquals(member))
            .map(entry -> entry.getValue().getValue().toString())
            .findFirst()
            .orElse(null);
      }
    }
    return null;
  }

  private static String linkLabel(LinkTree tree) {
    if (!tree.getLabel().isEmpty()) {
      return tree.getLabel().stream()
          .map(CompilerReviewSourceWriter::javadocText)
          .collect(Collectors.joining());
    }
    return tree.getReference().getSignature();
  }

  private List<Table> tables(String ownerName, TypeElement owner) {
    List<Table> tables = new ArrayList<>();
    appendTables(tables, ownerName, owner);
    var references =
        owner.getAnnotationMirrors().stream()
            .filter(mirror ->
                mirror.getAnnotationType().toString().equals(SpecTables.class.getCanonicalName()))
            .findFirst();
    if (references.isPresent()) {
      for (var entry :
          environment.getElementUtils().getElementValuesWithDefaults(references.get()).entrySet()) {
        if (!entry.getKey().getSimpleName().contentEquals("value")) continue;
        for (Object raw : (List<?>) entry.getValue().getValue()) {
          Object literal = ((javax.lang.model.element.AnnotationValue) raw).getValue();
          if (literal instanceof javax.lang.model.type.TypeMirror typeMirror
              && environment.getTypeUtils().asElement(typeMirror)
                  instanceof TypeElement tableType) {
            appendTables(
                tables,
                environment.getElementUtils().getBinaryName(tableType).toString(),
                tableType);
          }
        }
      }
    }
    return List.copyOf(tables);
  }

  private void appendTables(List<Table> tables, String sourceClass, TypeElement owner) {
    for (SpecTable table : owner.getAnnotationsByType(SpecTable.class)) {
      List<Column> columns = new ArrayList<>();
      for (SpecColumn column : table.columns()) {
        columns.add(
            new Column(
                column.name(),
                column.type(),
                column.nullable(),
                column.description(),
                column.rule(),
                column.defaultValue(),
                column.generation()));
      }
      List<Constraint> constraints = new ArrayList<>();
      for (SpecConstraint constraint : table.constraints()) {
        constraints.add(
            new Constraint(
                constraint.name(),
                constraint.kind().name(),
                List.of(constraint.columns()),
                constraint.referencedTable(),
                List.of(constraint.referencedColumns())));
      }
      tables.add(
          new Table(table.name(), table.title(), columns, constraints, sourceClass, "", List.of()));
    }
  }

  private static String javadocText(DocTree tree) {
    if (tree instanceof RawTextTree rawText) {
      return rawText.getContent();
    }
    if (tree instanceof LinkTree link) {
      String label = linkLabel(link);
      return "{@"
          + tree.getKind().tagName
          + " "
          + link.getReference().getSignature()
          + (link.getLabel().isEmpty() ? "" : " " + label)
          + "}";
    }
    if (tree instanceof TextTree text) {
      return text.getBody();
    }
    if (tree instanceof LiteralTree literal) {
      return "{@" + tree.getKind().tagName + " " + literal.getBody().getBody() + "}";
    }
    return tree.toString();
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
                          + ",\"document\":"
                          + jsonDocument(item.document())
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
                          + ",\"document\":"
                          + jsonDocument(item.document())
                          + "}")
              + ",\"sourceDigests\":{}"
              + "}\n");
    } catch (IOException exception) {
      environment
          .getMessager()
          .printMessage(
              Diagnostic.Kind.ERROR,
              "ToppleCat could not write compiler review sources: " + exception.getMessage());
    }
  }

  private static String jsonDocument(ReviewDocument document) {
    return "{\"markdown\":"
        + document.markdown()
        + ",\"links\":"
        + jsonList(document.links(), CompilerReviewSourceWriter::jsonLink)
        + ",\"tables\":"
        + jsonList(document.tables(), CompilerReviewSourceWriter::jsonTable)
        + "}";
  }

  private static String jsonLink(Link link) {
    return "{\"start\":"
        + link.start()
        + ",\"end\":"
        + link.end()
        + ",\"acId\":"
        + quoted(link.acId())
        + ",\"label\":"
        + quoted(link.label())
        + "}";
  }

  private static String jsonTable(Table table) {
    return "{\"name\":"
        + quoted(table.name())
        + ",\"title\":"
        + quoted(table.title())
        + ",\"columns\":"
        + jsonList(table.columns(), CompilerReviewSourceWriter::jsonColumn)
        + ",\"constraints\":"
        + jsonList(table.constraints(), CompilerReviewSourceWriter::jsonConstraint)
        + ",\"sourceClass\":"
        + quoted(table.sourceClass())
        + ",\"anchor\":"
        + quoted(table.anchor())
        + ",\"referencingSpecs\":[]"
        + "}";
  }

  private static String jsonColumn(Column column) {
    return "{\"name\":"
        + quoted(column.name())
        + ",\"type\":"
        + quoted(column.type())
        + ",\"nullable\":"
        + column.nullable()
        + ",\"description\":"
        + quoted(column.description())
        + ",\"rule\":"
        + quoted(column.rule())
        + ",\"defaultValue\":"
        + quoted(column.defaultValue())
        + ",\"generation\":"
        + quoted(column.generation())
        + "}";
  }

  private static String jsonConstraint(Constraint constraint) {
    return "{\"name\":"
        + quoted(constraint.name())
        + ",\"kind\":"
        + quoted(constraint.kind())
        + ",\"columns\":"
        + jsonStringList(constraint.columns())
        + ",\"referencedTable\":"
        + quoted(constraint.referencedTable())
        + ",\"referencedColumns\":"
        + jsonStringList(constraint.referencedColumns())
        + "}";
  }

  private static String jsonStringList(List<String> values) {
    return jsonList(values, CompilerReviewSourceWriter::quoted);
  }

  private static <T> String jsonList(
      List<T> values, java.util.function.Function<T, String> jsonValue) {
    return values.stream().map(jsonValue).collect(Collectors.joining(",", "[", "]"));
  }

  private static <T> String jsonMap(
      Map<String, T> values, java.util.function.Function<T, String> jsonValue) {
    return values.entrySet().stream()
        .sorted(Map.Entry.comparingByKey())
        .map(entry -> quoted(entry.getKey()) + ":" + jsonValue.apply(entry.getValue()))
        .collect(Collectors.joining(",", "{", "}"));
  }

  private static String quoted(String value) {
    return "\"" + jsonEscape(value) + "\"";
  }
}
