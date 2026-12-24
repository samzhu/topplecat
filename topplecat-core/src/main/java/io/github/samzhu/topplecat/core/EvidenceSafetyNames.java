package io.github.samzhu.topplecat.core;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;

/** JDK-only credential-name classification shared with the isolated compiler processor. */
public final class EvidenceSafetyNames {
  private static final Set<String> SENSITIVE_NAMES =
      Set.of(
          "authorization",
          "proxyauthorization",
          "cookie",
          "setcookie",
          "password",
          "passwd",
          "secret",
          "clientsecret",
          "credential",
          "credentials",
          "apikey",
          "privatekey",
          "accesstoken",
          "idtoken",
          "refreshtoken",
          "sessiontoken",
          "bearer",
          "bearertoken",
          "token");
  private static final Set<String> OAUTH_CONTEXTS =
      Set.of(
          "url",
          "uri",
          "query",
          "fragment",
          "params",
          "form",
          "headers",
          "oauth",
          "authorization",
          "callback");
  private static final String REDACTED = "[REDACTED]";

  private EvidenceSafetyNames() {}

  public static boolean isSensitiveKey(String key, String pointer) {
    if (key == null) return false;
    String normalized = normalize(key);
    if (SENSITIVE_NAMES.contains(normalized)) return true;
    if (!normalized.equals("code") && !normalized.equals("state")) return false;
    if (pointer == null || pointer.isBlank()) return false;
    for (String segment : pointer.split("/")) {
      String context = normalize(unescapePointer(segment));
      if (OAUTH_CONTEXTS.contains(context)
          || context.contains("oauth")
          || context.contains("callback")) {
        return true;
      }
    }
    return false;
  }

  public static boolean isSensitivePointer(String pointer) {
    if (pointer == null || pointer.isBlank()) return false;
    String[] segments = pointer.split("/");
    return segments.length > 0
        && isSensitiveKey(unescapePointer(segments[segments.length - 1]), pointer);
  }

  public static boolean hasSensitiveUriCredential(String value) {
    if (value == null || value.isBlank()) return false;
    return !redactUriCredentials(value).equals(value);
  }

  public static String redactUriCredentials(String value) {
    if (value == null || value.isEmpty()) return value;
    if (!looksLikeUri(value)) return value;
    UriAuthority authority = authority(value);
    String safe = value;
    if (authority != null && authority.userInfoEnd() >= 0) {
      safe =
          value.substring(0, authority.start())
              + REDACTED
              + value.substring(authority.userInfoEnd());
    }
    return redactUriParameters(safe);
  }

  private static String redactUriParameters(String value) {
    int fragmentStart = value.indexOf('#');
    int queryStart = value.indexOf('?');
    String safe = value;
    if (queryStart >= 0 && (fragmentStart < 0 || queryStart < fragmentStart)) {
      int queryEnd = fragmentStart < 0 ? value.length() : fragmentStart;
      safe =
          value.substring(0, queryStart + 1)
              + redactParameters(value.substring(queryStart + 1, queryEnd), "query")
              + value.substring(queryEnd);
    }
    fragmentStart = safe.indexOf('#');
    if (fragmentStart >= 0) {
      safe =
          safe.substring(0, fragmentStart + 1)
              + redactParameters(safe.substring(fragmentStart + 1), "fragment");
    }
    return safe;
  }

  private static String redactParameters(String source, String component) {
    StringBuilder result = new StringBuilder(source.length());
    int start = 0;
    while (start <= source.length()) {
      int end = source.indexOf('&', start);
      if (end < 0) end = source.length();
      int separator = source.indexOf('=', start);
      if (separator >= 0 && separator < end) {
        String name = decode(source.substring(start, separator));
        if (isSensitiveKey(name, "/url/" + component + "/" + name)) {
          result.append(source, start, separator + 1).append(REDACTED);
        } else {
          result.append(source, start, end);
        }
      } else {
        result.append(source, start, end);
      }
      if (end == source.length()) return result.toString();
      int delimiterLength = source.startsWith("&amp;", end) ? 5 : 1;
      result.append(source, end, end + delimiterLength);
      start = end + delimiterLength;
    }
    return result.toString();
  }

  private static boolean looksLikeUri(String value) {
    return value.startsWith("/")
        || value.regionMatches(true, 0, "http://", 0, 7)
        || value.regionMatches(true, 0, "https://", 0, 8)
        || isWhitespaceFreeRelativeReference(value);
  }

  private static boolean isWhitespaceFreeRelativeReference(String value) {
    if (value.indexOf('?') < 0 && value.indexOf('#') < 0) return false;
    return value.chars().noneMatch(Character::isWhitespace);
  }

  private static UriAuthority authority(String value) {
    int start;
    if (value.startsWith("//")) {
      start = 2;
    } else if (value.regionMatches(true, 0, "http://", 0, 7)) {
      start = 7;
    } else if (value.regionMatches(true, 0, "https://", 0, 8)) {
      start = 8;
    } else {
      return null;
    }
    int end = start;
    int userInfoEnd = -1;
    while (end < value.length()) {
      char current = value.charAt(end);
      if (current == '/' || current == '?' || current == '#') break;
      if (current == '@') userInfoEnd = end;
      end++;
    }
    return new UriAuthority(start, userInfoEnd);
  }

  private record UriAuthority(int start, int userInfoEnd) {}

  private static String decode(String value) {
    try {
      return URLDecoder.decode(value, StandardCharsets.UTF_8);
    } catch (IllegalArgumentException ignored) {
      return value;
    }
  }

  private static String unescapePointer(String segment) {
    return segment.replace("~1", "/").replace("~0", "~");
  }

  private static String normalize(String value) {
    return value.replaceAll("[^A-Za-z0-9]", "").toLowerCase(Locale.ROOT);
  }
}
