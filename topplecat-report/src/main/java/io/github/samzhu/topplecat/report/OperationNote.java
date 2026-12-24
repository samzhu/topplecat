package io.github.samzhu.topplecat.report;

import io.github.samzhu.topplecat.core.EvidenceSafety;
import io.github.samzhu.topplecat.core.JsonPointerPath;
import io.github.samzhu.topplecat.core.OperationInputBinding;
import io.github.samzhu.topplecat.core.ToppleCatException;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

public final class OperationNote {
  private static final int MAX_TEXT_LENGTH = 4096;
  private static final Pattern JAVA_NAME = Pattern.compile("[\\p{L}_][\\p{L}\\p{N}_]{0,127}");
  private static final Pattern EXTERNAL_LINK =
      Pattern.compile("(?i)(?<![a-z0-9+.-])(?:[a-z][a-z0-9+.-]*:(?=\\S)|//|www\\.)\\S*");
  private static final Pattern MARKDOWN_LINK = Pattern.compile("!?\\[[^\\]]*\\]\\([^)]*(?:\\)|$)");

  private final Site site;
  private final Slot slot;
  private final Origin origin;
  private final String text;
  private final String interfaceMethod;

  private OperationNote(Site site, Slot slot, Origin origin, String text, String interfaceMethod) {
    this.site = site;
    this.slot = slot;
    this.origin = origin;
    this.text = text;
    this.interfaceMethod = interfaceMethod;
  }

  public static Optional<OperationNote> create(Site site, Slot slot, Origin origin, String text) {
    return create(site, slot, origin, text, null);
  }

  /** A Review-only source, limited to simple names without a package, path or JVM descriptor. */
  public static Optional<OperationNote> fromOpenApiInterface(
      Site site, Slot slot, String text, String type, String method) {
    if (type == null || method == null) return Optional.empty();
    String source = type + "#" + method;
    if (!safeInterfaceMethod(source)) return Optional.empty();
    return create(site, slot, Origin.OPENAPI, text, source);
  }

  private static boolean safeInterfaceMethod(String source) {
    int split = source.indexOf('#');
    return split > 0
        && safeName(source.substring(0, split))
        && safeName(source.substring(split + 1))
        && safeText(source);
  }

  private static boolean safeName(String name) {
    return JAVA_NAME.matcher(name).matches() && !EvidenceSafety.isSensitiveKey(name, "");
  }

  static void requireInterfaceMethod(Origin origin, String source) {
    if (source != null && (origin != Origin.OPENAPI || !safeInterfaceMethod(source))) {
      throw new ToppleCatException("Invalid OpenAPI interface source.");
    }
  }

  private static Optional<OperationNote> create(
      Site site, Slot slot, Origin origin, String text, String interfaceMethod) {
    if (site == null || slot == null || origin == null || !safeText(text)) {
      return Optional.empty();
    }
    if (slot instanceof Input input) {
      OperationInputBinding binding = input.binding();
      if (containsDisallowedControl(binding.name())
          || containsDisallowedControl(binding.jsonPointer())
          || EvidenceSafety.isSensitiveKey(binding.name(), binding.jsonPointer())
          || containsSensitivePointerSegment(binding.jsonPointer())) {
        return Optional.empty();
      }
    } else if (slot instanceof Expected expected) {
      String expectedPointer = pointerForExpected(expected.expectedKey(), expected.pointer());
      if (EvidenceSafety.isSensitiveKey(expected.expectedKey(), expectedPointer)
          || containsSensitivePointerSegment(expectedPointer)) {
        return Optional.empty();
      }
    } else if (slot instanceof Observed observed
        && containsSensitivePointerSegment(observed.pointer())) {
      return Optional.empty();
    }
    return Optional.of(new OperationNote(site, slot, origin, text, interfaceMethod));
  }

  public static List<OperationNote> unambiguous(List<OperationNote> notes) {
    Objects.requireNonNull(notes, "notes");
    Map<Position, OperationNote> unique = new HashMap<>();
    Set<Position> conflicts = new HashSet<>();
    for (OperationNote note : notes) {
      Objects.requireNonNull(note, "note");
      Position position = new Position(note.site, note.slot);
      if (unique.putIfAbsent(position, note) != null) conflicts.add(position);
    }
    return unique.entrySet().stream()
        .filter(entry -> !conflicts.contains(entry.getKey()))
        .map(Map.Entry::getValue)
        .sorted(ORDER)
        .toList();
  }

  public Site site() {
    return site;
  }

  public Slot slot() {
    return slot;
  }

  public Origin origin() {
    return origin;
  }

  public String text() {
    return text;
  }

  String interfaceMethod() {
    return interfaceMethod;
  }

  private static boolean safeText(String text) {
    if (text == null || text.isBlank() || text.length() > MAX_TEXT_LENGTH) return false;
    if (containsDisallowedControl(text)) return false;
    if (text.indexOf('<') >= 0
        || text.indexOf('>') >= 0
        || EXTERNAL_LINK.matcher(text).find()
        || MARKDOWN_LINK.matcher(text).find()) {
      return false;
    }
    return text.equals(EvidenceSafety.safeText(text));
  }

  static void requireSafeText(String text) {
    if (!safeText(text)) {
      throw new ToppleCatException("Operation note text is invalid.");
    }
  }

  private static boolean containsDisallowedControl(String text) {
    for (int offset = 0; offset < text.length(); ) {
      int codePoint = text.codePointAt(offset);
      int type = Character.getType(codePoint);
      if (Character.isISOControl(codePoint)
          || type == Character.FORMAT
          || type == Character.LINE_SEPARATOR
          || type == Character.PARAGRAPH_SEPARATOR) {
        return true;
      }
      offset += Character.charCount(codePoint);
    }
    return false;
  }

  private static String pointerForExpected(String expectedKey, String pointer) {
    String root = "/" + expectedKey.replace("~", "~0").replace("/", "~1");
    return pointer.isEmpty() ? root : root + pointer;
  }

  private static boolean containsSensitivePointerSegment(String pointer) {
    if (pointer.isEmpty()) return false;
    StringBuilder path = new StringBuilder();
    for (String segment : pointer.substring(1).split("/", -1)) {
      path.append('/').append(segment);
      String key = segment.replace("~1", "/").replace("~0", "~");
      if (EvidenceSafety.isSensitiveKey(key, path.toString())) return true;
    }
    return false;
  }

  private static String requireText(String value, String field) {
    if (value == null || value.isBlank() || containsDisallowedControl(value)) {
      throw new ToppleCatException("Operation note " + field + " is invalid.");
    }
    return value;
  }

  private static String pointer(String value) {
    if (value == null || containsDisallowedControl(value) || !JsonPointerPath.isValid(value)) {
      throw new ToppleCatException("Operation note JSON pointer is invalid.");
    }
    return value;
  }

  private record Position(Site site, Slot slot) {}

  private static final Comparator<OperationNote> ORDER =
      Comparator.comparing((OperationNote note) -> note.site.acId())
          .thenComparingInt(note -> note.site.stepIndex())
          .thenComparing(note -> note.site.stepId())
          .thenComparing(note -> note.site.operationId())
          .thenComparing((left, right) -> compareSlots(left.slot, right.slot));

  private static int compareSlots(Slot left, Slot right) {
    int leftRank = slotRank(left);
    int rightRank = slotRank(right);
    if (leftRank != rightRank) return Integer.compare(leftRank, rightRank);
    if (left instanceof Input leftInput && right instanceof Input rightInput) {
      OperationInputBinding leftBinding = leftInput.binding();
      OperationInputBinding rightBinding = rightInput.binding();
      int comparison = leftBinding.name().compareTo(rightBinding.name());
      if (comparison != 0) return comparison;
      comparison = leftBinding.in().compareTo(rightBinding.in());
      if (comparison != 0) return comparison;
      comparison = Integer.compare(leftBinding.argumentIndex(), rightBinding.argumentIndex());
      if (comparison != 0) return comparison;
      return leftBinding.jsonPointer().compareTo(rightBinding.jsonPointer());
    }
    if (left instanceof Expected leftExpected && right instanceof Expected rightExpected) {
      int comparison = leftExpected.expectedKey().compareTo(rightExpected.expectedKey());
      return comparison != 0
          ? comparison
          : leftExpected.pointer().compareTo(rightExpected.pointer());
    }
    if (left instanceof Observed leftObserved && right instanceof Observed rightObserved) {
      return leftObserved.pointer().compareTo(rightObserved.pointer());
    }
    return 0;
  }

  private static int slotRank(Slot slot) {
    if (slot instanceof Summary) return 0;
    if (slot instanceof Input) return 1;
    if (slot instanceof Expected) return 2;
    return 3;
  }

  @Override
  public boolean equals(Object other) {
    if (this == other) return true;
    if (!(other instanceof OperationNote note)) return false;
    return site.equals(note.site)
        && slot.equals(note.slot)
        && origin == note.origin
        && text.equals(note.text)
        && Objects.equals(interfaceMethod, note.interfaceMethod);
  }

  @Override
  public int hashCode() {
    return Objects.hash(site, slot, origin, text, interfaceMethod);
  }

  public record Site(String acId, int stepIndex, String stepId, String operationId) {
    public Site {
      acId = requireText(acId, "AC ID");
      if (stepIndex < 0) {
        throw new ToppleCatException("Operation note step index must not be negative.");
      }
      stepId = requireText(stepId, "step ID");
      operationId = requireText(operationId, "operation ID");
    }
  }

  public sealed interface Slot permits Summary, Input, Expected, Observed {}

  public record Summary() implements Slot {}

  public record Input(OperationInputBinding binding) implements Slot {
    public Input {
      Objects.requireNonNull(binding, "binding");
    }
  }

  public record Expected(String expectedKey, String pointer) implements Slot {
    public Expected {
      expectedKey = requireText(expectedKey, "expected key");
      pointer = OperationNote.pointer(pointer);
    }
  }

  public record Observed(String pointer) implements Slot {
    public Observed {
      pointer = OperationNote.pointer(pointer);
    }
  }

  public enum Origin {
    OPENAPI,
    GRAPHQL
  }
}
