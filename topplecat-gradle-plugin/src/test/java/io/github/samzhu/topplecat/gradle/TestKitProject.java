package io.github.samzhu.topplecat.gradle;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

final class TestKitProject {
  private TestKitProject() {}

  static void initialize(Path directory, String name) throws IOException {
    Files.writeString(directory.resolve("settings.gradle"), "rootProject.name = '" + name + "'\n");
    // The next build can start before the OS reports a source edit. A shared daemon can also
    // retain fixture classpath handles after the PIT subprocess exits.
    Files.writeString(
        directory.resolve("gradle.properties"),
        """
        org.gradle.daemon=false
        org.gradle.vfs.watch=false
        """);
  }
}
