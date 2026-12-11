package io.github.samzhu.topplecat.gradle;

import java.util.List;
import org.gradle.api.DefaultTask;
import org.gradle.api.tasks.Internal;
import org.gradle.api.tasks.options.Option;

/** Provides an actionable migration error for the retired Markdown task option. */
public abstract class ToppleCatScopedTask extends DefaultTask {
  private boolean retiredSpecRequested;

  @Option(
      option = "spec",
      description = "Retired Markdown option. ToppleCat now reads the Java contract.")
  public void setSpecs(List<String> ignored) {
    retiredSpecRequested = true;
  }

  @Internal
  public boolean isRetiredSpecRequested() {
    return retiredSpecRequested;
  }
}
