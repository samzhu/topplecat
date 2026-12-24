package io.github.samzhu.topplecat.junit;

import io.github.samzhu.topplecat.core.ToppleCatException;
import io.github.samzhu.topplecat.junit.internal.GraphQlTestResources;
import java.io.IOException;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;

/** Selects a GraphQL test document for use with the project's own client. */
public final class ToppleGraphQl {
  private ToppleGraphQl() {}

  /**
   * Returns the exact UTF-8 text of one local {@code graphql-documents/<name>.graphql} or {@code
   * .gql} test resource. Call directly in the checked Step with a constant name, for example {@code
   * ToppleGraphQl.document("Create")}. The test owns the request and any assertions about the bytes
   * it sent.
   *
   * @param name a simple name without a path or extension
   * @return the text with its original line endings
   * @throws ToppleCatException if a unique readable test document cannot be selected
   */
  public static String document(String name) {
    return read(name, ToppleGraphQl.class.getClassLoader());
  }

  static String read(String name, ClassLoader loader) {
    if (!GraphQlTestResources.validName(name)) {
      throw new ToppleCatException(
          "Use a simple GraphQL test document name without its extension.");
    }
    try {
      URL resource = null;
      for (String suffix : GraphQlTestResources.EXTENSIONS) {
        var matches = loader.getResources(GraphQlTestResources.DIRECTORY + "/" + name + suffix);
        while (matches.hasMoreElements()) {
          if (resource != null) {
            throw new ToppleCatException(
                "Multiple test resources match the GraphQL document name.");
          }
          resource = matches.nextElement();
        }
      }
      if (resource == null) {
        throw new ToppleCatException(
            "The GraphQL test document is missing from graphql-documents/.");
      }
      if (!resource.getProtocol().equals("file") || !resource.getHost().isEmpty()) {
        throw new ToppleCatException("The GraphQL test document must be a local file.");
      }
      Path file = Path.of(resource.toURI());
      if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)
          || !Files.isDirectory(file.getParent(), LinkOption.NOFOLLOW_LINKS)) {
        throw new ToppleCatException(
            "Use a regular GraphQL test file and directory without links.");
      }
      try (var input = Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS)) {
        return GraphQlTestResources.decode(input.readNBytes(GraphQlTestResources.MAX_BYTES + 1));
      }
    } catch (IOException
        | URISyntaxException
        | IllegalArgumentException
        | SecurityException failure) {
      throw new ToppleCatException("Cannot read the local GraphQL test document.");
    }
  }
}
