package io.github.samzhu.topplecat.gradle.schema;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/** Creates the complete, explicitly shareable Java table catalog for a module. */
public final class SchemaGenerator {
  private static final String GENERATED_MARKER = "ToppleCat";

  private SchemaGenerator() {}

  public static List<String> generate(
      Path moduleDir, String packageName, SchemaInventory inventory, List<String> shareableTables)
      throws Exception {
    return generateWithHook(moduleDir, packageName, inventory, shareableTables, false, () -> {});
  }

  public static List<String> generate(
      Path moduleDir,
      String packageName,
      SchemaInventory inventory,
      List<String> shareableTables,
      boolean fullInventoryRebuild)
      throws Exception {
    return generateWithHook(
        moduleDir, packageName, inventory, shareableTables, fullInventoryRebuild, () -> {});
  }

  private static List<String> generateWithHook(
      Path moduleDir,
      String packageName,
      SchemaInventory inventory,
      List<String> shareableTables,
      boolean fullInventoryRebuild,
      Runnable afterFirstPublishedFile)
      throws Exception {
    if (moduleDir == null || inventory == null || shareableTables == null)
      throw new IllegalArgumentException("moduleDir, inventory and shareableTables are required");
    if (inventory.tables().isEmpty() || !inventory.gaps().isEmpty())
      throw new IllegalArgumentException(
          "Cannot generate a complete table catalog from an empty or incomplete inventory");
    Path module = moduleDir.toAbsolutePath().normalize();
    Path testJava = module.resolve("src/test/java").normalize();
    if (!testJava.startsWith(module)) throw new IllegalArgumentException("Unsafe test source root");
    String resolvedPackage = resolvePackage(module, packageName == null ? "" : packageName.trim());
    validatePackage(resolvedPackage);
    Path destination = testJava.resolve(resolvedPackage.replace('.', '/')).normalize();
    if (!destination.startsWith(testJava))
      throw new IllegalArgumentException("Unsafe package destination: " + resolvedPackage);
    rejectSymlinkPath(module, destination);
    Path testJavaRoot = module.resolve("src/test/java");
    List<Path> allTestSources = javaFiles(testJavaRoot);
    String scope = scopeFingerprint(inventory);

    Set<String> requested = new LinkedHashSet<>(shareableTables);
    if (requested.size() != shareableTables.size())
      throw new IllegalArgumentException("Duplicate shareable table name");
    Map<String, SchemaInventory.Table> selected = new LinkedHashMap<>();
    Set<String> inventoryIds = new LinkedHashSet<>();
    for (SchemaInventory.Table table : inventory.tables()) {
      String qualified = qualified(table);
      if (!inventoryIds.add(qualified))
        throw new IllegalArgumentException("Duplicate table identity in inventory: " + qualified);
      if (requested.contains(qualified)) selected.put(qualified, table);
    }
    List<Path> managed = findManaged(destination, resolvedPackage);
    if (fullInventoryRebuild) {
      for (Path file : managed) {
        SourceMetadata metadata = sourceMetadata(Files.readString(file));
        String identity = metadata.tableIdentity();
        String namespace =
            identity != null && identity.contains(".")
                ? identity.substring(0, identity.indexOf('.'))
                : "";
        if (metadata.scope() != null
            && metadata.scope().equals(scope)
            && inventory.namespaces().contains(namespace)) requested.add(identity);
      }
    }
    Set<String> confirmedDrops = new LinkedHashSet<>();
    for (Path file : managed) {
      SourceMetadata metadata = sourceMetadata(Files.readString(file));
      if (fullInventoryRebuild
          && metadata.scope() != null
          && metadata.scope().equals(scope)
          && requested.contains(metadata.tableIdentity())
          && !inventoryIds.contains(metadata.tableIdentity())) {
        if (!confirmedDrops.add(metadata.tableIdentity()))
          throw new IllegalArgumentException(
              "Ambiguous generated source ownership for missing shareable table: "
                  + metadata.tableIdentity());
      }
    }
    Set<String> missing = new LinkedHashSet<>(requested);
    missing.removeAll(selected.keySet());
    Set<String> unconfirmedMissing = new LinkedHashSet<>(missing);
    unconfirmedMissing.removeAll(confirmedDrops);
    if (!unconfirmedMissing.isEmpty())
      throw new IllegalArgumentException(
          "Shareable tables are absent from the inventory: " + unconfirmedMissing);

    Map<Path, String> output = new LinkedHashMap<>();
    Map<String, String> classOwners = new LinkedHashMap<>();
    for (SchemaInventory.Table table : selected.values()) {
      String tableId = qualified(table);
      String className = className(table.name());
      String prior = classOwners.putIfAbsent(className, tableId);
      if (prior != null)
        throw new IllegalArgumentException(
            "Table name collision: " + prior + " and " + tableId + " both map to " + className);
      output.put(
          destination.resolve(className + "Table.java"),
          render(resolvedPackage, table, scope, requested));
    }
    ensureNoCollisions(testJava, resolvedPackage, requested);

    Map<Path, byte[]> before = new LinkedHashMap<>();
    Set<Path> removals = new LinkedHashSet<>();
    for (Path file : managed) {
      SourceMetadata metadata = sourceMetadata(Files.readString(file));
      String identity = metadata.tableIdentity();
      if (identity == null)
        throw new IllegalArgumentException(
            "Ambiguous ToppleCat generated source ownership: " + file);
      if (metadata.scope() != null && !scope.equals(metadata.scope())) {
        if (confirmedDrops.contains(identity)) {
          removals.add(file);
          before.put(file, Files.readAllBytes(file));
        }
        continue;
      }
      if (metadata.scope() == null && !selected.containsKey(identity)) continue;
      String schema = identity.contains(".") ? identity.substring(0, identity.indexOf('.')) : "";
      if (metadata.scope() != null
          && inventory.namespaces().contains(schema)
          && !inventoryIds.contains(identity)) removals.add(file);
      if (inventory.namespaces().contains(schema) || output.containsKey(file))
        before.put(file, Files.readAllBytes(file));
    }
    for (Path target : output.keySet())
      if (Files.exists(target)) {
        SourceMetadata metadata = sourceMetadata(Files.readString(target));
        String identity = metadata.tableIdentity();
        if (!before.containsKey(target)
            || !(scope.equals(metadata.scope())
                || metadata.scope() == null && selected.containsKey(identity))
            || identity == null
            || (!selected.containsKey(identity) && !removals.contains(target)))
          throw new IllegalArgumentException(
              "Refusing to overwrite handwritten, unowned, or differently owned source: " + target);
      }
    List<String> report =
        changes(
            output,
            removals,
            before,
            selected.values(),
            inventory.objects(),
            testJavaRoot,
            allTestSources);
    if (output.isEmpty() && removals.isEmpty())
      throw new IllegalArgumentException(
          "No shareable tables selected; refusing empty replacement");
    publish(output, removals, before, destination, module, afterFirstPublishedFile);
    return report;
  }

  static List<String> generate(
      Path moduleDir,
      String packageName,
      SchemaInventory inventory,
      List<String> shareableTables,
      Runnable afterFirstPublishedFile)
      throws Exception {
    if (afterFirstPublishedFile == null) throw new IllegalArgumentException("hook is required");
    return generateWithHook(
        moduleDir, packageName, inventory, shareableTables, false, afterFirstPublishedFile);
  }

  private static String resolvePackage(Path module, String requested) throws IOException {
    if (!requested.isBlank()) return requested;
    Path root = module.resolve("src/test/java");
    List<Path> sources = javaFiles(root);
    Set<String> generatedPackages = new LinkedHashSet<>();
    for (Path source : sources) {
      SourceMetadata metadata = sourceMetadata(Files.readString(source));
      if (metadata.toppleCatGenerated())
        java.util.Optional.ofNullable(metadata.packageName()).ifPresent(generatedPackages::add);
    }
    if (generatedPackages.size() == 1) return generatedPackages.iterator().next();
    if (generatedPackages.size() > 1)
      throw new IllegalArgumentException(
          "Multiple existing ToppleCat-generated packages; set packageName explicitly: "
              + generatedPackages);
    Path main = module.resolve("src/main/java");
    Set<String> spring = new LinkedHashSet<>();
    for (Path source : javaFiles(main)) {
      List<Token> tokens = lex(Files.readString(source));
      if (hasAnnotation(tokens, "SpringBootApplication"))
        java.util.Optional.ofNullable(packageOf(tokens)).ifPresent(spring::add);
    }
    if (spring.size() == 1) return spring.iterator().next() + ".schema";
    if (spring.size() > 1)
      throw new IllegalArgumentException(
          "Multiple @SpringBootApplication packages; set packageName explicitly: " + spring);
    Set<String> testPackages = new LinkedHashSet<>();
    for (Path source : sources) {
      List<Token> tokens = lex(Files.readString(source));
      if (hasAnnotation(tokens, "ToppleTest")
          || hasAnnotation(tokens, "AcceptanceTest")
          || hasTestClass(tokens))
        java.util.Optional.ofNullable(packageOf(tokens)).ifPresent(testPackages::add);
    }
    String common = commonPackage(testPackages);
    if (common == null || common.isBlank())
      throw new IllegalArgumentException(
          "Could not infer a meaningful Java package; set packageName explicitly");
    return common + ".schema";
  }

  private static String commonPackage(Set<String> packages) {
    if (packages.isEmpty()) return null;
    String[] parts = packages.iterator().next().split("\\.");
    int count = parts.length;
    for (String value : packages) {
      String[] candidate = value.split("\\.");
      count = Math.min(count, candidate.length);
      int i = 0;
      while (i < count && parts[i].equals(candidate[i])) i++;
      count = i;
    }
    return String.join(".", java.util.Arrays.copyOf(parts, count));
  }

  private static String packageOf(List<Token> tokens) {
    for (int i = 0; i + 1 < tokens.size(); i++) {
      if (!tokens.get(i).is("package")) continue;
      StringBuilder value = new StringBuilder();
      int at = i + 1;
      while (at < tokens.size()) {
        Token token = tokens.get(at++);
        if (token.kind().equals("identifier")) value.append(token.value());
        else if (token.is(".")) value.append('.');
        else if (token.is(";")) return value.length() == 0 ? null : value.toString();
        else break;
      }
    }
    return null;
  }

  private static void validatePackage(String value) {
    if (value.isBlank()) throw new IllegalArgumentException("Java package is required");
    for (String p : value.split("\\.", -1))
      if (!p.matches("[A-Za-z_$][\\w$]*")
          || Set.of(
                  "class",
                  "package",
                  "public",
                  "private",
                  "interface",
                  "enum",
                  "record",
                  "return",
                  "new",
                  "void")
              .contains(p)) throw new IllegalArgumentException("Invalid Java package: " + value);
  }

  private static List<Path> javaFiles(Path root) throws IOException {
    if (!Files.isDirectory(root)) return List.of();
    if (Files.isSymbolicLink(root))
      throw new IllegalArgumentException("Refusing symlinked Java source root: " + root);
    try (Stream<Path> stream = Files.walk(root)) {
      List<Path> paths = stream.toList();
      for (Path path : paths)
        if (Files.isSymbolicLink(path))
          throw new IllegalArgumentException("Refusing symlink in Java source tree: " + path);
      return paths.stream()
          .filter(Files::isRegularFile)
          .filter(p -> p.toString().endsWith(".java"))
          .sorted()
          .toList();
    }
  }

  private static List<Path> findManaged(Path dest, String expectedPackage) throws IOException {
    if (!Files.isDirectory(dest)) return List.of();
    List<Path> files = javaFiles(dest);
    List<Path> managed = new ArrayList<>();
    for (Path file : files) {
      SourceMetadata metadata = sourceMetadata(Files.readString(file));
      if (metadata.toppleCatGenerated()) {
        if (!expectedPackage.equals(metadata.packageName()))
          throw new IllegalArgumentException(
              "Ambiguous ToppleCat generated source ownership: " + file);
        if (metadata.tableIdentity() == null)
          throw new IllegalArgumentException(
              "Ambiguous ToppleCat generated source ownership: " + file);
        managed.add(file);
      }
    }
    return managed;
  }

  private static void rejectSymlinkPath(Path module, Path destination) {
    if (Files.isSymbolicLink(module))
      throw new IllegalArgumentException("Refusing symlinked module path: " + module);
    Path current = module;
    Path relative = module.relativize(destination);
    for (Path segment : relative) {
      current = current.resolve(segment);
      if (Files.isSymbolicLink(current))
        throw new IllegalArgumentException("Refusing symlink in generated source path: " + current);
    }
  }

  private static void ensureNoCollisions(Path root, String destinationPackage, Set<String> scope)
      throws IOException {
    Set<String> identities = new LinkedHashSet<>();
    for (Path file : javaFiles(root)) {
      SourceMetadata metadata = sourceMetadata(Files.readString(file));
      if (!metadata.toppleCatGenerated() || !destinationPackage.equals(metadata.packageName()))
        continue;
      String identity = metadata.tableIdentity();
      if (identity == null || metadata.scope() == null && !scope.contains(identity))
        throw new IllegalArgumentException("Ambiguous generated source ownership: " + file);
      if (scope.contains(identity) && !identities.add(identity))
        throw new IllegalArgumentException("Multiple generated sources claim table " + identity);
    }
  }

  private static List<String> changes(
      Map<Path, String> output,
      Set<Path> removals,
      Map<Path, byte[]> before,
      Iterable<SchemaInventory.Table> selected,
      Map<String, Object> objects,
      Path testJava,
      List<Path> testSources)
      throws IOException {
    List<String> lines = new ArrayList<>();
    for (var e : output.entrySet()) {
      Path p = e.getKey();
      byte[] prior = before.get(p);
      String status =
          prior == null
              ? "added"
              : java.util.Arrays.equals(prior, e.getValue().getBytes(StandardCharsets.UTF_8))
                  ? "unchanged"
                  : "changed";
      lines.add(status + " " + p.getFileName());
    }
    for (Path p : removals) if (!output.containsKey(p)) lines.add("removed " + p.getFileName());
    for (SchemaInventory.Table table : selected) {
      String tableId = qualified(table);
      if (table.comment() == null || table.comment().isBlank())
        lines.add("review missing table comment " + tableId);
      for (SchemaInventory.Column column : table.columns())
        if (column.comment() == null || column.comment().isBlank())
          lines.add("review missing column comment " + tableId + "." + column.name());
    }
    objects.keySet().stream()
        .sorted()
        .forEach(key ->
            lines.add("observed inventory detail not projected to Java table classes: " + key));
    if (!removals.isEmpty()) {
      for (Path source : testSources) {
        if (removals.contains(source)) continue;
        String text = Files.readString(source);
        for (Path removed : removals) {
          String type = removed.getFileName().toString().replaceFirst("\\.java$", "");
          if (containsTypeReference(text, type))
            lines.add("dangling reference " + type + " in " + testJava.relativize(source));
        }
      }
    }
    lines.sort(String::compareTo);
    return lines;
  }

  private static void publish(
      Map<Path, String> output,
      Set<Path> removals,
      Map<Path, byte[]> before,
      Path destination,
      Path module,
      Runnable afterFirstPublishedFile)
      throws Exception {
    Files.createDirectories(destination);
    Path staging = Files.createTempDirectory(module, ".topplecat-schema-");
    try {
      for (var e : output.entrySet()) {
        Path stage = staging.resolve(e.getKey().getFileName());
        Files.writeString(stage, e.getValue(), StandardCharsets.UTF_8);
      }
      List<Path> touched = new ArrayList<>();
      touched.addAll(removals);
      touched.addAll(output.keySet());
      try {
        for (Path path : touched) if (Files.exists(path)) Files.delete(path);
        for (var e : output.entrySet()) {
          Files.move(
              staging.resolve(e.getKey().getFileName()),
              e.getKey(),
              StandardCopyOption.ATOMIC_MOVE);
          if (touchedPublished(output, e.getKey())) afterFirstPublishedFile.run();
        }
      } catch (Exception failure) {
        for (Path path : touched) Files.deleteIfExists(path);
        for (var e : before.entrySet()) {
          Files.createDirectories(e.getKey().getParent());
          Files.write(e.getKey(), e.getValue());
        }
        throw new IOException(
            "Could not replace generated schema sources; previous generation restored", failure);
      }
    } finally {
      try (Stream<Path> stream = Files.walk(staging)) {
        for (Path p : stream.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(p);
      }
    }
  }

  private static boolean touchedPublished(Map<Path, String> output, Path path) {
    return !output.isEmpty() && output.keySet().iterator().next().equals(path);
  }

  private static String render(
      String pkg, SchemaInventory.Table table, String scope, Set<String> shareableTables) {
    StringBuilder s = new StringBuilder("package ").append(pkg).append(";\n\n");
    s.append("import io.github.samzhu.topplecat.junit.SpecColumn;\n")
        .append("import io.github.samzhu.topplecat.junit.SpecConstraint;\n")
        .append("import io.github.samzhu.topplecat.junit.SpecTable;\n")
        .append("import javax.annotation.processing.Generated;\n\n")
        .append("@Generated(value = \"ToppleCat\", comments = \"scope:")
        .append(scope)
        .append("\")\n")
        .append("@SpecTable(\n    name = ")
        .append(lit(qualified(table)))
        .append(",\n    title = ")
        .append(
            lit(
                table.comment() == null || table.comment().isBlank()
                    ? table.name()
                    : table.comment()))
        .append(",\n    columns = {\n");
    for (int i = 0; i < table.columns().size(); i++) {
      var c = table.columns().get(i);
      s.append("      @SpecColumn(name = ")
          .append(lit(c.name()))
          .append(", type = ")
          .append(lit(c.type()))
          .append(", nullable = ")
          .append(c.nullable())
          .append(", description = ")
          .append(lit(nvl(c.comment())))
          .append(", defaultValue = ")
          .append(lit(nvl(c.defaultValue())))
          .append(
              c.generation() == null || c.generation().isBlank()
                  ? ")"
                  : ", generation = " + lit(c.generation()) + ")")
          .append(i + 1 < table.columns().size() ? "," : "")
          .append("\n");
    }
    s.append("    },\n    constraints = {");
    List<SchemaInventory.Key> visibleKeys =
        table.keys().stream()
            .filter(key ->
                !"FOREIGN_KEY".equals(key.kind())
                    || (key.referencedTable() != null
                        && shareableTables.contains(key.referencedTable())))
            .toList();
    for (int i = 0; i < visibleKeys.size(); i++) {
      var k = visibleKeys.get(i);
      if (i > 0) s.append(',');
      s.append("\n      @SpecConstraint(name = ")
          .append(lit(k.name()))
          .append(", kind = SpecConstraint.Kind.")
          .append(k.kind())
          .append(", columns = ")
          .append(array(k.columns()));
      if ("FOREIGN_KEY".equals(k.kind()))
        s.append(", referencedTable = ")
            .append(lit(nvl(k.referencedTable())))
            .append(", referencedColumns = ")
            .append(array(k.referencedColumns()));
      s.append(')');
    }
    if (!visibleKeys.isEmpty()) s.append('\n');
    return s.append("    })\npublic final class ")
        .append(className(table.name()))
        .append("Table {}\n")
        .toString();
  }

  private static String array(List<String> values) {
    return "{" + String.join(", ", values.stream().map(SchemaGenerator::lit).toList()) + "}";
  }

  private static String lit(String value) {
    StringBuilder b = new StringBuilder("\"");
    for (char c : nvl(value).toCharArray()) {
      switch (c) {
        case '\\' -> b.append("\\\\");
        case '"' -> b.append("\\\"");
        case '\n' -> b.append("\\n");
        case '\r' -> b.append("\\r");
        case '\t' -> b.append("\\t");
        default -> {
          if (c < 32 || c == 0x2028 || c == 0x2029) b.append(String.format("\\u%04x", (int) c));
          else b.append(c);
        }
      }
    }
    return b.append('"').toString();
  }

  private static String scopeFingerprint(SchemaInventory inventory) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      List<String> namespaces = inventory.namespaces().stream().sorted().toList();
      updateDigest(digest, "topplecat-schema-scope-v1");
      updateDigest(digest, nvl(inventory.source()));
      for (String namespace : namespaces) updateDigest(digest, namespace);
      return java.util.HexFormat.of().formatHex(digest.digest());
    } catch (NoSuchAlgorithmException impossible) {
      throw new IllegalStateException("SHA-256 is unavailable", impossible);
    }
  }

  private static void updateDigest(MessageDigest digest, String value) {
    byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
    digest.update((byte) (bytes.length >>> 24));
    digest.update((byte) (bytes.length >>> 16));
    digest.update((byte) (bytes.length >>> 8));
    digest.update((byte) bytes.length);
    digest.update(bytes);
  }

  private static boolean containsTypeReference(String source, String type) {
    List<Token> tokens = lex(source);
    for (Token token : tokens) if (token.kind().equals("identifier") && token.is(type)) return true;
    return false;
  }

  private static boolean hasAnnotation(List<Token> tokens, String name) {
    for (int i = 0; i + 1 < tokens.size(); i++)
      if (tokens.get(i).is("@") && annotationName(tokens, i).equals(name)) return true;
    return false;
  }

  private static boolean hasTestClass(List<Token> tokens) {
    for (int i = 0; i + 1 < tokens.size(); i++)
      if (tokens.get(i).is("class")
          && tokens.get(i + 1).kind().equals("identifier")
          && (tokens.get(i + 1).value().endsWith("Test")
              || tokens.get(i + 1).value().endsWith("Tests"))) return true;
    return false;
  }

  private static SourceMetadata sourceMetadata(String source) {
    List<Token> tokens = lex(source);
    String packageName = packageOf(tokens);
    boolean generated = false;
    String scope = null;
    String tableIdentity = null;
    for (int i = 0; i < tokens.size(); i++) {
      if (!tokens.get(i).is("@")) continue;
      String name = annotationName(tokens, i);
      int open = annotationOpen(tokens, i);
      if (open < 0) continue;
      int close = matchingParen(tokens, open);
      int end = close < 0 ? tokens.size() : close;
      if (name.equals("Generated")) {
        String marker = annotationValue(tokens, open + 1, end, "value", true);
        generated |= GENERATED_MARKER.equals(marker);
        String comments = annotationValue(tokens, open + 1, end, "comments", false);
        if (close >= 0 && comments != null && comments.matches("scope:[0-9a-f]{64}"))
          scope = comments.substring("scope:".length());
      } else if (name.equals("SpecTable")) {
        if (close >= 0) tableIdentity = annotationValue(tokens, open + 1, end, "name", false);
      }
      if (close >= 0) i = close;
    }
    return new SourceMetadata(generated, packageName, tableIdentity, scope);
  }

  private static String annotationName(List<Token> tokens, int at) {
    int i = at + 1;
    if (i >= tokens.size() || !tokens.get(i).kind().equals("identifier")) return "";
    String name = tokens.get(i++).value();
    while (i + 1 < tokens.size()
        && tokens.get(i).is(".")
        && tokens.get(i + 1).kind().equals("identifier")) {
      name = tokens.get(i + 1).value();
      i += 2;
    }
    return name;
  }

  private static int annotationOpen(List<Token> tokens, int at) {
    int i = at + 1;
    if (i >= tokens.size() || !tokens.get(i).kind().equals("identifier")) return -1;
    i++;
    while (i + 1 < tokens.size()
        && tokens.get(i).is(".")
        && tokens.get(i + 1).kind().equals("identifier")) i += 2;
    return i < tokens.size() && tokens.get(i).is("(") ? i : -1;
  }

  private static int matchingParen(List<Token> tokens, int open) {
    int depth = 0;
    int braces = 0;
    for (int i = open; i < tokens.size(); i++) {
      if (tokens.get(i).is("(")) depth++;
      else if (tokens.get(i).is(")") && --depth == 0) return i;
      else if (tokens.get(i).is("{")) braces++;
      else if (tokens.get(i).is("}")) braces--;
      else if (depth == 1 && braces == 0 && (tokens.get(i).is("@") || tokens.get(i).is(";")))
        return -1;
    }
    return -1;
  }

  private static String annotationValue(
      List<Token> tokens, int start, int end, String key, boolean allowPositional) {
    for (int i = start; i < end; i++) {
      if (tokens.get(i).kind().equals("string")) {
        if (allowPositional && (i == start || tokens.get(i - 1).is(",")))
          return tokens.get(i).value();
      }
      if (tokens.get(i).is(key)
          && i + 2 < end
          && tokens.get(i + 1).is("=")
          && tokens.get(i + 2).kind().equals("string")) return tokens.get(i + 2).value();
    }
    return null;
  }

  private static List<Token> lex(String source) {
    List<Token> tokens = new ArrayList<>();
    for (int i = 0; i < source.length(); ) {
      char c = source.charAt(i);
      if (Character.isWhitespace(c)) {
        i++;
      } else if (c == '/' && i + 1 < source.length() && source.charAt(i + 1) == '/') {
        i += 2;
        while (i < source.length() && source.charAt(i) != '\n' && source.charAt(i) != '\r') i++;
      } else if (c == '/' && i + 1 < source.length() && source.charAt(i + 1) == '*') {
        int close = source.indexOf("*/", i + 2);
        if (close < 0) throw new IllegalArgumentException("Unterminated Java comment");
        i = close + 2;
      } else if (c == '"' && source.startsWith("\"\"\"", i)) {
        int close = source.indexOf("\"\"\"", i + 3);
        if (close < 0) throw new IllegalArgumentException("Unterminated Java text block");
        tokens.add(new Token("string", source.substring(i + 3, close)));
        i = close + 3;
      } else if (c == '"') {
        StringBuilder value = new StringBuilder();
        i++;
        boolean closed = false;
        while (i < source.length()) {
          c = source.charAt(i++);
          if (c == '"') {
            closed = true;
            break;
          }
          if (c == '\\' && i < source.length()) {
            char escaped = source.charAt(i++);
            switch (escaped) {
              case 'n' -> value.append('\n');
              case 'r' -> value.append('\r');
              case 't' -> value.append('\t');
              case 'b' -> value.append('\b');
              case 'f' -> value.append('\f');
              case '\\', '"', '\'' -> value.append(escaped);
              case 'u' -> {
                while (i < source.length() && source.charAt(i) == 'u') i++;
                if (i + 4 > source.length())
                  throw new IllegalArgumentException("Incomplete Java Unicode escape");
                try {
                  value.append((char) Integer.parseInt(source.substring(i, i + 4), 16));
                } catch (NumberFormatException invalid) {
                  throw new IllegalArgumentException("Invalid Java Unicode escape", invalid);
                }
                i += 4;
              }
              default -> value.append(escaped);
            }
          } else {
            value.append(c);
          }
        }
        if (!closed) throw new IllegalArgumentException("Unterminated Java string literal");
        tokens.add(new Token("string", value.toString()));
      } else if (c == '\'') {
        i++;
        while (i < source.length()) {
          char next = source.charAt(i++);
          if (next == '\\' && i < source.length()) i++;
          else if (next == '\'') break;
        }
      } else if (Character.isJavaIdentifierStart(c)) {
        int start = i++;
        while (i < source.length() && Character.isJavaIdentifierPart(source.charAt(i))) i++;
        tokens.add(new Token("identifier", source.substring(start, i)));
      } else {
        tokens.add(new Token("symbol", String.valueOf(c)));
        i++;
      }
    }
    return tokens;
  }

  private record Token(String kind, String value) {
    boolean is(String expected) {
      return value.equals(expected);
    }
  }

  private record SourceMetadata(
      boolean toppleCatGenerated, String packageName, String tableIdentity, String scope) {}

  private static String className(String name) {
    String[] chunks = name.split("[^\\p{L}\\p{N}$]+", -1);
    StringBuilder b = new StringBuilder();
    for (String x : chunks)
      if (!x.isEmpty()) {
        int cp = x.codePointAt(0);
        b.appendCodePoint(Character.toUpperCase(cp)).append(x.substring(Character.charCount(cp)));
      }
    if (b.isEmpty())
      throw new IllegalArgumentException("Table name cannot form a Java type: " + name);
    if (Character.isDigit(b.charAt(0))) b.insert(0, '_');
    if (Set.of("Class", "Record", "Enum", "Interface", "Public", "Private").contains(b.toString()))
      b.insert(0, '_');
    return b.toString();
  }

  private static String qualified(SchemaInventory.Table table) {
    return table.schema() == null || table.schema().isBlank()
        ? table.name()
        : table.schema() + "." + table.name();
  }

  private static String nvl(String value) {
    return value == null ? "" : value;
  }
}
