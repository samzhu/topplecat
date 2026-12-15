package io.github.samzhu.topplecat.gradle.schema;

import java.lang.reflect.Array;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import javax.sql.DataSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

public final class SchemaCapture {
  private static final JsonMapper JSON = JsonMapper.builder().build();
  private static final Set<String> SYSTEM_SCHEMAS =
      Set.of("information_schema", "pg_catalog", "pg_toast");
  private static final Set<String> LIQUIBASE_TABLES =
      Set.of("databasechangelog", "databasechangeloglock");

  private SchemaCapture() {}

  public static SchemaInventory read(DataSource db, String source, List<String> namespaces)
      throws Exception {
    if (db == null) throw new IllegalArgumentException("DataSource is required");
    String sourceName = safeSource(source);
    List<String> requested = namespaces == null ? List.of() : List.copyOf(namespaces);
    try (Connection connection = db.getConnection()) {
      ApplicationTables discovered =
          requested.isEmpty() ? discoverApplicationTables(connection) : null;
      List<String> selected =
          discovered == null ? resolveNamespaces(connection, requested) : discovered.namespaces();
      List<String> namespaceGaps = missingNamespaces(connection, requested);
      if (liquibaseAvailable()) {
        SchemaInventory inventory = readLiquibase(connection, sourceName, selected);
        inventory = addGaps(reconcilePostgres(connection, inventory, true), namespaceGaps);
        return discovered == null
            ? inventory
            : filterApplicationTables(inventory, discovered.tableIds());
      }
      SchemaInventory inventory = readJdbc(connection, sourceName, selected);
      inventory = addGaps(reconcilePostgres(connection, inventory, false), namespaceGaps);
      return discovered == null
          ? inventory
          : filterApplicationTables(inventory, discovered.tableIds());
    }
  }

  private static ApplicationTables discoverApplicationTables(Connection connection)
      throws SQLException {
    if (!connection
        .getMetaData()
        .getDatabaseProductName()
        .toLowerCase(java.util.Locale.ROOT)
        .contains("postgres")) {
      throw new SQLException("Automatic namespace discovery requires PostgreSQL");
    }
    Set<String> namespaces = new TreeSet<>();
    Set<String> tableIds = new TreeSet<>();
    String sql =
        "select n.nspname,c.relname from pg_class c "
            + "join pg_namespace n on n.oid=c.relnamespace "
            + "where c.relkind in ('r','p','f') "
            + "and n.nspname not in ('information_schema','pg_catalog','pg_toast') "
            + "and n.nspname !~ '^pg_' "
            + "and lower(c.relname) <> all (?) "
            + "and not exists (select 1 from pg_depend d where d.classid='pg_class'::regclass "
            + "and d.objid=c.oid and d.refclassid='pg_extension'::regclass and d.deptype='e') "
            + "order by n.nspname,c.relname";
    try (var statement = connection.prepareStatement(sql)) {
      statement.setArray(1, connection.createArrayOf("text", LIQUIBASE_TABLES.toArray()));
      try (ResultSet rows = statement.executeQuery()) {
        while (rows.next()) {
          String schema = rows.getString(1);
          String name = rows.getString(2);
          namespaces.add(schema);
          tableIds.add(qualify(schema, name));
        }
      }
    }
    if (tableIds.isEmpty()) {
      throw new SQLException("PostgreSQL migrations produced no application tables to capture");
    }
    return new ApplicationTables(List.copyOf(namespaces), Set.copyOf(tableIds));
  }

  private static SchemaInventory filterApplicationTables(
      SchemaInventory inventory, Set<String> tableIds) {
    List<SchemaInventory.Table> tables =
        inventory.tables().stream()
            .filter(table -> tableIds.contains(qualify(table.schema(), table.name())))
            .toList();
    if (tables.size() != tableIds.size()) {
      Set<String> captured = new TreeSet<>();
      inventory.tables().forEach(table -> captured.add(qualify(table.schema(), table.name())));
      Set<String> missing = new TreeSet<>(tableIds);
      missing.removeAll(captured);
      List<String> gaps = new ArrayList<>(inventory.gaps());
      gaps.add("PostgreSQL application table discovery was not fully captured: " + missing);
      return new SchemaInventory(
          inventory.source(),
          inventory.namespaces(),
          tables,
          inventory.objects(),
          gaps.stream().distinct().toList());
    }
    return new SchemaInventory(
        inventory.source(), inventory.namespaces(), tables, inventory.objects(), inventory.gaps());
  }

  private record ApplicationTables(List<String> namespaces, Set<String> tableIds) {}

  public static SchemaInventory snapshot(Path path, String source, List<String> namespaces)
      throws Exception {
    if (path == null || !Files.isRegularFile(path)) {
      throw new IllegalArgumentException("Liquibase JSON snapshot file does not exist: " + path);
    }
    JsonNode root = JSON.readTree(Files.readAllBytes(path));
    JsonNode snapshot = root.path("snapshot");
    JsonNode rawObjects = snapshot.path("objects");
    if (!snapshot.isObject() || !rawObjects.isObject() || rawObjects.isEmpty()) {
      throw new IllegalArgumentException("Liquibase JSON snapshot has no objects");
    }
    for (var typeEntry : rawObjects.properties()) {
      if (!typeEntry.getValue().isArray()) {
        throw new IllegalArgumentException(
            "Liquibase snapshot object collection is not an array: " + typeEntry.getKey());
      }
    }

    List<String> requested = namespaces == null ? List.of() : List.copyOf(namespaces);
    List<String> snapshotGaps = new ArrayList<>();
    for (String keyType : List.of("PrimaryKey", "UniqueConstraint", "ForeignKey")) {
      JsonNode typeEntries = rawObjects.path("liquibase.structure.core." + keyType);
      SnapshotInclusion included = snapshotIncludes(snapshot, keyType);
      if (included == SnapshotInclusion.EXCLUDED) {
        snapshotGaps.add("Liquibase snapshot excludes " + keyType + " observations");
      } else if (!typeEntries.isArray() && included == SnapshotInclusion.UNKNOWN) {
        snapshotGaps.add(
            "Liquibase snapshot does not establish whether "
                + keyType
                + " observations are complete");
      }
    }
    List<String> snapshotNamespaces = new ArrayList<>();
    Map<String, JsonNode> schemasById = new LinkedHashMap<>();
    JsonNode schemaNodes = rawObjects.path("liquibase.structure.core.Schema");
    if (schemaNodes.isArray()) {
      for (JsonNode entry : schemaNodes) {
        JsonNode schema = entry.path("schema");
        String id = text(schema, "snapshotId");
        String name = text(schema, "name");
        if (name != null) snapshotNamespaces.add(name);
        if (id != null) schemasById.put(id, schema);
      }
    }
    List<String> selected =
        requested.isEmpty() ? snapshotNamespaces.stream().distinct().sorted().toList() : requested;
    for (String namespace : selected) {
      if (!snapshotNamespaces.contains(namespace)) {
        throw new IllegalArgumentException(
            "Snapshot does not contain requested namespace: " + namespace);
      }
    }

    Map<String, JsonNode> tableNodes = new LinkedHashMap<>();
    JsonNode columnArray = rawObjects.path("liquibase.structure.core.Column");
    JsonNode tableArray = rawObjects.path("liquibase.structure.core.Table");
    if (tableArray.isArray()) {
      for (JsonNode entry : tableArray) {
        JsonNode table = entry.path("table");
        String id = text(table, "snapshotId");
        String schemaReference = text(table, "schema");
        String tableName = text(table, "name");
        if (!table.isObject() || blank(id) || blank(schemaReference) || blank(tableName)) {
          snapshotGaps.add("Snapshot contains an incomplete table observation");
          continue;
        }
        if (schemaReference != null
            && schemaReference.contains("#")
            && !schemasById.containsKey(relationId(schemaReference))) {
          throw new IllegalArgumentException(
              "Liquibase snapshot contains an unresolved table schema reference");
        }
        String schema = referenceName(schemaReference, schemasById);
        if (id != null && schema != null && selected.contains(schema)) tableNodes.put(id, table);
      }
    }
    Map<String, String> columnNames = new LinkedHashMap<>();
    if (columnArray.isArray())
      for (JsonNode wrapped : columnArray) {
        JsonNode column = wrapped.path("column");
        if (!column.isObject()) {
          snapshotGaps.add("Snapshot contains a malformed column observation");
          continue;
        }
        String id = text(column, "snapshotId");
        String name = text(column, "name");
        String relation = relationId(text(column, "relation"));
        if (tableNodes.containsKey(relation)) {
          if (blank(id) || blank(name))
            snapshotGaps.add("Snapshot contains an incomplete column observation");
          else columnNames.put(id, name);
        }
      }

    List<SchemaInventory.Table> tables = new ArrayList<>();
    List<Map<String, Object>> constraintSummaries = new ArrayList<>();
    for (Map.Entry<String, JsonNode> entry : tableNodes.entrySet()) {
      JsonNode node = entry.getValue();
      String schema = referenceName(text(node, "schema"), schemasById);
      String tableName = text(node, "name");
      if (blank(schema) || blank(tableName)) {
        snapshotGaps.add("Snapshot contains a table without a resolved namespace and name");
      }
      List<SchemaInventory.Column> columns = new ArrayList<>();
      if (columnArray.isArray()) {
        for (JsonNode wrapped : columnArray) {
          JsonNode column = wrapped.path("column");
          if (!entry.getKey().equals(relationId(text(column, "relation")))) continue;
          JsonNode type = column.path("type");
          String typeName = text(type, "typeName");
          if (typeName == null) typeName = text(type, "name");
          String rawOrder = unwrapNumber(text(column, "order"));
          ColumnNullability nullable = snapshotNullability(column.path("nullable"));
          String size = unwrapNumber(text(type, "columnSize"));
          String scale = unwrapNumber(text(type, "decimalDigits"));
          if (typeName != null && size != null && !typeName.contains("(")) {
            typeName += "(" + size + (scale == null || "0".equals(scale) ? "" : "," + scale) + ")";
          }
          columns.add(
              new SchemaInventory.Column(
                  text(column, "name"),
                  typeName,
                  nullable == ColumnNullability.NULLABLE,
                  text(column, "defaultValue"),
                  text(column, "remarks")));
          if (blank(rawOrder)) {
            snapshotGaps.add(
                "Snapshot has missing column order for "
                    + qualify(schema, tableName)
                    + "."
                    + text(column, "name"));
          }
          if (nullable == ColumnNullability.UNKNOWN) {
            snapshotGaps.add(
                "Snapshot has missing or invalid column nullability for "
                    + qualify(schema, tableName)
                    + "."
                    + text(column, "name"));
          }
        }
      }
      columns.sort(
          Comparator.comparingInt(
              column -> snapshotOrder(rawObjects, entry.getKey(), column.name())));
      if (columns.isEmpty()
          || columns.stream().anyMatch(column -> blank(column.name()) || blank(column.type()))) {
        snapshotGaps.add(
            "Snapshot has missing or incomplete column definitions for "
                + qualify(schema, tableName));
      }
      List<SchemaInventory.Key> keys =
          snapshotKeys(
              rawObjects,
              entry.getKey(),
              tableNodes,
              schemasById,
              columnNames,
              constraintSummaries,
              snapshotGaps);
      tables.add(
          new SchemaInventory.Table(schema, tableName, text(node, "remarks"), columns, keys));
    }
    tables.sort(
        Comparator.comparing(SchemaInventory.Table::schema)
            .thenComparing(SchemaInventory.Table::name));

    Map<String, Object> objects = snapshotObjectSummaries(rawObjects, selected, schemasById);
    List<String> defaultWarnings =
        tables.stream()
            .flatMap(table ->
                table.columns().stream()
                    .filter(column -> !blank(column.defaultValue()))
                    .map(column ->
                        qualify(table.schema(), table.name())
                            + "."
                            + column.name()
                            + " has a normalized snapshot default; exact original SQL cannot be"
                            + " guaranteed"))
            .sorted()
            .toList();
    if (!defaultWarnings.isEmpty()) objects.put("defaultWarnings", defaultWarnings);
    if (!constraintSummaries.isEmpty())
      objects.put("constraints", List.copyOf(constraintSummaries));
    List<String> gaps = new ArrayList<>(snapshotGaps);
    for (String requiredType : List.of("Table", "Column")) {
      if (!rawObjects.has("liquibase.structure.core." + requiredType)) {
        gaps.add("Snapshot does not contain Liquibase " + requiredType + " observations");
      }
    }
    if (tables.isEmpty()) gaps.add("No tables were present in the selected snapshot scope");
    return new SchemaInventory(
        safeSource(source == null || source.isBlank() ? path.getFileName().toString() : source),
        selected,
        tables,
        objects,
        gaps);
  }

  private static SchemaInventory readJdbc(
      Connection connection, String source, List<String> namespaces) throws SQLException {
    DatabaseMetaData metadata = connection.getMetaData();
    List<SchemaInventory.Table> tables = new ArrayList<>();
    Map<String, Object> objects = new TreeMap<>();
    List<String> gaps = new ArrayList<>();
    for (String schema : namespaces) {
      Map<String, MutableTable> byName = new TreeMap<>();
      try (ResultSet tableRows =
          metadata.getTables(
              connection.getCatalog(),
              schema,
              "%",
              new String[] {
                "TABLE", "VIEW", "MATERIALIZED VIEW", "FOREIGN TABLE", "PARTITIONED TABLE"
              })) {
        while (tableRows.next()) {
          String name = tableRows.getString("TABLE_NAME");
          String type = tableRows.getString("TABLE_TYPE");
          String comment = tableRows.getString("REMARKS");
          if ("TABLE".equalsIgnoreCase(type)
              || "PARTITIONED TABLE".equalsIgnoreCase(type)
              || "FOREIGN TABLE".equalsIgnoreCase(type)) {
            byName.put(name, new MutableTable(schema, name, comment));
          } else {
            addObject(
                objects, type, Map.of("schema", schema, "name", name, "comment", nil(comment)));
          }
        }
      } catch (SQLException error) {
        gaps.add("Cannot enumerate tables in namespace " + schema + ": " + error.getSQLState());
        continue;
      }
      for (MutableTable table : byName.values()) {
        try (ResultSet columns =
            metadata.getColumns(connection.getCatalog(), schema, table.name, "%")) {
          while (columns.next()) {
            String type = columns.getString("TYPE_NAME");
            int size = columns.getInt("COLUMN_SIZE");
            int scale = columns.getInt("DECIMAL_DIGITS");
            if (type != null
                && size > 0
                && (type.toLowerCase(java.util.Locale.ROOT).contains("char")
                    || type.toLowerCase(java.util.Locale.ROOT).contains("numeric")
                    || type.toLowerCase(java.util.Locale.ROOT).contains("decimal"))) {
              type += "(" + size + (scale == 0 ? "" : "," + scale) + ")";
            }
            int nullability = columns.getInt("NULLABLE");
            boolean nullabilityWasNull = columns.wasNull();
            ColumnNullability columnNullability =
                switch (nullability) {
                  case DatabaseMetaData.columnNoNulls -> ColumnNullability.NOT_NULLABLE;
                  case DatabaseMetaData.columnNullable -> ColumnNullability.NULLABLE;
                  case DatabaseMetaData.columnNullableUnknown -> ColumnNullability.UNKNOWN;
                  default -> ColumnNullability.UNKNOWN;
                };
            if (nullabilityWasNull
                || (nullability != DatabaseMetaData.columnNoNulls
                    && nullability != DatabaseMetaData.columnNullable
                    && nullability != DatabaseMetaData.columnNullableUnknown)) {
              gaps.add(
                  "JDBC returned invalid column nullability for "
                      + schema
                      + "."
                      + table.name
                      + "."
                      + columns.getString("COLUMN_NAME"));
            } else if (columnNullability == ColumnNullability.UNKNOWN) {
              gaps.add(
                  "JDBC column nullability is unknown for "
                      + schema
                      + "."
                      + table.name
                      + "."
                      + columns.getString("COLUMN_NAME"));
            }
            table.columns.add(
                new SchemaInventory.Column(
                    columns.getString("COLUMN_NAME"),
                    type,
                    columnNullability == ColumnNullability.NULLABLE,
                    columns.getString("COLUMN_DEF"),
                    columns.getString("REMARKS")));
          }
        } catch (SQLException error) {
          gaps.add(
              "Cannot enumerate columns for "
                  + schema
                  + "."
                  + table.name
                  + ": "
                  + error.getSQLState());
        }
        table.columns.sort(
            Comparator.comparingInt(
                column -> columnPosition(metadata, connection, schema, table.name, column.name())));
        readJdbcKeys(metadata, connection, table, gaps);
        tables.add(table.freeze());
      }
      readIndexes(metadata, connection, schema, objects, gaps);
    }
    if (tables.isEmpty()) gaps.add("No tables were visible in the selected namespace scope");
    if (!metadata.getDatabaseProductName().toLowerCase().contains("postgres")) {
      gaps.add(
          "Native catalog reconciliation is not implemented for "
              + metadata.getDatabaseProductName());
    }
    return new SchemaInventory(source, namespaces, tables, objects, gaps);
  }

  private static void readJdbcKeys(
      DatabaseMetaData metadata, Connection connection, MutableTable table, List<String> gaps) {
    try (ResultSet keys =
        metadata.getPrimaryKeys(connection.getCatalog(), table.schema, table.name)) {
      Map<String, List<OrderedName>> grouped = new TreeMap<>();
      while (keys.next())
        grouped
            .computeIfAbsent(keys.getString("PK_NAME"), ignored -> new ArrayList<>())
            .add(new OrderedName(keys.getShort("KEY_SEQ"), keys.getString("COLUMN_NAME")));
      grouped.forEach(
          (name, columns) -> table.keys.add(key(name, "PRIMARY_KEY", columns, null, List.of())));
    } catch (SQLException error) {
      gaps.add(
          "Cannot enumerate primary keys for "
              + table.schema
              + "."
              + table.name
              + ": "
              + error.getSQLState());
    }
    try (ResultSet keys =
        metadata.getImportedKeys(connection.getCatalog(), table.schema, table.name)) {
      Map<String, List<ForeignKeyRow>> grouped = new TreeMap<>();
      while (keys.next())
        grouped
            .computeIfAbsent(keys.getString("FK_NAME"), ignored -> new ArrayList<>())
            .add(
                new ForeignKeyRow(
                    keys.getShort("KEY_SEQ"),
                    keys.getString("FKCOLUMN_NAME"),
                    keys.getString("PKTABLE_SCHEM"),
                    keys.getString("PKTABLE_NAME"),
                    keys.getString("PKCOLUMN_NAME")));
      grouped.forEach((name, rows) -> {
        rows.sort(Comparator.comparingInt(ForeignKeyRow::sequence));
        ForeignKeyRow first = rows.get(0);
        table.keys.add(
            new SchemaInventory.Key(
                name,
                "FOREIGN_KEY",
                rows.stream().map(ForeignKeyRow::column).toList(),
                qualify(first.schema(), first.table()),
                rows.stream().map(ForeignKeyRow::referencedColumn).toList()));
      });
    } catch (SQLException error) {
      gaps.add(
          "Cannot enumerate foreign keys for "
              + table.schema
              + "."
              + table.name
              + ": "
              + error.getSQLState());
    }
  }

  private static SchemaInventory readLiquibase(
      Connection connection, String source, List<String> namespaces) throws Exception {
    Object database = null;
    try {
      ClassLoader loader = Thread.currentThread().getContextClassLoader();
      if (loader == null) loader = SchemaCapture.class.getClassLoader();
      Class<?> jdbcConnectionType =
          Class.forName("liquibase.database.jvm.JdbcConnection", true, loader);
      Object jdbcConnection =
          jdbcConnectionType.getConstructor(Connection.class).newInstance(connection);
      Class<?> databaseFactoryType =
          Class.forName("liquibase.database.DatabaseFactory", true, loader);
      Object factory = databaseFactoryType.getMethod("getInstance").invoke(null);
      database =
          databaseFactoryType
              .getMethod(
                  "findCorrectDatabaseImplementation",
                  Class.forName("liquibase.database.DatabaseConnection", true, loader))
              .invoke(factory, jdbcConnection);
      Class<?> catalogAndSchemaType = Class.forName("liquibase.CatalogAndSchema", true, loader);
      Object scopes;
      if (namespaces.isEmpty()) {
        scopes = Array.newInstance(catalogAndSchemaType, 1);
        Array.set(scopes, 0, catalogAndSchemaType.getField("DEFAULT").get(null));
      } else {
        scopes = Array.newInstance(catalogAndSchemaType, namespaces.size());
        for (int index = 0; index < namespaces.size(); index++) {
          Array.set(
              scopes,
              index,
              catalogAndSchemaType
                  .getConstructor(String.class, String.class)
                  .newInstance(null, namespaces.get(index)));
        }
      }
      Class<?> snapshotFactoryType =
          Class.forName("liquibase.snapshot.SnapshotGeneratorFactory", true, loader);
      Object snapshotFactory = snapshotFactoryType.getMethod("getInstance").invoke(null);
      Class<?> controlType = Class.forName("liquibase.snapshot.SnapshotControl", true, loader);
      Object control =
          controlType
              .getConstructor(Class.forName("liquibase.database.Database", true, loader))
              .newInstance(database);
      Object snapshot =
          snapshotFactoryType
              .getMethod(
                  "createSnapshot",
                  scopes.getClass(),
                  Class.forName("liquibase.database.Database", true, loader),
                  controlType)
              .invoke(snapshotFactory, scopes, database, control);
      Class<?> tableType = Class.forName("liquibase.structure.core.Table", true, loader);
      Set<?> sourceTables =
          (Set<?>) snapshot.getClass().getMethod("get", Class.class).invoke(snapshot, tableType);
      List<SchemaInventory.Table> tables = new ArrayList<>();
      Map<String, Object> objects = new TreeMap<>();
      for (Object table : sourceTables) {
        Object schemaObject = invoke(table, "getSchema");
        String schema = schemaObject == null ? "" : string(invoke(schemaObject, "getName"));
        if (!namespaces.isEmpty() && !namespaces.contains(schema)) continue;
        String name = string(invoke(table, "getName"));
        List<SchemaInventory.Column> columns = new ArrayList<>();
        for (Object column : (List<?>) invoke(table, "getColumns")) {
          Object dataType = invoke(column, "getType");
          String type = dataType == null ? null : string(invoke(dataType, "toString"));
          columns.add(
              new SchemaInventory.Column(
                  string(invoke(column, "getName")),
                  type,
                  !Boolean.FALSE.equals(invoke(column, "isNullable")),
                  string(invoke(column, "getDefaultValue")),
                  string(invoke(column, "getRemarks"))));
        }
        columns.sort(Comparator.comparingInt(column -> sourceColumnOrder(table, column.name())));
        List<SchemaInventory.Key> keys = new ArrayList<>();
        Object primary = invoke(table, "getPrimaryKey");
        if (primary != null)
          keys.add(
              new SchemaInventory.Key(
                  string(invoke(primary, "getName")),
                  "PRIMARY_KEY",
                  names(invoke(primary, "getColumns")),
                  null,
                  List.of()));
        for (Object unique : (List<?>) invoke(table, "getUniqueConstraints")) {
          keys.add(
              new SchemaInventory.Key(
                  string(invoke(unique, "getName")),
                  "UNIQUE",
                  names(invoke(unique, "getColumns")),
                  null,
                  List.of()));
        }
        for (Object foreign : (List<?>) invoke(table, "getOutgoingForeignKeys")) {
          Object target = invoke(foreign, "getPrimaryKeyTable");
          Object targetSchema = target == null ? null : invoke(target, "getSchema");
          String targetName =
              target == null
                  ? null
                  : qualify(
                      targetSchema == null ? null : string(invoke(targetSchema, "getName")),
                      string(invoke(target, "getName")));
          keys.add(
              new SchemaInventory.Key(
                  string(invoke(foreign, "getName")),
                  "FOREIGN_KEY",
                  names(invoke(foreign, "getForeignKeyColumns")),
                  targetName,
                  names(invoke(foreign, "getPrimaryKeyColumns"))));
        }
        tables.add(
            new SchemaInventory.Table(
                schema, name, string(invoke(table, "getRemarks")), columns, keys));
        for (Object index : (List<?>) invoke(table, "getIndexes")) {
          addObject(
              objects,
              "indexes",
              Map.of(
                  "schema",
                  schema,
                  "table",
                  name,
                  "name",
                  nil(string(invoke(index, "getName"))),
                  "columns",
                  names(invoke(index, "getColumns"))));
        }
      }
      tables.sort(
          Comparator.comparing(SchemaInventory.Table::schema)
              .thenComparing(SchemaInventory.Table::name));
      List<String> gaps = new ArrayList<>();
      if (!connection
          .getMetaData()
          .getDatabaseProductName()
          .toLowerCase(java.util.Locale.ROOT)
          .contains("postgres")) {
        gaps.add(
            "Native catalog reconciliation is not implemented for "
                + connection.getMetaData().getDatabaseProductName());
      }
      if (tables.isEmpty())
        gaps.add("Liquibase captured no tables in the selected namespace scope");
      return new SchemaInventory(source, namespaces, tables, objects, gaps);
    } catch (ReflectiveOperationException error) {
      Throwable cause = error.getCause() == null ? error : error.getCause();
      throw new Exception("Liquibase snapshot failed; JDBC fallback was not attempted", cause);
    }
  }

  private static SchemaInventory reconcilePostgres(
      Connection connection, SchemaInventory inventory, boolean compareSelectedKeys)
      throws SQLException {
    if (!connection.getMetaData().getDatabaseProductName().toLowerCase().contains("postgres"))
      return inventory;
    Map<String, Object> objects = mutableObjects(inventory.objects());
    List<String> gaps = new ArrayList<>(inventory.gaps());
    Map<String, SchemaInventory.Table> captured = new TreeMap<>();
    inventory.tables().forEach(table -> captured.put(qualify(table.schema(), table.name()), table));
    Map<String, String> nativeTables = new TreeMap<>();
    String tableSql =
        "select n.nspname,c.relname,coalesce(obj_description(c.oid,'pg_class'),'') as comment from"
            + " pg_class c join pg_namespace n on n.oid=c.relnamespace where n.nspname = any (?)"
            + " and c.relkind in ('r','p','f') order by n.nspname,c.relname";
    try (var statement = connection.prepareStatement(tableSql)) {
      statement.setArray(1, connection.createArrayOf("text", inventory.namespaces().toArray()));
      try (ResultSet rows = statement.executeQuery()) {
        while (rows.next()) {
          String schema = rows.getString("nspname");
          String name = rows.getString("relname");
          String qualified = qualify(schema, name);
          nativeTables.put(qualified, rows.getString("comment"));
          if (!captured.containsKey(qualified))
            gaps.add(
                "PostgreSQL catalog table was not captured by the selected source: " + qualified);
        }
      }
    } catch (SQLException error) {
      gaps.add("PostgreSQL table catalog reconciliation unavailable: " + error.getSQLState());
    }
    captured.keySet().stream()
        .filter(name -> !nativeTables.containsKey(name))
        .forEach(name ->
            gaps.add(
                "Selected source reported a table absent from the PostgreSQL catalog: " + name));
    Map<String, List<SchemaInventory.Column>> nativeColumns = new TreeMap<>();
    Map<String, Set<String>> generatedColumns = new TreeMap<>();
    String columnSql =
        "select n.nspname,c.relname,a.attname,format_type(a.atttypid,a.atttypmod) as"
            + " native_type,not a.attnotnull as nullable,pg_get_expr(d.adbin,d.adrelid) as"
            + " default_value,coalesce(col_description(c.oid,a.attnum),'') as"
            + " comment,a.attgenerated,a.attidentity from pg_attribute a join pg_class c on"
            + " c.oid=a.attrelid join pg_namespace n on n.oid=c.relnamespace left join pg_attrdef d"
            + " on d.adrelid=c.oid and d.adnum=a.attnum where n.nspname = any (?) and c.relkind in"
            + " ('r','p','f') and a.attnum > 0 and not a.attisdropped order by"
            + " n.nspname,c.relname,a.attnum";
    try (var statement = connection.prepareStatement(columnSql)) {
      statement.setArray(1, connection.createArrayOf("text", inventory.namespaces().toArray()));
      try (ResultSet rows = statement.executeQuery()) {
        while (rows.next()) {
          String qualified = qualify(rows.getString("nspname"), rows.getString("relname"));
          nativeColumns
              .computeIfAbsent(qualified, ignored -> new ArrayList<>())
              .add(
                  new SchemaInventory.Column(
                      rows.getString("attname"),
                      rows.getString("native_type"),
                      rows.getBoolean("nullable"),
                      rows.getString("default_value"),
                      rows.getString("comment"),
                      identityGeneration(rows.getString("attidentity"))));
          String generated = rows.getString("attgenerated");
          if (generated != null && !generated.isBlank())
            generatedColumns
                .computeIfAbsent(qualified, ignored -> new TreeSet<>())
                .add(rows.getString("attname"));
        }
      }
    } catch (SQLException error) {
      gaps.add("PostgreSQL column catalog reconciliation unavailable: " + error.getSQLState());
    }
    List<SchemaInventory.Table> reconciledTables = new ArrayList<>();
    for (SchemaInventory.Table table : inventory.tables()) {
      String qualified = qualify(table.schema(), table.name());
      List<SchemaInventory.Column> columns = nativeColumns.getOrDefault(qualified, table.columns());
      List<String> observedColumnNames =
          table.columns().stream().map(SchemaInventory.Column::name).toList();
      List<String> nativeColumnNames = columns.stream().map(SchemaInventory.Column::name).toList();
      if (!observedColumnNames.equals(nativeColumnNames)) {
        gaps.add("PostgreSQL ordered columns disagree with the selected source for " + qualified);
      }
      Map<String, SchemaInventory.Column> observedColumns = new TreeMap<>();
      table.columns().forEach(column -> observedColumns.put(column.name(), column));
      Set<String> mismatchedDefaults = new TreeSet<>();
      for (SchemaInventory.Column column : columns) {
        SchemaInventory.Column selectedColumn = observedColumns.get(column.name());
        if (selectedColumn != null
            && !sameDefault(selectedColumn.defaultValue(), column.defaultValue())) {
          mismatchedDefaults.add(column.name());
        }
      }
      addDefaultWarnings(objects, qualified, columns, mismatchedDefaults);
      if (!generatedColumns.getOrDefault(qualified, Set.of()).isEmpty()) {
        addObject(
            objects,
            "generatedColumns",
            Map.of("table", qualified, "columns", List.copyOf(generatedColumns.get(qualified))));
      }
      reconciledTables.add(
          new SchemaInventory.Table(
              table.schema(),
              table.name(),
              nativeTables.getOrDefault(qualified, table.comment()),
              columns,
              table.keys()));
    }
    Map<String, List<SchemaInventory.Key>> nativeKeys = new TreeMap<>();
    String keySql =
        "select n.nspname,c.relname,con.conname,con.contype,array(select a.attname from"
            + " unnest(con.conkey) with ordinality x(attnum,ord) join pg_attribute a on"
            + " a.attrelid=c.oid and a.attnum=x.attnum order by x.ord) as key_columns,rn.nspname as"
            + " ref_schema,rc.relname as ref_table,array(select a.attname from unnest(con.confkey)"
            + " with ordinality x(attnum,ord) join pg_attribute a on a.attrelid=rc.oid and"
            + " a.attnum=x.attnum order by x.ord) as"
            + " ref_columns,con.confupdtype,con.confdeltype,pg_get_constraintdef(con.oid,true) as"
            + " definition from pg_constraint con join pg_class c on c.oid=con.conrelid join"
            + " pg_namespace n on n.oid=c.relnamespace left join pg_class rc on"
            + " rc.oid=con.confrelid left join pg_namespace rn on rn.oid=rc.relnamespace where"
            + " n.nspname = any (?) order by n.nspname,c.relname,con.conname";
    try (var statement = connection.prepareStatement(keySql)) {
      statement.setArray(1, connection.createArrayOf("text", inventory.namespaces().toArray()));
      try (ResultSet rows = statement.executeQuery()) {
        while (rows.next()) {
          String table = qualify(rows.getString("nspname"), rows.getString("relname"));
          String type = rows.getString("contype");
          List<String> columns = sqlArray(rows.getArray("key_columns"));
          List<String> referencedColumns = sqlArray(rows.getArray("ref_columns"));
          String referencedTable =
              rows.getString("ref_table") == null
                  ? null
                  : qualify(rows.getString("ref_schema"), rows.getString("ref_table"));
          if ("p".equals(type) || "u".equals(type) || "f".equals(type)) {
            String keyKind =
                switch (type) {
                  case "p" -> "PRIMARY_KEY";
                  case "u" -> "UNIQUE";
                  default -> "FOREIGN_KEY";
                };
            nativeKeys
                .computeIfAbsent(table, ignored -> new ArrayList<>())
                .add(
                    new SchemaInventory.Key(
                        rows.getString("conname"),
                        keyKind,
                        columns,
                        referencedTable,
                        referencedColumns));
          }
          addFingerprintedObject(
              objects,
              gaps,
              "constraints",
              Map.of(
                  "table",
                  table,
                  "name",
                  rows.getString("conname"),
                  "kind",
                  type,
                  "fingerprint",
                  fingerprint(rows.getString("definition")),
                  "updateAction",
                  rows.getString("confupdtype"),
                  "deleteAction",
                  rows.getString("confdeltype")));
        }
      }
    } catch (SQLException error) {
      gaps.add("PostgreSQL constraint catalog reconciliation unavailable: " + error.getSQLState());
    }
    for (int index = 0; index < reconciledTables.size(); index++) {
      SchemaInventory.Table table = reconciledTables.get(index);
      List<SchemaInventory.Key> keys =
          nativeKeys.getOrDefault(qualify(table.schema(), table.name()), table.keys());
      List<String> nativeKeySignatures =
          keys.stream().map(SchemaCapture::keySignature).sorted().toList();
      List<String> selectedKeys =
          table.keys().stream().map(SchemaCapture::keySignature).sorted().toList();
      if (compareSelectedKeys && !selectedKeys.equals(nativeKeySignatures)) {
        gaps.add(
            "PostgreSQL named keys or ordered mappings disagree with the selected source for "
                + qualify(table.schema(), table.name()));
      }
      reconciledTables.set(
          index,
          new SchemaInventory.Table(
              table.schema(), table.name(), table.comment(), table.columns(), keys));
    }
    String sql =
        "select n.nspname, c.relname, c.relkind from pg_class c "
            + "join pg_namespace n on n.oid=c.relnamespace where n.nspname = any (?) "
            + "and c.relkind in ('v','m','S','i','I','f','p') order by n.nspname,c.relname";
    try (var statement = connection.prepareStatement(sql)) {
      statement.setArray(1, connection.createArrayOf("text", inventory.namespaces().toArray()));
      try (ResultSet rows = statement.executeQuery()) {
        while (rows.next()) {
          String kind =
              switch (rows.getString("relkind")) {
                case "v" -> "views";
                case "m" -> "materializedViews";
                case "S" -> "sequences";
                case "i", "I" -> "indexes";
                case "f" -> "foreignTables";
                default -> "partitionedTables";
              };
          addObject(
              objects,
              kind,
              Map.of("schema", rows.getString("nspname"), "name", rows.getString("relname")));
        }
      }
    } catch (SQLException error) {
      gaps.add("PostgreSQL relation catalog reconciliation unavailable: " + error.getSQLState());
    }
    try (var statement =
        connection.prepareStatement(
            "select n.nspname,p.proname,p.prokind from pg_proc p join pg_namespace n on"
                + " n.oid=p.pronamespace where n.nspname = any (?) order by n.nspname,p.proname")) {
      statement.setArray(1, connection.createArrayOf("text", inventory.namespaces().toArray()));
      try (ResultSet rows = statement.executeQuery()) {
        while (rows.next())
          addObject(
              objects,
              "routines",
              Map.of(
                  "schema",
                  rows.getString(1),
                  "name",
                  rows.getString(2),
                  "kind",
                  rows.getString(3)));
      }
    } catch (SQLException error) {
      gaps.add("PostgreSQL routine catalog reconciliation unavailable: " + error.getSQLState());
    }
    try (var statement =
        connection.prepareStatement(
            "select n.nspname,t.typname,t.typtype from pg_type t "
                + "join pg_namespace n on n.oid=t.typnamespace where n.nspname = any (?) "
                + "and t.typtype in ('e','d','r','c') and (t.typtype <> 'c' or t.typrelid = 0) "
                + "order by n.nspname,t.typname")) {
      statement.setArray(1, connection.createArrayOf("text", inventory.namespaces().toArray()));
      try (ResultSet rows = statement.executeQuery()) {
        while (rows.next())
          addObject(
              objects,
              "customTypes",
              Map.of(
                  "schema",
                  rows.getString(1),
                  "name",
                  rows.getString(2),
                  "kind",
                  rows.getString(3)));
      }
    } catch (SQLException error) {
      gaps.add("PostgreSQL custom type catalog reconciliation unavailable: " + error.getSQLState());
    }
    try (var statement =
        connection.prepareStatement(
            "select n.nspname,c.relname,p.polname from pg_policy p "
                + "join pg_class c on c.oid=p.polrelid join pg_namespace n on n.oid=c.relnamespace "
                + "where n.nspname = any (?) order by n.nspname,c.relname,p.polname")) {
      statement.setArray(1, connection.createArrayOf("text", inventory.namespaces().toArray()));
      try (ResultSet rows = statement.executeQuery()) {
        while (rows.next())
          addObject(
              objects,
              "rowSecurityPolicies",
              Map.of(
                  "schema",
                  rows.getString(1),
                  "table",
                  rows.getString(2),
                  "name",
                  rows.getString(3)));
      }
    } catch (SQLException error) {
      gaps.add("PostgreSQL row security policy reconciliation unavailable: " + error.getSQLState());
    }
    try (var statement =
        connection.prepareStatement(
            "select n.nspname,c.relname,r.rulename from pg_rewrite r join pg_class c on"
                + " c.oid=r.ev_class join pg_namespace n on n.oid=c.relnamespace where n.nspname ="
                + " any (?) and r.rulename <> '_RETURN' order by n.nspname,c.relname,r.rulename")) {
      statement.setArray(1, connection.createArrayOf("text", inventory.namespaces().toArray()));
      try (ResultSet rows = statement.executeQuery()) {
        while (rows.next())
          addObject(
              objects,
              "rewriteRules",
              Map.of(
                  "schema",
                  rows.getString(1),
                  "table",
                  rows.getString(2),
                  "name",
                  rows.getString(3)));
      }
    } catch (SQLException error) {
      gaps.add("PostgreSQL rewrite rule reconciliation unavailable: " + error.getSQLState());
    }
    try (var statement =
        connection.prepareStatement(
            "select n.nspname,e.extname,e.extversion from pg_extension e join pg_namespace n on"
                + " n.oid=e.extnamespace where n.nspname = any (?) order by n.nspname,e.extname")) {
      statement.setArray(1, connection.createArrayOf("text", inventory.namespaces().toArray()));
      try (ResultSet rows = statement.executeQuery()) {
        while (rows.next())
          addObject(
              objects,
              "extensions",
              Map.of(
                  "schema",
                  rows.getString(1),
                  "name",
                  rows.getString(2),
                  "version",
                  rows.getString(3)));
      }
    } catch (SQLException error) {
      gaps.add("PostgreSQL extension reconciliation unavailable: " + error.getSQLState());
    }
    try (var statement =
        connection.prepareStatement(
            "select n.nspname,has_schema_privilege(current_user,n.oid,'USAGE') as usable "
                + "from pg_namespace n where n.nspname = any (?) order by n.nspname")) {
      statement.setArray(1, connection.createArrayOf("text", inventory.namespaces().toArray()));
      try (ResultSet rows = statement.executeQuery()) {
        while (rows.next()) {
          String namespace = rows.getString("nspname");
          boolean usable = rows.getBoolean("usable");
          addObject(objects, "namespacePermissions", Map.of("schema", namespace, "usage", usable));
          if (!usable) gaps.add("PostgreSQL namespace usage permission is missing: " + namespace);
        }
      }
    } catch (SQLException error) {
      gaps.add(
          "PostgreSQL namespace permission reconciliation unavailable: " + error.getSQLState());
    }
    try (var statement =
        connection.prepareStatement(
            "select pg_describe_object(d.classid,d.objid,d.objsubid) as"
                + " dependent,pg_describe_object(d.refclassid,d.refobjid,d.refobjsubid) as"
                + " referenced,d.deptype from pg_depend d where (d.classid = 'pg_class'::regclass"
                + " and d.objid in (select c.oid from pg_class c join pg_namespace n on"
                + " n.oid=c.relnamespace where n.nspname = any (?))) or (d.refclassid ="
                + " 'pg_class'::regclass and d.refobjid in (select c.oid from pg_class c join"
                + " pg_namespace n on n.oid=c.relnamespace where n.nspname = any (?))) order by"
                + " dependent,referenced,d.deptype")) {
      var selected = connection.createArrayOf("text", inventory.namespaces().toArray());
      statement.setArray(1, selected);
      statement.setArray(2, connection.createArrayOf("text", inventory.namespaces().toArray()));
      try (ResultSet rows = statement.executeQuery()) {
        while (rows.next())
          addObject(
              objects,
              "dependencies",
              Map.of(
                  "dependent",
                  rows.getString("dependent"),
                  "referenced",
                  rows.getString("referenced"),
                  "kind",
                  rows.getString("deptype")));
      }
    } catch (SQLException error) {
      gaps.add("PostgreSQL dependency reconciliation unavailable: " + error.getSQLState());
    }
    try (var statement =
        connection.prepareStatement(
            "select ni.nspname,ic.relname,c.relname as table_name,pg_get_indexdef(i.indexrelid) as"
                + " definition from pg_index i join pg_class c on c.oid=i.indrelid join pg_class ic"
                + " on ic.oid=i.indexrelid join pg_namespace ni on ni.oid=ic.relnamespace where"
                + " ni.nspname = any (?) order by ni.nspname,ic.relname")) {
      statement.setArray(1, connection.createArrayOf("text", inventory.namespaces().toArray()));
      try (ResultSet rows = statement.executeQuery()) {
        while (rows.next())
          addFingerprintedObject(
              objects,
              gaps,
              "nativeIndexes",
              Map.of(
                  "schema",
                  rows.getString(1),
                  "name",
                  rows.getString(2),
                  "table",
                  rows.getString(3),
                  "fingerprint",
                  fingerprint(rows.getString(4))));
      }
    } catch (SQLException error) {
      gaps.add("PostgreSQL index definition reconciliation unavailable: " + error.getSQLState());
    }
    try (var statement =
        connection.prepareStatement(
            "select n.nspname,c.relname,t.tgname,pg_get_triggerdef(t.oid,false) as"
                + " definition,t.tgenabled from pg_trigger t join pg_class c on c.oid=t.tgrelid"
                + " join pg_namespace n on n.oid=c.relnamespace where not t.tgisinternal and"
                + " n.nspname = any (?) order by n.nspname,c.relname,t.tgname")) {
      statement.setArray(1, connection.createArrayOf("text", inventory.namespaces().toArray()));
      try (ResultSet rows = statement.executeQuery()) {
        while (rows.next())
          addFingerprintedObject(
              objects,
              gaps,
              "triggers",
              Map.of(
                  "schema",
                  rows.getString(1),
                  "table",
                  rows.getString(2),
                  "name",
                  rows.getString(3),
                  "fingerprint",
                  fingerprint(rows.getString("definition")),
                  "enabled",
                  rows.getString("tgenabled")));
      }
    } catch (SQLException error) {
      gaps.add("PostgreSQL trigger catalog reconciliation unavailable: " + error.getSQLState());
    }
    readStructuredDefinitions(connection, inventory.namespaces(), objects, gaps);
    return new SchemaInventory(
        inventory.source(),
        inventory.namespaces(),
        reconciledTables,
        objects,
        gaps.stream().distinct().toList());
  }

  private static List<String> sqlArray(java.sql.Array array) throws SQLException {
    if (array == null) return List.of();
    Object value = array.getArray();
    if (!(value instanceof Object[] values)) return List.of();
    return java.util.Arrays.stream(values).map(String::valueOf).toList();
  }

  private static String identityGeneration(String identity) {
    return switch (identity == null ? "" : identity) {
      case "a" -> "GENERATED ALWAYS AS IDENTITY";
      case "d" -> "GENERATED BY DEFAULT AS IDENTITY";
      default -> "";
    };
  }

  private static boolean sameDefault(String selected, String nativeValue) {
    return normalizeDefault(selected).equals(normalizeDefault(nativeValue));
  }

  private static String normalizeDefault(String value) {
    if (value == null) return "";
    String normalized =
        value.toLowerCase(java.util.Locale.ROOT).replaceAll("\\s+", "").replaceAll(";+$", "");
    while (normalized.startsWith("(") && normalized.endsWith(")")) {
      int depth = 0;
      boolean wrapsWholeExpression = true;
      for (int index = 0; index < normalized.length(); index++) {
        char character = normalized.charAt(index);
        if (character == '(') depth++;
        else if (character == ')' && --depth == 0 && index < normalized.length() - 1) {
          wrapsWholeExpression = false;
          break;
        }
      }
      if (!wrapsWholeExpression || depth != 0) break;
      normalized = normalized.substring(1, normalized.length() - 1);
    }
    return normalized;
  }

  private static void addDefaultWarnings(
      Map<String, Object> objects,
      String table,
      List<SchemaInventory.Column> columns,
      Set<String> mismatchedDefaults) {
    List<String> warnings = new ArrayList<>();
    Object existing = objects.get("defaultWarnings");
    if (existing instanceof List<?> values)
      values.forEach(value -> warnings.add(String.valueOf(value)));
    columns.stream()
        .filter(column -> !blank(column.defaultValue()))
        .map(column ->
            table
                + "."
                + column.name()
                + (mismatchedDefaults.contains(column.name())
                    ? " has a normalized default that differs from the selected source; exact"
                          + " original SQL cannot be guaranteed"
                    : " has a PostgreSQL-normalized default; exact original SQL cannot be"
                          + " guaranteed"))
        .forEach(warnings::add);
    if (!warnings.isEmpty())
      objects.put("defaultWarnings", warnings.stream().distinct().sorted().toList());
  }

  private static String fingerprint(String definition) {
    if (definition == null) return "";
    try {
      byte[] digest =
          MessageDigest.getInstance("SHA-256").digest(definition.getBytes(StandardCharsets.UTF_8));
      return java.util.HexFormat.of().formatHex(digest);
    } catch (java.security.NoSuchAlgorithmException error) {
      throw new IllegalStateException("SHA-256 is unavailable", error);
    }
  }

  private static void readStructuredDefinitions(
      Connection connection,
      List<String> namespaces,
      Map<String, Object> objects,
      List<String> gaps) {
    readDefinitions(
        connection,
        namespaces,
        objects,
        gaps,
        "viewDefinitions",
        "select n.nspname,c.relname,c.relkind,pg_get_viewdef(c.oid,false) as definition "
            + "from pg_class c join pg_namespace n on n.oid=c.relnamespace "
            + "where n.nspname = any (?) and c.relkind in ('v','m') order by n.nspname,c.relname",
        rows ->
            Map.of(
                "schema",
                rows.getString(1),
                "name",
                rows.getString(2),
                "kind",
                rows.getString(3),
                "fingerprint",
                fingerprint(rows.getString("definition"))));
    readDefinitions(
        connection,
        namespaces,
        objects,
        gaps,
        "sequenceDefinitions",
        "select n.nspname,c.relname,s.seqtypid::regtype::text as"
            + " data_type,s.seqstart,s.seqincrement,s.seqmin,s.seqmax,s.seqcache,s.seqcycle from"
            + " pg_sequence s join pg_class c on c.oid=s.seqrelid join pg_namespace n on"
            + " n.oid=c.relnamespace where n.nspname = any (?) order by n.nspname,c.relname",
        rows ->
            Map.of(
                "schema",
                rows.getString(1),
                "name",
                rows.getString(2),
                "dataType",
                rows.getString("data_type"),
                "start",
                rows.getLong("seqstart"),
                "increment",
                rows.getLong("seqincrement"),
                "minimum",
                rows.getLong("seqmin"),
                "maximum",
                rows.getLong("seqmax"),
                "cache",
                rows.getLong("seqcache"),
                "cycle",
                rows.getBoolean("seqcycle")));
    readDefinitions(
        connection,
        namespaces,
        objects,
        gaps,
        "routineDefinitions",
        "select n.nspname,p.proname,p.prokind,pg_get_function_identity_arguments(p.oid) as"
            + " identity_arguments,pg_get_function_result(p.oid) as"
            + " result_type,l.lanname,pg_get_functiondef(p.oid) as definition from pg_proc p join"
            + " pg_namespace n on n.oid=p.pronamespace join pg_language l on l.oid=p.prolang where"
            + " n.nspname = any (?) and p.prokind in ('f','p') order by"
            + " n.nspname,p.proname,identity_arguments",
        rows ->
            Map.of(
                "schema",
                rows.getString(1),
                "name",
                rows.getString(2),
                "kind",
                rows.getString("prokind"),
                "arguments",
                rows.getString("identity_arguments"),
                "result",
                nil(rows.getString("result_type")),
                "language",
                rows.getString("lanname"),
                "fingerprint",
                fingerprint(rows.getString("definition"))));
    readDefinitions(
        connection,
        namespaces,
        objects,
        gaps,
        "customTypeDefinitions",
        "select n.nspname,t.typname,t.typtype,format_type(t.typbasetype,t.typtypmod) as"
            + " base_type,t.typnotnull,t.typdefault,format_type(r.rngsubtype,-1) as"
            + " range_subtype,coalesce((select"
            + " string_agg(format('%s:%s:%s',a.attnum,a.attname,format_type(a.atttypid,a.atttypmod)),"
            + " E'\\n' order by a.attnum) from pg_attribute a where a.attrelid=t.typrelid and"
            + " a.attnum > 0 and not a.attisdropped), '') as composite_attributes,coalesce((select"
            + " string_agg(e.enumlabel, E'\\n' order by e.enumsortorder) from pg_enum e where"
            + " e.enumtypid=t.oid), '') as enum_labels,coalesce((select"
            + " string_agg(pg_get_constraintdef(c.oid,false), E'\\n' order by c.conname) from"
            + " pg_constraint c where c.contypid=t.oid), '') as domain_constraints from pg_type t"
            + " join pg_namespace n on n.oid=t.typnamespace left join pg_range r on"
            + " r.rngtypid=t.oid where n.nspname = any (?) and (t.typtype in ('e','d','r') or"
            + " (t.typtype='c' and exists (select 1 from pg_class cc where cc.oid=t.typrelid and"
            + " cc.relkind='c'))) order by n.nspname,t.typname",
        rows ->
            Map.of(
                "schema",
                rows.getString(1),
                "name",
                rows.getString(2),
                "kind",
                rows.getString("typtype"),
                "baseType",
                nil(rows.getString("base_type")),
                "notNull",
                rows.getBoolean("typnotnull"),
                "fingerprint",
                fingerprint(
                    String.join(
                        "\n",
                        nil(rows.getString("typdefault")),
                        nil(rows.getString("enum_labels")),
                        nil(rows.getString("domain_constraints")),
                        nil(rows.getString("range_subtype")),
                        nil(rows.getString("composite_attributes"))))));
  }

  private static void readDefinitions(
      Connection connection,
      List<String> namespaces,
      Map<String, Object> objects,
      List<String> gaps,
      String kind,
      String sql,
      DefinitionMapper mapper) {
    try (var statement = connection.prepareStatement(sql)) {
      statement.setArray(1, connection.createArrayOf("text", namespaces.toArray()));
      try (ResultSet rows = statement.executeQuery()) {
        while (rows.next()) {
          Map<String, Object> value = mapper.map(rows);
          if (value.containsKey("fingerprint")) addFingerprintedObject(objects, gaps, kind, value);
          else addObject(objects, kind, value);
        }
      }
    } catch (SQLException error) {
      gaps.add("PostgreSQL " + kind + " unavailable or incomplete: " + error.getSQLState());
    }
  }

  @FunctionalInterface
  private interface DefinitionMapper {
    Map<String, Object> map(ResultSet rows) throws SQLException;
  }

  private static String keySignature(SchemaInventory.Key key) {
    return key.name()
        + "|"
        + key.kind()
        + "|"
        + key.columns()
        + "|"
        + key.referencedTable()
        + "|"
        + key.referencedColumns();
  }

  private static List<String> resolveNamespaces(Connection connection, List<String> requested)
      throws SQLException {
    DatabaseMetaData metadata = connection.getMetaData();
    Set<String> available = new TreeSet<>();
    try (ResultSet schemas = metadata.getSchemas()) {
      while (schemas.next()) {
        String name = schemas.getString("TABLE_SCHEM");
        if (name != null && !SYSTEM_SCHEMAS.contains(name)) available.add(name);
      }
    }
    if (requested.isEmpty()) {
      String current = connection.getSchema();
      if (current != null && available.contains(current)) return List.of(current);
      return available.stream().toList();
    }
    return requested.stream().distinct().sorted().toList();
  }

  private static List<String> missingNamespaces(Connection connection, List<String> requested) {
    if (requested.isEmpty()) return List.of();
    try {
      Set<String> available = new TreeSet<>();
      try (ResultSet schemas = connection.getMetaData().getSchemas()) {
        while (schemas.next()) available.add(schemas.getString("TABLE_SCHEM"));
      }
      return requested.stream()
          .filter(namespace -> !available.contains(namespace))
          .map(namespace -> "Requested namespace is not visible or does not exist: " + namespace)
          .toList();
    } catch (SQLException error) {
      return List.of("Cannot confirm visibility of requested namespaces: " + error.getSQLState());
    }
  }

  private static SchemaInventory addGaps(SchemaInventory inventory, List<String> additional) {
    if (additional.isEmpty()) return inventory;
    List<String> gaps = new ArrayList<>(inventory.gaps());
    gaps.addAll(additional);
    return new SchemaInventory(
        inventory.source(),
        inventory.namespaces(),
        inventory.tables(),
        inventory.objects(),
        gaps.stream().distinct().toList());
  }

  private static boolean liquibaseAvailable() {
    try {
      Class.forName(
          "liquibase.snapshot.SnapshotGeneratorFactory",
          false,
          Thread.currentThread().getContextClassLoader());
      return true;
    } catch (ClassNotFoundException error) {
      return false;
    }
  }

  private static List<SchemaInventory.Key> snapshotKeys(
      JsonNode objects,
      String tableId,
      Map<String, JsonNode> tables,
      Map<String, JsonNode> schemas,
      Map<String, String> columnNames,
      List<Map<String, Object>> constraintSummaries,
      List<String> gaps) {
    List<SchemaInventory.Key> keys = new ArrayList<>();
    for (String className : List.of("PrimaryKey", "UniqueConstraint", "ForeignKey")) {
      JsonNode list = objects.path("liquibase.structure.core." + className);
      if (!list.isArray()) continue;
      String property = className.substring(0, 1).toLowerCase() + className.substring(1);
      for (JsonNode wrapped : list) {
        JsonNode key = wrapped.path(property);
        if (!key.isObject()) {
          gaps.add("Snapshot contains a malformed " + className + " observation");
          continue;
        }
        String ownerReference =
            text(key, className.equals("ForeignKey") ? "foreignKeyTable" : "table");
        if (blank(ownerReference)) {
          gaps.add("Snapshot contains a " + className + " without an owning table reference");
          continue;
        }
        String relation = relationId(ownerReference);
        if (!tableId.equals(relation)) continue;
        List<String> columns =
            referencesToNames(
                key.path(className.equals("ForeignKey") ? "foreignKeyColumns" : "columns"),
                columnNames);
        JsonNode rawColumns =
            key.path(className.equals("ForeignKey") ? "foreignKeyColumns" : "columns");
        if (blank(text(key, "name"))
            || !rawColumns.isArray()
            || columns.isEmpty()
            || columns.size() != rawColumns.size()) {
          gaps.add("Snapshot contains an incomplete " + className + " definition");
        }
        String kind =
            switch (className) {
              case "PrimaryKey" -> "PRIMARY_KEY";
              case "UniqueConstraint" -> "UNIQUE";
              default -> "FOREIGN_KEY";
            };
        String refTable = null;
        List<String> refColumns = List.of();
        if (className.equals("ForeignKey")) {
          String targetId = relationId(text(key, "primaryKeyTable"));
          JsonNode target = tables.get(targetId);
          if (target != null) {
            refTable =
                qualify(referenceName(text(target, "schema"), schemas), text(target, "name"));
            JsonNode rawRefColumns = key.path("primaryKeyColumns");
            refColumns = referencesToNames(rawRefColumns, columnNames);
            if (!rawRefColumns.isArray()
                || refColumns.isEmpty()
                || refColumns.size() != rawRefColumns.size()) {
              gaps.add("Snapshot contains an incomplete foreign key target mapping");
            }
          } else {
            gaps.add(
                "Snapshot foreign key target is outside the selected namespace scope; target"
                    + " details were omitted");
          }
        }
        String name = text(key, "name");
        keys.add(new SchemaInventory.Key(name, kind, columns, refTable, refColumns));
        Map<String, Object> summary = new TreeMap<>();
        JsonNode owner = tables.get(tableId);
        summary.put(
            "table", qualify(referenceName(text(owner, "schema"), schemas), text(owner, "name")));
        summary.put("name", name);
        summary.put("kind", kind);
        summary.put("columns", columns);
        if (className.equals("ForeignKey")) {
          summary.put("referencedTable", refTable == null ? "" : refTable);
          summary.put("referencedColumns", refColumns);
          for (String summaryProperty :
              List.of("deleteRule", "updateRule", "deferrable", "initiallyDeferred")) {
            String value = text(key, summaryProperty);
            if (value != null) summary.put(summaryProperty, value);
          }
        }
        constraintSummaries.add(Map.copyOf(summary));
      }
    }
    return keys;
  }

  private static SnapshotInclusion snapshotIncludes(JsonNode snapshot, String type) {
    JsonNode includedTypes =
        snapshot.path("snapshotControl").path("snapshotControl").path("includedType");
    if (!includedTypes.isArray()) return SnapshotInclusion.UNKNOWN;
    String expected = "liquibase.structure.core." + type;
    for (JsonNode includedType : includedTypes) {
      if (expected.equals(includedType.asText())) return SnapshotInclusion.INCLUDED;
    }
    return SnapshotInclusion.EXCLUDED;
  }

  private static ColumnNullability snapshotNullability(JsonNode value) {
    if (value.isBoolean()) {
      return value.booleanValue() ? ColumnNullability.NULLABLE : ColumnNullability.NOT_NULLABLE;
    }
    if (value.isTextual()) {
      if ("true".equalsIgnoreCase(value.textValue())) return ColumnNullability.NULLABLE;
      if ("false".equalsIgnoreCase(value.textValue())) return ColumnNullability.NOT_NULLABLE;
    }
    return ColumnNullability.UNKNOWN;
  }

  private static Map<String, Object> snapshotObjectSummaries(
      JsonNode objects, List<String> namespaces, Map<String, JsonNode> schemas) {
    Map<String, Object> summaries = new TreeMap<>();
    var names = objects.properties();
    for (var typeEntry : names) {
      String type = typeEntry.getKey();
      if (type.endsWith(".Table")
          || type.endsWith(".Column")
          || type.endsWith(".Schema")
          || type.endsWith(".Catalog")
          || type.endsWith(".PrimaryKey")
          || type.endsWith(".UniqueConstraint")
          || type.endsWith(".ForeignKey")) continue;
      JsonNode list = typeEntry.getValue();
      if (!list.isArray() || list.isEmpty()) continue;
      List<Map<String, Object>> values = new ArrayList<>();
      for (JsonNode wrapped : list) {
        JsonNode object =
            wrapped.isObject() && wrapped.size() == 1
                ? wrapped.properties().iterator().next().getValue()
                : wrapped;
        String schema = referenceName(text(object, "schema"), schemas);
        if (schema != null && !namespaces.contains(schema)) continue;
        Map<String, Object> value = new TreeMap<>();
        object
            .properties()
            .forEach(property -> {
              if (!Set.of("snapshotId", "id", "relation", "schema", "catalog")
                      .contains(property.getKey())
                  && property.getValue().isValueNode())
                value.put(property.getKey(), property.getValue().asText());
            });
        if (!value.isEmpty()) values.add(Map.copyOf(value));
      }
      if (!values.isEmpty())
        summaries.put(type.substring(type.lastIndexOf('.') + 1), List.copyOf(values));
    }
    return summaries;
  }

  private static void readIndexes(
      DatabaseMetaData metadata,
      Connection connection,
      String schema,
      Map<String, Object> objects,
      List<String> gaps) {
    try (ResultSet tables =
        metadata.getTables(connection.getCatalog(), schema, "%", new String[] {"TABLE"})) {
      while (tables.next()) {
        String table = tables.getString("TABLE_NAME");
        try (ResultSet indexes =
            metadata.getIndexInfo(connection.getCatalog(), schema, table, false, false)) {
          while (indexes.next()) {
            String name = indexes.getString("INDEX_NAME");
            if (name != null)
              addObject(
                  objects,
                  "indexes",
                  Map.of(
                      "schema",
                      schema,
                      "table",
                      table,
                      "name",
                      name,
                      "column",
                      nil(indexes.getString("COLUMN_NAME")),
                      "unique",
                      !indexes.getBoolean("NON_UNIQUE")));
            if (name != null
                && indexes.getBoolean("NON_UNIQUE") == false
                && !metadata
                    .getDatabaseProductName()
                    .toLowerCase(java.util.Locale.ROOT)
                    .contains("postgres")) {
              gaps.add(
                  "JDBC metadata cannot distinguish a unique index from a unique constraint: "
                      + schema
                      + "."
                      + name);
            }
          }
        }
      }
    } catch (SQLException error) {
      gaps.add("Cannot enumerate indexes in namespace " + schema + ": " + error.getSQLState());
    }
  }

  private static int columnPosition(
      DatabaseMetaData metadata, Connection connection, String schema, String table, String name) {
    try (ResultSet columns = metadata.getColumns(connection.getCatalog(), schema, table, name)) {
      return columns.next() ? columns.getInt("ORDINAL_POSITION") : Integer.MAX_VALUE;
    } catch (SQLException error) {
      return Integer.MAX_VALUE;
    }
  }

  private static int snapshotOrder(JsonNode objects, String tableId, String name) {
    JsonNode columns = objects.path("liquibase.structure.core.Column");
    if (columns.isArray())
      for (JsonNode entry : columns) {
        JsonNode column = entry.path("column");
        if (tableId.equals(relationId(text(column, "relation")))
            && name.equals(text(column, "name"))) {
          return Integer.parseInt(
              unwrapNumber(text(column, "order")) == null
                  ? "0"
                  : unwrapNumber(text(column, "order")));
        }
      }
    return Integer.MAX_VALUE;
  }

  private static int sourceColumnOrder(Object table, String name) {
    try {
      for (Object column : (List<?>) invoke(table, "getColumns")) {
        if (name.equals(string(invoke(column, "getName"))))
          return ((Number) invoke(column, "getOrder")).intValue();
      }
    } catch (Exception ignored) {
    }
    return Integer.MAX_VALUE;
  }

  private static void addObject(Map<String, Object> objects, String kind, Map<String, ?> value) {
    @SuppressWarnings("unchecked")
    List<Map<String, ?>> values =
        (List<Map<String, ?>>)
            objects.computeIfAbsent(kind, ignored -> new ArrayList<Map<String, ?>>());
    values.add(Map.copyOf(value));
  }

  private static void addFingerprintedObject(
      Map<String, Object> objects, List<String> gaps, String kind, Map<String, ?> value) {
    Object fingerprint = value.get("fingerprint");
    if (fingerprint == null || fingerprint.toString().isBlank()) {
      String schema = nil((String) value.get("schema"));
      String name = nil((String) value.get("name"));
      String qualified =
          schema.isBlank() && name.isBlank()
              ? nil((String) value.get("table"))
              : qualify(schema, name);
      gaps.add("PostgreSQL " + kind + " definition unavailable for " + qualified);
      return;
    }
    addObject(objects, kind, value);
  }

  private static Map<String, Object> mutableObjects(Map<String, Object> objects) {
    Map<String, Object> copy = new TreeMap<>();
    objects.forEach((key, value) ->
        copy.put(key, value instanceof List<?> list ? new ArrayList<>(list) : value));
    return copy;
  }

  private static SchemaInventory.Key key(
      String name,
      String kind,
      List<OrderedName> columns,
      String referencedTable,
      List<String> referencedColumns) {
    columns.sort(Comparator.comparingInt(OrderedName::sequence));
    return new SchemaInventory.Key(
        name,
        kind,
        columns.stream().map(OrderedName::name).toList(),
        referencedTable,
        referencedColumns);
  }

  private static List<String> names(Object columns) {
    if (!(columns instanceof Iterable<?> values)) return List.of();
    List<String> names = new ArrayList<>();
    for (Object value : values) names.add(string(invoke(value, "getName")));
    return List.copyOf(names);
  }

  private static Object invoke(Object target, String method) {
    if (target == null) return null;
    try {
      return target.getClass().getMethod(method).invoke(target);
    } catch (ReflectiveOperationException error) {
      return null;
    }
  }

  private static String string(Object value) {
    return value == null ? null : value.toString();
  }

  private static boolean blank(String value) {
    return value == null || value.isBlank();
  }

  private static String nil(String value) {
    return value == null ? "" : value;
  }

  private static String safeSource(String source) {
    if (source == null || source.isBlank()) return "DataSource";
    String value = source.trim();
    String lower = value.toLowerCase(java.util.Locale.ROOT);
    return lower.startsWith("jdbc:") || lower.contains("password=") || lower.contains("://")
        ? "DataSource"
        : value;
  }

  private static String qualify(String schema, String table) {
    return schema == null || schema.isBlank() ? table : schema + "." + table;
  }

  private static String text(JsonNode node, String name) {
    JsonNode value = node.path(name);
    if (value.isMissingNode() || value.isNull()) return null;
    String text = value.asText();
    return text.isBlank() ? null : text;
  }

  private static String relationId(String ref) {
    return ref == null ? null : ref.substring(ref.lastIndexOf('#') + 1);
  }

  private static String referenceName(String ref, Map<String, JsonNode> schemas) {
    if (ref == null) return null;
    JsonNode schema = schemas.get(relationId(ref));
    return schema == null ? ref : text(schema, "name");
  }

  private static String unwrapNumber(String number) {
    return number == null ? null : number.split("!", 2)[0];
  }

  private static List<String> referencesToNames(
      JsonNode references, Map<String, String> columnNames) {
    if (references == null || references.isMissingNode() || references.isNull()) return List.of();
    List<String> names = new ArrayList<>();
    if (references.isArray()) {
      for (JsonNode reference : references)
        addReferenceName(names, reference.asText(), columnNames);
    } else {
      for (String reference : references.asText().split(","))
        addReferenceName(names, reference.trim(), columnNames);
    }
    return List.copyOf(names);
  }

  private static void addReferenceName(
      List<String> names, String reference, Map<String, String> columnNames) {
    String id = relationId(reference);
    String name = columnNames.get(id);
    if (name == null)
      throw new IllegalArgumentException(
          "Liquibase snapshot key references a column outside its selected scope");
    names.add(name);
  }

  private record OrderedName(int sequence, String name) {}

  private record ForeignKeyRow(
      int sequence, String column, String schema, String table, String referencedColumn) {}

  private enum SnapshotInclusion {
    INCLUDED,
    EXCLUDED,
    UNKNOWN
  }

  private enum ColumnNullability {
    NULLABLE,
    NOT_NULLABLE,
    UNKNOWN
  }

  private static final class MutableTable {
    private final String schema;
    private final String name;
    private final String comment;
    private final List<SchemaInventory.Column> columns = new ArrayList<>();
    private final List<SchemaInventory.Key> keys = new ArrayList<>();

    private MutableTable(String schema, String name, String comment) {
      this.schema = schema;
      this.name = name;
      this.comment = comment;
    }

    private SchemaInventory.Table freeze() {
      keys.sort(Comparator.comparing(SchemaInventory.Key::kind).thenComparing(k -> nil(k.name())));
      return new SchemaInventory.Table(schema, name, comment, columns, keys);
    }
  }
}
