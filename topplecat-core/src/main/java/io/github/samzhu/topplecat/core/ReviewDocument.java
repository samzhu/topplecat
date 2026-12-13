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
      String name, String title, List<Column> columns, List<Constraint> constraints) {
    public Table {
      columns = List.copyOf(columns);
      constraints = List.copyOf(constraints);
    }
  }

  public record Column(
      String name,
      String type,
      boolean nullable,
      String description,
      String rule,
      String defaultValue) {}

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
