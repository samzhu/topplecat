package io.github.samzhu.topplecat.gradle;

import io.github.samzhu.topplecat.core.OperationInputBinding;
import io.github.samzhu.topplecat.core.OperationInputLocation;
import io.github.samzhu.topplecat.core.OperationTemplate;
import io.github.samzhu.topplecat.report.OperationNote;
import io.github.samzhu.topplecat.report.OperationNote.Expected;
import io.github.samzhu.topplecat.report.OperationNote.Input;
import io.github.samzhu.topplecat.report.OperationNote.Observed;
import io.github.samzhu.topplecat.report.OperationNote.Origin;
import io.github.samzhu.topplecat.report.OperationNote.Slot;
import io.github.samzhu.topplecat.report.OperationNote.Summary;
import java.io.IOException;
import java.io.InputStream;
import java.lang.classfile.Annotation;
import java.lang.classfile.AnnotationElement;
import java.lang.classfile.AnnotationValue;
import java.lang.classfile.ClassFile;
import java.lang.classfile.ClassModel;
import java.lang.classfile.MethodModel;
import java.lang.classfile.Signature;
import java.lang.classfile.attribute.MethodParametersAttribute;
import java.lang.classfile.attribute.RecordAttribute;
import java.lang.classfile.attribute.RecordComponentInfo;
import java.lang.classfile.attribute.RuntimeVisibleAnnotationsAttribute;
import java.lang.classfile.attribute.RuntimeVisibleParameterAnnotationsAttribute;
import java.lang.classfile.attribute.SignatureAttribute;
import java.lang.reflect.AccessFlag;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;

final class OpenApiDescriptions {
  private static final String REST_CONTROLLER =
      "Lorg/springframework/web/bind/annotation/RestController;";
  private static final String CONTROLLER = "Lorg/springframework/stereotype/Controller;";
  private static final String RESPONSE_BODY =
      "Lorg/springframework/web/bind/annotation/ResponseBody;";
  private static final String REQUEST_MAPPING =
      "Lorg/springframework/web/bind/annotation/RequestMapping;";
  private static final String GET_MAPPING = "Lorg/springframework/web/bind/annotation/GetMapping;";
  private static final String POST_MAPPING =
      "Lorg/springframework/web/bind/annotation/PostMapping;";
  private static final String OPENAPI_DEFINITION =
      "Lio/swagger/v3/oas/annotations/OpenAPIDefinition;";
  private static final String SWAGGER_OPERATION = "Lio/swagger/v3/oas/annotations/Operation;";
  private static final String SWAGGER_PARAMETER = "Lio/swagger/v3/oas/annotations/Parameter;";
  private static final String SWAGGER_SCHEMA = "Lio/swagger/v3/oas/annotations/media/Schema;";
  private static final String SPRING_REQUEST_PARAM =
      "Lorg/springframework/web/bind/annotation/RequestParam;";
  private static final String HIDDEN = "Lio/swagger/v3/oas/annotations/Hidden;";
  private static final String REQUEST_BODY =
      "Lorg/springframework/web/bind/annotation/RequestBody;";
  private static final String JSON_PROPERTY = "Lcom/fasterxml/jackson/annotation/JsonProperty;";
  private static final String VALID = "Ljakarta/validation/Valid;";
  private static final String NOT_NULL = "Ljakarta/validation/constraints/NotNull;";
  private static final String RESPONSE_ENTITY = "org/springframework/http/ResponseEntity";
  private static final Set<String> INTERFACE_ANNOTATIONS =
      Set.of(
          OPENAPI_DEFINITION,
          "Lio/swagger/v3/oas/annotations/tags/Tag;",
          "Lorg/springframework/validation/annotation/Validated;");
  private static final int MAX_CLASSES = 10_000;
  private static final int MAX_SCAN_PATHS = 40_000;
  private static final int MAX_ROUTES = 40_000;
  private static final int MAX_OPERATIONS = 5_000;
  private static final int MAX_SLOTS = 100_000;
  private static final long MAX_MATCHES = 100_000;
  private static final int MAX_ROOTS = 128;
  private static final long MAX_TOTAL_BYTES = 32L * 1024 * 1024;
  private static final long MAX_CLASS_BYTES = 2L * 1024 * 1024;

  private OpenApiDescriptions() {}

  static List<OperationNote> matchForReview(
      List<SelectedOperation> selected, List<Path> mainClasses) {
    return match(selected, mainClasses, Map.of(), true);
  }

  static List<OperationNote> matchForVerification(
      List<SelectedOperation> selected,
      List<Path> mainClasses,
      Map<OperationNote.Site, String> registrations) {
    // An absent Spring listener also yields an empty map. It must never enable a Review fallback.
    return match(selected, mainClasses, registrations, false);
  }

  private static List<OperationNote> match(
      List<SelectedOperation> selected,
      List<Path> mainClasses,
      Map<OperationNote.Site, String> registrations,
      boolean review) {
    Objects.requireNonNull(selected, "selected");
    Objects.requireNonNull(mainClasses, "mainClasses");
    if (selected.size() > MAX_OPERATIONS
        || mainClasses.size() > MAX_ROOTS
        || selected.stream().mapToLong(operation -> operation.slots().size()).sum() > MAX_SLOTS) {
      return List.of();
    }
    try {
      Map<String, ClassModel> classes = readClasses(mainClasses);
      TitleCatalog titles = moduleTitles(classes.values());
      if (titles.invalid) return List.of();
      List<Route> routes = routes(classes, RouteKind.CONTROLLER);
      Map<String, List<Route>> byHandler = new HashMap<>();
      if (!registrations.isEmpty()) {
        for (Route route : routes) {
          if (route.source() instanceof ControllerMethod controller) {
            byHandler
                .computeIfAbsent(controller.handler(), ignored -> new ArrayList<>())
                .add(route);
          }
        }
      }
      Map<RouteIdentity, Set<String>> targetsByRoute = new LinkedHashMap<>();
      Map<RequestSignature, List<SelectedOperation>> operationsBySignature = new LinkedHashMap<>();
      for (SelectedOperation operation : selected) {
        RequestSignature signature = signature(operation, titles);
        if (signature == null) continue;
        List<SelectedOperation> group = operationsBySignature.get(signature);
        if (group == null) {
          group = new ArrayList<>();
          operationsBySignature.put(signature, group);
          targetsByRoute
              .computeIfAbsent(signature.route(), ignored -> new HashSet<>())
              .add(signature.target());
        }
        group.add(operation);
      }
      long comparisons = (long) operationsBySignature.size() * routes.size();
      if (comparisons > MAX_MATCHES) return List.of();
      List<OperationNote> notes = new ArrayList<>();
      List<RequestSignature> unmatched = new ArrayList<>();
      for (var group : operationsBySignature.entrySet()) {
        RequestSignature signature = group.getKey();
        List<Route> candidates = candidates(routes, signature);
        if (review && candidates.isEmpty()) {
          unmatched.add(signature);
          continue;
        }
        Set<String> targets = targetsByRoute.getOrDefault(signature.route(), Set.of());
        for (SelectedOperation operation : group.getValue()) {
          String handler = registrations.get(operation.site());
          List<Route> matched =
              handler == null
                  ? candidates
                  : registeredRoute(signature, candidates, handler, byHandler);
          project(operation, titles, matched, targets, classes, notes);
        }
      }
      if (!unmatched.isEmpty()) {
        // Only a missing controller match permits an interface. A hidden or ambiguous one blocks
        // it.
        List<Route> declarations = routes(classes, RouteKind.DECLARATION);
        if (comparisons + (long) unmatched.size() * declarations.size() <= MAX_MATCHES) {
          for (RequestSignature signature : unmatched) {
            List<Route> matches = candidates(declarations, signature);
            for (SelectedOperation operation : operationsBySignature.get(signature)) {
              project(
                  operation,
                  titles,
                  matches,
                  targetsByRoute.get(signature.route()),
                  classes,
                  notes);
            }
          }
        }
      }
      return OperationNote.unambiguous(notes);
    } catch (IOException | RuntimeException ignored) {
      return List.of();
    }
  }

  private static List<Route> candidates(List<Route> routes, RequestSignature signature) {
    return routes.stream()
        .filter(route -> routeMayMatch(identity(route), signature.route()))
        .filter(route -> route.accepts(signature.mediaType()))
        .toList();
  }

  private static List<Route> registeredRoute(
      RequestSignature request,
      List<Route> direct,
      String handler,
      Map<String, List<Route>> byHandler) {
    if (handler.isEmpty()) return List.of();
    if (!direct.isEmpty()) {
      return direct.size() == 1 && new ControllerMethod(handler).equals(direct.getFirst().source())
          ? direct
          : List.of();
    }
    return byHandler.getOrDefault(handler, List.of()).stream()
        .filter(route ->
            route.httpMethod.equals(request.route.method)
                && request.route.path.endsWith(route.path)
                && route.accepts(request.mediaType))
        .toList();
  }

  private static Map<String, ClassModel> readClasses(List<Path> roots) throws IOException {
    Map<String, ClassModel> classes = new HashMap<>();
    Set<String> duplicateClasses = new HashSet<>();
    long totalBytes = 0;
    int count = 0;
    int pathsScanned = 0;
    for (Path root : roots) {
      if (root == null
          || Files.isSymbolicLink(root)
          || !Files.exists(root, LinkOption.NOFOLLOW_LINKS)) {
        continue;
      }
      if (Files.isRegularFile(root, LinkOption.NOFOLLOW_LINKS)) {
        if (root.getFileName().toString().endsWith(".class")) {
          totalBytes = readClass(root, classes, duplicateClasses, totalBytes, ++count);
        }
        continue;
      }
      if (!Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS)) continue;
      try (Stream<Path> paths = Files.walk(root)) {
        var iterator = paths.iterator();
        while (iterator.hasNext()) {
          Path path = iterator.next();
          if (++pathsScanned > MAX_SCAN_PATHS) throw new IOException("class path limit exceeded");
          if (!path.getFileName().toString().endsWith(".class")) continue;
          if (Files.isSymbolicLink(path)) continue;
          totalBytes = readClass(path, classes, duplicateClasses, totalBytes, ++count);
        }
      }
    }
    duplicateClasses.forEach(classes::remove);
    return Map.copyOf(classes);
  }

  private static long readClass(
      Path path,
      Map<String, ClassModel> classes,
      Set<String> duplicateClasses,
      long total,
      int count)
      throws IOException {
    if (count > MAX_CLASSES) throw new IOException("class input limit exceeded");
    long size = Files.size(path);
    if (size <= 0 || size > MAX_CLASS_BYTES || total + size > MAX_TOTAL_BYTES) {
      throw new IOException("class byte limit exceeded");
    }
    byte[] bytes;
    try (InputStream input = Files.newInputStream(path)) {
      bytes = input.readNBytes((int) MAX_CLASS_BYTES + 1);
    }
    if (bytes.length == 0
        || bytes.length > MAX_CLASS_BYTES
        || total + bytes.length > MAX_TOTAL_BYTES) {
      throw new IOException("class byte limit exceeded");
    }
    ClassModel model = ClassFile.of().parse(bytes);
    String name = model.thisClass().name().stringValue().replace('/', '.');
    if (classes.putIfAbsent(name, model) != null) duplicateClasses.add(name);
    return total + bytes.length;
  }

  private static TitleCatalog moduleTitles(Collection<ClassModel> classes) {
    Set<String> titles = new HashSet<>();
    int definitions = 0;
    for (ClassModel model : classes) {
      Annotation definition = annotation(model, OPENAPI_DEFINITION);
      if (definition == null) continue;
      definitions++;
      Annotation info = nested(definition, "info");
      String title = string(info, "title");
      if (title.isBlank()) return new TitleCatalog(true, true, "");
      titles.add(title);
    }
    if (definitions > 1 || titles.size() > 1) return new TitleCatalog(true, true, "");
    return new TitleCatalog(definitions == 1, false, titles.stream().findFirst().orElse(""));
  }

  private enum RouteKind {
    CONTROLLER,
    DECLARATION
  }

  private static List<Route> routes(Map<String, ClassModel> classes, RouteKind kind) {
    List<Route> result = new ArrayList<>();
    boolean declarationOnly = kind == RouteKind.DECLARATION;
    Set<String> claimed = new HashSet<>();
    if (declarationOnly) {
      // Implementations, even hidden ones, and subinterfaces own their direct declarations.
      for (ClassModel type : classes.values()) {
        type.interfaces().forEach(api -> claimed.add(api.name().stringValue()));
      }
    }
    int routeCount = 0;
    for (ClassModel controller : classes.values()) {
      if (declarationOnly
          && (!controller.flags().has(AccessFlag.INTERFACE)
              || claimed.contains(controller.thisClass().name().stringValue()))) continue;
      List<Annotation> classAnnotations = annotations(controller);
      if (!declarationOnly
          && (!isController(classAnnotations) || controller.flags().has(AccessFlag.ABSTRACT)))
        continue;
      String parent = controller.superclass().map(entry -> entry.name().stringValue()).orElse("");
      if (!parent.isEmpty() && !parent.equals("java/lang/Object")) continue;
      List<Annotation> classMappings = mappings(classAnnotations);
      Annotation classMapping = classMappings.stream().findFirst().orElse(null);
      boolean invalidClassMapping = conflictingMappings(classAnnotations, classMappings);
      List<String> classPaths = mappedPaths(classMappings);
      if (classPaths.isEmpty()) classPaths = List.of("");
      List<String> classVerbs = invalidClassMapping ? List.of() : typeVerbs(classMapping);
      if (!invalidClassMapping
          && classMapping != null
          && !array(classMapping, "method").isEmpty()
          && classVerbs.isEmpty()) continue;
      List<String> classConsumes =
          invalidClassMapping ? List.of() : strings(classMapping, "consumes");
      boolean conditionalClass =
          invalidClassMapping
              || hiddenOrConditional(classAnnotations)
              || hiddenOperation(classAnnotations)
              || classMapping != null && mappingHasConditions(classMapping);
      if (declarationOnly) {
        conditionalClass |=
            !controller.flags().has(AccessFlag.PUBLIC)
                || controller.thisClass().name().stringValue().contains("$")
                || !controller.interfaces().isEmpty()
                || classAnnotations.stream()
                    .anyMatch(a -> !INTERFACE_ANNOTATIONS.contains(a.className().stringValue()));
      }
      Map<String, List<MethodModel>> concreteMethods = new HashMap<>();
      for (MethodModel method : controller.methods()) {
        concreteMethods
            .computeIfAbsent(methodKey(method), ignored -> new ArrayList<>())
            .add(method);
      }
      Map<String, List<MethodModel>> interfaceMethods = new HashMap<>();
      List<ClassModel> directInterfaces =
          controller.interfaces().stream()
              .map(entry -> classes.get(entry.name().stringValue().replace('/', '.')))
              .filter(Objects::nonNull)
              .toList();
      for (ClassModel api : directInterfaces) {
        for (MethodModel method : api.methods()) {
          interfaceMethods
              .computeIfAbsent(methodKey(method), ignored -> new ArrayList<>())
              .add(method);
        }
      }
      for (MethodModel method : controller.methods()) {
        List<Annotation> methodAnnotations = annotations(method);
        if ((!declarationOnly && method.flags().has(AccessFlag.ABSTRACT))
            || method.flags().has(java.lang.reflect.AccessFlag.BRIDGE)
            || method.flags().has(java.lang.reflect.AccessFlag.STATIC)) continue;
        List<Annotation> methodMappings = mappings(methodAnnotations);
        Annotation mapping = methodMappings.stream().findFirst().orElse(null);
        if (mapping == null) continue;
        boolean invalidMethodMapping = conflictingMappings(methodAnnotations, methodMappings);
        boolean mixed = !interfaceMethods.getOrDefault(methodKey(method), List.of()).isEmpty();
        List<String> paths = mappedPaths(methodMappings);
        List<String> verbs = mappedVerbs(methodMappings);
        if (paths.isEmpty() || verbs.isEmpty()) continue;
        List<String> consumes = invalidMethodMapping ? List.of() : strings(mapping, "consumes");
        Annotation operation = annotation(methodAnnotations, SWAGGER_OPERATION);
        if (declarationOnly) {
          invalidMethodMapping |=
              !method.flags().has(AccessFlag.PUBLIC)
                  || operation == null
                  || verbs.size() != 1
                  || paths.size() != 1
                  || array(mapping, "method").size() > 1
                  || conflicts(string(operation, "method"), verbs.getFirst())
                  || strings(mapping, "produces").stream()
                      .anyMatch(t -> !mediaType(t).equals("application/json"))
                  || (verbs.contains("POST") && consumes.size() != 1);
        }
        RouteOwner owner =
            declarationOnly
                ? RouteOwner.declaration(controller, method)
                : new RouteOwner(controller, method, method);
        RouteMapping declaration =
            new RouteMapping(
                classPaths,
                classVerbs,
                classConsumes,
                paths,
                verbs,
                consumes,
                conditionalClass
                    || invalidMethodMapping
                    || mixed
                    || hiddenOrConditional(methodAnnotations)
                    || hiddenOperation(methodAnnotations)
                    || mappingHasConditions(mapping),
                string(operation, "summary"));
        routeCount = addRoutes(result, routeCount, owner, declaration);
        if (routeCount < 0) {
          if (declarationOnly) return List.of();
          throw new IllegalArgumentException("controller route limit exceeded");
        }
      }
      if (declarationOnly) continue;
      for (ClassModel api : directInterfaces) {
        List<Annotation> apiAnnotations = annotations(api);
        List<Annotation> apiMappings = mappings(apiAnnotations);
        Annotation apiMapping = apiMappings.stream().findFirst().orElse(null);
        boolean invalidApiMapping = conflictingMappings(apiAnnotations, apiMappings);
        List<String> apiPaths = mappedPaths(apiMappings);
        List<String> declaredApiPaths = apiPaths;
        if (apiPaths.isEmpty()) apiPaths = List.of("");
        List<String> apiVerbs = invalidApiMapping ? List.of() : typeVerbs(apiMapping);
        List<String> apiConsumes = invalidApiMapping ? List.of() : strings(apiMapping, "consumes");
        List<String> interfacePaths = classPaths.equals(List.of("")) ? apiPaths : classPaths;
        List<String> interfaceVerbs = chooseTypeValues(classVerbs, apiVerbs);
        List<String> interfaceConsumes = chooseTypeValues(classConsumes, apiConsumes);
        boolean mixedTypeMapping =
            bothConflict(paths(classMapping), declaredApiPaths)
                || bothConflict(classVerbs, apiVerbs)
                || bothConflict(classConsumes, apiConsumes);
        boolean hiddenApi =
            invalidApiMapping
                || hiddenOrConditional(apiAnnotations)
                || hiddenOperation(apiAnnotations)
                || apiMapping != null && mappingHasConditions(apiMapping);
        for (MethodModel apiMethod : api.methods()) {
          if (apiMethod.flags().has(java.lang.reflect.AccessFlag.STATIC)) continue;
          List<Annotation> methodAnnotations = annotations(apiMethod);
          List<Annotation> methodMappings = mappings(methodAnnotations);
          Annotation mapping = methodMappings.stream().findFirst().orElse(null);
          if (mapping == null) continue;
          boolean invalidMethodMapping = conflictingMappings(methodAnnotations, methodMappings);
          List<MethodModel> implementations =
              concreteMethods.getOrDefault(methodKey(apiMethod), List.of());
          if (implementations.size() != 1
              || !implementations.getFirst().flags().has(java.lang.reflect.AccessFlag.PUBLIC)
              || implementations.getFirst().flags().has(java.lang.reflect.AccessFlag.ABSTRACT)
              || implementations.getFirst().flags().has(java.lang.reflect.AccessFlag.BRIDGE)
              || implementations.getFirst().flags().has(java.lang.reflect.AccessFlag.STATIC))
            continue;
          MethodModel implementation = implementations.getFirst();
          List<Annotation> implementationAnnotations = annotations(implementation);
          boolean mixed =
              implementationAnnotations.stream().anyMatch(OpenApiDescriptions::isSpringMapping)
                  || hiddenOrConditional(implementationAnnotations)
                  || hiddenOperation(implementationAnnotations)
                  || conflictingParameterMetadata(implementation);
          List<MethodModel> competing =
              interfaceMethods.getOrDefault(methodKey(apiMethod), List.of());
          boolean ambiguous = competing.size() != 1;
          boolean genericConflict =
              !genericSignature(apiMethod).equals(genericSignature(implementation));
          List<String> paths = mappedPaths(methodMappings);
          List<String> verbs = mappedVerbs(methodMappings);
          if (paths.isEmpty() || verbs.isEmpty()) continue;
          List<String> consumes = invalidMethodMapping ? List.of() : strings(mapping, "consumes");
          Annotation operation = annotation(methodAnnotations, SWAGGER_OPERATION);
          RouteOwner owner = new RouteOwner(controller, implementation, apiMethod);
          RouteMapping declaration =
              new RouteMapping(
                  interfacePaths,
                  interfaceVerbs,
                  interfaceConsumes,
                  paths,
                  verbs,
                  consumes,
                  conditionalClass
                      || invalidMethodMapping
                      || hiddenApi
                      || mixed
                      || ambiguous
                      || genericConflict
                      || mixedTypeMapping
                      || hiddenOrConditional(methodAnnotations)
                      || hiddenOperation(methodAnnotations)
                      || mappingHasConditions(mapping),
                  string(operation, "summary"));
          routeCount = addRoutes(result, routeCount, owner, declaration);
          if (routeCount < 0) throw new IllegalArgumentException("controller route limit exceeded");
        }
      }
    }
    return List.copyOf(result);
  }

  private static int addRoutes(
      List<Route> result, int count, RouteOwner owner, RouteMapping mapping) {
    for (String classPath : mapping.classPaths()) {
      for (String methodPath : mapping.paths()) {
        String path = normalizePath(classPath, methodPath);
        for (String verb : mapping.verbs()) {
          if (!mapping.classVerbs().isEmpty() && !mapping.classVerbs().contains(verb)) continue;
          if (++count > MAX_ROUTES) return -1;
          if (safeRoutePath(path))
            result.add(
                new Route(
                    owner.description(),
                    verb,
                    path,
                    mapping.classConsumes(),
                    mapping.consumes(),
                    mapping.summary(),
                    mapping.conditional() || !staticPath(path),
                    owner.source()));
        }
      }
    }
    return count;
  }

  private static List<String> chooseTypeValues(List<String> concrete, List<String> api) {
    return concrete.isEmpty() ? api : concrete;
  }

  private static boolean bothConflict(List<String> concrete, List<String> api) {
    return !concrete.isEmpty()
        && !api.isEmpty()
        && !new HashSet<>(concrete).equals(new HashSet<>(api));
  }

  private static String methodKey(MethodModel method) {
    return method.methodName().stringValue() + method.methodType().stringValue();
  }

  static boolean isStaticRequest(OperationTemplate operation) {
    return operation.uriFrom().isEmpty()
        && staticPath(operation.uri())
        && operation.method().matches("(?i)GET|POST")
        && !operation.target().isBlank()
        && !(operation.method().equalsIgnoreCase("POST") && operation.uri().equals("/graphql"));
  }

  private static RequestSignature signature(SelectedOperation selected, TitleCatalog titles) {
    var operation = selected.operation();
    if (!isStaticRequest(operation) || titles.declared && !titles.title.equals(operation.target()))
      return null;
    RouteIdentity route =
        new RouteIdentity(
            operation.method().toUpperCase(java.util.Locale.ROOT),
            normalizePath("", operation.uri()));
    return new RequestSignature(route, operation.target(), mediaType(operation.contentType()));
  }

  private static void project(
      SelectedOperation selected,
      TitleCatalog titles,
      List<Route> candidates,
      Set<String> targets,
      Map<String, ClassModel> classes,
      List<OperationNote> notes) {
    if (!titles.declared && targets.size() != 1) return;
    if (candidates.size() != 1 || candidates.getFirst().conditional) return;
    Route route = candidates.getFirst();
    if (route.source instanceof InterfaceDeclaration
        && !route.path.equals(selected.operation().uri())) return;
    if (!route.summary.isBlank() && selected.slots().contains(new Summary())) {
      route.add(notes, selected, new Summary(), route.summary);
    }
    addInputNotes(notes, selected, route, classes);
    addModelNotes(notes, selected, route, classes);
  }

  private static void addInputNotes(
      List<OperationNote> notes,
      SelectedOperation selected,
      Route route,
      Map<String, ClassModel> classes) {
    List<List<Annotation>> parameterAnnotations =
        route
            .method
            .findAttribute(java.lang.classfile.Attributes.runtimeVisibleParameterAnnotations())
            .map(RuntimeVisibleParameterAnnotationsAttribute::parameterAnnotations)
            .orElse(List.of());
    List<String> parameterTypes =
        route.method.methodTypeSymbol().parameterList().stream()
            .map(type -> type.isClassOrInterface() ? className(type) : "")
            .toList();
    ClassModel body = null;
    int bodyParameters = 0;
    for (int i = 0; i < parameterAnnotations.size() && i < parameterTypes.size(); i++) {
      if (has(parameterAnnotations.get(i), REQUEST_BODY)
          && !hasOtherSpringBinding(parameterAnnotations.get(i))) {
        bodyParameters++;
        body = classes.get(parameterTypes.get(i));
      }
    }
    Set<String> bodyNames =
        selected.slots().stream()
            .filter(Input.class::isInstance)
            .map(Input.class::cast)
            .filter(input -> input.binding().in() == OperationInputLocation.BODY)
            .map(input -> input.binding().name())
            .collect(java.util.stream.Collectors.toSet());
    Map<String, FieldDescription> bodyFields =
        bodyParameters == 1 && body != null ? propertyIndex(body, true, bodyNames) : Map.of();
    for (Slot slot : selected.slots()) {
      if (!(slot instanceof Input input)) continue;
      OperationInputBinding binding = input.binding();
      if (binding.in() == OperationInputLocation.BODY) {
        if (!binding.name().matches("[A-Za-z_$][A-Za-z0-9_$]*")) continue;
        FieldDescription field = bodyFields.get(binding.name());
        if (field != null) route.add(notes, selected, slot, field.description);
        continue;
      }
      for (int i = 0; i < parameterAnnotations.size() && i < parameterTypes.size(); i++) {
        List<Annotation> annotations = parameterAnnotations.get(i);
        if (hasOtherSpringBinding(annotations)) continue;
        String location = parameterLocation(annotations);
        String name = parameterName(annotations);
        String documentedLocation = swaggerParameterLocation(annotations);
        boolean requestParam = has(annotations, SPRING_REQUEST_PARAM);
        if (requestParam) {
          if (!requestParamLocationMatches(
              binding.in(),
              selected.operation().method(),
              selected.operation().contentType(),
              route.classConsumes,
              route.consumes)) continue;
        } else if (!location.equals(normalizeLocation(binding.in()))) continue;
        if (!documentedLocation.isEmpty()
            && !documentedLocation.equals(normalizeLocation(binding.in()))) continue;
        if (!name.equals(binding.name())) continue;
        Annotation parameter = annotation(annotations, SWAGGER_PARAMETER);
        Annotation schema = annotation(annotations, SWAGGER_SCHEMA);
        if (bool(parameter, "hidden")
            || conflicts(string(parameter, "name"), name)
            || bool(schema, "hidden")
            || conflicts(string(schema, "name"), name)) continue;
        String description = string(parameter, "description");
        if (description.isBlank()) description = string(schema, "description");
        if (!description.isBlank()) route.add(notes, selected, slot, description);
      }
    }
  }

  private static boolean requestParamLocationMatches(
      OperationInputLocation location,
      String method,
      String contentType,
      List<String> classConsumes,
      List<String> methodConsumes) {
    if (location == OperationInputLocation.FORM) {
      String form = "application/x-www-form-urlencoded";
      return method.equalsIgnoreCase("POST")
          && mediaType(contentType).equals(form)
          && java.util.stream.Stream.concat(classConsumes.stream(), methodConsumes.stream())
              .map(OpenApiDescriptions::mediaType)
              .anyMatch(form::equals);
    }
    return location == OperationInputLocation.QUERY
        && method.equalsIgnoreCase("GET")
        && contentType.isBlank()
        && classConsumes.isEmpty()
        && methodConsumes.isEmpty();
  }

  private static boolean conflicts(String documented, String declared) {
    return !documented.isBlank() && !documented.equals(declared);
  }

  private static boolean hasOtherSpringBinding(List<Annotation> annotations) {
    return annotations.stream()
            .filter(annotation ->
                switch (annotation.className().stringValue()) {
                  case "Lorg/springframework/web/bind/annotation/RequestBody;",
                      "Lorg/springframework/web/bind/annotation/RequestHeader;",
                      "Lorg/springframework/web/bind/annotation/PathVariable;",
                      "Lorg/springframework/web/bind/annotation/CookieValue;",
                      SPRING_REQUEST_PARAM ->
                      true;
                  default -> false;
                })
            .count()
        > 1;
  }

  private static void addModelNotes(
      List<OperationNote> notes,
      SelectedOperation selected,
      Route route,
      Map<String, ClassModel> classes) {
    String responseType = responseType(route.method);
    ClassModel model = classes.get(responseType);
    if (model == null) return;
    Set<String> names =
        selected.slots().stream()
            .map(slot ->
                slot instanceof Expected expected
                    ? expected.pointer()
                    : slot instanceof Observed observed ? observed.pointer() : "")
            .filter(pointer -> pointer.startsWith("/") && pointer.indexOf('/', 1) < 0)
            .map(pointer -> unescapePointer(pointer.substring(1)))
            .filter(Objects::nonNull)
            .collect(java.util.stream.Collectors.toSet());
    Map<String, FieldDescription> fields = propertyIndex(model, false, names);
    for (Slot slot : selected.slots()) {
      String pointer =
          slot instanceof Expected expected
              ? expected.pointer()
              : slot instanceof Observed observed ? observed.pointer() : null;
      if (pointer == null || !pointer.startsWith("/") || pointer.indexOf('/', 1) >= 0) continue;
      String name = unescapePointer(pointer.substring(1));
      if (name == null) continue;
      FieldDescription field = fields.get(name);
      if (field != null) route.add(notes, selected, slot, field.description);
    }
  }

  private static Map<String, FieldDescription> propertyIndex(
      ClassModel model, boolean request, Set<String> selectedNames) {
    if (unsafeModelType(model)) return Map.of();
    RecordAttribute record =
        model.findAttribute(java.lang.classfile.Attributes.record()).orElse(null);
    Map<String, java.lang.classfile.FieldModel> fields = new HashMap<>();
    for (var field : model.fields()) {
      if (!field.flags().has(java.lang.reflect.AccessFlag.STATIC)) {
        fields.put(field.fieldName().stringValue(), field);
      }
    }
    Map<String, List<MethodModel>> methods = new HashMap<>();
    Map<String, Set<String>> jsonOwners = new HashMap<>();
    Map<String, List<ConstructorParameter>> constructors = new HashMap<>();
    for (var entry : fields.entrySet()) {
      addJsonOwners(jsonOwners, entry.getKey(), annotations(entry.getValue()));
    }
    for (MethodModel method : model.methods()) {
      String methodName = method.methodName().stringValue();
      methods.computeIfAbsent(methodName, ignored -> new ArrayList<>()).add(method);
      if (method.flags().has(java.lang.reflect.AccessFlag.STATIC)
          || method.flags().has(java.lang.reflect.AccessFlag.BRIDGE)
          || method.flags().has(java.lang.reflect.AccessFlag.SYNTHETIC)) continue;
      String propertyName = beanPropertyName(methodName);
      if (propertyName.isEmpty()
          && record != null
          && record.components().stream()
              .anyMatch(component -> component.name().stringValue().equals(methodName)))
        propertyName = methodName;
      if (!propertyName.isEmpty()) {
        addJsonOwners(jsonOwners, propertyName, annotations(method));
        for (int index = 0; index < method.methodTypeSymbol().parameterList().size(); index++) {
          addJsonOwners(jsonOwners, propertyName, parameterAnnotations(method, index));
        }
      }
      if (methodName.equals("<init>")) {
        for (int index = 0; index < method.methodTypeSymbol().parameterList().size(); index++) {
          List<Annotation> parameter = parameterAnnotations(method, index);
          if (record != null || parameter.stream().noneMatch(OpenApiDescriptions::propertyMetadata))
            continue;
          List<String> parameterNames = methodParameterNames(method);
          if (parameterNames.size() != method.methodTypeSymbol().parameterList().size()
              || parameterNames.get(index).isEmpty()) {
            return Map.of();
          }
          String constructorProperty = parameterNames.get(index);
          addJsonOwners(jsonOwners, constructorProperty, parameter);
          constructors
              .computeIfAbsent(constructorProperty, ignored -> new ArrayList<>())
              .add(new ConstructorParameter(methodParameterType(method, index), parameter));
        }
      }
    }
    if (record != null) {
      for (RecordComponentInfo component : record.components()) {
        addJsonOwners(jsonOwners, component.name().stringValue(), annotations(component));
      }
    }
    Map<String, FieldDescription> result = new HashMap<>();
    for (String name : selectedNames) {
      if (name.isEmpty()
          || jsonOwners.getOrDefault(name, Set.of()).stream()
              .anyMatch(owner -> !owner.equals(name))) continue;
      List<Annotation> metadata;
      if (record != null) {
        List<RecordComponentInfo> components =
            record.components().stream()
                .filter(component -> component.name().stringValue().equals(name))
                .toList();
        if (components.size() != 1) continue;
        metadata = recordMetadata(record, components.getFirst(), fields, methods);
      } else {
        var field = fields.get(name);
        if (field == null) continue;
        metadata =
            beanMetadata(name, field, methods, request, constructors.getOrDefault(name, List.of()));
        if (metadata == null) continue;
        if (constructors.getOrDefault(name, List.of()).stream()
            .anyMatch(parameter -> !memberType(field).equals(parameter.type()))) continue;
      }
      FieldDescription description = property(name, metadata, request);
      if (description != null) result.put(name, description);
    }
    return Map.copyOf(result);
  }

  private static boolean unsafeModelType(ClassModel model) {
    boolean recordType =
        model != null && model.findAttribute(java.lang.classfile.Attributes.record()).isPresent();
    if (model == null
        || model
            .superclass()
            .map(parent ->
                !parent.name().stringValue().equals("java/lang/Object")
                    && !(recordType && parent.name().stringValue().equals("java/lang/Record")))
            .orElse(false)
        || hiddenType(annotations(model))) return true;
    if (annotations(model).stream()
        .anyMatch(annotation ->
            !allowedPropertyAnnotation(annotation)
                || annotation.className().stringValue().equals(SWAGGER_SCHEMA)
                    && annotation.elements().stream()
                        .map(element -> element.name().stringValue())
                        .anyMatch(
                            element -> !Set.of("name", "description", "hidden").contains(element))))
      return true;
    for (MethodModel method : model.methods()) {
      if (!method.methodName().stringValue().equals("<init>")) continue;
      if (annotations(method).stream()
          .anyMatch(annotation -> !allowedPropertyAnnotation(annotation))) return true;
      for (int index = 0; index < method.methodTypeSymbol().parameterList().size(); index++) {
        if (parameterAnnotations(method, index).stream()
            .anyMatch(annotation -> !allowedPropertyAnnotation(annotation))) return true;
      }
    }
    return false;
  }

  private static List<Annotation> beanMetadata(
      String name,
      java.lang.classfile.FieldModel field,
      Map<String, List<MethodModel>> methods,
      boolean request,
      List<ConstructorParameter> constructors) {
    String type = field.fieldType().stringValue();
    String suffix = Character.toUpperCase(name.charAt(0)) + name.substring(1);
    List<MethodModel> namedGetters =
        methods.getOrDefault("get" + suffix, List.of()).stream()
            .filter(method ->
                !method.flags().has(java.lang.reflect.AccessFlag.STATIC)
                    && !method.flags().has(java.lang.reflect.AccessFlag.BRIDGE))
            .toList();
    List<MethodModel> getters =
        namedGetters.stream()
            .filter(method ->
                method.methodType().stringValue().equals("()" + type)
                    && method.flags().has(java.lang.reflect.AccessFlag.PUBLIC))
            .toList();
    if (namedGetters.size() != 1
        || getters.size() != 1
        || !memberType(field).equals(methodResultType(getters.getFirst()))) return null;
    List<Annotation> metadata = new ArrayList<>(annotations(field));
    metadata.addAll(annotations(getters.getFirst()));
    String setterName = "set" + suffix;
    List<MethodModel> namedSetters =
        methods.getOrDefault(setterName, List.of()).stream()
            .filter(method ->
                !method.flags().has(java.lang.reflect.AccessFlag.STATIC)
                    && !method.flags().has(java.lang.reflect.AccessFlag.BRIDGE))
            .toList();
    List<MethodModel> setters =
        namedSetters.stream()
            .filter(method ->
                method.methodType().stringValue().equals("(" + type + ")V")
                    && method.flags().has(java.lang.reflect.AccessFlag.PUBLIC))
            .toList();
    if (namedSetters.size() > 1
        || !namedSetters.isEmpty() && setters.size() != 1
        || request && setters.size() != 1) return null;
    if (!setters.isEmpty()) {
      MethodModel setter = setters.getFirst();
      if (!memberType(field).equals(methodParameterType(setter, 0))) return null;
      metadata.addAll(annotations(setter));
      metadata.addAll(parameterAnnotations(setter, 0));
    }
    if (constructors.size() > 1) return null;
    constructors.forEach(parameter -> metadata.addAll(parameter.annotations()));
    return metadata;
  }

  private static boolean propertyMetadata(Annotation annotation) {
    String type = annotation.className().stringValue();
    return type.equals(JSON_PROPERTY)
        || type.equals(SWAGGER_SCHEMA)
        || type.equals(SWAGGER_PARAMETER)
        || type.equals(HIDDEN);
  }

  private static List<String> methodParameterNames(MethodModel method) {
    return method
        .findAttribute(java.lang.classfile.Attributes.methodParameters())
        .map(MethodParametersAttribute::parameters)
        .orElse(List.of())
        .stream()
        .map(parameter -> parameter.name().map(entry -> entry.stringValue()).orElse(""))
        .toList();
  }

  private static boolean conflictingParameterMetadata(MethodModel implementation) {
    List<List<Annotation>> implemented =
        implementation
            .findAttribute(java.lang.classfile.Attributes.runtimeVisibleParameterAnnotations())
            .map(RuntimeVisibleParameterAnnotationsAttribute::parameterAnnotations)
            .orElse(List.of());
    return implemented.stream()
        .flatMap(List::stream)
        .anyMatch(OpenApiDescriptions::routeParameterMetadata);
  }

  private static boolean routeParameterMetadata(Annotation annotation) {
    String type = annotation.className().stringValue();
    return type.startsWith("Lorg/springframework/web/bind/annotation/")
        || type.equals(SWAGGER_PARAMETER)
        || type.equals(SWAGGER_SCHEMA)
        || type.equals(HIDDEN)
        || type.equals(JSON_PROPERTY);
  }

  private static List<Annotation> recordMetadata(
      RecordAttribute record,
      RecordComponentInfo component,
      Map<String, java.lang.classfile.FieldModel> fields,
      Map<String, List<MethodModel>> methods) {
    String name = component.name().stringValue();
    List<Annotation> metadata = new ArrayList<>(annotations(component));
    var field = fields.get(name);
    if (field != null) metadata.addAll(annotations(field));
    methods.getOrDefault(name, List.of()).stream()
        .filter(method -> method.methodType().stringValue().startsWith("()"))
        .findFirst()
        .ifPresent(method -> metadata.addAll(annotations(method)));
    int componentIndex = record.components().indexOf(component);
    for (MethodModel constructor : methods.getOrDefault("<init>", List.of())) {
      boolean canonical =
          constructor.methodTypeSymbol().parameterList().size() == record.components().size();
      for (int index = 0; canonical && index < record.components().size(); index++) {
        canonical =
            constructor
                .methodTypeSymbol()
                .parameterList()
                .get(index)
                .descriptorString()
                .equals(record.components().get(index).descriptor().stringValue());
      }
      if (canonical) {
        metadata.addAll(parameterAnnotations(constructor, componentIndex));
      }
    }
    return metadata;
  }

  private static String beanPropertyName(String method) {
    if (method.startsWith("get") && method.length() > 3)
      return Character.toLowerCase(method.charAt(3)) + method.substring(4);
    if (method.startsWith("set") && method.length() > 3)
      return Character.toLowerCase(method.charAt(3)) + method.substring(4);
    return "";
  }

  private static void addJsonOwners(
      Map<String, Set<String>> owners, String property, List<Annotation> annotations) {
    for (Annotation annotation : annotations) {
      if (annotation.className().stringValue().equals(JSON_PROPERTY)) {
        String name = string(annotation, "value");
        if (!name.isEmpty()) owners.computeIfAbsent(name, ignored -> new HashSet<>()).add(property);
      }
    }
  }

  private static FieldDescription property(
      String name, List<Annotation> metadata, boolean request) {
    if (metadata.stream().anyMatch(annotation -> !allowedPropertyAnnotation(annotation)))
      return null;
    for (Annotation annotation : metadata) {
      String type = annotation.className().stringValue();
      if (type.equals(SWAGGER_SCHEMA)) {
        if (bool(annotation, "hidden")
            || conflicts(string(annotation, "name"), name)
            || annotation.elements().stream()
                .map(element -> element.name().stringValue())
                .anyMatch(element ->
                    !Set.of("name", "description", "hidden", "requiredMode", "example")
                        .contains(element))) return null;
      } else if (type.equals(SWAGGER_PARAMETER)) {
        if (bool(annotation, "hidden")
            || conflicts(string(annotation, "name"), name)
            || !swaggerParameterLocation(annotation).isEmpty()) return null;
      } else if (type.equals(JSON_PROPERTY)) {
        if (conflicts(string(annotation, "value"), name) || !neutralJsonProperty(annotation))
          return null;
      }
    }
    List<String> descriptions =
        metadata.stream()
            .filter(annotation -> annotation.className().stringValue().equals(SWAGGER_SCHEMA))
            .map(annotation -> string(annotation, "description"))
            .filter(description -> !description.isBlank())
            .distinct()
            .toList();
    return descriptions.size() == 1 ? new FieldDescription(descriptions.getFirst()) : null;
  }

  private static boolean allowedPropertyAnnotation(Annotation annotation) {
    String type = annotation.className().stringValue();
    return type.equals(SWAGGER_SCHEMA)
        || type.equals(SWAGGER_PARAMETER)
        || type.equals(JSON_PROPERTY)
        || type.equals(VALID)
        || type.equals(NOT_NULL)
        || type.equals("Ljakarta/annotation/Generated;")
        || type.equals("Lorg/springframework/lang/Nullable;");
  }

  private static boolean neutralJsonProperty(Annotation annotation) {
    if (annotation.elements().stream()
        .map(element -> element.name().stringValue())
        .anyMatch(name -> !Set.of("value", "access").contains(name))) return false;
    String access = enumName(annotation, "access");
    return access.isEmpty() || access.equals("AUTO");
  }

  private static String memberType(java.lang.classfile.FieldModel field) {
    return field
        .findAttribute(java.lang.classfile.Attributes.signature())
        .map(SignatureAttribute::asTypeSignature)
        .map(Signature::signatureString)
        .orElse(field.fieldType().stringValue());
  }

  private static String methodResultType(MethodModel method) {
    return method
        .findAttribute(java.lang.classfile.Attributes.signature())
        .map(SignatureAttribute::asMethodSignature)
        .map(java.lang.classfile.MethodSignature::result)
        .map(Signature::signatureString)
        .orElse(method.methodTypeSymbol().returnType().descriptorString());
  }

  private static String methodParameterType(MethodModel method, int index) {
    var signature =
        method
            .findAttribute(java.lang.classfile.Attributes.signature())
            .map(SignatureAttribute::asMethodSignature);
    if (signature.isPresent()) {
      return index < signature.get().arguments().size()
          ? signature.get().arguments().get(index).signatureString()
          : "";
    }
    return index < method.methodTypeSymbol().parameterList().size()
        ? method.methodTypeSymbol().parameterList().get(index).descriptorString()
        : "";
  }

  private static List<Annotation> parameterAnnotations(MethodModel method, int parameter) {
    List<List<Annotation>> values =
        method
            .findAttribute(java.lang.classfile.Attributes.runtimeVisibleParameterAnnotations())
            .map(RuntimeVisibleParameterAnnotationsAttribute::parameterAnnotations)
            .orElse(List.of());
    return parameter < values.size() ? values.get(parameter) : List.of();
  }

  private static String responseType(MethodModel method) {
    var signature =
        method
            .findAttribute(java.lang.classfile.Attributes.signature())
            .map(SignatureAttribute::asMethodSignature)
            .map(java.lang.classfile.MethodSignature::result);
    if (signature.isPresent()) {
      if (!(signature.get() instanceof Signature.ClassTypeSig result)) return "";
      if (!result.className().equals(RESPONSE_ENTITY)) return className(result.classDesc());
      if (result.typeArgs().size() != 1
          || !(result.typeArgs().getFirst() instanceof Signature.TypeArg.Bounded argument)
          || argument.wildcardIndicator() != Signature.TypeArg.Bounded.WildcardIndicator.NONE
          || !(argument.boundType() instanceof Signature.ClassTypeSig wrapped)
          || !wrapped.typeArgs().isEmpty()) return "";
      return className(wrapped.classDesc());
    }
    var result = method.methodTypeSymbol().returnType();
    return result.isClassOrInterface() ? className(result) : "";
  }

  private static String className(java.lang.constant.ClassDesc type) {
    return type.packageName().isEmpty()
        ? type.displayName()
        : type.packageName() + "." + type.displayName();
  }

  private static String parameterLocation(List<Annotation> annotations) {
    if (has(annotations, "Lorg/springframework/web/bind/annotation/RequestHeader;"))
      return "HEADER";
    if (has(annotations, "Lorg/springframework/web/bind/annotation/PathVariable;")) return "PATH";
    if (has(annotations, "Lorg/springframework/web/bind/annotation/CookieValue;")) return "COOKIE";
    if (has(annotations, "Lorg/springframework/web/bind/annotation/RequestParam;")) return "";
    return "";
  }

  private static String parameterName(List<Annotation> annotations) {
    for (String descriptor :
        List.of(
            "Lorg/springframework/web/bind/annotation/RequestHeader;",
            "Lorg/springframework/web/bind/annotation/PathVariable;",
            "Lorg/springframework/web/bind/annotation/CookieValue;",
            "Lorg/springframework/web/bind/annotation/RequestParam;")) {
      Annotation annotation = annotation(annotations, descriptor);
      String name = string(annotation, "name");
      String value = string(annotation, "value");
      if (!name.isBlank() && !value.isBlank() && !name.equals(value)) return "";
      if (name.isBlank()) name = value;
      if (!name.isBlank()) return name;
    }
    if (annotations.stream()
        .anyMatch(annotation ->
            List.of(
                    "Lorg/springframework/web/bind/annotation/RequestHeader;",
                    "Lorg/springframework/web/bind/annotation/PathVariable;",
                    "Lorg/springframework/web/bind/annotation/CookieValue;",
                    SPRING_REQUEST_PARAM)
                .contains(annotation.className().stringValue()))) return "";
    Annotation swagger = annotation(annotations, SWAGGER_PARAMETER);
    String name = string(swagger, "name");
    return name;
  }

  private static String swaggerParameterLocation(List<Annotation> annotations) {
    return swaggerParameterLocation(annotation(annotations, SWAGGER_PARAMETER));
  }

  private static String swaggerParameterLocation(Annotation parameter) {
    AnnotationValue value = value(parameter, "in");
    if (value instanceof AnnotationValue.OfEnum enumeration) {
      String location = enumeration.constantName().stringValue();
      return location.equals("DEFAULT") ? "" : location;
    }
    return "";
  }

  private static boolean isSpringMapping(Annotation annotation) {
    String type = annotation.className().stringValue();
    return type.startsWith("Lorg/springframework/web/bind/annotation/") && type.endsWith("Mapping;")
        || type.startsWith("Lorg/springframework/web/service/annotation/")
            && type.endsWith("Exchange;");
  }

  private static boolean conflictingMappings(
      List<Annotation> annotations, List<Annotation> supported) {
    // Count all Spring declarations. Filtering to GET/POST first can hide a competing mapping.
    return supported.size() > 1
        || annotations.stream().filter(OpenApiDescriptions::isSpringMapping).count()
            != supported.size()
        || supported.stream().anyMatch(OpenApiDescriptions::conflictingPathAliases);
  }

  private static List<Annotation> mappings(List<Annotation> annotations) {
    return annotations.stream()
        .filter(annotation -> {
          String type = annotation.className().stringValue();
          return type.equals(REQUEST_MAPPING)
              || type.equals(GET_MAPPING)
              || type.equals(POST_MAPPING);
        })
        .toList();
  }

  private static List<String> mappedPaths(List<Annotation> mappings) {
    return mappings.stream().flatMap(mapping -> paths(mapping).stream()).distinct().toList();
  }

  private static List<String> mappedVerbs(List<Annotation> mappings) {
    return mappings.stream().flatMap(mapping -> verbs(mapping).stream()).distinct().toList();
  }

  private static List<String> verbs(Annotation mapping) {
    if (mapping == null) return List.of();
    String descriptor = mapping.className().stringValue();
    if (descriptor.equals(GET_MAPPING)) return List.of("GET");
    if (descriptor.equals(POST_MAPPING)) return List.of("POST");
    List<String> result = new ArrayList<>();
    for (AnnotationValue value : array(mapping, "method")) {
      if (value instanceof AnnotationValue.OfEnum enumeration) {
        String name = enumeration.constantName().stringValue();
        if (name.equals("GET") || name.equals("POST")) result.add(name);
      }
    }
    if (result.isEmpty() && array(mapping, "method").isEmpty()) return List.of("GET", "POST");
    return result.stream().distinct().toList();
  }

  private static List<String> typeVerbs(Annotation mapping) {
    if (mapping == null) return List.of();
    if (mapping.className().stringValue().equals(GET_MAPPING)) return List.of("GET");
    if (mapping.className().stringValue().equals(POST_MAPPING)) return List.of("POST");
    if (array(mapping, "method").isEmpty()) return List.of();
    return verbs(mapping);
  }

  private static List<String> paths(Annotation mapping) {
    return java.util.stream.Stream.concat(
            strings(mapping, "path").stream(), strings(mapping, "value").stream())
        .filter(value -> !value.isBlank())
        .distinct()
        .toList();
  }

  private static boolean conflictingPathAliases(Annotation mapping) {
    if (mapping == null) return false;
    List<String> path =
        strings(mapping, "path").stream().filter(value -> !value.isBlank()).distinct().toList();
    List<String> value =
        strings(mapping, "value").stream().filter(item -> !item.isBlank()).distinct().toList();
    return !path.isEmpty() && !value.isEmpty() && !path.equals(value);
  }

  private static boolean mappingHasConditions(Annotation mapping) {
    return !strings(mapping, "headers").isEmpty()
        || !strings(mapping, "params").isEmpty()
        || !string(mapping, "version").isBlank();
  }

  private static boolean contentTypeMatches(String selected, List<String> accepted) {
    String normalized = mediaType(selected);
    if (accepted.isEmpty()) return true;
    return accepted.stream().map(OpenApiDescriptions::mediaType).anyMatch(normalized::equals);
  }

  private static String mediaType(String value) {
    return value == null ? "" : value.trim().toLowerCase(java.util.Locale.ROOT);
  }

  private static String normalizePath(String base, String path) {
    String left = base == null ? "" : base;
    String right = path == null ? "" : path;
    if (left.endsWith("/")) left = left.substring(0, left.length() - 1);
    if (right.startsWith("/")) right = right.substring(1);
    String joined = left + (left.isEmpty() || right.isEmpty() ? "" : "/") + right;
    if (joined.startsWith("/")) joined = joined.substring(1);
    return joined.isEmpty() ? "/" : "/" + joined;
  }

  private static boolean staticPath(String path) {
    return path != null
        && !path.isBlank()
        && path.startsWith("/")
        && !path.matches(".*[{}*?${}].*")
        && !path.contains("//")
        && path.length() <= 512
        && path.chars().noneMatch(Character::isISOControl);
  }

  private static boolean safeRoutePath(String path) {
    return path != null
        && !path.isBlank()
        && path.startsWith("/")
        && !path.contains("//")
        && path.length() <= 512
        && path.chars().noneMatch(Character::isISOControl);
  }

  private static boolean routeMayMatch(RouteIdentity route, RouteIdentity selected) {
    if (!route.method().equals(selected.method())) return false;
    if (route.path().equals(selected.path())) return true;
    if (stripTrailingSlash(route.path()).equals(stripTrailingSlash(selected.path()))) return true;
    String[] patterns = route.path().substring(1).split("/", -1);
    String[] path = selected.path().substring(1).split("/", -1);
    int patternIndex = 0;
    int pathIndex = 0;
    while (patternIndex < patterns.length && pathIndex < path.length) {
      String segment = patterns[patternIndex];
      if (segment.equals("**") || segment.startsWith("{*") && segment.endsWith("}")) return true;
      if (!pathSegmentMayMatch(segment, path[pathIndex])) return false;
      patternIndex++;
      pathIndex++;
    }
    return patternIndex == patterns.length && pathIndex == path.length
        || patternIndex == patterns.length - 1 && patterns[patternIndex].equals("**");
  }

  private static String stripTrailingSlash(String path) {
    return path.length() > 1 && path.endsWith("/") ? path.substring(0, path.length() - 1) : path;
  }

  private static boolean pathSegmentMayMatch(String pattern, String value) {
    return pattern.equals(value)
        || pattern.startsWith("{") && pattern.endsWith("}")
        || pattern.indexOf('*') >= 0
        || pattern.indexOf('?') >= 0;
  }

  private static boolean isController(List<Annotation> annotations) {
    return has(annotations, REST_CONTROLLER)
        || (has(annotations, CONTROLLER) && has(annotations, RESPONSE_BODY));
  }

  private static boolean hiddenOrConditional(List<Annotation> annotations) {
    return annotations.stream()
        .anyMatch(annotation -> {
          String descriptor = annotation.className().stringValue();
          String simple =
              descriptor.substring(descriptor.lastIndexOf('/') + 1, descriptor.length() - 1);
          return descriptor.equals(HIDDEN)
              || simple.startsWith("Conditional")
              || simple.equals("Profile");
        });
  }

  private static boolean hiddenOperation(List<Annotation> annotations) {
    return bool(annotation(annotations, SWAGGER_OPERATION), "hidden");
  }

  private static boolean hiddenType(List<Annotation> annotations) {
    return has(annotations, HIDDEN)
        || hiddenOperation(annotations)
        || bool(annotation(annotations, SWAGGER_SCHEMA), "hidden");
  }

  private static String normalizeLocation(OperationInputLocation location) {
    return switch (location) {
      case HEADER -> "HEADER";
      case PATH -> "PATH";
      case FORM -> "FORM";
      case QUERY -> "QUERY";
      case BODY -> "BODY";
      case ARGUMENT -> "";
    };
  }

  private static String unescapePointer(String value) {
    StringBuilder result = new StringBuilder();
    for (int i = 0; i < value.length(); i++) {
      char c = value.charAt(i);
      if (c != '~') result.append(c);
      else if (i + 1 < value.length() && value.charAt(i + 1) == '0') {
        result.append('~');
        i++;
      } else if (i + 1 < value.length() && value.charAt(i + 1) == '1') {
        result.append('/');
        i++;
      } else return null;
    }
    return result.toString();
  }

  private static List<Annotation> annotations(java.lang.classfile.AttributedElement element) {
    return element
        .findAttribute(java.lang.classfile.Attributes.runtimeVisibleAnnotations())
        .map(RuntimeVisibleAnnotationsAttribute::annotations)
        .orElse(List.of());
  }

  private static Annotation annotation(
      java.lang.classfile.AttributedElement element, String descriptor) {
    return annotation(annotations(element), descriptor);
  }

  private static Annotation annotation(List<Annotation> annotations, String descriptor) {
    return annotations.stream()
        .filter(item -> item.className().stringValue().equals(descriptor))
        .findFirst()
        .orElse(null);
  }

  private static boolean has(List<Annotation> annotations, String descriptor) {
    return annotation(annotations, descriptor) != null;
  }

  private static Annotation nested(Annotation annotation, String element) {
    AnnotationValue value = value(annotation, element);
    return value instanceof AnnotationValue.OfAnnotation nested ? nested.annotation() : null;
  }

  private static String string(Annotation annotation, String element) {
    AnnotationValue value = value(annotation, element);
    return value instanceof AnnotationValue.OfString text ? text.stringValue() : "";
  }

  private static String enumName(Annotation annotation, String element) {
    AnnotationValue value = value(annotation, element);
    return value instanceof AnnotationValue.OfEnum enumeration
        ? enumeration.constantName().stringValue()
        : "";
  }

  private static boolean bool(Annotation annotation, String element) {
    AnnotationValue value = value(annotation, element);
    return value instanceof AnnotationValue.OfBoolean bool && bool.booleanValue();
  }

  private static List<String> strings(Annotation annotation, String element) {
    AnnotationValue value = value(annotation, element);
    if (value instanceof AnnotationValue.OfString text) return List.of(text.stringValue());
    if (!(value instanceof AnnotationValue.OfArray array)) return List.of();
    return array.values().stream()
        .filter(AnnotationValue.OfString.class::isInstance)
        .map(AnnotationValue.OfString.class::cast)
        .map(AnnotationValue.OfString::stringValue)
        .toList();
  }

  private static List<AnnotationValue> array(Annotation annotation, String element) {
    AnnotationValue value = value(annotation, element);
    return value instanceof AnnotationValue.OfArray array ? array.values() : List.of();
  }

  private static AnnotationValue value(Annotation annotation, String element) {
    if (annotation == null) return null;
    return annotation.elements().stream()
        .filter(item -> item.name().stringValue().equals(element))
        .map(AnnotationElement::value)
        .findFirst()
        .orElse(null);
  }

  private record FieldDescription(String description) {}

  private record ConstructorParameter(String type, List<Annotation> annotations) {}

  private sealed interface Source permits ControllerMethod, InterfaceDeclaration {}

  private record ControllerMethod(String handler) implements Source {}

  private record InterfaceDeclaration(String type, String method) implements Source {}

  private record Route(
      MethodModel method,
      String httpMethod,
      String path,
      List<String> classConsumes,
      List<String> consumes,
      String summary,
      boolean conditional,
      Source source) {
    void add(List<OperationNote> notes, SelectedOperation operation, Slot slot, String text) {
      var note =
          switch (source) {
            case ControllerMethod ignored ->
                OperationNote.create(operation.site(), slot, Origin.OPENAPI, text);
            case InterfaceDeclaration api ->
                OperationNote.fromOpenApiInterface(
                    operation.site(), slot, text, api.type(), api.method());
          };
      note.ifPresent(notes::add);
    }

    boolean accepts(String mediaType) {
      return (classConsumes.isEmpty() || contentTypeMatches(mediaType, classConsumes))
          && contentTypeMatches(mediaType, consumes);
    }
  }

  private record RouteOwner(MethodModel description, Source source) {
    RouteOwner(ClassModel type, MethodModel implementation, MethodModel description) {
      this(description, new ControllerMethod(handler(type, implementation)));
    }

    static RouteOwner declaration(ClassModel type, MethodModel method) {
      String name = type.thisClass().name().stringValue();
      return new RouteOwner(
          method,
          new InterfaceDeclaration(
              name.substring(name.lastIndexOf('/') + 1), method.methodName().stringValue()));
    }
  }

  private record RouteMapping(
      List<String> classPaths,
      List<String> classVerbs,
      List<String> classConsumes,
      List<String> paths,
      List<String> verbs,
      List<String> consumes,
      boolean conditional,
      String summary) {}

  private static String handler(ClassModel owner, MethodModel method) {
    return owner.thisClass().name().stringValue().replace('/', '.')
        + "#"
        + method.methodName().stringValue()
        + method.methodType().stringValue();
  }

  private static String genericSignature(MethodModel method) {
    return method
        .findAttribute(java.lang.classfile.Attributes.signature())
        .map(SignatureAttribute::signature)
        .map(entry -> entry.stringValue())
        .orElse("");
  }

  private record RouteIdentity(String method, String path) {}

  private record RequestSignature(RouteIdentity route, String target, String mediaType) {}

  private record TitleCatalog(boolean declared, boolean invalid, String title) {}

  private static RouteIdentity identity(Route route) {
    return new RouteIdentity(route.httpMethod(), route.path());
  }
}
