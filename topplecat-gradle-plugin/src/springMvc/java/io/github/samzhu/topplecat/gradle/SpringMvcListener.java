package io.github.samzhu.topplecat.gradle;

import io.github.samzhu.topplecat.gradle.MvcObservation.Query;
import io.github.samzhu.topplecat.junit.ToppleAcceptanceTest;
import io.github.samzhu.topplecat.junit.ToppleJunit;
import java.io.File;
import java.io.IOException;
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.http.server.PathContainer;
import org.springframework.test.context.TestContext;
import org.springframework.test.context.TestExecutionListener;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import tools.jackson.databind.json.JsonMapper;

public final class SpringMvcListener implements TestExecutionListener {
  private static final Run RUN = loadRun();

  private record Run(Path directory, MvcObservation.Plan plan, List<Path> mainClasses) {}

  private static Run loadRun() {
    try {
      if (!"PUBLIC_ONLY".equals(System.getProperty(ToppleJunit.CASE_EXECUTION_SCOPE_PROPERTY))) {
        return null;
      }
      var events = Path.of(System.getProperty(ToppleJunit.NARRATIVE_EVENTS_FILE_PROPERTY));
      Path directory = events.toAbsolutePath().normalize().getParent();
      var file = directory.resolve(MvcObservation.PLAN_FILE);
      if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) return null;
      byte[] bytes;
      try (var in = Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS)) {
        bytes = in.readNBytes(MvcObservation.MAX_BYTES + 1);
      }
      if (bytes.length > MvcObservation.MAX_BYTES) return null;
      var plan = JsonMapper.shared().readValue(bytes, MvcObservation.Plan.class);
      if (!plan.runId().equals(Files.readString(directory.resolve("run-id")).trim())) return null;
      var roots = new ArrayList<Path>();
      var configured = System.getProperty(MvcObservation.MAIN_CLASSES_PROPERTY, "");
      for (String value : configured.split(Pattern.quote(File.pathSeparator))) {
        if (!value.isBlank() && Files.isDirectory(Path.of(value)))
          roots.add(Path.of(value).toRealPath());
      }
      return roots.isEmpty() ? null : new Run(directory, plan, List.copyOf(roots));
    } catch (IOException | RuntimeException | LinkageError unavailable) {
      return null;
    }
  }

  @Override
  public void beforeTestExecution(TestContext context) {
    if (RUN == null) return;
    MvcObservation observation;
    try {
      Method test = context.getTestMethod();
      var acceptance = test.getAnnotation(ToppleAcceptanceTest.class);
      if (acceptance == null) return;
      var lookup = RUN.plan().byAc().get(acceptance.value());
      if (lookup == null || !lookup.acceptanceMethod().equals(jvmIdentity(test))) return;
      var registry = initializedRegistry(context);
      if (registry == null) return;
      var registered = registry.getHandlerMethods();
      var bindings = new ArrayList<MvcObservation.Binding>();
      for (Query query : lookup.queries()) {
        String handler = routeHandler(query, registered);
        bindings.add(new MvcObservation.Binding(query.stepIndex(), query.operationId(), handler));
      }
      observation =
          new MvcObservation(
              RUN.plan().runId(),
              RUN.plan().publicDigest(),
              acceptance.value(),
              lookup.acceptanceMethod(),
              bindings);
    } catch (IOException | URISyntaxException | RuntimeException | LinkageError unavailable) {
      return;
    }
    observation.writeIfAvailable(RUN.directory());
  }

  private static RequestMappingHandlerMapping initializedRegistry(TestContext context) {
    if (!context.hasApplicationContext()
        || !(context.getApplicationContext() instanceof ConfigurableApplicationContext application)
        || !application.isActive()) return null;
    var beans = application.getBeanFactory();
    RequestMappingHandlerMapping registry = null;
    for (String name : beans.getSingletonNames()) {
      if (!beans.containsSingleton(name) || beans.isCurrentlyInCreation(name)) continue;
      if (!(beans.getSingleton(name) instanceof RequestMappingHandlerMapping candidate)) continue;
      if (registry != null || candidate.getClass() != RequestMappingHandlerMapping.class)
        return null;
      registry = candidate;
    }
    return registry;
  }

  private static String routeHandler(Query query, Map<RequestMappingInfo, HandlerMethod> registered)
      throws IOException, URISyntaxException {
    var method = RequestMethod.valueOf(query.method());
    var path = PathContainer.parsePath(query.path());
    HandlerMethod handler = null;
    for (var entry : registered.entrySet()) {
      var mapping = entry.getKey();
      var methods = mapping.getMethodsCondition().getMethods();
      if (!methods.isEmpty() && !methods.contains(method)) continue;
      var paths = mapping.getPathPatternsCondition();
      if (paths == null) return "";
      if (paths.getPatterns().stream().noneMatch(pattern -> pattern.matches(path))) continue;
      if (handler != null
          || !methods.equals(Set.of(method))
          || !mapping.getDirectPaths().contains(query.path())
          || !safeConditions(mapping, query.contentType())) return "";
      handler = entry.getValue();
    }
    if (handler == null || handler.getBeanType() != handler.getMethod().getDeclaringClass())
      return "";
    var source = handler.getBeanType().getProtectionDomain().getCodeSource();
    if (source == null
        || !"file".equals(source.getLocation().getProtocol())
        || !RUN.mainClasses().contains(Path.of(source.getLocation().toURI()).toRealPath()))
      return "";
    return jvmIdentity(handler.getMethod());
  }

  private static boolean safeConditions(RequestMappingInfo mapping, String contentType) {
    if (!mapping.getParamsCondition().getExpressions().isEmpty()
        || !mapping.getHeadersCondition().getExpressions().isEmpty()
        || mapping.getVersionCondition() != null
            && mapping.getVersionCondition().getVersion() != null
        || mapping.getCustomCondition() != null) return false;
    var consumes = mapping.getConsumesCondition().getExpressions();
    if (!consumes.isEmpty()) {
      var type = consumes.iterator().next();
      if (consumes.size() != 1
          || type.isNegated()
          || !type.getMediaType().toString().equalsIgnoreCase(contentType)) return false;
    }
    var produces = mapping.getProducesCondition().getExpressions();
    if (produces.isEmpty()) return true;
    var type = produces.iterator().next();
    return produces.size() == 1 && !type.isNegated() && type.getMediaType().isConcrete();
  }

  private static String jvmIdentity(Method method) {
    return method.getDeclaringClass().getName()
        + "#"
        + method.getName()
        + MethodType.methodType(method.getReturnType(), method.getParameterTypes())
            .descriptorString();
  }
}
