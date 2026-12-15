package io.github.samzhu.topplecat.report;

import io.github.samzhu.topplecat.core.Hashing;
import io.github.samzhu.topplecat.core.ReviewDocument;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Writes self-contained offline report bundles from resource-owned HTML, CSS, and JavaScript. */
public final class HtmlBundleWriter {
  private static final String ROOT = "/io/github/samzhu/topplecat/report/bundle/";
  private static final String DATA = "__TOPPLECAT_DATA__";
  private static final String LANGUAGE = "__TOPPLECAT_LANGUAGE__";
  private static final String PRESENTATION = "__TOPPLECAT_PRESENTATION__";

  private HtmlBundleWriter() {}

  public static void verification(Path output, VerificationView view) {
    verification(output, view, ReportLanguage.EN);
  }

  /** Writes a Verification Report in the selected Reviewer presentation language. */
  public static void verification(Path output, VerificationView view, ReportLanguage language) {
    write(output, ReportJson.writeVerification(view), language);
  }

  /** Publishes an index and offline reviewer page for each checked Java test class. */
  public static void reviewClasses(
      Path output, List<JavaClassReview> classes, ReportLanguage language) {
    if (classes.isEmpty()) {
      throw new IllegalArgumentException("Spec Review has no Java acceptance classes.");
    }
    Path target = output.toAbsolutePath().normalize();
    Path staging = null;
    try {
      Files.createDirectories(target.getParent());
      staging = Files.createTempDirectory(target.getParent(), ".topplecat-review-");
      writeJavaClassReviewBundle(staging, classes, language);
      deleteGeneratedBundle(target);
      try {
        Files.move(staging, target, StandardCopyOption.ATOMIC_MOVE);
      } catch (AtomicMoveNotSupportedException exception) {
        Files.move(staging, target);
      }
    } catch (IOException exception) {
      throw new IllegalStateException(
          "Cannot publish the Java Spec Review bundle " + target, exception);
    } finally {
      if (staging != null) clearGeneratedBundle(staging);
    }
  }

  private static void writeJavaClassReviewBundle(
      Path output, List<JavaClassReview> classes, ReportLanguage language) throws IOException {
    Path assets = Files.createDirectories(output.resolve("assets"));
    copy("assets/report.css", assets.resolve("report.css"));
    copy("assets/report.js", assets.resolve("report.js"));
    List<ReviewIndexEntry> index = new ArrayList<>();
    Set<String> paths = new HashSet<>();
    List<JavaClassReview> ordered =
        classes.stream().sorted(Comparator.comparing(JavaClassReview::className)).toList();
    for (JavaClassReview original : ordered) {
      JavaClassReview view = withTableNavigation(original, ordered);
      String directory =
          "classes/" + Hashing.sha256(view.className().getBytes(StandardCharsets.UTF_8));
      if (!paths.add(directory)) {
        throw new IllegalArgumentException("Duplicate Java Spec Review class: " + view.className());
      }
      String json = ReportJson.writeJavaClassReview(view);
      Path page = Files.createDirectories(output.resolve(directory));
      writePage(page, json, language, "../../assets/");
      Files.writeString(page.resolve("data.json"), json, StandardCharsets.UTF_8);
      index.add(new ReviewIndexEntry(view.className(), view.title(), directory + "/index.html"));
    }
    writePage(output, ReportJson.writeJavaClassReviewIndex(index), language, "assets/");
  }

  private static JavaClassReview withTableNavigation(
      JavaClassReview view, List<JavaClassReview> selectedClasses) {
    List<ReviewDocument.Table> tables =
        view.document().tables().stream()
            .map(table -> {
              boolean shared =
                  !table.sourceClass().isBlank() && !table.sourceClass().equals(view.className());
              String anchor =
                  shared
                      ? "review-shared-table-"
                          + Hashing.sha256(table.name().getBytes(StandardCharsets.UTF_8))
                              .substring(0, 16)
                      : "";
              List<ReviewDocument.SpecReference> references =
                  shared
                      ? selectedClasses.stream()
                          .filter(candidate -> !candidate.className().equals(view.className()))
                          .filter(
                              candidate ->
                                  candidate.document().tables().stream()
                                      .anyMatch(
                                          candidateTable ->
                                              candidateTable.sourceClass().equals(table.sourceClass())
                                                  && candidateTable.name().equals(table.name())))
                          .map(
                              candidate ->
                                  new ReviewDocument.SpecReference(
                                      candidate.className(),
                                      "../../classes/"
                                          + Hashing.sha256(
                                              candidate
                                                  .className()
                                                  .getBytes(StandardCharsets.UTF_8))
                                          + "/index.html"))
                          .toList()
                      : List.of();
              return new ReviewDocument.Table(
                  table.name(),
                  table.title(),
                  table.columns(),
                  table.constraints(),
                  table.sourceClass(),
                  anchor,
                  references);
            })
            .toList();
    ReviewDocument document =
        new ReviewDocument(view.document().markdown(), view.document().links(), tables);
    return new JavaClassReview(
        view.className(),
        view.title(),
        view.classJavadoc(),
        view.view(),
        view.acceptanceJavadocs(),
        view.stepSources(),
        document,
        view.acceptanceDocuments());
  }

  record ReviewIndexEntry(String className, String title, String path) {}

  private static void write(Path output, String json, ReportLanguage language) {
    try {
      Files.createDirectories(output.resolve("assets"));
      writePage(output, json, language, null);
      Files.writeString(output.resolve("data.json"), json, StandardCharsets.UTF_8);
      copy("assets/report.css", output.resolve("assets/report.css"));
      copy("assets/report.js", output.resolve("assets/report.js"));
    } catch (IOException exception) {
      throw new IllegalStateException(
          "Cannot write ToppleCat offline HTML bundle " + output + ": " + exception.getMessage(),
          exception);
    }
  }

  private static void writePage(Path output, String json, ReportLanguage language, String assetPath)
      throws IOException {
    String shell = resource("index.html");
    if (assetPath != null) {
      shell = shell.replace("\"assets/", "\"" + assetPath);
    }
    shell =
        shell
            .replace(LANGUAGE, language.tag())
            .replace(PRESENTATION, "{\"language\":\"" + language.tag() + "\"}")
            .replace(DATA, safeScriptJson(json));
    Files.writeString(output.resolve("index.html"), shell, StandardCharsets.UTF_8);
  }

  private static String resource(String name) throws IOException {
    try (InputStream input = HtmlBundleWriter.class.getResourceAsStream(ROOT + name)) {
      if (input == null) {
        throw new IOException("Missing bundled report resource " + name);
      }
      return new String(input.readAllBytes(), StandardCharsets.UTF_8);
    }
  }

  private static void copy(String name, Path output) throws IOException {
    try (InputStream input = HtmlBundleWriter.class.getResourceAsStream(ROOT + name)) {
      if (input == null) {
        throw new IOException("Missing bundled report resource " + name);
      }
      Files.copy(input, output, StandardCopyOption.REPLACE_EXISTING);
    }
  }

  private static void clearGeneratedBundle(Path output) {
    try {
      deleteGeneratedBundle(output);
    } catch (IOException ignored) {
      // Preserve the original report write failure when temporary files cannot be removed.
    }
  }

  private static void deleteGeneratedBundle(Path output) throws IOException {
    if (!Files.exists(output, java.nio.file.LinkOption.NOFOLLOW_LINKS)) return;
    try (var paths = Files.walk(output)) {
      for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
        Files.deleteIfExists(path);
      }
    }
  }

  private static String safeScriptJson(String json) {
    return json.replace("<", "\\u003c")
        .replace(">", "\\u003e")
        .replace("&", "\\u0026")
        .replace("\u2028", "\\u2028")
        .replace("\u2029", "\\u2029");
  }
}
