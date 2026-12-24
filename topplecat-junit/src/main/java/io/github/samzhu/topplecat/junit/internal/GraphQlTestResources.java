package io.github.samzhu.topplecat.junit.internal;

import io.github.samzhu.topplecat.core.ToppleCatException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Resource rules shared by the test reader and the Gradle contract inspector.
 *
 * @hidden
 */
public final class GraphQlTestResources {
  public static final String DIRECTORY = "graphql-documents";
  public static final List<String> EXTENSIONS = List.of(".graphql", ".gql");
  public static final int MAX_BYTES = 1_048_576;
  private static final Pattern NAME = Pattern.compile("[A-Za-z_][A-Za-z_0-9.-]{0,246}");

  private GraphQlTestResources() {}

  public static boolean validName(String name) {
    if (name == null || !NAME.matcher(name).matches()) return false;
    String lower = name.toLowerCase(Locale.ROOT);
    return EXTENSIONS.stream().noneMatch(lower::endsWith);
  }

  public static String decode(byte[] bytes) {
    if (bytes.length == 0 || bytes.length > MAX_BYTES) {
      throw new ToppleCatException("A GraphQL test document must contain 1 to 1048576 bytes.");
    }
    try {
      return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
    } catch (CharacterCodingException invalid) {
      throw new ToppleCatException("The GraphQL test document must be UTF-8.");
    }
  }
}
