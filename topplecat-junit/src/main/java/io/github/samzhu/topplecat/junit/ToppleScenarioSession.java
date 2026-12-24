package io.github.samzhu.topplecat.junit;

import io.github.samzhu.topplecat.core.EvidenceValue;
import io.github.samzhu.topplecat.core.OperationCheckTemplate;
import io.github.samzhu.topplecat.core.OperationInputBinding;
import io.github.samzhu.topplecat.core.OperationResult;
import io.github.samzhu.topplecat.core.OperationResultStatus;
import io.github.samzhu.topplecat.core.ScenarioStage;
import io.github.samzhu.topplecat.core.ScenarioTemplate;
import io.github.samzhu.topplecat.core.StepPhase;
import io.github.samzhu.topplecat.core.StepTemplate;
import io.github.samzhu.topplecat.core.ToppleCatException;
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.Callable;
import org.opentest4j.TestAbortedException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.JsonNodeFactory;

/**
 * Internal, per-row execution guard for compiler-described new-style Scenarios.
 *
 * <p>The descriptor, rather than a runtime method call, determines every accepted phase, Stage, and
 * canonical Step identity. This type intentionally has no report model or global ThreadLocal.
 */
final class ToppleScenarioSession implements ToppleScenario.Selector, AutoCloseable {
  private static final JsonMapper JSON = JsonMapper.builder().build();

  enum State {
    READY,
    ARMED,
    ACTIVE,
    FAILED,
    CLOSED
  }

  record Invocation(String stepId, StepPhase phase, String status, int attachmentCount) {}

  private final ScenarioTemplate descriptor;
  private final ToppleScenario scenario = new ToppleScenario();
  private final StageProxyFactory factory;
  private final Map<Integer, ToppleStage> stagesByPosition = new LinkedHashMap<>();
  private final Map<Object, StageProxyFactory.Binding> bindings = new IdentityHashMap<>();
  private final List<Invocation> invocations = new ArrayList<>();
  private State state = State.READY;
  private Selector selector;
  private Active active;
  private ToppleNarrative.Session narrative;
  private CaseEvidence caseEvidence;
  private Thread invocationThread;
  private int nextStep;

  ToppleScenarioSession(ScenarioTemplate descriptor, StageProxyFactory factory) {
    this.descriptor = Objects.requireNonNull(descriptor, "descriptor");
    this.factory = Objects.requireNonNull(factory, "factory");
    scenario.bind(this);
  }

  ToppleScenario scenario() {
    return scenario;
  }

  <T extends ToppleStage> T stage(int parameterIndex, Class<T> stageType) {
    ensureOpen();
    ScenarioStage expected =
        descriptor.stageParameters().stream()
            .filter(stage -> stage.parameterIndex() == parameterIndex)
            .findFirst()
            .orElseThrow(() ->
                new ToppleCatException(
                    "The compiler descriptor does not declare a Stage at parameter position "
                        + parameterIndex
                        + "."));
    if (!expected.stageBinaryName().equals(stageType.getName())) {
      throw new ToppleCatException(
          "The compiler descriptor expects Stage "
              + expected.stageBinaryName()
              + " at parameter position "
              + parameterIndex
              + ", not "
              + stageType.getName()
              + ".");
    }
    @SuppressWarnings("unchecked")
    T existing = (T) stagesByPosition.get(parameterIndex);
    if (existing != null) {
      return existing;
    }
    T proxy = factory.create(stageType, this);
    stagesByPosition.put(parameterIndex, proxy);
    return proxy;
  }

  @Override
  public synchronized <T extends ToppleStage> T select(StepPhase phase, T stage) {
    ensureInvocationThread();
    ensureOpen();
    if (state != State.READY || selector != null || active != null) {
      fail("A phase selector requires a Ready Scenario session.");
    }
    StageProxyFactory.Binding binding = bindings.get(stage);
    if (binding == null || binding.session() != this) {
      fail("A Scenario selector requires a Stage proxy from the same acceptance invocation.");
    }
    selector = new Selector(phase, binding);
    state = State.ARMED;
    return stage;
  }

  Object intercept(
      StageProxyFactory.Binding binding, Method origin, Object[] arguments, Callable<?> superCall)
      throws Throwable {
    StepTemplate expected;
    CapturedArguments capturedArguments = null;
    String canonical;
    boolean nested;
    synchronized (this) {
      ensureInvocationThread();
      ensureOpen();
      nested = state == State.ACTIVE;
      if (nested) {
        expected = null;
        canonical = "";
      } else {
        if (state != State.ARMED || selector == null) {
          fail("A top-level Stage method requires one armed Scenario phase selector.");
        }
        if (nextStep >= descriptor.steps().size()) {
          fail("The Scenario has no remaining compiler-described Step to consume.");
        }
        expected = descriptor.steps().get(nextStep);
        canonical = canonicalStepId(binding.authorStage(), origin);
        if (selector.binding() != binding
            || selector.phase() != expected.phase()
            || !expected.stageBinaryName().equals(binding.authorStage().getName())
            || !expected.stepId().equals(canonical)) {
          fail(
              "The armed selector does not match the next compiler-described phase, Stage, and"
                  + " Step identity.");
        }
        selector = null;
        active = new Active(binding, expected);
        try {
          capturedArguments =
              captureArguments(arguments == null ? new Object[0] : arguments, expected);
          if (caseEvidence != null) {
            caseEvidence.captureInputs(expected, capturedArguments.raw());
          } else if (expected.operations().stream()
                  .anyMatch(operation -> !operation.inputs().isEmpty())
              || !expected.checks().isEmpty()) {
            fail("Operation evidence requires a case-bound Scenario session.");
          }
        } catch (RuntimeException exception) {
          clearTo(State.FAILED);
          throw exception;
        }
        state = State.ACTIVE;
      }
    }
    if (nested) {
      return superCall.call();
    }
    CapturedArguments stepArguments =
        Objects.requireNonNull(capturedArguments, "capturedArguments");
    try {
      if (narrative != null) {
        narrative.beginScenarioStep(canonical, stepArguments.displayed(), expected);
      }
      Object result = superCall.call();
      evaluateChecks(expected);
      rethrowCapturedComparisonFailure();
      if (caseEvidence != null) {
        caseEvidence.completeOperations(expected);
      }
      synchronized (this) {
        invocations.add(
            new Invocation(canonical, expected.phase(), "PASS", active.attachmentCount()));
      }
      if (narrative != null) {
        narrative.finishScenarioStep(null);
      }
      synchronized (this) {
        nextStep++;
        clearTo(State.READY);
      }
      return result;
    } catch (Throwable throwable) {
      synchronized (this) {
        invocations.add(
            new Invocation(
                canonical,
                expected.phase(),
                throwable instanceof TestAbortedException ? "ABORT" : "FAIL",
                active == null ? 0 : active.attachmentCount()));
      }
      if (narrative != null) {
        narrative.finishScenarioStep(throwable);
      }
      synchronized (this) {
        nextStep++;
        clearTo(State.FAILED);
      }
      throw throwable;
    }
  }

  synchronized StageProxyFactory.Binding register(ToppleStage proxy, Class<?> authorStage) {
    ensureOpen();
    StageProxyFactory.Binding binding =
        new StageProxyFactory.Binding(
            this, proxy, Objects.requireNonNull(authorStage, "authorStage"));
    bindings.put(proxy, binding);
    proxy.bindStep(
        attachment -> attach(binding, attachment),
        (operationId, projection) -> observe(binding, operationId, projection));
    return binding;
  }

  private synchronized void attach(StageProxyFactory.Binding binding, ToppleAttachment attachment) {
    ensureInvocationThread();
    if (state != State.ACTIVE || active == null || active.binding != binding) {
      fail("ToppleStep.attach(...) requires an active compiler-described Step.");
    }
    ToppleAttachment accepted = Objects.requireNonNull(attachment, "attachment");
    active.attachments.add(accepted);
    if (narrative != null) {
      narrative.attach(accepted);
    }
  }

  synchronized void bindCase(ToppleCase testCase) {
    // This runs inside JUnit's invocation interceptor, before user acceptance code starts. Capture
    // that owner now so a first selector/Step dispatched to another thread cannot execute its body.
    ensureOpen();
    ensureInvocationThread();
    if (narrative != null) {
      throw new ToppleCatException("ToppleScenario is already bound to a case invocation.");
    }
    narrative =
        ToppleNarrative.startScenario(Objects.requireNonNull(testCase, "testCase"), descriptor);
    caseEvidence = new CaseEvidence(testCase.inputSnapshots());
    Map<String, String> expectedOperations = new LinkedHashMap<>();
    descriptor.steps().stream()
        .flatMap(step -> step.operations().stream())
        .forEach(operation ->
            operation
                .expected()
                .forEach(key -> {
                  String previous = expectedOperations.putIfAbsent(key, operation.id());
                  if (previous != null && !previous.equals(operation.id())) {
                    throw new ToppleCatException(
                        "Expected key " + key + " maps to more than one operation.");
                  }
                }));
    testCase.bindRuntimeEvidence(
        narrative::recordComparison,
        this::recordOperationResult,
        expectedOperations,
        this::requireExpectedOperationProduced);
  }

  private synchronized void requireExpectedOperationProduced(
      String expectedKey, String operationId) {
    ensureInvocationThread();
    if (state != State.ACTIVE || active == null || caseEvidence == null) {
      fail("Mapped expected checks require an active case-bound Scenario Step.");
    }
    boolean producedByActiveStep =
        active.template.operations().stream()
            .anyMatch(operation -> operation.id().equals(operationId));
    if (!producedByActiveStep && !caseEvidence.completedOperations.contains(operationId)) {
      ToppleCatException failure =
          new ToppleCatException(
              "Expected key "
                  + expectedKey
                  + " was verified before the producing Step for operation "
                  + operationId
                  + " completed.");
      active.capturedFailure = failure;
      throw failure;
    }
  }

  private synchronized void recordOperationResult(OperationResult result) {
    if (result.status() == OperationResultStatus.FAILED && active != null) {
      active.capturedFailure =
          new AssertionError(
              "Mapped expected key " + result.expectedKey() + " did not match its actual value.");
    }
    if (narrative != null) {
      narrative.recordOperationResult(result);
    }
  }

  private void rethrowCapturedComparisonFailure() {
    Active current = active;
    if (current != null && current.capturedFailure != null) {
      throwUnchecked(current.capturedFailure);
    }
  }

  private synchronized void observe(
      StageProxyFactory.Binding binding, String operationId, Map<String, ?> projection) {
    ensureInvocationThread();
    ensureOpen();
    if (state != State.ACTIVE || active == null || active.binding != binding) {
      fail("ToppleStep.observe(...) requires the active Step on its owning Stage.");
    }
    if (caseEvidence == null) {
      fail("ToppleStep.observe(...) requires a case-bound Scenario session.");
    }
    var operation =
        active.template.operations().stream()
            .filter(candidate -> candidate.id().equals(operationId))
            .findFirst()
            .orElse(null);
    if (operation == null) {
      fail("ToppleStep.observe(...) names no operation declared by the active Step.");
    }
    if (caseEvidence.observations.containsKey(operationId)) {
      fail("ToppleStep.observe(...) can record each declared operation only once per case.");
    }
    try {
      JsonNode snapshot = JSON.valueToTree(projection);
      if (snapshot == null || !snapshot.isObject()) {
        fail("ToppleStep.observe(...) requires a JSON object projection.");
      }
      caseEvidence.observations.put(operationId, snapshot.deepCopy());
    } catch (ToppleCatException exception) {
      throw exception;
    } catch (RuntimeException exception) {
      throw new ToppleCatException(
          "ToppleStep.observe(...) could not capture the JSON projection.");
    }
  }

  private void evaluateChecks(StepTemplate template) {
    if (template.checks().isEmpty()) {
      return;
    }
    Active current = active;
    if (current == null || current.template != template) {
      throw new ToppleCatException("Operation checks require their active compiled Step.");
    }
    if (caseEvidence == null) {
      throw new ToppleCatException("Operation checks require a case-bound Scenario session.");
    }
    OperationCheckEvaluator.Inputs inputs =
        new OperationCheckEvaluator.Inputs(
            caseEvidence.observations, caseEvidence.operationInputs, caseEvidence.caseInputs);
    Throwable failure = null;
    for (int index = 0; index < template.checks().size(); index++) {
      OperationCheckTemplate check = template.checks().get(index);
      OperationResult result = OperationCheckEvaluator.evaluate(index, check, inputs);
      if (narrative != null) {
        narrative.recordOperationResult(result);
      }
      if (result.status() == OperationResultStatus.INVALID) {
        if (failure == null) {
          failure =
              new ToppleCatException(
                  "Operation check "
                      + index
                      + " for "
                      + check.operation()
                      + " is invalid. "
                      + result.diagnostic().safeMessage());
        }
      } else if (result.status() == OperationResultStatus.FAILED && failure == null) {
        failure =
            new AssertionError(
                "Operation check " + index + " for " + check.operation() + " did not pass.");
      }
    }
    if (failure != null) {
      throwUnchecked(failure);
    }
  }

  synchronized State state() {
    return state;
  }

  synchronized int nextStep() {
    return nextStep;
  }

  synchronized List<Invocation> invocations() {
    return List.copyOf(invocations);
  }

  synchronized boolean isClean() {
    return selector == null && active == null;
  }

  synchronized void finish() {
    finishWithEvidence(null, Map.of());
  }

  synchronized void finishWithEvidence(
      Throwable failure, Map<String, ExpectedConsumption> consumption) {
    ensureInvocationThread();
    ensureOpen();
    Throwable completionFailure = failure;
    if (state == State.ARMED || selector != null || active != null) {
      clearTo(State.FAILED);
      if (completionFailure == null) {
        completionFailure =
            new ToppleCatException(
                "The Scenario finished with an unconsumed phase selector or active Step.");
      }
    }
    if (completionFailure == null && state == State.FAILED) {
      completionFailure =
          new AssertionError(
              "A ToppleScenario Step failed, but the acceptance method completed without"
                  + " propagating the failure.");
    }
    if (completionFailure == null
        && state == State.READY
        && nextStep != descriptor.steps().size()) {
      clearTo(State.FAILED);
      completionFailure =
          new AssertionError(
              "The Scenario executed "
                  + nextStep
                  + " of "
                  + descriptor.steps().size()
                  + " compiler-described Steps.");
    }
    if (narrative != null) {
      narrative.finishScenario(completionFailure, consumption);
    }
    if (failure == null && completionFailure != null) {
      throwUnchecked(completionFailure);
    }
  }

  @Override
  public synchronized void close() {
    if (state == State.CLOSED) {
      return;
    }
    clearTo(State.CLOSED);
    bindings.keySet().forEach(StageProxyFactory::unbind);
    bindings.keySet().forEach(proxy -> ((ToppleStage) proxy).clearStep());
    bindings.clear();
    stagesByPosition.clear();
    caseEvidence = null;
    narrative = null;
    invocationThread = null;
  }

  private String canonicalStepId(Class<?> authorStage, Method origin) {
    try {
      Method method = authorStage.getDeclaredMethod(origin.getName(), origin.getParameterTypes());
      if (method.isBridge()
          || method.isSynthetic()
          || Modifier.isPrivate(method.getModifiers())
          || Modifier.isStatic(method.getModifiers())
          || Modifier.isFinal(method.getModifiers())) {
        throw new NoSuchMethodException(method.toString());
      }
      return authorStage.getName()
          + "#"
          + method.getName()
          + MethodType.methodType(method.getReturnType(), method.getParameterTypes())
              .descriptorString();
    } catch (NoSuchMethodException exception) {
      fail(
          "Runtime proxy method "
              + origin
              + " is not a direct visible Step on concrete Stage "
              + authorStage.getName()
              + ".");
      throw new AssertionError("unreachable", exception);
    }
  }

  private void ensureInvocationThread() {
    Thread current = Thread.currentThread();
    if (invocationThread == null) {
      invocationThread = current;
    } else if (invocationThread != current) {
      fail("A Scenario and its Stage proxies must run on their acceptance invocation thread.");
    }
  }

  private void ensureOpen() {
    if (state == State.CLOSED) {
      throw new ToppleCatException("ToppleScenario session is already closed.");
    }
  }

  private void clearTo(State next) {
    selector = null;
    active = null;
    state = next;
  }

  private void fail(String message) {
    clearTo(State.FAILED);
    throw new ToppleCatException(message);
  }

  private static void throwUnchecked(Throwable throwable) {
    ToppleScenarioSession.<RuntimeException>throwAny(throwable);
  }

  @SuppressWarnings("unchecked")
  private static <T extends Throwable> void throwAny(Throwable throwable) throws T {
    throw (T) throwable;
  }

  private record Selector(StepPhase phase, StageProxyFactory.Binding binding) {}

  record CapturedArguments(List<JsonNode> raw, List<JsonNode> displayed) {
    CapturedArguments {
      raw = List.copyOf(raw);
      displayed = List.copyOf(displayed);
    }
  }

  static CapturedArguments captureArguments(Object[] arguments, StepTemplate template) {
    List<List<String>> contexts = new ArrayList<>(arguments.length);
    for (int index = 0; index < arguments.length; index++) {
      contexts.add(new ArrayList<>());
    }
    for (var argument : template.argumentBindings()) {
      if (argument.index() < contexts.size() && !argument.jsonPointer().isEmpty()) {
        contexts.get(argument.index()).add(argument.jsonPointer());
      }
    }
    for (var operation : template.operations()) {
      for (OperationInputBinding input : operation.inputs()) {
        if (input.argumentIndex() >= arguments.length) {
          throw new ToppleCatException(
              "Operation " + operation.id() + " references a missing Step argument.");
        }
        contexts
            .get(input.argumentIndex())
            .add(
                "/operations/"
                    + escape(operation.id())
                    + "/"
                    + input.in().name().toLowerCase()
                    + "/"
                    + escape(input.name()));
        if (!input.jsonPointer().isEmpty()) {
          contexts.get(input.argumentIndex()).add(input.jsonPointer());
        }
      }
    }
    List<JsonNode> raw = new ArrayList<>(arguments.length);
    List<JsonNode> displayed = new ArrayList<>(arguments.length);
    for (int index = 0; index < arguments.length; index++) {
      JsonNode value;
      try {
        value = JSON.valueToTree(arguments[index]);
        value = value == null ? JsonNodeFactory.instance.nullNode() : value.deepCopy();
      } catch (RuntimeException exception) {
        throw new ToppleCatException("Cannot snapshot a ToppleCat Step argument safely.");
      }
      raw.add(value);
      displayed.add(
          EvidenceValue.present(value, contexts.get(index).toArray(String[]::new)).value());
    }
    return new CapturedArguments(raw, displayed);
  }

  private static String escape(String value) {
    return value.replace("~", "~0").replace("/", "~1");
  }

  private static final class CaseEvidence {
    private final Map<String, JsonNode> caseInputs;
    private final Map<String, JsonNode> observations = new LinkedHashMap<>();
    private final Set<String> completedOperations = new LinkedHashSet<>();
    private final Map<OperationCheckEvaluator.InputKey, OperationCheckEvaluator.BoundInput>
        operationInputs = new LinkedHashMap<>();

    private CaseEvidence(Map<String, JsonNode> caseInputs) {
      this.caseInputs = Map.copyOf(caseInputs);
    }

    private void completeOperations(StepTemplate template) {
      template.operations().forEach(operation -> completedOperations.add(operation.id()));
    }

    private void captureInputs(StepTemplate template, List<JsonNode> arguments) {
      for (var operation : template.operations()) {
        for (OperationInputBinding input : operation.inputs()) {
          if (input.argumentIndex() >= arguments.size()) {
            throw new ToppleCatException(
                "Operation " + operation.id() + " references a missing Step argument.");
          }
          OperationCheckEvaluator.InputKey key =
              new OperationCheckEvaluator.InputKey(operation.id(), input.name());
          if (operationInputs.containsKey(key)) {
            throw new ToppleCatException(
                "Operation input " + input.name() + " was captured more than once.");
          }
          JsonNode value = arguments.get(input.argumentIndex());
          operationInputs.put(
              key, new OperationCheckEvaluator.BoundInput(value, input.in(), input.jsonPointer()));
        }
      }
    }
  }

  private static final class Active {
    private final StageProxyFactory.Binding binding;
    private final StepTemplate template;
    private final List<ToppleAttachment> attachments = new ArrayList<>();
    private Throwable capturedFailure;

    private Active(StageProxyFactory.Binding binding, StepTemplate template) {
      this.binding = binding;
      this.template = template;
    }

    private int attachmentCount() {
      return attachments.size();
    }
  }
}
