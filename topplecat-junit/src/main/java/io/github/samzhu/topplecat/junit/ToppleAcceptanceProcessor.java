package io.github.samzhu.topplecat.junit;

import com.sun.source.tree.AnnotationTree;
import com.sun.source.tree.ExpressionStatementTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.IdentifierTree;
import com.sun.source.tree.LiteralTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.StatementTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.TreePath;
import com.sun.source.util.Trees;
import io.github.samzhu.topplecat.core.ArgumentBinding;
import io.github.samzhu.topplecat.core.CompilerPropertyDescriptor;
import io.github.samzhu.topplecat.core.CompilerScenarioDescriptor;
import io.github.samzhu.topplecat.core.EvidenceSafetyNames;
import io.github.samzhu.topplecat.core.OperationCheckOperator;
import io.github.samzhu.topplecat.core.OperationCheckTemplate;
import io.github.samzhu.topplecat.core.OperationInputBinding;
import io.github.samzhu.topplecat.core.OperationInputLocation;
import io.github.samzhu.topplecat.core.OperationTemplate;
import io.github.samzhu.topplecat.core.ScenarioStage;
import io.github.samzhu.topplecat.core.SourceRef;
import io.github.samzhu.topplecat.core.StepPhase;
import io.github.samzhu.topplecat.core.StepTemplate;
import io.github.samzhu.topplecat.core.StepToken;
import io.github.samzhu.topplecat.core.StepTokenKind;
import io.github.samzhu.topplecat.core.ToppleCatException;
import io.github.samzhu.topplecat.junit.property.PropertyTrials;
import io.github.samzhu.topplecat.junit.property.ToppleProperty;
import java.io.IOException;
import java.io.Writer;
import java.net.URI;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import javax.annotation.processing.AbstractProcessor;
import javax.annotation.processing.ProcessingEnvironment;
import javax.annotation.processing.RoundEnvironment;
import javax.annotation.processing.SupportedAnnotationTypes;
import javax.annotation.processing.SupportedOptions;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.AnnotationMirror;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.RecordComponentElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.VariableElement;
import javax.lang.model.type.ArrayType;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.util.Elements;
import javax.lang.model.util.Types;
import javax.tools.Diagnostic;
import javax.tools.FileObject;
import javax.tools.StandardLocation;

/**
 * Compiler-backed validator and descriptor emitter for the deliberately narrow {@link
 * ToppleAcceptanceTest} orchestration grammar. Java symbol resolution is delegated to javac; this
 * processor never guesses imports, types, overloads, or argument semantics from text.
 */
@SupportedAnnotationTypes({
  "io.github.samzhu.topplecat.junit.ToppleAcceptanceTest",
  "io.github.samzhu.topplecat.junit.property.ToppleProperty",
  "io.github.samzhu.topplecat.junit.SpecTable",
  "io.github.samzhu.topplecat.junit.SpecTable.List",
  "io.github.samzhu.topplecat.junit.SpecTables"
})
@SupportedOptions({"org.gradle.annotation.processing.isolating", CompilerReviewSources.OPTION})
public final class ToppleAcceptanceProcessor extends AbstractProcessor {
  private static final String DESCRIPTOR_DIRECTORY = "META-INF/topplecat/contracts/";
  private static final String INDEX = DESCRIPTOR_DIRECTORY + "index";
  private static final String PROPERTY_DESCRIPTOR_DIRECTORY = "META-INF/topplecat/properties/";
  private static final String PROPERTY_INDEX = PROPERTY_DESCRIPTOR_DIRECTORY + "index";

  private Trees trees;
  private Elements elements;
  private Types types;
  private TypeMirror toppleStage;
  private TypeMirror toppleCase;
  private TypeMirror toppleScenario;
  private TypeMirror propertyTrial;
  private CompilerReviewSourceWriter reviewSources;
  private final Set<String> handledMethods = new LinkedHashSet<>();
  private final Set<String> descriptorFiles = new LinkedHashSet<>();
  private final Set<String> propertyDescriptorFiles = new LinkedHashSet<>();
  private final Set<String> handledSpecTables = new LinkedHashSet<>();
  private final Map<String, Set<String>> sharedTableReferences = new LinkedHashMap<>();
  private boolean wroteIndex;

  /** The processor accepts the JDK 25 source and documentation model. */
  @Override
  public SourceVersion getSupportedSourceVersion() {
    return SourceVersion.RELEASE_25;
  }

  @Override
  public synchronized void init(ProcessingEnvironment environment) {
    super.init(environment);
    trees = Trees.instance(environment);
    elements = environment.getElementUtils();
    types = environment.getTypeUtils();
    toppleStage = typeOf(ToppleStage.class.getCanonicalName());
    toppleCase = typeOf(ToppleCase.class.getCanonicalName());
    toppleScenario = typeOf(ToppleScenario.class.getCanonicalName());
    propertyTrial = typeOf(PropertyTrials.class.getCanonicalName());
    if (Boolean.parseBoolean(environment.getOptions().get(CompilerReviewSources.OPTION))) {
      reviewSources = new CompilerReviewSourceWriter(environment);
    }
  }

  @Override
  public boolean process(Set<? extends TypeElement> annotations, RoundEnvironment round) {
    if (!round.processingOver()) {
      for (Element element : round.getElementsAnnotatedWith(SpecTable.class)) {
        if (element instanceof TypeElement type
            && handledSpecTables.add(elements.getBinaryName(type).toString())) {
          validateSpecTables(type);
        }
      }
      for (Element element : round.getElementsAnnotatedWith(SpecTable.List.class)) {
        if (element instanceof TypeElement type
            && handledSpecTables.add(elements.getBinaryName(type).toString())) {
          validateSpecTables(type);
        }
      }
      for (Element element : round.getElementsAnnotatedWith(SpecTables.class)) {
        if (element instanceof TypeElement type) validateSharedSpecTables(type);
      }
      for (Element element : round.getElementsAnnotatedWith(ToppleAcceptanceTest.class)) {
        if (element.getKind() == ElementKind.METHOD
            && handledMethods.add("scenario:" + methodKey((ExecutableElement) element))) {
          processMethod((ExecutableElement) element);
        }
      }
      for (Element element : round.getElementsAnnotatedWith(ToppleProperty.class)) {
        if (element.getKind() == ElementKind.METHOD
            && handledMethods.add("property:" + methodKey((ExecutableElement) element))) {
          processProperty((ExecutableElement) element);
        }
      }
    } else if (!wroteIndex && !round.errorRaised()) {
      writeIndex();
      if (reviewSources != null) {
        reviewSources.write();
      }
      writeSharedTableReferences();
    }
    return false;
  }

  private void validateSpecTables(TypeElement owner) {
    List<SpecTable> tables = List.of(owner.getAnnotationsByType(SpecTable.class));
    Set<String> tableNames = new LinkedHashSet<>();
    Map<String, Set<String>> columnsByTable = new LinkedHashMap<>();
    for (SpecTable table : tables) {
      if (!structuralName(table.name())) {
        specTableError(owner, "table name must not be blank");
      }
      if (table.title().isBlank()) {
        specTableError(owner, "table title must not be blank");
      }
      if (!tableNames.add(table.name())) {
        specTableError(owner, "duplicate table name '" + table.name() + "'");
      }
      if (table.columns().length == 0) {
        specTableError(owner, "table '" + table.name() + "' must declare at least one column");
      }
      Set<String> columnNames = new LinkedHashSet<>();
      for (SpecColumn column : table.columns()) {
        if (!structuralName(column.name())) {
          specTableError(owner, "column name must not be blank in '" + table.name() + "'");
        }
        if (!columnNames.add(column.name())) {
          specTableError(
              owner, "duplicate column '" + column.name() + "' in table '" + table.name() + "'");
        }
        if (column.type().isBlank()) {
          specTableError(owner, "column '" + column.name() + "' must declare a type");
        }
      }
      columnsByTable.put(table.name(), columnNames);
      Set<String> constraintNames = new LinkedHashSet<>();
      for (SpecConstraint constraint : table.constraints()) {
        if (!structuralName(constraint.name())) {
          specTableError(owner, "constraint name must not be blank in '" + table.name() + "'");
        }
        if (!constraintNames.add(constraint.name())) {
          specTableError(
              owner,
              "duplicate constraint '" + constraint.name() + "' in table '" + table.name() + "'");
        }
        if (constraint.columns().length == 0) {
          specTableError(
              owner, "constraint '" + constraint.name() + "' must name at least one column");
        }
        Set<String> constraintColumns = new LinkedHashSet<>();
        for (String column : constraint.columns()) {
          if (!columnNames.contains(column)) {
            specTableError(
                owner,
                "constraint '" + constraint.name() + "' refers to unknown column '" + column + "'");
          }
          if (!constraintColumns.add(column)) {
            specTableError(
                owner, "constraint '" + constraint.name() + "' repeats column '" + column + "'");
          }
        }
        if (constraint.kind() == SpecConstraint.Kind.FOREIGN_KEY) {
          if (!structuralName(constraint.referencedTable())) {
            specTableError(
                owner, "foreign key '" + constraint.name() + "' must name a referenced table");
          }
          if (constraint.referencedColumns().length != constraint.columns().length) {
            specTableError(
                owner,
                "foreign key '"
                    + constraint.name()
                    + "' must pair each local column with one referenced column");
          }
          for (String column : constraint.referencedColumns()) {
            if (!structuralName(column)) {
              specTableError(
                  owner,
                  "foreign key '" + constraint.name() + "' has a blank referenced column name");
            }
          }
        } else if (!constraint.referencedTable().isEmpty()
            || constraint.referencedColumns().length != 0) {
          specTableError(owner, "only a foreign key may declare referenced table or columns");
        }
      }
    }
    for (SpecTable table : tables) {
      for (SpecConstraint constraint : table.constraints()) {
        if (constraint.kind() == SpecConstraint.Kind.FOREIGN_KEY
            && columnsByTable.containsKey(constraint.referencedTable())) {
          Set<String> targetColumns = columnsByTable.get(constraint.referencedTable());
          for (String column : constraint.referencedColumns()) {
            if (!targetColumns.contains(column)) {
              specTableError(
                  owner,
                  "foreign key '"
                      + constraint.name()
                      + "' refers to unknown column '"
                      + column
                      + "' in table '"
                      + constraint.referencedTable()
                      + "'");
            }
          }
        }
      }
    }
  }

  private static boolean structuralName(String name) {
    return name != null && !name.isBlank();
  }

  private void validateSharedSpecTables(TypeElement owner) {
    AnnotationMirror reference =
        owner.getAnnotationMirrors().stream()
            .filter(mirror ->
                mirror.getAnnotationType().toString().equals(SpecTables.class.getCanonicalName()))
            .findFirst()
            .orElse(null);
    if (reference == null) return;
    List<? extends javax.lang.model.element.AnnotationValue> values =
        elements.getElementValuesWithDefaults(reference).entrySet().stream()
            .filter(entry -> entry.getKey().getSimpleName().contentEquals("value"))
            .flatMap(entry -> ((List<?>) entry.getValue().getValue()).stream())
            .map(value -> (javax.lang.model.element.AnnotationValue) value)
            .toList();
    if (values.isEmpty()) {
      specTablesError(owner, "must reference at least one table class");
      return;
    }
    Set<String> classNames = new LinkedHashSet<>();
    Set<String> tableNames = new LinkedHashSet<>();
    Map<String, SpecTable> definitionsByName = new LinkedHashMap<>();
    for (SpecTable table : owner.getAnnotationsByType(SpecTable.class)) {
      tableNames.add(table.name());
      definitionsByName.putIfAbsent(table.name(), table);
    }
    for (var value : values) {
      if (!(value.getValue() instanceof TypeMirror mirror)
          || !(types.asElement(mirror) instanceof TypeElement tableType)) {
        specTablesError(owner, "contains an unresolved table class");
        continue;
      }
      String binaryName = elements.getBinaryName(tableType).toString();
      if (!classNames.add(binaryName)) {
        specTablesError(owner, "references table class more than once: " + binaryName);
      }
      if (trees.getPath(tableType) == null) {
        specTablesError(owner, "table class must be a project test source: " + binaryName);
      }
      List<SpecTable> definitions = List.of(tableType.getAnnotationsByType(SpecTable.class));
      if (definitions.isEmpty()) {
        specTablesError(owner, "class has no @SpecTable definition: " + binaryName);
      }
      for (SpecTable table : definitions) {
        if (!tableNames.add(table.name())) {
          specTablesError(owner, "duplicate or ambiguous table definition '" + table.name() + "'");
        }
        definitionsByName.putIfAbsent(table.name(), table);
      }
    }
    for (SpecTable table : definitionsByName.values()) {
      for (SpecConstraint constraint : table.constraints()) {
        SpecTable target = definitionsByName.get(constraint.referencedTable());
        if (constraint.kind() != SpecConstraint.Kind.FOREIGN_KEY || target == null) continue;
        Set<String> targetColumns =
            java.util.Arrays.stream(target.columns())
                .map(SpecColumn::name)
                .collect(java.util.stream.Collectors.toSet());
        for (String column : constraint.referencedColumns()) {
          if (!targetColumns.contains(column)) {
            specTablesError(
                owner,
                "foreign key '"
                    + constraint.name()
                    + "' refers to unknown column '"
                    + column
                    + "' in table '"
                    + target.name()
                    + "'");
          }
        }
      }
    }
  }

  private void specTablesError(TypeElement owner, String message) {
    processingEnv
        .getMessager()
        .printMessage(Diagnostic.Kind.ERROR, "ToppleCat @SpecTables: " + message, owner);
  }

  private void specTableError(TypeElement owner, String message) {
    processingEnv
        .getMessager()
        .printMessage(Diagnostic.Kind.ERROR, "ToppleCat @SpecTable: " + message, owner);
  }

  private void processProperty(ExecutableElement method) {
    TreePath methodPath = trees.getPath(method);
    MethodTree methodTree = methodPath == null ? null : (MethodTree) trees.getTree(method);
    if (methodPath == null || methodTree == null) {
      return;
    }
    String acId = annotationValue(method, ToppleProperty.class.getCanonicalName(), "value");
    int tries = annotationInt(method, "tries");
    int maxDiscards = annotationInt(method, "maxDiscards");
    int maxShrinks = annotationInt(method, "maxShrinks");
    if (acId == null
        || acId.isBlank()
        || !literalPropertyAcId(methodTree)
        || method.getReturnType().getKind() != TypeKind.VOID
        || method.getParameters().size() != 1
        || !isAssignable(method.getParameters().getFirst().asType(), propertyTrial)
        || tries < 1
        || tries > 100_000
        || maxDiscards < 0
        || maxShrinks < 0) {
      propertyError(
          acId == null ? "unknown" : acId,
          methodPath,
          methodTree,
          "a Property must use a literal AC id, return void, declare exactly one PropertyTrials"
              + " parameter, and use valid limits",
          "Use @ToppleProperty(\"AC-...\") void method(PropertyTrials trial) with tries 1..100000"
              + " and non-negative limits.");
      return;
    }
    TypeElement owner = (TypeElement) method.getEnclosingElement();
    CompilerPropertyDescriptor output =
        new CompilerPropertyDescriptor(
            CompilerPropertyDescriptor.SCHEMA_VERSION,
            acId,
            title(method),
            elements.getBinaryName(owner).toString(),
            method.getSimpleName().toString(),
            methodDescriptor(method),
            sourceRef(methodPath, methodTree),
            tries,
            maxDiscards,
            maxShrinks,
            sourceDigest(methodPath, methodTree));
    writePropertyDescriptor(output);
    if (reviewSources != null) {
      reviewSources.addMethod(output.methodIdentity(), method);
    }
  }

  private void processMethod(ExecutableElement method) {
    TreePath methodPath = trees.getPath(method);
    MethodTree methodTree = methodPath == null ? null : (MethodTree) trees.getTree(method);
    if (methodPath == null || methodTree == null || methodTree.getBody() == null) {
      return;
    }
    String acId = annotationValue(method, ToppleAcceptanceTest.class.getCanonicalName(), "value");
    boolean valid = true;
    if (acId == null || acId.isBlank()) {
      error(
          "unknown",
          methodPath,
          methodTree,
          "an explicit AC id is required",
          "Use @ToppleAcceptanceTest(\"AC-...\") on this acceptance method.");
      return;
    }
    ScenarioParameters scenarioParameters =
        scenarioParameters(acId, methodPath, methodTree, method);
    if (scenarioParameters == null) {
      return;
    }
    List<StepTemplate> steps = new ArrayList<>();
    NewScenarioState newScenarioState = new NewScenarioState();
    for (StatementTree statement : methodTree.getBody().getStatements()) {
      TreePath statementPath = new TreePath(methodPath, statement);
      StepTemplate step =
          parseNewScenarioStatement(
              acId, method, scenarioParameters, newScenarioState, statementPath, statement);
      if (step == null) {
        valid = false;
      } else {
        steps.add(step);
      }
    }
    if (valid) {
      valid = validateOperationReferences(acId, methodPath, methodTree, steps, newScenarioState);
    }
    if (valid && newScenarioState.invalidCallSelection() != null) {
      valid = false;
      error(
          acId,
          methodPath,
          methodTree,
          "operation declaration selects missing call " + newScenarioState.invalidCallSelection(),
          "Use an onCall value between 1 and the number of matching Scenario Steps.");
    }
    if (steps.isEmpty() && valid) {
      error(
          acId,
          methodPath,
          methodTree,
          "an acceptance method must contain compiler-described Scenario Steps",
          "Call scenario.given|when|then|and(stage).step(...) directly.");
      valid = false;
    }
    if (!valid) {
      return;
    }
    TypeElement owner = (TypeElement) method.getEnclosingElement();
    String ownerBinary = elements.getBinaryName(owner).toString();
    collectSharedTableReferences(ownerBinary, owner);
    String descriptor = methodDescriptor(method);
    String scenarioId = acId + "|" + ownerBinary + "#" + method.getSimpleName() + descriptor;
    CompilerScenarioDescriptor output =
        new CompilerScenarioDescriptor(
            CompilerScenarioDescriptor.SCHEMA_VERSION,
            acId,
            title(method),
            scenarioId,
            ownerBinary,
            method.getSimpleName().toString(),
            descriptor,
            sourceRef(methodPath, methodTree),
            steps,
            scenarioParameters.scenarioParameterIndex(),
            scenarioParameters.stageParameters());
    writeDescriptor(output);
    if (reviewSources != null) {
      String classTitle = annotationValue(owner, "org.junit.jupiter.api.DisplayName", "value");
      reviewSources.addClass(
          ownerBinary,
          owner,
          classTitle == null || classTitle.isBlank()
              ? owner.getSimpleName().toString()
              : classTitle);
      reviewSources.addMethod(ownerBinary + "#" + method.getSimpleName() + descriptor, method);
    }
  }

  private void collectSharedTableReferences(String ownerBinary, TypeElement owner) {
    for (AnnotationMirror mirror : owner.getAnnotationMirrors()) {
      if (!mirror.getAnnotationType().toString().equals(SpecTables.class.getCanonicalName()))
        continue;
      for (var entry : elements.getElementValuesWithDefaults(mirror).entrySet()) {
        if (!entry.getKey().getSimpleName().contentEquals("value")) continue;
        for (Object raw : (List<?>) entry.getValue().getValue()) {
          if (raw instanceof javax.lang.model.element.AnnotationValue value
              && value.getValue() instanceof TypeMirror type
              && types.asElement(type) instanceof TypeElement table) {
            sharedTableReferences
                .computeIfAbsent(ownerBinary, ignored -> new LinkedHashSet<>())
                .add(elements.getBinaryName(table).toString());
          }
        }
      }
    }
  }

  private void writeSharedTableReferences() {
    try (Writer writer =
        processingEnv
            .getFiler()
            .createResource(
                StandardLocation.CLASS_OUTPUT, "", CompilerSharedTableReferences.RESOURCE)
            .openWriter()) {
      writer.write("{\"references\":{");
      boolean firstOwner = true;
      for (var entry : new java.util.TreeMap<>(sharedTableReferences).entrySet()) {
        if (!firstOwner) writer.write(",");
        firstOwner = false;
        writer.write("\"" + jsonEscape(entry.getKey()) + "\":[");
        boolean firstTable = true;
        for (String table : entry.getValue().stream().sorted().toList()) {
          if (!firstTable) writer.write(",");
          firstTable = false;
          writer.write("\"" + jsonEscape(table) + "\"");
        }
        writer.write("]");
      }
      writer.write("}}\n");
    } catch (IOException exception) {
      processingEnv
          .getMessager()
          .printMessage(
              Diagnostic.Kind.ERROR,
              "ToppleCat could not write shared table references: " + exception.getMessage());
    }
  }

  private ScenarioParameters scenarioParameters(
      String acId, TreePath methodPath, MethodTree methodTree, ExecutableElement method) {
    List<? extends VariableElement> parameters = method.getParameters();
    boolean valid = true;
    if (parameters.isEmpty() || !sameErasure(parameters.getFirst().asType(), toppleCase)) {
      error(
          acId,
          methodPath,
          methodTree,
          "ToppleCase must be the first parameter of an acceptance method",
          "Declare ToppleCase first, ToppleScenario second, then one or more concrete Stages.");
      valid = false;
    }
    List<Integer> scenarioPositions = new ArrayList<>();
    for (int index = 0; index < parameters.size(); index++) {
      if (sameErasure(parameters.get(index).asType(), toppleScenario)) {
        scenarioPositions.add(index);
      }
    }
    if (scenarioPositions.size() != 1 || scenarioPositions.getFirst() != 1) {
      error(
          acId,
          methodPath,
          methodTree,
          "ToppleScenario must be the one non-generic second parameter",
          "Declare exactly one ToppleScenario immediately after ToppleCase.");
      valid = false;
    }

    List<StageParameter> stages = new ArrayList<>();
    Set<String> stageTypes = new LinkedHashSet<>();
    for (int index = 2; index < parameters.size(); index++) {
      VariableElement parameter = parameters.get(index);
      TypeElement stageType = stageType(parameter.asType());
      if (stageType == null || !isAssignable(parameter.asType(), toppleStage)) {
        error(
            acId,
            methodPath,
            methodTree,
            "only concrete ToppleStage parameters may follow ToppleScenario",
            "Move non-Stage parameters before the method or keep orchestration inside a Stage.");
        valid = false;
        continue;
      }
      if (!validateStageParameter(acId, methodPath, methodTree, stageType)) {
        valid = false;
        continue;
      }
      String binaryName = elements.getBinaryName(stageType).toString();
      if (!stageTypes.add(binaryName)) {
        error(
            acId,
            methodPath,
            methodTree,
            "a concrete Stage type may appear only once in one Scenario",
            "Use one coordinating Stage or distinct role-specific Stage types.");
        valid = false;
        continue;
      }
      stages.add(new StageParameter(parameter, stageType, index, binaryName));
    }
    if (stages.isEmpty()) {
      error(
          acId,
          methodPath,
          methodTree,
          "a new Scenario requires one or more concrete Stage parameters",
          "Declare a proxyable ToppleStage parameter after ToppleScenario.");
      valid = false;
    }
    if (!valid) {
      return null;
    }
    return new ScenarioParameters(
        parameters.get(1),
        List.copyOf(stages),
        1,
        stages.stream()
            .map(stage -> new ScenarioStage(stage.index(), stage.binaryName()))
            .toList());
  }

  private TypeElement stageType(TypeMirror type) {
    if (!(type instanceof DeclaredType declared) || !declared.getTypeArguments().isEmpty()) {
      return null;
    }
    return declared.asElement() instanceof TypeElement stage ? stage : null;
  }

  private boolean validateStageParameter(
      String acId, TreePath path, MethodTree methodTree, TypeElement stageType) {
    boolean valid = true;
    if (stageType.getKind() != ElementKind.CLASS
        || stageType.getModifiers().contains(Modifier.ABSTRACT)
        || stageType.getModifiers().contains(Modifier.FINAL)
        || stageType.getModifiers().contains(Modifier.SEALED)
        || stageType.getModifiers().contains(Modifier.PRIVATE)) {
      error(
          acId,
          path,
          methodTree,
          "a Scenario Stage must be a non-final concrete proxyable class",
          "Use a non-private, non-final ToppleStage class with an accessible no-argument"
              + " constructor.");
      valid = false;
    }
    Element enclosing = stageType.getEnclosingElement();
    if (enclosing instanceof TypeElement && !stageType.getModifiers().contains(Modifier.STATIC)) {
      error(
          acId,
          path,
          methodTree,
          "a nested Scenario Stage must be static",
          "Declare the Stage as a top-level class or static nested class.");
      valid = false;
    }
    if (enclosing instanceof ExecutableElement || stageType.getSimpleName().length() == 0) {
      error(
          acId,
          path,
          methodTree,
          "local and anonymous Stage types are not supported",
          "Declare a top-level or static nested concrete Stage class.");
      valid = false;
    }
    List<ExecutableElement> constructors =
        stageType.getEnclosedElements().stream()
            .filter(element -> element.getKind() == ElementKind.CONSTRUCTOR)
            .map(ExecutableElement.class::cast)
            .toList();
    boolean hasAccessibleNoArgConstructor =
        constructors.isEmpty()
            ? !stageType.getModifiers().contains(Modifier.PRIVATE)
            : constructors.stream()
                .anyMatch(constructor ->
                    constructor.getParameters().isEmpty()
                        && !constructor.getModifiers().contains(Modifier.PRIVATE));
    if (!hasAccessibleNoArgConstructor) {
      error(
          acId,
          path,
          methodTree,
          "a Scenario Stage requires an accessible no-argument constructor",
          "Add a non-private no-argument constructor to the concrete Stage.");
      valid = false;
    }
    return valid;
  }

  private StepTemplate parseNewScenarioStatement(
      String acId,
      ExecutableElement canonicalMethod,
      ScenarioParameters parameters,
      NewScenarioState state,
      TreePath statementPath,
      StatementTree statement) {
    if (!(statement instanceof ExpressionStatementTree expressionStatement)
        || !(expressionStatement.getExpression() instanceof MethodInvocationTree invocation)
        || !(invocation.getMethodSelect() instanceof MemberSelectTree stepSelect)
        || !(stepSelect.getExpression() instanceof MethodInvocationTree selectorInvocation)
        || !(selectorInvocation.getMethodSelect() instanceof MemberSelectTree selectorSelect)) {
      error(
          acId,
          statementPath,
          statement,
          "a new Scenario statement must be scenario.given|when|then|and(stage).step_method(...)",
          "Use one direct phase selector, one declared Stage parameter, and one void Step call.");
      return null;
    }
    TreePath invocationPath = new TreePath(statementPath, invocation);
    TreePath stepSelectPath = new TreePath(invocationPath, stepSelect);
    TreePath selectorInvocationPath = new TreePath(stepSelectPath, selectorInvocation);
    TreePath selectorSelectPath = new TreePath(selectorInvocationPath, selectorSelect);
    Element scenario =
        trees.getElement(new TreePath(selectorSelectPath, selectorSelect.getExpression()));
    if (!parameters.scenarioParameter().equals(scenario)) {
      error(
          acId,
          statementPath,
          selectorSelect.getExpression(),
          "the phase selector must be invoked on this method's ToppleScenario parameter",
          "Use the declared ToppleScenario parameter directly; do not use an alias, field, or"
              + " helper.");
      return null;
    }
    StepPhase phase = phaseSelector(selectorSelect.getIdentifier().toString());
    if (phase == null) {
      error(
          acId,
          statementPath,
          selectorSelect,
          "a Scenario selector must be given, when, then, or and",
          "Use scenario.given(stage), scenario.when(stage), scenario.then(stage), or"
              + " scenario.and(stage).");
      return null;
    }
    if (selectorInvocation.getArguments().size() != 1
        || !(trees.getElement(
                new TreePath(selectorInvocationPath, selectorInvocation.getArguments().getFirst()))
            instanceof VariableElement stageParameter)) {
      error(
          acId,
          statementPath,
          selectorInvocation,
          "a Scenario selector requires one declared concrete Stage parameter",
          "Pass one of this acceptance method's trailing Stage parameters directly.");
      return null;
    }
    StageParameter stage = parameters.stage(stageParameter);
    if (stage == null) {
      error(
          acId,
          statementPath,
          selectorInvocation,
          "the selected Stage must be declared by this acceptance method",
          "Pass the exact trailing Stage parameter, not a field, local, new instance, or helper"
              + " result.");
      return null;
    }
    if (!state.accept(acId, statementPath, selectorInvocation, phase)) {
      return null;
    }
    Element resolved = trees.getElement(stepSelectPath);
    if (!(resolved instanceof ExecutableElement stepMethod)) {
      return null;
    }
    if (!stepMethod.getEnclosingElement().equals(stage.type())) {
      error(
          acId,
          statementPath,
          stepSelect,
          "a visible Step must be declared directly on the concrete Stage parameter type",
          "Declare the Step on the concrete Stage or override it there before selecting it.");
      return null;
    }
    if (!validateNewStepDefinition(acId, statementPath, stepMethod)) {
      return null;
    }
    if (stepMethod.getParameters().size() != invocation.getArguments().size()) {
      return null;
    }
    NewArguments arguments =
        newArguments(acId, invocationPath, invocation, canonicalMethod, stepMethod);
    if (arguments == null) {
      return null;
    }
    List<StepToken> tokens =
        newTokens(acId, statementPath, invocation, stepMethod, phase, arguments);
    if (tokens == null) {
      return null;
    }
    String stepId =
        stage.binaryName() + "#" + stepMethod.getSimpleName() + methodDescriptor(stepMethod);
    if (reviewSources != null) {
      reviewSources.addMethod(stepId, stepMethod);
    }
    OperationDeclarations declarations =
        operationDeclarations(acId, statementPath, stepMethod, state, stepId, arguments);
    if (declarations == null) {
      return null;
    }
    return new StepTemplate(
        stepId,
        phase,
        tokens,
        arguments.bindings(),
        sourceRef(statementPath, invocation),
        stage.binaryName(),
        declarations.operations(),
        declarations.checks());
  }

  private boolean validateNewStepDefinition(
      String acId, TreePath statementPath, ExecutableElement stepMethod) {
    if (stepMethod.getReturnType().getKind() != TypeKind.VOID
        || stepMethod.getModifiers().contains(Modifier.PRIVATE)
        || stepMethod.getModifiers().contains(Modifier.STATIC)
        || stepMethod.getModifiers().contains(Modifier.FINAL)
        || stepMethod.getModifiers().contains(Modifier.ABSTRACT)) {
      error(
          acId,
          statementPath,
          statementPath.getLeaf(),
          "a new Scenario Step must be a non-private, non-static, non-final void method",
          "Use an overridable void method declared directly on the concrete Stage.");
      return false;
    }
    return true;
  }

  private OperationDeclarations operationDeclarations(
      String acId,
      TreePath statementPath,
      ExecutableElement stepMethod,
      NewScenarioState state,
      String stepId,
      NewArguments arguments) {
    int call = state.nextCall(stepId);
    state.registerSource(stepId, trees.getPath(stepMethod));
    List<Operation> declarations = List.of(stepMethod.getAnnotationsByType(Operation.class));
    List<Operation> selected =
        declarations.stream().filter(operation -> selectsCall(operation.onCall(), call)).toList();
    if (!validateOperationSelection(
        acId, statementPath, stepMethod, stepId, state, call, declarations, selected)) {
      return null;
    }
    List<OperationTemplate> operations =
        operationTemplates(acId, statementPath, stepMethod, call, selected, arguments);
    if (operations == null) {
      return null;
    }
    List<OperationCheckTemplate> checks =
        checkTemplates(acId, statementPath, stepMethod, stepId, state, call);
    if (checks == null
        || !validateInputOperationReferences(acId, statementPath, stepMethod, declarations)) {
      return null;
    }
    return new OperationDeclarations(operations, checks);
  }

  private boolean validateOperationSelection(
      String acId,
      TreePath statementPath,
      ExecutableElement stepMethod,
      String stepId,
      NewScenarioState state,
      int call,
      List<Operation> declarations,
      List<Operation> selected) {
    for (Operation operation : declarations) {
      state.trackCallSelection(stepId, operation.onCall());
      if (operation.onCall() < 0) {
        error(
            acId,
            statementPath,
            statementPath.getLeaf(),
            "operation onCall must not be negative",
            "Use 0 or a 1-based call number.");
        return false;
      }
      if (call > 1 && operation.onCall() == 0) {
        error(
            acId,
            statementPath,
            statementPath.getLeaf(),
            "repeated Step calls require explicit operation onCall values",
            "Select each call with its 1-based onCall value.");
        return false;
      }
    }
    for (VariableElement parameter : stepMethod.getParameters()) {
      for (OperationInput binding : parameter.getAnnotationsByType(OperationInput.class)) {
        state.trackCallSelection(stepId, binding.onCall());
        if (binding.onCall() < 0) {
          error(
              acId,
              statementPath,
              statementPath.getLeaf(),
              "operation input " + binding.name() + " has negative onCall",
              "Use 0 or a 1-based call number.");
          return false;
        }
        if (!selectsCall(binding.onCall(), call)) {
          continue;
        }
        boolean selectedTarget =
            binding.operation().isEmpty()
                ? selected.size() == 1
                : selected.stream()
                    .anyMatch(operation -> operation.id().equals(binding.operation()));
        if (!selectedTarget) {
          error(
              acId,
              statementPath,
              statementPath.getLeaf(),
              "operation input "
                  + binding.name()
                  + " has a missing or ambiguous operation reference",
              "Name the operation selected for this Step call.");
          return false;
        }
      }
    }
    return true;
  }

  private List<OperationTemplate> operationTemplates(
      String acId,
      TreePath statementPath,
      ExecutableElement stepMethod,
      int call,
      List<Operation> selected,
      NewArguments arguments) {
    List<OperationTemplate> operations = new ArrayList<>();
    for (Operation operation : selected) {
      if (operation.id().isBlank()
          || operation.target().isBlank()
          || operation.method().isBlank()) {
        error(
            acId,
            statementPath,
            statementPath.getLeaf(),
            "operation id, target, and method must not be blank",
            "Declare the operation receiver and action explicitly.");
        return null;
      }
      if (!operation.uri().isEmpty() && !operation.uriFrom().isEmpty()) {
        error(
            acId,
            statementPath,
            statementPath.getLeaf(),
            "operation " + operation.id() + " cannot declare both uri and uriFrom",
            "Choose a literal URI or a prior Location source.");
        return null;
      }
      if (EvidenceSafetyNames.hasSensitiveUriCredential(operation.uri())) {
        error(
            acId,
            statementPath,
            statementPath.getLeaf(),
            "operation " + operation.id() + " URI contains credential values",
            "Use a URI without credential values and declare whether the credential is present.");
        return null;
      }
      List<OperationInputBinding> inputs =
          operationInputs(acId, statementPath, stepMethod, call, operation, arguments);
      if (inputs == null) {
        return null;
      }
      List<String> expected = List.of(operation.expected());
      Set<String> expectedKeys = new LinkedHashSet<>();
      for (String key : expected) {
        if (!expectedKeys.add(key)) {
          error(
              acId,
              statementPath,
              statementPath.getLeaf(),
              "operation " + operation.id() + " repeats expected key " + key,
              "Declare each expected key once.");
          return null;
        }
      }
      try {
        operations.add(
            new OperationTemplate(
                operation.id(),
                operation.target(),
                operation.method(),
                operation.uri(),
                operation.uriFrom(),
                operation.contentType(),
                expected,
                inputs));
      } catch (ToppleCatException exception) {
        error(
            acId,
            statementPath,
            statementPath.getLeaf(),
            "operation " + operation.id() + " has invalid metadata",
            "Correct the operation declaration.");
        return null;
      }
    }
    return List.copyOf(operations);
  }

  private List<OperationInputBinding> operationInputs(
      String acId,
      TreePath statementPath,
      ExecutableElement stepMethod,
      int call,
      Operation operation,
      NewArguments arguments) {
    List<OperationInputBinding> inputs = new ArrayList<>();
    Set<String> names = new LinkedHashSet<>();
    for (int parameterIndex = 0;
        parameterIndex < stepMethod.getParameters().size();
        parameterIndex++) {
      VariableElement parameter = stepMethod.getParameters().get(parameterIndex);
      for (OperationInput binding : parameter.getAnnotationsByType(OperationInput.class)) {
        if (!selectsCall(binding.onCall(), call)
            || (!binding.operation().isEmpty() && !binding.operation().equals(operation.id()))) {
          continue;
        }
        if (binding.name().isBlank()) {
          error(
              acId,
              statementPath,
              statementPath.getLeaf(),
              "operation " + operation.id() + " has an invalid input binding",
              "Use a nonblank input name and a nonnegative onCall.");
          return null;
        }
        ArgumentPath argument = arguments.incoming().get(parameter.getSimpleName().toString());
        if (argument == null || !argument.pointer().startsWith("/inputs/")) {
          error(
              acId,
              statementPath,
              statementPath.getLeaf(),
              "operation "
                  + operation.id()
                  + " input "
                  + binding.name()
                  + " is not bound to a case input",
              "Pass a ToppleCase input value to this Step parameter.");
          return null;
        }
        if (!names.add(binding.name())) {
          error(
              acId,
              statementPath,
              statementPath.getLeaf(),
              "operation " + operation.id() + " repeats input name " + binding.name(),
              "Give each operation input a unique name.");
          return null;
        }
        OperationInputLocation location = inputLocation(binding.in());
        String pointer =
            "/operations/"
                + operation.id()
                + "/"
                + location.name().toLowerCase(Locale.ROOT)
                + "/"
                + binding.name();
        if (EvidenceSafetyNames.isSensitiveKey(binding.name(), pointer)) {
          error(
              acId,
              statementPath,
              statementPath.getLeaf(),
              "operation " + operation.id() + " declares a credential input binding",
              "Declare whether the credential is present without binding its value.");
          return null;
        }
        inputs.add(
            new OperationInputBinding(
                binding.name(), location, parameterIndex, argument.pointer()));
      }
    }
    return List.copyOf(inputs);
  }

  private List<OperationCheckTemplate> checkTemplates(
      String acId,
      TreePath statementPath,
      ExecutableElement stepMethod,
      String stepId,
      NewScenarioState state,
      int call) {
    List<OperationCheckTemplate> checks = new ArrayList<>();
    for (OperationCheck check : stepMethod.getAnnotationsByType(OperationCheck.class)) {
      state.trackCallSelection(stepId, check.onCall());
      if (check.onCall() < 0) {
        error(
            acId,
            statementPath,
            statementPath.getLeaf(),
            "operation check " + check.operation() + " has negative onCall",
            "Use 0 or a 1-based call number.");
        return null;
      }
      if (call > 1 && check.onCall() == 0) {
        error(
            acId,
            statementPath,
            statementPath.getLeaf(),
            "repeated Step calls require explicit operation check onCall values",
            "Select each check with its 1-based call number.");
        return null;
      }
      if (!selectsCall(check.onCall(), call)) {
        continue;
      }
      try {
        checks.add(
            new OperationCheckTemplate(
                check.operation(),
                check.field(),
                checkOperator(check.operator()),
                check.otherOperation(),
                check.otherField(),
                check.otherInput(),
                check.pattern(),
                check.patternInput(),
                check.flags(),
                check.negated()));
      } catch (ToppleCatException exception) {
        error(
            acId,
            statementPath,
            statementPath.getLeaf(),
            "operation check " + check.operation() + " is invalid: " + exception.getMessage(),
            "Check the declared fields for the selected operator.");
        return null;
      }
    }
    return List.copyOf(checks);
  }

  private boolean validateInputOperationReferences(
      String acId,
      TreePath statementPath,
      ExecutableElement stepMethod,
      List<Operation> declarations) {
    for (VariableElement parameter : stepMethod.getParameters()) {
      for (OperationInput binding : parameter.getAnnotationsByType(OperationInput.class)) {
        if (!binding.operation().isEmpty()
            && declarations.stream()
                .noneMatch(operation -> operation.id().equals(binding.operation()))) {
          error(
              acId,
              statementPath,
              statementPath.getLeaf(),
              "operation input references undeclared operation " + binding.operation(),
              "Name an operation declared on this Step.");
          return false;
        }
      }
    }
    return true;
  }

  private static OperationInputLocation inputLocation(OperationInput.In location) {
    return switch (location) {
      case FORM -> OperationInputLocation.FORM;
      case QUERY -> OperationInputLocation.QUERY;
      case HEADER -> OperationInputLocation.HEADER;
      case BODY -> OperationInputLocation.BODY;
      case PATH -> OperationInputLocation.PATH;
      case ARGUMENT -> OperationInputLocation.ARGUMENT;
    };
  }

  private static OperationCheckOperator checkOperator(OperationCheck.Operator operator) {
    return switch (operator) {
      case EQUAL -> OperationCheckOperator.EQUAL;
      case NON_BLANK -> OperationCheckOperator.NON_BLANK;
      case MATCHES -> OperationCheckOperator.MATCHES;
      case FIND -> OperationCheckOperator.FIND;
      case LOOKING_AT -> OperationCheckOperator.LOOKING_AT;
    };
  }

  private boolean validateOperationReferences(
      String acId,
      TreePath methodPath,
      MethodTree methodTree,
      List<StepTemplate> steps,
      NewScenarioState state) {
    OperationIndex index = indexOperations(acId, methodPath, methodTree, steps, state);
    return index != null
        && validateOrderedReferences(acId, methodPath, methodTree, steps, state, index);
  }

  private OperationIndex indexOperations(
      String acId,
      TreePath methodPath,
      MethodTree methodTree,
      List<StepTemplate> steps,
      NewScenarioState state) {
    Map<String, OperationSite> operations = new LinkedHashMap<>();
    Map<String, OperationSite> expectedOwners = new LinkedHashMap<>();
    Map<String, Map<String, OperationInputBinding>> inputsByOperation = new LinkedHashMap<>();
    for (int stepIndex = 0; stepIndex < steps.size(); stepIndex++) {
      StepTemplate step = steps.get(stepIndex);
      for (int operationIndex = 0; operationIndex < step.operations().size(); operationIndex++) {
        OperationTemplate operation = step.operations().get(operationIndex);
        OperationSite site = new OperationSite(step, stepIndex, operationIndex);
        OperationSite prior = operations.putIfAbsent(operation.id(), site);
        if (prior != null) {
          sourceError(
              acId,
              state,
              step.stepId(),
              methodPath,
              methodTree,
              "duplicate operation id "
                  + operation.id()
                  + "; first occurrence is at "
                  + siteDescription(prior.step())
                  + " and duplicate occurrence is at "
                  + siteDescription(step),
              "Use one stable operation id per Acceptance Condition.");
          return null;
        }
        Map<String, OperationInputBinding> namedInputs = new LinkedHashMap<>();
        for (OperationInputBinding input : operation.inputs()) {
          namedInputs.put(input.name(), input);
        }
        inputsByOperation.put(operation.id(), namedInputs);
        for (String key : operation.expected()) {
          OperationSite keyOwner = expectedOwners.putIfAbsent(key, site);
          if (keyOwner != null) {
            sourceError(
                acId,
                state,
                step.stepId(),
                methodPath,
                methodTree,
                "expected key "
                    + key
                    + " is bound by both "
                    + siteDescription(keyOwner.step())
                    + " and "
                    + siteDescription(step),
                "Bind each expected key to one operation.");
            return null;
          }
        }
      }
    }
    return new OperationIndex(operations, inputsByOperation);
  }

  private boolean validateOrderedReferences(
      String acId,
      TreePath methodPath,
      MethodTree methodTree,
      List<StepTemplate> steps,
      NewScenarioState state,
      OperationIndex index) {
    for (int stepIndex = 0; stepIndex < steps.size(); stepIndex++) {
      StepTemplate step = steps.get(stepIndex);
      if (!validateLocationReferences(
          acId, methodPath, methodTree, step, stepIndex, state, index.operations())) {
        return false;
      }
      if (!validateCheckReferences(acId, methodPath, methodTree, step, stepIndex, state, index)) {
        return false;
      }
    }
    return true;
  }

  private boolean validateLocationReferences(
      String acId,
      TreePath methodPath,
      MethodTree methodTree,
      StepTemplate step,
      int stepIndex,
      NewScenarioState state,
      Map<String, OperationSite> operations) {
    for (int operationIndex = 0; operationIndex < step.operations().size(); operationIndex++) {
      OperationTemplate operation = step.operations().get(operationIndex);
      if (operation.uriFrom().isEmpty()) {
        continue;
      }
      OperationSite locationSource = operations.get(operation.uriFrom());
      if (locationSource == null) {
        sourceError(
            acId,
            state,
            step.stepId(),
            methodPath,
            methodTree,
            "operation "
                + operation.id()
                + " references undeclared Location operation "
                + operation.uriFrom(),
            "Reference an earlier operation declared in this Acceptance Condition.");
        return false;
      }
      boolean priorOperation =
          locationSource.stepIndex() < stepIndex
              || (locationSource.stepIndex() == stepIndex
                  && locationSource.operationIndex() < operationIndex);
      if (!priorOperation) {
        sourceError(
            acId,
            state,
            step.stepId(),
            methodPath,
            methodTree,
            "operation "
                + operation.id()
                + " references later Location operation "
                + operation.uriFrom()
                + " at "
                + siteDescription(locationSource.step()),
            "Reference a previously declared operation.");
        return false;
      }
    }
    return true;
  }

  private boolean validateCheckReferences(
      String acId,
      TreePath methodPath,
      MethodTree methodTree,
      StepTemplate step,
      int stepIndex,
      NewScenarioState state,
      OperationIndex index) {
    for (OperationCheckTemplate check : step.checks()) {
      OperationSite actual = index.operations().get(check.operation());
      if (actual == null || actual.stepIndex() > stepIndex) {
        sourceError(
            acId,
            state,
            step.stepId(),
            methodPath,
            methodTree,
            "operation check references missing or later operation "
                + check.operation()
                + locationDescription(actual),
            "Reference an operation declared in this or an earlier Step.");
        return false;
      }
      if (check.otherOperation().isEmpty()) {
        continue;
      }
      OperationSite operand = index.operations().get(check.otherOperation());
      if (operand == null || operand.stepIndex() > stepIndex) {
        sourceError(
            acId,
            state,
            step.stepId(),
            methodPath,
            methodTree,
            "operation check "
                + check.operation()
                + " references missing or later operand operation "
                + check.otherOperation()
                + locationDescription(operand),
            "Reference an operation declared in this or an earlier Step.");
        return false;
      }
      if (!check.otherInput().isEmpty()
          && !index
              .inputsByOperation()
              .get(check.otherOperation())
              .containsKey(check.otherInput())) {
        sourceError(
            acId,
            state,
            step.stepId(),
            methodPath,
            methodTree,
            "operation check "
                + check.operation()
                + " references missing input "
                + check.otherInput()
                + " on operation "
                + check.otherOperation()
                + " declared at "
                + siteDescription(operand.step()),
            "Bind that name to the operand operation with @OperationInput.");
        return false;
      }
    }
    return true;
  }

  private static String locationDescription(OperationSite site) {
    return site == null ? "" : " declared at " + siteDescription(site.step());
  }

  private static String siteDescription(StepTemplate step) {
    SourceRef source = step.sourceRef();
    return source.file() + ":" + source.line() + ":" + source.column();
  }

  private void sourceError(
      String acId,
      NewScenarioState state,
      String stepId,
      TreePath fallbackPath,
      Tree fallbackTree,
      String rule,
      String repair) {
    TreePath sourcePath = state.source(stepId);
    if (sourcePath == null) {
      error(acId, fallbackPath, fallbackTree, rule, repair);
    } else {
      error(acId, sourcePath, sourcePath.getLeaf(), rule, repair);
    }
  }

  private static boolean selectsCall(int declaredCall, int actualCall) {
    return declaredCall == 0 || declaredCall == actualCall;
  }

  private NewArguments newArguments(
      String acId,
      TreePath invocationPath,
      MethodInvocationTree invocation,
      ExecutableElement canonicalMethod,
      ExecutableElement stepMethod) {
    Map<String, ArgumentPath> incoming = new LinkedHashMap<>();
    Map<String, TypeMirror> parameterTypes = new LinkedHashMap<>();
    for (int index = 0; index < stepMethod.getParameters().size(); index++) {
      VariableElement parameter = stepMethod.getParameters().get(index);
      ExpressionTree argument = invocation.getArguments().get(index);
      if (sameErasure(parameter.asType(), toppleCase)) {
        if (!(trees.getElement(new TreePath(invocationPath, argument))
                instanceof VariableElement supplied)
            || !canonicalMethod.getParameters().contains(supplied)
            || !sameErasure(supplied.asType(), toppleCase)) {
          error(
              acId,
              invocationPath,
              argument,
              "a ToppleCase Step parameter must receive this acceptance method's ToppleCase",
              "Pass the first ToppleCase parameter directly.");
          return null;
        }
        continue;
      }
      ArgumentPath path = canonicalArgument(acId, invocationPath, argument, canonicalMethod);
      if (path == null) {
        return null;
      }
      incoming.put(parameter.getSimpleName().toString(), path);
      parameterTypes.put(parameter.getSimpleName().toString(), parameter.asType());
    }
    return new NewArguments(incoming, parameterTypes, new ArrayList<>());
  }

  private List<StepToken> newTokens(
      String acId,
      TreePath statementPath,
      MethodInvocationTree invocation,
      ExecutableElement method,
      StepPhase phase,
      NewArguments arguments) {
    String template = annotationValue(method, As.class.getCanonicalName(), "value");
    if (template == null || template.isBlank()) {
      arguments
          .incoming()
          .forEach(
              (name, path) -> arguments.bindings().add(binding(arguments.bindings().size(), path)));
      List<StepToken> result = new ArrayList<>();
      result.add(new StepToken(StepTokenKind.PHASE, phase.name()));
      result.add(new StepToken(StepTokenKind.LITERAL, words(method.getSimpleName().toString())));
      for (int index = 0; index < arguments.bindings().size(); index++) {
        addLiteral(result, index == 0 ? " " : ", ");
        result.add(new StepToken(StepTokenKind.ARGUMENT, Integer.toString(index)));
      }
      return List.copyOf(result);
    }
    if (template.matches(".*\\{\\d+}.*")) {
      error(
          acId,
          statementPath,
          invocation,
          "positional @As placeholders are not supported in new Scenario authoring",
          "Use a named method parameter or property path such as {cart.customerId}.");
      return null;
    }
    List<StepToken> result = new ArrayList<>();
    result.add(new StepToken(StepTokenKind.PHASE, phase.name()));
    int cursor = 0;
    while (cursor < template.length()) {
      int opening = template.indexOf('{', cursor);
      if (opening < 0) {
        addLiteral(result, template.substring(cursor));
        break;
      }
      addLiteral(result, template.substring(cursor, opening));
      int closing = template.indexOf('}', opening + 1);
      if (closing < 0) {
        error(
            acId,
            statementPath,
            invocation,
            "a named @As placeholder must end with }",
            "Use a method parameter or safe property path enclosed in braces.");
        return null;
      }
      String path = template.substring(opening + 1, closing);
      String[] parts = path.split("\\.");
      if (!path.matches("[A-Za-z_$][A-Za-z0-9_$]*(\\.[A-Za-z_$][A-Za-z0-9_$]*)*")) {
        error(
            acId,
            statementPath,
            invocation,
            "a named @As placeholder must be a method parameter or property path",
            "Use a name such as {cart} or {cart.customerId}; expressions and indexes are not"
                + " allowed.");
        return null;
      }
      ArgumentPath root = arguments.incoming().get(parts[0]);
      if (root == null) {
        error(
            acId,
            statementPath,
            invocation,
            "a named @As placeholder must be rooted at a non-framework Step parameter",
            "Use one of this Step method's business parameter names.");
        return null;
      }
      ArgumentPath resolved = root;
      TypeMirror propertyType = arguments.parameterTypes().get(parts[0]);
      for (int index = 1; index < parts.length; index++) {
        propertyType = safePropertyType(propertyType, parts[index]);
        if (propertyType == null) {
          error(
              acId,
              statementPath,
              invocation,
              "a named @As property path must resolve to a record, bean, or approved field",
              "Use a property declared on the Step parameter type; arbitrary methods are not"
                  + " allowed.");
          return null;
        }
        resolved = resolved.child(parts[index]);
      }
      int bindingIndex = arguments.bindings().size();
      arguments.bindings().add(binding(bindingIndex, resolved));
      result.add(new StepToken(StepTokenKind.ARGUMENT, Integer.toString(bindingIndex)));
      cursor = closing + 1;
    }
    return List.copyOf(result);
  }

  private static ArgumentBinding binding(int index, ArgumentPath path) {
    return new ArgumentBinding(index, path.displayName(), path.pointer());
  }

  private static StepPhase phaseSelector(String name) {
    return switch (name) {
      case "given" -> StepPhase.GIVEN;
      case "when" -> StepPhase.WHEN;
      case "then" -> StepPhase.THEN;
      case "and" -> StepPhase.AND;
      default -> null;
    };
  }

  private ArgumentPath canonicalArgument(
      String acId, TreePath parent, ExpressionTree expression, ExecutableElement canonicalMethod) {
    if (expression instanceof LiteralTree literal) {
      return new ArgumentPath("", String.valueOf(literal.getValue()));
    }
    if (expression instanceof IdentifierTree identifier) {
      Element element = trees.getElement(new TreePath(parent, identifier));
      if (element instanceof VariableElement parameter
          && parameter.getKind() == ElementKind.PARAMETER
          && canonicalMethod.getParameters().contains(parameter)
          && isAssignable(parameter.asType(), toppleCase)) {
        return new ArgumentPath("", "case");
      }
      error(
          acId,
          parent,
          expression,
          "local variables and arbitrary identifiers are not allowed as Stage arguments",
          "Pass a literal, ToppleCase input/expected value, or a property rooted at one of them.");
      return null;
    }
    if (expression instanceof MethodInvocationTree invocation) {
      TreePath invocationPath = new TreePath(parent, invocation);
      Element target = trees.getElement(new TreePath(invocationPath, invocation.getMethodSelect()));
      if (target instanceof ExecutableElement method
          && isToppleCaseAccessor(method, invocation, invocationPath)) {
        String side = "input".contentEquals(method.getSimpleName()) ? "inputs" : "expected";
        Object key = ((LiteralTree) invocation.getArguments().getFirst()).getValue();
        return new ArgumentPath(
            "/" + side + "/" + pointerEscape(String.valueOf(key)), String.valueOf(key));
      }
      ArgumentPath property =
          propertyInvocation(
              invocation,
              invocationPath,
              (rootPath, propertyRoot) ->
                  canonicalArgument(acId, rootPath, propertyRoot, canonicalMethod));
      if (property != null) {
        return property;
      }
      error(
          acId,
          parent,
          expression,
          "helper, SUT, constructor, and unrelated method calls are not allowed in Stage arguments",
          "Move that execution into a ToppleStage step; pass only literals or values rooted at"
              + " ToppleCase input/expected.");
      return null;
    }
    if (expression instanceof MemberSelectTree select) {
      TreePath selectPath = new TreePath(parent, select);
      Element member = trees.getElement(selectPath);
      if (member instanceof VariableElement field
          && field.getKind() == ElementKind.FIELD
          && !field.getModifiers().contains(Modifier.STATIC)) {
        ArgumentPath root =
            canonicalArgument(acId, selectPath, select.getExpression(), canonicalMethod);
        return root == null ? null : root.child(field.getSimpleName().toString());
      }
    }
    error(
        acId,
        parent,
        expression,
        "this argument expression is not part of the allowed case-data grammar",
        "Use a literal, ToppleCase input/expected accessor, or an allowed property path.");
    return null;
  }

  private ArgumentPath propertyInvocation(
      MethodInvocationTree invocation,
      TreePath parent,
      java.util.function.BiFunction<TreePath, ExpressionTree, ArgumentPath> rootResolver) {
    if (!(invocation.getMethodSelect() instanceof MemberSelectTree select)
        || !invocation.getArguments().isEmpty()) {
      return null;
    }
    Element target = trees.getElement(new TreePath(parent, invocation.getMethodSelect()));
    if (!(target instanceof ExecutableElement method) || !isPropertyMethod(method)) {
      return null;
    }
    TreePath selectPath = new TreePath(parent, select);
    ArgumentPath root = rootResolver.apply(selectPath, select.getExpression());
    return root == null ? null : root.child(propertyName(method));
  }

  private boolean isToppleCaseAccessor(
      ExecutableElement method, MethodInvocationTree invocation, TreePath parent) {
    if (!("input".contentEquals(method.getSimpleName())
            || "expected".contentEquals(method.getSimpleName()))
        || !isAssignable(method.getEnclosingElement().asType(), toppleCase)
        || invocation.getArguments().isEmpty()
        || !(invocation.getArguments().getFirst() instanceof LiteralTree literal)
        || !(literal.getValue() instanceof String)) {
      return false;
    }
    if (!(invocation.getMethodSelect() instanceof MemberSelectTree select)) {
      return false;
    }
    TreePath selectPath = new TreePath(parent, select);
    Element receiver = trees.getElement(new TreePath(selectPath, select.getExpression()));
    return receiver instanceof VariableElement variable
        && variable.getKind() == ElementKind.PARAMETER
        && isAssignable(variable.asType(), toppleCase);
  }

  private boolean isPropertyMethod(ExecutableElement method) {
    if (!method.getParameters().isEmpty() || method.getModifiers().contains(Modifier.STATIC)) {
      return false;
    }
    TypeElement owner = (TypeElement) method.getEnclosingElement();
    if (owner.getKind() == ElementKind.RECORD) {
      return owner.getRecordComponents().stream()
          .map(RecordComponentElement::getAccessor)
          .anyMatch(accessor -> accessor.equals(method));
    }
    String name = method.getSimpleName().toString();
    return (name.startsWith("get") && name.length() > 3)
        || (name.startsWith("is") && name.length() > 2);
  }

  private String propertyName(ExecutableElement method) {
    String name = method.getSimpleName().toString();
    if (name.startsWith("get") && name.length() > 3) {
      return Character.toLowerCase(name.charAt(3)) + name.substring(4);
    }
    if (name.startsWith("is") && name.length() > 2) {
      return Character.toLowerCase(name.charAt(2)) + name.substring(3);
    }
    return name;
  }

  private TypeMirror safePropertyType(TypeMirror root, String name) {
    if (!(types.erasure(root) instanceof DeclaredType declared)
        || !(declared.asElement() instanceof TypeElement owner)) {
      return null;
    }
    for (Element member : elements.getAllMembers(owner)) {
      if (member instanceof VariableElement field
          && field.getKind() == ElementKind.FIELD
          && !field.getModifiers().contains(Modifier.STATIC)
          && field.getSimpleName().contentEquals(name)) {
        return field.asType();
      }
      if (member instanceof ExecutableElement method
          && !method.getModifiers().contains(Modifier.STATIC)
          && method.getParameters().isEmpty()
          && isPropertyMethod(method)
          && propertyName(method).equals(name)) {
        return method.getReturnType();
      }
    }
    return null;
  }

  private static void addLiteral(List<StepToken> tokens, String value) {
    if (!value.isEmpty()) {
      tokens.add(new StepToken(StepTokenKind.LITERAL, value));
    }
  }

  private boolean isAssignable(TypeMirror candidate, TypeMirror target) {
    return candidate != null
        && target != null
        && types.isAssignable(types.erasure(candidate), types.erasure(target));
  }

  private boolean sameErasure(TypeMirror left, TypeMirror right) {
    return left != null
        && right != null
        && types.isSameType(types.erasure(left), types.erasure(right));
  }

  private TypeMirror typeOf(String name) {
    TypeElement type = elements.getTypeElement(name);
    return type == null ? null : type.asType();
  }

  private String annotationValue(Element element, String annotationType, String member) {
    for (AnnotationMirror annotation : element.getAnnotationMirrors()) {
      if (!annotation.getAnnotationType().toString().equals(annotationType)) {
        continue;
      }
      for (Map.Entry<
              ? extends ExecutableElement, ? extends javax.lang.model.element.AnnotationValue>
          entry : elements.getElementValuesWithDefaults(annotation).entrySet()) {
        if (member.contentEquals(entry.getKey().getSimpleName())) {
          Object value = entry.getValue().getValue();
          return value instanceof String string ? string : String.valueOf(value);
        }
      }
      return "";
    }
    return null;
  }

  private int annotationInt(ExecutableElement method, String member) {
    String value = annotationValue(method, ToppleProperty.class.getCanonicalName(), member);
    try {
      return Integer.parseInt(value);
    } catch (RuntimeException exception) {
      return Integer.MIN_VALUE;
    }
  }

  private boolean literalPropertyAcId(MethodTree method) {
    for (AnnotationTree annotation : method.getModifiers().getAnnotations()) {
      if (!annotation.getAnnotationType().toString().endsWith("ToppleProperty")) {
        continue;
      }
      if (annotation.getArguments().isEmpty()) {
        return false;
      }
      ExpressionTree value =
          annotation.getArguments().getFirst()
                  instanceof com.sun.source.tree.AssignmentTree assignment
              ? assignment.getExpression()
              : annotation.getArguments().getFirst();
      return value instanceof LiteralTree literal && literal.getValue() instanceof String;
    }
    return false;
  }

  private String title(ExecutableElement method) {
    String displayName = annotationValue(method, "org.junit.jupiter.api.DisplayName", "value");
    return displayName == null || displayName.isBlank()
        ? words(method.getSimpleName().toString())
        : displayName;
  }

  private static String words(String methodName) {
    return methodName.replaceAll("([a-z0-9])([A-Z])", "$1 $2").replace('_', ' ').trim();
  }

  private SourceRef sourceRef(TreePath path, Tree tree) {
    long position = trees.getSourcePositions().getStartPosition(path.getCompilationUnit(), tree);
    long line = position < 0 ? 1 : path.getCompilationUnit().getLineMap().getLineNumber(position);
    long column =
        position < 0 ? 1 : path.getCompilationUnit().getLineMap().getColumnNumber(position);
    return new SourceRef(sourceName(path), Math.max(1, line), Math.max(1, column));
  }

  private String sourceDigest(TreePath path, Tree tree) {
    long start = trees.getSourcePositions().getStartPosition(path.getCompilationUnit(), tree);
    long end = trees.getSourcePositions().getEndPosition(path.getCompilationUnit(), tree);
    if (start < 0 || end < start) {
      return sha256("");
    }
    try {
      CharSequence source = path.getCompilationUnit().getSourceFile().getCharContent(true);
      if (end > source.length()) {
        return sha256("");
      }
      return sha256(source.subSequence((int) start, (int) end).toString());
    } catch (IOException | RuntimeException exception) {
      return sha256("");
    }
  }

  private void error(String acId, TreePath path, Tree tree, String rule, String repair) {
    SourceRef source = sourceRef(path, tree);
    String message =
        "AC "
            + acId
            + " at "
            + source.file()
            + ":"
            + source.line()
            + ":"
            + source.column()
            + " violates the @ToppleAcceptanceTest Stage DSL:\n"
            + rule
            + ". "
            + repair;
    trees.printMessage(Diagnostic.Kind.ERROR, message, tree, path.getCompilationUnit());
  }

  private void propertyError(String acId, TreePath path, Tree tree, String rule, String repair) {
    SourceRef source = sourceRef(path, tree);
    String message =
        "AC "
            + acId
            + " at "
            + source.file()
            + ":"
            + source.line()
            + ":"
            + source.column()
            + " violates the @ToppleProperty declaration:\n"
            + rule
            + ". "
            + repair;
    trees.printMessage(Diagnostic.Kind.ERROR, message, tree, path.getCompilationUnit());
  }

  private String sourceName(TreePath path) {
    URI uri = path.getCompilationUnit().getSourceFile().toUri();
    try {
      String value = java.nio.file.Path.of(uri).getFileName().toString();
      return value.isBlank() ? path.getCompilationUnit().getSourceFile().getName() : value;
    } catch (RuntimeException ignored) {
      return path.getCompilationUnit().getSourceFile().getName();
    }
  }

  private String methodKey(ExecutableElement method) {
    return ((TypeElement) method.getEnclosingElement()).getQualifiedName()
        + "#"
        + method.getSimpleName()
        + methodDescriptor(method);
  }

  private String methodDescriptor(ExecutableElement method) {
    StringBuilder result = new StringBuilder("(");
    method.getParameters().forEach(parameter -> result.append(typeDescriptor(parameter.asType())));
    return result.append(')').append(typeDescriptor(method.getReturnType())).toString();
  }

  private String typeDescriptor(TypeMirror type) {
    return switch (type.getKind()) {
      case BOOLEAN -> "Z";
      case BYTE -> "B";
      case SHORT -> "S";
      case INT -> "I";
      case LONG -> "J";
      case CHAR -> "C";
      case FLOAT -> "F";
      case DOUBLE -> "D";
      case VOID -> "V";
      case ARRAY -> "[" + typeDescriptor(((ArrayType) type).getComponentType());
      case DECLARED ->
          "L"
              + elements
                  .getBinaryName((TypeElement) ((DeclaredType) type).asElement())
                  .toString()
                  .replace('.', '/')
              + ";";
      default -> "L" + types.erasure(type).toString().replace('.', '/') + ";";
    };
  }

  private void writeDescriptor(CompilerScenarioDescriptor descriptor) {
    String name = sha256(descriptor.scenarioId()) + ".json";
    try {
      FileObject file =
          processingEnv
              .getFiler()
              .createResource(StandardLocation.CLASS_OUTPUT, "", DESCRIPTOR_DIRECTORY + name);
      try (Writer writer = file.openWriter()) {
        writer.write(json(descriptor));
      }
      descriptorFiles.add(name);
    } catch (IOException exception) {
      processingEnv
          .getMessager()
          .printMessage(
              Diagnostic.Kind.ERROR,
              "ToppleCat could not write compiler descriptor: " + exception.getMessage());
    }
  }

  private void writePropertyDescriptor(CompilerPropertyDescriptor descriptor) {
    String name = sha256(descriptor.methodIdentity()) + ".json";
    try {
      FileObject file =
          processingEnv
              .getFiler()
              .createResource(
                  StandardLocation.CLASS_OUTPUT, "", PROPERTY_DESCRIPTOR_DIRECTORY + name);
      try (Writer writer = file.openWriter()) {
        writer.write(propertyJson(descriptor));
      }
      propertyDescriptorFiles.add(name);
    } catch (IOException exception) {
      processingEnv
          .getMessager()
          .printMessage(
              Diagnostic.Kind.ERROR,
              "ToppleCat could not write Property compiler descriptor: " + exception.getMessage());
    }
  }

  private void writeIndex() {
    wroteIndex = true;
    writeIndex(DESCRIPTOR_DIRECTORY, INDEX, descriptorFiles, "compiler descriptor");
    writeIndex(
        PROPERTY_DESCRIPTOR_DIRECTORY,
        PROPERTY_INDEX,
        propertyDescriptorFiles,
        "Property compiler descriptor");
  }

  private void writeIndex(String directory, String indexName, Set<String> files, String kind) {
    if (files.isEmpty()) {
      return;
    }
    try {
      FileObject file =
          processingEnv.getFiler().createResource(StandardLocation.CLASS_OUTPUT, "", indexName);
      try (Writer writer = file.openWriter()) {
        files.stream()
            .sorted()
            .forEach(name -> {
              try {
                writer.write(name + "\n");
              } catch (IOException exception) {
                throw new IndexWriteException(exception);
              }
            });
      } catch (IndexWriteException exception) {
        throw exception.cause;
      }
    } catch (IOException exception) {
      processingEnv
          .getMessager()
          .printMessage(
              Diagnostic.Kind.ERROR,
              "ToppleCat could not write " + kind + " index: " + exception.getMessage());
    }
  }

  private String json(CompilerScenarioDescriptor descriptor) {
    StringBuilder out = new StringBuilder("{\n");
    property(out, "schemaVersion", descriptor.schemaVersion(), true);
    property(out, "acId", descriptor.acId(), true);
    property(out, "title", descriptor.title(), true);
    property(out, "scenarioId", descriptor.scenarioId(), true);
    property(out, "declaringBinaryName", descriptor.declaringBinaryName(), true);
    property(out, "methodName", descriptor.methodName(), true);
    property(out, "methodDescriptor", descriptor.methodDescriptor(), true);
    out.append("  \"sourceRef\": ").append(sourceJson(descriptor.sourceRef())).append(",\n");
    out.append("  \"scenarioParameterIndex\": ")
        .append(descriptor.scenarioParameterIndex())
        .append(",\n");
    out.append("  \"stageParameters\": [");
    for (int stageIndex = 0; stageIndex < descriptor.stageParameters().size(); stageIndex++) {
      ScenarioStage stage = descriptor.stageParameters().get(stageIndex);
      out.append("{\"parameterIndex\":")
          .append(stage.parameterIndex())
          .append(",\"stageBinaryName\":\"")
          .append(jsonEscape(stage.stageBinaryName()))
          .append("\"}");
      if (stageIndex + 1 < descriptor.stageParameters().size()) {
        out.append(',');
      }
    }
    out.append("],\n");
    out.append("  \"steps\": [\n");
    for (int stepIndex = 0; stepIndex < descriptor.steps().size(); stepIndex++) {
      StepTemplate step = descriptor.steps().get(stepIndex);
      out.append("    {\n");
      property(out, "stepId", step.stepId(), true, "      ");
      property(out, "phase", step.phase().name(), true, "      ");
      property(out, "stageBinaryName", step.stageBinaryName(), true, "      ");
      out.append("      \"tokens\": [");
      for (int tokenIndex = 0; tokenIndex < step.tokens().size(); tokenIndex++) {
        StepToken token = step.tokens().get(tokenIndex);
        out.append("{\"kind\":\"")
            .append(jsonEscape(token.kind().name()))
            .append("\",\"value\":\"")
            .append(jsonEscape(token.value()))
            .append("\"}");
        if (tokenIndex + 1 < step.tokens().size()) {
          out.append(',');
        }
      }
      out.append("],\n      \"argumentBindings\": [");
      for (int bindingIndex = 0; bindingIndex < step.argumentBindings().size(); bindingIndex++) {
        ArgumentBinding binding = step.argumentBindings().get(bindingIndex);
        out.append("{\"index\":")
            .append(binding.index())
            .append(",\"displayName\":\"")
            .append(jsonEscape(binding.displayName()))
            .append("\",\"jsonPointer\":\"")
            .append(jsonEscape(binding.jsonPointer()))
            .append("\"}");
        if (bindingIndex + 1 < step.argumentBindings().size()) {
          out.append(',');
        }
      }
      out.append("],\n      \"sourceRef\": ")
          .append(sourceJson(step.sourceRef()))
          .append(",\n      \"operations\": [");
      for (int index = 0; index < step.operations().size(); index++) {
        OperationTemplate operation = step.operations().get(index);
        if (index > 0) out.append(',');
        out.append(operationJson(operation));
      }
      out.append("],\n      \"checks\": [");
      for (int index = 0; index < step.checks().size(); index++) {
        OperationCheckTemplate check = step.checks().get(index);
        if (index > 0) out.append(',');
        out.append(checkJson(check));
      }
      out.append(']').append("\n    }");
      if (stepIndex + 1 < descriptor.steps().size()) {
        out.append(',');
      }
      out.append('\n');
    }
    return out.append("  ]\n}\n").toString();
  }

  private String operationJson(OperationTemplate operation) {
    StringBuilder out = new StringBuilder("{\"id\":\"");
    out.append(jsonEscape(operation.id()))
        .append("\",\"target\":\"")
        .append(jsonEscape(operation.target()))
        .append("\",\"method\":\"")
        .append(jsonEscape(operation.method()))
        .append("\",\"uri\":\"")
        .append(jsonEscape(operation.uri()))
        .append("\",\"uriFrom\":\"")
        .append(jsonEscape(operation.uriFrom()))
        .append("\",\"contentType\":\"")
        .append(jsonEscape(operation.contentType()))
        .append("\",\"expected\":[");
    appendStrings(out, operation.expected());
    out.append("],\"inputs\":[");
    for (int index = 0; index < operation.inputs().size(); index++) {
      OperationInputBinding input = operation.inputs().get(index);
      if (index > 0) out.append(',');
      out.append("{\"name\":\"")
          .append(jsonEscape(input.name()))
          .append("\",\"in\":\"")
          .append(input.in().name())
          .append("\",\"argumentIndex\":")
          .append(input.argumentIndex())
          .append(",\"jsonPointer\":\"")
          .append(jsonEscape(input.jsonPointer()))
          .append("\"}");
    }
    return out.append("]}").toString();
  }

  private String checkJson(OperationCheckTemplate check) {
    return "{\"operation\":\""
        + jsonEscape(check.operation())
        + "\",\"field\":\""
        + jsonEscape(check.field())
        + "\",\"operator\":\""
        + check.operator().name()
        + "\",\"otherOperation\":\""
        + jsonEscape(check.otherOperation())
        + "\",\"otherField\":\""
        + jsonEscape(check.otherField())
        + "\",\"otherInput\":\""
        + jsonEscape(check.otherInput())
        + "\",\"pattern\":\""
        + jsonEscape(check.pattern())
        + "\",\"patternInput\":\""
        + jsonEscape(check.patternInput())
        + "\",\"flags\":"
        + check.flags()
        + ",\"negated\":"
        + check.negated()
        + "}";
  }

  private void appendStrings(StringBuilder out, List<String> values) {
    for (int index = 0; index < values.size(); index++) {
      if (index > 0) out.append(',');
      out.append('"').append(jsonEscape(values.get(index))).append('"');
    }
  }

  private static String propertyJson(CompilerPropertyDescriptor descriptor) {
    StringBuilder out = new StringBuilder("{\n");
    property(out, "schemaVersion", descriptor.schemaVersion(), true);
    property(out, "acId", descriptor.acId(), true);
    property(out, "title", descriptor.title(), true);
    property(out, "declaringBinaryName", descriptor.declaringBinaryName(), true);
    property(out, "methodName", descriptor.methodName(), true);
    property(out, "methodDescriptor", descriptor.methodDescriptor(), true);
    out.append("  \"sourceRef\": ").append(sourceJson(descriptor.sourceRef())).append(",\n");
    out.append("  \"tries\": ").append(descriptor.tries()).append(",\n");
    out.append("  \"maxDiscards\": ").append(descriptor.maxDiscards()).append(",\n");
    out.append("  \"maxShrinks\": ").append(descriptor.maxShrinks()).append(",\n");
    property(out, "sourceDigest", descriptor.sourceDigest(), false);
    return out.append("}\n").toString();
  }

  private static String sourceJson(SourceRef source) {
    return "{\"file\":\""
        + jsonEscape(source.file())
        + "\",\"line\":"
        + source.line()
        + ",\"column\":"
        + source.column()
        + "}";
  }

  private static void property(StringBuilder output, String key, String value, boolean comma) {
    property(output, key, value, comma, "  ");
  }

  private static void property(
      StringBuilder output, String key, String value, boolean comma, String prefix) {
    output
        .append(prefix)
        .append('"')
        .append(key)
        .append("\": \"")
        .append(jsonEscape(value))
        .append('"');
    if (comma) {
      output.append(',');
    }
    output.append('\n');
  }

  static String jsonEscape(String value) {
    StringBuilder escaped = new StringBuilder();
    for (int index = 0; index < value.length(); index++) {
      char character = value.charAt(index);
      switch (character) {
        case '"' -> escaped.append("\\\"");
        case '\\' -> escaped.append("\\\\");
        case '\b' -> escaped.append("\\b");
        case '\f' -> escaped.append("\\f");
        case '\n' -> escaped.append("\\n");
        case '\r' -> escaped.append("\\r");
        case '\t' -> escaped.append("\\t");
        default -> {
          if (character < 0x20) {
            escaped.append(String.format("\\u%04x", (int) character));
          } else {
            escaped.append(character);
          }
        }
      }
    }
    return escaped.toString();
  }

  private static String sha256(String value) {
    try {
      byte[] digest =
          MessageDigest.getInstance("SHA-256")
              .digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8));
      StringBuilder output = new StringBuilder(64);
      for (byte item : digest) {
        output.append(String.format("%02x", item));
      }
      return output.toString();
    } catch (NoSuchAlgorithmException exception) {
      throw new IllegalStateException(exception);
    }
  }

  private static String pointerEscape(String value) {
    return value.replace("~", "~0").replace("/", "~1");
  }

  private record StageParameter(
      VariableElement parameter, TypeElement type, int index, String binaryName) {}

  private record ScenarioParameters(
      VariableElement scenarioParameter,
      List<StageParameter> stages,
      int scenarioParameterIndex,
      List<ScenarioStage> stageParameters) {
    private StageParameter stage(VariableElement parameter) {
      return stages.stream()
          .filter(candidate -> candidate.parameter().equals(parameter))
          .findFirst()
          .orElse(null);
    }
  }

  private record NewArguments(
      Map<String, ArgumentPath> incoming,
      Map<String, TypeMirror> parameterTypes,
      List<ArgumentBinding> bindings) {}

  private record OperationDeclarations(
      List<OperationTemplate> operations, List<OperationCheckTemplate> checks) {}

  private record OperationSite(StepTemplate step, int stepIndex, int operationIndex) {}

  private record OperationIndex(
      Map<String, OperationSite> operations,
      Map<String, Map<String, OperationInputBinding>> inputsByOperation) {}

  private final class NewScenarioState {
    private StepPhase primary;
    private final Map<String, Integer> callCounts = new LinkedHashMap<>();
    private final Map<String, List<Integer>> selectedCalls = new LinkedHashMap<>();
    private final Map<String, TreePath> stepSources = new LinkedHashMap<>();

    private void registerSource(String stepId, TreePath path) {
      stepSources.putIfAbsent(stepId, path);
    }

    private TreePath source(String stepId) {
      return stepSources.get(stepId);
    }

    private int nextCall(String stepId) {
      int next = callCounts.getOrDefault(stepId, 0) + 1;
      callCounts.put(stepId, next);
      return next;
    }

    private void trackCallSelection(String stepId, int call) {
      if (call > 0) {
        selectedCalls.computeIfAbsent(stepId, ignored -> new ArrayList<>()).add(call);
      }
    }

    private Integer invalidCallSelection() {
      return selectedCalls.entrySet().stream()
          .flatMap(entry ->
              entry.getValue().stream()
                  .filter(selected -> selected > callCounts.getOrDefault(entry.getKey(), 0)))
          .findFirst()
          .orElse(null);
    }

    private boolean accept(String acId, TreePath path, Tree tree, StepPhase phase) {
      if (phase == StepPhase.AND) {
        if (primary == null) {
          error(
              acId,
              path,
              tree,
              "scenario.and(...) requires a preceding Given, When, or Then Step",
              "Select given, when, or then before using and.");
          return false;
        }
        return true;
      }
      if (primary != null && phaseOrder(phase) < phaseOrder(primary)) {
        error(
            acId,
            path,
            tree,
            "Scenario primary phases cannot move backward",
            "Keep Given before When and Then; use and to continue the preceding phase.");
        return false;
      }
      primary = phase;
      return true;
    }

    private static int phaseOrder(StepPhase phase) {
      return switch (phase) {
        case GIVEN -> 0;
        case WHEN -> 1;
        case THEN -> 2;
        case AND -> throw new IllegalArgumentException("AND has no primary phase order");
      };
    }
  }

  private record ArgumentPath(String pointer, String displayName) {
    private ArgumentPath child(String name) {
      String next = pointer.isEmpty() ? "" : pointer + "/" + pointerEscape(name);
      return new ArgumentPath(next, name);
    }
  }

  private static final class IndexWriteException extends RuntimeException {
    private final IOException cause;

    private IndexWriteException(IOException cause) {
      this.cause = cause;
    }
  }
}
