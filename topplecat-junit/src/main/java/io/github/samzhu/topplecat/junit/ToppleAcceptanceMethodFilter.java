package io.github.samzhu.topplecat.junit;

import io.github.samzhu.topplecat.core.AcceptanceContract;
import io.github.samzhu.topplecat.core.ContractDefinitionJson;
import io.github.samzhu.topplecat.core.SelectedSpecScope;
import io.github.samzhu.topplecat.core.SelectedSpecScopeJson;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Set;
import org.junit.platform.engine.FilterResult;
import org.junit.platform.engine.TestDescriptor;
import org.junit.platform.engine.support.descriptor.MethodSource;
import org.junit.platform.launcher.PostDiscoveryFilter;

/** Limits formal public JUnit discovery to compiler-described Acceptance Methods. */
public final class ToppleAcceptanceMethodFilter implements PostDiscoveryFilter {
  private final Selection selection = Selection.current();

  @Override
  public FilterResult apply(TestDescriptor descriptor) {
    var source =
        descriptor.getSource().filter(MethodSource.class::isInstance).map(MethodSource.class::cast);
    if (source.isEmpty()) {
      return descriptor.isTest()
          ? FilterResult.excluded("Test descriptor has no compiler-matchable Java method source.")
          : FilterResult.included("Container retained for selected Acceptance Methods.");
    }
    MethodSource methodSource = source.orElseThrow();
    if (!selection.classNames().contains(methodSource.getClassName())) {
      return FilterResult.excluded("Class has no selected ToppleCat Acceptance Method.");
    }
    return selection
            .methodIdentities()
            .contains(ToppleScenarioDescriptors.methodIdentity(methodSource.getJavaMethod()))
        ? FilterResult.included("Compiler-described Acceptance Method selected for Verify.")
        : FilterResult.excluded("Method is outside the compiler-described Acceptance Methods.");
  }

  private record Selection(Set<String> classNames, Set<String> methodIdentities) {
    private static Selection current() {
      String definitionPath =
          System.getProperty(ToppleJunit.CONTRACT_DEFINITION_FILE_PROPERTY, "").trim();
      if (definitionPath.isEmpty()) {
        throw new IllegalStateException("ToppleCat formal contract definition is missing.");
      }
      try {
        var definition = ContractDefinitionJson.read(Files.readString(Path.of(definitionPath)));
        String scopePath = System.getProperty(ToppleJunit.SELECTED_SCOPE_FILE_PROPERTY, "").trim();
        SelectedSpecScope scope =
            scopePath.isEmpty()
                ? SelectedSpecScope.empty()
                : SelectedSpecScopeJson.read(Files.readString(Path.of(scopePath)));
        Set<String> identities = new LinkedHashSet<>();
        definition.acceptanceConditions().stream()
            .filter(contract ->
                !scope.selected() || scope.acceptanceConditionIds().contains(contract.acId()))
            .map(AcceptanceContract::scenario)
            .map(scenario -> scenario.acceptanceTestMethodIdentity())
            .forEach(identities::add);
        Set<String> classes =
            identities.stream()
                .map(identity -> identity.substring(0, identity.indexOf('#')))
                .collect(java.util.stream.Collectors.toUnmodifiableSet());
        return new Selection(Set.copyOf(classes), Set.copyOf(identities));
      } catch (IOException | RuntimeException exception) {
        throw new IllegalStateException(
            "ToppleCat formal Acceptance Method selection cannot be read.", exception);
      }
    }
  }
}
