package io.github.samzhu.topplecat.core;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

/** Pure, conservative projection of recognizable credentials from reader-facing evidence. */
public final class EvidenceSafety {
  private static final String REDACTED = "[REDACTED]";
  private static final int OAUTH_CONTEXT_WINDOW = 128;
  private static final JsonNodeFactory NODES = JsonNodeFactory.instance;
  private static final String HTML_QUOTE = "(?:&quot;|&#0*34;|&#x0*22;)";
  private static final String HTML_SEPARATOR = "(?:&#0*58;|&#x0*3a;|&colon;|%3[aAdD])";
  private static final Pattern AUTH_HEADER =
      Pattern.compile(
          "(?i)(\\b(?:proxy-)?authorization(?:\\s|%20|\\+)*(?::|=|"
              + HTML_SEPARATOR
              + ")(?:\\s|%20|\\+)*)(?:bearer|basic)(?:\\s|%20|\\+)+[^\\s,;\\\"'<>]+?([.!?)}\\]]*)(?=$|\\s|[,;])");
  private static final Pattern COOKIE_HEADER =
      Pattern.compile(
          "(?im)(\\b(?:set-cookie|cookie)(?:\\s|%20|\\+)*(?::|=|"
              + HTML_SEPARATOR
              + ")(?:\\s|%20|\\+)*)([^\\r\\n<>]*)");
  private static final Pattern NAMED_SECRET =
      Pattern.compile(
          "(?i)((?:"
              + HTML_QUOTE
              + ")?\\b(?:authorization|proxy[_-]?authorization|cookie|set-cookie|access[_-]?token|id[_-]?token|refresh[_-]?token|session[_-]?token|bearer(?:[_-]?token)?|token|client[_-]?secret|api[_-]?key|private[_-]?key|password|passwd|credentials?|secret)"
              + "(?:"
              + HTML_QUOTE
              + ")?(?:\\s|%20|\\+)*(?::|=|"
              + HTML_SEPARATOR
              + ")(?:\\s|%20|\\+)*(?:"
              + HTML_QUOTE
              + ")?)([^\\s,;&<>]*?)((?:"
              + HTML_QUOTE
              + ")?[.!?)}\\]]*)(?=$|\\s|[,;&<>])");
  private static final String QUOTED_CREDENTIAL_NAMES =
      "authorization|proxy[_-]?authorization|cookie|set-cookie|access[_-]?token|id[_-]?token|"
          + "refresh[_-]?token|session[_-]?token|token|client[_-]?secret|api[_-]?key|"
          + "bearer(?:[_-]?token)?|private[_-]?key|password|passwd|credentials?|secret";
  private static final Pattern QUOTED_CREDENTIAL =
      Pattern.compile(
          "(?i)((?:\\\\)?\")("
              + QUOTED_CREDENTIAL_NAMES
              + ")(?:\\\\)?\"(\\s*:\\s*)((?:\\\\)?\")([^\"\\r\\n]*?)((?:\\\\)?\")");
  private static final Pattern QUOTED_OAUTH_VALUE =
      Pattern.compile(
          "(?i)((?:\\\\)?\")(code|state)(?:\\\\)?\"(\\s*:\\s*)((?:\\\\)?\")([^\"\\r\\n]*?)((?:\\\\)?\")");
  private static final Pattern OAUTH_CONTEXT =
      Pattern.compile("(?i)\\b(?:oauth|authorization\\s+code|callback|redirect_uri)\\b");
  private static final Pattern OAUTH_VALUE =
      Pattern.compile(
          "(?i)((?:"
              + HTML_QUOTE
              + ")?\\b(?:code|state)(?:"
              + HTML_QUOTE
              + ")?\\s*(?::|=|"
              + HTML_SEPARATOR
              + ")\\s*(?:"
              + HTML_QUOTE
              + ")?)([^\\s,;&<>]+)");
  private static final Pattern URL_CANDIDATE = Pattern.compile("(?i)(?:https?://|/)[^\\s<>\\\"']+");

  private EvidenceSafety() {}

  /**
   * Returns a detached JSON tree with recognized credential-bearing fields and strings redacted.
   */
  public static JsonNode safeProjection(JsonNode source) {
    return project(source, "");
  }

  /** Redacts recognizable credential syntax in prose, source excerpts, URLs, and diagnostics. */
  public static String safeText(String source) {
    if (source == null || source.isEmpty()) return source;
    String safe = AUTH_HEADER.matcher(source).replaceAll("$1" + REDACTED + "$2");
    safe = COOKIE_HEADER.matcher(safe).replaceAll("$1" + REDACTED);
    safe = EvidenceSafetyNames.redactUriCredentials(safe);
    Matcher urls = URL_CANDIDATE.matcher(safe);
    StringBuffer result = new StringBuffer();
    while (urls.find()) {
      String candidate = urls.group();
      int suffixStart = candidate.length();
      while (suffixStart > 0 && isTrailingUrlPunctuation(candidate.charAt(suffixStart - 1))) {
        suffixStart--;
      }
      String uri = candidate.substring(0, suffixStart);
      String suffix = candidate.substring(suffixStart);
      String redacted = redactUrl(uri);
      urls.appendReplacement(result, Matcher.quoteReplacement(redacted + suffix));
    }
    urls.appendTail(result);
    return redactOauthValues(redactNamedSecrets(result.toString()));
  }

  /** Returns whether a field name is sensitive at the supplied JSON Pointer location. */
  public static boolean isSensitiveKey(String key, String pointer) {
    return EvidenceSafetyNames.isSensitiveKey(key, pointer);
  }

  /** Returns whether a JSON Pointer names a known credential field in a sensitive context. */
  public static boolean isSensitivePointer(String pointer) {
    return EvidenceSafetyNames.isSensitivePointer(pointer);
  }

  static JsonNode project(JsonNode source, String pointer) {
    if (hasSensitiveAncestor(pointer)) return NODES.stringNode(REDACTED);
    return projectTree(source, pointer);
  }

  private static JsonNode projectTree(JsonNode source, String pointer) {
    if (source == null || source.isNull()) return source == null ? null : source.deepCopy();
    if (source.isObject()) {
      ObjectNode safe = new ObjectNode(NODES);
      source
          .properties()
          .forEach(entry -> {
            String childPointer = appendPointer(pointer, entry.getKey());
            JsonNode value =
                isSensitiveKey(entry.getKey(), childPointer)
                    ? NODES.stringNode(REDACTED)
                    : projectTree(entry.getValue(), childPointer);
            safe.set(entry.getKey(), value);
          });
      return safe;
    }
    if (source.isArray()) {
      ArrayNode safe = new ArrayNode(NODES);
      for (int index = 0; index < source.size(); index++) {
        safe.add(projectTree(source.get(index), pointer + "/" + index));
      }
      return safe;
    }
    if (source.isTextual()) return NODES.stringNode(safeText(source.textValue()));
    return source.deepCopy();
  }

  private static boolean hasSensitiveAncestor(String pointer) {
    if (pointer == null || pointer.isEmpty()) return false;
    StringBuilder path = new StringBuilder();
    String[] segments = pointer.substring(1).split("/", -1);
    for (int index = 0; index < segments.length; index++) {
      String segment = segments[index];
      path.append('/').append(segment);
      if (index == 1 && segments[0].equals("operations")) continue;
      String key = segment.replace("~1", "/").replace("~0", "~");
      if (isSensitiveKey(key, path.toString())) return true;
    }
    return false;
  }

  private static String redactNamedSecrets(String source) {
    String quoted = redactQuotedValues(source, QUOTED_CREDENTIAL, false);
    Matcher matcher = NAMED_SECRET.matcher(quoted);
    StringBuffer result = new StringBuffer();
    while (matcher.find()) {
      if (matcher.group(2).equals("[REDACTED")) {
        matcher.appendReplacement(result, Matcher.quoteReplacement(matcher.group()));
        continue;
      }
      matcher.appendReplacement(
          result, Matcher.quoteReplacement(matcher.group(1) + REDACTED + matcher.group(3)));
    }
    matcher.appendTail(result);
    return result.toString();
  }

  private static String redactOauthValues(String source) {
    String quoted = redactQuotedValues(source, QUOTED_OAUTH_VALUE, true);
    Matcher matcher = OAUTH_VALUE.matcher(quoted);
    StringBuffer result = new StringBuffer();
    while (matcher.find()) {
      boolean oauthContext = hasOauthContextNearby(quoted, matcher.start(), matcher.end());
      String replacement = oauthContext ? matcher.group(1) + REDACTED : matcher.group();
      matcher.appendReplacement(result, Matcher.quoteReplacement(replacement));
    }
    matcher.appendTail(result);
    return result.toString();
  }

  private static String redactQuotedValues(String source, Pattern pattern, boolean oauthOnly) {
    Matcher matcher = pattern.matcher(source);
    StringBuffer result = new StringBuffer();
    while (matcher.find()) {
      if (oauthOnly && !hasOauthContextNearby(source, matcher.start(), matcher.end())) {
        matcher.appendReplacement(result, Matcher.quoteReplacement(matcher.group()));
        continue;
      }
      String replacement =
          matcher.group(1)
              + matcher.group(2)
              + matcher.group(3)
              + matcher.group(4)
              + REDACTED
              + matcher.group(6);
      matcher.appendReplacement(result, Matcher.quoteReplacement(replacement));
    }
    matcher.appendTail(result);
    return result.toString();
  }

  private static boolean hasOauthContextNearby(String source, int start, int end) {
    int left = Math.max(0, start - OAUTH_CONTEXT_WINDOW);
    int right = Math.min(source.length(), end + OAUTH_CONTEXT_WINDOW);
    String before = source.substring(left, start);
    int boundary =
        Math.max(
            before.lastIndexOf('\n'), Math.max(before.lastIndexOf('}'), before.lastIndexOf(';')));
    String context = before.substring(boundary + 1) + source.substring(end, right);
    int stop = context.length();
    for (char delimiter : new char[] {'\n', '}', ';'}) {
      int index = context.indexOf(delimiter);
      if (index >= 0) stop = Math.min(stop, index);
    }
    return OAUTH_CONTEXT.matcher(context.substring(0, stop)).find();
  }

  private static String redactUrl(String source) {
    return EvidenceSafetyNames.redactUriCredentials(source);
  }

  private static String appendPointer(String pointer, String segment) {
    return pointer + "/" + segment.replace("~", "~0").replace("/", "~1");
  }

  private static boolean isTrailingUrlPunctuation(char value) {
    return ".,;:!?)]}".indexOf(value) >= 0;
  }
}
