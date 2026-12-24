package io.github.samzhu.topplecat.gradle.graphql;

import graphql.language.Argument;
import graphql.language.Definition;
import graphql.language.Document;
import graphql.language.Field;
import graphql.language.Node;
import graphql.language.OperationDefinition;
import graphql.language.Selection;
import graphql.language.SelectionSet;
import graphql.language.VariableReference;
import graphql.parser.Parser;
import graphql.parser.ParserEnvironment;
import graphql.parser.ParserOptions;
import graphql.schema.GraphQLArgument;
import graphql.schema.GraphQLFieldDefinition;
import graphql.schema.GraphQLFieldsContainer;
import graphql.schema.GraphQLObjectType;
import graphql.schema.GraphQLSchema;
import graphql.schema.GraphQLType;
import graphql.schema.GraphQLTypeUtil;
import graphql.schema.idl.RuntimeWiring;
import graphql.schema.idl.SchemaGenerator;
import graphql.schema.idl.SchemaParser;
import graphql.schema.idl.TypeDefinitionRegistry;
import graphql.validation.Validator;
import io.github.samzhu.topplecat.gradle.graphql.GraphQlDocumentReader.InputDescription;
import io.github.samzhu.topplecat.gradle.graphql.GraphQlDocumentReader.ParsedOperation;
import io.github.samzhu.topplecat.gradle.graphql.GraphQlDocumentReader.ResponseDescription;
import io.github.samzhu.topplecat.gradle.graphql.GraphQlDocumentReader.SummaryDescription;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

public final class GraphQlReader implements GraphQlDocumentReader {
  private static final int MAX_SCHEMA_CHARS = 1_048_576;
  private static final int MAX_QUERY_CHARS = 524_288;
  private static final int MAX_AST_NODES = 100_000;
  private static final int MAX_AST_DEPTH = 128;
  private static final ParserOptions PARSER_OPTIONS =
      ParserOptions.newParserOptions()
          .maxCharacters(MAX_QUERY_CHARS)
          .maxRuleDepth(MAX_AST_DEPTH)
          .build();
  private static final ParserOptions SCHEMA_OPTIONS =
      ParserOptions.newParserOptions()
          .maxCharacters(MAX_SCHEMA_CHARS)
          .maxRuleDepth(MAX_AST_DEPTH)
          .build();

  private final GraphQLSchema schema;

  public GraphQlReader(List<String> schemas) {
    this.schema = schema(schemas);
  }

  @Override
  public Optional<ParsedOperation> read(String query) {
    if (schema == null || query == null || query.isEmpty() || query.length() > MAX_QUERY_CHARS) {
      return Optional.empty();
    }
    Document document =
        Parser.parse(
            ParserEnvironment.newParserEnvironment()
                .document(query)
                .parserOptions(PARSER_OPTIONS)
                .locale(Locale.ROOT)
                .build());
    Map<String, Integer> variableReferences = variableReferences(document);
    if (variableReferences == null
        || !new Validator().validateDocument(schema, document, Locale.ROOT).isEmpty())
      return Optional.empty();
    List<Definition> definitions = document.getDefinitions();
    if (definitions.size() != 1
        || !(definitions.getFirst() instanceof OperationDefinition operation)
        || operation.getName() == null
        || (operation.getOperation() != OperationDefinition.Operation.QUERY
            && operation.getOperation() != OperationDefinition.Operation.MUTATION)
        || !operation.getDirectives().isEmpty()
        || operation.getVariableDefinitions().stream()
            .anyMatch(definition -> !definition.getDirectives().isEmpty())) {
      return Optional.empty();
    }
    List<Selection> rootSelections = operation.getSelectionSet().getSelections();
    if (rootSelections.size() != 1
        || !(rootSelections.getFirst() instanceof Field root)
        || !root.getDirectives().isEmpty()) return Optional.empty();
    GraphQLObjectType rootType =
        operation.getOperation() == OperationDefinition.Operation.QUERY
            ? schema.getQueryType()
            : schema.getMutationType();
    if (rootType == null) return Optional.empty();
    GraphQLFieldDefinition rootDefinition = rootType.getFieldDefinition(root.getName());
    if (rootDefinition == null) return Optional.empty();
    Map<String, InputDescription> variables =
        variableDescriptions(root, rootDefinition, variableReferences);
    Map<String, ResponseDescription> responseFields = responseDescriptions(root, rootDefinition);
    if (variables == null || responseFields == null) return Optional.empty();
    return Optional.of(
        new ParsedOperation(
            new SummaryDescription(
                root.getName(), root.getResultKey(), text(rootDefinition.getDescription())),
            variables,
            responseFields));
  }

  private static GraphQLSchema schema(List<String> sources) {
    if (sources == null
        || sources.isEmpty()
        || sources.size() > 128
        || sources.stream()
            .anyMatch(
                source -> source == null || source.isEmpty() || source.length() > MAX_SCHEMA_CHARS))
      return null;
    SchemaParser parser = new SchemaParser();
    TypeDefinitionRegistry registry = null;
    for (String source : sources) {
      TypeDefinitionRegistry next = parser.parse(new StringReader(source), SCHEMA_OPTIONS);
      registry = registry == null ? next : registry.merge(next);
    }
    return new SchemaGenerator()
        .makeExecutableSchema(registry, RuntimeWiring.newRuntimeWiring().build());
  }

  private static Map<String, Integer> variableReferences(Document document) {
    ArrayList<NodeDepth> pending = new ArrayList<>();
    pending.add(new NodeDepth(document, 0));
    Map<String, Integer> references = new HashMap<>();
    for (int index = 0; index < pending.size(); index++) {
      NodeDepth item = pending.get(index);
      if (pending.size() > MAX_AST_NODES || item.depth() > MAX_AST_DEPTH) return null;
      if (item.node() instanceof VariableReference reference) {
        references.merge(reference.getName(), 1, Integer::sum);
      }
      for (Object child : item.node().getChildren()) {
        if (child instanceof Node nested) pending.add(new NodeDepth(nested, item.depth() + 1));
      }
    }
    return Map.copyOf(references);
  }

  private static Map<String, InputDescription> variableDescriptions(
      Field root, GraphQLFieldDefinition definition, Map<String, Integer> references) {
    Map<String, InputDescription> descriptions = new HashMap<>();
    for (Argument argument : root.getArguments()) {
      if (!(argument.getValue() instanceof VariableReference reference)
          || references.getOrDefault(reference.getName(), 0) != 1) continue;
      GraphQLArgument schemaArgument = definition.getArgument(argument.getName());
      if (schemaArgument == null) continue;
      descriptions.put(
          reference.getName(),
          new InputDescription(
              root.getName(),
              root.getResultKey(),
              argument.getName(),
              text(schemaArgument.getDescription())));
    }
    return Map.copyOf(descriptions);
  }

  private static Map<String, ResponseDescription> responseDescriptions(
      Field root, GraphQLFieldDefinition rootDefinition) {
    Map<String, ResponseDescription> descriptions = new HashMap<>();
    String rootKey = root.getResultKey();
    descriptions.put(
        rootKey,
        new ResponseDescription(
            List.of(root.getName()), List.of(rootKey), text(rootDefinition.getDescription())));
    SelectionSet selectionSet = root.getSelectionSet();
    if (selectionSet == null) return Map.copyOf(descriptions);
    if (selectionSet.getSelections().size() > 128) return null;
    GraphQLType outputType = GraphQLTypeUtil.unwrapAll(rootDefinition.getType());
    if (!(outputType instanceof GraphQLFieldsContainer fields)) return Map.copyOf(descriptions);
    for (Selection<?> selection : selectionSet.getSelections()) {
      if (!(selection instanceof Field field)
          || !field.getDirectives().isEmpty()
          || !field.getArguments().isEmpty()
          || field.getSelectionSet() != null) return null;
      GraphQLFieldDefinition fieldDefinition = fields.getFieldDefinition(field.getName());
      if (fieldDefinition == null) return null;
      String responseKey = rootKey + "/" + field.getResultKey();
      ResponseDescription detail =
          new ResponseDescription(
              List.of(root.getName(), field.getName()),
              List.of(rootKey, field.getResultKey()),
              text(fieldDefinition.getDescription()));
      if (descriptions.putIfAbsent(responseKey, detail) != null) return null;
    }
    return Map.copyOf(descriptions);
  }

  private static String text(String value) {
    return value == null ? "" : value;
  }

  private record NodeDepth(Node node, int depth) {}
}
