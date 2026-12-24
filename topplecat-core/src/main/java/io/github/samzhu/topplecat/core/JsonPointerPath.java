package io.github.samzhu.topplecat.core;

/** Validation helpers for RFC 6901 pointers used in compiler-owned contract metadata. */
public final class JsonPointerPath {
  private JsonPointerPath() {}

  public static boolean isValid(String pointer) {
    if (pointer == null || pointer.isEmpty()) {
      return true;
    }
    if (!pointer.startsWith("/")) {
      return false;
    }
    for (int index = 0; index < pointer.length(); index++) {
      if (pointer.charAt(index) == '~'
          && (index + 1 == pointer.length()
              || (pointer.charAt(index + 1) != '0' && pointer.charAt(index + 1) != '1'))) {
        return false;
      }
      if (pointer.charAt(index) == '~') {
        index++;
      }
    }
    return true;
  }
}
