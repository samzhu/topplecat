package io.github.samzhu.topplecat.gradle.schema;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.util.List;
import java.util.Map;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SchemaCaptureTest {
  @TempDir Path temporaryDirectory;

  @Test
  void copiesCollectionsAtThePublicModelBoundary() {
    var sourceColumns = new java.util.ArrayList<SchemaInventory.Column>();
    sourceColumns.add(new SchemaInventory.Column("email", "varchar(254)", false, null, "Address"));
    var table = new SchemaInventory.Table("public", "user_account", null, sourceColumns, null);
    var objectValues = new java.util.ArrayList<String>();
    objectValues.add("index-a");
    var sourceObjects = new java.util.HashMap<String, Object>();
    sourceObjects.put("indexes", objectValues);
    var inventory =
        new SchemaInventory("synthetic", List.of("public"), List.of(table), sourceObjects, null);
    sourceColumns.clear();
    objectValues.clear();

    assertEquals(1, inventory.tables().getFirst().columns().size());
    assertThrows(
        UnsupportedOperationException.class,
        () ->
            inventory
                .tables()
                .getFirst()
                .columns()
                .add(new SchemaInventory.Column("x", "int", true, null, null)));
    assertEquals(List.of("index-a"), inventory.objects().get("indexes"));
    assertThrows(
        UnsupportedOperationException.class,
        () -> ((List<?>) inventory.objects().get("indexes")).clear());
    assertEquals(List.of(), inventory.gaps());
  }

  @Test
  void columnKeepsTheFiveArgumentConstructorAndDefaultsGenerationToEmpty() {
    var column = new SchemaInventory.Column("id", "BIGINT", false, null, null);

    assertEquals("", column.generation());
    assertEquals(
        "GENERATED ALWAYS AS IDENTITY",
        new SchemaInventory.Column(
                "id", "BIGINT", false, null, null, "GENERATED ALWAYS AS IDENTITY")
            .generation());
    assertEquals(
        "", new SchemaInventory.Column("id", "BIGINT", false, null, null, null).generation());
  }

  @Test
  void importsLiquibaseJsonWithoutExportingConnectionDetailsOrSnapshotIds() throws Exception {
    Path file = temporaryDirectory.resolve("snapshot.json");
    Files.writeString(
        file,
        """
        {"snapshot":{"database":{"url":"jdbc:postgresql://private/db","user":"secret"},
        "snapshotControl":{"snapshotControl":{"includedType":["liquibase.structure.core.PrimaryKey","liquibase.structure.core.UniqueConstraint","liquibase.structure.core.ForeignKey"]}},"objects":{
          "liquibase.structure.core.Schema":[{"schema":{"name":"public","snapshotId":"s1"}}],
          "liquibase.structure.core.Table":[{"table":{"name":"user_account","schema":"liquibase.structure.core.Schema#s1","snapshotId":"t1"}}],
          "liquibase.structure.core.Column":[
            {"column":{"name":"email","order":"2!{java.lang.Integer}","nullable":false,"relation":"liquibase.structure.core.Table#t1","snapshotId":"c2","type":{"typeName":"VARCHAR","columnSize":"254!{java.lang.Integer}"}}},
            {"column":{"name":"id","order":"1!{java.lang.Integer}","nullable":false,"relation":"liquibase.structure.core.Table#t1","snapshotId":"c1","type":{"typeName":"INTEGER"}}}],
          "liquibase.structure.core.PrimaryKey":[{"primaryKey":{"name":"pk_user_account","table":"liquibase.structure.core.Table#t1","columns":["liquibase.structure.core.Column#c1"],"snapshotId":"pk1"}}],
          "liquibase.structure.core.Sequence":[{"sequence":{"name":"user_account_id_seq","schema":"liquibase.structure.core.Schema#s1","snapshotId":"seq1"}}]
        }}}\
        """);

    SchemaInventory inventory =
        SchemaCapture.snapshot(
            file, "jdbc:postgresql://private/db?password=secret", List.of("public"));

    assertEquals("DataSource", inventory.source());
    assertEquals(
        List.of("id", "email"),
        inventory.tables().getFirst().columns().stream()
            .map(SchemaInventory.Column::name)
            .toList());
    assertEquals("VARCHAR(254)", inventory.tables().getFirst().columns().get(1).type());
    assertEquals("PRIMARY_KEY", inventory.tables().getFirst().keys().getFirst().kind());
    assertEquals(List.of("id"), inventory.tables().getFirst().keys().getFirst().columns());
    assertTrue(inventory.objects().containsKey("Sequence"));
    assertTrue(inventory.gaps().isEmpty(), inventory.gaps().toString());
    assertTrue(!inventory.objects().toString().contains("private/db"));
    assertTrue(!inventory.objects().toString().contains("secret"));
    assertTrue(!inventory.objects().toString().contains("snapshotId"));
  }

  @Test
  void snapshotKeepsTheObservedDefaultExpressionWithoutClaimingOriginalSql() throws Exception {
    Path file = temporaryDirectory.resolve("default-expression.json");
    Files.writeString(
        file,
        """
        {"snapshot":{"objects":{
          "liquibase.structure.core.Schema":[{"schema":{"name":"public","snapshotId":"s"}}],
          "liquibase.structure.core.Table":[{"table":{"name":"account","schema":"liquibase.structure.core.Schema#s","snapshotId":"t"}}],
          "liquibase.structure.core.Column":[{"column":{"name":"created_at","order":1,"nullable":false,"defaultValue":"(now() + '1 day'::interval)","relation":"liquibase.structure.core.Table#t","snapshotId":"c","type":{"typeName":"TIMESTAMP WITH TIME ZONE"}}}],
          "liquibase.structure.core.PrimaryKey":[],
          "liquibase.structure.core.UniqueConstraint":[],
          "liquibase.structure.core.ForeignKey":[]
        }}}
        """);

    SchemaInventory inventory = SchemaCapture.snapshot(file, "fixture", List.of("public"));

    assertEquals(
        "(now() + '1 day'::interval)",
        inventory.tables().getFirst().columns().getFirst().defaultValue());
    assertEquals(
        List.of(
            "public.account.created_at has a normalized snapshot default; exact original SQL cannot"
                + " be guaranteed"),
        inventory.objects().get("defaultWarnings"));
  }

  @Test
  void completeSnapshotPreservesOrderedKeysAndTreatsNonrenderableObjectsAsInventory()
      throws Exception {
    Path file = temporaryDirectory.resolve("complete-snapshot.json");
    Files.writeString(
        file,
        """
        {"snapshot":{"objects":{
          "liquibase.structure.core.Schema":[{"schema":{"name":"public","snapshotId":"s"}}],
          "liquibase.structure.core.Table":[
            {"table":{"name":"parent","schema":"liquibase.structure.core.Schema#s","snapshotId":"p"}},
            {"table":{"name":"child","schema":"liquibase.structure.core.Schema#s","snapshotId":"c"}}],
          "liquibase.structure.core.Column":[
            {"column":{"name":"tenant_id","order":"1!{java.lang.Integer}","nullable":false,"relation":"liquibase.structure.core.Table#p","snapshotId":"p1","type":{"typeName":"INTEGER"}}},
            {"column":{"name":"id","order":"2!{java.lang.Integer}","nullable":false,"relation":"liquibase.structure.core.Table#p","snapshotId":"p2","type":{"typeName":"INTEGER"}}},
            {"column":{"name":"tenant_id","order":"1!{java.lang.Integer}","nullable":false,"relation":"liquibase.structure.core.Table#c","snapshotId":"c1","type":{"typeName":"INTEGER"}}},
            {"column":{"name":"parent_id","order":"2!{java.lang.Integer}","nullable":false,"relation":"liquibase.structure.core.Table#c","snapshotId":"c2","type":{"typeName":"INTEGER"}}}],
          "liquibase.structure.core.PrimaryKey":[
            {"primaryKey":{"name":"pk_parent","table":"liquibase.structure.core.Table#p","columns":["liquibase.structure.core.Column#p1","liquibase.structure.core.Column#p2"]}}],
          "liquibase.structure.core.UniqueConstraint":[],
          "liquibase.structure.core.ForeignKey":[
            {"foreignKey":{"name":"fk_child_parent","foreignKeyTable":"liquibase.structure.core.Table#c","foreignKeyColumns":["liquibase.structure.core.Column#c1","liquibase.structure.core.Column#c2"],"primaryKeyTable":"liquibase.structure.core.Table#p","primaryKeyColumns":["liquibase.structure.core.Column#p1","liquibase.structure.core.Column#p2"],"deleteRule":"CASCADE","updateRule":"RESTRICT"}}],
          "liquibase.structure.core.Index":[],
          "liquibase.structure.core.Sequence":[],
          "liquibase.structure.core.View":[]
        }}}\
        """);

    SchemaInventory inventory = SchemaCapture.snapshot(file, "fixture", List.of("public"));
    var parentKey =
        inventory.tables().stream()
            .filter(table -> table.name().equals("parent"))
            .findFirst()
            .orElseThrow()
            .keys()
            .getFirst();
    var foreignKey =
        inventory.tables().stream()
            .filter(table -> table.name().equals("child"))
            .findFirst()
            .orElseThrow()
            .keys()
            .getFirst();

    assertEquals(List.of("tenant_id", "id"), parentKey.columns());
    assertEquals(List.of("tenant_id", "parent_id"), foreignKey.columns());
    assertEquals(List.of("tenant_id", "id"), foreignKey.referencedColumns());
    assertEquals("public.parent", foreignKey.referencedTable());
    assertTrue(inventory.objects().get("constraints").toString().contains("CASCADE"));
    assertTrue(inventory.objects().get("constraints").toString().contains("RESTRICT"));
    assertTrue(inventory.gaps().isEmpty(), inventory.gaps().toString());
  }

  @Test
  void refusesSnapshotWithMissingTableColumnCoverage() throws Exception {
    Path file = temporaryDirectory.resolve("incomplete-snapshot.json");
    Files.writeString(
        file,
        """
        {"snapshot":{"objects":{
          "liquibase.structure.core.Schema":[{"schema":{"name":"public","snapshotId":"s"}}],
          "liquibase.structure.core.Table":[{"table":{"name":"empty_table","schema":"liquibase.structure.core.Schema#s","snapshotId":"t"}}],
          "liquibase.structure.core.Column":[],
          "liquibase.structure.core.PrimaryKey":[],
          "liquibase.structure.core.UniqueConstraint":[],
          "liquibase.structure.core.ForeignKey":[],
          "liquibase.structure.core.Index":[]
        }}}\
        """);

    SchemaInventory inventory = SchemaCapture.snapshot(file, "fixture", List.of("public"));

    assertTrue(
        inventory.gaps().stream().anyMatch(gap -> gap.contains("incomplete column definitions")),
        inventory.gaps().toString());
  }

  @Test
  void distinguishesConfirmedEmptyKeysFromFilteredKeysAndDoesNotDropTables() throws Exception {
    Path file = temporaryDirectory.resolve("key-coverage.json");
    String includedTypes =
        "\"liquibase.structure.core.PrimaryKey\","
            + "\"liquibase.structure.core.UniqueConstraint\",\"liquibase.structure.core.ForeignKey\"";
    String fixture =
        """
        {"snapshot":{"snapshotControl":{"snapshotControl":{"includedType":[%s]}},"objects":{
          "liquibase.structure.core.Schema":[{"schema":{"name":"public","snapshotId":"s"}}],
          "liquibase.structure.core.Table":[{"table":{"name":"keyless","schema":"liquibase.structure.core.Schema#s","snapshotId":"t"}}],
          "liquibase.structure.core.Column":[{"column":{"name":"id","order":1,"nullable":false,"relation":"liquibase.structure.core.Table#t","snapshotId":"c","type":{"typeName":"INTEGER"}}}]
        }}}
        """
            .formatted(includedTypes);
    Files.writeString(file, fixture);

    SchemaInventory complete = SchemaCapture.snapshot(file, "fixture", List.of("public"));

    assertEquals(1, complete.tables().size());
    assertTrue(complete.tables().getFirst().keys().isEmpty());
    assertTrue(complete.gaps().isEmpty(), complete.gaps().toString());

    Files.writeString(file, fixture.replace(includedTypes, ""));
    SchemaInventory filtered = SchemaCapture.snapshot(file, "fixture", List.of("public"));

    assertEquals(1, filtered.tables().size());
    assertTrue(filtered.tables().getFirst().keys().isEmpty());
    assertTrue(
        filtered.gaps().stream().anyMatch(gap -> gap.contains("PrimaryKey observations")),
        filtered.gaps().toString());

    String withoutInclusionMetadata =
        fixture.replace(
            "\"snapshotControl\":{\"snapshotControl\":{\"includedType\":[" + includedTypes + "]}},",
            "");
    Files.writeString(file, withoutInclusionMetadata);
    SchemaInventory undeclared = SchemaCapture.snapshot(file, "fixture", List.of("public"));

    assertEquals(1, undeclared.tables().size());
    assertTrue(
        undeclared.gaps().stream()
            .anyMatch(gap ->
                gap.contains("does not establish whether PrimaryKey observations are complete")),
        undeclared.gaps().toString());
  }

  @Test
  void missingOrInvalidSnapshotNullabilityIsNotReportedAsNullable() throws Exception {
    Path file = temporaryDirectory.resolve("nullability.json");
    Files.writeString(
        file,
        """
        {"snapshot":{"snapshotControl":{"snapshotControl":{"includedType":["liquibase.structure.core.PrimaryKey","liquibase.structure.core.UniqueConstraint","liquibase.structure.core.ForeignKey"]}},"objects":{
          "liquibase.structure.core.Schema":[{"schema":{"name":"public","snapshotId":"s"}}],
          "liquibase.structure.core.Table":[{"table":{"name":"account","schema":"liquibase.structure.core.Schema#s","snapshotId":"t"}}],
          "liquibase.structure.core.Column":[
            {"column":{"name":"missing","order":1,"relation":"liquibase.structure.core.Table#t","snapshotId":"c1","type":{"typeName":"INTEGER"}}},
            {"column":{"name":"invalid","order":2,"nullable":"maybe","relation":"liquibase.structure.core.Table#t","snapshotId":"c2","type":{"typeName":"INTEGER"}}}],
          "liquibase.structure.core.PrimaryKey":[],
          "liquibase.structure.core.UniqueConstraint":[],
          "liquibase.structure.core.ForeignKey":[]
        }}}
        """);

    SchemaInventory inventory = SchemaCapture.snapshot(file, "fixture", List.of("public"));

    assertEquals(
        List.of(false, false),
        inventory.tables().getFirst().columns().stream()
            .map(SchemaInventory.Column::nullable)
            .toList());
    assertEquals(
        2L, inventory.gaps().stream().filter(gap -> gap.contains("column nullability")).count());
  }

  @Test
  void jdbcUnknownNullabilityIsNotReportedAsNullable() throws Exception {
    DatabaseMetaData metadata =
        proxy(
            DatabaseMetaData.class,
            (method, arguments) ->
                switch (method) {
                  case "getDatabaseProductName" -> "SyntheticDB";
                  case "getSchemas" -> rows(List.of(Map.of("TABLE_SCHEM", "public")));
                  case "getTables" ->
                      rows(
                          List.of(
                              Map.of(
                                  "TABLE_NAME", "sample", "TABLE_TYPE", "TABLE", "REMARKS", "")));
                  case "getColumns" ->
                      rows(
                          List.of(
                              Map.of(
                                  "COLUMN_NAME",
                                  "value",
                                  "TYPE_NAME",
                                  "VARCHAR",
                                  "COLUMN_SIZE",
                                  32,
                                  "DECIMAL_DIGITS",
                                  0,
                                  "NULLABLE",
                                  DatabaseMetaData.columnNullableUnknown,
                                  "COLUMN_DEF",
                                  "",
                                  "REMARKS",
                                  "",
                                  "ORDINAL_POSITION",
                                  1)));
                  case "getPrimaryKeys", "getImportedKeys", "getIndexInfo" -> rows(List.of());
                  default -> null;
                });
    Connection connection =
        proxy(
            Connection.class,
            (method, arguments) ->
                switch (method) {
                  case "getMetaData" -> metadata;
                  case "getCatalog" -> "synthetic";
                  case "getSchema" -> "public";
                  default -> null;
                });
    DataSource dataSource =
        proxy(
            DataSource.class,
            (method, arguments) -> method.equals("getConnection") ? connection : null);

    SchemaInventory inventory = SchemaCapture.read(dataSource, "synthetic", List.of("public"));

    assertFalse(inventory.tables().getFirst().columns().getFirst().nullable());
    assertTrue(
        inventory.gaps().stream().anyMatch(gap -> gap.contains("nullability is unknown")),
        inventory.gaps().toString());
  }

  private static ResultSet rows(List<Map<String, Object>> values) {
    int[] index = {-1};
    Object[] lastValue = {null};
    return proxy(
        ResultSet.class,
        (method, arguments) ->
            switch (method) {
              case "next" -> ++index[0] < values.size();
              case "getString", "getInt" -> {
                Object value = values.get(index[0]).get(String.valueOf(arguments[0]));
                lastValue[0] = value;
                yield method.equals("getInt")
                    ? value == null ? 0 : ((Number) value).intValue()
                    : value == null ? null : value.toString();
              }
              case "wasNull" -> lastValue[0] == null;
              default -> null;
            });
  }

  private static <T> T proxy(Class<T> type, ProxyCall call) {
    return type.cast(
        Proxy.newProxyInstance(
            type.getClassLoader(),
            new Class<?>[] {type},
            (proxy, method, arguments) -> call.invoke(method.getName(), arguments)));
  }

  @FunctionalInterface
  private interface ProxyCall {
    Object invoke(String method, Object[] arguments) throws Throwable;
  }

  @Test
  void rejectsEmptyOrOutOfScopeSnapshotFiles() throws Exception {
    Path empty = temporaryDirectory.resolve("empty.json");
    Files.writeString(empty, "{\"snapshot\":{\"objects\":{}}}");
    assertThrows(
        IllegalArgumentException.class, () -> SchemaCapture.snapshot(empty, "fixture", List.of()));

    Path scoped = temporaryDirectory.resolve("scoped.json");
    Files.writeString(
        scoped,
        """
        {"snapshot":{"objects":{"liquibase.structure.core.Schema":[{"schema":{"name":"public","snapshotId":"s"}}],
        "liquibase.structure.core.Table":[{"table":{"name":"t","schema":"liquibase.structure.core.Schema#s","snapshotId":"t"}}]}}}
        """);
    assertThrows(
        IllegalArgumentException.class,
        () -> SchemaCapture.snapshot(scoped, "fixture", List.of("restricted")));
  }
}
