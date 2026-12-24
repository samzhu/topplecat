package io.github.samzhu.topplecat.gradle;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Runs the pinned PIT entry point and records only its confirmed original-coverage failure. */
final class ManagedPitLauncher {
  private static final String PIT_MAIN =
      "org.pitest.mutationtest.commandline.MutationCoverageReport";
  private static final String PIT_HELP_ERROR = "org.pitest.help.PitHelpError";
  private static final String COVERAGE_GENERATOR =
      "org.pitest.coverage.execute.DefaultCoverageGenerator";
  private static final String COVERAGE_CHECK = "verifyBuildSuitableForMutationTesting";

  private ManagedPitLauncher() {}

  static List<String> arguments(Path observation, String runId, List<String> pitArguments) {
    List<String> arguments = new ArrayList<>();
    arguments.add(observation.toAbsolutePath().toString());
    arguments.add(runId == null ? "" : runId);
    arguments.addAll(pitArguments);
    return List.copyOf(arguments);
  }

  static void main(String[] arguments) throws Exception {
    Launch launch = launch(arguments);
    Class<?> pitMain = Class.forName(PIT_MAIN);
    Method main = pitMain.getMethod("main", String[].class);
    try {
      main.invoke(null, (Object) launch.pitArguments().toArray(String[]::new));
    } catch (InvocationTargetException invocation) {
      Throwable failure = invocation.getCause();
      Integer failedTestCount = originalCoverageFailure(failure);
      if (failedTestCount != null) {
        ManagedPitObservation.writeOriginalCoverageFailure(
            launch.observation(), launch.runId(), failedTestCount);
      }
      rethrow(failure);
    }
  }

  private static Launch launch(String[] arguments) {
    if (arguments.length < 2) {
      throw new IllegalArgumentException("Invalid managed PIT launcher arguments.");
    }
    String runId = arguments[1];
    if (!runId.isEmpty() && !ManagedPitObservation.isRunId(runId)) {
      throw new IllegalArgumentException("Invalid managed PIT launcher arguments.");
    }
    return new Launch(
        Path.of(arguments[0]),
        runId.isEmpty() ? null : runId,
        List.of(arguments).subList(2, arguments.length));
  }

  static Integer originalCoverageFailure(Throwable failure) {
    if (!isPitHelpError(failure)) {
      return null;
    }
    boolean fromOriginalCoverageCheck =
        List.of(failure.getStackTrace()).stream()
            .anyMatch(frame ->
                COVERAGE_GENERATOR.equals(frame.getClassName())
                    && COVERAGE_CHECK.equals(frame.getMethodName()));
    if (!fromOriginalCoverageCheck) {
      return null;
    }
    return parseFailingTestsMessage(failure.getMessage());
  }

  static Integer parseFailingTestsMessage(String message) {
    String literalPhrase =
        " tests did not pass without mutation when calculating line coverage. "
            + "Mutation testing requires a green suite.\nSee https://pitest.org for more details.";
    if (message == null) {
      return null;
    }
    int phraseStart = message.indexOf(literalPhrase);
    if (phraseStart < 1 || phraseStart + literalPhrase.length() != message.length()) {
      return null;
    }
    String number = message.substring(0, phraseStart);
    if (number.isEmpty()
        || number.length() > 10
        || number.charAt(0) == '0'
        || !number.chars().allMatch(character -> character >= '0' && character <= '9')) {
      return null;
    }
    try {
      return Integer.valueOf(number);
    } catch (NumberFormatException ignored) {
      return null;
    }
  }

  private static boolean isPitHelpError(Throwable failure) {
    if (failure == null) {
      return false;
    }
    try {
      return failure.getClass()
          == Class.forName(PIT_HELP_ERROR, false, ManagedPitLauncher.class.getClassLoader());
    } catch (ClassNotFoundException ignored) {
      return false;
    }
  }

  private static void rethrow(Throwable failure) throws Exception {
    if (failure instanceof Exception exception) {
      throw exception;
    }
    if (failure instanceof Error error) {
      throw error;
    }
    throw new IllegalStateException("PIT stopped with an unknown throwable.");
  }

  private record Launch(Path observation, String runId, List<String> pitArguments) {}
}
