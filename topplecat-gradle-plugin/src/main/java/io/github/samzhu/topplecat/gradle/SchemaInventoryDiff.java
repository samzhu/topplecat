package io.github.samzhu.topplecat.gradle;

import io.github.samzhu.topplecat.gradle.schema.SchemaInventory;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import tools.jackson.databind.json.JsonMapper;

/** Reports structural changes against previously generated ToppleCat table sources. */
final class SchemaInventoryDiff {
  private static final JsonMapper JSON = JsonMapper.builder().build();
  private static final Pattern STRING_ATTRIBUTE =
      Pattern.compile("(?s)\\b([A-Za-z_$][\\w$]*)\\s*=\\s*(\"(?:\\\\.|[^\"\\\\])*\")");

  private SchemaInventoryDiff() {}

  static List<String> compare(Path module, SchemaInventory inventory, List<String> shareableTables)
      throws IOException {
    Path root = module.resolve("src/test/java");
    Map<String, PreviousTable> oldTables = new LinkedHashMap<>();
    if (Files.isDirectory(root)) {
      try (Stream<Path> paths = Files.walk(root)) {
        for (Path file :
            paths
                .filter(Files::isRegularFile)
                .filter(path -> path.toString().endsWith(".java"))
                .sorted()
                .toList()) {
          String source = Files.readString(file);
          if (!source.contains("@Generated(\"ToppleCat\")")) continue;
          String body = annotation(source, "@SpecTable");
          if (body == null) continue;
          String identity = stringAttribute(body, "name");
          if (identity == null) continue;
          PreviousTable prior = parseTable(identity, source);
          PreviousTable duplicate = oldTables.putIfAbsent(identity, prior);
          if (duplicate != null) oldTables.put(identity, PreviousTable.ambiguous(identity));
        }
      }
    }

    Map<String, SchemaInventory.Table> selected = new TreeMap<>();
    for (SchemaInventory.Table table : inventory.tables()) {
      String identity = qualified(table);
      if (shareableTables.contains(identity)) selected.put(identity, table);
    }
    List<String> changes = new ArrayList<>();
    for (var item : selected.entrySet()) {
      String identity = item.getKey();
      SchemaInventory.Table current = item.getValue();
      PreviousTable previous = oldTables.get(identity);
      if (previous == null) {
        changes.add("added table " + identity);
        current
            .columns()
            .forEach(column -> changes.add("  added column " + identity + "." + column.name()));
        current.keys().forEach(key -> changes.add("  added " + key.kind() + " " + key.name()));
        continue;
      }
      if (previous.ambiguous()) {
        changes.add("cannot compare table " + identity + ": multiple generated sources claim it");
        continue;
      }
      compareColumns(identity, previous.columns(), current.columns(), changes);
      compareKeys(identity, previous.keys(), current.keys(), changes);
    }
    return List.copyOf(changes);
  }

  private static PreviousTable parseTable(String identity, String source) {
    Map<String, PreviousColumn> columns = new TreeMap<>();
    for (String body : annotations(source, "@SpecColumn")) {
      String name = stringAttribute(body, "name");
      if (name != null) {
        columns.put(
            name,
            new PreviousColumn(
                stringAttribute(body, "type"),
                "true".equals(attribute(body, "nullable")),
                stringAttribute(body, "defaultValue"),
                stringAttribute(body, "description"),
                nil(stringAttribute(body, "generation"))));
      }
    }
    Map<String, PreviousKey> keys = new TreeMap<>();
    for (String body : annotations(source, "@SpecConstraint")) {
      String name = stringAttribute(body, "name");
      if (name != null) {
        String kind = stringAttribute(body, "kind");
        if (kind == null) {
          Matcher matcher =
              Pattern.compile("\\bkind\\s*=\\s*SpecConstraint\\.Kind\\.([A-Z_]+)").matcher(body);
          if (matcher.find()) kind = matcher.group(1);
        }
        keys.put(
            name,
            new PreviousKey(
                kind,
                arrayAttribute(body, "columns"),
                stringAttribute(body, "referencedTable"),
                arrayAttribute(body, "referencedColumns")));
      }
    }
    return new PreviousTable(identity, columns, keys, false);
  }

  private static void compareColumns(
      String table,
      Map<String, PreviousColumn> before,
      List<SchemaInventory.Column> after,
      List<String> changes) {
    Map<String, SchemaInventory.Column> current = new TreeMap<>();
    after.forEach(column -> current.put(column.name(), column));
    before.forEach((name, old) -> {
      SchemaInventory.Column value = current.remove(name);
      if (value == null) {
        changes.add("removed column " + table + "." + name);
        return;
      }
      field(changes, "column " + table + "." + name + ".type", old.type(), value.type());
      field(
          changes, "column " + table + "." + name + ".nullable", old.nullable(), value.nullable());
      field(
          changes,
          "column " + table + "." + name + ".default",
          old.defaultValue(),
          nil(value.defaultValue()));
      field(
          changes,
          "column " + table + "." + name + ".comment",
          old.comment(),
          nil(value.comment()));
      field(
          changes,
          "column " + table + "." + name + ".generation",
          old.generation(),
          nil(value.generation()));
    });
    current.forEach((name, value) -> changes.add("added column " + table + "." + name));
  }

  private static void compareKeys(
      String table,
      Map<String, PreviousKey> before,
      List<SchemaInventory.Key> after,
      List<String> changes) {
    Map<String, SchemaInventory.Key> current = new TreeMap<>();
    after.forEach(key -> current.put(key.name(), key));
    before.forEach((name, old) -> {
      SchemaInventory.Key value = current.remove(name);
      if (value == null) {
        changes.add("removed key " + table + "." + name);
        return;
      }
      PreviousKey now =
          new PreviousKey(
              value.kind(),
              value.columns(),
              nil(value.referencedTable()),
              value.referencedColumns());
      if (!old.equals(now))
        changes.add("changed key " + table + "." + name + ": " + old + " -> " + now);
    });
    current.forEach((name, key) -> changes.add("added " + key.kind() + " " + table + "." + name));
  }

  private static void field(List<String> lines, String name, Object before, Object after) {
    if (!java.util.Objects.equals(before, after)) {
      lines.add(
          "changed "
              + name
              + ": "
              + quote(String.valueOf(before))
              + " -> "
              + quote(String.valueOf(after)));
    }
  }

  private static String annotation(String source, String name) {
    List<String> bodies = annotations(source, name);
    return bodies.isEmpty() ? null : bodies.get(0);
  }

  private static List<String> annotations(String source, String name) {
    List<String> bodies = new ArrayList<>();
    int searchFrom = 0;
    while (true) {
      int start = source.indexOf(name, searchFrom);
      if (start < 0) return bodies;
      int open = start + name.length();
      while (open < source.length() && Character.isWhitespace(source.charAt(open))) open++;
      if (open >= source.length() || source.charAt(open) != '(') {
        searchFrom = open;
        continue;
      }
      int depth = 1;
      boolean quoted = false;
      boolean escaped = false;
      int cursor = open + 1;
      for (; cursor < source.length() && depth > 0; cursor++) {
        char character = source.charAt(cursor);
        if (quoted) {
          if (escaped) escaped = false;
          else if (character == '\\') escaped = true;
          else if (character == '"') quoted = false;
        } else if (character == '"') quoted = true;
        else if (character == '(') depth++;
        else if (character == ')') depth--;
      }
      if (depth != 0) return bodies;
      bodies.add(source.substring(open + 1, cursor - 1));
      searchFrom = cursor;
    }
  }

  private static String attribute(String body, String name) {
    Matcher matcher =
        Pattern.compile("\\b" + Pattern.quote(name) + "\\s*=\\s*([^,}]+)").matcher(body);
    return matcher.find() ? matcher.group(1).trim() : null;
  }

  private static String stringAttribute(String body, String name) {
    Matcher matcher = STRING_ATTRIBUTE.matcher(body);
    while (matcher.find())
      if (name.equals(matcher.group(1))) {
        try {
          return JSON.readValue(matcher.group(2), String.class);
        } catch (Exception ignored) {
          return matcher.group(2).substring(1, matcher.group(2).length() - 1);
        }
      }
    return null;
  }

  private static List<String> arrayAttribute(String body, String name) {
    Matcher matcher = Pattern.compile("\\b" + Pattern.quote(name) + "\\s*=\\s*\\{").matcher(body);
    if (!matcher.find()) return List.of();
    List<String> result = new ArrayList<>();
    int close = arrayClose(body, matcher.end());
    if (close < 0) return List.of();
    Matcher strings =
        Pattern.compile("\"(?:\\\\.|[^\"\\\\])*\"").matcher(body.substring(matcher.end(), close));
    while (strings.find()) {
      try {
        result.add(JSON.readValue(strings.group(), String.class));
      } catch (Exception ignored) {
      }
    }
    return List.copyOf(result);
  }

  private static int arrayClose(String body, int start) {
    boolean quoted = false;
    boolean escaped = false;
    for (int index = start; index < body.length(); index++) {
      char value = body.charAt(index);
      if (quoted) {
        if (escaped) escaped = false;
        else if (value == '\\') escaped = true;
        else if (value == '"') quoted = false;
      } else if (value == '"') quoted = true;
      else if (value == '}') return index;
    }
    return -1;
  }

  private static String qualified(SchemaInventory.Table table) {
    return table.schema() == null || table.schema().isBlank()
        ? table.name()
        : table.schema() + "." + table.name();
  }

  private static String nil(String value) {
    return value == null ? "" : value;
  }

  private static String quote(String value) {
    return "\"" + value + "\"";
  }

  private record PreviousTable(
      String name,
      Map<String, PreviousColumn> columns,
      Map<String, PreviousKey> keys,
      boolean ambiguous) {
    static PreviousTable ambiguous(String name) {
      return new PreviousTable(name, Map.of(), Map.of(), true);
    }
  }

  private record PreviousColumn(
      String type, boolean nullable, String defaultValue, String comment, String generation) {}

  private record PreviousKey(
      String kind, List<String> columns, String referencedTable, List<String> referencedColumns) {}
}
