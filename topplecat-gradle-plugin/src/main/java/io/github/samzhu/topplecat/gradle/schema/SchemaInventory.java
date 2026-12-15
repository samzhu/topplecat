package io.github.samzhu.topplecat.gradle.schema;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public record SchemaInventory(
    String source,
    List<String> namespaces,
    List<Table> tables,
    Map<String, Object> objects,
    List<String> gaps) {

  public SchemaInventory {
    namespaces = namespaces == null ? List.of() : List.copyOf(namespaces);
    tables = tables == null ? List.of() : List.copyOf(tables);
    objects = objects == null ? Map.of() : immutableMap(objects);
    gaps = gaps == null ? List.of() : List.copyOf(gaps);
  }

  public record Table(
      String schema, String name, String comment, List<Column> columns, List<Key> keys) {
    public Table {
      columns = columns == null ? List.of() : List.copyOf(columns);
      keys = keys == null ? List.of() : List.copyOf(keys);
    }
  }

  public record Column(
      String name,
      String type,
      boolean nullable,
      String defaultValue,
      String comment,
      String generation) {
    public Column(String name, String type, boolean nullable, String defaultValue, String comment) {
      this(name, type, nullable, defaultValue, comment, "");
    }

    public Column {
      generation = generation == null ? "" : generation;
    }
  }

  public record Key(
      String name,
      String kind,
      List<String> columns,
      String referencedTable,
      List<String> referencedColumns) {
    public Key {
      columns = columns == null ? List.of() : List.copyOf(columns);
      referencedColumns = referencedColumns == null ? List.of() : List.copyOf(referencedColumns);
    }
  }

  private static Map<String, Object> immutableMap(Map<String, Object> values) {
    Map<String, Object> copy = new LinkedHashMap<>();
    values.forEach((key, value) -> copy.put(key, immutableValue(value)));
    return Collections.unmodifiableMap(copy);
  }

  private static Object immutableValue(Object value) {
    if (value instanceof Map<?, ?> map) {
      Map<Object, Object> copy = new LinkedHashMap<>();
      map.forEach((key, item) -> copy.put(key, immutableValue(item)));
      return Collections.unmodifiableMap(copy);
    }
    if (value instanceof List<?> list)
      return list.stream().map(SchemaInventory::immutableValue).toList();
    return value;
  }
}
