package io.github.samzhu.topplecat.core;

import java.util.List;

/** Structured source material used to build a reviewer-facing Spec Review page. */
public record ReviewDocument(boolean markdown, List<Link> links, List<Table> tables) {
  public ReviewDocument {
    links = List.copyOf(links);
    tables = List.copyOf(tables);
  }

  public static ReviewDocument empty() {
    return new ReviewDocument(false, List.of(), List.of());
  }

  public record Link(int start, int end, String acId, String label) {}

  public record Table(
      String name,
      String title,
      List<Column> columns,
      List<Constraint> constraints,
      String sourceClass,
      String anchor,
      List<SpecReference> referencingSpecs) {
    public Table(String name, String title, List<Column> columns, List<Constraint> constraints) {
      this(name, title, columns, constraints, "", "", List.of());
    }

    public Table {
      columns = List.copyOf(columns);
      constraints = List.copyOf(constraints);
      sourceClass = sourceClass == null ? "" : sourceClass;
      anchor = anchor == null ? "" : anchor;
      referencingSpecs = referencingSpecs == null ? List.of() : List.copyOf(referencingSpecs);
    }
  }

  public record SpecReference(String className, String path) {}

  public record Column(
      String name,
      String type,
      boolean nullable,
      String description,
      String rule,
      String defaultValue,
      String generation) {
    public Column(
        String name,
        String type,
        boolean nullable,
        String description,
        String rule,
        String defaultValue) {
      this(name, type, nullable, description, rule, defaultValue, "");
    }

    public Column {
      generation = generation == null ? "" : generation;
    }
  }

  public record Constraint(
      String name,
      String kind,
      List<String> columns,
      String referencedTable,
      List<String> referencedColumns) {
    public Constraint {
      columns = List.copyOf(columns);
      referencedColumns = List.copyOf(referencedColumns);
    }
  }
}
