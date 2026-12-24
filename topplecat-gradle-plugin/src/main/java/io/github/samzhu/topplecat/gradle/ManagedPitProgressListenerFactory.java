package io.github.samzhu.topplecat.gradle;

import java.util.Properties;
import org.pitest.mutationtest.ClassMutationResults;
import org.pitest.mutationtest.ListenerArguments;
import org.pitest.mutationtest.MutationResultListener;
import org.pitest.mutationtest.MutationResultListenerFactory;
import org.pitest.plugin.Feature;

/** PIT tool-classpath service used only by ToppleCat's managed producer. */
public final class ManagedPitProgressListenerFactory implements MutationResultListenerFactory {
  static final String FORMAT_NAME = "topplecat-managed-progress";

  @Override
  public MutationResultListener getListener(Properties properties, ListenerArguments arguments) {
    return new ManagedPitProgressListener();
  }

  @Override
  public String name() {
    return FORMAT_NAME;
  }

  @Override
  public String description() {
    return "Reports count-only progress for ToppleCat managed PIT runs.";
  }

  @Override
  public Feature provides() {
    return Feature.named(FORMAT_NAME).withOnByDefault(true).asInternalFeature();
  }

  private static final class ManagedPitProgressListener implements MutationResultListener {
    private final ManagedPitProgress progress =
        new ManagedPitProgress(System::nanoTime, System.out::println, 15_000_000_000L);

    @Override
    public void runStart() {
      progress.start();
    }

    @Override
    public void handleMutationResult(ClassMutationResults results) {
      progress.resultsReceived(results.getMutations().size());
    }

    @Override
    public void runEnd() {
      progress.end();
    }
  }
}
