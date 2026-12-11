package io.github.samzhu.topplecat.gradle;

import io.github.samzhu.topplecat.core.AcceptanceContract;
import io.github.samzhu.topplecat.core.SelectedSpecScope;
import io.github.samzhu.topplecat.core.ToppleCatException;
import java.util.LinkedHashSet;
import java.util.List;

final class JavaScopeResolver {
  private JavaScopeResolver() {}

  static String declaringClass(AcceptanceContract contract) {
    String method = contract.scenario().acceptanceTestMethodIdentity();
    return method.substring(0, method.indexOf('#'));
  }

  static String selectedClass(List<String> classes) {
    if (classes.isEmpty()) {
      return null;
    }
    if (classes.size() != 1 || classes.getFirst().isBlank()) {
      throw new ToppleCatException(
          "--test-class requires exactly one full Java binary class name.");
    }
    return classes.getFirst();
  }

  static List<AcceptanceContract> selectClass(String name, List<AcceptanceContract> contracts) {
    List<AcceptanceContract> selected =
        contracts.stream().filter(contract -> declaringClass(contract).equals(name)).toList();
    if (selected.isEmpty()) {
      throw new ToppleCatException(
          "No ToppleCat Acceptance Methods found for --test-class "
              + name
              + ". Supply the exact binary name of a Java acceptance test class.");
    }
    return selected;
  }

  static SelectedSpecScope resolve(
      List<String> classes,
      List<String> acIds,
      boolean acProvided,
      List<AcceptanceContract> contracts) {
    String testClass = selectedClass(classes);
    if (testClass != null && acProvided) {
      throw new ToppleCatException(
          "Use either ToppleCat --test-class or --ac for Verify, not both.");
    }
    if (testClass != null) {
      return SelectedSpecScope.forTestClass(
          testClass,
          selectClass(testClass, contracts).stream().map(AcceptanceContract::acId).toList());
    }
    if (!acProvided) {
      return SelectedSpecScope.empty();
    }
    if (acIds.isEmpty()) {
      throw new ToppleCatException("ToppleCat --ac requires at least one AC-... identifier.");
    }
    var known =
        contracts.stream()
            .map(AcceptanceContract::acId)
            .collect(java.util.stream.Collectors.toSet());
    var selected = new LinkedHashSet<String>();
    for (String acId : acIds) {
      if (!known.contains(acId)) {
        throw new ToppleCatException("No @ToppleAcceptanceTest binding for --ac " + acId + ".");
      }
      selected.add(acId);
    }
    return SelectedSpecScope.create(List.of(), selected.stream().sorted().toList());
  }
}
